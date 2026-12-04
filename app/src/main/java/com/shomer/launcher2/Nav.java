package com.shomer.launcher2;

/** Where Home's keys lead. Screens not built yet are no-ops. */
final class Nav {
    private Nav() {}
    static void alerts(HomeActivity a) {}
    static void apps(HomeActivity a) { a.open(new AppsScreen()); }
    static void settings(HomeActivity a) {}
    static void search(HomeActivity a, int digit) {}
}
