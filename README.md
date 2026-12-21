# release-notes-bot

[![CI](https://github.com/yashringe/release-notes-bot/actions/workflows/ci.yml/badge.svg)](https://github.com/yashringe/release-notes-bot/actions/workflows/ci.yml)

A small Spring Boot service that writes release notes for you. When a release is published on GitHub, the bot:

1. checks the webhook signature (HMAC-SHA256),
2. finds the previous release tag,
3. lists the commits between the two tags and maps each one to its merged pull request,
4. groups the pull requests by label (Features, Bug fixes, Security, ...),
5. writes the result into the GitHub release body (only if it is empty) and posts it to Slack.

```
GitHub ──webhook──▶ /webhooks/github ──202──▶ GitHub
                         │
                         ▼ (async, virtual thread)
                 ReleaseNotesService
                  │            │
          GitHub REST API    Slack webhook
   (releases, compare, PRs)
```

Example output in the release body:

```markdown
## v1.2.0 (2026-10-28)

### Features
- Add CSV export ([#42](https://github.com/acme/shop/pull/42)) @alice

### Bug fixes
- Fix rounding of negative amounts ([#45](https://github.com/acme/shop/pull/45)) @bob

**Full diff:** https://github.com/acme/shop/compare/v1.1.0...v1.2.0
```

## Tech

Java 21, Spring Boot 3.5 (Web, Validation, Actuator), `RestClient`, JUnit 5, Mockito, `MockRestServiceServer`, Docker, Kubernetes manifests, GitHub Actions, Dependabot.

## Running it locally

You need JDK 21 and Maven (or run `mvn wrapper:wrapper` once to add `./mvnw`).

```bash
export GITHUB_WEBHOOK_SECRET=change-me
export GITHUB_TOKEN=github_pat_xxx          # fine-grained token: Contents read/write on the repo
export SLACK_WEBHOOK_URL=https://hooks.slack.com/services/...   # optional
mvn spring-boot:run
```

Send a signed test event (it uses the fixture in `src/test/resources/fixtures`):

```bash
./scripts/send-test-webhook.sh
```

With Docker:

```bash
docker build -t release-notes-bot .
docker run --rm -p 8080:8080 --env-file .env release-notes-bot
```

### Connecting a real repository

1. Expose your local port, for example with `npx smee-client --url https://smee.io/<channel> --target http://localhost:8080/webhooks/github` or `ngrok http 8080`.
2. In the repository: **Settings → Webhooks → Add webhook**. Payload URL = your public URL + `/webhooks/github`, content type `application/json`, the same secret as `GITHUB_WEBHOOK_SECRET`, and select only the **Releases** event.
3. Publish a release. The bot answers the delivery with `202` and fills in the release body a few seconds later.

## Configuration

Everything lives under `bot.*` in `application.yml` and can be overridden with environment variables.

| Property | Default | Meaning |
|---|---|---|
| `bot.webhook-secret` | (required) | Shared secret for the HMAC check. The app does not start without it. |
| `bot.github.token` | empty | Token for the GitHub API. Without it you get the anonymous rate limit (60 requests/hour). |
| `bot.github.api-url` | `https://api.github.com` | Change for GitHub Enterprise. |
| `bot.slack-webhook-url` | empty | Slack posting is skipped when empty. |
| `bot.update-release-body` | `true` | Write the notes into the release if its body is empty. |
| `bot.max-commits` | `250` | Upper limit of commits to look at (also the limit of GitHub's compare API). |
| `bot.skip-labels` | `skip-changelog` | PRs with any of these labels are left out. |
| `bot.sections` | see yml | Ordered list of `{title, labels}`. First match wins. |

## Design decisions

- **Raw body for the signature.** The controller takes the body as `byte[]`. Parsing to JSON first and serialising again could change whitespace or key order, and the HMAC would no longer match.
- **Constant-time comparison.** `MessageDigest.isEqual` takes the same time wherever the first wrong byte is, so an attacker cannot learn the correct signature from response times.
- **Signature check before the duplicate check.** Otherwise unsigned requests could fill the cache of delivery ids and push real ones out.
- **Reply first, work later.** GitHub gives a webhook 10 seconds. Fetching PRs for 100 commits can take longer, so the work runs with `@Async` on virtual threads and the endpoint returns `202 Accepted`.
- **Idempotency.** GitHub redelivers on timeouts. Each `X-GitHub-Delivery` id is processed once. The cache is in memory, which is enough for one replica; for more replicas it would move to Redis or a table with a unique constraint.
- **Commits to PRs, not a date search.** The bot uses `/commits/{sha}/pulls` for every commit in the compare range. Searching for "PRs merged after the last tag date" is simpler but picks up PRs merged into other branches.
- **Stable releases skip pre-releases.** `v2.0.0` is compared with `v1.9.0`, not with `v2.0.0-rc.1`, so the notes cover everything users of the last stable version get.
- **Hand-written notes win.** The release body is only filled in when it is empty.
- **Plain Java core.** `SignatureVerifier`, `ChangelogBuilder` and `ChangelogFormatter` have no Spring imports. They are created in `BotConfiguration` and tested without starting a context.

## Tests

```bash
mvn verify
```

- Unit tests for the signature check (including GitHub's published test vector), changelog grouping, Markdown/Slack formatting and the duplicate cache.
- `GitHubClientTest` runs the real HTTP client against `MockRestServiceServer`.
- `ReleaseNotesServiceTest` covers previous-tag selection, PR de-duplication and "don't overwrite hand-written notes".
- `GitHubWebhookControllerTest` starts the Spring context and sends signed and unsigned requests through MockMvc.

## Deploying

`deploy/k8s/` contains a Deployment and Service with readiness/liveness probes on the Actuator endpoints, resource limits, a non-root user and a read-only root filesystem. Create the secret first (see `secret.example.yaml`), then `kubectl apply -f deploy/k8s/deployment.yaml`.

## Ideas for later

- Store processed delivery ids in Redis so the service can run with more than one replica.
- Use a GitHub App instead of a personal token, so the bot can be installed on many repositories.
- Use the GraphQL API to fetch commits and their PRs in one request instead of one call per commit.
