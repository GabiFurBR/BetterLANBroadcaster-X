# BetterLANBroadcasterX v2.2.0

BLBX is now also a **Fabric** and **NeoForge** mod, and it tells you when a new version is out.

## Added

- **Fabric and NeoForge support** for dedicated servers on Minecraft 26.1 to 26.4, with the same commands, menu, settings and 18 languages as the plugins. Players do not need to install anything.
- **Update notifications:** the console and administrators are told when a new version for their Minecraft version is available on Modrinth, with a clickable link. Nothing is downloaded automatically.
- New `update-check` setting, also available in the menu under General Settings. Set it to `false` to turn the notifications off.

## Fixed

- Broadcasting could not start when Java was set to prefer IPv6 addresses (`java.net.preferIPv6Addresses`).

## Good to know

- **Fabric** requires [Fabric API](https://modrinth.com/mod/fabric-api).
- On Fabric and NeoForge, `/blb` requires operator level 3 or higher.
- NeoForge for Minecraft 26.4 was still in beta when this version was tested.
- The update check contacts `api.modrinth.com` when the server starts and every 12 hours.

## Updating from 2.1.x

Replace the JAR. Your `config.yml` is kept, and update notifications are on by default.

## Downloads

| Platform | File |
| :--- | :--- |
| Bukkit, CraftBukkit, Spigot, Paper, Purpur, Folia (experimental) | `BetterLANBroadcasterX-2.2.0.jar` |
| Velocity | `BetterLANBroadcasterX-Velocity-2.2.0.jar` |
| BungeeCord, Waterfall | `BetterLANBroadcasterX-Bungee-2.2.0.jar` |
| Sponge | `BetterLANBroadcasterX-Sponge-2.2.0.jar` |
| Fabric | `BetterLANBroadcasterX-Fabric-2.2.0.jar` |
| NeoForge | `BetterLANBroadcasterX-NeoForge-2.2.0.jar` |
