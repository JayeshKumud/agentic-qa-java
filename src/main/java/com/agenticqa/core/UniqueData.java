package com.agenticqa.core;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

/** Test data unique per call, so parallel scenarios never see each other's records. */
public final class UniqueData {

    /** Utility class, not instantiable. */
    private UniqueData() {}

    /** 8 random lowercase hex characters, for example 3f9a1c2b. */
    public static String token() {
        return UUID.randomUUID().toString().substring(0, 8);
    }

    /** A number no other call returns, also across threads and earlier runs (starts at the current time in ms). */
    public static long uniqueNumber() {
        return NUMBERS.updateAndGet(last -> Math.max(last + 1, System.currentTimeMillis()));
    }

    private static final AtomicLong NUMBERS = new AtomicLong();

    /** Makes a name unique: "Name A" becomes "Name A 3f9a1c2b". */
    public static String uniqueName(String base) {
        return base + " " + token();
    }

    /** An email from a name: "Name A 3f9a1c2b" becomes name-a-3f9a1c2b@example.test. */
    public static String emailFor(String name) {
        String slug = name.toLowerCase().replaceAll("[^a-z0-9]+", "-").replaceAll("(^-|-$)", "");
        return slug + "@example.test";
    }
}
