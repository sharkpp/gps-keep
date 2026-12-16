package net.sharkpp.android.gpskeep;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Locale;

/**
 * Dashboard: current acquisition interval, GPS information, and stop.
 * Detailed diagnostics live on the デバッグ page (developer mode). Locations are shown from memory only, never saved.
 */
public class MainActivity extends Activity {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private TextView statusView, detailView, intervalView;
    private Button toggleButton;

    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            refresh();
            handler.postDelayed(this, 500);
        }
    };

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (!Store.setupDone(this)) {
            startActivity(new Intent(this, SetupActivity.class));
            finish();
            return;
        }
        LinearLayout page = Ui.page(this, "GPSキープ ダッシュボード", false);

        LinearLayout statusCard = Ui.card(this);
        statusView = Ui.text(this, "", 22, Ui.INK, true);
        statusCard.addView(statusView);
        intervalView = Ui.text(this, "", 15, Ui.ACCENT, true);
        statusCard.addView(intervalView);
        detailView = Ui.text(this, "", 14, Ui.INK, false);
        statusCard.addView(detailView);
        page.addView(statusCard);

        LinearLayout buttons = Ui.row(this);
        toggleButton = Ui.button(this, "開始", v -> toggle());
        toggleButton.setLayoutParams(Ui.weight());
        buttons.addView(toggleButton);
        Button now = Ui.button(this, "今すぐ取得", v -> {
            if (State.running()) GpsService.send(this, GpsService.ACTION_NOW);
            else GpsService.start(this);
        });
        now.setLayoutParams(Ui.weight());
        buttons.addView(now);
        page.addView(buttons);

        page.addView(Ui.text(this,
                "位置は保存されません。今の値だけをメモリ上で表示しています。",
                12, Ui.MUTED, false));
    }

    @Override protected void onResume() {
        super.onResume();
        handler.post(ticker);
    }

    @Override protected void onPause() {
        super.onPause();
        handler.removeCallbacks(ticker);
    }

    private void toggle() {
        if (State.running()) GpsService.send(this, GpsService.ACTION_STOP);
        else if (!Perms.fineLocation(this) && !Perms.coarseLocation(this)) {
            startActivity(new Intent(this, SetupActivity.class));
        } else GpsService.start(this);
        handler.postDelayed(this::refresh, 300);
    }

    private void refresh() {
        if (statusView == null) return;
        Policy.Config cfg = Store.loadConfig(this);
        Store.Fix f = State.lastFix;

        String status;
        int color;
        switch (State.mode) {
            case State.ACQUIRING: {
                long sec = (SystemClock.elapsedRealtime()
                        - State.acquiringSinceElapsedMs) / 1000;
                status = "◎ GPS 捕捉中…（" + sec + "秒）";
                color = Ui.ACCENT;
                break;
            }
            case State.WAITING:
                status = State.stationaryCount > 0
                        ? "◉ 静止中（間隔を延長中）" : "◉ 捕捉済み・待機中";
                color = Ui.OK;
                break;
            case State.ERROR:
                status = "⚠ " + State.message;
                color = Ui.WARN;
                break;
            default:
                status = Store.wasRunning(this)
                        ? "⚠ 停止しています（見張りが再開を試みます）" : "○ 停止中";
                color = Store.wasRunning(this) ? Ui.WARN : Ui.MUTED;
        }
        statusView.setText(status);
        statusView.setTextColor(color);
        toggleButton.setText(State.running() ? "停止" : "開始");

        StringBuilder iv = new StringBuilder();
        if (State.running()) {
            iv.append("今の取得間隔: ").append(Ui.fmtDuration(State.currentIntervalSec));
            if (State.currentIntervalSec >= cfg.maxIntervalSec) iv.append("（上限）");
            iv.append(" ／ 基本 ").append(Ui.fmtDuration(cfg.baseIntervalSec))
              .append("・上限 ").append(Ui.fmtDuration(cfg.maxIntervalSec))
              .append("・範囲 ").append(String.format(Locale.JAPAN, "%.0fm", cfg.radiusM));
            if (State.mode == State.WAITING || State.mode == State.ERROR) {
                long remain = (State.nextFixAtElapsedMs
                        - SystemClock.elapsedRealtime()) / 1000;
                iv.append("\n次回取得まで: ").append(Ui.fmtDuration(Math.max(0, remain)));
            }
            if (State.stationaryCount > 0) {
                iv.append("\n静止判定: ").append(State.stationaryCount).append("回連続");
                if (State.stationarySinceMs > 0) {
                    iv.append("（").append(Ui.fmtTime(State.stationarySinceMs)).append("〜）");
                }
            }
        } else {
            iv.append("基本間隔 ").append(Ui.fmtDuration(cfg.baseIntervalSec))
              .append(" → 静止が続くと最大 ").append(Ui.fmtDuration(cfg.maxIntervalSec))
              .append(" まで延長");
        }
        intervalView.setText(iv.toString());

        StringBuilder d = new StringBuilder();
        if (f == null) {
            d.append("まだ位置が取得できていません");
        } else {
            d.append(Ui.fmtCoord(f.lat, f.lon));
            if (f.accuracyM >= 0) {
                d.append(String.format(Locale.JAPAN, "  ±%.0fm", f.accuracyM));
            }
            d.append("\n取得: ").append(Ui.fmtDateTime(f.timeMs))
             .append("（").append(providerName(f.provider)).append("）");
            long ageSec = Math.max(0, (System.currentTimeMillis() - f.timeMs) / 1000);
            d.append("・").append(Ui.fmtDuration(ageSec)).append("前");
            if (f.distanceFromAnchorM >= 0 && State.hasAnchor) {
                d.append(String.format(Locale.JAPAN,
                        "\n基準点から: %.0fm", f.distanceFromAnchorM));
            }
            if (!Double.isNaN(f.altitudeM)) {
                d.append(String.format(Locale.JAPAN, "\n高度: %.0fm", f.altitudeM));
            }
            if (f.speedMps >= 0) {
                d.append(String.format(Locale.JAPAN, "  速度: %.1fkm/h", f.speedMps * 3.6));
            }
            if (f.bearingDeg >= 0) {
                d.append(String.format(Locale.JAPAN, "  方位: %.0f°", f.bearingDeg));
            }
        }
        if (State.running()) {
            long upSec = Math.max(0,
                    (System.currentTimeMillis() - State.serviceStartedMs) / 1000);
            d.append("\n稼働中 ").append(Ui.fmtDuration(upSec))
             .append("・取得 ").append(State.fixCount).append("回");
        }
        if (State.satellitesTotal >= 0) {
            d.append("\n衛星: 使用 ").append(State.satellitesUsed)
             .append(" / 捕捉 ").append(State.satellitesTotal);
        }
        detailView.setText(d.toString());

    }

    private static String providerName(String p) {
        if ("gps".equals(p)) return "GPS";
        if ("network".equals(p)) return "ネットワーク";
        if ("fused".equals(p)) return "融合";
        return p == null || p.isEmpty() ? "不明" : p;
    }
}
