package org.jsonquerydsl.error;

/**
 * Preconditions for query arguments and engine configuration.
 */
public final class DslAssert {

    private DslAssert() {
    }

    public static void notNull(Object value, String message) {
        isTrue(value != null, message);
    }

    public static void isTrue(boolean condition, String message) {
        if (!condition) {
            throw new IllegalArgumentException(message);
        }
    }

    public static void state(boolean condition, String message) {
        if (!condition) {
            throw new IllegalStateException(message);
        }
    }
}
