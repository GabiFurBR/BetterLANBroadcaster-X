# BetterLANBroadcasterX v2.1.1

Bug-fix release. Your server now shows up on the LAN right after installation, and keeps showing up when the network changes.

## Changed

- **Works out of the box:** new installations start broadcasting automatically. No command or configuration needed.
- **Automatic language:** new installations use `language: auto`, which follows the operating system language and falls back to English.

## Fixed

- If the server started before the network was ready, broadcasting failed and never tried again. It now retries every 10 seconds.
- Network adapters that appear after startup (for example, opening a VPN) are now detected automatically.
- An adapter that disconnects and comes back (for example, Wi-Fi) is used again without a restart.
- A change of IP address on an adapter is now detected.
- Settings can be changed and saved while the network is down. Before, every change was rejected.
- A network failure is logged once per adapter instead of on every broadcast cycle.
- **Sponge:** broadcasting never started with the default automatic port (`broadcast-port: 0`). It now uses the real server port.
- **Velocity:** anonymous bStats metrics work again, as in 1.1.1. Set `metrics-enabled: false` to turn them off.
- **Bukkit, BungeeCord and Sponge:** removed the bStats button from the menu, because it had no effect there.

## Updating from 2.1.0 or older 2.x

Replace the JAR. Your `config.yml` is kept as it is, so if it has `broadcast-enabled: false`, run `/blb start` once. To use the automatic language, set `language: auto`.

## Downloads

| Platform | File |
| :--- | :--- |
| Bukkit, CraftBukkit, Spigot, Paper, Purpur, Folia (experimental) | `BetterLANBroadcasterX-2.1.1.jar` |
| Velocity | `BetterLANBroadcasterX-Velocity-2.1.1.jar` |
| BungeeCord, Waterfall | `BetterLANBroadcasterX-Bungee-2.1.1.jar` |
| Sponge | `BetterLANBroadcasterX-Sponge-2.1.1.jar` |
