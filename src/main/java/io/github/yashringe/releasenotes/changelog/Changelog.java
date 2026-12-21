package io.github.yashringe.releasenotes.changelog;

import java.util.List;

public record Changelog(ReleaseInfo release, List<Section> sections, List<DirectCommit> directCommits) {

    public Changelog {
        sections = List.copyOf(sections);
        directCommits = List.copyOf(directCommits);
    }

    public record Section(String title, List<PullRequestSummary> pullRequests) {
        public Section {
            pullRequests = List.copyOf(pullRequests);
        }
    }

    public boolean isEmpty() {
        return sections.isEmpty() && directCommits.isEmpty();
    }

    public int pullRequestCount() {
        return sections.stream().mapToInt(s -> s.pullRequests().size()).sum();
    }
}
