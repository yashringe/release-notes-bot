package io.github.yashringe.releasenotes.changelog;

import java.util.ArrayList;
import java.util.List;

/**
 * Renders a {@link Changelog} as GitHub Markdown (for the release body) and as Slack
 * "mrkdwn" (for the channel post). The two formats differ in link and bold syntax, and
 * Slack needs {@code & < >} escaped.
 */
public final class ChangelogFormatter {

    /** Slack rejects section blocks whose text is longer than 3000 characters. */
    static final int SLACK_BLOCK_LIMIT = 3000;

    public String toMarkdown(Changelog changelog) {
        ReleaseInfo release = changelog.release();
        StringBuilder md = new StringBuilder();
        md.append("## ").append(release.tag());
        if (release.date() != null) {
            md.append(" (").append(release.date()).append(')');
        }
        md.append("\n\n");

        if (changelog.isEmpty()) {
            md.append("No changes since the previous release.\n\n");
        }
        for (Changelog.Section section : changelog.sections()) {
            md.append("### ").append(section.title()).append('\n');
            for (PullRequestSummary pr : section.pullRequests()) {
                md.append("- ").append(pr.title().strip())
                        .append(" ([#").append(pr.number()).append("](").append(pr.url()).append("))");
                if (pr.author() != null) {
                    md.append(" @").append(pr.author());
                }
                md.append('\n');
            }
            md.append('\n');
        }
        if (!changelog.directCommits().isEmpty()) {
            md.append("### Commits without a pull request\n");
            for (DirectCommit commit : changelog.directCommits()) {
                md.append("- ").append(commit.subject()).append(" (").append(commit.shortSha()).append(")\n");
            }
            md.append('\n');
        }
        if (release.compareUrl() != null) {
            md.append("**Full diff:** ").append(release.compareUrl()).append('\n');
        }
        return md.toString();
    }

    /**
     * Returns one string per Slack section block, each under the size limit. Lines are never
     * split, so a block boundary always falls between two bullet points.
     */
    public List<String> toSlackBlocks(Changelog changelog) {
        ReleaseInfo release = changelog.release();
        List<String> lines = new ArrayList<>();
        String heading = release.releaseUrl() == null
                ? "*" + escape(release.tag()) + "*"
                : "*<" + release.releaseUrl() + "|" + escape(release.tag()) + ">*";
        lines.add(heading + " released in " + escape(release.repository()));

        if (changelog.isEmpty()) {
            lines.add("_No changes since the previous release._");
        }
        for (Changelog.Section section : changelog.sections()) {
            lines.add("");
            lines.add("*" + escape(section.title()) + "*");
            for (PullRequestSummary pr : section.pullRequests()) {
                lines.add("• " + escape(pr.title().strip()) + " <" + pr.url() + "|#" + pr.number() + ">");
            }
        }
        if (!changelog.directCommits().isEmpty()) {
            lines.add("");
            lines.add("*Commits without a pull request*");
            changelog.directCommits().forEach(c ->
                    lines.add("• " + escape(c.subject()) + " `" + c.shortSha() + "`"));
        }
        if (release.compareUrl() != null) {
            lines.add("");
            lines.add("<" + release.compareUrl() + "|Full diff>");
        }
        return pack(lines);
    }

    private static List<String> pack(List<String> lines) {
        List<String> blocks = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        for (String raw : lines) {
            String line = raw.length() > SLACK_BLOCK_LIMIT ? raw.substring(0, SLACK_BLOCK_LIMIT - 1) + "…" : raw;
            int extra = current.isEmpty() ? line.length() : line.length() + 1;
            if (current.length() + extra > SLACK_BLOCK_LIMIT) {
                blocks.add(current.toString());
                current.setLength(0);
            }
            if (!current.isEmpty()) {
                current.append('\n');
            }
            current.append(line);
        }
        if (!current.isEmpty()) {
            blocks.add(current.toString());
        }
        return blocks;
    }

    static String escape(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
