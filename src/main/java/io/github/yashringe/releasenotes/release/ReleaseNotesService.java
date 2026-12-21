package io.github.yashringe.releasenotes.release;

import io.github.yashringe.releasenotes.changelog.Changelog;
import io.github.yashringe.releasenotes.changelog.ChangelogBuilder;
import io.github.yashringe.releasenotes.changelog.ChangelogFormatter;
import io.github.yashringe.releasenotes.changelog.DirectCommit;
import io.github.yashringe.releasenotes.changelog.PullRequestSummary;
import io.github.yashringe.releasenotes.changelog.ReleaseInfo;
import io.github.yashringe.releasenotes.config.BotProperties;
import io.github.yashringe.releasenotes.github.GitHubClient;
import io.github.yashringe.releasenotes.github.GitHubModels.Commit;
import io.github.yashringe.releasenotes.github.GitHubModels.Label;
import io.github.yashringe.releasenotes.github.GitHubModels.PullRequest;
import io.github.yashringe.releasenotes.github.GitHubModels.Release;
import io.github.yashringe.releasenotes.github.RepoRef;
import io.github.yashringe.releasenotes.slack.SlackNotifier;
import io.github.yashringe.releasenotes.webhook.ReleaseEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Turns a "release published" event into release notes:
 * <ol>
 *   <li>find the previous release tag,</li>
 *   <li>list the commits between the two tags,</li>
 *   <li>map each commit to its merged pull request (one PR can own many commits),</li>
 *   <li>group the PRs by label, then post to Slack and fill in the release body.</li>
 * </ol>
 */
@Service
public class ReleaseNotesService {

    private static final Logger log = LoggerFactory.getLogger(ReleaseNotesService.class);

    private final GitHubClient github;
    private final SlackNotifier slack;
    private final ChangelogBuilder builder;
    private final ChangelogFormatter formatter;
    private final BotProperties properties;

    public ReleaseNotesService(GitHubClient github, SlackNotifier slack, ChangelogBuilder builder,
                               ChangelogFormatter formatter, BotProperties properties) {
        this.github = github;
        this.slack = slack;
        this.builder = builder;
        this.formatter = formatter;
        this.properties = properties;
    }

    /** Runs on a background thread so the webhook can be acknowledged immediately. */
    @Async
    public void handle(ReleaseEvent event) {
        try {
            Changelog changelog = generate(event);
            publish(event, changelog);
        } catch (RuntimeException e) {
            // Nothing upstream is waiting for this thread, so log with enough context to retry by hand.
            log.error("Failed to build release notes for {} {}", event.repository().fullName(),
                    event.release().tagName(), e);
        }
    }

    public Changelog generate(ReleaseEvent event) {
        RepoRef repo = RepoRef.parse(event.repository().fullName());
        ReleaseEvent.Release release = event.release();
        String tag = release.tagName();

        Optional<String> previousTag = findPreviousTag(repo, release);
        List<Commit> commits = previousTag
                .map(previous -> github.compare(repo, previous, tag).commits())
                .orElseGet(() -> github.commitsUpTo(repo, tag));

        if (commits.size() > properties.maxCommits()) {
            log.warn("{} {} has {} commits, only the newest {} are used", repo, tag, commits.size(),
                    properties.maxCommits());
            commits = commits.subList(commits.size() - properties.maxCommits(), commits.size());
        }

        Map<Integer, PullRequestSummary> pullRequests = new LinkedHashMap<>();
        List<DirectCommit> directCommits = new ArrayList<>();
        for (Commit commit : commits) {
            List<PullRequest> merged = github.pullRequestsForCommit(repo, commit.sha()).stream()
                    .filter(PullRequest::merged)
                    .toList();
            if (merged.isEmpty()) {
                if (!commit.message().startsWith("Merge ")) {
                    directCommits.add(new DirectCommit(commit.sha(), commit.message()));
                }
            } else {
                merged.forEach(pr -> pullRequests.putIfAbsent(pr.number(), toSummary(pr)));
            }
        }

        ReleaseInfo info = new ReleaseInfo(repo.toString(), event.repository().htmlUrl(), tag,
                previousTag.orElse(null), release.htmlUrl(), releaseDate(release.publishedAt()));
        Changelog changelog = builder.build(info, pullRequests.values(), directCommits);
        log.info("{} {}: {} pull requests, {} direct commits (previous tag: {})", repo, tag,
                changelog.pullRequestCount(), directCommits.size(), previousTag.orElse("none"));
        return changelog;
    }

    private void publish(ReleaseEvent event, Changelog changelog) {
        RepoRef repo = RepoRef.parse(event.repository().fullName());
        ReleaseEvent.Release release = event.release();

        // Never overwrite notes someone wrote by hand.
        boolean bodyIsEmpty = release.body() == null || release.body().isBlank();
        if (properties.updateReleaseBody() && bodyIsEmpty) {
            github.updateReleaseBody(repo, release.id(), formatter.toMarkdown(changelog));
            log.info("Updated release body of {} {}", repo, release.tagName());
        }
        if (slack.isEnabled()) {
            String fallback = release.tagName() + " released in " + repo;
            slack.post(fallback, formatter.toSlackBlocks(changelog));
        }
    }

    /**
     * The previous release is the newest published release created before this one. A stable
     * release skips pre-releases, so v2.0.0 is compared with v1.9.0 and not with v2.0.0-rc.2.
     */
    Optional<String> findPreviousTag(RepoRef repo, ReleaseEvent.Release current) {
        List<Release> releases = github.listReleases(repo);
        Instant currentCreated = releases.stream()
                .filter(r -> r.id() == current.id() || r.tagName().equals(current.tagName()))
                .map(Release::createdAt)
                .findFirst()
                .orElse(current.publishedAt());

        return releases.stream()
                .filter(r -> !r.draft())
                .filter(r -> current.prerelease() || !r.prerelease())
                .filter(r -> !r.tagName().equals(current.tagName()))
                .filter(r -> r.createdAt() != null && (currentCreated == null || r.createdAt().isBefore(currentCreated)))
                .max(Comparator.comparing(Release::createdAt))
                .map(Release::tagName);
    }

    private static PullRequestSummary toSummary(PullRequest pr) {
        return new PullRequestSummary(pr.number(), pr.title(), pr.htmlUrl(),
                pr.user() == null ? null : pr.user().login(),
                pr.labels().stream().map(Label::name).collect(Collectors.toSet()));
    }

    private static LocalDate releaseDate(Instant publishedAt) {
        return publishedAt == null ? null : LocalDate.ofInstant(publishedAt, ZoneOffset.UTC);
    }
}
