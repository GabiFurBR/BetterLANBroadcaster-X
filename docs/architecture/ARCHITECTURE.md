# Arquitetura do BetterLANBroadcasterX (BLBX 2.3)

Este documento descreve a arquitetura do **BetterLANBroadcasterX (BLBX 2.4.2)**, estruturada em **7 módulos Gradle** (`blbx-core` + 6 adaptadores de plataforma) que produzem **6 artefatos distributáveis**. Todo o ecossistema Bukkit (Bukkit, CraftBukkit, Spigot, Paper, Purpur e Folia experimental) usa um único JAR.

---

## 1. Visão Geral dos Módulos (BLBX 2.3 — 7 Módulos)

```text
BetterLANBroadcasterX/
├── build.gradle.kts                  # Convenções globais, versão 2.4.2, Java 17 nos plugins e 25 nos mods, builds reproduzíveis, JUnit 5
├── settings.gradle.kts               # 7 submódulos: core, bukkit, velocity, bungeecord, sponge, fabric, neoforge
├── .github/workflows/ci.yml          # CI: build com Java 25, testes dos plugins em Java 17 e 21, verificadores de artefatos e upload de JARs
├── gradle/
│   ├── libs.versions.toml            # Version Catalog (BoostedYAML 1.3.8, paper-api, velocity-api, bungeecord-api, spongeapi, JUnit 5, Mockito, Shadow 9.6.1)
│   └── wrapper/                      # Gradle Wrapper 9.9.4
├── blbx-core/                        # Núcleo Java 17 puro (BoostedYAML, 0 APIs Minecraft/proxy)
│   ├── src/main/resources/
│   │   ├── config.yml                # Template padrão comentado
│   │   └── languages/*.yml           # 18 catálogos de idiomas embutidos (en-US, pt-BR, ..., id-ID)
│   └── src/main/java/com/betterlanbroadcasterx/core/
│       ├── BlbxIdentity.java         # Identidade canônica (nome, comando, aliases, permissão)
│       ├── protocol/                 # LanDiscoveryProtocol, LanBroadcastPacket, LanPacketCodec, ProtocolException
│       ├── config/                   # BroadcastConfig, ConfigValidator, ConfigStore, YamlConfigStore
│       ├── network/                  # NetworkInterfaceDescriptor/Provider/Selector, JvmNetworkInterfaceProvider, NioDatagramMulticastTransport, BroadcasterStatus
│       ├── runtime/                  # LanBroadcastEngine (ciclo serializado, cache de payload, recuperação throttled, cleanup seguro)
│       ├── lifecycle/                # BroadcasterState, BroadcasterStateMachine, BroadcasterLifecycle
│       ├── placeholder/              # PlaceholderContext, PlaceholderResolver, CorePlaceholderResolver, LegacyColorFormatter, ServerStatusProvider
│       ├── i18n/                     # SupportedLocale (18 locales), TranslationService, YamlTranslationService
│       ├── admin/                    # BlbxAdminService, DefaultBlbxAdminService (mutações serializadas sem lost updates)
│       ├── command/                  # BlbxCommandRouter, CommandSender, CommandContext, CommandExecutionResult, ControlPanelOpener
│       ├── menu/                     # ControlPanelController (54 slots / 8 seções), ControlPanelSession, TextControlPanelSessionManager
│       ├── update/                   # UpdateNotifier, UpdateSource, ModrinthUpdateSource, VersionNumber
│       ├── ui/                       # BlbxPalette, TerminalCapabilities, TerminalBannerRenderer, ControlPanelStyle
│       └── platform/                 # BlbxLogger, BlbxScheduler, DefaultBlbxScheduler, ScheduledTaskHandle, PermissionSubject, BlbxPlatform
├── blbx-platform-bukkit/             # Adaptador UNIFICADO Bukkit/CraftBukkit/Spigot/Paper/Purpur/Folia (1 único JAR!)
│   └── src/main/java/com/betterlanbroadcasterx/bukkit/
│       ├── BetterLANBroadcasterXBukkitPlugin.java
│       ├── BukkitPluginRuntime.java  # Detecção automática de flavor e capacidades + rollback + shutdown idempotente
│       ├── command/                  # BukkitCommandExecutor, BukkitCommandSender (roteamento thread-safe por tipo de sender)
│       ├── gui/                      # BukkitGuiManager, BukkitGuiSessionManager, BukkitMenuRenderer, LegacyBukkitMenuRenderer, LegacyBukkitChatListener, BlbxBukkitInventoryHolder, BukkitIconMapper
│       ├── platform/                 # RuntimeEnvironmentDetector, ServerRuntimeFlavor, BukkitRuntimeCapabilities, BukkitMessageDispatcher, BukkitMotdPlaceholderResolver, BukkitServerStatusProvider, BukkitBlbxLogger
│       ├── scheduler/                # BukkitPlatformScheduler, BukkitMainThreadScheduler, PlatformSchedulerFactory
│       └── compat/paper/             # ISOLADO EM BYTECODE: PaperCompatFactory, FoliaRegionScheduler, PaperAdventureMenuRenderer, PaperAdventureMessageDispatcher, PaperAsyncChatListener, PaperMiniMessageBridge
├── blbx-platform-velocity/           # Velocity 3.4+/4.x (reutiliza core TextControlPanelSessionManager, @Plugin, porta real)
├── blbx-platform-bungeecord/         # BungeeCord e Waterfall legado (painel TextComponent, bungee.yml, ListenerInfo)
├── blbx-platform-sponge/             # SpongeAPI 10 (painel Adventure, META-INF/sponge_plugins.json)
├── blbx-modded-common/               # Código compartilhado pelos mods (não é módulo Gradle: é compilado por Fabric e NeoForge)
│   └── src/main/java/com/betterlanbroadcasterx/modded/
│       ├── ModLifecycle.java         # Servidor dedicado: comandos /blb e anúncio do servidor
│       ├── LanWorldClient.java       # Jogo: entrada usada pelos mixins e pelo botão do menu de LAN
│       ├── LanWorldAnnouncer.java    # Jogo: anuncia o mundo aberto no lugar do Minecraft
│       ├── LanWorldScreen.java       # Jogo: tela de opções
│       └── mixin/                    # Anúncio do jogo e o menu de LAN de cada versão do Minecraft
├── blbx-platform-fabric/             # Classes de entrada (servidor e jogo) e fabric.mod.json
└── blbx-platform-neoforge/           # Classes de entrada (servidor e jogo) e META-INF/neoforge.mods.toml
```

