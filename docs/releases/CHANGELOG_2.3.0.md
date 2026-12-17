# BetterLANBroadcasterX v2.3.0

BLBX can now tell you why your server does not appear on the LAN, and every setting can be changed with a command.

## Added

- **`/blb doctor`** checks this computer and explains what to fix: whether broadcasting is on, whether the announcement really goes out on each network interface, whether the server accepts connections from the network or only from itself, settings that hide the server from Minecraft, and a second plugin announcing the same server. It takes a few seconds and never pauses broadcasting.
- **Commands to change settings** without opening `config.yml`: `/blb setmotd <text>`, `/blb setport <port|auto>`, `/blb setdelay <ms>`, `/blb setinterface <name|IP|auto>` and `/blb debug [on|off]`. They are saved and applied at once.
- **Velocity: settings from BetterLANBroadcaster 1.x are imported** the first time 2.3.0 starts, and you are warned if the old plugin is still installed.

## Changed

- `/blb interfaces` lists the interfaces in use first and hides the ones that cannot be used. Windows reports dozens of them. Use `/blb interfaces all` to see everything.
- `/blb help` is grouped by what the commands do, and the group names are translated.

## Good to know

- `/blb doctor` can only check the server's computer. Firewalls on the players' computers and routers that isolate Wi-Fi devices are out of its reach.
- Players who already have the Multiplayer screen open see a new MOTD after leaving and reopening it. This is how Minecraft works.

## Updating from 2.2.x

Replace the JAR. Your `config.yml` is kept and there are no new settings.

## Downloads

| Platform | File |
| :--- | :--- |
| Bukkit, CraftBukkit, Spigot, Paper, Purpur, Folia (experimental) | `BetterLANBroadcasterX-2.3.0.jar` |
| Velocity | `BetterLANBroadcasterX-Velocity-2.3.0.jar` |
| BungeeCord, Waterfall | `BetterLANBroadcasterX-Bungee-2.3.0.jar` |
| Sponge | `BetterLANBroadcasterX-Sponge-2.3.0.jar` |
| Fabric | `BetterLANBroadcasterX-Fabric-2.3.0.jar` |
| NeoForge | `BetterLANBroadcasterX-NeoForge-2.3.0.jar` |
