package com.quattrum;

import java.util.HashSet;
import java.util.Set;

/** Shared client state read by the mixins. */
public final class State {
    public static boolean enabled = true;
    public static int load = 0;            // 0 normal, 1 high, 2 very high
    public static boolean afk = false;
    public static int particlesThisTick = 0;
    public static long particlesDropped = 0;
    public static long layersSkipped = 0;
    public static final Set<Integer> hiddenItems = new HashSet<>();

    /** 1, 1/2 or 1/4 depending on load. */
    public static int scaled(int value) {
        return Math.max(1, value >> load);
    }
}
