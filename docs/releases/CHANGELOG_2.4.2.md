# BetterLANBroadcasterX v2.4.2

Players who use Forge or NeoForge now see your server in the LAN list.

## Fixed

- **Servers did not appear for players with NeoForge, or with Forge on Minecraft 1.18 or newer.** These games look for LAN servers on IPv6, and BLBX announced them only on IPv4. It now announces on both. This affected all platforms.
- **Worlds opened to LAN on Fabric** had the same problem: friends with NeoForge did not see them.

## Good to know

- Nothing changes for other players, and nobody sees the server twice because of this.
- For these players to see the server, it must accept connections on every address, which is the default: `server-ip` empty in `server.properties`, or `0.0.0.0` as the address of the proxy. With a fixed address they could not join, so BLBX does not announce to them.
- The server's computer needs IPv6 turned on. Windows and most systems already have it, and your internet provider does not need to support it. If your start command has `-Djava.net.preferIPv4Stack=true`, remove it.
- On Linux and macOS, with Forge or NeoForge on Minecraft 1.21.3 or older, players may see the server but fail to join, because the game loses part of the IPv6 address. [The wiki shows how to fix it](https://github.com/GabiFurBR/BetterLANBroadcaster-X/wiki/Troubleshooting#they-see-the-server-but-cannot-join) in the player's game.

## Updating from 2.4.0 or 2.4.1

Replace the JAR. There is nothing to configure.

If you come from 2.4.0 on Fabric or NeoForge, you also get the options for worlds opened to LAN, from [2.4.1](https://github.com/GabiFurBR/BetterLANBroadcaster-X/releases/tag/v2.4.1).

## Downloads

| Platform | File |
| :--- | :--- |
| Bukkit, CraftBukkit, Spigot, Paper, Purpur, Folia (experimental) | `BetterLANBroadcasterX-2.4.2.jar` |
| Velocity | `BetterLANBroadcasterX-Velocity-2.4.2.jar` |
| BungeeCord, Waterfall | `BetterLANBroadcasterX-Bungee-2.4.2.jar` |
| Sponge | `BetterLANBroadcasterX-Sponge-2.4.2.jar` |
| Fabric (needs Fabric API) | `BetterLANBroadcasterX-Fabric-2.4.2.jar` |
| NeoForge | `BetterLANBroadcasterX-NeoForge-2.4.2.jar` |
