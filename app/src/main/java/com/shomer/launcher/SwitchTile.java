package com.shomer.launcher;

/** A Bluetooth or Wi-Fi tile. The state shown comes from the adapter; a request is not a state change. */
final class SwitchTile {
    enum State {
        UNAVAILABLE, OFF, TURNING_ON, ON, TURNING_OFF;

        boolean changing() {
            return this == TURNING_ON || this == TURNING_OFF;
        }
    }

    enum Press { UNAVAILABLE, BUSY, REJECTED, REQUESTED }

    interface Adapter {
        State state();
        boolean requestEnabled(boolean enabled);
    }

    private State actual = State.UNAVAILABLE;
    private State requested;

    void refresh(Adapter adapter) {
        State previous = actual;
        try {
            actual = adapter == null ? State.UNAVAILABLE : adapter.state();
        } catch (RuntimeException e) {
            actual = State.UNAVAILABLE;
        }
        if (actual == requested || actual == State.UNAVAILABLE || previous.changing() && !actual.changing()) {
            requested = null;
        }
    }

    Press press(Adapter adapter) {
        refresh(adapter);
        if (actual == State.UNAVAILABLE) return Press.UNAVAILABLE;
        if (busy()) return Press.BUSY;
        boolean enable = actual == State.OFF;
        boolean accepted;
        try {
            accepted = adapter.requestEnabled(enable);
        } catch (RuntimeException e) {
            accepted = false;
        }
        if (accepted) requested = enable ? State.ON : State.OFF;
        refresh(adapter);
        return accepted ? Press.REQUESTED : Press.REJECTED;
    }

    boolean on() {
        return actual == State.ON;
    }

    boolean busy() {
        return requested != null || actual.changing();
    }

    boolean finishWait(Adapter adapter) {
        refresh(adapter);
        boolean unconfirmed = requested != null && !actual.changing();
        requested = null;
        return unconfirmed;
    }

    String actionLabel() {
        if (busy()) return "Wait";
        if (actual == State.UNAVAILABLE) return "";
        return on() ? "Off" : "On";
    }

    String stateLabel() {
        if (busy()) return "Changing";
        if (actual == State.UNAVAILABLE) return "Unavailable";
        return on() ? "On" : "Off";
    }
}
