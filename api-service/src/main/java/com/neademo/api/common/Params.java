package com.neademo.api.common;

/** Checks on the size parameters callers may send, so one request cannot ask for unbounded work. */
public final class Params {

    /** Most chart points a caller may ask for. */
    public static final int MAX_POINTS = 2000;

    /** Most rows a caller may ask for in one page. */
    public static final int MAX_PAGE_SIZE = 500;

    private Params() {
    }

    public static int maxPoints(int maxPoints) {
        return between("maxPoints", maxPoints, 1, MAX_POINTS);
    }

    public static int pageSize(String name, int size) {
        return between(name, size, 1, MAX_PAGE_SIZE);
    }

    public static int between(String name, int value, int min, int max) {
        if (value < min || value > max) {
            throw new BadRequestException("Parameter '%s' must be between %d and %d".formatted(name, min, max));
        }
        return value;
    }
}
