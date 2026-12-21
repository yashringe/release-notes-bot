package io.github.yashringe.releasenotes.changelog;

import java.util.Set;

public record PullRequestSummary(int number, String title, String url, String author, Set<String> labels) {

    public PullRequestSummary {
        labels = labels == null ? Set.of() : Set.copyOf(labels);
    }
}
