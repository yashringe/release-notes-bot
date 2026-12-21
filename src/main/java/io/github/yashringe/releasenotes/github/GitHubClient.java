package io.github.yashringe.releasenotes.github;

import io.github.yashringe.releasenotes.github.GitHubModels.Commit;
import io.github.yashringe.releasenotes.github.GitHubModels.Comparison;
import io.github.yashringe.releasenotes.github.GitHubModels.PullRequest;
import io.github.yashringe.releasenotes.github.GitHubModels.Release;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Map;

/**
 * Thin wrapper around the GitHub REST endpoints the bot needs. Base URL, API version and
 * token are set on the {@link RestClient} in the configuration class, so this class works
 * the same against github.com, GitHub Enterprise or a mock server in tests.
 */
public class GitHubClient {

    private static final ParameterizedTypeReference<List<Release>> RELEASES = new ParameterizedTypeReference<>() { };
    private static final ParameterizedTypeReference<List<Commit>> COMMITS = new ParameterizedTypeReference<>() { };
    private static final ParameterizedTypeReference<List<PullRequest>> PULLS = new ParameterizedTypeReference<>() { };

    private final RestClient rest;

    public GitHubClient(RestClient rest) {
        this.rest = rest;
    }

    /** Newest 100 releases. GitHub returns them newest first. */
    public List<Release> listReleases(RepoRef repo) {
        return orEmpty(rest.get()
                .uri("/repos/{owner}/{name}/releases?per_page=100", repo.owner(), repo.name())
                .retrieve()
                .body(RELEASES));
    }

    /** Commits reachable from {@code head} but not from {@code base}, oldest first (max 250). */
    public Comparison compare(RepoRef repo, String base, String head) {
        Comparison comparison = rest.get()
                .uri("/repos/{owner}/{name}/compare/{base}...{head}", repo.owner(), repo.name(), base, head)
                .retrieve()
                .body(Comparison.class);
        return comparison == null ? new Comparison(0, List.of()) : comparison;
    }

    /** Used for the very first release, where there is no previous tag to compare with. */
    public List<Commit> commitsUpTo(RepoRef repo, String head) {
        return orEmpty(rest.get()
                .uri("/repos/{owner}/{name}/commits?sha={head}&per_page=100", repo.owner(), repo.name(), head)
                .retrieve()
                .body(COMMITS));
    }

    /** Pull requests that contain the given commit. Works for merge, squash and rebase merges. */
    public List<PullRequest> pullRequestsForCommit(RepoRef repo, String sha) {
        return orEmpty(rest.get()
                .uri("/repos/{owner}/{name}/commits/{sha}/pulls", repo.owner(), repo.name(), sha)
                .retrieve()
                .body(PULLS));
    }

    public void updateReleaseBody(RepoRef repo, long releaseId, String body) {
        rest.patch()
                .uri("/repos/{owner}/{name}/releases/{id}", repo.owner(), repo.name(), releaseId)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("body", body))
                .retrieve()
                .toBodilessEntity();
    }

    private static <T> List<T> orEmpty(List<T> list) {
        return list == null ? List.of() : list;
    }
}
