package com.shomer.calendar;

import android.app.Activity;
import android.os.Bundle;
import android.widget.TextView;

/** CI only: the Calendar's zmanim screen; shows the day it was opened for, so the emulator test can read it. */
public final class ZmanimActivity extends Activity {
    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        TextView t = new TextView(this);
        t.setText("CI zmanim day " + getIntent().getLongExtra("date", -1));
        setContentView(t);
    }
}
