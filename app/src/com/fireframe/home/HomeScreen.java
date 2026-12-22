package com.fireframe.home;

import android.animation.ObjectAnimator;
import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.view.WindowManager;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

// The whole home screen as one view. MainActivity shows it as an app; HomeService shows the same view
// as an overlay the instant Amazon's home screen opens, because Fire OS holds app launches back for
// 5 seconds after the Home button.
public class HomeScreen extends FrameLayout {
    // The dock when nothing is saved yet: these, in order, if installed, topped up to six with other apps.
    static final String[] DEFAULT_DOCK = {
        "com.netflix.ninja",
        "com.amazon.firetv.youtube", "com.google.android.youtube.tv",
        "com.disney.disneyplus",
        "com.hulu.plus", "com.hulu.livingroomplus",
        "com.crunchyroll.crunchyroid",
        "com.amazon.firebat", "com.amazon.amazonvideo.livingroom",
        "com.wbd.stream", "com.hbo.hbonow",
        "com.apple.atve.amazon.appletv", "com.apple.atve.androidtv.appletv",
        "com.cbs.ott", "com.plexapp.android", "com.spotify.tv.android",
    };

    // White logos in assets/logos. Apps without one show their own icon in grey.
    static final Map<String, String> LOGOS = new HashMap<>();
    static {
        String[][] m = {
            {"com.netflix.ninja", "netflix"},
            {"com.amazon.firebat", "primevideo"}, {"com.amazon.amazonvideo.livingroom", "primevideo"},
            {"com.amazon.firetv.youtube", "youtube"}, {"com.google.android.youtube.tv", "youtube"},
            {"com.amazon.firetv.youtube.tv", "youtube"}, {"com.google.android.youtube.tvunplugged", "youtube"},
            {"io.gh.reisxd.tizentube.cobalt", "youtube"}, {"io.gh.reisxd.tizentube", "youtube"},
            {"com.liskovsoft.smarttubetv", "youtube"}, {"com.liskovsoft.smarttubetv.beta", "youtube"},
            {"com.crunchyroll.crunchyroid", "crunchyroll"},
            {"com.wbd.stream", "max"}, {"com.hbo.hbonow", "hbo"},
            {"com.apple.atve.amazon.appletv", "appletv"}, {"com.apple.atve.androidtv.appletv", "appletv"},
            {"com.cbs.ott", "paramountplus"}, {"com.plexapp.android", "plex"},
            {"com.spotify.tv.android", "spotify"},
            {"tv.twitch.android.viewer", "twitch"}, {"tv.twitch.android.app", "twitch"},
            {"com.tubitv", "tubi"}, {"com.tubitv.ott", "tubi"},
            {"org.jellyfin.androidtv", "jellyfin"}, {"org.xbmc.kodi", "kodi"},
        };
        for (String[] e : m) LOGOS.put(e[0], e[1]);
    }

    static final Map<String, Integer> COLORS = new HashMap<>();
    static {
        COLORS.put("netflix", 0xFFB80710);
        COLORS.put("youtube", 0xFFE00000);
        COLORS.put("crunchyroll", 0xFFE8650A);
        COLORS.put("hbo", 0xFF3B1A9E);
        COLORS.put("max", 0xFF3B1A9E);
        COLORS.put("spotify", 0xFF17813F);
        COLORS.put("twitch", 0xFF7A3BE8);
        COLORS.put("plex", 0xFFA87408);
        COLORS.put("primevideo", 0xFF0B74B8);
        COLORS.put("paramountplus", 0xFF0A55E0);
        COLORS.put("tubi", 0xFF6A12D8);
        COLORS.put("jellyfin", 0xFF7A52B8);
        COLORS.put("kodi", 0xFF127FAE);
        COLORS.put("appletv", 0xFF3A3A3E);
    }

    // Other home screens, and Fire OS internals that list themselves as apps, never show up.
    static final Set<String> HIDDEN = new HashSet<>(Arrays.asList(
        HomeService.AMAZON_HOME, "com.google.android.tvlauncher", "com.google.android.apps.tv.launcherx",
        "com.google.android.leanbacklauncher",
        "com.amazon.ftv.profilepicker", "com.amazon.ftv.screensaver", "com.amazon.ssm",
        "com.amazon.vizzini.ftvcds", "com.android.providers.downloads.ui"));

    // Bundled wallpapers (assets/wallpapers) and the credit shown when one is picked.
    static final String[][] WALLPAPERS = {
        {"dusk", "Dusk"},
        {"midnight", "Midnight"},
        {"ember", "Ember"},
        {"lagoon", "Lagoon"},
        {"graphite", "Graphite"},
        {"aurora", "Aurora over Antarctica  ·  ISS Expedition 40, NASA"},
        {"citylights", "City lights under an aurora  ·  ISS Expedition 58, NASA"},
        {"earthrise", "Earthrise  ·  Apollo 17, NASA"},
        {"southernlights", "Aurora over the South Pacific  ·  ISS Expedition 67, NASA"},
        {"sunrise", "Sunrise over the horizon  ·  ISS Expedition 40, NASA"},
    };
    static final String CUSTOM = "custom";

    final DecelerateInterpolator ease = new DecelerateInterpolator(2f);
    final Map<String, Bitmap> logoCache = new HashMap<>();
    final List<ViewGroup> layers = new ArrayList<>();

    SharedPreferences prefs;
    PackageManager pm;
    int screenW, screenH;
    float s;
    Typeface light, medium, semibold;
    FrameLayout root, base;
    ImageView wallView;
    GlassView glass;
    HorizontalScrollView scroller;
    LinearLayout dockRow, dockTools;
    TextView caption, clock, date, weather, playing;
    GlassView playingCard;
    FrameLayout playingTile;
    ImageView playingArt, playingButton;
    static String pausedHere;

    // "Now playing": the media session of whatever app is playing, if FireFrame's notification
    // listener is enabled (fireframe.sh install). Without it this stays hidden.
    android.media.session.MediaSessionManager sessions;
    android.media.session.MediaController playingController;
    final android.media.session.MediaController.Callback playingChanged = new android.media.session.MediaController.Callback() {
        @Override public void onMetadataChanged(android.media.MediaMetadata m) { showPlaying(); }
        @Override public void onPlaybackStateChanged(android.media.session.PlaybackState s) { showPlaying(); }
        @Override public void onSessionDestroyed() { watchSessions(null); }
    };
    final android.media.session.MediaSessionManager.OnActiveSessionsChangedListener sessionsChanged =
            new android.media.session.MediaSessionManager.OnActiveSessionsChangedListener() {
        @Override public void onActiveSessionsChanged(List<android.media.session.MediaController> list) { watchSessions(list); }
    };

