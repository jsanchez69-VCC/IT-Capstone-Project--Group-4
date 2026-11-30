package com.onboarding.controller;

import org.springframework.http.ResponseEntity;

import java.util.List;

/**
 * Optional ?page / ?size paging for list endpoints (page is 0-based, size 1-200, default 20).
 * Without them the full list is returned. Totals go in the X-Total-Count / X-Total-Pages headers.
 */
final class Paging {

    private Paging() {}

    static <T> ResponseEntity<List<T>> of(List<T> all, Integer page, Integer size) {
        if (page == null && size == null) {
            return ResponseEntity.ok(all);
        }
        int p = page == null ? 0 : page;
        int s = size == null ? 20 : size;
        if (p < 0) {
            throw new IllegalArgumentException("page cannot be negative");
        }
        if (s < 1 || s > 200) {
            throw new IllegalArgumentException("size must be between 1 and 200");
        }
        int total = all.size();
        int from = (int) Math.min((long) p * s, total);
        int to = Math.min(from + s, total);
        int pages = (total + s - 1) / s;
        return ResponseEntity.ok()
                .header("X-Total-Count", String.valueOf(total))
                .header("X-Page", String.valueOf(p))
                .header("X-Page-Size", String.valueOf(s))
                .header("X-Total-Pages", String.valueOf(pages))
                .body(all.subList(from, to));
    }
}
