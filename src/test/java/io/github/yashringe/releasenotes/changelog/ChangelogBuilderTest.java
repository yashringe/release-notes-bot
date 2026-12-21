package io.github.yashringe.releasenotes.changelog;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class ChangelogBuilderTest {

    private static final ReleaseInfo RELEASE = new ReleaseInfo("acme/shop", "https://github.com/acme/shop",
            "v1.2.0", "v1.1.0", "https://github.com/acme/shop/releases/tag/v1.2.0", LocalDate.of(2026, 10, 28));

    private final ChangelogBuilder builder = new ChangelogBuilder(
            List.of(new SectionRule("Security", List.of("security")),
                    new SectionRule("Features", List.of("feature", "enhancement")),
                    new SectionRule("Bug fixes", List.of("bug"))),
            List.of("skip-changelog"),
            "Other changes");

    @Test
    void groupsByFirstMatchingRuleInConfiguredOrder() {
        Changelog changelog = builder.build(RELEASE, List.of(
                pr(3, "Fix rounding", "bug"),
                pr(1, "Add CSV export", "enhancement"),
                pr(2, "Patch XXE in parser", "bug", "security")), List.of());

        assertThat(changelog.sections()).extracting(Changelog.Section::title)
                .containsExactly("Security", "Features", "Bug fixes");
        assertThat(changelog.sections().get(0).pullRequests()).extracting(PullRequestSummary::number)
                .containsExactly(2);
    }

    @Test
    void matchesLabelsIgnoringCase() {
        Changelog changelog = builder.build(RELEASE, List.of(pr(1, "Something", "Feature")), List.of());

        assertThat(changelog.sections().get(0).title()).isEqualTo("Features");
    }

    @Test
    void putsUnlabelledPullRequestsInFallbackSection() {
        Changelog changelog = builder.build(RELEASE, List.of(pr(7, "Refactor"), pr(8, "CI tweak", "ci")), List.of());

        assertThat(changelog.sections()).singleElement().satisfies(section -> {
            assertThat(section.title()).isEqualTo("Other changes");
            assertThat(section.pullRequests()).hasSize(2);
        });
    }

    @Test
    void dropsPullRequestsWithSkipLabel() {
        Changelog changelog = builder.build(RELEASE,
                List.of(pr(1, "Bump version", "Skip-Changelog"), pr(2, "Add login", "feature")), List.of());

        assertThat(changelog.pullRequestCount()).isEqualTo(1);
    }

    @Test
    void sortsPullRequestsByNumberWithinSection() {
        Changelog changelog = builder.build(RELEASE,
                List.of(pr(12, "c", "bug"), pr(4, "a", "bug"), pr(9, "b", "bug")), List.of());

        assertThat(changelog.sections().get(0).pullRequests()).extracting(PullRequestSummary::number)
                .containsExactly(4, 9, 12);
    }

    @Test
    void isEmptyWithoutPullRequestsOrCommits() {
        assertThat(builder.build(RELEASE, List.of(), List.of()).isEmpty()).isTrue();
    }

    static PullRequestSummary pr(int number, String title, String... labels) {
        return new PullRequestSummary(number, title, "https://github.com/acme/shop/pull/" + number,
                "dev" + number, Set.of(labels));
    }
}