    // TextClock stops ticking in an overlay window, so the time is kept here: updated on the minute.
    final Runnable tick = new Runnable() {
        @Override public void run() {
            java.util.Date now = new java.util.Date();
            clock.setText(android.text.format.DateFormat.format(
                    android.text.format.DateFormat.is24HourFormat(ctx) ? "H:mm" : "h:mm", now));
            date.setText(android.text.format.DateFormat.format(android.text.format.DateFormat.getBestDateTimePattern(
                    java.util.Locale.getDefault(), "EEEEdMMMM"), now));
            String w = Weather.line(ctx);
            weather.setText(w);
            weather.setVisibility(w.isEmpty() ? GONE : VISIBLE);
            Weather.refresh(ctx, this);
            removeCallbacks(this);
            postDelayed(this, 60000 - System.currentTimeMillis() % 60000);
        }
    };
    Bitmap blur;
    List<String> dock = new ArrayList<>();
    boolean appsChanged;
    String shownWallpaper;
    static int dockVersion;
    static int lastDock; // the dock app last focused, in either copy
    int seenDockVersion = -1;
    static int photoVersion; // bumped when fireframe.sh wallpaper sends a new photo
    int seenPhotoVersion;

    // The wallpaper and its blur, shared by the app and the overlay so they're decoded once.
    static String cachedKey;
    static Bitmap cachedPhoto, cachedBlur;

