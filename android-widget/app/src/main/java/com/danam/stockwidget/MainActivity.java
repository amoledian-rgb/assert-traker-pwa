package com.danam.stockwidget;

import android.app.Activity;
import android.os.Bundle;
import android.widget.TextView;

/**
 * 위젯 앱의 설정 화면. 홈 화면에 위젯을 추가하는 방법만 안내한다.
 */
public class MainActivity extends Activity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        TextView updated = findViewById(R.id.main_status);
        MarketData.Snapshot snap = MarketData.load(this);
        if (snap == null) {
            updated.setText(R.string.main_status_empty);
        } else {
            String hhmm = MarketData.fmtTime(snap.updatedAt);
            updated.setText(hhmm.isEmpty()
                    ? getString(R.string.main_status_saved)
                    : getString(R.string.main_status_time, hhmm));
        }
    }
}
