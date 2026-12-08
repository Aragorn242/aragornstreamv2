package com.aragorn.streaming;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.media.projection.MediaProjectionManager;
import androidx.activity.result.ActivityResult;
import androidx.core.content.ContextCompat;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.ActivityCallback;
import com.getcapacitor.annotation.CapacitorPlugin;

@CapacitorPlugin(name = "ScreenShare")
public class ScreenSharePlugin extends Plugin {

    @PluginMethod
    public void start(PluginCall call) {
        MediaProjectionManager mpm = (MediaProjectionManager)
                getContext().getSystemService(Context.MEDIA_PROJECTION_SERVICE);
        startActivityForResult(call, mpm.createScreenCaptureIntent(), "onPermission");
    }

    @ActivityCallback
    private void onPermission(PluginCall call, ActivityResult result) {
        if (call == null) return;
        if (result.getResultCode() != Activity.RESULT_OK || result.getData() == null) {
            call.reject("Permiso de captura denegado");
            return;
        }
        ScreenShareService.onReady = (w, h, port, token) -> {
            JSObject o = new JSObject();
            o.put("width", w);
            o.put("height", h);
            o.put("port", port);
            o.put("token", token);
            call.resolve(o);
        };
        ScreenShareService.onStopped = () -> notifyListeners("stopped", new JSObject());

        Intent i = new Intent(getContext(), ScreenShareService.class);
        i.putExtra("code", result.getResultCode());
        i.putExtra("data", result.getData());
        i.putExtra("height", call.getInt("height", 720));
        i.putExtra("fps", call.getInt("fps", 30));
        i.putExtra("quality", call.getInt("quality", 70));
        ContextCompat.startForegroundService(getContext(), i);
    }

    @PluginMethod
    public void stop(PluginCall call) {
        getContext().stopService(new Intent(getContext(), ScreenShareService.class));
        call.resolve();
    }
}
