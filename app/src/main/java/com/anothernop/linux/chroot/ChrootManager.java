package com.anothernop.linux.chroot;

import android.content.Context;
import android.content.SharedPreferences;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Native chroot backend for mikasalinux.
 * Containers live under files/chroot/<name> and are entered with su + chroot.
 */
public class ChrootManager {

    public static final String PREFS = "mikasalinux_chroot";
    public static final String KEY_DEFAULT = "default_chroot";

    public static class Container {
        public final String name;
        public final File dir;
        public boolean mounted;
        public boolean isDefault;

        public Container(String name, File dir) {
            this.name = name;
            this.dir = dir;
        }

        public String path() {
            return dir.getAbsolutePath();
        }
    }

    public static File containersRoot(Context ctx) {
        File f = new File(ctx.getFilesDir(), "chroot");
        f.mkdirs();
        return f;
    }

    public static File homeDir(Context ctx) {
        File f = new File(ctx.getFilesDir(), "home");
        f.mkdirs();
        return f;
    }

    public static void ensureDirs(Context ctx) {
        containersRoot(ctx);
        homeDir(ctx);
        new File(ctx.getFilesDir(), "usr/tmp").mkdirs();
    }

    public static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static String getDefaultName(Context ctx) {
        return prefs(ctx).getString(KEY_DEFAULT, null);
    }

    public static void setDefault(Context ctx, String name) {
        prefs(ctx).edit().putString(KEY_DEFAULT, name).apply();
    }

    public static List<Container> list(Context ctx) {
        ensureDirs(ctx);
        List<Container> out = new ArrayList<>();
        String def = getDefaultName(ctx);
        File[] files = containersRoot(ctx).listFiles();
        if (files != null) {
            for (File f : files) {
                if (f.isDirectory()) {
                    Container c = new Container(f.getName(), f);
                    c.mounted = isMounted(f);
                    c.isDefault = f.getName().equals(def);
                    out.add(c);
                }
            }
        }
        Collections.sort(out, (a, b) -> a.name.compareToIgnoreCase(b.name));
        return out;
    }

    public static Container getDefaultContainer(Context ctx) {
        String def = getDefaultName(ctx);
        if (def == null) return null;
        File f = new File(containersRoot(ctx), def);
        if (!f.isDirectory()) return null;
        Container c = new Container(def, f);
        c.mounted = isMounted(f);
        c.isDefault = true;
        return c;
    }

    /** A default container is usable when it has a shell and su is available. */
    public static boolean isUsableDefault(Context ctx) {
        Container c = getDefaultContainer(ctx);
        return c != null && hasShell(c.dir) && findSu() != null;
    }

    public static boolean hasShell(File containerDir) {
        return new File(containerDir, "bin/zsh").exists()
            || new File(containerDir, "bin/bash").exists()
            || new File(containerDir, "bin/sh").exists()
            || new File(containerDir, "usr/bin/zsh").exists()
            || new File(containerDir, "usr/bin/bash").exists();
    }

    // ---- /proc/mounts -----------------------------------------------------

