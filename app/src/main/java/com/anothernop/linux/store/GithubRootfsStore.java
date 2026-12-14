package com.anothernop.linux.store;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import com.anothernop.linux.chroot.ChrootManager;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/** Dynamic rootfs store backed by GitHub Releases of nopvi/rootfs. */
public class GithubRootfsStore {

    public static final String RELEASES_URL =
        "https://api.github.com/repos/nopvi/rootfs/releases";

    public static class Asset {
        public String name;
        public String url;
        public long size;
        public String tag;
        public String releaseName;
        public String body;
    }

    public interface FetchCallback {
        void onSuccess(List<Asset> assets);
        void onError(String message);
    }

    public interface ProgressCallback {
        void onProgress(int percent, long downloadedBytes, long totalBytes);
        void onDone(String error);
    }

    public interface InstallCallback {
        void onDone(String error, ChrootManager.Container container);
    }

    private static final OkHttpClient CLIENT = new OkHttpClient();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    public static boolean isRootfsAsset(String name) {
        String n = name.toLowerCase();
        return n.endsWith(".tar.gz") || n.endsWith(".tar.xz") || n.endsWith(".tar.zst")
            || n.endsWith(".tar") || n.endsWith(".tgz");
    }

    public static void fetch(FetchCallback callback) {
        new Thread(() -> {
            try {
                Request req = new Request.Builder()
                    .url(RELEASES_URL)
                    .header("User-Agent", "mikasalinux")
                    .header("Accept", "application/vnd.github+json")
                    .build();
                Response resp = CLIENT.newCall(req).execute();
                if (!resp.isSuccessful() || resp.body() == null) {
                    postError(callback, "HTTP " + resp.code());
                    return;
                }
                String json = resp.body().string();
                List<Asset> out = new ArrayList<>();
                JSONArray releases = new JSONArray(json);
                for (int i = 0; i < releases.length(); i++) {
                    JSONObject rel = releases.optJSONObject(i);
                    if (rel == null) continue;
                    String tag = rel.optString("tag_name", "");
                    String relName = rel.optString("name", tag);
                    String body = rel.optString("body", "");
                    JSONArray assets = rel.optJSONArray("assets");
                    if (assets == null) continue;
                    for (int j = 0; j < assets.length(); j++) {
                        JSONObject a = assets.optJSONObject(j);
                        if (a == null) continue;
                        String name = a.optString("name", "");
                        if (!isRootfsAsset(name)) continue;
                        Asset asset = new Asset();
                        asset.name = name;
                        asset.url = a.optString("browser_download_url", "");
                        asset.size = a.optLong("size", 0);
                        asset.tag = tag;
                        asset.releaseName = relName;
                        asset.body = body;
                        if (!asset.url.isEmpty()) out.add(asset);
                    }
                }
                MAIN.post(() -> callback.onSuccess(out));
            } catch (Exception e) {
                postError(callback, e.getMessage());
            }
        }).start();
    }

    private static void postError(FetchCallback callback, String msg) {
        MAIN.post(() -> callback.onError(msg != null ? msg : "network error"));
    }

    public static void download(Asset asset, File dest, ProgressCallback callback) {
        new Thread(() -> {
            String error = null;
            try {
                if (dest.getParentFile() != null) dest.getParentFile().mkdirs();
                Request req = new Request.Builder()
                    .url(asset.url)
                    .header("User-Agent", "mikasalinux")
                    .build();
                Response resp = CLIENT.newCall(req).execute();
                if (!resp.isSuccessful() || resp.body() == null) {
                    error = "HTTP " + resp.code();
                } else {
                    ResponseBody body = resp.body();
                    long total = body.contentLength();
                    if (total <= 0) total = asset.size;
                    long done = 0;
                    int lastPct = -1;
                    try (InputStream in = body.byteStream();
                         FileOutputStream out = new FileOutputStream(dest)) {
                        byte[] buf = new byte[8192];
                        int n;
                        while ((n = in.read(buf)) != -1) {
                            out.write(buf, 0, n);
                            done += n;
                            final int pct = total > 0 ? (int) (done * 100 / total) : 0;
                            if (pct != lastPct) {
                                lastPct = pct;
                                final long d = done;
                                final long t = total;
                                MAIN.post(() -> callback.onProgress(pct, d, t));
                            }
                        }
                    }
                }
            } catch (Exception e) {
                error = e.getMessage();
            }
            final String err = error;
            MAIN.post(() -> callback.onDone(err));
        }).start();
    }

    /** Extract an archive (downloaded or imported) into a new container via su tar. */
    public static void install(Context ctx, File archive, String containerName,
                               InstallCallback callback) {
        new Thread(() -> {
            String error = null;
            ChrootManager.Container container = null;
            try {
                String name = ChrootManager.sanitizeName(containerName);
                File dest = new File(ChrootManager.containersRoot(ctx), name);
                int rc = ChrootManager.runSu(ChrootManager.extractCommand(archive, dest), 900);
                if (rc != 0) {
                    error = "tar exited " + rc + " (root/su required)";
                } else {
                    ChrootManager.runSu(ChrootManager.ensureNetworkFilesCommand(dest));
                    ChrootManager.writeResolvAndHosts(dest);
                    container = new ChrootManager.Container(name, dest);
                }
            } catch (Exception e) {
                error = e.getMessage();
            }
            final String err = error;
            final ChrootManager.Container c = container;
            MAIN.post(() -> callback.onDone(err, c));
        }).start();
    }
}
