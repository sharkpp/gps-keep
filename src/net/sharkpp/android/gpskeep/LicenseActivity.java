package net.sharkpp.android.gpskeep;

import android.app.Activity;
import android.os.Bundle;
import android.widget.LinearLayout;

/** ライセンス表示. */
public class LicenseActivity extends Activity {
    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        LinearLayout page = Ui.page(this, "ライセンス表示");

        LinearLayout card = Ui.card(this);
        card.addView(Ui.text(this, "GPSキープ", 16, Ui.INK, true));
        card.addView(Ui.text(this, MIT, 13, Ui.INK, false));
        page.addView(card);

        LinearLayout third = Ui.card(this);
        third.addView(Ui.text(this, "サードパーティ", 16, Ui.INK, true));
        third.addView(Ui.text(this,
                "外部ライブラリは使用していません（Android フレームワークのみ）。",
                13, Ui.MUTED, false));
        page.addView(third);
    }

    private static final String MIT =
            "MIT License\n\n"
            + "Copyright (c) 2026 sharkpp\n\n"
            + "Permission is hereby granted, free of charge, to any person obtaining a copy "
            + "of this software and associated documentation files (the \"Software\"), to deal "
            + "in the Software without restriction, including without limitation the rights "
            + "to use, copy, modify, merge, publish, distribute, sublicense, and/or sell "
            + "copies of the Software, and to permit persons to whom the Software is "
            + "furnished to do so, subject to the following conditions:\n\n"
            + "The above copyright notice and this permission notice shall be included in all "
            + "copies or substantial portions of the Software.\n\n"
            + "THE SOFTWARE IS PROVIDED \"AS IS\", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR "
            + "IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY, "
            + "FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE "
            + "AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER "
            + "LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM, "
            + "OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE "
            + "SOFTWARE.";
}
