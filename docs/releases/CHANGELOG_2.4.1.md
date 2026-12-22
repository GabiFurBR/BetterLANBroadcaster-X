# BetterLANBroadcasterX v2.4.1

Worlds opened with "Open to LAN" are now announced by BLBX, and you choose how in the game's own menu.

This version is only for **Fabric** and **NeoForge**. For every other platform, the current version is [2.4.0](https://github.com/GabiFurBR/BetterLANBroadcaster-X/releases/tag/v2.4.0).

## Added

- **"LAN announcement (BLBX)..." button** in the menu that opens a world to LAN. It leads to a screen where you can:
  - change the text your friends see in the list, with colors and a live preview;
  - turn the announcement off, so the world is open but does not show up in the list;
  - choose the network that announces the world.
- **All your networks at once.** Minecraft announces a world on one network only. BLBX announces it on all of them, including VPNs that behave like a local network, such as Radmin VPN.
- **`{player}` and `{world}`** in the text: the player who opened the world, and its name. `{online}`, `{max}`, `{version}` and `{server}` work too.
- The screen is available in the 18 languages of BLBX and follows the language of your game.

## Where is the button?

| Minecraft | Menu |
| :--- | :--- |
| 26.1 to 26.2 | Pause menu, **Open to LAN** |
| 26.3 or newer | Pause menu, **World Options...** |

## Good to know

- Only the player who opens the world needs BLBX. Friends do not install anything.
- If you change nothing, the text is the same as Minecraft's: `Player - World`.
- BLBX replaces the game's announcement, so the world does not show up twice. If BLBX cannot announce it, the game's announcement continues.
- The port is still chosen in Minecraft's own field.
- On Minecraft 26.1, the game hides "Open to LAN" while the world is open. Change the options before opening it.
- Friends who already have the Multiplayer screen open see a new text after leaving and reopening it. This is how Minecraft works.
- The options are saved in `config/betterlanbroadcasterx/lan-world.yml` and are used for all your worlds.
- Nothing changes on dedicated servers. The `/blb` commands exist only there.

## Updating from 2.4.0

Replace the JAR. There is nothing to configure.

## Downloads

| Platform | File |
| :--- | :--- |
| Fabric (needs Fabric API) | `BetterLANBroadcasterX-Fabric-2.4.1.jar` |
| NeoForge | `BetterLANBroadcasterX-NeoForge-2.4.1.jar` |

Both need Minecraft 26.1 or newer. Tested in the game on 26.1, 26.1.2, 26.2, 26.3 and 26.4.1.
