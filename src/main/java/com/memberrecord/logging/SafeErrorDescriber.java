package com.memberrecord.logging;

import java.util.Arrays;
import java.util.stream.Collectors;

/**
 * Describes an unexpected error by type and location only. Exception messages can quote request
 * bodies or row values, so they are never logged.
 */
public final class SafeErrorDescriber {

    private static final String OUR_CODE = "com.memberrecord.";
    private static final int FRAMES = 6;

    private SafeErrorDescriber() {
    }

    public static String type(Throwable error) {
        Throwable root = error;
        while (root.getCause() != null && root.getCause() != root) {
            root = root.getCause();
        }
        String outer = error.getClass().getSimpleName();
        return root == error ? outer : outer + " <- " + root.getClass().getSimpleName();
    }

    public static String location(Throwable error) {
        return Arrays.stream(error.getStackTrace())
                .filter(frame -> frame.getClassName().startsWith(OUR_CODE))
                .limit(FRAMES)
                .map(frame -> frame.getFileName() + ":" + frame.getLineNumber())
                .collect(Collectors.joining(" < "));
    }
}
