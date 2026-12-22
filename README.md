<p align="center">
  <img src="assets/blbx-banner.png" alt="BetterLANBroadcasterX. One broadcaster. Every platform." width="900" />
</p>

<p align="center"><strong>English</strong> · <a href="README.pt-BR.md">Português (Brasil)</a> · <a href="README.zh-CN.md">简体中文</a></p>

<p align="center">
  <a href="https://modrinth.com/plugin/betterlanbroadcaster-x"><img src="assets/badges/modrinth.svg" alt="Available on Modrinth" height="48" /></a>
  <a href="https://github.com/GabiFurBR/BetterLANBroadcaster-X/wiki"><img src="assets/badges/docs.svg" alt="Read the documentation" height="48" /></a>
</p>

<p align="center">
  <img src="assets/cards/banner-en.png" alt="Without BLBX every player types the address. With BLBX the server shows up by itself." width="900" />
</p>

**BetterLANBroadcasterX (BLBX)** shows your Minecraft server in the **Multiplayer** screen of everyone on the same local network. Players do not type an address and do not install anything.

It uses Minecraft's own LAN discovery, the same one behind "Open to LAN" worlds. On Fabric and NeoForge, you can also use it in your own game, for the worlds you open to LAN.

## See it working

Server not showing up? `/blb doctor` says why and how to fix it:

<p align="center">
  <img src="assets/cards/doctor-problem-en.png" alt="/blb doctor output: the server only accepts connections from this computer, with the fix" width="720" />
</p>

One command changes the text in the list, with colors and values from your server:

<p align="center">
  <img src="assets/cards/setmotd-en.png" alt="/blb setmotd using {server} and {version}, and the text shown in the list" width="720" />
</p>

No server? On Fabric and NeoForge, the game's own menu gets a button to choose how your world is announced:

<p align="center">
  <img src="assets/cards/lan-world-en.png" alt="The BLBX screen in the game: announce this world, text shown in the list, preview and network" width="720" />
</p>

## Features

- **One JAR for the whole Bukkit family:** Bukkit, CraftBukkit, Spigot, Paper, Purpur and Folia (experimental).
- **Proxies, Sponge and mods:** Velocity, BungeeCord, Waterfall, Sponge, Fabric and NeoForge each have their own file.
- **Control panel** with `/blb menu`: an inventory menu on the Bukkit family, a clickable chat menu on the other platforms.
- **MOTD placeholders:** `{online}`, `{max}`, `{version}` and `{server}` everywhere, plus PlaceholderAPI on Bukkit, Spigot, Paper and Purpur.
- **Worlds opened to LAN** on Fabric and NeoForge: announced on all your networks, including VPNs that behave like a LAN, with the text you choose. Minecraft alone uses one network.
- **Network adapters** picked automatically, or chosen and excluded by you. Adapters that appear or come back, such as Wi-Fi and VPN, are detected.
- **18 languages** built in, all editable.
- **Update notice** for the console and admins. Nothing is downloaded by itself.

## Which file do I download?

