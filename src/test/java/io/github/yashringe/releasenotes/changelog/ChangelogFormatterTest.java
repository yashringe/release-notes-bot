package io.github.yashringe.releasenotes.changelog;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class ChangelogFormatterTest {

    private static final ReleaseInfo RELEASE = new ReleaseInfo("acme/shop", "https://github.com/acme/shop",
            "v1.2.0", "v1.1.0", "https://github.com/acme/shop/releases/tag/v1.2.0", LocalDate.of(2026, 10, 28));

    private final ChangelogFormatter formatter = new ChangelogFormatter();

    @Test
    void rendersMarkdown() {
        Changelog changelog = new Changelog(RELEASE,
                List.of(new Changelog.Section("Features", List.of(
                        new PullRequestSummary(42, "Add CSV export", "https://github.com/acme/shop/pull/42",
                                "alice", Set.of("feature"))))),
                List.of(new DirectCommit("abcdef1234567", "Hotfix typo\n\nlonger description")));

        assertThat(formatter.toMarkdown(changelog)).isEqualTo("""
                ## v1.2.0 (2026-10-28)

                ### Features
                - Add CSV export ([#42](https://github.com/acme/shop/pull/42)) @alice

                ### Commits without a pull request
                - Hotfix typo (abcdef1)

                **Full diff:** https://github.com/acme/shop/compare/v1.1.0...v1.2.0
                """);
    }

    @Test
    void omitsCompareLinkForFirstRelease() {
        ReleaseInfo first = new ReleaseInfo("acme/shop", "https://github.com/acme/shop", "v0.1.0", null,
                null, null);

        String markdown = formatter.toMarkdown(new Changelog(first, List.of(), List.of()));

        assertThat(markdown).startsWith("## v0.1.0\n").contains("No changes").doesNotContain("compare");
    }

    @Test
    void escapesSlackControlCharacters() {
        Changelog changelog = new Changelog(RELEASE,
                List.of(new Changelog.Section("Bug fixes", List.of(
                        new PullRequestSummary(5, "Fix <script> & stuff", "https://x/5", "bob", Set.of())))),
                List.of());

        String text = String.join("\n", formatter.toSlackBlocks(changelog));

        assertThat(text).contains("Fix &lt;script&gt; &amp; stuff <https://x/5|#5>")
                .contains("*<https://github.com/acme/shop/releases/tag/v1.2.0|v1.2.0>*");
    }

    @Test
    void splitsLongChangelogsIntoBlocksUnderSlackLimit() {
        List<PullRequestSummary> many = new ArrayList<>();
        for (int i = 1; i <= 200; i++) {
            many.add(new PullRequestSummary(i, "Change number " + i + " with a reasonably long title",
                    "https://github.com/acme/shop/pull/" + i, "dev", Set.of()));
        }
        Changelog changelog = new Changelog(RELEASE, List.of(new Changelog.Section("Other", many)), List.of());

        List<String> blocks = formatter.toSlackBlocks(changelog);

        assertThat(blocks).hasSizeGreaterThan(1)
                .allSatisfy(b -> assertThat(b.length()).isLessThanOrEqualTo(ChangelogFormatter.SLACK_BLOCK_LIMIT));
        assertThat(String.join("\n", blocks)).contains("pull/1|#1>").contains("pull/200|#200>");
    }
}