    public static List<String> mountedPathsUnder(File container) {
        List<String> out = new ArrayList<>();
        String base = container.getAbsolutePath();
        try (BufferedReader r = new BufferedReader(new FileReader("/proc/mounts"))) {
            String line;
            while ((line = r.readLine()) != null) {
                String[] parts = line.split("\\s+");
                if (parts.length >= 2) {
                    String mp = parts[1].replace("\\040", " ").replace("\\011", "\t");
                    if (mp.equals(base) || mp.startsWith(base + "/")) out.add(mp);
                }
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    public static boolean isMounted(File container) {
        return !mountedPathsUnder(container).isEmpty();
    }

    // ---- network files ------------------------------------------------------

    public static void writeResolvAndHosts(File container) {
        try {
            File etc = new File(container, "etc");
            etc.mkdirs();
            writeFile(new File(etc, "resolv.conf"), "nameserver 1.1.1.1\nnameserver 8.8.8.8\n");
            File hosts = new File(etc, "hosts");
            if (!hosts.exists() || hosts.length() == 0) {
                writeFile(hosts, "127.0.0.1 localhost\n::1 localhost ip6-localhost\n");
            }
        } catch (Exception ignored) {
        }
    }

    private static void writeFile(File f, String content) throws Exception {
        FileWriter w = new FileWriter(f);
        try {
            w.write(content);
        } finally {
            w.close();
        }
    }

    public static String ensureNetworkFilesCommand(File container) {
        String c = shellQuote(container.getAbsolutePath());
        return "mkdir -p " + c + "/etc && "
            + "printf 'nameserver 1.1.1.1\\nnameserver 8.8.8.8\\n' > " + c + "/etc/resolv.conf && "
            + "{ [ -s " + c + "/etc/hosts ] || printf '127.0.0.1 localhost\\n::1 localhost ip6-localhost\\n' > "
            + c + "/etc/hosts; }";
    }

    // ---- su -----------------------------------------------------------------

    public static String findSu() {
        String[] candidates = {
            "/system/bin/su", "/system/xbin/su", "/sbin/su", "/su/bin/su",
            "/data/adb/magisk/su", "/debug_ramdisk/su"
        };
        for (String c : candidates) {
            if (new File(c).exists()) return c;
        }
        // PATH lookup via ProcessBuilder fallback name "su"
        return null;
    }

    public static String suBin() {
        String s = findSu();
        return s != null ? s : "su";
    }

    public static int runSu(String command) {
        return runSu(command, 120);
    }

    public static int runSu(String command, long timeoutSeconds) {
        return runCommand(suBin(), command, timeoutSeconds);
    }

    public static int runCommand(String bin, String command) {
        return runCommand(bin, command, 120);
    }

    public static int runCommand(String bin, String command, long timeoutSeconds) {
        Process p;
        try {
            p = new ProcessBuilder(bin, "-c", command)
                .redirectErrorStream(true).start();
        } catch (Exception e) {
            return -1;
        }
        // Drain output on a side thread so the child cannot block on a full pipe,
        // while waitFor(timeout) below still bounds a hung su/mount/tar.
        Thread drainer = new Thread(() -> {
            try (BufferedReader r = new BufferedReader(
                new java.io.InputStreamReader(p.getInputStream()))) {
                while (r.readLine() != null) {
                    // discard
                }
            } catch (Exception ignored) {
            }
        });
        drainer.start();
        try {
            if (!p.waitFor(timeoutSeconds, TimeUnit.SECONDS)) {
                p.destroyForcibly();
                return -2;
            }
            return p.waitFor();
        } catch (InterruptedException e) {
            p.destroyForcibly();
            Thread.currentThread().interrupt();
            return -1;
        }
    }

    // ---- commands -----------------------------------------------------------

    public static String shellQuote(String s) {
        return "'" + s.replace("'", "'\\''") + "'";
    }

    public static String mountCommand(File container) {
        String c = shellQuote(container.getAbsolutePath());
        return "mkdir -p " + c + "/dev/pts " + c + "/proc " + c + "/sys " + c + "/sdcard " + c + "/root && "
            + "mount --bind /dev " + c + "/dev 2>/dev/null; "
            + "mount --bind /dev/pts " + c + "/dev/pts 2>/dev/null; "
            + "mount -t devpts -o mode=620,ptmxmode=666 devpts " + c + "/dev/pts 2>/dev/null; "
            + "mount -t proc proc " + c + "/proc 2>/dev/null; "
            + "mount -t sysfs sys " + c + "/sys 2>/dev/null; "
            + "mount --bind /sdcard " + c + "/sdcard 2>/dev/null; "
            + ensureNetworkFilesCommand(container);
    }

    /** Unmount only mountpoints under the container; never /sdcard itself or /. */
    public static String safeUnmountCommand(File container) {
        List<String> mounts = mountedPathsUnder(container);
        Collections.sort(mounts, (a, b) -> b.length() - a.length());
        StringBuilder sb = new StringBuilder();
        for (String mp : mounts) {
            if (mp.equals("/sdcard") || mp.equals("/") || mp.equals("/storage/emulated/0")
                || mp.equals("/storage") || mp.equals("/dev") || mp.equals("/proc") || mp.equals("/sys")) {
                continue;
            }
            if (sb.length() > 0) sb.append(" && ");
            sb.append("umount -l ").append(shellQuote(mp)).append(" 2>/dev/null; true");
        }
        if (sb.length() == 0) sb.append("true");
        return sb.toString();
    }

    public static String enterCommand(File container) {
        String c = shellQuote(container.getAbsolutePath());
        String env = "/usr/bin/env -i HOME=/root TERM=xterm-256color "
            + "PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin";
        return "if [ -x " + c + "/bin/zsh ]; then exec chroot " + c + " " + env + " /bin/zsh -l; "
            + "elif [ -x " + c + "/bin/bash ]; then exec chroot " + c + " " + env + " /bin/bash -l; "
            + "elif [ -x " + c + "/usr/bin/bash ]; then exec chroot " + c + " " + env + " /usr/bin/bash -l; "
            + "else exec chroot " + c + " " + env + " /bin/sh -l; fi";
    }

    public static String extractCommand(File archive, File destDir) {
        String name = archive.getName().toLowerCase();
        String a = shellQuote(archive.getAbsolutePath());
        String d = shellQuote(destDir.getAbsolutePath());
        String tar;
        if (name.endsWith(".tar.zst")) {
            tar = "if command -v zstd >/dev/null 2>&1; then tar --zstd -xpf " + a;
            return "mkdir -p " + d + " && " + tar + " -C " + d
                + "; else mkdir -p " + d + " && zstd -dc " + a + " | tar -xpf - -C " + d + "; fi";
        } else if (name.endsWith(".tar.xz")) {
            tar = "tar -xpJf " + a;
        } else if (name.endsWith(".tar.gz") || name.endsWith(".tgz")) {
            tar = "tar -xpzf " + a;
        } else {
            tar = "tar -xpf " + a;
        }
        return "mkdir -p " + d + " && " + tar + " -C " + d;
    }

    public static String backupCommand(Container container, File out) {
        File parent = container.dir.getParentFile();
        return "tar -czpf " + shellQuote(out.getAbsolutePath())
            + " -C " + shellQuote(parent.getAbsolutePath())
            + " " + shellQuote(container.name);
    }

    public static String deleteCommand(Container container) {
        return safeUnmountCommand(container.dir)
            + "; umount -l " + shellQuote(container.path()) + " 2>/dev/null; "
            + "rm -rf " + shellQuote(container.path());
    }

    public static String sanitizeName(String raw) {
        String s = raw.toLowerCase()
            .replaceAll("\\.tar\\.gz$", "").replaceAll("\\.tar\\.xz$", "")
            .replaceAll("\\.tar\\.zst$", "").replaceAll("\\.tgz$", "")
            .replaceAll("\\.tar$", "")
            .replaceAll("[^a-z0-9._-]", "-")
            .replaceAll("-+", "-");
        if (s.startsWith("-") || s.startsWith(".")) s = "rootfs" + s;
        if (s.isEmpty()) s = "rootfs";
        return s;
    }

    public static String formatSize(long bytes) {
        if (bytes < 1024) return bytes + " B";
        double kb = bytes / 1024.0;
        if (kb < 1024) return String.format("%.1f KB", kb);
        double mb = kb / 1024.0;
        if (mb < 1024) return String.format("%.1f MB", mb);
        return String.format("%.2f GB", mb / 1024.0);
    }

    /**
     * Approximate size of a container. Never follows symlinks (rootfs symlink
     * loops would otherwise recurse forever -> StackOverflow) and skips the
     * root-level dev/proc/sys/sdcard entries, which are bind mounts when the
     * container is mounted and would otherwise pull in the whole /sdcard,
     * /proc and /sys. Depth-capped as a final safeguard. Call off the UI thread.
     */
    private static boolean isSymlink(File f) {
        try {
            android.system.StructStat stat = android.system.Os.lstat(f.getAbsolutePath());
            // S_IFMT == 0170000, S_IFLNK == 0120000
            return (stat.st_mode & 0170000) == 0120000;
        } catch (Exception e) {
            return false;
        }
    }

    public static long dirSize(File dir) {
        return dirSize(dir, 0, true);
    }

    private static long dirSize(File dir, int depth, boolean rootLevel) {
        if (dir == null || depth > 16) return 0;
        long total = 0;
        File[] files = dir.listFiles();
        if (files != null) {
            for (File f : files) {
                try {
                    if (isSymlink(f)) continue;
                    if (rootLevel) {
                        String name = f.getName();
                        if (name.equals("dev") || name.equals("proc")
                            || name.equals("sys") || name.equals("sdcard")) {
                            continue;
                        }
                    }
                    if (f.isDirectory()) total += dirSize(f, depth + 1, false);
                    else total += f.length();
                } catch (Exception ignored) {
                }
            }
        }
        return total;
    }
}
