<p align="center">
  <img src="assets/blbx-banner.png" alt="BetterLANBroadcasterX. One broadcaster. Every platform." width="900" />
</p>

<p align="center"><a href="README.md">English</a> · <a href="README.pt-BR.md">Português (Brasil)</a> · <strong>简体中文</strong></p>

<p align="center">
  <a href="https://modrinth.com/plugin/betterlanbroadcaster-x"><img src="assets/badges/modrinth.svg" alt="在 Modrinth 上下载" height="48" /></a>
  <a href="https://github.com/GabiFurBR/BetterLANBroadcaster-X/wiki"><img src="assets/badges/docs.svg" alt="阅读文档" height="48" /></a>
</p>

<p align="center">
  <img src="assets/cards/banner-zh.png" alt="没有 BLBX，每位玩家都要手动输入地址。使用 BLBX，服务器会自动出现在列表中。" width="900" />
</p>

**BetterLANBroadcasterX（BLBX）** 让你的 Minecraft 服务器自动出现在同一局域网内所有玩家的**多人游戏**界面中。玩家无需输入地址，也无需安装任何东西。

它使用 Minecraft 自带的局域网发现功能，与“对局域网开放”的世界相同。在 Fabric 和 NeoForge 上，你也可以在自己的游戏中使用它，用于对局域网开放的世界。

## 效果展示

服务器没有出现？`/blb doctor` 会告诉你原因和解决方法：

<p align="center">
  <img src="assets/cards/doctor-problem-zh.png" alt="/blb doctor 的输出：服务器只接受来自这台电脑的连接，并附有解决方法" width="720" />
</p>

一条命令即可修改列表中显示的文字，支持颜色和服务器信息：

<p align="center">
  <img src="assets/cards/setmotd-zh.png" alt="使用 {server} 和 {version} 的 /blb setmotd 命令，以及列表中显示的文字" width="720" />
</p>

没有服务器？在 Fabric 和 NeoForge 上，游戏自带的菜单中会多出一个按钮，用来设置如何广播你的世界：

<p align="center">
  <img src="assets/cards/lan-world-zh.png" alt="游戏中的 BLBX 界面：广播此世界、列表中显示的文字、预览和网络" width="720" />
</p>

## 功能

- **一个 JAR 支持整个 Bukkit 系列：** Bukkit、CraftBukkit、Spigot、Paper、Purpur 和 Folia（实验性）。
- **代理端、Sponge 和模组：** Velocity、BungeeCord、Waterfall、Sponge、Fabric 和 NeoForge 都有对应的文件。
- **控制面板** `/blb menu`：Bukkit 系列使用物品栏菜单，其他平台使用可点击的聊天菜单。
- **MOTD 占位符：** 所有平台都支持 `{online}`、`{max}`、`{version}` 和 `{server}`，Bukkit、Spigot、Paper 和 Purpur 还支持 PlaceholderAPI。
- **对局域网开放的世界**（Fabric 和 NeoForge）：使用你设置的文字，在所有网络上广播，包括行为类似局域网的 VPN。Minecraft 本身只使用一个网络。
- **网络适配器**可自动选择，也可手动指定或排除。新出现或恢复的适配器（如 Wi-Fi 和 VPN）会被自动检测。
- 内置 **18 种语言**，均可编辑。
- 向控制台和管理员发送**更新提醒**，不会自动下载任何内容。

## 应该下载哪个文件？

