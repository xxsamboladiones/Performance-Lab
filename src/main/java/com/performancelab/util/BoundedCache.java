package com.performancelab.util;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Bounded cache backed by an access-ordered LinkedHashMap. When the map grows
 * beyond maxSize the eldest (least-recently-used) entry is evicted.
 * All public methods are synchronized.
 */
public final class BoundedCache<K, V> {
    private final LinkedHashMap<K, V> map;

    public BoundedCache(int maxSize) {
        if (maxSize < 1) {
            throw new IllegalArgumentException("maxSize must be >= 1");
        }
        this.map = new LinkedHashMap<K, V>(16, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<K, V> eldest) {
                return size() > maxSize;
            }
        };
    }

    public synchronized V get(K key) {
        return map.get(key);
    }

    public synchronized boolean containsKey(K key) {
        return map.containsKey(key);
    }

    public synchronized void put(K key, V value) {
        map.put(key, value);
    }

    public synchronized int size() {
        return map.size();
    }

    public synchronized void clear() {
        map.clear();
    }
}
