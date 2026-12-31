package ir.mardin.vpn;

import android.app.Application;
import android.content.Intent;
import android.util.Log;
import java.io.File;
import java.io.FileWriter;

public class CrashApp extends Application {
    @Override public void onCreate() {
        super.onCreate();
        final Thread.UncaughtExceptionHandler previous =
                Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, error) -> {
            try {
                File f = new File(getFilesDir(), "last_crash.txt");
                try (FileWriter w = new FileWriter(f)) {
                    w.write(Log.getStackTraceString(error));
                }
            } catch (Throwable ignored) {
            }
            if (previous != null) previous.uncaughtException(thread, error);
            else android.os.Process.killProcess(android.os.Process.myPid());
        });
    }
}
