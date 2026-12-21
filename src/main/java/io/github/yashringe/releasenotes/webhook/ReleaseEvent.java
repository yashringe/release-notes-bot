package io.github.yashringe.releasenotes.webhook;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.Instant;

/** The parts of GitHub's {@code release} webhook payload that the bot uses. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ReleaseEvent(String action, Release release, Repository repository) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Release(
            long id,
            @JsonProperty("tag_name") String tagName,
            @JsonProperty("html_url") String htmlUrl,
            boolean draft,
            boolean prerelease,
            @JsonProperty("published_at") Instant publishedAt,
            String body) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Repository(
            @JsonProperty("full_name") String fullName,
            @JsonProperty("html_url") String htmlUrl) {
    }

    public boolean isPublishedRelease() {
        return "published".equals(action) && release != null && !release.draft() && repository != null;
    }
}
