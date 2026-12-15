package com.bainamigo.qrreader;

import android.app.Application;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.widget.Toast;

/** Application shell: installs the crash witness so a failure
 *  speaks in a toast and the log instead of vanishing. */
public class App extends Application {

    @Override
    public void onCreate() {
        super.onCreate();
        Thread.setDefaultUncaughtExceptionHandler((t, e) -> {
            Log.e("QRReader", "uncaught", e);
            new Handler(Looper.getMainLooper()).post(() ->
                    Toast.makeText(this,
                            "QR Reader hit an error: "
                                    + e.getClass().getSimpleName() + ": " + e.getMessage(),
                            Toast.LENGTH_LONG).show());
            try {
                Thread.sleep(400);
            } catch (InterruptedException ignored) { }
            System.exit(2);
        });
    }
}
