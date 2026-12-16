package net.sharkpp.android.gpskeep;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Locale;

/**
 * デバッグ (developer mode only): diagnostics that used to sit on the
 * dashboard, plus manual watchdog/notification/restart triggers.
 * Coordinates are not included in the copied diagnostics.
 */
public class DebugActivity extends Activity {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private TextView diagView;

    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            refresh();
            handler.postDelayed(this, 1000);
        }
    };

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (!Store.devMode(this)) { finish(); return; }
        LinearLayout page = Ui.page(this, "デバッグ");

        LinearLayout card = Ui.card(this);
        card.addView(Ui.text(this, "診断情報", 13, Ui.MUTED, true));
        diagView = Ui.text(this, "", 13, Ui.INK, false);
        card.addView(diagView);
        page.addView(card);

        LinearLayout row1 = Ui.row(this);
        Button watchdog = Ui.button(this, "見張りを今すぐ実行", v -> {
            if (State.running()) GpsService.send(this, GpsService.ACTION_WATCHDOG);
            else if (Store.wasRunning(this)) GpsService.start(this);
            else toast("停止中です（見張りは起こしません）");
        });
        watchdog.setLayoutParams(Ui.weight());
        row1.addView(watchdog);
        Button renotify = Ui.button(this, "通知を再表示", v -> {
            if (State.running()) GpsService.send(this, GpsService.ACTION_RENOTIFY);
            else toast("サービスが動いていません");
        });
        renotify.setLayoutParams(Ui.weight());
        row1.addView(renotify);
        page.addView(row1);

        LinearLayout row2 = Ui.row(this);
        Button restart = Ui.button(this, "サービス再起動", v -> {
            GpsService.send(this, GpsService.ACTION_STOP);
            handler.postDelayed(() -> GpsService.start(this), 600);
        });
        restart.setLayoutParams(Ui.weight());
        row2.addView(restart);
        Button copy = Ui.button(this, "診断情報をコピー", v -> copyDiag());
        copy.setLayoutParams(Ui.weight());
        row2.addView(copy);
        page.addView(row2);
    }

    @Override protected void onResume() {
        super.onResume();
        handler.post(ticker);
    }

    @Override protected void onPause() {
        super.onPause();
        handler.removeCallbacks(ticker);
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }

    private String diagnostics() {
        Policy.Config cfg = Store.loadConfig(this);
        StringBuilder a = new StringBuilder();
        a.append("状態: ").append(modeName(State.mode));
        if (!State.message.isEmpty()) a.append("（").append(State.message).append("）");
        a.append("\nwasRunning: ").append(Store.wasRunning(this));
        if (State.running()) {
            long upSec = Math.max(0,
                    (System.currentTimeMillis() - State.serviceStartedMs) / 1000);
            a.append("\n稼働中: ").append(Ui.fmtDuration(upSec))
             .append("（開始 ").append(Ui.fmtDateTime(State.serviceStartedMs)).append("）");
            a.append("\n取得 ").append(State.fixCount)
             .append("回・失敗 ").append(State.failureCount).append("回");
            long hb = (SystemClock.elapsedRealtime() - State.heartbeatElapsedMs) / 1000;
            a.append("\nハートビート: ").append(hb).append("秒前");
        }
        a.append("\n今の取得間隔: ").append(Ui.fmtDuration(State.currentIntervalSec))
         .append("／静止判定 ").append(State.stationaryCount).append("回連続");
        if (State.nextFixAtElapsedMs > 0) {
            long remain = (State.nextFixAtElapsedMs
                    - SystemClock.elapsedRealtime()) / 1000;
            a.append("\n次回取得まで: ").append(Ui.fmtDuration(Math.max(0, remain)));
        }
        a.append(String.format(Locale.JAPAN,
                "\n設定: 範囲 %.0fm・基本 %d秒・倍率 %s・上限 %d秒・タイムアウト %d秒",
                cfg.radiusM, cfg.baseIntervalSec, cfg.factor,
                cfg.maxIntervalSec, cfg.timeoutSec));
        a.append("\n動き検知: ").append(cfg.motionWake ? "オン" : "オフ")
         .append("／ネットワーク補助: ").append(cfg.networkAssist ? "オン" : "オフ")
         .append("／自動再開: ").append(cfg.autostart ? "オン" : "オフ");
        a.append("\n衛星: 使用 ").append(State.satellitesUsed)
         .append(" / 捕捉 ").append(State.satellitesTotal);
        a.append("\nサービスの起動回数（累計）: ").append(Store.serviceStarts(this)).append("回");
        if (Store.lastServiceStartMs(this) > 0) {
            a.append("・最終起動 ").append(Ui.fmtDateTime(Store.lastServiceStartMs(this)));
        }
        a.append("\n許可: 正確な位置 ").append(Perms.fineLocation(this) ? "✓" : "✗")
         .append("／常に許可 ").append(Perms.backgroundLocation(this) ? "✓" : "✗")
         .append("／通知 ").append(Perms.notifications(this) ? "✓" : "✗");
        a.append("\n端末の位置情報: ").append(Perms.locationServicesOn(this) ? "オン" : "オフ")
         .append("／GPSプロバイダ: ").append(Perms.gpsProviderOn(this) ? "オン" : "オフ");
        a.append("\n電池の最適化から除外: ")
         .append(Perms.ignoringBatteryOptimizations(this) ? "済み" : "⚠ 未除外");
        a.append("\n正確なアラーム: ").append(Alarms.canExact(this) ? "許可済み" : "未許可");
        return a.toString();
    }

    private void refresh() {
        if (diagView != null) diagView.setText(diagnostics());
    }

    private void copyDiag() {
        ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("gpskeep-diagnostics", diagnostics()));
            toast("診断情報をコピーしました（座標は含まれません）");
        }
    }

    private static String modeName(int mode) {
        switch (mode) {
            case State.ACQUIRING: return "捕捉中";
            case State.WAITING: return "待機中";
            case State.ERROR: return "エラー（再試行中）";
            default: return "停止中";
        }
    }
}