---

## 2. Separação Core vs Plataforma e Fronteiras de Dependência

### Regra arquitetural obrigatória

**`blbx-core` jamais pode depender de nenhuma API de plataforma Minecraft.**

| Módulo | Depende de | Artefato final |
| :--- | :--- | :--- |
| `blbx-core` | `dev.dejvokep:boosted-yaml:1.3.8` | `blbx-core-2.4.2.jar` (biblioteca interna) |
| `blbx-platform-bukkit` | `blbx-core`, `bstats-bukkit:3.2.1`, `paper-api:1.20.4-R0.1-SNAPSHOT` e `placeholderapi:2.11.6` (`compileOnly`) | `BetterLANBroadcasterX-2.4.2.jar` |
| `blbx-platform-velocity` | `blbx-core`, `velocity-api:3.4.0` (`compileOnly` + `annotationProcessor`) | `BetterLANBroadcasterX-Velocity-2.4.2.jar` |
| `blbx-platform-bungeecord` | `blbx-core`, `bstats-bungeecord:3.2.1`, `bungeecord-api:1.20-R0.2` (`compileOnly`) | `BetterLANBroadcasterX-Bungee-2.4.2.jar` |
| `blbx-platform-sponge` | `blbx-core`, `bstats-sponge:3.2.1`, `spongeapi:10.0.0` (`compileOnly`) | `BetterLANBroadcasterX-Sponge-2.4.2.jar` |
| `blbx-platform-fabric` | `blbx-core`, `blbx-modded-common`, Minecraft `26.1.2`, Fabric API | `BetterLANBroadcasterX-Fabric-2.4.2.jar` |
| `blbx-platform-neoforge` | `blbx-core`, `blbx-modded-common`, NeoForge `26.1.2.130` | `BetterLANBroadcasterX-NeoForge-2.4.2.jar` |

