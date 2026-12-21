package io.github.yashringe.releasenotes.webhook;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class DeliveryDeduplicatorTest {

    @Test
    void reportsRepeatsOfTheSameDelivery() {
        DeliveryDeduplicator dedup = new DeliveryDeduplicator(10);

        assertThat(dedup.firstTime("a")).isTrue();
        assertThat(dedup.firstTime("a")).isFalse();
        assertThat(dedup.firstTime("b")).isTrue();
    }

    @Test
    void forgetsOldestIdsWhenFull() {
        DeliveryDeduplicator dedup = new DeliveryDeduplicator(2);
        dedup.firstTime("a");
        dedup.firstTime("b");
        dedup.firstTime("c"); // evicts "a"

        assertThat(dedup.firstTime("a")).isTrue();
        assertThat(dedup.firstTime("c")).isFalse();
    }

    @Test
    void treatsMissingIdAsNew() {
        DeliveryDeduplicator dedup = new DeliveryDeduplicator(2);

        assertThat(dedup.firstTime(null)).isTrue();
        assertThat(dedup.firstTime(null)).isTrue();
    }
}
