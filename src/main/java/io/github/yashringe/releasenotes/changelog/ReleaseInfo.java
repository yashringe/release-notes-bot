package io.github.yashringe.releasenotes.changelog;

import java.time.LocalDate;

/**
 * @param repository   "owner/name"
 * @param repositoryUrl web URL of the repository, used to build the compare link
 * @param previousTag  {@code null} for the first release of a repository
 */
public record ReleaseInfo(String repository, String repositoryUrl, String tag, String previousTag,
                          String releaseUrl, LocalDate date) {

    public String compareUrl() {
        if (previousTag == null || repositoryUrl == null) {
            return null;
        }
        return repositoryUrl + "/compare/" + previousTag + "..." + tag;
    }
}
