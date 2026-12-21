package com.performancelab.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BoundedCacheTest {

    @Test
    void putAndGet() {
        BoundedCache<String, Integer> cache = new BoundedCache<>(4);
        cache.put("a", 1);
        assertEquals(1, cache.get("a"));
        assertNull(cache.get("missing"));
        assertTrue(cache.containsKey("a"));
        assertFalse(cache.containsKey("missing"));
    }

    @Test
    void evictsEldestWhenFull() {
        BoundedCache<String, Integer> cache = new BoundedCache<>(2);
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);
        assertNull(cache.get("a"));
        assertEquals(2, cache.get("b"));
        assertEquals(3, cache.get("c"));
        assertEquals(2, cache.size());
    }

    @Test
    void getRefreshesRecency() {
        BoundedCache<String, Integer> cache = new BoundedCache<>(2);
        cache.put("a", 1);
        cache.put("b", 2);
        assertEquals(1, cache.get("a")); // refresh "a"
        cache.put("c", 3);               // should evict "b", not "a"
        assertEquals(1, cache.get("a"));
        assertNull(cache.get("b"));
        assertEquals(3, cache.get("c"));
    }

    @Test
    void putExistingKeyDoesNotGrow() {
        BoundedCache<String, Integer> cache = new BoundedCache<>(2);
        cache.put("a", 1);
        cache.put("a", 10);
        cache.put("b", 2);
        assertEquals(10, cache.get("a"));
        assertEquals(2, cache.size());
    }

    @Test
    void clearEmpties() {
        BoundedCache<String, Integer> cache = new BoundedCache<>(4);
        cache.put("a", 1);
        cache.clear();
        assertEquals(0, cache.size());
        assertNull(cache.get("a"));
    }

    @Test
    void rejectsNonPositiveMaxSize() {
        assertThrows(IllegalArgumentException.class, () -> new BoundedCache<String, Integer>(0));
        assertThrows(IllegalArgumentException.class, () -> new BoundedCache<String, Integer>(-1));
    }
}