<p>
  <a href="https://modrinth.com/plugin/betterlanbroadcaster-x/versions?l=bukkit"><img src="assets/badges/bukkit.svg" alt="Available for Bukkit" height="48" /></a>
  <a href="https://modrinth.com/plugin/betterlanbroadcaster-x/versions?l=spigot"><img src="assets/badges/spigot.svg" alt="Available for Spigot" height="48" /></a>
  <a href="https://modrinth.com/plugin/betterlanbroadcaster-x/versions?l=paper"><img src="assets/badges/paper.svg" alt="Available for Paper" height="48" /></a>
  <a href="https://modrinth.com/plugin/betterlanbroadcaster-x/versions?l=purpur"><img src="assets/badges/purpur.svg" alt="Available for Purpur" height="48" /></a>
  <a href="https://modrinth.com/plugin/betterlanbroadcaster-x/versions?l=folia"><img src="assets/badges/folia.svg" alt="Available for Folia" height="48" /></a>
  <a href="https://modrinth.com/plugin/betterlanbroadcaster-x/versions?l=sponge"><img src="assets/badges/sponge.svg" alt="Available for Sponge" height="48" /></a>
  <a href="https://modrinth.com/plugin/betterlanbroadcaster-x/versions?l=velocity"><img src="assets/badges/velocity.svg" alt="Available for Velocity" height="48" /></a>
  <a href="https://modrinth.com/plugin/betterlanbroadcaster-x/versions?l=bungeecord"><img src="assets/badges/bungeecord.svg" alt="Available for BungeeCord" height="48" /></a>
  <a href="https://modrinth.com/plugin/betterlanbroadcaster-x/versions?l=waterfall"><img src="assets/badges/waterfall.svg" alt="Available for Waterfall" height="48" /></a>
  <a href="https://modrinth.com/plugin/betterlanbroadcaster-x/versions?l=fabric"><img src="assets/badges/fabric.svg" alt="Available for Fabric" height="48" /></a>
  <a href="https://modrinth.com/plugin/betterlanbroadcaster-x/versions?l=neoforge"><img src="assets/badges/neoforge.svg" alt="Available for NeoForge" height="48" /></a>
</p>

