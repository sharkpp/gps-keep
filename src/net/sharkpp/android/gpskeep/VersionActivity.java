package net.sharkpp.android.gpskeep;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.net.Uri;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.Gravity;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/**
 * バージョン情報: app icon, version, repository and license links.
 * Double-tapping the icon toggles developer mode (adds デバッグ to the
 * hamburger menu).
 */
public class VersionActivity extends Activity {
    public static final String REPO_URL = "https://github.com/sharkpp/gps-keep";

    private long lastIconTapMs;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        LinearLayout page = Ui.page(this, "バージョン情報");

        LinearLayout card = Ui.card(this);
        card.setGravity(Gravity.CENTER_HORIZONTAL);

        ImageView icon = new ImageView(this);
        try {
            icon.setImageDrawable(getPackageManager().getApplicationIcon(getPackageName()));
        } catch (Exception ignored) {}
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                Ui.dp(this, 96), Ui.dp(this, 96));
        ilp.gravity = Gravity.CENTER_HORIZONTAL;
        icon.setLayoutParams(ilp);
        icon.setOnClickListener(v -> onIconTap());
        card.addView(icon);

        TextView name = Ui.text(this, "GPSキープ", 22, Ui.INK, true);
        name.setGravity(Gravity.CENTER);
        card.addView(name);

        TextView version = Ui.text(this, "バージョン " + versionName(), 15, Ui.MUTED, false);
        version.setGravity(Gravity.CENTER);
        card.addView(version);
        page.addView(card);

        LinearLayout links = Ui.card(this);
        TextView repo = Ui.text(this, "リポジトリ: " + REPO_URL, 14, Ui.ACCENT, false);
        repo.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 10));
        repo.setOnClickListener(v -> {
            try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(REPO_URL))); }
            catch (Exception e) {
                Toast.makeText(this, "ブラウザを開けませんでした", Toast.LENGTH_SHORT).show();
            }
        });
        links.addView(repo);
        TextView license = Ui.text(this, "ライセンス表示", 14, Ui.ACCENT, false);
        license.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 10));
        license.setOnClickListener(v ->
                startActivity(new Intent(this, LicenseActivity.class)));
        links.addView(license);
        page.addView(links);

        if (Store.devMode(this)) {
            page.addView(Ui.text(this, "開発者モード: 有効（メニューに「デバッグ」があります）",
                    13, Ui.MUTED, false));
        }
    }

    private void onIconTap() {
        long now = SystemClock.uptimeMillis();
        if (now - lastIconTapMs < 400) {
            lastIconTapMs = 0;
            boolean next = !Store.devMode(this);
            Store.setDevMode(this, next);
            Toast.makeText(this, next
                            ? "開発者モードを有効にしました（メニューに「デバッグ」）"
                            : "開発者モードを無効にしました",
                    Toast.LENGTH_SHORT).show();
            recreate();
        } else {
            lastIconTapMs = now;
        }
    }

    private String versionName() {
        try {
            PackageInfo pi = getPackageManager().getPackageInfo(getPackageName(), 0);
            return pi.versionName + " (" + pi.versionCode + ")";
        } catch (Exception e) {
            return "不明";
        }
    }
}
