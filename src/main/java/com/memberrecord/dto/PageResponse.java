package com.memberrecord.dto;

import java.util.List;

/** Pages start at 0. */
public record PageResponse<T>(List<T> items, long total, int page, int size) {
}