Get it on [Modrinth](https://modrinth.com/plugin/betterlanbroadcaster-x) or in the [GitHub releases](https://github.com/GabiFurBR/BetterLANBroadcaster-X/releases). In the names below, `*` is the version.

| Your server or proxy | File | Minecraft | Java |
| :--- | :--- | :--- | :--- |
| Bukkit, CraftBukkit, Spigot, Paper, Purpur, Folia (experimental) | `BetterLANBroadcasterX-*.jar` | 1.18 or newer | 17+ |
| Velocity | `BetterLANBroadcasterX-Velocity-*.jar` | The versions your proxy accepts | 17+ |
| BungeeCord, Waterfall | `BetterLANBroadcasterX-Bungee-*.jar` | The versions your proxy accepts | 17+ |
| Sponge | `BetterLANBroadcasterX-Sponge-*.jar` | 1.19.4 to 1.21.10 | 17+ |
| Fabric (needs Fabric API) | `BetterLANBroadcasterX-Fabric-*.jar` | 26.1 or newer | 25 |
| NeoForge | `BetterLANBroadcasterX-NeoForge-*.jar` | 26.1 or newer | 25 |

The Fabric and NeoForge files work on dedicated servers and in your own game.

<details>
<summary><strong>Tested on real servers</strong></summary>

| Platform | Versions |
| :--- | :--- |
| Paper | 1.21.11 and 26.2 |
| Purpur, Spigot, CraftBukkit, Folia | 1.21.11 |
| Velocity | 4.1.0-SNAPSHOT |
| BungeeCord | 26.1 |
| Waterfall | 26.1 (discontinued by PaperMC) |
| Sponge | 1.21.10 |
| Fabric | 26.1.2, 26.2, 26.3 and 26.4 |
| NeoForge | 26.1.2, 26.2, 26.3 and 26.4 beta |

Worlds opened to LAN were tested in the real game, on Fabric and NeoForge: 26.1, 26.1.2, 26.2, 26.3 and 26.4.1.

Other versions in the table above are expected to work, but were not tested. Not every version was tested again in each release.

</details>

## Installation

1. Download the file for your server or proxy.
2. Put it in the `plugins` folder, or in `mods` on Sponge, Fabric and NeoForge.
3. Start the server. Broadcasting is already on, and the server appears in the **Multiplayer** screen. To turn it off, use `/blb stop`.

On a network with a proxy, install BLBX **only on the proxy**.

### Worlds opened to LAN (Fabric and NeoForge)

1. Put the file in the `mods` folder of your game. Your friends do not need it.
2. Open your world, pause and choose **Open to LAN**. On Minecraft 26.3 or newer, choose **World Options...**.
3. Click **LAN announcement (BLBX)...** to change the text, the network, or turn the announcement off.

On Minecraft 26.1, the game hides this menu while the world is open, so choose the options first.

> **Updating from 2.1.0 or older?** Your `config.yml` is kept. If it has `broadcast-enabled: false`, run `/blb start` once.
>
> **Coming from 1.x on Velocity?** The first start imports the settings from `plugins/betterlanbroadcaster/config.yml`. Delete the old JAR so the server is not announced twice.

Every setting and the troubleshooting guide are in the [wiki](https://github.com/GabiFurBR/BetterLANBroadcaster-X/wiki).

## Commands

Permission: `betterlanbroadcasterx.admin`, given to operators by default on the Bukkit family. On Fabric and NeoForge, operator level 3 or higher. `/blbx` and `/betterlanbroadcaster` also work.

The commands are for servers. A world opened to LAN is configured in the game's menu.

| Command | What it does |
| :--- | :--- |
| `/blb help` | Shows all commands |
| `/blb menu` | Opens the control panel |
| `/blb start` | Starts broadcasting and keeps it on after restarts |
| `/blb stop` | Stops broadcasting and keeps it off after restarts |
| `/blb status` | Shows the state, announced port, adapters in use and statistics |
| `/blb doctor` | Finds out why the server does not appear and how to fix it |
| `/blb interfaces [all]` | Lists the network adapters; `all` also shows the ones that cannot be used |
| `/blb info` | Shows the version, platform and language |
| `/blb setmotd <text>` | Changes the MOTD |
| `/blb setport <port\|auto>` | Changes the announced port |
| `/blb setdelay <ms>` | Changes the time between announcements |
| `/blb setinterface <name\|IP\|auto>` | Chooses the network adapter |
| `/blb debug [on\|off]` | Shows or changes debug logging |
| `/blb reload` | Reloads the configuration and languages |

## Good to know

- It works on the local network, or on a VPN that behaves like one. It does not list your server on the internet.
- Minecraft: Java Edition only. Servers that need Java 8 or 11 are not supported.
- For players with Forge or NeoForge to see the server, it must accept connections on every address, which is the default: `server-ip` empty, or `0.0.0.0` on a proxy.
- Folia support is experimental: long load tests have not been done. PlaceholderAPI on Folia has not been tested.
- The MOTD goes to the whole network, so PlaceholderAPI placeholders that need a player have no value.
- Anonymous [bStats](https://bstats.org) metrics can be turned off with `metrics-enabled: false`. Sponge must also allow them in `config/sponge/metrics.conf`. Fabric and NeoForge send nothing.

## How it works

Every 1500 ms, BLBX sends a small UDP multicast packet to `224.0.2.60:4445`, where Minecraft listens, and to `[ff75:230::60]:4445`, where Forge and NeoForge games listen. The TTL is 1, so the packets do not leave the local network. The content is:

```text
[MOTD]<motd>[/MOTD][AD]<port>[/AD]
```

## Building from source

You need JDK 25. The plugins are compiled for Java 17, and the Gradle Wrapper is included.

```bash
./gradlew clean build
```

On Windows, use `.\gradlew.bat`. The files are created in `<module>/build/libs/`.

The project structure is explained in [ARCHITECTURE.md](docs/architecture/ARCHITECTURE.md), and the other technical documents are in [docs](docs/README.md) (in Portuguese).

## License and credits

Distributed under the [GNU GPL v3.0](LICENSE).

An independent project by **NeoLabs**, inspired by the original [BetterLANBroadcaster](https://github.com/myxxr/BetterLANBroadcaster) by **myxxr** and by the Velocity version by **GabiFurBR**. Platform badges are based on [Devin's Badges](https://github.com/intergrav/devins-badges).

Found a bug? [Open an issue](https://github.com/GabiFurBR/BetterLANBroadcaster-X/issues).