    final BroadcastReceiver timeChanged = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { tick.run(); }
    };

    final BroadcastReceiver packagesChanged = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            if (i.getData() != null) Glyphs.forget(i.getData().getSchemeSpecificPart()); // an update may bring a new icon
            appsChanged = true;
            if (hasWindowFocus() && layers.isEmpty()) buildDock();
        }
    };

    final Context ctx;

    HomeScreen(Context c) {
        super(c);
        ctx = c;
        prefs = ctx.getSharedPreferences("fireframe", Context.MODE_PRIVATE);
        pm = ctx.getPackageManager();
        DisplayMetrics dm = new DisplayMetrics();
        ((WindowManager) ctx.getSystemService(Context.WINDOW_SERVICE)).getDefaultDisplay().getRealMetrics(dm);
        screenW = Math.max(dm.widthPixels, dm.heightPixels);
        screenH = Math.min(dm.widthPixels, dm.heightPixels);
        s = screenW / 1920f; // laid out at 1920x1080, scaled to the real screen
        medium = Typeface.createFromAsset(ctx.getAssets(), "fonts/Inter-Medium.ttf");
        semibold = Typeface.createFromAsset(ctx.getAssets(), "fonts/Inter-SemiBold.ttf");
        light = Typeface.createFromAsset(ctx.getAssets(), "fonts/Inter-Light.otf");

        root = this;
        root.setBackgroundColor(0xFF000000);
        wallView = new ImageView(ctx);
        wallView.setScaleType(ImageView.ScaleType.CENTER_CROP);
        root.addView(wallView, new FrameLayout.LayoutParams(-1, -1));
        View scrim = new View(ctx);
        scrim.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[] {0x80000000, 0x40000000, 0}));
        root.addView(scrim, new FrameLayout.LayoutParams(-1, px(480)));
        // A soft shadow behind the clock, so it reads on any photo, and one under the dock.
        GradientDrawable corner = new GradientDrawable();
        corner.setGradientType(GradientDrawable.RADIAL_GRADIENT);
        corner.setColors(new int[] {0x80000000, 0x4D000000, 0x1A000000, 0});
        corner.setGradientCenter(0.5f, 0.25f);
        corner.setGradientRadius(px(900));
        View cornerView = new View(ctx);
        cornerView.setBackground(corner);
        root.addView(cornerView, new FrameLayout.LayoutParams(-1, -1));
        View floor = new View(ctx);
        floor.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP, new int[] {0x66000000, 0x1A000000, 0}));
        root.addView(floor, new FrameLayout.LayoutParams(-1, px(520), Gravity.BOTTOM));

        base = new FrameLayout(ctx);
        base.setClipChildren(false); // lets the focused dock name hang below the glass
        root.addView(base, new FrameLayout.LayoutParams(-1, -1));

        clock = new TextView(ctx);
        style(clock, 260, light);
        clock.setLetterSpacing(-0.03f);
        clock.setGravity(Gravity.CENTER_HORIZONTAL);
        clock.setShadowLayer(px(24), 0, px(2), 0x59000000);
        base.addView(clock, at(0, 92, 1920, -2));

        LinearLayout line = new LinearLayout(ctx);
        line.setGravity(Gravity.CENTER_HORIZONTAL);
        date = new TextView(ctx);
        style(date, 36, medium);
        date.setShadowLayer(px(14), 0, px(1), 0x99000000);
        line.addView(date);
        weather = new TextView(ctx);
        style(weather, 36, medium);
        weather.setAlpha(0.8f);
        weather.setPadding(px(30), 0, 0, 0);
        weather.setShadowLayer(px(14), 0, px(1), 0x99000000);
        line.addView(weather);
        base.addView(line, at(0, 410, 1920, -2));

        playingCard = new GlassView(ctx, 52, 0x2E000000);
        playingTile = focusTile(52, 1f);
        playingArt = new ImageView(ctx);
        playingArt.setScaleType(ImageView.ScaleType.CENTER_CROP);
        rounded(playingArt, 38);
        playingTile.addView(playingArt, at(14, 14, 76, 76));
        playing = new TextView(ctx);
        style(playing, 27, medium);
        playing.setSingleLine(true);
        playing.setEllipsize(TextUtils.TruncateAt.END);
        playing.setGravity(Gravity.CENTER_VERTICAL);
        playingTile.addView(playing, at(112, 0, 380, 104));
        playingButton = new ImageView(ctx);
        playingTile.addView(playingButton, at(532, 32, 40, 40));
        playingTile.setOnClickListener(v -> togglePlaying());
        playingCard.addView(playingTile, new FrameLayout.LayoutParams(-1, -1));
        playingCard.setVisibility(GONE);
        base.addView(playingCard, at(660, 596, 600, 104));

        caption = new TextView(ctx);
        style(caption, 22, medium);
        caption.setAlpha(0);
        caption.setShadowLayer(px(10), 0, px(1), 0x80000000);
        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.RIGHT);
        clp.topMargin = px(56);
        clp.rightMargin = px(140);
        base.addView(caption, clp);

        // The dock: a frosted glass bar, its apps scrolling sideways inside it, then all apps and settings.
        // Corners concentric with the app tiles inside, as Apple does.
        glass = new GlassView(ctx, 62, 0x2E000000);
        glass.setClipChildren(false); // the focused app's name hangs just below the glass
        scroller = new HorizontalScrollView(ctx);
        scroller.setHorizontalScrollBarEnabled(false);
        scroller.setOverScrollMode(View.OVER_SCROLL_NEVER);
        scroller.setPadding(px(DOCK_PAD), px(DOCK_PAD), 0, px(DOCK_PAD));
        scroller.setClipToPadding(false);
        dockRow = new LinearLayout(ctx);
        dockRow.setClipChildren(false); // focused tiles grow a little past the row
        scroller.setClipChildren(false);
        scroller.addView(dockRow, new FrameLayout.LayoutParams(-2, -1));
        glass.addView(scroller);
        dockTools = new LinearLayout(ctx);
        dockTools.setClipChildren(false);
        dockTools.setGravity(Gravity.CENTER_VERTICAL);
        View divider = new View(ctx);
        divider.setBackgroundColor(0x40FFFFFF);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(px(2), px(90));
        dlp.setMargins(px(11), 0, px(11), 0);
        dockTools.addView(divider, dlp);
        addTool("grid_view", "All apps", this::openDrawer);
        View last = addTool("settings", "Settings", this::openSettingsMenu);
        last.setNextFocusRightId(last.getId());
        glass.addView(dockTools);
        base.addView(glass);

        showWallpaper(wallpaperKey());
        buildDock();
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        IntentFilter f = new IntentFilter();
        f.addAction(Intent.ACTION_PACKAGE_ADDED);
        f.addAction(Intent.ACTION_PACKAGE_REMOVED);
        f.addAction(Intent.ACTION_PACKAGE_CHANGED);
        f.addDataScheme("package");
        ctx.registerReceiver(packagesChanged, f);
        IntentFilter time = new IntentFilter(Intent.ACTION_TIME_CHANGED); // the TV syncs its clock after boot
        time.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        ctx.registerReceiver(timeChanged, time);
        tick.run();
        try {
            sessions = (android.media.session.MediaSessionManager) ctx.getSystemService(Context.MEDIA_SESSION_SERVICE);
            android.content.ComponentName listener = new android.content.ComponentName(ctx, NowPlaying.class);
            sessions.addOnActiveSessionsChangedListener(sessionsChanged, listener);
            watchSessions(sessions.getActiveSessions(listener));
        } catch (Exception e) {
            sessions = null; // the notification listener isn't enabled
        }
    }

    // Follows the session that's playing, else the first one.
    void watchSessions(List<android.media.session.MediaController> list) {
        if (list == null && sessions != null) {
            try {
                list = sessions.getActiveSessions(new android.content.ComponentName(ctx, NowPlaying.class));
            } catch (Exception e) {
                list = null;
            }
        }
        android.media.session.MediaController pick = null;
        if (list != null) for (android.media.session.MediaController m : list) {
            android.media.session.PlaybackState st = m.getPlaybackState();
            if (pick == null || (st != null && st.getState() == android.media.session.PlaybackState.STATE_PLAYING)) pick = m;
        }
        if (playingController != null) playingController.unregisterCallback(playingChanged);
        playingController = pick;
        if (pick != null) pick.registerCallback(playingChanged, new android.os.Handler(android.os.Looper.getMainLooper()));
        showPlaying();
    }

    void showPlaying() {
        android.media.session.MediaController m = playingController;
        android.media.session.PlaybackState st = m == null ? null : m.getPlaybackState();
        android.media.MediaMetadata md = m == null ? null : m.getMetadata();
        boolean on = isPlaying(st);
        if (on) pausedHere = null;
        String title = md == null ? null : md.getString(android.media.MediaMetadata.METADATA_KEY_TITLE);
        if (st == null || title == null || title.isEmpty() || !(on || m.getPackageName().equals(pausedHere))) {
            playingCard.setVisibility(GONE);
            return;
        }
        String artist = md.getString(android.media.MediaMetadata.METADATA_KEY_ARTIST);
        if (artist == null) artist = md.getString(android.media.MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE);
        android.text.SpannableStringBuilder text = new android.text.SpannableStringBuilder(title);
        if (artist != null && !artist.isEmpty()) {
            text.append("   ").append(artist);
            text.setSpan(new android.text.style.ForegroundColorSpan(0xB3FFFFFF), title.length(), text.length(), 0);
        }
        playing.setText(text);
        Bitmap art = md.getBitmap(android.media.MediaMetadata.METADATA_KEY_ALBUM_ART);
        if (art == null) art = md.getBitmap(android.media.MediaMetadata.METADATA_KEY_ART);
        if (art == null) art = md.getBitmap(android.media.MediaMetadata.METADATA_KEY_DISPLAY_ICON);
        if (art != null) playingArt.setImageBitmap(art);
        else {
            try {
                playingArt.setImageDrawable(pm.getApplicationIcon(m.getPackageName()));
            } catch (PackageManager.NameNotFoundException e) {
                playingArt.setImageDrawable(null);
            }
        }
        playingButton.setImageBitmap(bitmap(on ? "ui/pause.png" : "ui/play.png"));
        boolean canToggle = (st.getActions() & (android.media.session.PlaybackState.ACTION_PLAY_PAUSE
                | (on ? android.media.session.PlaybackState.ACTION_PAUSE : android.media.session.PlaybackState.ACTION_PLAY))) != 0;
        playingButton.setVisibility(canToggle ? VISIBLE : GONE);
        playingTile.setFocusable(canToggle);
        playingCard.setVisibility(VISIBLE);
    }

    static boolean isPlaying(android.media.session.PlaybackState st) {
        return st != null && st.getState() == android.media.session.PlaybackState.STATE_PLAYING;
    }

    void togglePlaying() {
        android.media.session.MediaController m = playingController;
        if (m == null) return;
        if (isPlaying(m.getPlaybackState())) {
            pausedHere = m.getPackageName();
            m.getTransportControls().pause();
        } else m.getTransportControls().play();
    }

    @Override
    protected void onDetachedFromWindow() {
        ctx.unregisterReceiver(packagesChanged);
        ctx.unregisterReceiver(timeChanged);
        removeCallbacks(tick);
        if (sessions != null) sessions.removeOnActiveSessionsChangedListener(sessionsChanged);
        if (playingController != null) playingController.unregisterCallback(playingChanged);
        playingController = null;
        super.onDetachedFromWindow();
    }

    // fireframe.sh wallpaper starts the app with --es wallpaper custom (or a bundled name), and
    // --es from <photo in /data/local/tmp>: since Android 11 adb can't write into the app's folder.
    void applyExtras(Intent intent) {
        String w = intent == null ? null : intent.getStringExtra("wallpaper");
        String from = intent == null ? null : intent.getStringExtra("from");
        // "./fireframe.sh location <tv-ip> lat,lon[,name]" (or "auto") sets where the weather is for.
        String loc = intent == null ? null : intent.getStringExtra("location");
        if (loc != null) {
            Weather.setLocation(ctx, loc);
            tick.run();
        }
        // "./fireframe.sh dock <tv-ip> pkg1,pkg2,..." sets the dock in one go, in that order.
        String d = intent == null ? null : intent.getStringExtra("dock");
        if (d != null) {
            Map<String, String> apps = installed();
            List<String> next = new ArrayList<>();
            for (String p : d.split(",")) {
                p = p.trim();
                if (apps.containsKey(p) && !next.contains(p)) next.add(p);
            }
            if (!next.isEmpty()) {
                dock.clear();
                dock.addAll(next);
                saveDock();
            }
        }
        if (from != null && customWallpaper() != null) {
            try (InputStream in = new FileInputStream(from); OutputStream out = new FileOutputStream(customWallpaper())) {
                byte[] buf = new byte[65536];
                for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
            } catch (Exception e) {
                return;
            }
        }
        if (w == null || !choices().contains(w)) return;
        if (CUSTOM.equals(w)) { cachedKey = null; photoVersion++; } // a new photo under the same name
        prefs.edit().putString("wallpaper", w).apply();
    }

    // Called whenever this screen comes to the front: catch up on changes made by the other copy
    // (the app or the overlay) or by installs and uninstalls. reset: Home was pressed, so close any
    // menus and go back to the dock.
    void onShown(boolean reset) {
        Updater.check(ctx, () -> showCaption("FireFrame " + Updater.available(ctx) + " is out. Update it from Settings."));
        if (reset) while (!layers.isEmpty()) closeLayer();
        if (!wallpaperKey().equals(shownWallpaper) || seenPhotoVersion != photoVersion) showWallpaper(wallpaperKey());
        if ((appsChanged || seenDockVersion != dockVersion) && layers.isEmpty()) buildDock();
        if (!layers.isEmpty() || dockRow.getChildCount() == 0) return;
        View f = findFocus();
        // Both copies keep focus on the same dock app, so swapping one for the other can't be seen.
        if (reset || f == null || f.getParent() == dockRow) dockRow.getChildAt(Math.min(lastDock, dockRow.getChildCount() - 1)).requestFocus();
    }

    String wallpaperKey() {
        List<String> c = choices();
        String w = prefs.getString("wallpaper", c.get(0));
        return c.contains(w) ? w : c.get(0);
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        if (e.getKeyCode() == KeyEvent.KEYCODE_BACK) {
            if (e.getAction() == KeyEvent.ACTION_UP && !layers.isEmpty()) closeLayer();
            return true; // home screen: nothing behind it
        }
        return super.dispatchKeyEvent(e);
    }

    // ---- Apps ----

    // Every app that can be opened, by name.
    Map<String, String> installed() {
        final Map<String, String> labels = new HashMap<>();
        for (String cat : new String[] {Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER}) {
            for (ResolveInfo r : pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(cat), 0)) {
                String p = r.activityInfo.packageName;
                if (!p.equals(ctx.getPackageName()) && !HIDDEN.contains(p) && !labels.containsKey(p))
                    labels.put(p, r.activityInfo.applicationInfo.loadLabel(pm).toString());
            }
        }
        List<String> names = new ArrayList<>(labels.keySet());
        Collections.sort(names, (a, b) -> labels.get(a).compareToIgnoreCase(labels.get(b)));
        Map<String, String> sorted = new LinkedHashMap<>();
        for (String p : names) sorted.put(p, labels.get(p));
        return sorted;
    }

    List<String> dockApps(Map<String, String> apps) {
        List<String> out = new ArrayList<>();
        String saved = prefs.getString("dock", null);
        if (saved != null) {
            for (String p : saved.split(",")) if (apps.containsKey(p)) out.add(p);
            return out;
        }
        for (String p : DEFAULT_DOCK) if (apps.containsKey(p) && !out.contains(p)) out.add(p);
        for (String p : apps.keySet()) {
            if (out.size() >= 6) break;
            if (!out.contains(p) && !isSystem(p)) out.add(p);
        }
        return out;
    }

    boolean isSystem(String p) {
        try {
            return (pm.getApplicationInfo(p, 0).flags & ApplicationInfo.FLAG_SYSTEM) != 0;
        } catch (PackageManager.NameNotFoundException e) {
            return true;
        }
    }

    void saveDock() {
        prefs.edit().putString("dock", TextUtils.join(",", dock)).apply();
        dockVersion++;
    }

    static final int DOCK_TILE = 154; // a 132 tile plus 11 around it
    static final int DOCK_PAD = 15;
    static final int DOCK_TOOLS = 24 + DOCK_TILE * 2 + DOCK_PAD;

    void buildDock() {
        appsChanged = false;
        seenDockVersion = dockVersion;
        Map<String, String> apps = installed();
        View focused = findFocus();
        int keep = focused != null && focused.getParent() == dockRow ? dockRow.indexOfChild(focused) : 0;
        dock = dockApps(apps);
        dockRow.removeAllViews();
        for (String p : dock) dockRow.addView(tile(p, apps.get(p), DOCK_TILE, DOCK_TILE, true), new LinearLayout.LayoutParams(px(DOCK_TILE), px(DOCK_TILE)));
        if (dock.isEmpty()) {
            View add = textTile("Add apps", 288, DOCK_TILE);
            add.setOnClickListener(this::openDrawer);
            dockRow.addView(add, new LinearLayout.LayoutParams(px(288), px(DOCK_TILE)));
        }
        // The glass hugs the apps, centred, like a Mac's dock; with lots of apps it fills the width and scrolls.
        int full = DOCK_PAD + (dock.isEmpty() ? 288 : dock.size() * DOCK_TILE);
        int w = Math.min(1748, full + DOCK_TOOLS), h = DOCK_TILE + DOCK_PAD * 2;
        int row = w - DOCK_TOOLS;
        scroller.setLayoutParams(at(0, 0, row, h));
        scroller.setClipBounds(row < full ? new android.graphics.Rect(0, -px(100), px(row), px(h + 200)) : null);
        dockTools.setLayoutParams(at(row, 0, DOCK_TOOLS, h));
        glass.setLayoutParams(at((1920 - w) / 2, 972 - h, w, h));
        if (layers.isEmpty()) dockRow.getChildAt(Math.min(keep, dockRow.getChildCount() - 1)).requestFocus();
    }

    void launch(final String p, String label) {
        // The Appstore's screens are Amazon's launcher on Fire OS 7: leave them alone until Home.
        if (p.equals(HomeService.APPSTORE)) {
            HomeService.pause(false);
            startApp(p);
            return;
        }
        // On the overlay, in the 5 seconds after Home, only Amazon's launcher can open apps right away.
        if (ctx instanceof HomeService) ((HomeService) ctx).launchThroughAmazon(label, () -> startApp(p), 0);
        else startApp(p);
    }

    void startApp(String p) {
        Intent i = pm.getLeanbackLaunchIntentForPackage(p);
        if (i == null) i = pm.getLaunchIntentForPackage(p);
        try {
            ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Exception e) {
            showCaption("Couldn't open that app");
        }
    }

    // ---- Tiles ----

    View tile(final String p, String label, int w, int h, final boolean inDock) {
        // Every app gets the same piece of glass with a white glyph on it: the bundled logo when
        // there is one, else a glyph made from the app's own icon.
        GlassChip chip = new GlassChip(inDock ? 36 : 30);
        FrameLayout t = focusTile(32, inDock ? 1.14f : 1.06f, chip);
        LinearLayout col = new LinearLayout(ctx);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER);
        FrameLayout glassTile = new FrameLayout(ctx);
        glassTile.setBackground(chip);
        ImageView icon = new ImageView(ctx);
        icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        String logo = LOGOS.get(p);
        if (logo != null) chip.color = COLORS.get(logo);
        else try { chip.color = Glyphs.color(p, pm.getApplicationIcon(p)); } catch (Exception ignored) {}
        int size = inDock ? 68 : 64;
        if (logo != null) {
            icon.setImageBitmap(logo(logo));
            size = inDock ? 78 : 72;
        } else {
            Bitmap g = null;
            try { g = Glyphs.of(p, pm.getApplicationIcon(p)); } catch (Exception ignored) {}
            if (g != null) icon.setImageBitmap(g);
            else {
                try { icon.setImageDrawable(pm.getApplicationIcon(p)); } catch (PackageManager.NameNotFoundException ignored) {}
                ColorMatrix grey = new ColorMatrix();
                grey.setSaturation(0);
                icon.setColorFilter(new ColorMatrixColorFilter(grey));
                rounded(icon, 16);
            }
        }
        glassTile.addView(icon, new FrameLayout.LayoutParams(px(size), px(size), Gravity.CENTER));
        int side = inDock ? 132 : 124;
        col.addView(glassTile, new LinearLayout.LayoutParams(px(side), px(side)));
        t.addView(col, new FrameLayout.LayoutParams(-1, -1));
        TextView name = tileName(chip, label, inDock);
        if (inDock) hangName(t, name);
        else {
            name.setMaxWidth(px(w - 36));
            LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(-2, -2);
            nlp.topMargin = px(14);
            col.addView(name, nlp);
        }

        t.setOnClickListener(v -> launch(p, label));
        t.setOnLongClickListener(v -> { appMenu(v, p, inDock); return true; });
        t.setOnKeyListener((v, k, e) -> {
            if (k != KeyEvent.KEYCODE_MENU) return false;
            if (e.getAction() == KeyEvent.ACTION_UP) appMenu(v, p, inDock);
            return true;
        });
        return t;
    }

    TextView tileName(GlassChip chip, String label, boolean onFocus) {
        TextView name = new TextView(ctx);
        style(name, 28, medium);
        name.setAlpha(onFocus ? 0 : 0.8f);
        chip.label = name;
        chip.labelOnFocus = onFocus; // tvOS shows only the focused app's name
        name.setSingleLine();
        name.setEllipsize(TextUtils.TruncateAt.END);
        name.setText(label);
        name.setGravity(Gravity.CENTER);
        return name;
    }

    // Below the glass rather than inside it, so the glass fits the tiles exactly.
    void hangName(FrameLayout t, TextView name) {
        t.setClipChildren(false);
        name.setShadowLayer(px(14), 0, px(1), 0xB3000000);
        name.setTranslationY(px(78));
        t.addView(name, new FrameLayout.LayoutParams(px(360), -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL));
    }

    View textTile(String text, int w, int h) {
        FrameLayout t = focusTile(32, 1.04f);
        TextView label = new TextView(ctx);
        style(label, 32, medium);
        label.setText(text);
        label.setGravity(Gravity.CENTER);
        t.addView(label, new FrameLayout.LayoutParams(-1, -1));
        return t;
    }

    // A focusable tile: a soft glass pill fades in behind it and it lifts slightly when focused.
    FrameLayout focusTile(int radius, final float lift) {
        return focusTile(radius, lift, null);
    }

    // With a chip, the chip lights up on focus instead of a pill appearing behind the whole tile.
    FrameLayout focusTile(int radius, final float lift, final GlassChip chip) {
        final FrameLayout t = new FrameLayout(ctx);
        t.setFocusable(true);
        t.setFocusableInTouchMode(true); // TVs have no touch; this just lets focus land after adb or a reboot
        t.setClickable(true);
        // The pill is the tile's background, so it never changes the tile's size.
        final GlassPill pill = new GlassPill(radius);
        pill.setAlpha(0);
        if (chip == null) t.setBackground(pill);
        t.setOnFocusChangeListener((v, has) -> {
            if (has && t.getParent() == dockRow) lastDock = dockRow.indexOfChild(t);
            boolean docked = t.getParent() == dockRow || t.getParent() == dockTools;
            if (docked) {
                if (has) {
                    moveSpot(t);
                    t.postDelayed(() -> { if (t.hasFocus()) moveSpot(t); }, 260); // after the dock scrolls
                } else {
                    t.post(() -> { if (glass.findFocus() == null) glass.spotTo(-1); });
                }
            }
            if (chip != null) chip.light(has);
            else ObjectAnimator.ofInt(pill, "alpha", pill.getAlpha(), has ? 255 : 0).setDuration(140).start();
            t.animate().scaleX(has ? lift : 1).scaleY(has ? lift : 1).translationY(has && docked ? -px(12) : 0).setDuration(180).setInterpolator(ease).start();
        });
        return t;
    }

    final int[] spotLoc = new int[2], glassLoc = new int[2];
    void moveSpot(View t) {
        t.getLocationInWindow(spotLoc);
        glass.getLocationInWindow(glassLoc);
        glass.spotTo(spotLoc[0] - glassLoc[0] + t.getWidth() / 2f);
    }

    View addTool(String asset, String label, View.OnClickListener click) {
        GlassChip chip = new GlassChip(36);
        chip.color = 0xFFFFFFFF;
        FrameLayout b = focusTile(32, 1.14f, chip);
        b.setId(View.generateViewId());
        FrameLayout glassTile = new FrameLayout(ctx);
        glassTile.setBackground(chip);
        chip.icon = new ImageView(ctx);
        chip.icon.setImageBitmap(bitmap("ui/" + asset + ".png"));
        glassTile.addView(chip.icon, new FrameLayout.LayoutParams(px(46), px(46), Gravity.CENTER));
        b.addView(glassTile, new FrameLayout.LayoutParams(px(132), px(132), Gravity.CENTER));
        hangName(b, tileName(chip, label, true));
        b.setOnClickListener(click);
        dockTools.addView(b, new LinearLayout.LayoutParams(px(DOCK_TILE), px(DOCK_TILE)));
        return b;
    }

    Bitmap logo(String name) {
        Bitmap b = logoCache.get(name);
        if (b == null) logoCache.put(name, b = bitmap("logos/" + name + ".png"));
        return b;
    }

    // ---- Menus and the app drawer ----

    interface Pick { void pick(int i); }

    void appMenu(View anchor, final String p, boolean inDock) {
        final int i = dock.indexOf(p);
        if (inDock) {
            menu(anchor, new String[] {"Move left", "Move right", "Remove from Home"}, which -> {
                if (which == 2) dock.remove(i);
                else {
                    int j = which == 0 ? i - 1 : i + 1;
                    if (j < 0 || j >= dock.size()) return;
                    Collections.swap(dock, i, j);
                }
                saveDock();
                buildDock();
                int at = which == 2 ? Math.min(i, dock.size() - 1) : (which == 0 ? i - 1 : i + 1);
                if (at >= 0 && at < dockRow.getChildCount()) dockRow.getChildAt(at).requestFocus();
            });
        } else {
            menu(anchor, new String[] {i >= 0 ? "Remove from Home" : "Add to Home", "App info"}, which -> {
                if (which == 1) {
                    start(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + p)));
                    return;
                }
                if (i >= 0) dock.remove(p); else dock.add(p);
                saveDock();
                buildDock();
                showCaption(i >= 0 ? "Removed from Home" : "Added to Home");
            });
        }
    }

    void openSettingsMenu(View anchor) {
        boolean amazon = isInstalled(HomeService.AMAZON_HOME);
        final List<String> items = new ArrayList<>(amazon ? Arrays.asList("Wallpaper", "Fire TV settings", "Amazon home screen") : Arrays.asList("Wallpaper", "TV settings"));
        final String update = Updater.available(ctx);
        if (update != null) items.add("Update to FireFrame " + update);
        menu(anchor, items.toArray(new String[0]), which -> {
            if (which == 0) openWallpaperMenu(anchor);
            else if (which == 1) {
                HomeService.pause(true);
                // Amazon's own settings screen. Settings.ACTION_SETTINGS goes through Amazon's home screen on Fire OS 7 and 8.
                if (!start(new Intent(Intent.ACTION_MAIN).addCategory("android.intent.category.LEANBACK_SETTINGS")
                        .setPackage(HomeService.AMAZON_HOME))) start(new Intent(Settings.ACTION_SETTINGS));
            } else if (update != null && which == items.size() - 1) {
                showCaption("Downloading FireFrame " + update + "…");
                Updater.install(ctx, () -> showCaption("Couldn't download the update. Check the Wi-Fi and try again."));
            } else {
                HomeService.pause(false);
                Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                        .setPackage(HomeService.AMAZON_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                if (!start(home)) showCaption("Amazon's home screen isn't available");
                else if (ctx instanceof Activity) ((Activity) ctx).finish();
            }
        });
    }

    void openWallpaperMenu(View anchor) {
        List<String> keys = choices();
        String[] names = new String[keys.size()];
        for (int i = 0; i < names.length; i++) names[i] = credit(keys.get(i)).split("  \u00B7  ")[0];
        menu(anchor, names, which -> setWallpaper(keys.get(which)));
    }

    boolean start(Intent i) {
        try {
            ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    boolean isInstalled(String p) {
        try { pm.getPackageInfo(p, 0); return true; } catch (PackageManager.NameNotFoundException e) { return false; }
    }

    // A small glass menu by the anchor. Back closes it.
    void menu(View anchor, String[] items, final Pick pick) {
        FrameLayout layer = new FrameLayout(ctx);
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xF0202024);
        bg.setCornerRadius(px(30));
        box.setBackground(bg);
        box.setPadding(px(10), px(10), px(10), px(10));
        View first = null;
        for (int i = 0; i < items.length; i++) {
            final int which = i;
            FrameLayout row = focusTile(22, 1f);
            TextView t = new TextView(ctx);
            style(t, 28, medium);
            t.setText(items[i]);
            t.setPadding(px(28), px(18), px(48), px(18));
            row.addView(t, new FrameLayout.LayoutParams(-2, -2));
            row.setOnClickListener(v -> { closeLayer(); pick.pick(which); });
            box.addView(row, new LinearLayout.LayoutParams(-1, -2));
            if (first == null) first = row;
        }
        box.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED);
        int[] loc = new int[2];
        anchor.getLocationInWindow(loc);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2, -2);
        lp.leftMargin = Math.max(px(40), Math.min(loc[0], screenW - box.getMeasuredWidth() - px(40)));
        int below = loc[1] + anchor.getHeight() + px(16);
        lp.topMargin = below + box.getMeasuredHeight() < screenH - px(40) ? below : Math.max(px(40), loc[1] - box.getMeasuredHeight() - px(16));
        layer.addView(box, lp);
        openLayer(layer, anchor, first);
    }

    void openDrawer(View anchor) {
        FrameLayout layer = new FrameLayout(ctx);
        layer.addView(new GlassView(ctx, 0, 0xA6000000), new FrameLayout.LayoutParams(-1, -1));
        TextView title = new TextView(ctx);
        style(title, 48, semibold);
        title.setText("Apps");
        layer.addView(title, at(140, 64, -2, -2));
        TextView hint = new TextView(ctx);
        style(hint, 24, medium);
        hint.setAlpha(0.6f);
        hint.setText("Hold OK or press Menu to add an app to Home");
        layer.addView(hint, at(140, 136, -2, -2));

        ScrollView sv = new ScrollView(ctx);
        sv.setVerticalScrollBarEnabled(false);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        sv.setClipToPadding(false);
        sv.setPadding(px(110), px(20), px(110), px(80));
        GridLayout grid = new GridLayout(ctx);
        grid.setClipChildren(false);
        grid.setColumnCount(6);
        Map<String, String> apps = installed();
        View first = null;
        for (Map.Entry<String, String> a : apps.entrySet()) {
            View t = tile(a.getKey(), a.getValue(), 270, 196, false);
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
            lp.width = px(270);
            lp.height = px(196);
            lp.setMargins(px(5), px(5), px(5), px(5));
            grid.addView(t, lp);
            if (first == null) first = t;
        }
        sv.addView(grid);
        FrameLayout.LayoutParams slp = new FrameLayout.LayoutParams(-1, -1);
        slp.topMargin = px(190);
        layer.addView(sv, slp);
        openLayer(layer, anchor, first);
    }

    // Layers stack over the home screen; only the top one can take focus.
    void openLayer(ViewGroup layer, View returnFocus, View focus) {
        layer.setTag(returnFocus);
        layer.setClickable(true);
        top().setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        layers.add(layer);
        root.addView(layer, new FrameLayout.LayoutParams(-1, -1));
        layer.setAlpha(0);
        layer.animate().alpha(1).setDuration(140).start();
        if (focus != null) focus.requestFocus();
    }

    void closeLayer() {
        ViewGroup layer = layers.remove(layers.size() - 1);
        root.removeView(layer);
        top().setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
        View back = (View) layer.getTag();
        if (back != null && back.isAttachedToWindow()) back.requestFocus();
        else if (layers.isEmpty() && dockRow.getChildCount() > 0) dockRow.getChildAt(0).requestFocus();
        if (layers.isEmpty() && appsChanged) buildDock();
        if (layers.isEmpty() && (ctx instanceof HomeService || ctx instanceof HomeWatcher)) HomeService.menusClosed();
    }

    ViewGroup top() {
        return layers.isEmpty() ? base : layers.get(layers.size() - 1);
    }

    // ---- Wallpaper ----

    File customWallpaper() {
        File dir = ctx.getExternalFilesDir(null); // wallpaper.sh pushes a photo here
        return dir == null ? null : new File(dir, "wallpaper.jpg");
    }

    List<String> choices() {
        List<String> c = new ArrayList<>();
        File f = customWallpaper();
        if (f != null && f.exists()) c.add(CUSTOM);
        for (String[] w : WALLPAPERS) c.add(w[0]);
        return c;
    }

    void setWallpaper(String key) {
        prefs.edit().putString("wallpaper", key).apply();
        showWallpaper(key);
        showCaption(credit(key));
    }

    String credit(String key) {
        for (String[] w : WALLPAPERS) if (w[0].equals(key)) return w[1];
        return "Your photo";
    }

    // Decoding a photo takes a moment on a Fire TV Stick, so it happens off the UI thread.
    void showWallpaper(final String key) {
        shownWallpaper = key;
        seenPhotoVersion = photoVersion;
        if (key.equals(cachedKey) && cachedPhoto != null) {
            wallView.setImageBitmap(cachedPhoto);
            blur = cachedBlur;
            invalidateGlass(root);
            return;
        }
        new Thread(() -> {
            Bitmap b = decode(key);
            if (b == null) b = decode(WALLPAPERS[0][0]);
            final Bitmap photo = b, soft = blurred(b);
            post(() -> {
                cachedKey = key;
                cachedPhoto = photo;
                cachedBlur = soft;
                wallView.setImageBitmap(photo);
                blur = soft;
                root.invalidate();
                invalidateGlass(root);
            });
        }).start();
    }

    void invalidateGlass(View v) {
        if (v instanceof GlassView) v.invalidate();
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) invalidateGlass(((ViewGroup) v).getChildAt(i));
    }

    Bitmap decode(String key) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            try (InputStream in = open(key)) { BitmapFactory.decodeStream(in, null, o); }
            o.inSampleSize = 1;
            while (o.outWidth / (o.inSampleSize * 2) >= screenW && o.outHeight / (o.inSampleSize * 2) >= screenH) o.inSampleSize *= 2;
            o.inJustDecodeBounds = false;
            try (InputStream in = open(key)) { return BitmapFactory.decodeStream(in, null, o); }
        } catch (Exception e) {
            return null;
        }
    }

    InputStream open(String key) throws Exception {
        return key.equals(CUSTOM) ? new FileInputStream(customWallpaper()) : ctx.getAssets().open("wallpapers/" + key + ".jpg");
    }

    // The frosted glass: the photo shrunk to 96 pixels wide and box-blurred. Drawn stretched, it reads as blur.
    static Bitmap blurred(Bitmap b) {
        int w = 96, h = Math.max(1, Math.round(96f * b.getHeight() / b.getWidth()));
        Bitmap mid = Bitmap.createScaledBitmap(b, w * 4, h * 4, true);
        Bitmap small = Bitmap.createScaledBitmap(mid, w, h, true);
        int[] a = new int[w * h], t = new int[w * h];
        small.getPixels(a, 0, w, 0, 0, w, h);
        for (int i = 0; i < 3; i++) {
            boxPass(a, t, h, w, w, 1, 3);
            boxPass(t, a, w, h, 1, w, 3);
        }
        return Bitmap.createBitmap(a, w, h, Bitmap.Config.ARGB_8888);
    }

    static void boxPass(int[] src, int[] dst, int lines, int len, int lineStep, int step, int r) {
        for (int l = 0; l < lines; l++) {
            int start = l * lineStep;
            for (int i = 0; i < len; i++) {
                int red = 0, green = 0, blue = 0, n = 0;
                for (int k = Math.max(0, i - r); k <= Math.min(len - 1, i + r); k++, n++) {
                    int c = src[start + k * step];
                    red += (c >> 16) & 255;
                    green += (c >> 8) & 255;
                    blue += c & 255;
                }
                dst[start + i * step] = 0xFF000000 | (red / n) << 16 | (green / n) << 8 | blue / n;
            }
        }
    }

    // Liquid glass, drawn once per layout (nothing animates, so it costs nothing while idle):
    // the blurred photo behind it, made brighter and more vivid like Apple's glass; a rim where the
    // photo is magnified a little, like the curved edge of a lens; a soft sheen from the top; and an
    // edge that catches light on the top left and bottom right.
    class GlassView extends FrameLayout {
        final float radius;
        final Paint photo = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        final Paint lens = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        final Paint tint = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint sheen = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
        final RectF rect = new RectF();
        final Path rim = new Path(), inner = new Path();
        final Matrix m = new Matrix(), lm = new Matrix();
        final int[] loc = new int[2];
        Bitmap shaderFor, lensFor;
        int sizedW = -1, sizedH = -1;
        final Paint spotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        float spot = -1, spotDrawn = -2; // the light over the focused app, in this view's x
        android.animation.ValueAnimator spotAnim;

        // Slides the light to x, or fades it out with x < 0.
        void spotTo(float x) {
            if (spotAnim != null) spotAnim.cancel();
            if (x < 0 || spot < 0) {
                spot = x;
                invalidate();
                return;
            }
            spotAnim = android.animation.ValueAnimator.ofFloat(spot, x).setDuration(220);
            spotAnim.setInterpolator(ease);
            spotAnim.addUpdateListener(a -> { spot = (float) a.getAnimatedValue(); invalidate(); });
            spotAnim.start();
        }

        GlassView(Context c, int radius, int tintColor) {
            super(c);
            this.radius = px(radius);
            tint.setColor(tintColor);
            ColorMatrix vivid = new ColorMatrix();
            vivid.setSaturation(1.6f);
            ColorMatrix lift = new ColorMatrix(new float[] {
                    1.08f, 0, 0, 0, 14, 0, 1.08f, 0, 0, 14, 0, 0, 1.08f, 0, 14, 0, 0, 0, 1, 0});
            vivid.postConcat(lift);
            photo.setColorFilter(new ColorMatrixColorFilter(vivid));
            lens.setColorFilter(new ColorMatrixColorFilter(vivid));
            lens.setAlpha(170);
            edge.setStyle(Paint.Style.STROKE);
            edge.setStrokeWidth(Math.max(1, px(1.6f)));
            glow.setStyle(Paint.Style.STROKE);
            glow.setStrokeWidth(Math.max(2, px(5)));
            setWillNotDraw(false);
        }

        void size(int w, int h) {
            sizedW = w;
            sizedH = h;
            sheen.setShader(new LinearGradient(0, 0, 0, h,
                    new int[] {0x2EFFFFFF, 0x0AFFFFFF, 0x00FFFFFF, 0x14000000}, new float[] {0, 0.35f, 0.6f, 1}, Shader.TileMode.CLAMP));
            edge.setShader(new LinearGradient(0, 0, w * 0.35f, h * 1.6f,
                    new int[] {0xB3FFFFFF, 0x1AFFFFFF, 0x14FFFFFF, 0x80FFFFFF}, new float[] {0, 0.3f, 0.7f, 1}, Shader.TileMode.CLAMP));
            glow.setShader(new LinearGradient(0, 0, 0, h,
                    new int[] {0x26FFFFFF, 0x00FFFFFF, 0x00FFFFFF, 0x12FFFFFF}, new float[] {0, 0.25f, 0.8f, 1}, Shader.TileMode.CLAMP));
            float band = Math.min(px(14), Math.min(w, h) / 6f);
            rim.reset();
            inner.reset();
            rim.addRoundRect(new RectF(0, 0, w, h), radius, radius, Path.Direction.CW);
            inner.addRoundRect(new RectF(band, band, w - band, h - band), Math.max(0, radius - band), Math.max(0, radius - band), Path.Direction.CW);
            rim.op(inner, Path.Op.DIFFERENCE);
        }

        @Override
        protected void onDraw(Canvas c) {
            int w = getWidth(), h = getHeight();
            if (w == 0 || h == 0) return;
            if (w != sizedW || h != sizedH) size(w, h);
            rect.set(0, 0, w, h);
            if (blur != null) {
                if (shaderFor != blur) {
                    photo.setShader(new BitmapShader(blur, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP));
                    shaderFor = blur;
                }
                // The rim bends the sharp photo, so lines in the wallpaper visibly curve at the edge.
                Bitmap sharp = cachedPhoto != null && blur == cachedBlur ? cachedPhoto : blur;
                if (lensFor != sharp) {
                    lens.setShader(new BitmapShader(sharp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP));
                    lensFor = sharp;
                }
                // Same centre-crop as the wallpaper, shifted to this view's place on screen.
                float k = Math.max((float) screenW / blur.getWidth(), (float) screenH / blur.getHeight());
                getLocationInWindow(loc);
                m.setScale(k, k);
                m.postTranslate((screenW - blur.getWidth() * k) / 2 - loc[0], (screenH - blur.getHeight() * k) / 2 - loc[1]);
                photo.getShader().setLocalMatrix(m);
                c.drawRoundRect(rect, radius, radius, photo);
                // The rim: the photo, magnified around the glass's centre.
                float ks = Math.max((float) screenW / lensFor.getWidth(), (float) screenH / lensFor.getHeight());
                lm.setScale(ks, ks);
                lm.postTranslate((screenW - lensFor.getWidth() * ks) / 2 - loc[0], (screenH - lensFor.getHeight() * ks) / 2 - loc[1]);
                lm.postScale(1.2f, 1.35f, w / 2f, h / 2f);
                lens.getShader().setLocalMatrix(lm);
                c.drawPath(rim, lens);
            }
            c.drawRoundRect(rect, radius, radius, tint);
            c.drawRoundRect(rect, radius, radius, sheen);
            if (spot >= 0) {
                if (spot != spotDrawn) {
                    spotPaint.setShader(new android.graphics.RadialGradient(spot, -h * 0.15f, h * 1.25f,
                            new int[] {0x30FFFFFF, 0x10FFFFFF, 0}, new float[] {0, 0.45f, 1}, Shader.TileMode.CLAMP));
                    spotDrawn = spot;
                }
                c.drawRoundRect(rect, radius, radius, spotPaint);
            }
            float g = glow.getStrokeWidth() / 2;
            rect.set(g, g, w - g, h - g);
            c.drawRoundRect(rect, radius - g, radius - g, glow);
            float e = edge.getStrokeWidth() / 2;
            rect.set(e, e, w - e, h - e);
            c.drawRoundRect(rect, radius - e, radius - e, edge);
        }
    }

    // An app's own piece of glass: faint at rest, filled with the app's color when focused.
    class GlassChip extends android.graphics.drawable.Drawable {
        final float radius;
        final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), edge = new Paint(Paint.ANTI_ALIAS_FLAG), solid = new Paint(Paint.ANTI_ALIAS_FLAG);
        final RectF rect = new RectF();
        float lit, shaded = -1;
        int sizedH = -1;
        TextView label;
        boolean labelOnFocus;
        int color;
        ImageView icon;
        android.animation.ValueAnimator anim;

        GlassChip(int radius) {
            this.radius = px(radius);
            edge.setStyle(Paint.Style.STROKE);
            edge.setStrokeWidth(Math.max(1, px(1.6f)));
        }

        void light(boolean on) {
            if (anim != null) anim.cancel();
            anim = android.animation.ValueAnimator.ofFloat(lit, on ? 1 : 0).setDuration(160);
            anim.addUpdateListener(a -> {
                lit = (float) a.getAnimatedValue();
                if (label != null) label.setAlpha(labelOnFocus ? lit : 0.8f + 0.2f * lit);
                if (icon != null) {
                    int v = Math.round(255 - 235 * lit);
                    icon.setColorFilter(0xFF000000 | v << 16 | v << 8 | v);
                }
                invalidateSelf();
            });
            anim.start();
        }

        int mix(int a, int b) {
            return Math.round(a + (b - a) * lit) << 24 | 0xFFFFFF;
        }

        @Override public void draw(Canvas c) {
            android.graphics.Rect b = getBounds();
            if (b.height() != sizedH || lit != shaded) {
                sizedH = b.height();
                shaded = lit;
                fill.setShader(new LinearGradient(0, 0, 0, sizedH,
                        new int[] {mix(0x26, 0x66), mix(0x14, 0x40), mix(0x0F, 0x33)}, new float[] {0, 0.5f, 1}, Shader.TileMode.CLAMP));
                edge.setShader(new LinearGradient(0, 0, b.width() * 0.3f, sizedH * 1.4f,
                        new int[] {mix(0x73, 0xE6), mix(0x14, 0x40), mix(0x40, 0xA6)}, null, Shader.TileMode.CLAMP));
            }
            rect.set(b);
            c.drawRoundRect(rect, radius, radius, fill);
            if (color != 0 && lit > 0) {
                solid.setColor(color);
                solid.setAlpha(Math.round(255 * lit));
                c.drawRoundRect(rect, radius, radius, solid);
            }
            float e = edge.getStrokeWidth() / 2;
            rect.inset(e, e);
            c.drawRoundRect(rect, radius - e, radius - e, edge);
        }

        @Override public void setAlpha(int a) {}
        @Override public void setColorFilter(android.graphics.ColorFilter f) {}
        @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
    }

    // The focus highlight: a small piece of clear glass, brighter than the dock, with a lit edge.
    class GlassPill extends android.graphics.drawable.Drawable {
        final float radius;
        final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), edge = new Paint(Paint.ANTI_ALIAS_FLAG);
        final RectF rect = new RectF();
        int alpha = 255, sizedH = -1;

        GlassPill(int radius) {
            this.radius = px(radius);
            edge.setStyle(Paint.Style.STROKE);
            edge.setStrokeWidth(Math.max(1, px(1.6f)));
        }

        @Override public void draw(Canvas c) {
            if (alpha == 0) return;
            android.graphics.Rect b = getBounds();
            if (b.height() != sizedH) {
                sizedH = b.height();
                fill.setShader(new LinearGradient(0, 0, 0, sizedH,
                        new int[] {0x52FFFFFF, 0x30FFFFFF, 0x26FFFFFF}, new float[] {0, 0.5f, 1}, Shader.TileMode.CLAMP));
                edge.setShader(new LinearGradient(0, 0, b.width() * 0.3f, sizedH * 1.4f,
                        new int[] {0xCCFFFFFF, 0x33FFFFFF, 0x99FFFFFF}, null, Shader.TileMode.CLAMP));
            }
            fill.setAlpha(alpha);
            edge.setAlpha(alpha);
            rect.set(b);
            c.drawRoundRect(rect, radius, radius, fill);
            float e = edge.getStrokeWidth() / 2;
            rect.inset(e, e);
            c.drawRoundRect(rect, radius - e, radius - e, edge);
        }

        @Override public void setAlpha(int a) { alpha = a; invalidateSelf(); }
        @Override public int getAlpha() { return alpha; }
        @Override public void setColorFilter(android.graphics.ColorFilter f) {}
        @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
    }

    // ---- Helpers ----

    void showCaption(String text) {
        caption.setText(text);
        caption.animate().cancel();
        caption.animate().alpha(1).setStartDelay(0).setDuration(160).withEndAction(() ->
                caption.animate().alpha(0).setStartDelay(2600).setDuration(400).start()).start();
    }

    Bitmap bitmap(String asset) {
        try (InputStream in = ctx.getAssets().open(asset)) {
            return BitmapFactory.decodeStream(in);
        } catch (Exception e) {
            return null;
        }
    }

    void rounded(View v, final int radius) {
        v.setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View view, Outline o) {
                o.setRoundRect(0, 0, view.getWidth(), view.getHeight(), px(radius));
            }
        });
        v.setClipToOutline(true);
    }

    void style(TextView t, float size, Typeface face) {
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(size));
        t.setTypeface(face);
        t.setTextColor(0xFFFFFFFF);
        t.setIncludeFontPadding(false);
    }

    FrameLayout.LayoutParams at(int x, int y, int w, int h) {
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(w < 0 ? w : px(w), h < 0 ? h : px(h));
        lp.gravity = Gravity.TOP | Gravity.LEFT;
        lp.leftMargin = px(x);
        lp.topMargin = px(y);
        return lp;
    }

    int px(float v) {
        return Math.round(v * s);
    }
}