Todos os 6 artefatos distributáveis relocam `dev.dejvokep.boostedyaml` → `com.betterlanbroadcasterx.libs.boostedyaml`, removem assinaturas e `META-INF/maven/**` + `META-INF/versions/*/module-info.class`, e são auditados automaticamente durante `./gradlew check`.

---

## 3. Unificação do Ecossistema Bukkit e Isolamento de Bytecode

Na versão 2.0, existiam módulos e artefatos separados para Paper (`blbx-platform-paper`, gerando JAR Paper e JAR Folia experimental) e Bukkit/Spigot (`blbx-platform-bukkit`), causando ~90% de duplicação de código e obrigando o usuário a escolher entre 3 JARs para a família Bukkit.

Na versão **2.1**, o módulo `:blbx-platform-paper` foi consolidado em `:blbx-platform-bukkit` através de quatro garantias técnicas:

1. **Superfície comum Bukkit 1.18+:** `plugin.yml` declara `api-version: '1.18'` e `folia-supported: true` (ignorado por Bukkit/Spigot/Paper/Purpur e exigido pelo Folia). Todas as classes fora de `compat/paper` usam exclusivamente APIs `org.bukkit.*` padrão.
2. **Sondagem segura em tempo de execução (`RuntimeEnvironmentDetector` + `BukkitRuntimeCapabilities`):**
   - Classifica `FOLIA_EXPERIMENTAL`, `PURPUR`, `PAPER`, `SPIGOT` ou `BUKKIT` por marcadores de classe.
   - Verifica via `Class.forName(..., false, classLoader)` e presença de métodos se Adventure Inventory, Paper `AsyncChatEvent`, Adventure `MiniMessage` e Adventure Messaging estão disponíveis.
3. **Fronteira isolada (`com.betterlanbroadcasterx.bukkit.compat.paper`):**
   - `PaperCompatFactory` expõe assinaturas públicas utilizando **apenas** tipos Bukkit/JDK puros (`BukkitPlatformScheduler`, `BukkitMenuRenderer`, `Listener`, `BukkitMessageDispatcher`, `UnaryOperator<String>`).
   - Em servidores Bukkit/Spigot/CraftBukkit, nenhuma classe de `compat/paper` é carregada pela JVM; o plugin usa `BukkitMainThreadScheduler`, `LegacyBukkitMenuRenderer`, `LegacyBukkitChatListener`, `BukkitMessageDispatcher.legacy()` e `LegacyColorFormatter`.
   - Em servidores Paper/Purpur, o plugin ativa automaticamente `PaperAdventureMenuRenderer` (24-bit RGB), `PaperAsyncChatListener` (`AsyncChatEvent`), `PaperAdventureMessageDispatcher` e `PaperMiniMessageBridge`.
4. **Verificação automática de constant pool em build (`VerifyBukkitArtifactTask`):**
   - Inspeciona todos os `.class` fora de `com/betterlanbroadcasterx/bukkit/compat/paper/` dentro de `BetterLANBroadcasterX-2.4.2.jar` e falha o build se qualquer entrada UTF-8 do constant pool referenciar `io/papermc/`, `com/destroystokyo/`, `net/kyori/` ou `org/purpurmc/`.

---

## 4. Arquitetura Folia (Experimental)

Quando `io.papermc.paper.threadedregions.RegionizedServer` é detectado:

- `PlatformSchedulerFactory` instancia `FoliaRegionScheduler` e **jamais** chama `Server.getScheduler()`. Se `GlobalRegionScheduler` ou `AsyncScheduler` forem nulos, a inicialização falha explicitamente com `IllegalStateException`.
- **Roteamento de threads:**
  - Operações de jogador (abrir/fechar GUI, enviar mensagens, validar permissão pós-chat) → `EntityScheduler` (`player.getScheduler().run(...)`).
  - Operações globais de servidor → `GlobalRegionScheduler`.
  - Multicast UDP, enumeração de interfaces e I/O YAML → worker daemon dedicado (`BLBX-Folia-Worker`), sem tocar estado de entidades ou mundo.
- **Rastreamento atômico livre de corrida (`TrackedFoliaTask`):** cada tarefa é registrada antes da submissão ao scheduler do Folia, garantindo limpeza determinística mesmo em conclusão imediata, exceção, aposentadoria de entidade ou encerramento simultâneo.
- **Status:** homologação inicial validada em Folia 1.21.11; marcado como **Experimental** até que testes de carga multi-região de longa duração sejam concluídos.

---

## 5. Confiabilidade de Rede, Concorrência e Persistência (`blbx-core`)

1. **Protocolo imutável (`LanPacketCodec`):** `224.0.2.60:4445`, TTL `1`, UTF-8 estrito, `[MOTD]<motd>[/MOTD][AD]<port>[/AD]`, sanitização contra injeção de marcadores/controle e truncamento seguro por code point até 1400 bytes. O mesmo pacote vai para `[ff75:230::60]:4445`, onde escutam os jogos com NeoForge e com Forge no Minecraft 1.18 ou mais novo.
2. **Motor Multicast (`LanBroadcastEngine` + `NioDatagramMulticastTransport`):**
   - `DatagramChannel.open(StandardProtocolFamily.INET)` com `SO_REUSEADDR`, `IP_MULTICAST_TTL` e `IP_MULTICAST_IF` sem DNS lookup.
   - **IPv6:** cada interface ganha um segundo canal (`StandardProtocolFamily.INET6`) quando ela e a JVM têm IPv6. Ele nunca conta como falha: o `SendResult` e o `/blb doctor` olham só o IPv4.
   - O jogo se conecta ao endereço de origem do pacote. Por isso o IPv6 só é usado quando `ServerStatusProvider.acceptsIpv6()` diz que o servidor aceita conexões em qualquer endereço (`server-ip` vazio, ou `0.0.0.0` no proxy). O motor pergunta isso ao iniciar e no `/blb reload`.
   - Quando a rede só tem endereços `fe80::`, o jogo precisa do `%interface` para se conectar, e até o Minecraft 1.21.3 (Guava 32) ele perde esse pedaço. No Linux e no macOS a conexão falha. No Windows ela funciona, porque o jogo escuta e conecta pela mesma rede, a de menor métrica. O pacote não tem como corrigir isso. Broadcast IPv4 evitaria o problema, mas o jogo recebe broadcast de todas as redes: quem joga no computador do servidor veria uma entrada por placa.
   - Se a inicialização falhar após `transport.open(...)`, o transporte recém-aberto é fechado imediatamente no bloco de erro, evitando vazamento de sockets.
   - `reconfigure()` reabre automaticamente o transporte se a configuração de rede mudar **ou** se `transport.activeInterfaces()` estiver vazio (auto-recuperação no `/blb reload`).
   - Ciclos repetidos de `start()` / `stop()` cancelam tarefas anteriores, limpam cache de payload, fecham todos os canais e reiniciam o throttle de recuperação.
   - `startWithRetry()` mantém novas tentativas a cada 10 segundos quando a rede ainda não está pronta; `stop()` e `shutdown()` as cancelam.
   - Em execução, as interfaces selecionadas são comparadas com as do host a cada 15 segundos, e os canais só são reabertos se houver mudança.
   - `sendAll()` trata `ClosedChannelException` de forma limpa em encerramentos concorrentes.
