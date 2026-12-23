package com.shomer.launcher;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Everything the person set, in SharedPreferences "home". Lists are stored one key per line. */
final class Prefs {
    private final SharedPreferences p;

    Prefs(Context c) {
        p = c.getSharedPreferences("home", Context.MODE_PRIVATE);
        // 0.1.3: the zmanim card takes its place and zmanim from the Calendar app; the old Home city is dropped.
        if (p.contains("city")) p.edit().remove("city").apply();
    }

    private static String join(Collection<String> l) {
        return String.join("\n", l);
    }

    private List<String> list(String k) {
        String s = p.getString(k, "");
        return s.isEmpty() ? new ArrayList<>() : new ArrayList<>(Arrays.asList(s.split("\n")));
    }

    void load(Arrange a) {
        a.order.clear();
        a.order.addAll(list("order"));
        a.hidden.clear();
        a.hidden.addAll(list("hidden"));
        a.dock.clear();
        a.dock.addAll(list("dock"));
        a.seeded = p.getBoolean("seeded", false);
    }

    void save(Arrange a) {
        p.edit().putString("order", join(a.order)).putString("hidden", join(a.hidden))
                .putString("dock", join(a.dock)).putBoolean("seeded", a.seeded).apply();
    }

    /** The person's own names for apps: key -> name. */
    Map<String, String> names() {
        Map<String, String> m = new HashMap<>();
        for (String line : list("names")) {
            int i = line.indexOf('\t');
            if (i > 0) m.put(line.substring(0, i), line.substring(i + 1));
        }
        return m;
    }

    String rename(String key, String name) {
        Map<String, String> m = names();
        String label = name == null ? "" : name.trim().replace('\n', ' ').replace('\t', ' ');
        if (label.isEmpty()) m.remove(key); else m.put(key, label);
        List<String> out = new ArrayList<>();
        for (Map.Entry<String, String> e : m.entrySet()) out.add(e.getKey() + "\t" + e.getValue());
        p.edit().putString("names", join(out)).apply();
        return label;
    }

    float textSize() {
        switch (p.getInt("textSize", 0)) {
            case 1: return 1.15f;
            case 2: return 1.3f;
            default: return 1f;
        }
    }

    int getInt(String k, int def) { return p.getInt(k, def); }
    void putInt(String k, int v) { p.edit().putInt(k, v).apply(); }
    boolean getBool(String k, boolean def) { return p.getBoolean(k, def); }
    void putBool(String k, boolean v) { p.edit().putBoolean(k, v).apply(); }
    String getString(String k, String def) { return p.getString(k, def); }
    void putString(String k, String v) { p.edit().putString(k, v).apply(); }

    void reset() {
        p.edit().clear().apply();
    }
}