<p>
  <a href="https://modrinth.com/plugin/betterlanbroadcaster-x/versions?l=bukkit"><img src="assets/badges/bukkit.svg" alt="支持 Bukkit" height="48" /></a>
  <a href="https://modrinth.com/plugin/betterlanbroadcaster-x/versions?l=spigot"><img src="assets/badges/spigot.svg" alt="支持 Spigot" height="48" /></a>
  <a href="https://modrinth.com/plugin/betterlanbroadcaster-x/versions?l=paper"><img src="assets/badges/paper.svg" alt="支持 Paper" height="48" /></a>
  <a href="https://modrinth.com/plugin/betterlanbroadcaster-x/versions?l=purpur"><img src="assets/badges/purpur.svg" alt="支持 Purpur" height="48" /></a>
  <a href="https://modrinth.com/plugin/betterlanbroadcaster-x/versions?l=folia"><img src="assets/badges/folia.svg" alt="支持 Folia" height="48" /></a>
  <a href="https://modrinth.com/plugin/betterlanbroadcaster-x/versions?l=sponge"><img src="assets/badges/sponge.svg" alt="支持 Sponge" height="48" /></a>
  <a href="https://modrinth.com/plugin/betterlanbroadcaster-x/versions?l=velocity"><img src="assets/badges/velocity.svg" alt="支持 Velocity" height="48" /></a>
  <a href="https://modrinth.com/plugin/betterlanbroadcaster-x/versions?l=bungeecord"><img src="assets/badges/bungeecord.svg" alt="支持 BungeeCord" height="48" /></a>
  <a href="https://modrinth.com/plugin/betterlanbroadcaster-x/versions?l=waterfall"><img src="assets/badges/waterfall.svg" alt="支持 Waterfall" height="48" /></a>
  <a href="https://modrinth.com/plugin/betterlanbroadcaster-x/versions?l=fabric"><img src="assets/badges/fabric.svg" alt="支持 Fabric" height="48" /></a>
  <a href="https://modrinth.com/plugin/betterlanbroadcaster-x/versions?l=neoforge"><img src="assets/badges/neoforge.svg" alt="支持 NeoForge" height="48" /></a>
</p>

