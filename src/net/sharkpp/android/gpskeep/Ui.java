package net.sharkpp.android.gpskeep;

import android.app.Activity;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.content.Intent;
import android.view.ViewGroup;
import android.text.InputType;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Small programmatic-UI helpers shared by the screens. */
public final class Ui {
    public static final int ACCENT = 0xFF00695C;
    public static final int INK = 0xFF212121;
    public static final int MUTED = 0xFF616161;
    public static final int CARD = 0xFFFFFFFF;
    public static final int PAGE = 0xFFECEFF1;
    public static final int WARN = 0xFFC62828;
    public static final int OK = 0xFF2E7D32;

    private Ui() {}

    public static int dp(Activity a, int v) {
        return Math.round(v * a.getResources().getDisplayMetrics().density);
    }

    public static TextView text(Activity a, String s, int sp, int color, boolean bold) {
        TextView tv = new TextView(a);
        tv.setText(s);
        tv.setTextSize(sp);
        tv.setTextColor(color);
        if (bold) tv.setTypeface(Typeface.DEFAULT_BOLD);
        return tv;
    }

    public static Button button(Activity a, String label, View.OnClickListener l) {
        Button b = new Button(a);
        b.setText(label);
        b.setAllCaps(false);
        b.setOnClickListener(l);
        return b;
    }

    public static LinearLayout card(Activity a) {
        LinearLayout card = new LinearLayout(a);
        card.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(CARD);
        bg.setCornerRadius(dp(a, 12));
        card.setBackground(bg);
        card.setPadding(dp(a, 14), dp(a, 12), dp(a, 14), dp(a, 12));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(a, 10);
        card.setLayoutParams(lp);
        return card;
    }

    public static LinearLayout row(Activity a) {
        LinearLayout row = new LinearLayout(a);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        return row;
    }

    public static LinearLayout.LayoutParams weight() {
        return new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
    }

