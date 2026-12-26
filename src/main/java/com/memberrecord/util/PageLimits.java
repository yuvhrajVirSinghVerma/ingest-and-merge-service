package com.memberrecord.util;

import com.memberrecord.exception.ApiException;

public final class PageLimits {

    private static final int MAX_SIZE = 200;

    private PageLimits() {
    }

    public static void check(int page, int size) {
        if (page < 0 || size < 1 || size > MAX_SIZE) {
            throw ApiException.badRequest("INVALID_PAGE", "page must be 0 or more and size 1 to " + MAX_SIZE + ".");
        }
    }
}
