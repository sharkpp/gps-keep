package net.sharkpp.android.gpskeep;

import android.app.Activity;
import android.os.Bundle;
import android.text.InputType;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Locale;

/** Settings: stay radius, interval growth and cap, plus behaviour toggles. */
public class SettingsActivity extends Activity {
    private EditText radius, base, max, factor, timeout;
    private Switch networkAssist, motionWake, showCoords, autostart;
    private TextView error;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Policy.Config cfg = Store.loadConfig(this);
        LinearLayout page = Ui.page(this, "設定", true);

        LinearLayout intervalCard = Ui.card(this);
        intervalCard.addView(Ui.text(this, "取得間隔の伸ばし方", 16, Ui.INK, true));
        intervalCard.addView(Ui.text(this,
                "基準点から範囲の中にいる間、取得のたびに間隔を倍率分だけ伸ばし、"
                        + "上限で止めます。範囲の外へ出ると基準点と間隔がリセットされます。"
                        + "例）基本10秒・2倍・上限5分 → 10秒→20秒→40秒→…→5分→5分",
                13, Ui.MUTED, false));
        radius = numberField(intervalCard, "静止とみなす範囲（m）",
                trim(cfg.radiusM), true);
        base = numberField(intervalCard, "基本の取得間隔（秒）",
                String.valueOf(cfg.baseIntervalSec), false);
        factor = numberField(intervalCard, "伸ばし方（倍率。1.0で固定間隔）",
                trim(cfg.factor), true);
        max = numberField(intervalCard, "最大の取得間隔（秒）",
                String.valueOf(cfg.maxIntervalSec), false);
        timeout = numberField(intervalCard, "1回の取得のタイムアウト（秒）",
                String.valueOf(cfg.timeoutSec), false);
        page.addView(intervalCard);

        LinearLayout behaviour = Ui.card(this);
        behaviour.addView(Ui.text(this, "動作", 16, Ui.INK, true));
        motionWake = toggle(behaviour, "動きを検知したらすぐ取得",
                "静止で間隔が伸びている間に端末が動き出したら、"
                        + "次の取得を待たずに捕捉し直します（電池への影響は小さいです）",
                cfg.motionWake);
        networkAssist = toggle(behaviour, "ネットワーク位置で補助",
                "GPS で取れないとき、タイムアウトの半分を過ぎたら"
                        + "ネットワーク位置も併用します（精度は落ちます）",
                cfg.networkAssist);
        autostart = toggle(behaviour, "再起動・アプリ更新後に自動再開",
                "捕捉中だった場合だけ再開します。停止していた場合は再開しません",
                cfg.autostart);
        showCoords = toggle(behaviour, "通知に座標を表示",
                "オフのとき通知には状態と間隔だけを表示します",
                cfg.showCoordsInNotification);
        page.addView(behaviour);

        error = Ui.text(this, "", 14, Ui.WARN, true);
        page.addView(error);
        Button save = Ui.button(this, "保存", v -> save());
        page.addView(save);

    }

    private EditText numberField(LinearLayout parent, String label, String value,
                                 boolean decimal) {
        parent.addView(Ui.text(this, label, 14, Ui.INK, false));
        EditText e = new EditText(this);
        e.setText(value);
        e.setInputType(InputType.TYPE_CLASS_NUMBER
                | (decimal ? InputType.TYPE_NUMBER_FLAG_DECIMAL : 0));
        e.setSingleLine(true);
        parent.addView(e);
        return e;
    }

    private Switch toggle(LinearLayout parent, String label, String detail, boolean value) {
        Switch s = new Switch(this);
        s.setText(label);
        s.setTextSize(15);
        s.setChecked(value);
        parent.addView(s);
        parent.addView(Ui.text(this, detail, 12, Ui.MUTED, false));
        return s;
    }

    private void save() {
        Policy.Config cfg = Store.loadConfig(this);
        try {
            cfg.radiusM = Double.parseDouble(radius.getText().toString().trim());
            cfg.baseIntervalSec = Integer.parseInt(base.getText().toString().trim());
            cfg.factor = Double.parseDouble(factor.getText().toString().trim());
            cfg.maxIntervalSec = Integer.parseInt(max.getText().toString().trim());
            cfg.timeoutSec = Integer.parseInt(timeout.getText().toString().trim());
        } catch (NumberFormatException e) {
            error.setText("数値を入力してください");
            return;
        }
        cfg.networkAssist = networkAssist.isChecked();
        cfg.motionWake = motionWake.isChecked();
        cfg.autostart = autostart.isChecked();
        cfg.showCoordsInNotification = showCoords.isChecked();
        String problem = cfg.validate();
        if (problem != null) {
            error.setText(problem);
            return;
        }
        Store.saveConfig(this, cfg);
        if (State.running()) GpsService.send(this, GpsService.ACTION_RELOAD);
        Toast.makeText(this, "保存しました", Toast.LENGTH_SHORT).show();
        finish();
    }

    private static String trim(double v) {
        if (v == Math.rint(v)) return String.valueOf((long) v);
        return String.format(Locale.US, "%s", v);
    }
}
