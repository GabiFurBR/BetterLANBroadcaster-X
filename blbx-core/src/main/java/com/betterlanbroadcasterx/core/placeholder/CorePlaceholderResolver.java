package com.betterlanbroadcasterx.core.placeholder;

import com.betterlanbroadcasterx.core.BlbxIdentity;

import java.util.Objects;

/**
 * Deterministic single-pass resolver for the built-in {@code {online}} and {@code {max}} placeholders.
 *
 * <p>Uses a single forward scan so literal braces or placeholder-like tokens are never double-expanded.</p>
 */
public final class CorePlaceholderResolver implements PlaceholderResolver {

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
            } else {
                result.append(template.charAt(index));
                index++;
            }
        }
        return result.toString();
    }
}