    /** Scrollable page with hamburger drawer; returns the content column. */
    public static LinearLayout page(Activity a, String title) {
        FrameLayout root = new FrameLayout(a);
        root.setBackgroundColor(PAGE);

        LinearLayout main = new LinearLayout(a);
        main.setOrientation(LinearLayout.VERTICAL);

        LinearLayout bar = row(a);
        bar.setBackgroundColor(ACCENT);
        bar.setPadding(dp(a, 4), dp(a, 8), dp(a, 12), dp(a, 8));
        TextView t = text(a, title, 18, 0xFFFFFFFF, true);
        t.setLayoutParams(weight());
        // Drawer (built below) is toggled by the hamburger button.
        final View[] drawerRef = new View[2]; // scrim, panel
        Button burger = button(a, "\u2630", v -> toggleDrawer(a, drawerRef));
        burger.setTextColor(0xFFFFFFFF);
        burger.setTextSize(20);
        burger.setBackgroundColor(0x00000000);
        bar.addView(burger);
        bar.addView(t);
        main.addView(bar);

        ScrollView scroll = new ScrollView(a);
        LinearLayout content = new LinearLayout(a);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(a, 12), dp(a, 12), dp(a, 12), dp(a, 24));
        scroll.addView(content);
        main.addView(scroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        root.addView(main, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Scrim + drawer panel overlaying the content.
        View scrim = new View(a);
        scrim.setBackgroundColor(0x66000000);
        scrim.setVisibility(View.GONE);
        scrim.setOnClickListener(v -> toggleDrawer(a, drawerRef));
        root.addView(scrim, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout drawer = new LinearLayout(a);
        drawer.setOrientation(LinearLayout.VERTICAL);
        drawer.setBackgroundColor(CARD);
        drawer.setPadding(0, dp(a, 16), 0, dp(a, 16));
        drawer.setElevation(dp(a, 8));
        FrameLayout.LayoutParams dlp = new FrameLayout.LayoutParams(
                dp(a, 280), ViewGroup.LayoutParams.MATCH_PARENT);
        dlp.gravity = Gravity.START;
        drawer.setLayoutParams(dlp);
        drawer.setVisibility(View.GONE);
        buildDrawer(a, drawer, drawerRef);
        root.addView(drawer);

        drawerRef[0] = scrim;
        drawerRef[1] = drawer;
        a.setContentView(root);
        return content;
    }

    /** Kept for call sites that passed a back-button flag; drawer replaces it. */
    public static LinearLayout page(Activity a, String title, boolean back) {
        return page(a, title);
    }

    private static void toggleDrawer(Activity a, View[] drawerRef) {
        View scrim = drawerRef[0], drawer = drawerRef[1];
        if (drawer.getVisibility() == View.VISIBLE) {
            scrim.setVisibility(View.GONE);
            drawer.animate().translationX(-dp(a, 280)).setDuration(180)
                    .withEndAction(() -> drawer.setVisibility(View.GONE)).start();
        } else {
            drawer.setTranslationX(-dp(a, 280));
            drawer.setVisibility(View.VISIBLE);
            scrim.setVisibility(View.VISIBLE);
            drawer.animate().translationX(0).setDuration(180).start();
        }
    }

    private static void buildDrawer(Activity a, LinearLayout drawer, View[] drawerRef) {
        LinearLayout header = row(a);
        header.setPadding(dp(a, 16), dp(a, 4), dp(a, 16), dp(a, 12));
        ImageView icon = new ImageView(a);
        try { icon.setImageDrawable(a.getPackageManager()
                .getApplicationIcon(a.getPackageName())); } catch (Exception ignored) {}
        icon.setLayoutParams(new LinearLayout.LayoutParams(dp(a, 40), dp(a, 40)));
        header.addView(icon);
        TextView name = text(a, "GPSキープ", 18, INK, true);
        name.setPadding(dp(a, 12), 0, 0, 0);
        header.addView(name);
        drawer.addView(header);

        drawerItem(a, drawer, drawerRef, "ダッシュボード", MainActivity.class);
        drawerItem(a, drawer, drawerRef, "設定", SettingsActivity.class);
        drawerItem(a, drawer, drawerRef, "初期設定", SetupActivity.class);
        drawerItem(a, drawer, drawerRef, "バージョン情報", VersionActivity.class);
        if (Store.devMode(a)) {
            drawerItem(a, drawer, drawerRef, "デバッグ", DebugActivity.class);
        }
    }

    private static void drawerItem(Activity a, LinearLayout drawer, View[] drawerRef,
                                   String label, Class<?> target) {
        boolean current = a.getClass() == target;
        TextView item = text(a, label, 16, current ? ACCENT : INK, current);
        item.setPadding(dp(a, 20), dp(a, 14), dp(a, 16), dp(a, 14));
        if (current) item.setBackgroundColor(0xFFE0F2F1);
        item.setOnClickListener(v -> {
            if (current) { toggleDrawer(a, drawerRef); return; }
            Intent i = new Intent(a, target);
            if (target == MainActivity.class) {
                i.setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP
                        | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            }
            a.startActivity(i);
            if (!(a instanceof MainActivity)) a.finish();
        });
        drawer.addView(item);
    }

    /**
     * Numeric input per the shared rule: right-aligned, clearable while
     * focused, previous value restored on focus loss when left empty or
     * invalid/out of range, unit shown in grey inside the field.
     */
    public static EditText numericField(Activity a, LinearLayout parent, String label,
                                        String value, String unit, boolean decimal,
                                        double min, double max) {
        parent.addView(text(a, label, 14, INK, false));
        FrameLayout frame = new FrameLayout(a);
        EditText e = new EditText(a);
        e.setText(value);
        e.setInputType(InputType.TYPE_CLASS_NUMBER
                | (decimal ? InputType.TYPE_NUMBER_FLAG_DECIMAL : 0));
        e.setSingleLine(true);
        e.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        e.setSelectAllOnFocus(true);
        int unitPad = unit == null || unit.isEmpty() ? dp(a, 8) : dp(a, 36);
        e.setPadding(dp(a, 8), e.getPaddingTop(), unitPad, e.getPaddingBottom());
        e.setTag(new NumericState(value, min, max));
        e.setOnFocusChangeListener((v, hasFocus) -> {
            if (!hasFocus) restoreNumeric(e);
        });
        frame.addView(e, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        if (unit != null && !unit.isEmpty()) {
            TextView u = text(a, unit, 14, MUTED, false);
            FrameLayout.LayoutParams ulp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            ulp.gravity = Gravity.END | Gravity.CENTER_VERTICAL;
            ulp.rightMargin = dp(a, 10);
            u.setLayoutParams(ulp);
            frame.addView(u);
        }
        parent.addView(frame);
        return e;
    }

    private static final class NumericState {
        String previous;
        final double min, max;
        NumericState(String previous, double min, double max) {
            this.previous = previous; this.min = min; this.max = max;
        }
    }

    /** Validate a numeric field; restore the previous value if needed. */
    public static void restoreNumeric(EditText e) {
        Object tag = e.getTag();
        if (!(tag instanceof NumericState)) return;
        NumericState st = (NumericState) tag;
        String raw = e.getText().toString().trim();
        try {
            double v = Double.parseDouble(raw);
            if (Double.isNaN(v) || Double.isInfinite(v) || v < st.min || v > st.max) {
                throw new NumberFormatException();
            }
            st.previous = raw;
        } catch (NumberFormatException ex) {
            e.setText(st.previous);
        }
    }

    public static String fmtTime(long ms) {
        if (ms <= 0) return "—";
        return new SimpleDateFormat("HH:mm:ss", Locale.JAPAN).format(new Date(ms));
    }

    public static String fmtDateTime(long ms) {
        if (ms <= 0) return "—";
        return new SimpleDateFormat("M/d HH:mm:ss", Locale.JAPAN).format(new Date(ms));
    }

    /** 45秒 / 3分20秒 / 1時間5分 */
    public static String fmtDuration(long sec) {
        if (sec < 0) sec = 0;
        if (sec < 60) return sec + "秒";
        if (sec < 3600) {
            long m = sec / 60, s = sec % 60;
            return s == 0 ? m + "分" : m + "分" + s + "秒";
        }
        long h = sec / 3600, m = (sec % 3600) / 60;
        return m == 0 ? h + "時間" : h + "時間" + m + "分";
    }

    public static String fmtCoord(double lat, double lon) {
        return String.format(Locale.US, "%.6f, %.6f", lat, lon);
    }
}
