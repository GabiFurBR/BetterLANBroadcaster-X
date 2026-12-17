package com.betterlanbroadcasterx.core.update;

import java.util.Objects;

/**
 * A stable release published for the running platform.
 *
 * @param number version number (for example {@code "2.2.0"})
 * @param url    page where the release can be downloaded
 */
public record PublishedVersion(String number, String url) {

    public PublishedVersion {
        Objects.requireNonNull(number, "number must not be null");
        Objects.requireNonNull(url, "url must not be null");
    }
}
