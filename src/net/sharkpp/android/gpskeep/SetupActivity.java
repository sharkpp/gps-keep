package net.sharkpp.android.gpskeep;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Initial setup, separate from the dashboard and from settings:
 * the permissions always-on GPS needs, one checkable step at a time.
 */
public class SetupActivity extends Activity {
    private static final int REQ_LOCATION = 1;
    private static final int REQ_BACKGROUND = 2;
    private static final int REQ_NOTIFICATION = 3;

    private LinearLayout page;
    private TextView summary;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        page = Ui.page(this, "GPSキープ 初期設定", Store.setupDone(this));
        rebuild();
    }

    @Override protected void onResume() {
        super.onResume();
        rebuild();
    }

    private void rebuild() {
        if (page == null) return;
        page.removeAllViews();

        LinearLayout intro = Ui.card(this);
        intro.addView(Ui.text(this,
                "常に GPS で位置を捕捉し続けます。位置がほとんど変わらない間は"
                        + "取得の間隔をだんだん長くして（上限は設定で変更可）、"
                        + "電池の持ちを伸ばします。位置は保存しません。\n"
                        + "止まってしまわないよう、見張りタイマーが5分ごとに"
                        + "生存確認して、止まっていたら起こし直します。"
                        + "そのために、次の許可が必要です。",
                14, Ui.INK, false));
        page.addView(intro);

        boolean fine = Perms.fineLocation(this);
        boolean coarse = Perms.coarseLocation(this);
        boolean bg = Perms.backgroundLocation(this);
        boolean notif = Perms.notifications(this);
        boolean gpsOn = Perms.locationServicesOn(this) && Perms.gpsProviderOn(this);
        boolean battery = Perms.ignoringBatteryOptimizations(this);

        step("1. 位置情報（正確な位置）", fine,
                fine ? "許可済み"
                        : coarse ? "おおよその位置だけ許可されています。「正確な位置」を選んでください"
                        : "GPS の捕捉に必須です",
                "許可する", v -> requestPermissions(new String[]{
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION}, REQ_LOCATION));

        step("2. 位置情報を「常に許可」", bg,
                bg ? "許可済み"
                        : fine ? "画面を閉じている間も捕捉を続けるために必要です"
                        : "先に 1 を許可してください",
                "許可する", v -> {
                    if (Build.VERSION.SDK_INT >= 29) {
                        requestPermissions(new String[]{
                                Manifest.permission.ACCESS_BACKGROUND_LOCATION},
                                REQ_BACKGROUND);
                    }
                });

        step("3. 通知", notif,
                notif ? "許可済み" : "通知アイコンで捕捉状態を表示するために必要です",
                "許可する", v -> {
                    if (Build.VERSION.SDK_INT >= 33) {
                        requestPermissions(new String[]{Perms.POST_NOTIFICATIONS},
                                REQ_NOTIFICATION);
                    }
                });

        step("4. 端末の位置情報（GPS）がオン", gpsOn,
                gpsOn ? "オンです" : "端末の設定で位置情報をオンにしてください",
                "設定を開く", v -> startActivity(
                        new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)));

        step("5. 電池の最適化から除外（止まらないために重要）", battery,
                battery ? "除外済み"
                        : "除外しないと、長く静止したときに取得が止められることがあります",
                "除外する", v -> {
                    Intent i = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                            Uri.parse("package:" + getPackageName()));
                    try { startActivity(i); }
                    catch (Exception e) {
                        startActivity(new Intent(
                                Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
                    }
                });

        boolean exact = Alarms.canExact(this);
        step("6. 正確なアラーム（推奨）", exact,
                exact ? "許可済み"
                        : "次回取得と見張りタイマーを、端末が寝ていても時刻どおりに起こすために使います",
                "許可する", v -> {
                    if (android.os.Build.VERSION.SDK_INT >= 31) {
                        try {
                            startActivity(new Intent(
                                    Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                                    Uri.parse("package:" + getPackageName())));
                        } catch (Exception e) {
                            startActivity(new Intent(
                                    Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM));
                        }
                    }
                });

        LinearLayout done = Ui.card(this);
        summary = Ui.text(this, "", 14, Ui.INK, false);
        done.addView(summary);
        Button start = Ui.button(this, "設定を終えて捕捉を開始", v -> finishSetup());
        start.setEnabled(fine && bg && gpsOn);
        done.addView(start);
        if (!(fine && bg && gpsOn)) {
            summary.setText("1・2・4 が揃うと開始できます（3・5・6 は後からでも可ですが、止まらないためには 5・6 も済ませるのがおすすめです）。");
        } else {
            summary.setText("準備ができました。間隔や範囲はダッシュボードの「設定」で変えられます。");
        }
        page.addView(done);
    }

    private void step(String title, boolean ok, String detail, String buttonLabel,
                      android.view.View.OnClickListener action) {
        LinearLayout card = Ui.card(this);
        LinearLayout row = Ui.row(this);
        TextView t = Ui.text(this, (ok ? "✓ " : "○ ") + title, 16,
                ok ? Ui.OK : Ui.INK, true);
        t.setLayoutParams(Ui.weight());
        row.addView(t);
        if (!ok) row.addView(Ui.button(this, buttonLabel, action));
        card.addView(row);
        card.addView(Ui.text(this, detail, 13, Ui.MUTED, false));
        page.addView(card);
    }

    private void finishSetup() {
        Store.setSetupDone(this, true);
        GpsService.start(this);
        Intent i = new Intent(this, MainActivity.class)
                .setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        startActivity(i);
        finish();
    }
}
