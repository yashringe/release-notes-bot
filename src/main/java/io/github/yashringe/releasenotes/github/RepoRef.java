package io.github.yashringe.releasenotes.github;

/**
 * Owner and name kept separate so they can be URI template variables. Passing "owner/name"
 * as a single variable would encode the slash as %2F and GitHub would answer 404.
 */
public record RepoRef(String owner, String name) {

    public static RepoRef parse(String fullName) {
        if (fullName == null) {
            throw new IllegalArgumentException("repository name is missing");
        }
        int slash = fullName.indexOf('/');
        if (slash <= 0 || slash == fullName.length() - 1 || fullName.indexOf('/', slash + 1) >= 0) {
            throw new IllegalArgumentException("expected owner/name but got: " + fullName);
        }
        return new RepoRef(fullName.substring(0, slash), fullName.substring(slash + 1));
    }

    @Override
    public String toString() {
        return owner + "/" + name;
    }
}
