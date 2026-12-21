package io.github.yashringe.releasenotes.release;

import io.github.yashringe.releasenotes.changelog.Changelog;
import io.github.yashringe.releasenotes.changelog.ChangelogBuilder;
import io.github.yashringe.releasenotes.changelog.ChangelogFormatter;
import io.github.yashringe.releasenotes.changelog.DirectCommit;
import io.github.yashringe.releasenotes.changelog.PullRequestSummary;
import io.github.yashringe.releasenotes.changelog.SectionRule;
import io.github.yashringe.releasenotes.config.BotProperties;
import io.github.yashringe.releasenotes.github.GitHubClient;
import io.github.yashringe.releasenotes.github.GitHubModels.Commit;
import io.github.yashringe.releasenotes.github.GitHubModels.Comparison;
import io.github.yashringe.releasenotes.github.GitHubModels.Label;
import io.github.yashringe.releasenotes.github.GitHubModels.PullRequest;
import io.github.yashringe.releasenotes.github.GitHubModels.Release;
import io.github.yashringe.releasenotes.github.GitHubModels.User;
import io.github.yashringe.releasenotes.github.RepoRef;
import io.github.yashringe.releasenotes.slack.SlackNotifier;
import io.github.yashringe.releasenotes.webhook.ReleaseEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ReleaseNotesServiceTest {

    private static final RepoRef REPO = new RepoRef("acme", "shop");
    private static final Instant T0 = Instant.parse("2026-09-01T10:00:00Z");

    private final GitHubClient github = mock(GitHubClient.class);
    private final SlackNotifier slack = mock(SlackNotifier.class);
    private ReleaseNotesService service;

    @BeforeEach
    void setUp() {
        BotProperties properties = new BotProperties("secret", new BotProperties.GitHub("https://api.github.com", ""),
                "https://hooks.slack.test/x", true, 250, List.of("skip-changelog"), "Other changes",
                List.of(new SectionRule("Features", List.of("feature")), new SectionRule("Bug fixes", List.of("bug"))));
        ChangelogBuilder builder = new ChangelogBuilder(properties.sections(), properties.skipLabels(),
                properties.fallbackSection());
        service = new ReleaseNotesService(github, slack, builder, new ChangelogFormatter(), properties);
    }

    @Test
    void comparesWithPreviousStableReleaseAndSkipsPreReleases() {
        when(github.listReleases(REPO)).thenReturn(List.of(
                release(4, "v2.0.0", false, T0.plusSeconds(400)),
                release(3, "v2.0.0-rc.1", true, T0.plusSeconds(300)),
                release(2, "v1.9.0", false, T0.plusSeconds(200)),
                release(1, "v1.8.0", false, T0.plusSeconds(100))));

        assertThat(service.findPreviousTag(REPO, event("v2.0.0", 4, false, null).release())).contains("v1.9.0");
    }

    @Test
    void preReleaseComparesWithPreviousPreRelease() {
        when(github.listReleases(REPO)).thenReturn(List.of(
                release(5, "v2.0.0-rc.2", true, T0.plusSeconds(500)),
                release(3, "v2.0.0-rc.1", true, T0.plusSeconds(300)),
                release(2, "v1.9.0", false, T0.plusSeconds(200))));

        assertThat(service.findPreviousTag(REPO, event("v2.0.0-rc.2", 5, true, null).release()))
                .contains("v2.0.0-rc.1");
    }

    @Test
    void firstReleaseHasNoPreviousTag() {
        when(github.listReleases(REPO)).thenReturn(List.of(release(1, "v0.1.0", false, T0)));

        assertThat(service.findPreviousTag(REPO, event("v0.1.0", 1, false, null).release())).isEmpty();
    }

    @Test
    void mapsCommitsToPullRequestsOnceAndKeepsDirectCommits() {
        when(github.listReleases(REPO)).thenReturn(List.of(
                release(2, "v1.1.0", false, T0.plusSeconds(100)), release(1, "v1.0.0", false, T0)));
        when(github.compare(REPO, "v1.0.0", "v1.1.0")).thenReturn(new Comparison(4, List.of(
                commit("c1", "Add export part 1"),
                commit("c2", "Add export part 2"),
                commit("c3", "Merge branch 'main' into feature"),
                commit("c4", "Fix README typo"))));
        PullRequest export = pull(12, "Add export", "feature");
        when(github.pullRequestsForCommit(REPO, "c1")).thenReturn(List.of(export));
        when(github.pullRequestsForCommit(REPO, "c2")).thenReturn(List.of(export));
        when(github.pullRequestsForCommit(REPO, "c3")).thenReturn(List.of());
        when(github.pullRequestsForCommit(REPO, "c4")).thenReturn(List.of());

        Changelog changelog = service.generate(event("v1.1.0", 2, false, null));

        assertThat(changelog.pullRequestCount()).isEqualTo(1);
        assertThat(changelog.sections().get(0).pullRequests()).extracting(PullRequestSummary::number)
                .containsExactly(12);
        assertThat(changelog.directCommits()).extracting(DirectCommit::sha).containsExactly("c4");
        assertThat(changelog.release().compareUrl()).isEqualTo("https://github.com/acme/shop/compare/v1.0.0...v1.1.0");
    }

    @Test
    void handleUpdatesEmptyReleaseBodyAndPostsToSlack() {
        stubSingleRelease();
        when(slack.isEnabled()).thenReturn(true);

        service.handle(event("v0.1.0", 1, false, ""));

        verify(github).updateReleaseBody(eq(REPO), eq(1L), startsWith("## v0.1.0"));
        verify(slack).post(eq("v0.1.0 released in acme/shop"), anyList());
    }

    @Test
    void handleKeepsReleaseBodyWrittenByHand() {
        stubSingleRelease();

        service.handle(event("v0.1.0", 1, false, "Hand-written notes"));

        verify(github, never()).updateReleaseBody(eq(REPO), anyLong(), anyString());
    }

    private void stubSingleRelease() {
        when(github.listReleases(REPO)).thenReturn(List.of(release(1, "v0.1.0", false, T0)));
        when(github.commitsUpTo(REPO, "v0.1.0")).thenReturn(List.of(commit("c1", "Initial commit")));
        when(github.pullRequestsForCommit(REPO, "c1")).thenReturn(List.of());
    }

    private static ReleaseEvent event(String tag, long id, boolean prerelease, String body) {
        return new ReleaseEvent("published",
                new ReleaseEvent.Release(id, tag, "https://github.com/acme/shop/releases/tag/" + tag, false,
                        prerelease, T0.plusSeconds(1000), body),
                new ReleaseEvent.Repository("acme/shop", "https://github.com/acme/shop"));
    }

    private static Release release(long id, String tag, boolean prerelease, Instant created) {
        return new Release(id, tag, false, prerelease, created);
    }

    private static Commit commit(String sha, String message) {
        return new Commit(sha, new Commit.Detail(message));
    }

    private static PullRequest pull(int number, String title, String label) {
        return new PullRequest(number, title, "https://github.com/acme/shop/pull/" + number, new User("alice"),
                List.of(new Label(label)), T0);
    }
}
