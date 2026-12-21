package io.github.yashringe.releasenotes.config;

import io.github.yashringe.releasenotes.changelog.SectionRule;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

import java.util.List;

/**
 * All settings under the {@code bot.*} prefix. The app refuses to start without a webhook
 * secret, because accepting unsigned webhooks would let anyone trigger GitHub API calls.
 */
@Validated
@ConfigurationProperties(prefix = "bot")
public record BotProperties(
        @NotBlank String webhookSecret,
        @Valid @NotNull @DefaultValue GitHub github,
        String slackWebhookUrl,
        @DefaultValue("true") boolean updateReleaseBody,
        @DefaultValue("250") @Min(1) int maxCommits,
        @DefaultValue("skip-changelog") List<String> skipLabels,
        @DefaultValue("Other changes") String fallbackSection,
        List<SectionRule> sections) {

    public BotProperties {
        sections = sections == null ? List.of() : List.copyOf(sections);
        skipLabels = skipLabels == null ? List.of() : List.copyOf(skipLabels);
    }

    public record GitHub(
            @DefaultValue("https://api.github.com") @NotBlank String apiUrl,
            String token) {
    }
}
