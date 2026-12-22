<p align="center">
  <img src="https://raw.githubusercontent.com/GabiFurBR/BetterLANBroadcaster-X/main/assets/blbx-banner.png" alt="BetterLANBroadcasterX. One broadcaster. Every platform." width="900" />
</p>

<p align="center">
  <img src="https://raw.githubusercontent.com/GabiFurBR/BetterLANBroadcaster-X/main/assets/cards/banner-en.png" alt="Without BLBX every player types the address. With BLBX the server shows up by itself." width="900" />
</p>

**BetterLANBroadcasterX (BLBX)** shows your Minecraft server in the **Multiplayer** screen of everyone on the same local network. Players do not type an address and do not install anything. It uses Minecraft's own LAN discovery, the same one behind "Open to LAN" worlds. On Fabric and NeoForge, you can also use it in your own game, for the worlds you open to LAN.

<p>
  <a href="https://github.com/GabiFurBR/BetterLANBroadcaster-X/wiki"><img src="https://raw.githubusercontent.com/GabiFurBR/BetterLANBroadcaster-X/main/assets/badges/docs.svg" alt="Read the documentation" height="48" /></a>
  <a href="https://github.com/GabiFurBR/BetterLANBroadcaster-X"><img src="https://raw.githubusercontent.com/GabiFurBR/BetterLANBroadcaster-X/main/assets/badges/github.svg" alt="Available on GitHub" height="48" /></a>
</p>

## Where it runs

<p>
  <a href="https://modrinth.com/plugin/betterlanbroadcaster-x/versions?l=bukkit"><img src="https://raw.githubusercontent.com/GabiFurBR/BetterLANBroadcaster-X/main/assets/badges/bukkit.svg" alt="Available for Bukkit" height="48" /></a>
  <a href="https://modrinth.com/plugin/betterlanbroadcaster-x/versions?l=spigot"><img src="https://raw.githubusercontent.com/GabiFurBR/BetterLANBroadcaster-X/main/assets/badges/spigot.svg" alt="Available for Spigot" height="48" /></a>
  <a href="https://modrinth.com/plugin/betterlanbroadcaster-x/versions?l=paper"><img src="https://raw.githubusercontent.com/GabiFurBR/BetterLANBroadcaster-X/main/assets/badges/paper.svg" alt="Available for Paper" height="48" /></a>
  <a href="https://modrinth.com/plugin/betterlanbroadcaster-x/versions?l=purpur"><img src="https://raw.githubusercontent.com/GabiFurBR/BetterLANBroadcaster-X/main/assets/badges/purpur.svg" alt="Available for Purpur" height="48" /></a>
  <a href="https://modrinth.com/plugin/betterlanbroadcaster-x/versions?l=folia"><img src="https://raw.githubusercontent.com/GabiFurBR/BetterLANBroadcaster-X/main/assets/badges/folia.svg" alt="Available for Folia" height="48" /></a>
  <a href="https://modrinth.com/plugin/betterlanbroadcaster-x/versions?l=sponge"><img src="https://raw.githubusercontent.com/GabiFurBR/BetterLANBroadcaster-X/main/assets/badges/sponge.svg" alt="Available for Sponge" height="48" /></a>
  <a href="https://modrinth.com/plugin/betterlanbroadcaster-x/versions?l=velocity"><img src="https://raw.githubusercontent.com/GabiFurBR/BetterLANBroadcaster-X/main/assets/badges/velocity.svg" alt="Available for Velocity" height="48" /></a>
  <a href="https://modrinth.com/plugin/betterlanbroadcaster-x/versions?l=bungeecord"><img src="https://raw.githubusercontent.com/GabiFurBR/BetterLANBroadcaster-X/main/assets/badges/bungeecord.svg" alt="Available for BungeeCord" height="48" /></a>
  <a href="https://modrinth.com/plugin/betterlanbroadcaster-x/versions?l=waterfall"><img src="https://raw.githubusercontent.com/GabiFurBR/BetterLANBroadcaster-X/main/assets/badges/waterfall.svg" alt="Available for Waterfall" height="48" /></a>
  <a href="https://modrinth.com/plugin/betterlanbroadcaster-x/versions?l=fabric"><img src="https://raw.githubusercontent.com/GabiFurBR/BetterLANBroadcaster-X/main/assets/badges/fabric.svg" alt="Available for Fabric" height="48" /></a>
  <a href="https://modrinth.com/plugin/betterlanbroadcaster-x/versions?l=neoforge"><img src="https://raw.githubusercontent.com/GabiFurBR/BetterLANBroadcaster-X/main/assets/badges/neoforge.svg" alt="Available for NeoForge" height="48" /></a>
