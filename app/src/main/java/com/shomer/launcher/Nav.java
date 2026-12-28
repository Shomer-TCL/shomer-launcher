package com.shomer.launcher;

/** Where Home's keys lead. Screens not built yet are no-ops. */
final class Nav {
    private Nav() {}
    static void alerts(HomeActivity a) { a.open(new AlertsScreen()); }
    static void apps(HomeActivity a) { a.open(new AppsScreen()); }
    static void settings(HomeActivity a) { if (!Launch.homeSettings(a)) a.open(new SettingsScreen()); }
}
