package com.betterlanbroadcasterx.core.placeholder;

import com.betterlanbroadcasterx.core.BlbxIdentity;

import java.util.Objects;

/**
 * Deterministic single-pass resolver for the built-in {@code {online}}, {@code {max}},
 * {@code {version}} and {@code {server}} placeholders.
 *
 * <p>Uses a single forward scan so literal braces or placeholder-like tokens are never double-expanded.</p>
 */
public final class CorePlaceholderResolver implements PlaceholderResolver {

    private final String minecraftVersion;
    private final String serverSoftware;

    /**
     * Leaves {@code {version}} and {@code {server}} untouched.
     */
    public CorePlaceholderResolver() {
        this(null, null);
    }

    /**
     * Both values stay the same while the server runs. An unknown ({@code null} or blank) value leaves
     * its placeholder untouched.
     *
     * @param minecraftVersion Minecraft version, or the supported range on proxies
     * @param serverSoftware   server software name, for example {@code "Paper"}
     */
    public CorePlaceholderResolver(String minecraftVersion, String serverSoftware) {
        this.minecraftVersion = orToken(minecraftVersion, BlbxIdentity.PLACEHOLDER_VERSION);
        this.serverSoftware = orToken(serverSoftware, BlbxIdentity.PLACEHOLDER_SERVER);
    }

    @Override
    public String resolve(String template, PlaceholderContext context) {
        Objects.requireNonNull(context, "context must not be null");
        if (template == null || template.isEmpty()) {
            return "";
        }

        StringBuilder result = new StringBuilder(template.length());
        String onlineValue = Integer.toString(context.onlinePlayers());
        String maxValue = Integer.toString(context.maxPlayers());

        int length = template.length();
        for (int index = 0; index < length; ) {
            if (template.startsWith(BlbxIdentity.PLACEHOLDER_ONLINE, index)) {
                result.append(onlineValue);
                index += BlbxIdentity.PLACEHOLDER_ONLINE.length();
            } else if (template.startsWith(BlbxIdentity.PLACEHOLDER_MAX, index)) {
                result.append(maxValue);
                index += BlbxIdentity.PLACEHOLDER_MAX.length();
            } else if (template.startsWith(BlbxIdentity.PLACEHOLDER_VERSION, index)) {
                result.append(minecraftVersion);
                index += BlbxIdentity.PLACEHOLDER_VERSION.length();
            } else if (template.startsWith(BlbxIdentity.PLACEHOLDER_SERVER, index)) {
                result.append(serverSoftware);
                index += BlbxIdentity.PLACEHOLDER_SERVER.length();
            } else {
                result.append(template.charAt(index));
                index++;
            }
        }
        return result.toString();
    }

    private static String orToken(String value, String token) {
        return value == null || value.isBlank() ? token : value;
    }
}
