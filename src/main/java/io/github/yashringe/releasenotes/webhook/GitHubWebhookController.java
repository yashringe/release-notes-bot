package io.github.yashringe.releasenotes.webhook;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.yashringe.releasenotes.release.ReleaseNotesService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;

/**
 * Receives GitHub webhooks. The body is read as raw bytes because the HMAC must be computed
 * over exactly what GitHub sent; parsing to JSON first and re-serialising would change it.
 * <p>
 * GitHub expects an answer within 10 seconds, so the slow part (GitHub API calls, Slack)
 * runs asynchronously and this endpoint returns 202 straight away.
 */
@RestController
@RequestMapping("/webhooks/github")
public class GitHubWebhookController {

    private static final Logger log = LoggerFactory.getLogger(GitHubWebhookController.class);

    private final SignatureVerifier verifier;
    private final DeliveryDeduplicator deduplicator;
    private final ReleaseNotesService releaseNotesService;
    private final ObjectMapper objectMapper;

    public GitHubWebhookController(SignatureVerifier verifier,
                                   DeliveryDeduplicator deduplicator,
                                   ReleaseNotesService releaseNotesService,
                                   ObjectMapper objectMapper) {
        this.verifier = verifier;
        this.deduplicator = deduplicator;
        this.releaseNotesService = releaseNotesService;
        this.objectMapper = objectMapper;
    }

    @PostMapping
    public ResponseEntity<String> receive(
            @RequestHeader(value = "X-GitHub-Event", required = false) String event,
            @RequestHeader(value = "X-GitHub-Delivery", required = false) String deliveryId,
            @RequestHeader(value = "X-Hub-Signature-256", required = false) String signature,
            @RequestBody(required = false) byte[] body) throws IOException {

        // Signature first: an unsigned request must not be able to fill the dedup cache.
        if (!verifier.isValid(body, signature)) {
            log.warn("Rejected webhook delivery {}: missing or invalid signature", deliveryId);
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body("invalid signature");
        }
        if (!deduplicator.firstTime(deliveryId)) {
            log.info("Ignoring repeated delivery {}", deliveryId);
            return ResponseEntity.ok("duplicate delivery ignored");
        }

        String eventType = event == null ? "" : event;
        switch (eventType) {
            case "ping" -> {
                return ResponseEntity.ok("pong");
            }
            case "release" -> {
                ReleaseEvent release = objectMapper.readValue(body, ReleaseEvent.class);
                if (!release.isPublishedRelease()) {
                    return ResponseEntity.ok("ignored release action: " + release.action());
                }
                log.info("Delivery {}: generating notes for {} {}", deliveryId,
                        release.repository().fullName(), release.release().tagName());
                releaseNotesService.handle(release);
                return ResponseEntity.accepted().body("generating release notes");
            }
            default -> {
                return ResponseEntity.ok("ignored event: " + eventType);
            }
        }
    }
}
