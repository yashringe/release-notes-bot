package io.github.yashringe.releasenotes.config;

import io.github.yashringe.releasenotes.changelog.ChangelogBuilder;
import io.github.yashringe.releasenotes.changelog.ChangelogFormatter;
import io.github.yashringe.releasenotes.github.GitHubClient;
import io.github.yashringe.releasenotes.slack.SlackNotifier;
import io.github.yashringe.releasenotes.webhook.DeliveryDeduplicator;
import io.github.yashringe.releasenotes.webhook.SignatureVerifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.web.client.RestClient;

/**
 * The core classes (verifier, builder, formatter) are plain Java with no Spring imports.
 * They are wired here, which keeps them easy to unit test.
 */
@Configuration(proxyBeanMethods = false)
public class BotConfiguration {

    private static final int DELIVERY_CACHE_SIZE = 10_000;

    @Bean
    SignatureVerifier signatureVerifier(BotProperties properties) {
        return new SignatureVerifier(properties.webhookSecret());
    }

    @Bean
    DeliveryDeduplicator deliveryDeduplicator() {
        return new DeliveryDeduplicator(DELIVERY_CACHE_SIZE);
    }

    @Bean
    ChangelogBuilder changelogBuilder(BotProperties properties) {
        return new ChangelogBuilder(properties.sections(), properties.skipLabels(), properties.fallbackSection());
    }

    @Bean
    ChangelogFormatter changelogFormatter() {
        return new ChangelogFormatter();
    }

    @Bean
    GitHubClient gitHubClient(RestClient.Builder builder, BotProperties properties) {
        RestClient.Builder github = builder.clone()
                .baseUrl(properties.github().apiUrl())
                .defaultHeader(HttpHeaders.ACCEPT, "application/vnd.github+json")
                .defaultHeader("X-GitHub-Api-Version", "2022-11-28");
        String token = properties.github().token();
        if (token != null && !token.isBlank()) {
            github.defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        }
        return new GitHubClient(github.build());
    }

    @Bean
    SlackNotifier slackNotifier(RestClient.Builder builder, BotProperties properties) {
        return new SlackNotifier(builder.clone().build(), properties.slackWebhookUrl());
    }
}
