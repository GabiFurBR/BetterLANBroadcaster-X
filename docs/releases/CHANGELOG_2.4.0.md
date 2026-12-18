# BetterLANBroadcasterX v2.4.0

The MOTD can now show your Minecraft version, your server software and values from PlaceholderAPI.

## Added

- **`{version}`** shows the Minecraft version. On Velocity, BungeeCord and Waterfall it shows the range the proxy accepts, such as `1.7.2-26.2`.
- **`{server}`** shows the server software, such as `Paper` or `Velocity`.
- **PlaceholderAPI** works in the MOTD on Bukkit, Spigot, Paper and Purpur when it is installed. Values are refreshed every 5 seconds.
- **Anonymous metrics (bStats)** on Bukkit, Spigot, Paper, Purpur, Folia, BungeeCord, Waterfall and Sponge. Until now only Velocity had them. They show how many servers use each platform.

## Good to know

- The MOTD is announced to the whole network, so placeholders that need a player have no value.
- On Folia, PlaceholderAPI needs a version that supports Folia. This combination has not been tested yet.
- Players who already have the Multiplayer screen open see a new MOTD after leaving and reopening it. This is how Minecraft works.

- To turn metrics off, set `metrics-enabled: false` in `config.yml`, or use `/blb menu`. This setting already existed and is on by default. On Sponge, metrics are only sent if Sponge's own `config/sponge/metrics.conf` allows it. Fabric and NeoForge send nothing.

## Updating from 2.3.x

Replace the JAR. Your `config.yml` is kept and there are no new settings. If it has `metrics-enabled: true`, anonymous metrics start after the update.

## Downloads

| Platform | File |
| :--- | :--- |
| Bukkit, CraftBukkit, Spigot, Paper, Purpur, Folia (experimental) | `BetterLANBroadcasterX-2.4.0.jar` |
| Velocity | `BetterLANBroadcasterX-Velocity-2.4.0.jar` |
| BungeeCord, Waterfall | `BetterLANBroadcasterX-Bungee-2.4.0.jar` |
| Sponge | `BetterLANBroadcasterX-Sponge-2.4.0.jar` |
| Fabric | `BetterLANBroadcasterX-Fabric-2.4.0.jar` |
| NeoForge | `BetterLANBroadcasterX-NeoForge-2.4.0.jar` |
