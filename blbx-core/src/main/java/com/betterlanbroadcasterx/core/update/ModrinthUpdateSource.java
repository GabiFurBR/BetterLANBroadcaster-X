package com.betterlanbroadcasterx.core.update;

import dev.dejvokep.boostedyaml.YamlDocument;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * {@link UpdateSource} backed by the public Modrinth API.
 *
 * <p>Only releases that support the running loader and Minecraft version are returned, so servers are
 * never told about an update they cannot install.</p>
 */
public final class ModrinthUpdateSource implements UpdateSource {

    private static final String PROJECT_ID = "83iYpmV4";
    private static final String VERSION_PAGE = "https://modrinth.com/plugin/betterlanbroadcaster-x/version/";
    private static final String USER_AGENT = "BetterLANBroadcasterX update checker";
    private static final int TIMEOUT_MILLIS = 10_000;
    private static final int MAX_RESPONSE_BYTES = 2 * 1024 * 1024;
    private static final Pattern RELEASE_NUMBER = Pattern.compile("^\\d+(?:\\.\\d+)+");

    private final URI uri;

    /**
     * @param minecraftVersion running version in any platform format (for example
     *                         {@code "1.21.11-R0.1-SNAPSHOT"}), or {@code null} when it does not apply
     */
    public ModrinthUpdateSource(String loader, String minecraftVersion) {
        Objects.requireNonNull(loader, "loader must not be null");
        StringBuilder query = new StringBuilder("https://api.modrinth.com/v2/project/" + PROJECT_ID + "/version")
                .append("?include_changelog=false&loaders=").append(jsonArray(loader));
        String release = releaseNumber(minecraftVersion);
        if (release != null) {
            query.append("&game_versions=").append(jsonArray(release));
        }
        this.uri = URI.create(query.toString());
    }

    @Override
    public List<PublishedVersion> fetch() throws IOException {
        HttpURLConnection connection = (HttpURLConnection) uri.toURL().openConnection();
        connection.setConnectTimeout(TIMEOUT_MILLIS);
        connection.setReadTimeout(TIMEOUT_MILLIS);
        connection.setRequestProperty("User-Agent", USER_AGENT);
        try {
            int status = connection.getResponseCode();
            if (status != HttpURLConnection.HTTP_OK) {
                throw new IOException("Modrinth answered with HTTP " + status + ".");
            }
            try (InputStream body = connection.getInputStream()) {
                byte[] json = body.readNBytes(MAX_RESPONSE_BYTES + 1);
                if (json.length > MAX_RESPONSE_BYTES) {
                    throw new IOException("Modrinth response is too large.");
                }
                return parse(json);
            }
        } finally {
            connection.disconnect();
        }
    }

    URI uri() {
        return uri;
    }

    /**
     * Parses the JSON array returned by Modrinth. JSON is valid YAML, so the bundled YAML parser is reused
     * instead of shipping a JSON library.
     */
    static List<PublishedVersion> parse(byte[] json) throws IOException {
        ByteArrayOutputStream document = new ByteArrayOutputStream(json.length + 16);
        document.writeBytes("{\"versions\": ".getBytes(StandardCharsets.UTF_8));
        document.writeBytes(json);
        document.write('}');

        List<Map<?, ?>> versions;
        try {
            versions = YamlDocument.create(new ByteArrayInputStream(document.toByteArray())).getMapList("versions");
        } catch (RuntimeException exception) {
            throw new IOException("Modrinth response could not be read.", exception);
        }

        List<PublishedVersion> releases = new ArrayList<>();
        for (Map<?, ?> version : versions) {
            if ("release".equals(version.get("version_type"))
                    && version.get("id") instanceof String id
                    && version.get("version_number") instanceof String number) {
                releases.add(new PublishedVersion(number, VERSION_PAGE + id));
            }
        }
        return List.copyOf(releases);
    }

    private static String releaseNumber(String minecraftVersion) {
        if (minecraftVersion == null) {
            return null;
        }
        Matcher matcher = RELEASE_NUMBER.matcher(minecraftVersion.trim());
        return matcher.find() ? matcher.group() : null;
    }

    private static String jsonArray(String value) {
        return URLEncoder.encode("[\"" + value + "\"]", StandardCharsets.UTF_8);
    }
}
