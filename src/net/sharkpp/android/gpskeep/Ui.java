package net.sharkpp.android.gpskeep;

import android.app.Activity;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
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

    /** Scrollable page with a title bar; returns the content column. */
    public static LinearLayout page(Activity a, String title, boolean back) {
        LinearLayout root = new LinearLayout(a);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(PAGE);

        LinearLayout bar = row(a);
        bar.setBackgroundColor(ACCENT);
        bar.setPadding(dp(a, 8), dp(a, 10), dp(a, 12), dp(a, 10));
        if (back) {
            Button b = button(a, "‹ 戻る", v -> a.finish());
            b.setTextColor(0xFFFFFFFF);
            b.setBackgroundColor(0x00000000);
            bar.addView(b);
        }
        TextView t = text(a, title, 18, 0xFFFFFFFF, true);
        t.setLayoutParams(weight());
        bar.addView(t);
        root.addView(bar);

        ScrollView scroll = new ScrollView(a);
        LinearLayout content = new LinearLayout(a);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(a, 12), dp(a, 12), dp(a, 12), dp(a, 24));
        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        a.setContentView(root);
        return content;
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
