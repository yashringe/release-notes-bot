package io.github.yashringe.releasenotes.github;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.Instant;
import java.util.List;

/** Response shapes from the GitHub REST API, reduced to the fields this bot reads. */
public final class GitHubModels {

    private GitHubModels() {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Release(
            long id,
            @JsonProperty("tag_name") String tagName,
            boolean draft,
            boolean prerelease,
            @JsonProperty("created_at") Instant createdAt) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Commit(String sha, Detail commit) {

        @JsonIgnoreProperties(ignoreUnknown = true)
        public record Detail(String message) {
        }

        public String message() {
            return commit == null || commit.message() == null ? "" : commit.message();
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Comparison(@JsonProperty("total_commits") int totalCommits, List<Commit> commits) {
        public Comparison {
            commits = commits == null ? List.of() : commits;
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record PullRequest(
            int number,
            String title,
            @JsonProperty("html_url") String htmlUrl,
            User user,
            List<Label> labels,
            @JsonProperty("merged_at") Instant mergedAt) {

        public PullRequest {
            labels = labels == null ? List.of() : labels;
        }

        public boolean merged() {
            return mergedAt != null;
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record User(String login) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Label(String name) {
    }
}
