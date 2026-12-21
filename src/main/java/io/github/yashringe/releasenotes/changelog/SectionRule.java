package io.github.yashringe.releasenotes.changelog;

import java.util.List;

/** A changelog section and the pull request labels that put a PR into it. */
public record SectionRule(String title, List<String> labels) {

    public SectionRule {
        if (title == null || title.isBlank()) {
            throw new IllegalArgumentException("section title must not be empty");
        }
        labels = labels == null ? List.of() : List.copyOf(labels);
    }
}
