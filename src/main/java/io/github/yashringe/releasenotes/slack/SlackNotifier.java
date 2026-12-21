package io.github.yashringe.releasenotes.slack;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Map;

/** Posts a message to a Slack incoming webhook. Does nothing when no URL is configured. */
public class SlackNotifier {

    private static final Logger log = LoggerFactory.getLogger(SlackNotifier.class);
    /** Slack allows at most 50 blocks per message. */
    private static final int MAX_BLOCKS = 50;

    private final RestClient rest;
    private final String webhookUrl;

    public SlackNotifier(RestClient rest, String webhookUrl) {
        this.rest = rest;
        this.webhookUrl = webhookUrl;
    }

    public boolean isEnabled() {
        return webhookUrl != null && !webhookUrl.isBlank();
    }

    /**
     * @param fallbackText shown in notifications and by clients that cannot render blocks
     * @param blocks       mrkdwn texts, one per section block
     */
    public void post(String fallbackText, List<String> blocks) {
        if (!isEnabled()) {
            log.debug("Slack webhook not configured, skipping post");
            return;
        }
        List<Map<String, Object>> sectionBlocks = blocks.stream()
                .limit(MAX_BLOCKS)
                .<Map<String, Object>>map(text -> Map.of(
                        "type", "section",
                        "text", Map.of("type", "mrkdwn", "text", text)))
                .toList();
        rest.post()
                .uri(webhookUrl)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("text", fallbackText, "blocks", sectionBlocks))
                .retrieve()
                .toBodilessEntity();
    }
}
