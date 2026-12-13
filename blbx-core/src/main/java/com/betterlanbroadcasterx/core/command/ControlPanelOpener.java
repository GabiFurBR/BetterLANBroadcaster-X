package com.betterlanbroadcasterx.core.command;

import com.betterlanbroadcasterx.core.menu.ControlPanelSession;
import com.betterlanbroadcasterx.core.menu.MenuView;

/**
 * Port invoked by {@link BlbxCommandRouter} when a supported sender requests {@code /blbx menu}.
 *
 * <p>Future Paper adapters implement this port to render {@link MenuView} into a native 54-slot
 * chest inventory. Platforms without chest inventories (such as Velocity) do not open a GUI.</p>
 */
@FunctionalInterface
public interface ControlPanelOpener {

    void open(CommandSender sender, ControlPanelSession session, MenuView initialView);
}
