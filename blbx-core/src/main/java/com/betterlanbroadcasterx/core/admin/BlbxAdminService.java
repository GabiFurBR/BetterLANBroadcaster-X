package com.betterlanbroadcasterx.core.admin;

import com.betterlanbroadcasterx.core.config.BroadcastConfig;
import com.betterlanbroadcasterx.core.diagnostics.DoctorReport;
import com.betterlanbroadcasterx.core.i18n.SupportedLocale;
import com.betterlanbroadcasterx.core.network.BroadcasterStatus;

import java.util.concurrent.CompletableFuture;
import java.util.function.UnaryOperator;

/**
 * Shared administrative service layer used by both commands and the Control Panel.
 *
 * <p>All configuration mutations, lifecycle commands, reloads, and network diagnostics flow through
 * this service so commands and graphical menus never duplicate business logic or bypass validation.</p>
 */
public interface BlbxAdminService {

    String version();

    BroadcastConfig currentConfig();

    BroadcasterStatus broadcasterStatus();

    SupportedLocale activeLocale();

    CompletableFuture<AdminOperationResult<BroadcasterStatus>> startBroadcasting();

    CompletableFuture<AdminOperationResult<BroadcasterStatus>> stopBroadcasting();

    CompletableFuture<AdminOperationResult<AdminDiagnostics>> reloadAll();

    CompletableFuture<AdminOperationResult<BroadcastConfig>> applyConfig(BroadcastConfig candidate);

    CompletableFuture<AdminOperationResult<BroadcastConfig>> updateConfig(
            String settingKey,
            UnaryOperator<BroadcastConfig.Builder> mutator
    );

    CompletableFuture<AdminOperationResult<BroadcastConfig>> selectInterface(String selector);

    CompletableFuture<AdminOperationResult<BroadcastConfig>> addInterfaceExclusion(String entry);

    CompletableFuture<AdminOperationResult<BroadcastConfig>> removeInterfaceExclusion(String entry);

    CompletableFuture<AdminOperationResult<BroadcastConfig>> selectLanguage(String localeTag);

    CompletableFuture<AdminOperationResult<InterfaceDiagnostics>> inspectInterfaces();

    CompletableFuture<AdminOperationResult<AdminDiagnostics>> diagnostics();

    /**
     * Checks why the server may not appear on the LAN. Takes a few seconds, and only one check runs at a time.
     */
    CompletableFuture<AdminOperationResult<DoctorReport>> runDoctor();
}