可从 [Modrinth](https://modrinth.com/plugin/betterlanbroadcaster-x) 或 [GitHub Releases](https://github.com/GabiFurBR/BetterLANBroadcaster-X/releases) 下载。下表文件名中的 `*` 代表版本号。

| 你的服务器或代理端 | 文件 | Minecraft | Java |
| :--- | :--- | :--- | :--- |
| Bukkit、CraftBukkit、Spigot、Paper、Purpur、Folia（实验性） | `BetterLANBroadcasterX-*.jar` | 1.18 或更高 | 17+ |
| Velocity | `BetterLANBroadcasterX-Velocity-*.jar` | 代理端支持的版本 | 17+ |
| BungeeCord、Waterfall | `BetterLANBroadcasterX-Bungee-*.jar` | 代理端支持的版本 | 17+ |
| Sponge | `BetterLANBroadcasterX-Sponge-*.jar` | 1.19.4 至 1.21.10 | 17+ |
| Fabric（需要 Fabric API） | `BetterLANBroadcasterX-Fabric-*.jar` | 26.1 或更高 | 25 |
| NeoForge | `BetterLANBroadcasterX-NeoForge-*.jar` | 26.1 或更高 | 25 |

Fabric 和 NeoForge 的文件既可用于专用服务器，也可用于你自己的游戏。

<details>
<summary><strong>已在真实服务器上测试</strong></summary>

| 平台 | 版本 |
| :--- | :--- |
| Paper | 1.21.11 和 26.2 |
| Purpur、Spigot、CraftBukkit、Folia | 1.21.11 |
| Velocity | 4.1.0-SNAPSHOT |
| BungeeCord | 26.1 |
| Waterfall | 26.1（PaperMC 已停止维护） |
| Sponge | 1.21.10 |
| Fabric | 26.1.2、26.2、26.3 和 26.4 |
| NeoForge | 26.1.2、26.2、26.3 和 26.4 beta |

对局域网开放的世界已在真实游戏中测试（Fabric 和 NeoForge）：26.1、26.1.2、26.2、26.3 和 26.4.1。

上一张表中的其他版本预计可以使用，但未经测试。并非每次发布都会重新测试所有版本。

</details>

## 安装

1. 下载适合你的服务器或代理端的文件。
2. 将其放入 `plugins` 文件夹；Sponge、Fabric 和 NeoForge 请放入 `mods`。
3. 启动服务器。广播默认开启，服务器会出现在**多人游戏**界面中。如需关闭，请使用 `/blb stop`。

如果网络中有代理端，请**只在代理端**安装 BLBX。

### 对局域网开放的世界（Fabric 和 NeoForge）

1. 将文件放入你游戏的 `mods` 文件夹。你的好友不需要安装。
2. 打开你的世界，暂停并选择**对局域网开放**。在 Minecraft 26.3 或更高版本中，选择**世界选项…**。
3. 点击**局域网广播（BLBX）…**，即可修改文字、选择网络或关闭广播。

在 Minecraft 26.1 中，世界开放后游戏会隐藏此菜单，因此请先设置选项。

> **从 2.1.0 或更早版本更新？** 你的 `config.yml` 会保留。如果其中有 `broadcast-enabled: false`，请执行一次 `/blb start`。
>
> **从 Velocity 的 1.x 版本升级？** 首次启动时会导入 `plugins/betterlanbroadcaster/config.yml` 中的设置。请删除旧的 JAR，以免服务器被重复广播。

所有设置和故障排除指南请参阅 [wiki](https://github.com/GabiFurBR/BetterLANBroadcaster-X/wiki)（英文）。

## 命令

权限：`betterlanbroadcasterx.admin`，在 Bukkit 系列中默认授予管理员（OP）。Fabric 和 NeoForge 需要 3 级或更高的管理员权限。也可以使用 `/blbx` 和 `/betterlanbroadcaster`。

这些命令用于服务器。对局域网开放的世界在游戏菜单中设置。

| 命令 | 作用 |
| :--- | :--- |
| `/blb help` | 显示所有命令 |
| `/blb menu` | 打开控制面板 |
| `/blb start` | 开始广播，重启后保持开启 |
| `/blb stop` | 停止广播，重启后保持关闭 |
| `/blb status` | 显示状态、广播的端口、正在使用的适配器和统计信息 |
| `/blb doctor` | 查明服务器没有出现的原因及解决方法 |
| `/blb interfaces [all]` | 列出网络适配器；`all` 会同时显示无法使用的适配器 |
| `/blb info` | 显示版本、平台和语言 |
| `/blb setmotd <文字>` | 修改 MOTD |
| `/blb setport <端口\|auto>` | 修改广播的端口 |
| `/blb setdelay <ms>` | 修改广播间隔 |
| `/blb setinterface <名称\|IP\|auto>` | 选择网络适配器 |
| `/blb debug [on\|off]` | 查看或切换调试日志 |
| `/blb reload` | 重新加载配置和语言 |

## 注意事项

- 适用于局域网，或行为类似局域网的 VPN。它不会在互联网上公开你的服务器。
- 仅支持 Minecraft Java 版。不支持需要 Java 8 或 11 的服务器。
- 要让使用 Forge 或 NeoForge 的玩家看到服务器，服务器必须在所有地址上接受连接，这也是默认设置：`server-ip` 留空，或代理端使用 `0.0.0.0`。
- 对 Folia 的支持是实验性的：尚未进行长时间的负载测试。Folia 上的 PlaceholderAPI 未经测试。
- MOTD 会发送给整个网络，因此需要玩家信息的 PlaceholderAPI 占位符没有值。
- 匿名 [bStats](https://bstats.org) 统计可通过 `metrics-enabled: false` 关闭。Sponge 还需要在 `config/sponge/metrics.conf` 中允许。Fabric 和 NeoForge 不发送任何数据。

## 工作原理

BLBX 每 1500 毫秒发送一个小型 UDP 组播数据包，目标是 Minecraft 监听的 `224.0.2.60:4445`，以及 Forge 和 NeoForge 游戏监听的 `[ff75:230::60]:4445`。TTL 为 1，因此数据包不会离开局域网。内容格式为：

```text
[MOTD]<motd>[/MOTD][AD]<port>[/AD]
```

## 从源代码构建

需要 JDK 25。插件以 Java 17 为目标编译，仓库中已包含 Gradle Wrapper。

```bash
./gradlew clean build
```

在 Windows 上请使用 `.\gradlew.bat`。文件生成在 `<模块>/build/libs/` 中。

项目结构请参阅 [ARCHITECTURE.md](docs/architecture/ARCHITECTURE.md)，其他技术文档位于 [docs](docs/README.md)（葡萄牙语）。

## 许可证与致谢

基于 [GNU GPL v3.0](LICENSE) 发布。

本项目由 **NeoLabs** 独立开发，灵感来自 **myxxr** 的原版 [BetterLANBroadcaster](https://github.com/myxxr/BetterLANBroadcaster) 以及 **GabiFurBR** 的 Velocity 版本。平台徽章基于 [Devin's Badges](https://github.com/intergrav/devins-badges)。

发现了问题？请[提交 issue](https://github.com/GabiFurBR/BetterLANBroadcaster-X/issues)。
