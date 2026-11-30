package com.onboarding.controller;

import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

class PagingTest {

    private final List<Integer> numbers = IntStream.range(0, 45).boxed().toList();

    @Test
    void withoutPageOrSizeTheWholeListIsReturned() {
        ResponseEntity<List<Integer>> response = Paging.of(numbers, null, null);
        assertEquals(45, response.getBody().size());
        assertNull(response.getHeaders().getFirst("X-Total-Count"));
    }

    @Test
    void returnsTheRequestedSliceAndHeaders() {
        ResponseEntity<List<Integer>> response = Paging.of(numbers, 1, 20);
        assertEquals(List.of(20, 21, 22), response.getBody().subList(0, 3));
        assertEquals(20, response.getBody().size());
        assertEquals("45", response.getHeaders().getFirst("X-Total-Count"));
        assertEquals("1", response.getHeaders().getFirst("X-Page"));
        assertEquals("20", response.getHeaders().getFirst("X-Page-Size"));
        assertEquals("3", response.getHeaders().getFirst("X-Total-Pages"));
    }

    @Test
    void lastPageIsShortAndPagePastTheEndIsEmpty() {
        assertEquals(5, Paging.of(numbers, 2, 20).getBody().size());
        assertTrue(Paging.of(numbers, 9, 20).getBody().isEmpty());
    }

    @Test
    void sizeDefaultsTo20() {
        assertEquals(20, Paging.of(numbers, 0, null).getBody().size());
    }

    @Test
    void badValuesAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> Paging.of(numbers, -1, 20));
        assertThrows(IllegalArgumentException.class, () -> Paging.of(numbers, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> Paging.of(numbers, 0, 201));
    }
}
