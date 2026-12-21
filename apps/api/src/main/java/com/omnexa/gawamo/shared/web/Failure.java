package com.omnexa.gawamo.shared.web;

public class Failure extends RuntimeException {
    public final String code;
    public final int status;

    public Failure(int status, String code) {
        super(code);
        this.code = code;
        this.status = status;
    }

    public static Failure invalid() { return new Failure(400, "INVALID_INPUT"); }
    public static Failure unauthorized() { return new Failure(401, "AUTH_REQUIRED"); }
    public static Failure forbidden() { return new Failure(403, "FORBIDDEN"); }
    public static Failure missing() { return new Failure(404, "NOT_FOUND"); }
    public static Failure unavailable() { return new Failure(503, "DEPENDENCY_UNAVAILABLE"); }
    public static Failure conflict() { return new Failure(409, "INVALID_TRANSITION"); }

    public static void check(boolean valid) {
        if (!valid) throw invalid();
    }

    public static void version(Long expected, long actual) {
        check(expected != null && expected >= 0);
        if (expected != actual) throw new Failure(409, "STALE_VERSION");
    }

    public static String text(String value, int max) {
        check(value != null && !value.isBlank() && value.length() <= max && !value.contains("\0"));
        return value.strip();
    }

    public static String optional(String value, int max) {
        return value == null ? null : text(value, max);
    }
}
