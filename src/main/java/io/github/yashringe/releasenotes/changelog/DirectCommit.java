package io.github.yashringe.releasenotes.changelog;

/** A commit that was pushed straight to the branch, without a pull request. */
public record DirectCommit(String sha, String message) {

    public String shortSha() {
        return sha.length() > 7 ? sha.substring(0, 7) : sha;
    }

    /** First line of the commit message, which is the summary by git convention. */
    public String subject() {
        int newline = message.indexOf('\n');
        return (newline < 0 ? message : message.substring(0, newline)).strip();
    }
}
