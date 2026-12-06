package android.app;

import android.content.Context;
import android.content.Intent;

public class Activity extends Context {
    public void startActivity(Intent intent) {
        // No-op for desktop stub
    }

    public void runOnUiThread(Runnable action) {
        if (action != null) {
            action.run();
        }
    }

    public boolean isFinishing() {
        return false;
    }

    public boolean isDestroyed() {
        return false;
    }

    public void finish() {}

    public android.view.Window getWindow() {
        return new android.view.Window();
    }

    public void setContentView(android.view.View view) {}

    public void setContentView(int layoutResID) {}
}
