package com.betterlanbroadcasterx.core.admin;

import java.util.Map;
import java.util.Objects;

/**
 * Structured, localized-ready result returned by {@link BlbxAdminService} operations.
 *
 * @param success      {@code true} if the operation completed successfully
 * @param messageKey   canonical translation key describing the outcome
 * @param messageArgs  named placeholder arguments for {@code messageKey}
 * @param value        optional payload produced by the operation (may be {@code null} on failure)
 * @param errorDetail  optional diagnostic detail when {@code success} is {@code false}
 */
public record AdminOperationResult<T>(
        boolean success,
        String messageKey,
        Map<String, String> messageArgs,
        T value,
        String errorDetail
) {

    public AdminOperationResult {
        Objects.requireNonNull(messageKey, "messageKey must not be null");
        messageArgs = messageArgs == null ? Map.of() : Map.copyOf(messageArgs);
    }

    public static <T> AdminOperationResult<T> ok(String messageKey, T value) {
        return new AdminOperationResult<>(true, messageKey, Map.of(), value, null);
    }

    public static <T> AdminOperationResult<T> ok(String messageKey, Map<String, String> args, T value) {
        return new AdminOperationResult<>(true, messageKey, args, value, null);
    }

    public static <T> AdminOperationResult<T> failure(String messageKey, String errorDetail) {
        Map<String, String> args = errorDetail == null ? Map.of() : Map.of("error", errorDetail);
        return new AdminOperationResult<>(false, messageKey, args, null, errorDetail);
    }

    public static <T> AdminOperationResult<T> failure(
            String messageKey,
            Map<String, String> args,
            String errorDetail
    ) {
        return new AdminOperationResult<>(false, messageKey, args, null, errorDetail);
    }
}
