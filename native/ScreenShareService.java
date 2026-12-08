package com.aragorn.streaming;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.graphics.PixelFormat;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.Image;
import android.media.ImageReader;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.SystemClock;
import android.util.DisplayMetrics;
import androidx.core.app.NotificationCompat;
import androidx.core.content.IntentCompat;

import org.java_websocket.WebSocket;
import org.java_websocket.handshake.ClientHandshake;
import org.java_websocket.server.WebSocketServer;

import java.io.ByteArrayOutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;

public class ScreenShareService extends Service {

    public interface Ready { void run(int w, int h, int port, String token); }
    public static Ready onReady;
    public static Runnable onStopped;

    /** Servidor WebSocket solo en 127.0.0.1, con token: solo la propia app puede leer los cuadros. */
    static class FrameServer extends WebSocketServer {
        final String token;
        final CountDownLatch ready = new CountDownLatch(1);

        static InetSocketAddress loopback() {
            try { return new InetSocketAddress(InetAddress.getByAddress(new byte[]{127, 0, 0, 1}), 0); }
            catch (Exception e) { return new InetSocketAddress("127.0.0.1", 0); }
        }
        FrameServer(String token) { super(loopback()); this.token = token; }

        @Override public void onOpen(WebSocket c, ClientHandshake h) {
            if (!h.getResourceDescriptor().contains("t=" + token)) c.close(1008);
        }
        @Override public void onClose(WebSocket c, int code, String reason, boolean remote) {}
        @Override public void onMessage(WebSocket c, String m) {}
        @Override public void onError(WebSocket c, Exception e) {}
        @Override public void onStart() { ready.countDown(); }
    }

    private MediaProjection projection;
    private VirtualDisplay display;
    private ImageReader reader;
    private FrameServer server;
    private HandlerThread thread;
    private long last = 0;

    @Override public IBinder onBind(Intent i) { return null; }

    @Override
    public int onStartCommand(Intent i, int flags, int startId) {
        if (i == null || "STOP".equals(i.getAction())) { stopSelf(); return START_NOT_STICKY; }

        String ch = "screenshare";
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26)
            nm.createNotificationChannel(new NotificationChannel(ch, "Transmisión de pantalla",
                    NotificationManager.IMPORTANCE_LOW));
        PendingIntent stop = PendingIntent.getService(this, 0,
                new Intent(this, ScreenShareService.class).setAction("STOP"), PendingIntent.FLAG_IMMUTABLE);
        Notification n = new NotificationCompat.Builder(this, ch)
                .setSmallIcon(android.R.drawable.ic_media_play)
                .setContentTitle("Transmitiendo la pantalla").setOngoing(true)
                .addAction(0, "Detener", stop).build();
        if (Build.VERSION.SDK_INT >= 29)
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
        else startForeground(1, n);

        int code = i.getIntExtra("code", 0);
        Intent data = IntentCompat.getParcelableExtra(i, "data", Intent.class);
        if (data == null) { stopSelf(); return START_NOT_STICKY; }
        final int fps = Math.max(5, Math.min(30, i.getIntExtra("fps", 30)));
        final int quality = Math.max(30, Math.min(95, i.getIntExtra("quality", 70)));

        DisplayMetrics dm = getResources().getDisplayMetrics();
        final int h = (Math.min(i.getIntExtra("height", 720), dm.heightPixels) / 2) * 2;
        final int w = (int) ((long) dm.widthPixels * h / dm.heightPixels) / 2 * 2;

        try {
            server = new FrameServer(UUID.randomUUID().toString().replace("-", ""));
            server.start();
            server.ready.await();
        } catch (Exception e) { stopSelf(); return START_NOT_STICKY; }

        thread = new HandlerThread("capture");
        thread.start();
        Handler handler = new Handler(thread.getLooper());

        MediaProjectionManager mpm = (MediaProjectionManager) getSystemService(Context.MEDIA_PROJECTION_SERVICE);
        projection = mpm.getMediaProjection(code, data);
        projection.registerCallback(new MediaProjection.Callback() { // obligatorio en Android 14+
            @Override public void onStop() { stopSelf(); }
        }, handler);

        reader = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 2);
        display = projection.createVirtualDisplay("screenshare", w, h, dm.densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, reader.getSurface(), null, handler);

        reader.setOnImageAvailableListener(r -> {
            Image img = r.acquireLatestImage();
            if (img == null) return;
            try {
                long now = SystemClock.uptimeMillis();
                FrameServer srv = server;
                if (srv == null || srv.getConnections().isEmpty() || now - last < 1000L / fps) return;
                for (WebSocket c : srv.getConnections()) if (c.hasBufferedData()) return;
                last = now;
                Image.Plane p = img.getPlanes()[0];
                int padW = p.getRowStride() / p.getPixelStride();
                Bitmap bmp = Bitmap.createBitmap(padW, h, Bitmap.Config.ARGB_8888);
                bmp.copyPixelsFromBuffer(p.getBuffer());
                Bitmap crop = Bitmap.createBitmap(bmp, 0, 0, w, h);
                ByteArrayOutputStream out = new ByteArrayOutputStream(64 * 1024);
                crop.compress(Bitmap.CompressFormat.JPEG, quality, out);
                bmp.recycle();
                srv.broadcast(out.toByteArray());
            } catch (Exception ignored) {
            } finally { img.close(); }
        }, handler);

        if (onReady != null) onReady.run(w, h, server.getPort(), server.token);
        return START_NOT_STICKY;
    }

    @Override
    public void onDestroy() {
        try {
            if (display != null) display.release();
            if (reader != null) reader.close();
            if (projection != null) projection.stop();
            if (server != null) server.stop(500);
        } catch (Exception ignored) {}
        if (thread != null) thread.quitSafely();
        if (onStopped != null) onStopped.run();
        super.onDestroy();
    }
}
