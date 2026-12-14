package com.anothernop.linux.app;

import android.app.Activity;
import android.content.Context;
import android.os.Environment;

import com.termux.shared.logger.Logger;
import com.termux.shared.termux.TermuxConstants;

import java.io.File;
import java.io.FileOutputStream;
import java.io.FileWriter;
import java.io.InputStream;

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
            writeDefaultIosTerminalStyle(context);
            Logger.logInfo(LOG_TAG, "mikasalinux dirs ready: " + files.getAbsolutePath());
        } catch (Exception e) {
            Logger.logStackTraceWithMessage(LOG_TAG, "ensureBaseDirs failed", e);
        }
    }


    /** Write the default iOS-style terminal colors and bundled font on first run only,
     * so user customizations in ~/.termux are preserved. */
    private static void writeDefaultIosTerminalStyle(Context context) {
        try {
            File termuxDir = new File(TermuxConstants.TERMUX_HOME_DIR_PATH, ".termux");
            termuxDir.mkdirs();

            File colorsFile = new File(termuxDir, "colors.properties");
            if (!colorsFile.exists()) {
                String preset =
                    "background: #000000\n" +
                    "foreground: #F5F5F7\n" +
                    "cursor: #0A84FF\n" +
                    "color0: #1C1C1E\n" +
                    "color1: #FF453A\n" +
                    "color2: #32D74B\n" +
                    "color3: #FFD60A\n" +
                    "color4: #0A84FF\n" +
                    "color5: #BF5AF2\n" +
                    "color6: #64D2FF\n" +
                    "color7: #E5E5EA\n" +
                    "color8: #98989F\n" +
                    "color9: #FF6961\n" +
                    "color10: #30D158\n" +
                    "color11: #FFE14D\n" +
                    "color12: #409CFF\n" +
                    "color13: #DA8FFF\n" +
                    "color14: #70D7FF\n" +
                    "color15: #FFFFFF\n";
                try (FileWriter writer = new FileWriter(colorsFile)) {
                    writer.write(preset);
                }
            }

            File fontFile = new File(termuxDir, "font.ttf");
            if (!fontFile.exists()) {
                try (InputStream in = context.getAssets().open("fonts/JetBrainsMono-Regular.ttf");
                     FileOutputStream out = new FileOutputStream(fontFile)) {
                    byte[] buffer = new byte[8192];
                    int read;
                    while ((read = in.read(buffer)) != -1) {
                        out.write(buffer, 0, read);
                    }
                }
            }
        } catch (Exception e) {
            Logger.logStackTraceWithMessage(LOG_TAG, "writeDefaultIosTerminalStyle failed", e);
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
