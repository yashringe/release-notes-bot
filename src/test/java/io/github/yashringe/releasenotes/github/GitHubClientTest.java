package io.github.yashringe.releasenotes.github;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class GitHubClientTest {

    private static final RepoRef REPO = new RepoRef("acme", "shop");

    private MockRestServiceServer server;
    private GitHubClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://api.github.test");
        server = MockRestServiceServer.bindTo(builder).build();
        client = new GitHubClient(builder.build());
    }

    @Test
    void readsComparison() {
        server.expect(requestTo("https://api.github.test/repos/acme/shop/compare/v1.0.0...v1.1.0"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("""
                        {"total_commits": 2, "status": "ahead",
                         "commits": [
                           {"sha": "aaa111", "commit": {"message": "Add export (#12)"}},
                           {"sha": "bbb222", "commit": {"message": "Fix typo"}}
                         ]}
                        """, MediaType.APPLICATION_JSON));

        GitHubModels.Comparison comparison = client.compare(REPO, "v1.0.0", "v1.1.0");

        assertThat(comparison.totalCommits()).isEqualTo(2);
        assertThat(comparison.commits()).extracting(GitHubModels.Commit::sha).containsExactly("aaa111", "bbb222");
        server.verify();
    }

    @Test
    void readsPullRequestsForCommit() {
        server.expect(requestTo("https://api.github.test/repos/acme/shop/commits/aaa111/pulls"))
                .andRespond(withSuccess("""
                        [{"number": 12, "title": "Add export", "html_url": "https://github.com/acme/shop/pull/12",
                          "user": {"login": "alice"}, "labels": [{"name": "feature"}],
                          "merged_at": "2026-10-20T09:15:00Z", "state": "closed"}]
                        """, MediaType.APPLICATION_JSON));

        var pulls = client.pullRequestsForCommit(REPO, "aaa111");

        assertThat(pulls).singleElement().satisfies(pr -> {
            assertThat(pr.number()).isEqualTo(12);
            assertThat(pr.merged()).isTrue();
            assertThat(pr.user().login()).isEqualTo("alice");
            assertThat(pr.labels()).extracting(GitHubModels.Label::name).containsExactly("feature");
        });
    }

    @Test
    void sendsNewReleaseBody() {
        server.expect(requestTo("https://api.github.test/repos/acme/shop/releases/99"))
                .andExpect(method(HttpMethod.PATCH))
                .andExpect(content().json("{\"body\": \"## v1.1.0\"}"))
                .andRespond(withSuccess());

        client.updateReleaseBody(REPO, 99, "## v1.1.0");

        server.verify();
    }

    @Test
    void parsesOwnerAndName() {
        assertThat(RepoRef.parse("acme/shop")).isEqualTo(REPO);
    }
}
