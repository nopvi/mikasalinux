package com.anothernop.linux.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.view.Gravity;
import android.view.ViewOutlineProvider;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatDelegate;
import androidx.dynamicanimation.animation.SpringAnimation;
import androidx.dynamicanimation.animation.SpringForce;

import com.anothernop.linux.R;
import com.anothernop.linux.chroot.ChrootManager;
import com.anothernop.linux.store.GithubRootfsStore;
import com.termux.shared.theme.NightMode;
import com.termux.shared.theme.ThemeUtils;
import com.termux.view.TerminalView;

import androidx.drawerlayout.widget.DrawerLayout;

import java.io.File;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/** iOS-style sidebar navigation plus Chroot / Store / Theme panels. */
public class MikasaUi {

    public interface Host {
        void enterChroot(ChrootManager.Container container);
        void pickWallpaper();
        void pickRootfsImport();
        void newNativeSession();
    }

    private static final String PREFS = "mikasalinux_ui";
    private static final int[] ACCENTS = {
        0xFF0A84FF, 0xFFFF375F, 0xFF30D158, 0xFFBF5AF2, 0xFF98989F
    };
    private static final String[] ACCENT_NAMES = {
        "iOS Blue", "Crimson", "Emerald", "Purple", "Mono"
    };

    private final Activity mActivity;
    private final Host mHost;
    private final SharedPreferences mPrefs;
    private final FrameLayout mContainer;
    private final ImageView mWallpaper;
    private final View mDim;
    private final TerminalView mTerminalView;
    private final View mNavTerminal;
    private final View mNavChroot;
    private final View mNavStore;
    private final View mNavTheme;
    private final TextView mNavTerminalLabel;
    private final TextView mNavChrootLabel;
    private final TextView mNavStoreLabel;
    private final TextView mNavThemeLabel;
    private final TextView mDrawerTitle;
    private final TextView mDrawerSubtitle;
    private final TextView mSessionsLabel;
    private final ImageView mSidebarButton;
    private final DrawerLayout mDrawerLayout;
    private int mSelectedNav = 0;

    private TextView mStoreStatus;
    private ProgressBar mStoreProgress;
    private LinearLayout mStoreList;
    private boolean mStoreLoaded = false;

    public MikasaUi(Activity activity, Host host) {
        mActivity = activity;
        mHost = host;
        mPrefs = activity.getSharedPreferences(PREFS, Activity.MODE_PRIVATE);
        mContainer = activity.findViewById(R.id.mikasa_panel_container);
        mWallpaper = activity.findViewById(R.id.wallpaper_imageview);
        mDim = activity.findViewById(R.id.wallpaper_dim_view);
        mTerminalView = activity.findViewById(R.id.terminal_view);
        mNavTerminal = activity.findViewById(R.id.nav_terminal);
        mNavChroot = activity.findViewById(R.id.nav_chroot);
        mNavStore = activity.findViewById(R.id.nav_store);
        mNavTheme = activity.findViewById(R.id.nav_theme);
        mNavTerminalLabel = activity.findViewById(R.id.nav_terminal_label);
        mNavChrootLabel = activity.findViewById(R.id.nav_chroot_label);
        mNavStoreLabel = activity.findViewById(R.id.nav_store_label);
        mNavThemeLabel = activity.findViewById(R.id.nav_theme_label);
        mDrawerTitle = activity.findViewById(R.id.mikasa_drawer_title);
        mDrawerSubtitle = activity.findViewById(R.id.mikasa_drawer_subtitle);
        mSessionsLabel = activity.findViewById(R.id.mikasa_sessions_label);
        mSidebarButton = activity.findViewById(R.id.mikasa_sidebar_button);
        applyKittyWindowClip();
        mDrawerLayout = activity.findViewById(R.id.drawer_layout);

        mNavTerminal.setOnClickListener(v -> {
            spring(v);
            showTerminal();
            closeDrawer();
        });
        mNavChroot.setOnClickListener(v -> {
            spring(v);
            showChroot();
            closeDrawer();
        });
        mNavStore.setOnClickListener(v -> {
            spring(v);
            showStore();
            closeDrawer();
        });
        mNavTheme.setOnClickListener(v -> {
            spring(v);
            showTheme();
            closeDrawer();
        });

        if (mSidebarButton != null) {
            mSidebarButton.setOnClickListener(v -> {
                spring(v);
                if (mDrawerLayout != null) mDrawerLayout.openDrawer(Gravity.START);
            });
        }
        if (mDrawerLayout != null && mSidebarButton != null) {
            mDrawerLayout.addDrawerListener(new DrawerLayout.DrawerListener() {
                @Override
                public void onDrawerSlide(View drawerView, float slideOffset) {
                    // Raise the drawer above the panel as soon as it starts sliding in,
                    // otherwise the panel card (higher elevation) covers the sidebar.
                    if (slideOffset > 0 && mDrawerLayout.getElevation() == 0) {
                        mDrawerLayout.setElevation(dp(12));
                        mDrawerLayout.bringToFront();
                    }
                }

                @Override
                public void onDrawerOpened(View drawerView) {
                    mSidebarButton.setVisibility(View.INVISIBLE);
                }

                @Override
                public void onDrawerClosed(View drawerView) {
                    mDrawerLayout.setElevation(0);
                    mSidebarButton.setVisibility(View.VISIBLE);
                    if (mContainer != null && mContainer.getVisibility() == View.VISIBLE) {
                        mContainer.bringToFront();
                    }
                    mSidebarButton.bringToFront();
                }

                @Override
                public void onDrawerStateChanged(int newState) {
                }
            });
        }

        applyAccent(mPrefs.getInt("accent", ACCENTS[0]));
        loadWallpaper();
        applyWallpaperSettings();
    }

