package com.shomer.store;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

/** Synthetic fixture control only; not a production provider write API. */
public final class FixtureStateReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        if (!"com.shomer.ci.SETTINGS_CONTRACT_FIXTURE".equals(i.getAction())) return;
        String mode = i.getStringExtra("mode");
        SharedPreferences p = c.getSharedPreferences("fixture", 0);
        if (!p.edit().putString("mode", mode).putLong("revision", p.getLong("revision", 0L) + 1).commit())
            throw new IllegalStateException("fixture commit failed");
        c.getContentResolver().notifyChange(StateProvider.URI, null);
    }
}
