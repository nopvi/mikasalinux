package com.anothernop.linux.app;

import android.app.Activity;
import android.content.Context;
import android.os.Environment;

import com.termux.shared.logger.Logger;
import com.termux.shared.termux.TermuxConstants;

import java.io.File;

/**
 * No Termux bootstrap in mikasalinux. The APK bundles no bootstrap zip and
 * downloads nothing at startup; it only prepares the lightweight internal
 * directories (files/home, files/chroot, files/usr/tmp) under the
 * com.anothernop.linux package.
 */
final class TermuxInstaller {

    private static final String LOG_TAG = "TermuxInstaller";

    static void setupBootstrapIfNeeded(final Activity activity, final Runnable whenDone) {
        ensureBaseDirs(activity);
        if (whenDone != null) whenDone.run();
    }

    static void ensureBaseDirs(Context context) {
        try {
            File files = context.getFilesDir();
            // files/home is TERMUX_HOME_DIR, files/chroot holds containers.
            new File(files, "home").mkdirs();
            new File(files, "chroot").mkdirs();
            new File(files, "usr/tmp").mkdirs();
            new File(files, "usr/bin").mkdirs();
            new File(files, "usr/etc").mkdirs();
            new File(files, "usr/var").mkdirs();
            new File(TermuxConstants.TERMUX_HOME_DIR_PATH).mkdirs();
            Logger.logInfo(LOG_TAG, "mikasalinux dirs ready: " + files.getAbsolutePath());
        } catch (Exception e) {
            Logger.logStackTraceWithMessage(LOG_TAG, "ensureBaseDirs failed", e);
        }
    }

    public static void showBootstrapErrorDialog(Activity activity, Runnable whenDone, String message) {
        Logger.logErrorExtended(LOG_TAG, message);
        if (whenDone != null) whenDone.run();
    }

    static void setupStorageSymlinks(final Context context) {
        new Thread(() -> {
            try {
                File storageDir = new File(TermuxConstants.TERMUX_HOME_DIR_PATH, "storage");
                storageDir.mkdirs();
                File shared = new File(storageDir, "shared");
                if (!shared.exists()) {
                    try {
                        android.system.Os.symlink(
                            Environment.getExternalStorageDirectory().getAbsolutePath(),
                            shared.getAbsolutePath());
                    } catch (Exception ignored) {
                    }
                }
            } catch (Exception e) {
                Logger.logStackTraceWithMessage("termux-storage", "setupStorageSymlinks failed", e);
            }
        }).start();
    }
}