3. **Serviço administrativo serializado (`DefaultBlbxAdminService`):**
   - Todas as mutações de estado (`startBroadcasting`, `stopBroadcasting`, `reloadAll`, `applyConfig`, `updateConfig`, `selectLanguage`) são encadeadas em fila lock-free (`mutationTail`), impedindo *lost updates* entre cliques concorrentes no painel e comandos sem bloquear threads do servidor.
   - `reloadAll()` reconcilia também o estado `FAILED` quando `broadcast-enabled: false` e só recarrega traduções após validação bem-sucedida da configuração.
4. **Persistência YAML atômica (`YamlConfigStore`):** BoostedYAML `1.3.8`, escrita via arquivo temporário irmão + `FileChannel.force(true)` + `ATOMIC_MOVE`, preservando comentários e jamais sobrescrevendo arquivos malformados.
5. **Painel textual compartilhado (`TextControlPanelSessionManager`):** reutilizado de forma idêntica por **Velocity**, **BungeeCord/Waterfall** e **Sponge** (eliminando o antigo `VelocityPanelSessionManager` duplicado).

### Diagnóstico (`/blb doctor`)

- `core/diagnostics/LanDoctor` decide os achados a partir da configuração, do status do motor e das interfaces. Não conhece APIs de plataforma.
- `LanProbe` isola a rede: `JvmLanProbe` escuta o grupo `224.0.2.60:4445` em cada interface ativa, sem enviar nada, e testa a porta anunciada em todas as interfaces ao mesmo tempo. Tudo é NIO não bloqueante, com limite de tempo e cancelamento quando o motor entra em `SHUTDOWN`.
- `DefaultBlbxAdminService.runDoctor()` roda em uma thread própria (`BLBX-Doctor`), uma verificação por vez. **Nunca** use o `asyncExecutor`: é a mesma thread que envia os anúncios, e esperar nela calaria justamente o que está sendo verificado.
- Uma segunda origem com o mesmo IP da máquina e a mesma porta anunciada indica outro anunciante: o BLBX usa uma única porta UDP IPv4 por interface. O grupo IPv6 não é verificado.

---

## 6. Mundos abertos para LAN (Fabric e NeoForge)

No jogo não há servidor dedicado: o BLBX assume o anúncio que o Minecraft já faz quando o jogador abre o mundo para a LAN.

1. **Quem anuncia (`LanServerPingerMixin` + `LanWorldAnnouncer`):** a thread de anúncio do Minecraft continua rodando e pergunta ao BLBX antes de cada pacote. Se o BLBX estiver anunciando, o pacote do jogo não sai; se não conseguir (arquivo com erro, nenhuma rede), o do jogo sai como sempre. Assim o mundo nunca aparece em dobro nem some por causa do BLBX.
2. **Motor:** é o mesmo `LanBroadcastEngine` dos servidores, com as opções de `config/betterlanbroadcasterx/lan-world.yml`. O `YamlConfigStore` recebe os padrões desse arquivo e só grava as chaves que existem nele.
3. **Grupo IPv6:** igual aos servidores. O Minecraft abre o mundo em todos os endereços, então o BLBX anuncia sempre em `224.0.2.60` e em `ff75:230::60`, no Fabric e no NeoForge.
4. **Botão:** cada versão do Minecraft tem o seu menu, e cada menu tem o seu mixin. O `LanWorldMixinPlugin` deixa de fora os que não existem na versão em uso.

   | Minecraft | Menu | Mixin |
   | :--- | :--- | :--- |
   | 26.1 | `ShareToLanScreen` | `ShareToLanScreenMixin` |
   | 26.2 | `MultiplayerOptionsScreen` | `MultiplayerOptionsScreenMixin` |
   | 26.3 ou mais novo | `WorldOptionsScreen` | `WorldOptionsScreenMixin` |

5. **Tela (`LanWorldScreen`):** usa só componentes do Minecraft que são iguais em todas as versões suportadas, sem código de desenho próprio. Os textos ficam em `assets/betterlanbroadcasterx/lang/`, nos mesmos 18 idiomas.
6. **Falhas:** os mixins são opcionais (`required: false`, `defaultRequire: 0`). Se uma versão futura do Minecraft mudar esses menus, o jogo abre normalmente, sem o botão.
