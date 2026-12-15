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
            writeDefaultKittyTerminalStyle(context);
            Logger.logInfo(LOG_TAG, "mikasalinux dirs ready: " + files.getAbsolutePath());
        } catch (Exception e) {
            Logger.logStackTraceWithMessage(LOG_TAG, "ensureBaseDirs failed", e);
        }
    }


    /** Write the default kitty-style (Catppuccin Mocha) terminal colors on first
     * run, upgrading the previous iOS preset written by older builds. User
     * customizations in ~/.termux/colors.properties are preserved. */
    private static void writeDefaultKittyTerminalStyle(Context context) {
        try {
            File termuxDir = new File(TermuxConstants.TERMUX_HOME_DIR_PATH, ".termux");
            termuxDir.mkdirs();

            File marker = new File(termuxDir, ".mikasa-kitty-style-v1");
            File colorsFile = new File(termuxDir, "colors.properties");
            if (!marker.exists()) {
                boolean writePreset = !colorsFile.exists();
                if (!writePreset) {
                    // Upgrade only our own previous iOS preset, leave user edits alone.
                    try (java.io.FileInputStream in = new java.io.FileInputStream(colorsFile)) {
                        byte[] buffer = new byte[65536];
                        int read = in.read(buffer);
                        String existing = read > 0 ? new String(buffer, 0, read, "UTF-8") : "";
                        writePreset = existing.contains("color5: #BF5AF2");
                    } catch (Exception ignored) {
                    }
                }
                if (writePreset) {
                    String preset =
                        "background: #1E1E2E\n" +
                        "foreground: #CDD6F4\n" +
                        "cursor: #F5E0DC\n" +
                        "color0: #45475A\n" +
                        "color1: #F38BA8\n" +
                        "color2: #A6E3A1\n" +
                        "color3: #F9E2AF\n" +
                        "color4: #89B4FA\n" +
                        "color5: #CBA6F7\n" +
                        "color6: #94E2D5\n" +
                        "color7: #BAC2DE\n" +
                        "color8: #585B70\n" +
                        "color9: #F38BA8\n" +
                        "color10: #A6E3A1\n" +
                        "color11: #F9E2AF\n" +
                        "color12: #89B4FA\n" +
                        "color13: #CBA6F7\n" +
                        "color14: #94E2D5\n" +
                        "color15: #A6ADC8\n";
                    try (FileWriter writer = new FileWriter(colorsFile)) {
                        writer.write(preset);
                    }
                }
                try (FileWriter markerWriter = new FileWriter(marker)) {
                    markerWriter.write("kitty-catppuccin-mocha-v1\n");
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
            Logger.logStackTraceWithMessage(LOG_TAG, "writeDefaultKittyTerminalStyle failed", e);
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
