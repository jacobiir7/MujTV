package cz.mujtv.launcher;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.media.tv.TvContract;
import android.media.tv.TvInputInfo;
import android.media.tv.TvInputManager;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * MůjTV – domovská obrazovka ve stylu Apple TV pro TCL / Google TV.
 *
 * Nahoře hodiny a tlačítka (při fokusu zbělají – jako tvOS), pod tím velký náhled
 * vybrané aplikace, dock s pevnými aplikacemi (Kodi, Prime Video, YouTube, Oneplay, Twitch)
 * a mřížka ostatních. Dlaždice se při fokusu zvednou, dostanou stín a lesk a ukáže se název.
 */
public class MainActivity extends Activity {

    // ------------------------------------------------------------ pevné aplikace v docku

    private static final class Pinned {
        final String name, hint;
        final String[] pkgs;
        final int color;
        Pinned(String name, int color, String hint, String... pkgs) {
            this.name = name; this.color = color; this.hint = hint; this.pkgs = pkgs;
        }
    }

    /** Pořadí = pořadí v docku. Další balíčky jsou alternativy (jiná verze téže aplikace). */
    private static final Pinned[] PINNED = {
            new Pinned("Kodi", 0xFF17B2E7, "kodi", "org.xbmc.kodi"),
            new Pinned("Prime Video", 0xFF00A8E1, "prime video",
                    "com.amazon.amazonvideo.livingroom", "com.amazon.avod.thirdpartyclient"),
            new Pinned("YouTube", 0xFFFF0033, "youtube",
                    "com.google.android.youtube.tv", "com.google.android.youtube.googletv"),
            new Pinned("Oneplay", 0xFF7B3FF2, "oneplay", "net.cme.voyo.cz"),
            new Pinned("Twitch", 0xFF9146FF, "twitch", "tv.twitch.android.app", "tv.twitch.android.viewer"),
    };

    // ------------------------------------------------------------ témata

    private static final String[] THEME_NAMES = {"Půlnoc", "Oceán", "Grafit", "Les", "Západ slunce"};
    private static final int[][] THEMES = {
            {0xFF0B0D17, 0xFF161B2F},
            {0xFF04131F, 0xFF0A2A3F},
            {0xFF0E0E10, 0xFF1D1D20},
            {0xFF07140D, 0xFF12301E},
            {0xFF1A0B12, 0xFF3A1626},
    };

    private static final class App {
        String pkg, label;
        ComponentName component;
        Drawable banner, icon;
        int color;
        boolean installed = true;
        Pinned pinned;
    }

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Map<String, App> apps = new LinkedHashMap<>();
    private SharedPreferences prefs;
    private String appsSignature = "";