</p>

| Platform | Minecraft | Java |
| :--- | :--- | :--- |
| Bukkit, Spigot, Paper, Purpur, Folia (experimental) | 1.18 or newer | 17 or newer |
| Velocity, BungeeCord, Waterfall | The versions your proxy accepts | 17 or newer |
| Sponge | 1.19.4 to 1.21.10 | 17 or newer |
| Fabric (needs Fabric API), NeoForge: servers and your own game | 26.1 or newer | 25 |

Each platform has its own file. Pick yours in the **Versions** tab, put it in `plugins` (or `mods` on Sponge, Fabric and NeoForge) and start the server. Broadcasting is already on.

## Worlds opened to LAN

No server? On Fabric and NeoForge, put BLBX in the `mods` folder of your game. The menu that opens your world to LAN gets a button to change the text your friends see, choose the network, or turn the announcement off.

<p align="center">
  <img src="https://raw.githubusercontent.com/GabiFurBR/BetterLANBroadcaster-X/main/assets/cards/lan-world-en.png" alt="The BLBX screen in the game: announce this world, text shown in the list, preview and network" width="720" />
</p>

- The world is announced on **all your networks**, including VPNs that behave like a LAN, such as Radmin VPN. Minecraft alone uses one.
- Only you need BLBX. Your friends install nothing.
- The button is in **Open to LAN**. On Minecraft 26.3 or newer, it is in **World Options...**.

## It tells you what is wrong

If the server does not show up, `/blb doctor` checks the broadcast, the network adapters and the port, and says how to fix what it finds.

<p align="center">
  <img src="https://raw.githubusercontent.com/GabiFurBR/BetterLANBroadcaster-X/main/assets/cards/doctor-problem-en.png" alt="/blb doctor output: the server only accepts connections from this computer, with the fix" width="720" />
</p>

## Your text, your colors

Change the text in the list with one command. `{online}`, `{max}`, `{version}` and `{server}` work everywhere. On Bukkit, Spigot, Paper and Purpur, PlaceholderAPI works too.

<p align="center">
  <img src="https://raw.githubusercontent.com/GabiFurBR/BetterLANBroadcaster-X/main/assets/cards/setmotd-en.png" alt="/blb setmotd using {server} and {version}, and the text shown in the list" width="720" />
</p>

## Also included

- **Control panel** with `/blb menu`: an inventory menu on Bukkit-based servers, a clickable chat menu everywhere else.
- **Network adapters:** picked automatically, or choose and exclude them yourself. Handy with VPNs and virtual adapters.
- **18 languages**, all editable.
- **Update notice** for admins. Nothing is downloaded by itself.

## Good to know

- It works on the **local network**, or on a VPN that behaves like one. It does not list your server on the internet.
- Minecraft: Java Edition only.
- On a network with a proxy, install BLBX **only on the proxy**.
- Commands need the `betterlanbroadcasterx.admin` permission. On Fabric and NeoForge, operator level 3.
- Anonymous [bStats](https://bstats.org) metrics can be turned off with `metrics-enabled: false`. Fabric and NeoForge send nothing.

## Credits

BLBX is a multiplatform evolution of [BetterLANBroadcaster](https://github.com/myxxr/BetterLANBroadcaster) by **myxxr**. Licensed under GPL-3.0. Platform badges are based on [Devin's Badges](https://github.com/intergrav/devins-badges).

Found a bug? [Open an issue](https://github.com/GabiFurBR/BetterLANBroadcaster-X/issues).