    // ---- helpers -----------------------------------------------------------

    /** Clip the terminal and its Hyprland-style window card to rounded corners (kitty-like). */
    private void applyKittyWindowClip() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return;
        try {
            ViewOutlineProvider rounded = new ViewOutlineProvider() {
                @Override
                public void getOutline(View view, Outline outline) {
                    outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), dp(14));
                }
            };
            if (mTerminalView != null) {
                mTerminalView.setOutlineProvider(rounded);
                mTerminalView.setClipToOutline(true);
            }
            View window = mActivity.findViewById(R.id.mikasa_terminal_window);
            if (window != null) {
                window.setOutlineProvider(rounded);
                window.setClipToOutline(true);
            }
        } catch (Exception ignored) {
        }
    }

    private int dp(float v) {
        return Math.round(v * mActivity.getResources().getDisplayMetrics().density);
    }

    private int accent() {
        return mPrefs.getInt("accent", ACCENTS[0]);
    }

    private void toast(String msg) {
        Toast.makeText(mActivity, msg, Toast.LENGTH_LONG).show();
    }

    private static final Map<View, SpringAnimation> SPRING_X =
        Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<View, SpringAnimation> SPRING_Y =
        Collections.synchronizedMap(new WeakHashMap<>());

    public static void spring(View v) {
        if (v == null) return;
        v.setScaleX(0.92f);
        v.setScaleY(0.92f);
        SpringAnimation sx = SPRING_X.get(v);
        if (sx == null) {
            sx = new SpringAnimation(v, SpringAnimation.SCALE_X, 1f);
            sx.getSpring().setDampingRatio(0.82f);
            sx.getSpring().setStiffness(SpringForce.STIFFNESS_LOW);
            SPRING_X.put(v, sx);
        }
        sx.animateToFinalPosition(1f);
        SpringAnimation sy = SPRING_Y.get(v);
        if (sy == null) {
            sy = new SpringAnimation(v, SpringAnimation.SCALE_Y, 1f);
            sy.getSpring().setDampingRatio(0.82f);
            sy.getSpring().setStiffness(SpringForce.STIFFNESS_LOW);
            SPRING_Y.put(v, sy);
        }
        sy.animateToFinalPosition(1f);
    }

    private void springIn(View v) {
        v.post(() -> {
            v.setTranslationY(dp(48));
            v.setAlpha(0f);
            SpringAnimation ty = new SpringAnimation(v, SpringAnimation.TRANSLATION_Y, 0f);
            ty.getSpring().setDampingRatio(0.82f);
            ty.getSpring().setStiffness(SpringForce.STIFFNESS_LOW);
            ty.start();
            v.animate().alpha(1f).setDuration(180).start();
        });
    }

    private GradientDrawable rounded(int color, int radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.RECTANGLE);
        g.setCornerRadius(dp(radiusDp));
        g.setColor(color);
        return g;
    }

    private TextView text(String s, float size, int color) {
        TextView t = new TextView(mActivity);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        return t;
    }

    private Button button(String label, int bg, int fg) {
        Button b = new Button(mActivity);
        b.setText(label);
        b.setTextSize(13);
        b.setAllCaps(false);
        b.setTextColor(fg);
        b.setBackground(rounded(bg, 14));
        b.setPadding(dp(10), dp(6), dp(10), dp(6));
        return b;
    }

    private Button accentButton(String label) {
        return button(label, accent(), Color.WHITE);
    }

    private LinearLayout card() {
        LinearLayout l = new LinearLayout(mActivity);
        l.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable g = rounded(0xFF2C2C2E, 18);
        g.setStroke(dp(1), 0x22FFFFFF);
        l.setBackground(g);
        l.setPadding(dp(14), dp(12), dp(14), dp(12));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, 0, dp(12));
        l.setLayoutParams(lp);
        return l;
    }

    private LinearLayout rowButtons() {
        LinearLayout r = new LinearLayout(mActivity);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(10), 0, 0);
        r.setLayoutParams(lp);
        return r;
    }

    private void addRowButton(LinearLayout row, Button b, Runnable action) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.setMargins(dp(3), 0, dp(3), 0);
        b.setLayoutParams(lp);
        b.setOnClickListener(v -> {
            spring(v);
            action.run();
        });
        row.addView(b);
    }

    private ScrollView panelScroll(LinearLayout inner) {
        ScrollView s = new ScrollView(mActivity);
        s.setLayoutParams(new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        s.addView(inner);
        return s;
    }

    private LinearLayout panelRoot() {
        LinearLayout l = new LinearLayout(mActivity);
        l.setOrientation(LinearLayout.VERTICAL);
        // Extra top padding so titles clear the floating sidebar button.
        l.setPadding(dp(18), dp(56), dp(18), dp(18));
        return l;
    }

    private TextView title(String s) {
        TextView t = text(s, 24, Color.WHITE);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private TextView subtitle(String s) {
        return text(s, 13, 0xFFAEAEB2);
    }

    private void selectNav(int index) {
        mSelectedNav = index;
        refreshNavColors();
    }

    private boolean isDarkTheme() {
        try {
            return ThemeUtils.shouldEnableDarkTheme(mActivity, NightMode.getAppNightMode().getName());
        } catch (Exception e) {
            return (mActivity.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        }
    }

    private void refreshNavColors() {
        View[] rows = {mNavTerminal, mNavChroot, mNavStore, mNavTheme};
        TextView[] labels = {mNavTerminalLabel, mNavChrootLabel, mNavStoreLabel, mNavThemeLabel};
        boolean dark = isDarkTheme();
        int normal = dark ? Color.WHITE : 0xFF1C1C1E;
        int sub = dark ? 0xFFAEAEB2 : 0xFF6E6E73;
        for (int i = 0; i < rows.length; i++) {
            if (rows[i] != null) {
                rows[i].setBackground(i == mSelectedNav
                    ? rounded((accent() & 0x00FFFFFF) | 0x4D000000, 14) : null);
            }
            if (labels[i] != null) {
                labels[i].setTextColor(i == mSelectedNav ? accent() : normal);
            }
        }
        if (mDrawerTitle != null) mDrawerTitle.setTextColor(normal);
        if (mDrawerSubtitle != null) mDrawerSubtitle.setTextColor(sub);
        if (mSessionsLabel != null) mSessionsLabel.setTextColor(sub);
    }

    private void closeDrawer() {
        if (mDrawerLayout != null) mDrawerLayout.closeDrawers();
    }

    /** Back from a Chroot/Store/Theme panel returns to the Terminal tab. */
    public boolean handleBackPressed() {
        if (mContainer != null && mContainer.getVisibility() == View.VISIBLE) {
            showTerminal();
            return true;
        }
        return false;
    }

    private void setPanel(View panel) {
        mContainer.removeAllViews();
        if (panel == null) {
            mContainer.setVisibility(View.GONE);
            if (mSidebarButton != null) mSidebarButton.bringToFront();
            return;
        }
        mContainer.setVisibility(View.VISIBLE);
        mContainer.bringToFront();
        if (mSidebarButton != null) mSidebarButton.bringToFront();
        mContainer.addView(panel);
        springIn(mContainer);
    }

    // ---- navigation ----------------------------------------------------------

    public void showTerminal() {
        selectNav(0);
        setPanel(null);
    }

    public void showChroot() {
        selectNav(1);
        LinearLayout root = panelRoot();
        root.addView(title("Chroot Manager"));
        root.addView(subtitle(ChrootManager.containersRoot(mActivity).getAbsolutePath()));
        root.addView(subtitle("Linux containers run with su + chroot."));

        LinearLayout actions = rowButtons();
        addRowButton(actions, button("Import Local", 0xFF3A3A3C, Color.WHITE),
            () -> mHost.pickRootfsImport());
        addRowButton(actions, button("Native Shell", 0xFF3A3A3C, Color.WHITE),
            () -> {
                showTerminal();
                mHost.newNativeSession();
            });
        addRowButton(actions, accentButton("Refresh"), this::showChroot);
        root.addView(actions);

        List<ChrootManager.Container> containers = ChrootManager.list(mActivity);
        if (containers.isEmpty()) {
            TextView empty = text("\nNo containers yet.\nDownload one from the Store tab "
                + "or import a rootfs tarball from /sdcard.", 14, 0xFFAEAEB2);
            root.addView(empty);
        }
        for (ChrootManager.Container c : containers) {
            root.addView(containerCard(c));
        }
        setPanel(panelScroll(root));
    }

    private View containerCard(ChrootManager.Container c) {
        LinearLayout card = card();
        TextView name = text(c.name, 17, Color.WHITE);
        name.setTypeface(Typeface.DEFAULT_BOLD);
        card.addView(name);
        String status = (c.mounted ? "● Mounted" : "○ Unmounted")
            + (c.isDefault ? "  ·  Default boot" : "");
        card.addView(text(status, 12, c.mounted ? 0xFF30D158 : 0xFFAEAEB2));
        card.addView(text(c.path(), 11, 0xFF8E8E93));
        TextView sizeView = text("…", 11, 0xFF8E8E93);
        card.addView(sizeView);
        new Thread(() -> {
            long size = ChrootManager.dirSize(c.dir);
            long sizeValue = size;
            mActivity.runOnUiThread(() -> {
                if (sizeView.isAttachedToWindow()) {
                    sizeView.setText(ChrootManager.formatSize(sizeValue));
                }
            });
        }).start();

        LinearLayout row = rowButtons();
        addRowButton(row, accentButton("Mount & Enter"), () -> mHost.enterChroot(c));
        addRowButton(row, button("Unmount", 0xFF3A3A3C, Color.WHITE), () -> unmount(c));
        addRowButton(row, button(c.isDefault ? "Default ✓" : "Default", 0xFF3A3A3C, Color.WHITE), () -> {
            ChrootManager.setDefault(mActivity, c.name);
            toast(c.name + " is now the default boot container");
            showChroot();
        });
        card.addView(row);

        LinearLayout row2 = rowButtons();
        addRowButton(row2, button("Backup .tar.gz", 0xFF3A3A3C, Color.WHITE), () -> backup(c));
        addRowButton(row2, button("Delete", 0xFFFF375F, Color.WHITE), () -> confirmDelete(c));
        card.addView(row2);
        return card;
    }

    private void unmount(ChrootManager.Container c) {
        new Thread(() -> {
            if (!c.mounted) {
                mActivity.runOnUiThread(() -> toast(c.name + " is not mounted"));
                return;
            }
            int rc = ChrootManager.runSu(ChrootManager.safeUnmountCommand(c.dir), 60);
            mActivity.runOnUiThread(() -> {
                toast(rc == 0 ? "Unmounted " + c.name : "umount exited " + rc);
                showChroot();
            });
        }).start();
    }

    private void backup(ChrootManager.Container c) {
        new Thread(() -> {
            File base = mActivity.getExternalFilesDir(null);
            if (base == null) base = mActivity.getCacheDir();
            File dir = new File(base, "backups");
            dir.mkdirs();
            File out = new File(dir, c.name + ".tar.gz");
            int rc = ChrootManager.runSu(ChrootManager.backupCommand(c, out), 600);
            mActivity.runOnUiThread(() ->
                toast(rc == 0 ? "Backup saved: " + out.getAbsolutePath()
                    : "Backup failed (exit " + rc + ")"));
        }).start();
    }

    private void confirmDelete(ChrootManager.Container c) {
        new AlertDialog.Builder(mActivity)
            .setTitle("Delete " + c.name + "?")
            .setMessage("This permanently removes the container files.")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Delete", (d, w) -> {
                new Thread(() -> {
                    int rc = ChrootManager.runSu(ChrootManager.deleteCommand(c), 600);
                    if (c.name.equals(ChrootManager.getDefaultName(mActivity))) {
                        ChrootManager.setDefault(mActivity, null);
                    }
                    mActivity.runOnUiThread(() -> {
                        toast(rc == 0 ? "Deleted " + c.name : "delete exited " + rc);
                        showChroot();
                    });
                }).start();
            }).show();
    }

    // ---- store ---------------------------------------------------------------

    public void showStore() {
        selectNav(2);
        LinearLayout root = panelRoot();
        root.addView(title("Distro Store"));
        root.addView(subtitle("github.com/nopvi/rootfs releases"));

        mStoreStatus = text("Loading releases…", 13, 0xFFAEAEB2);
        root.addView(mStoreStatus);

        mStoreProgress = new ProgressBar(mActivity, null, android.R.attr.progressBarStyleHorizontal);
        mStoreProgress.setMax(100);
        mStoreProgress.setVisibility(View.GONE);
        LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pLp.setMargins(0, dp(10), 0, dp(10));
        mStoreProgress.setLayoutParams(pLp);
        root.addView(mStoreProgress);

        LinearLayout actions = rowButtons();
        addRowButton(actions, accentButton("Refresh"), () -> {
            mStoreLoaded = false;
            fetchStore();
        });
        addRowButton(actions, button("Import Local Rootfs", 0xFF3A3A3C, Color.WHITE),
            () -> mHost.pickRootfsImport());
        root.addView(actions);

        mStoreList = new LinearLayout(mActivity);
        mStoreList.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams lLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lLp.setMargins(0, dp(14), 0, 0);
        mStoreList.setLayoutParams(lLp);
        root.addView(mStoreList);

        setPanel(panelScroll(root));
        if (!mStoreLoaded) fetchStore();
        else if (mStoreStatus != null) mStoreStatus.setText("nopvi/rootfs releases");
    }

    private void fetchStore() {
        if (mStoreStatus != null) mStoreStatus.setText("Loading releases…");
        GithubRootfsStore.fetch(new GithubRootfsStore.FetchCallback() {
            @Override
            public void onSuccess(List<GithubRootfsStore.Asset> assets) {
                mStoreLoaded = true;
                if (mStoreStatus != null) {
                    mStoreStatus.setText(assets.isEmpty()
                        ? "No rootfs assets found in nopvi/rootfs releases."
                        : assets.size() + " rootfs asset(s) from nopvi/rootfs");
                }
                if (mStoreList != null) {
                    mStoreList.removeAllViews();
                    for (GithubRootfsStore.Asset a : assets) {
                        mStoreList.addView(storeCard(a));
                    }
                }
            }

            @Override
            public void onError(String message) {
                if (mStoreStatus != null) mStoreStatus.setText("Failed to load: " + message);
            }
        });
    }

    private View storeCard(GithubRootfsStore.Asset a) {
        LinearLayout card = card();
        TextView name = text(a.name, 15, Color.WHITE);
        name.setTypeface(Typeface.DEFAULT_BOLD);
        card.addView(name);
        card.addView(text(a.tag + " · " + ChrootManager.formatSize(a.size), 12, 0xFFAEAEB2));
        if (a.body != null && !a.body.trim().isEmpty()) {
            TextView body = text(a.body.trim(), 12, 0xFF8E8E93);
            body.setMaxLines(3);
            body.setEllipsize(android.text.TextUtils.TruncateAt.END);
            card.addView(body);
        }
        LinearLayout row = rowButtons();
        addRowButton(row, accentButton("Download & Install"), () -> downloadAndInstall(a));
        card.addView(row);
        return card;
    }

    private void downloadAndInstall(GithubRootfsStore.Asset a) {
        File dir = new File(mActivity.getCacheDir(), "rootfs-downloads");
        dir.mkdirs();
        File dest = new File(dir, a.name);
        if (mStoreProgress != null) {
            mStoreProgress.setVisibility(View.VISIBLE);
            mStoreProgress.setProgress(0);
        }
        if (mStoreStatus != null) mStoreStatus.setText("Downloading " + a.name + "…");
        GithubRootfsStore.download(a, dest, new GithubRootfsStore.ProgressCallback() {
            @Override
            public void onProgress(int percent, long downloaded, long total) {
                if (mStoreProgress != null) mStoreProgress.setProgress(percent);
                if (mStoreStatus != null) {
                    mStoreStatus.setText("Downloading " + a.name + "  " + percent + "% ("
                        + ChrootManager.formatSize(downloaded) + ")");
                }
            }

            @Override
            public void onDone(String error) {
                if (error != null) {
                    if (mStoreStatus != null) mStoreStatus.setText("Download failed: " + error);
                    if (mStoreProgress != null) mStoreProgress.setVisibility(View.GONE);
                    return;
                }
                if (mStoreStatus != null) mStoreStatus.setText("Extracting with tar (su)…");
                GithubRootfsStore.install(mActivity, dest,
                    ChrootManager.sanitizeName(a.name),
                    (err, container) -> {
                        if (mStoreProgress != null) mStoreProgress.setVisibility(View.GONE);
                        if (err != null || container == null) {
                            if (mStoreStatus != null) {
                                mStoreStatus.setText("Install failed: " + err);
                            }
                        } else {
                            if (mStoreStatus != null) {
                                mStoreStatus.setText("Installed " + container.name
                                    + " — open the Chroot tab to mount it.");
                            }
                            toast("Installed " + container.name);
                        }
                    });
            }
        });
    }

    /** Called by the activity after a local rootfs import finishes extracting. */
    public void onLocalImportDone(String containerName) {
        toast(containerName != null ? "Imported " + containerName : "Import failed");
        showChroot();
    }

    // ---- theme / appearance ----------------------------------------------------

    public void showTheme() {
        selectNav(3);
        LinearLayout root = panelRoot();
        root.addView(title("Appearance"));
        root.addView(subtitle("Wallpaper, blur, accent and night mode."));

        LinearLayout wpRow = rowButtons();
        addRowButton(wpRow, accentButton("Choose Wallpaper"), () -> mHost.pickWallpaper());
        addRowButton(wpRow, button("Clear", 0xFF3A3A3C, Color.WHITE), () -> {
            new File(mActivity.getFilesDir(), "wallpaper.img").delete();
            mPrefs.edit().remove("wallpaper").apply();
            loadWallpaper();
            applyWallpaperSettings();
        });
        root.addView(wpRow);

        root.addView(sliderBlock("Wallpaper Blur",
            mPrefs.getInt("blur", 8), 25, value -> {
                mPrefs.edit().putInt("blur", value).apply();
                applyWallpaperSettings();
            }));
        root.addView(sliderBlock("Background Dimming",
            mPrefs.getInt("dim", 35), 85, value -> {
                mPrefs.edit().putInt("dim", value).apply();
                applyWallpaperSettings();
            }));
        root.addView(sliderBlock("Terminal Opacity",
            mPrefs.getInt("opacity", 88), 100, value -> {
                int v = Math.max(45, value);
                mPrefs.edit().putInt("opacity", v).apply();
                applyWallpaperSettings();
            }));

        TextView accentLabel = text("Accent Color", 15, Color.WHITE);
        accentLabel.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams aLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        aLp.setMargins(0, dp(16), 0, dp(8));
        accentLabel.setLayoutParams(aLp);
        root.addView(accentLabel);

        LinearLayout accents = rowButtons();
        for (int i = 0; i < ACCENTS.length; i++) {
            final int color = ACCENTS[i];
            Button b = button(ACCENT_NAMES[i], color, Color.WHITE);
            final int idx = i;
            addRowButton(accents, b, () -> {
                applyAccent(color);
                toast(ACCENT_NAMES[idx] + " accent applied");
                showTheme();
            });
        }
        root.addView(accents);

        TextView modeLabel = text("Mode", 15, Color.WHITE);
        modeLabel.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams mLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mLp.setMargins(0, dp(16), 0, dp(8));
        modeLabel.setLayoutParams(mLp);
        root.addView(modeLabel);

        LinearLayout modes = rowButtons();
        addRowButton(modes, button("Dark", 0xFF3A3A3C, Color.WHITE),
            () -> AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES));
        addRowButton(modes, button("Light", 0xFF3A3A3C, Color.WHITE),
            () -> AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO));
        addRowButton(modes, button("Auto", 0xFF3A3A3C, Color.WHITE),
            () -> AppCompatDelegate.setDefaultNightMode(
                AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM));
        root.addView(modes);

        setPanel(panelScroll(root));
    }

    private interface SliderCallback { void apply(int value); }

    private View sliderBlock(String label, int initial, int max,
                             SliderCallback onChange) {
        LinearLayout block = new LinearLayout(mActivity);
        block.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(14), 0, 0);
        block.setLayoutParams(lp);
        TextView t = text(label + "  " + initial, 14, Color.WHITE);
        SeekBar bar = new SeekBar(mActivity);
        bar.setMax(max);
        bar.setProgress(initial);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                t.setText(label + "  " + progress);
                onChange.apply(progress);
            }

            @Override
            public void onStartTrackingTouch(SeekBar sb) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar sb) {
            }
        });
        block.addView(t);
        block.addView(bar);
        return block;
    }

    public void applyAccent(int color) {
        mPrefs.edit().putInt("accent", color).apply();
        refreshNavColors();
    }

    // ---- wallpaper -------------------------------------------------------------

    public File wallpaperFile() {
        return new File(mActivity.getFilesDir(), "wallpaper.img");
    }

    public void loadWallpaper() {
        File f = wallpaperFile();
        if (!f.exists() || f.length() == 0) {
            if (mWallpaper != null) {
                mWallpaper.setImageDrawable(null);
                mWallpaper.setVisibility(View.GONE);
            }
            if (mDim != null) mDim.setVisibility(View.GONE);
            return;
        }
        new Thread(() -> {
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(f.getAbsolutePath(), opts);
            int sample = 1;
            while (opts.outWidth / (sample * 2) > 1080 && opts.outHeight / (sample * 2) > 1080) {
                sample *= 2;
            }
            opts.inJustDecodeBounds = false;
            opts.inSampleSize = sample;
            final Bitmap bmp = BitmapFactory.decodeFile(f.getAbsolutePath(), opts);
            mActivity.runOnUiThread(() -> {
                if (bmp != null && mWallpaper != null) {
                    mWallpaper.setImageBitmap(bmp);
                    mWallpaper.setVisibility(View.VISIBLE);
                    if (mDim != null) mDim.setVisibility(View.VISIBLE);
                }
                applyWallpaperSettings();
            });
        }).start();
    }

    public void applyWallpaperSettings() {
        int blur = mPrefs.getInt("blur", 8);
        int dim = mPrefs.getInt("dim", 35);
        int opacity = mPrefs.getInt("opacity", 88);
        if (mWallpaper != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            // Android 12+ RenderEffect blur; older versions simply skip the effect.
            mWallpaper.setRenderEffect(blur > 0
                ? RenderEffect.createBlurEffect((float) blur, (float) blur, Shader.TileMode.CLAMP) : null);
        }
        if (mDim != null) mDim.setAlpha(dim / 100f);
        if (mTerminalView != null) mTerminalView.setAlpha(Math.max(45, opacity) / 100f);
    }
}
