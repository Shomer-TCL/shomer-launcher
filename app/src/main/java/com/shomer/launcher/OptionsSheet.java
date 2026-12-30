package com.shomer.launcher;

/**
 * An app's options (mockup 6), on hold OK. From Apps: Move (in a grid), Rename, Pin to home / Remove from
 * home, Hide from Apps. From the Home dock: Move, Rename, Remove from home. Rows that can't apply are left
 * out (Settings can't be hidden; Phone, Messages and Contacts can't be hidden while they sit on the dock).
 */
final class OptionsSheet extends Sheet {
    final App a;
    private final Runnable move;
    private final boolean fromDock;

    /** From Apps; `slot`/`page` are 0-based (-1 in the list); `move` is null where Move doesn't apply. */
    OptionsSheet(App a, int slot, int page, Runnable move) {
        this.a = a;
        this.move = move;
        this.fromDock = false;
        icon = a;
        title = a.label;
        meta = slot < 0 ? "List" : "Slot " + (slot + 1) + " · page " + (page + 1);
    }

    /** From the Home dock; `place` is 0-based. */
    OptionsSheet(App a, int place, Runnable move, boolean dock) {
        this.a = a;
        this.move = move;
        this.fromDock = true;
        icon = a;
        title = a.label;
        meta = "Home · place " + (place + 1);
    }

    @Override
    void fill() {
        Arrange ar = app.model.arrange;
        if (move != null) add(Icon.OPEN_WITH, "Move", move);
        add(Icon.EDIT, "Rename", () -> app.open(new TextEntry("Rename", a.label, "Save", name -> {
            app.model.rename(a, name);
        })));
        if (ar.dockHas(a.key)) {
            if (app.model.dock().size() > 1) add(Icon.PUSH_PIN, "Remove from home", () -> {
                if (!app.model.removeFromDock(a.key)) Launch.toast(app, "That shortcut can’t be removed now");
            });
        } else {
            add(Icon.PUSH_PIN, "Pin to home", () -> {
                if (!app.model.apps.containsKey(a.key)) {
                    Launch.toast(app, "App is no longer available");
                    return;
                }
                if (ar.dockHas(a.key)) {
                    Launch.toast(app, "Already on Home");
                    return;
                }
                if (ar.pin(a.key)) app.model.save();
                else Launch.toast(app, "Home is full");
            });
        }
        if (!fromDock && AppRules.canHide(a.pkg) && !(Arrange.trio(a.key) && ar.dockHas(a.key))) {
            add(Icon.VISIBILITY_OFF, "Hide from Apps", () -> {
                if (ar.hide(a.key)) app.model.save();
            });
        }
        if (AppActions.available(app,a.pkg,AppActions.UNINSTALL))
            add(Icon.DELETE_SWEEP,"Uninstall",() -> AppActions.open(app,a,AppActions.UNINSTALL));
        if (AppActions.available(app,a.pkg,AppActions.DISABLE))
            add(Icon.CLOSE,"Disable",() -> AppActions.open(app,a,AppActions.DISABLE));
        if (AppActions.available(app,a.pkg,null))
            add(Icon.SETTINGS,"App info",() -> AppActions.open(app,a,null));
    }
}
