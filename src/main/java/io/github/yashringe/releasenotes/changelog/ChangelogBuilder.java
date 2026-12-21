package io.github.yashringe.releasenotes.changelog;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Sorts pull requests into sections by label.
 * <ul>
 *   <li>Rules are checked in the configured order and the first match wins, so a PR labelled
 *       both {@code security} and {@code dependencies} lands in whichever section comes first.</li>
 *   <li>Label matching ignores case ({@code Bug} and {@code bug} are the same label).</li>
 *   <li>PRs carrying a skip label are left out entirely.</li>
 *   <li>PRs that match no rule go into the fallback section, so nothing is silently dropped.</li>
 * </ul>
 */
public final class ChangelogBuilder {

    private final List<SectionRule> rules;
    private final Set<String> skipLabels;
    private final String fallbackTitle;

    public ChangelogBuilder(List<SectionRule> rules, Collection<String> skipLabels, String fallbackTitle) {
        this.rules = List.copyOf(rules);
        this.skipLabels = normalise(skipLabels);
        this.fallbackTitle = fallbackTitle == null || fallbackTitle.isBlank() ? "Other changes" : fallbackTitle;
    }

    public Changelog build(ReleaseInfo release, Collection<PullRequestSummary> pullRequests,
                           List<DirectCommit> directCommits) {
        Map<String, List<PullRequestSummary>> bySection = new LinkedHashMap<>();
        rules.forEach(rule -> bySection.put(rule.title(), new ArrayList<>()));
        bySection.putIfAbsent(fallbackTitle, new ArrayList<>());

        pullRequests.stream()
                .sorted(Comparator.comparingInt(PullRequestSummary::number))
                .filter(pr -> !hasAny(pr, skipLabels))
                .forEach(pr -> bySection.get(sectionFor(pr)).add(pr));

        List<Changelog.Section> sections = bySection.entrySet().stream()
                .filter(e -> !e.getValue().isEmpty())
                .map(e -> new Changelog.Section(e.getKey(), e.getValue()))
                .toList();
        return new Changelog(release, sections, directCommits);
    }

    private String sectionFor(PullRequestSummary pr) {
        return rules.stream()
                .filter(rule -> hasAny(pr, normalise(rule.labels())))
                .map(SectionRule::title)
                .findFirst()
                .orElse(fallbackTitle);
    }

    private static boolean hasAny(PullRequestSummary pr, Set<String> wanted) {
        return pr.labels().stream().map(ChangelogBuilder::normaliseLabel).anyMatch(wanted::contains);
    }

    private static Set<String> normalise(Collection<String> labels) {
        return labels == null ? Set.of()
                : labels.stream().map(ChangelogBuilder::normaliseLabel).collect(Collectors.toUnmodifiableSet());
    }

    private static String normaliseLabel(String label) {
        return label.strip().toLowerCase(Locale.ROOT);
    }
}
