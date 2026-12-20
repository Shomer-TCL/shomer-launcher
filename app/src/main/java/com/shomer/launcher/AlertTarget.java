package com.shomer.launcher;

import java.util.Objects;

/** One visible notification instance, not another post that reused its key. */
final class AlertTarget {
    final String key;
    final long postedAt;

    AlertTarget(String key, long postedAt) {
        this.key = key;
        this.postedAt = postedAt;
    }

    @Override public boolean equals(Object other) {
        if (!(other instanceof AlertTarget)) return false;
        AlertTarget target = (AlertTarget) other;
        return postedAt == target.postedAt && Objects.equals(key, target.key);
    }

    @Override public int hashCode() {
        return Objects.hash(key, postedAt);
    }
}
