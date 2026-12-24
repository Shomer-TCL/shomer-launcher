package com.shomer.store;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

/** Synthetic emulator controls; not part of production Store or Launcher. */
public final class FixtureStateReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        if (!"com.shomer.ci.PARENTAL_FIXTURE".equals(i.getAction())) return;
        SharedPreferences p = c.getSharedPreferences("fixture", 0);
        String mode = i.getStringExtra("mode");
        boolean on = "blocked".equals(mode) || "malformed".equals(mode);
        String list = "malformed".equals(mode) ? "not-json" : on ? "[\"com.shomer.cifixture.launcher\",\"com.shomer.store\"]" : "[]";
        if (!p.edit().putString("mode", mode == null ? "" : mode).putBoolean("on", on)
                .putString("blocked", list).putLong("revision", p.getLong("revision", 0) + 1).commit())
            throw new IllegalStateException("fixture commit failed");
        c.getContentResolver().notifyChange(StateProvider.URI, null);
    }
}
