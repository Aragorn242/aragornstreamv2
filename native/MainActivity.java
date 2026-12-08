package com.aragorn.streaming;

import android.os.Bundle;
import com.getcapacitor.BridgeActivity;

public class MainActivity extends BridgeActivity {
    @Override
    public void onCreate(Bundle savedInstanceState) {
        registerPlugin(ScreenSharePlugin.class); // antes de super.onCreate
        super.onCreate(savedInstanceState);
    }
}