    private FrameLayout root;
    private View glow;
    private TextView clock, date, greeting, netButton, shelfTitle, shelfHint;
    private ImageView shelfImage;
    private TextView shelfLetter;
    private LinearLayout dock;
    private GridLayout grid;

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            updateClock();
            updateNetwork();
            handler.postDelayed(this, 15_000);
        }
    };

    // ------------------------------------------------------------ lifecycle

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("mujtv", MODE_PRIVATE);
        buildUi();
        loadApps();
        render();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!computeSignature().equals(appsSignature)) {
            loadApps();
            render();
        }
        handler.removeCallbacks(tick);
        handler.post(tick);
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(tick);
    }

    @Override
    public void onBackPressed() {
        if (dock.getChildCount() > 0) dock.getChildAt(0).requestFocus();
    }

    // ------------------------------------------------------------ pomocné

    private int dp(float v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private int[] theme() {
        int t = prefs.getInt("theme", 0);
        return THEMES[Math.max(0, Math.min(t, THEMES.length - 1))];
    }

    private Set<String> prefSet(String key) {
        return new HashSet<>(prefs.getStringSet(key, Collections.emptySet()));
    }

    private void putSet(String key, Set<String> v) {
        prefs.edit().putStringSet(key, v).apply();
    }

    private List<String> prefList(String key) {
        String s = prefs.getString(key, "");
        List<String> out = new ArrayList<>();
        for (String p : s.split(",")) if (!p.isEmpty()) out.add(p);
        return out;
    }

    private void putList(String key, List<String> v) {
        prefs.edit().putString(key, String.join(",", v)).apply();
    }

    // ------------------------------------------------------------ UI kostra

    private void buildUi() {
        root = new FrameLayout(this);

        glow = new View(this);
        FrameLayout.LayoutParams glp = new FrameLayout.LayoutParams(dp(760), dp(560));
        glp.leftMargin = -dp(160);
        glp.topMargin = dp(30);
        root.addView(glow, glp);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setClipChildren(false);
        root.addView(scroll, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(64), dp(32), dp(64), dp(56));
        content.setClipChildren(false);
        content.setClipToPadding(false);
        scroll.addView(content, new ScrollView.LayoutParams(-1, -2));

        // hlavička
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setClipChildren(false);
        content.addView(header, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout timeCol = new LinearLayout(this);
        timeCol.setOrientation(LinearLayout.VERTICAL);
        greeting = text(16, 0xB3FFFFFF, false);
        clock = text(54, Color.WHITE, true);
        clock.setLetterSpacing(-0.02f);
        date = text(16, 0x99FFFFFF, false);
        timeCol.addView(greeting);
        timeCol.addView(clock);
        timeCol.addView(date);
        header.addView(timeCol, new LinearLayout.LayoutParams(0, -2, 1));

        header.addView(pill("Vstupy", v -> showInputs()));
        netButton = pill("Síť", v -> openSettings(Settings.ACTION_WIFI_SETTINGS, null));
        header.addView(netButton);
        header.addView(pill("Nastavení", v -> showLauncherSettings()));

        // horní polička
        LinearLayout shelf = new LinearLayout(this);
        shelf.setOrientation(LinearLayout.HORIZONTAL);
        shelf.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-1, dp(196));
        slp.topMargin = dp(18);
        content.addView(shelf, slp);

        FrameLayout shelfCard = new FrameLayout(this);
        round(shelfCard, dp(16));
        shelfCard.setElevation(dp(10));
        shelfImage = new ImageView(this);
        shelfCard.addView(shelfImage, new FrameLayout.LayoutParams(-1, -1));
        shelfLetter = text(64, Color.WHITE, true);
        shelfLetter.setGravity(Gravity.CENTER);
        shelfCard.addView(shelfLetter, new FrameLayout.LayoutParams(-1, -1));
        shelf.addView(shelfCard, new LinearLayout.LayoutParams(dp(320), dp(180)));

        LinearLayout shelfText = new LinearLayout(this);
        shelfText.setOrientation(LinearLayout.VERTICAL);
        shelfText.setPadding(dp(32), 0, 0, 0);
        shelfTitle = text(36, Color.WHITE, true);
        shelfHint = text(15, 0x99FFFFFF, false);
        shelfText.addView(shelfTitle);
        shelfText.addView(shelfHint);
        shelf.addView(shelfText, new LinearLayout.LayoutParams(0, -2, 1));

        // dock
        dock = new LinearLayout(this);
        dock.setOrientation(LinearLayout.HORIZONTAL);
        dock.setClipChildren(false);
        dock.setPadding(0, dp(14), 0, dp(6));
        content.addView(dock, new LinearLayout.LayoutParams(-1, -2));

        // jemná dělicí čára jako na Apple TV
        View line = new View(this);
        line.setBackgroundColor(0x1FFFFFFF);
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(-1, dp(1));
        llp.topMargin = dp(6);
        llp.bottomMargin = dp(10);
        content.addView(line, llp);

        grid = new GridLayout(this);
        grid.setClipChildren(false);
        content.addView(grid, new LinearLayout.LayoutParams(-1, -2));

        setContentView(root);
        applyTheme();
    }

    private void applyTheme() {
        int[] t = theme();
        root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{t[0], t[1]}));
        setGlow(0xFF7C9CFF);
    }

    private void setGlow(int color) {
        GradientDrawable g = new GradientDrawable();
        g.setGradientType(GradientDrawable.RADIAL_GRADIENT);
        g.setGradientRadius(dp(380));
        g.setColors(new int[]{(color & 0x00FFFFFF) | 0x59000000, 0x00000000});
        glow.setBackground(g);
    }

    private TextView text(float sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setTypeface(Typeface.create("sans-serif", bold ? Typeface.BOLD : Typeface.NORMAL));
        t.setSingleLine(true);
        return t;
    }

    /**
     * Tlačítko ve stylu tvOS: v klidu průsvitná šedá kapsle s bílým textem,
     * při fokusu bílá kapsle s černým textem, mírně zvětšená a se stínem.
     */
    private TextView pill(String label, View.OnClickListener click) {
        TextView b = text(16, Color.WHITE, true);
        b.setText(label);
        b.setFocusable(true);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(24), dp(11), dp(24), dp(11));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.leftMargin = dp(14);
        b.setLayoutParams(lp);
        b.setBackground(capsule(0x33FFFFFF));
        b.setOnFocusChangeListener((v, f) -> {
            b.setBackground(capsule(f ? 0xFFFFFFFF : 0x33FFFFFF));
            b.setTextColor(f ? 0xFF111111 : Color.WHITE);
            v.animate().scaleX(f ? 1.1f : 1f).scaleY(f ? 1.1f : 1f)
                    .translationZ(f ? dp(10) : 0).setDuration(180)
                    .setInterpolator(new DecelerateInterpolator()).start();
        });
        b.setOnClickListener(click);
        return b;
    }

    private GradientDrawable capsule(int color) {
        GradientDrawable d = new GradientDrawable();
        d.setCornerRadius(dp(40));
        d.setColor(color);
        return d;
    }

    private void round(View v, int radius) {
        v.setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View view, Outline o) {
                o.setRoundRect(0, 0, view.getWidth(), view.getHeight(), radius);
            }
        });
        v.setClipToOutline(true);
    }

    // ------------------------------------------------------------ data

    private String computeSignature() {
        StringBuilder sb = new StringBuilder();
        for (ResolveInfo ri : queryLaunchables()) sb.append(ri.activityInfo.packageName).append(',');
        return sb.toString();
    }

    private List<ResolveInfo> queryLaunchables() {
        PackageManager pm = getPackageManager();
        List<ResolveInfo> out = new ArrayList<>();
        out.addAll(pm.queryIntentActivities(
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER), 0));
        out.addAll(pm.queryIntentActivities(
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0));
        return out;
    }

    private void loadApps() {
        PackageManager pm = getPackageManager();
        apps.clear();
        List<App> list = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (ResolveInfo ri : queryLaunchables()) {
            String pkg = ri.activityInfo.packageName;
            if (pkg.equals(getPackageName()) || !seen.add(pkg)) continue;
            App a = new App();
            a.pkg = pkg;
            a.label = String.valueOf(ri.loadLabel(pm));
            a.component = new ComponentName(pkg, ri.activityInfo.name);
            a.banner = ri.activityInfo.loadBanner(pm);
            if (a.banner == null) a.banner = ri.activityInfo.applicationInfo.loadBanner(pm);
            a.icon = ri.loadIcon(pm);
            a.color = dominantColor(a.banner != null ? a.banner : a.icon);
            list.add(a);
        }
        Collections.sort(list, (x, y) -> x.label.compareToIgnoreCase(y.label));
        for (App a : list) apps.put(a.pkg, a);
        appsSignature = computeSignature();
    }

    /** Najde nainstalovanou verzi pevné aplikace (podle balíčku, jinak podle názvu). */
    private App resolvePinned(Pinned p) {
        for (String pkg : p.pkgs) if (apps.containsKey(pkg)) return apps.get(pkg);
        for (App a : apps.values())
            if (a.label.toLowerCase(Locale.ROOT).contains(p.hint)) return a;
        App missing = new App();
        missing.pkg = p.pkgs[0];
        missing.label = p.name;
        missing.color = p.color;
        missing.installed = false;
        missing.pinned = p;
        return missing;
    }

    /** Dock = pevné aplikace (kromě odebraných) + aplikace přidané uživatelem. */
    private List<App> dockApps() {
        Set<String> unpinned = prefSet("unpinned");
        for (App a : apps.values()) a.pinned = null;
        List<App> out = new ArrayList<>();
        for (Pinned p : PINNED) {
            if (unpinned.contains(p.name)) continue;
            App a = resolvePinned(p);
            a.pinned = p;
            out.add(a);
        }
        for (String pkg : prefList("extras")) if (apps.containsKey(pkg)) out.add(apps.get(pkg));
        return out;
    }

    private int dominantColor(Drawable d) {
        try {
            if (d == null) return 0xFF7C9CFF;
            Drawable c = d.getConstantState() != null ? d.getConstantState().newDrawable().mutate() : d;
            Bitmap bmp = Bitmap.createBitmap(12, 12, Bitmap.Config.ARGB_8888);
            c.setBounds(0, 0, 12, 12);
            c.draw(new Canvas(bmp));
            long r = 0, g = 0, b = 0, n = 0;
            for (int x = 0; x < 12; x++) for (int y = 0; y < 12; y++) {
                int p = bmp.getPixel(x, y);
                if (Color.alpha(p) < 128) continue;
                r += Color.red(p); g += Color.green(p); b += Color.blue(p); n++;
            }
            if (n == 0) return 0xFF7C9CFF;
            float[] hsv = new float[3];
            Color.RGBToHSV((int) (r / n), (int) (g / n), (int) (b / n), hsv);
            hsv[1] = Math.min(1f, hsv[1] * 1.4f + 0.15f);
            hsv[2] = Math.max(0.75f, hsv[2]);
            return Color.HSVToColor(hsv);
        } catch (Exception e) {
            return 0xFF7C9CFF;
        }
    }

    // ------------------------------------------------------------ vykreslení

    private void render() {
        dock.removeAllViews();
        grid.removeAllViews();
        int cols = prefs.getInt("cols", 6);
        grid.setColumnCount(cols);

        List<App> docked = dockApps();
        Set<String> inDock = new HashSet<>();
        for (App a : docked) {
            dock.addView(tile(a, dp(208), dp(117), true));
            inDock.add(a.pkg);
        }

        Set<String> hidden = prefSet("hidden");
        for (App a : apps.values()) {
            if (inDock.contains(a.pkg) || hidden.contains(a.pkg)) continue;
            grid.addView(tile(a, dp(168), dp(95), false));
        }

        View first = dock.getChildCount() > 0 ? dock.getChildAt(0)
                : grid.getChildCount() > 0 ? grid.getChildAt(0) : null;
        if (first != null) first.post(first::requestFocus);
    }

    /**
     * Dlaždice ve stylu Apple TV: zaoblená karta bez rámečku. Při fokusu se zvětší o 15 %,
     * zvedne se (stín), přes horní část přejede lesk a pod kartou se objeví název.
     */
    private View tile(App a, int w, int h, boolean inDock) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setFocusable(true);
        box.setClipChildren(false);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        ViewGroup.MarginLayoutParams lp = inDock
                ? new LinearLayout.LayoutParams(w, -2) : new GridLayout.LayoutParams();
        lp.width = w;
        lp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
        lp.setMargins(0, dp(8), dp(28), dp(4));
        box.setLayoutParams(lp);

        FrameLayout card = new FrameLayout(this);
        round(card, dp(12));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(a.installed ? 0xFF2A2C33 : a.color);
        card.setBackground(bg);
        card.setElevation(dp(2));
        box.addView(card, new LinearLayout.LayoutParams(w, h));

        if (!a.installed) {
            card.setAlpha(0.55f);
            TextView letter = text(24, Color.WHITE, true);
            letter.setText(a.label);
            letter.setGravity(Gravity.CENTER);
            card.addView(letter, new FrameLayout.LayoutParams(-1, -1));
            TextView tag = text(11, 0xE6FFFFFF, true);
            tag.setText("NAINSTALOVAT");
            tag.setLetterSpacing(0.1f);
            tag.setGravity(Gravity.CENTER);
            tag.setPadding(0, 0, 0, dp(8));
            card.addView(tag, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        } else if (a.banner != null) {
            ImageView img = new ImageView(this);
            img.setImageDrawable(a.banner);
            img.setScaleType(ImageView.ScaleType.CENTER_CROP);
            card.addView(img, new FrameLayout.LayoutParams(-1, -1));
        } else {
            // bez banneru: ikona na ploše v barvě aplikace (jako ikony na tvOS)
            bg.setColors(new int[]{a.color, darker(a.color)});
            bg.setOrientation(GradientDrawable.Orientation.TOP_BOTTOM);
            ImageView img = new ImageView(this);
            img.setImageDrawable(a.icon);
            img.setScaleType(ImageView.ScaleType.FIT_CENTER);
            card.addView(img, new FrameLayout.LayoutParams((int) (h * 0.55f), (int) (h * 0.55f), Gravity.CENTER));
        }

        // lesk – bílý přechod shora, viditelný jen při fokusu
        View sheen = new View(this);
        sheen.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0x4DFFFFFF, 0x0DFFFFFF, 0x00FFFFFF}));
        sheen.setAlpha(0f);
        card.addView(sheen, new FrameLayout.LayoutParams(-1, -1));

        TextView name = text(14, Color.WHITE, true);
        name.setText(a.label);
        name.setGravity(Gravity.CENTER);
        name.setAlpha(0f);
        name.setPadding(0, dp(12), 0, 0);
        box.addView(name, new LinearLayout.LayoutParams(-1, -2));

        box.setOnFocusChangeListener((v, f) -> {
            float s = f ? 1.15f : 1f;
            card.animate().scaleX(s).scaleY(s).translationZ(f ? dp(28) : 0)
                    .setDuration(200).setInterpolator(new DecelerateInterpolator()).start();
            if (!a.installed) card.animate().alpha(f ? 1f : 0.55f).setDuration(200).start();
            sheen.animate().alpha(f ? 1f : 0f).setDuration(200).start();
            name.animate().alpha(f ? 1f : 0f).translationY(f ? h * 0.075f : 0).setDuration(200).start();
            if (f) showOnShelf(a);
        });
        box.setOnClickListener(v -> { if (a.installed) launch(a); else openStore(a.pkg); });
        box.setOnLongClickListener(v -> { showTileMenu(a); return true; });
        box.setOnKeyListener((v, code, ev) -> {
            if (code == KeyEvent.KEYCODE_MENU && ev.getAction() == KeyEvent.ACTION_UP) {
                showTileMenu(a);
                return true;
            }
            return false;
        });
        return box;
    }

    private int darker(int c) {
        float[] hsv = new float[3];
        Color.colorToHSV(c, hsv);
        hsv[2] *= 0.6f;
        return Color.HSVToColor(hsv);
    }

    private void showOnShelf(App a) {
        shelfTitle.setText(a.label);
        shelfLetter.setText("");
        if (!a.installed) {
            shelfImage.setImageDrawable(null);
            shelfImage.setBackgroundColor(a.color);
            shelfLetter.setText(a.label.substring(0, 1));
            shelfHint.setText("Není nainstalováno · OK otevře Obchod Play");
        } else if (a.banner != null) {
            shelfImage.setImageDrawable(a.banner);
            shelfImage.setScaleType(ImageView.ScaleType.CENTER_CROP);
            shelfImage.setBackground(null);
            shelfHint.setText("OK spustit · podržet OK = možnosti");
        } else {
            shelfImage.setImageDrawable(a.icon);
            shelfImage.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
            shelfImage.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[]{a.color, darker(a.color)}));
            shelfHint.setText("OK spustit · podržet OK = možnosti");
        }
        setGlow(a.color);
    }

    // ------------------------------------------------------------ akce

    private void launch(App a) {
        try {
            Intent i = new Intent(Intent.ACTION_MAIN);
            i.setComponent(a.component);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
            startActivity(i);
        } catch (Exception e) {
            Intent i = getPackageManager().getLeanbackLaunchIntentForPackage(a.pkg);
            if (i == null) i = getPackageManager().getLaunchIntentForPackage(a.pkg);
            if (i != null) startActivity(i);
            else toast("Aplikaci nelze spustit");
        }
    }

    private void openStore(String pkg) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=" + pkg))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Exception e) {
            toast("Obchod Play není dostupný – nainstaluj " + pkg + " přes tools/install_apps.py");
        }
    }

    private void showTileMenu(App a) {
        List<String> extras = prefList("extras");
        boolean isPinned = a.pinned != null;
        boolean isExtra = extras.contains(a.pkg);
        List<String> items = new ArrayList<>();
        if (isPinned || isExtra) items.add("Odebrat z docku");
        else items.add("Přidat do docku");
        if (!isPinned && !isExtra) items.add("Skrýt aplikaci");
        if (a.installed) items.add("Informace o aplikaci");
        else items.add("Otevřít v Obchodě Play");

        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(a.label)
                .setItems(items.toArray(new String[0]), (d, which) -> {
                    String c = items.get(which);
                    if (c.equals("Odebrat z docku")) {
                        if (isPinned) {
                            Set<String> u = prefSet("unpinned");
                            u.add(a.pinned.name);
                            putSet("unpinned", u);
                        } else {
                            extras.remove(a.pkg);
                            putList("extras", extras);
                        }
                    } else if (c.equals("Přidat do docku")) {
                        if (dockApps().size() >= 7) { toast("Dock pojme max. 7 aplikací"); return; }
                        extras.add(a.pkg);
                        putList("extras", extras);
                    } else if (c.equals("Skrýt aplikaci")) {
                        Set<String> h = prefSet("hidden");
                        h.add(a.pkg);
                        putSet("hidden", h);
                    } else if (c.startsWith("Informace")) {
                        openSettings(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + a.pkg));
                        return;
                    } else {
                        openStore(a.pkg);
                        return;
                    }
                    render();
                })
                .show();
    }

    private void showInputs() {
        try {
            TvInputManager tim = (TvInputManager) getSystemService(Context.TV_INPUT_SERVICE);
            List<TvInputInfo> inputs = tim != null ? tim.getTvInputList() : Collections.emptyList();
            List<String> labels = new ArrayList<>();
            List<Uri> uris = new ArrayList<>();
            for (TvInputInfo info : inputs) {
                labels.add(String.valueOf(info.loadLabel(this)));
                uris.add(info.isPassthroughInput()
                        ? TvContract.buildChannelUriForPassthroughInput(info.getId())
                        : TvContract.buildChannelsUriForInput(info.getId()));
            }
            if (labels.isEmpty()) { toast("Televize nehlásí žádné vstupy"); return; }
            new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                    .setTitle("Vstupy")
                    .setItems(labels.toArray(new String[0]), (d, w) -> {
                        try {
                            startActivity(new Intent(Intent.ACTION_VIEW, uris.get(w)));
                        } catch (Exception e) {
                            toast("Vstup nelze otevřít – použij tlačítko Source na ovladači");
                        }
                    })
                    .show();
        } catch (Exception e) {
            toast("Vstupy nejsou dostupné");
        }
    }

    private void showLauncherSettings() {
        int t = prefs.getInt("theme", 0);
        int cols = prefs.getInt("cols", 6);
        String[] items = {
                "Téma: " + THEME_NAMES[t],
                "Sloupců v mřížce: " + cols,
                "Zobrazit skryté aplikace (" + prefSet("hidden").size() + ")",
                "Obnovit výchozí dock",
                "Nastavení televize",
        };
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("MůjTV")
                .setItems(items, (d, w) -> {
                    switch (w) {
                        case 0:
                            prefs.edit().putInt("theme", (t + 1) % THEMES.length).apply();
                            applyTheme();
                            showLauncherSettings();
                            break;
                        case 1:
                            prefs.edit().putInt("cols", cols >= 7 ? 4 : cols + 1).apply();
                            render();
                            showLauncherSettings();
                            break;
                        case 2:
                            prefs.edit().remove("hidden").apply();
                            render();
                            break;
                        case 3:
                            prefs.edit().remove("unpinned").remove("extras").apply();
                            render();
                            break;
                        case 4:
                            openSettings(Settings.ACTION_SETTINGS, null);
                            break;
                    }
                })
                .show();
    }

    private void openSettings(String action, Uri data) {
        try {
            Intent i = new Intent(action);
            if (data != null) i.setData(data);
            startActivity(i);
        } catch (Exception e) {
            try { startActivity(new Intent(Settings.ACTION_SETTINGS)); }
            catch (Exception ignored) { toast("Nastavení nelze otevřít"); }
        }
    }

    // ------------------------------------------------------------ hodiny, síť

    private void updateClock() {
        Date now = new Date();
        Locale cz = new Locale("cs", "CZ");
        clock.setText(new SimpleDateFormat("HH:mm", cz).format(now));
        String d = new SimpleDateFormat("EEEE d. MMMM", cz).format(now);
        date.setText(d.substring(0, 1).toUpperCase(cz) + d.substring(1));
        int h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        greeting.setText(h < 5 ? "Dobrou noc" : h < 10 ? "Dobré ráno" : h < 12 ? "Dobré dopoledne"
                : h < 18 ? "Dobré odpoledne" : h < 22 ? "Dobrý večer" : "Dobrou noc");
    }

    private void updateNetwork() {
        String label = "Offline";
        try {
            ConnectivityManager cm = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
            NetworkCapabilities nc = cm.getNetworkCapabilities(cm.getActiveNetwork());
            if (nc != null) {
                if (nc.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) label = "Ethernet";
                else if (nc.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) label = "Wi-Fi";
                else label = "Online";
            }
        } catch (Exception ignored) { }
        netButton.setText(label);
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }
}
