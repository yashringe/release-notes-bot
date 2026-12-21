package io.github.yashringe.releasenotes.webhook;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * GitHub retries a webhook when our response is slow or fails, and every retry carries the
 * same {@code X-GitHub-Delivery} id. Remembering recent ids stops us from posting the same
 * changelog to Slack twice.
 * <p>
 * The cache is in memory and bounded, so it only protects a single instance. With several
 * replicas this would move to Redis or a database table with a unique key.
 */
public final class DeliveryDeduplicator {

    private final Map<String, Boolean> seen;

    public DeliveryDeduplicator(int capacity) {
        if (capacity < 1) {
            throw new IllegalArgumentException("capacity must be at least 1");
        }
        this.seen = new LinkedHashMap<>(16, 0.75f, false) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, Boolean> eldest) {
                return size() > capacity;
            }
        };
    }

    /** Returns {@code true} the first time an id is seen and {@code false} for repeats. */
    public synchronized boolean firstTime(String deliveryId) {
        if (deliveryId == null || deliveryId.isBlank()) {
            return true;
        }
        return seen.putIfAbsent(deliveryId, Boolean.TRUE) == null;
    }
}
