package app.cubix.game;

import android.content.Intent;
import android.os.Bundle;

import com.getcapacitor.BridgeActivity;

import ir.cubix.store.StorePlugin;

public class MainActivity extends BridgeActivity {
    @Override
    public void onCreate(Bundle savedInstanceState) {
        registerPlugin(StorePlugin.class);
        super.onCreate(savedInstanceState);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        StorePlugin.onHostActivityResult(requestCode, resultCode, data);
    }
}
