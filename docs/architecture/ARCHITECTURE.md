# Arquitetura do BetterLANBroadcasterX (BLBX)

Este documento descreve a arquitetura técnica do BetterLANBroadcasterX (BLBX) após a **Expansão Multiplataforma (Fases 3C, 3D, 3E, 3F e 4)**, cobrindo o núcleo compartilhado `blbx-core` e os 5 módulos de plataforma independentes (`blbx-platform-paper`, `blbx-platform-bukkit`, `blbx-platform-velocity`, `blbx-platform-bungeecord` e `blbx-platform-sponge`).

---

## 1. Visão Geral de Módulos

### Estrutura atual (Expansão Multiplataforma — 6 Módulos)

```text
BetterLANBroadcasterX/
├── build.gradle.kts              # Convenções globais, Java 17 (--release 17), builds reproduzíveis, JUnit 5
├── settings.gradle.kts           # 6 submódulos: core, paper, bukkit, velocity, bungeecord, sponge
├── gradle/
│   ├── libs.versions.toml        # Version Catalog centralizado (BoostedYAML 1.3.8, paper-api, spigot-api, velocity-api, bungeecord-api, spongeapi, JUnit 5, Mockito, Shadow 9.6.1)
│   └── wrapper/                  # Gradle Wrapper 9.9.4 com verificação SHA-256
├── blbx-core/                    # Núcleo puro Java 17 (BoostedYAML implementation, 0 APIs Minecraft/proxy)
│   ├── src/main/resources/
│   │   ├── config.yml            # Template padrão comentado da configuração BLBX
│   │   └── languages/*.yml       # 18 catálogos de idiomas embutidos (en-US, pt-BR, ..., id-ID)
│   └── src/main/java/com/betterlanbroadcasterx/core/
│       ├── BlbxIdentity.java     # Constantes canônicas de identidade do projeto
│       ├── protocol/             # Constantes LAN, LanBroadcastPacket, LanPacketCodec, ProtocolException
│       ├── config/               # BroadcastConfig, ConfigValidator, ConfigStore, YamlConfigStore, ConfigValidationException
│       ├── network/              # NetworkInterfaceDescriptor, Provider, JvmNetworkInterfaceProvider, Selector, MulticastTransport, NioDatagramMulticastTransport, BroadcasterStatus
│       ├── runtime/              # LanBroadcastEngine (orquestração serializada, cache de payload, recuperação throttled)
│       ├── lifecycle/            # BroadcasterState, BroadcasterStateMachine, BroadcasterLifecycle
│       ├── placeholder/          # PlaceholderContext, PlaceholderResolver, CorePlaceholderResolver, LegacyColorFormatter, ServerStatusProvider
│       ├── i18n/                 # SupportedLocale (18 locales), TranslationService, YamlTranslationService, Reload/Validation results
│       ├── admin/                # BlbxAdminService, DefaultBlbxAdminService, AdminOperationResult, InterfaceDiagnostics, AdminDiagnostics
│       ├── command/              # BlbxCommandRouter, CommandSender, CommandContext, CommandExecutionResult, SubcommandDefinition, ControlPanelOpener
│       ├── menu/                 # ControlPanelController, ControlPanelSession, TextControlPanelSessionManager, MenuSection, MenuView, MenuEntry, MenuIcon, MenuAction, PendingConfigEdit
│       └── platform/             # BlbxLogger, BlbxScheduler, DefaultBlbxScheduler, ScheduledTaskHandle, PermissionSubject, BlbxPlatform
├── blbx-platform-paper/          # Paper, Purpur e Folia Experimental isolado (GUI 54 slots + Adventure + 2 JARs)
├── blbx-platform-bukkit/         # Bukkit e Spigot puros (GUI 54 slots sem Paper/Adventure, bloqueio contra Folia)
├── blbx-platform-velocity/       # Velocity 3.4+/4.x (painel interativo/textual em chat, @Plugin, porta real)
├── blbx-platform-bungeecord/     # BungeeCord e Waterfall legado (painel interativo/textual, bungee.yml, ListenerInfo)
└── blbx-platform-sponge/         # SpongeAPI 10 (painel interativo/textual Adventure, META-INF/sponge_plugins.json)
```

### Componentes compartilhados no Core (sem duplicação entre adaptadores)
- **`LegacyColorFormatter`** (`com.betterlanbroadcasterx.core.placeholder`): tradução pura Java de códigos legacy `&` para `§` e detecção de tags MiniMessage, reutilizada por Paper, Bukkit/Spigot, Velocity, BungeeCord e Sponge.
- **`TextControlPanelSessionManager`** (`com.betterlanbroadcasterx.core.menu`): gerenciamento thread-safe de sessões individuais de painel textual/interativo em chat (indexação 1-based, TTL configurável, expiração de texto e purge), reutilizado por BungeeCord e Sponge (e alinhado com Velocity).

---

## 2. Separação Core vs Plataforma e Fronteiras de Dependência

### Regra arquitetural obrigatória

**`blbx-core` jamais pode depender de nenhuma API de plataforma Minecraft.**

Isso proíbe qualquer dependência de compilação, importação ou acoplamento com:
- Bukkit, CraftBukkit, Spigot, Paper, Purpur, Folia
- Velocity, BungeeCord, Waterfall
- PlaceholderAPI ou SDKs de telemetria específicos de plataforma (bStats)

### Mecanismo de desacoplamento (Ports & Adapters / SPI)

Toda interação entre o núcleo e o ambiente de execução ocorre exclusivamente através de contratos Java puros no `blbx-core`:

| Contrato SPI (`blbx-core`) | Responsabilidade do adaptador de plataforma |
| :--- | :--- |
| `BlbxPlatform` | Ponto de agregação de serviços da plataforma (`platformName`, `dataDirectory`, `logger`, `serverStatusProvider`, `scheduler`, `configStore`). |
| `BlbxLogger` | Ponte fina para SLF4J (Velocity/Paper) ou JUL (Spigot/BungeeCord) sem acoplar o núcleo a um framework de log. |
| `ServerStatusProvider` | Fornece `PlaceholderContext` (`online`, `max`) e porta TCP detectada de forma **thread-safe e não bloqueante**. |
| `BlbxScheduler` / `ScheduledTaskHandle` | Abstração de execução assíncrona e periódica (compatível com executor dedicado, `AsyncScheduler` do Folia ou scheduler da plataforma). |
| `ConfigStore` | Persistência síncrona e assíncrona (`saveAsync`) de `BroadcastConfig`, garantindo que `/blb start` e `/blb stop` possam gravar `broadcast-enabled` sem bloquear threads do servidor/região. |
| `NetworkInterfaceProvider` | Fornece `List<NetworkInterfaceDescriptor>` para permitir testes determinísticos sem dependência do SO real. |
| `MulticastTransport` | Porta para o motor `DatagramChannel` IPv4 (Fase 2), isolando sockets OS do restante da lógica do núcleo. |

### Política de build, Java e Shading

- **Bytecode baseline:** Java 17 (`options.release.set(17)`), compilável em JDK 17, 21 e 25 e compatível com a linha de base de todas as plataformas alvo modernas.
- **Dependências runtime do `blbx-core` (Fase 2A):** Apenas `dev.dejvokep:boosted-yaml:1.3.8` em escopo `implementation` (0 dependências transitivas runtime, bytecode Java 8 — major version `52`, sem vazamento na API pública do core); JUnit 5 (`5.14.5`) existe exclusivamente em `testImplementation`.
- **Shadow plugin (`com.gradleup.shadow:9.6.1`):** Declarado no Version Catalog e registrado no root com `apply false`. Não é aplicado ao `blbx-core`; é aplicado em `blbx-platform-paper` (gerando `BetterLANBroadcasterX-Paper-0.1.0-SNAPSHOT.jar` e `BetterLANBroadcasterX-Paper-Folia-Experimental-0.1.0-SNAPSHOT.jar`, verificados por `verifyPaperArtifacts`) e em `blbx-platform-velocity` (gerando `BetterLANBroadcasterX-Velocity-0.1.0-SNAPSHOT.jar`, verificado por `verifyVelocityArtifact`), ambos relocando `dev.dejvokep.boostedyaml` → `com.betterlanbroadcasterx.libs.boostedyaml`, mantendo as APIs de servidor/proxy estritamente em `compileOnly` e excluindo `META-INF/versions/*/module-info.class`, `META-INF/maven/**` e assinaturas `META-INF/*.SF|DSA|RSA`.

---

## 3. Compatibilidade de Protocolo

O codec `LanPacketCodec` implementa e protege por testes automatizados o contrato exato do protocolo nativo Minecraft LAN Discovery:

- **Grupo multicast IPv4 padrão:** `224.0.2.60`
- **Porta UDP padrão:** `4445`
- **TTL padrão:** `1`
- **Intervalo padrão:** `1500 ms` (faixa validada: `50 ms` a `86.400.000 ms`)
- **Codificação:** `UTF-8` estrito (rejeitando sequências de bytes UTF-8 malformadas via `CodingErrorAction.REPORT` na decodificação)
- **Formato de pacote:** `[MOTD]<motd>[/MOTD][AD]<port>[/AD]`
- **Orçamento conservador de datagrama:** `1400` bytes UTF-8 (evita fragmentação IPv4 em MTU Ethernet padrão de 1500 bytes)

### Garantias do `LanPacketCodec`
1. **Sanitização de entrada:** Remove marcadores reservados (`[MOTD]`, `[/MOTD]`, `[AD]`, `[/AD]`, case-insensitive) e caracteres de controle C0/DEL (`< 0x20` e `0x7F`) durante a codificação.
2. **Truncamento seguro por code point UTF-8:** Nunca divide pares substitutos (ex.: emojis de 4 bytes) ou sequências multibyte, e remove qualquer caractere de formatação `§` (`\u00A7`) que fique órfão no final após o corte.
3. **Validação estrita na decodificação:** Rejeita pacotes sem delimitadores exatos, com lixo antes/depois, marcadores aninhados, portas não numéricas ou fora de `1..65535`, payloads vazios ou acima do limite e bytes UTF-8 inválidos.

---

## 4. Persistência YAML Adotada (BoostedYAML `1.3.8`)

Na **Fase 2A**, `dev.dejvokep:boosted-yaml:1.3.8` foi verificado empiricamente diretamente do Maven Central (450.917 bytes, bytecode Java 8 / major version `52`, 0 dependências transitivas runtime, apenas `META-INF/versions/11/module-info.class` em `META-INF/versions/`) e adotado como implementação padrão de `ConfigStore` (`YamlConfigStore`):

| Critério | **BoostedYAML (`dev.dejvokep:boosted-yaml:1.3.8`)** | **SnakeYAML (`org.yaml:snakeyaml:2.7`)** | **Configurate (`org.spongepowered:configurate-yaml:4.2.0`)** |
| :--- | :--- | :--- | :--- |
| **Versão verificada (Maven Central)** | `1.3.8` (bytecode major `52` — Java 8+) | `2.7` | `4.2.0` |
| **Especificação YAML** | YAML 1.2 (via SnakeYAML Engine interno já relocado) | YAML 1.1 (parser/emitter de baixo nível) | YAML 1.1 |
| **Dependências transitivas runtime** | **0** (confirmado via `:blbx-core:dependencies`) | **0** | Múltiplas (`geantyref`, `net.kyori.option`, anotações, Multi-Release) |
| **Preservação de comentários e chaves extras** | **Sim (nativo)** — preservados em `YamlConfigStore` | **Não** | Parcial |
| **Relocação no Shadow (fases futuras)** | **1 regra:** `dev.dejvokep.boostedyaml` → `com.betterlanbroadcasterx.libs.boostedyaml` (+ exclusão de `META-INF/versions/*/module-info.class`) | 1 regra | Complexa e propensa a vazamento |

### Garantias do `YamlConfigStore`
1. **Proteção contra perda de dados:** Leitura exclusivamente via `InputStream` com `createFileIfAbsent=false` e `autoUpdate=false`. YAML malformado, raiz não-mapeada ou valores/tipos inválidos disparam `IOException` ou `ConfigValidationException` **sem jamais modificar ou sobrescrever o arquivo do usuário em disco**.
2. **Escritas atômicas:** Toda gravação (criação de default ou `save`) grava integralmente em arquivo temporário irmão no mesmo diretório, força flush com `FileChannel.force(true)` e substitui o destino via `Files.move(..., REPLACE_EXISTING, ATOMIC_MOVE)` (com fallback seguro para `REPLACE_EXISTING`), garantindo que arquivos parcialmente escritos nunca sejam expostos.
3. **Preservação de comentários e chaves desconhecidas:** Ao atualizar um arquivo válido existente, o `YamlDocument` original é atualizado em memória antes da gravação atômica.
4. **Compatibilidade de porta e execução não-bloqueante:** Aceita `broadcast-port: 0` e `broadcast-port: auto`; `saveAsync` executa fora da thread chamadora com serialização exclusiva de disco (`ReentrantLock` dedicado apenas a I/O de arquivo).

---

## 5. Decisões Críticas de Rede e Concorrência

O motor multicast implementado na **Fase 2A** (`LanBroadcastEngine`, `NioDatagramMulticastTransport`, `JvmNetworkInterfaceProvider` e `DefaultBlbxScheduler`) concretiza as seguintes garantias:

1. **Configuração 100% imutável (`BroadcastConfig`):** Validação completa na construção, inclusive validação numérica estrita de endereços IPv4 multicast (`224.0.0.0/4`) **sem chamadas DNS** (`ConfigValidator.parseIpv4Octets` e `InetAddress.getByAddress`).
2. **Suporte multi-IPv4 e `displayName` com espaços (`NetworkInterfaceDescriptor` / `NetworkInterfaceSelector` / `JvmNetworkInterfaceProvider`):**
   - Cada interface coleta todos os seus endereços IPv4 não-loopback e prioriza endereços não link-local sobre APIPA (`169.254.0.0/16`) para diagnóstico.
   - Seleção manual e listas de exclusão (`network-interface-exclude`) casam por nome, `displayName` completo (incluindo espaços no Windows) ou qualquer IPv4 da interface.
   - Interfaces virtuais/VPN não são bloqueadas por heurística fixa; o operador decide via `auto` + `exclude` ou seleção manual.
3. **Zero locks compartilhados durante I/O de rede:**
   - `LanBroadcastEngine` serializa `start`, `reconfigure`, `stop`, `shutdown` e os ticks periódicos sobre a mesma fila single-thread do `BlbxScheduler` (`DefaultBlbxScheduler`), sem monitores `synchronized` ao redor de `DatagramChannel.send()` ou `NetworkInterface.getNetworkInterfaces()`.
   - `state()` (`BroadcasterStateMachine` via `AtomicReference`) e `status()` (`AtomicReference<BroadcasterStatus>`) são **100% lock-free**, não bloqueando mesmo quando `sendAll()` está em execução.
   - `NioDatagramMulticastTransport` mantém seus canais ativos em `AtomicReference<TransportState>` imutável, realizando troca atômica em `open(...)` antes de fechar os canais anteriores.
4. **Transporte IPv4 NIO e recuperação throttled:**
   - `DatagramChannel.open(StandardProtocolFamily.INET)` (IPv4 explícito), `IP_MULTICAST_IF`, `IP_MULTICAST_TTL`, bind em porta efêmera wildcard (`0.0.0.0:0`), sem `join()` no emissor.
   - Cache de payload UTF-8 no `LanBroadcastEngine` e 1 `ByteBuffer` por ciclo com `rewind()`.
   - Falhas de envio acionam recuperação de interfaces limitada por throttling (padrão 5 s), sem destruir canais saudáveis caso a recuperação falhe.
   - Encerramento determinístico via `shutdown()` cancelando tarefas periódicas, fechando canais (`addSuppressed` em erros secundários) e finalizando o scheduler com `awaitTermination(2s)` fora da própria thread do scheduler.

---

## 6. Camada Administrativa, Internacionalização e Painel de Controle (Fase 2B)

### 6.1 Serviço Administrativo Compartilhado (`com.betterlanbroadcasterx.core.admin`)
- **`BlbxAdminService` / `DefaultBlbxAdminService`** centraliza 100% das regras de negócio administrativas: `startBroadcasting`, `stopBroadcasting`, `reloadAll`, `applyConfig`, `updateConfig`, `selectInterface`, `addInterfaceExclusion`, `removeInterfaceExclusion`, `selectLanguage`, `inspectInterfaces` e `diagnostics`.
- **Nenhuma lógica duplicada:** tanto `BlbxCommandRouter` quanto `ControlPanelController` delegam toda mutação de estado e persistência exclusivamente ao `BlbxAdminService`, sem nunca manipular `LanBroadcastEngine` ou arquivos YAML diretamente.
- **Consistência transacional:** configurações inválidas ou que falhem ao reconfigurar o transporte são rejeitadas antes da persistência; nenhuma configuração parcialmente editada é aplicada.

### 6.2 Internacionalização em 18 Idiomas (`com.betterlanbroadcasterx.core.i18n`)
- **18 locales embutidos:** `en-US`, `pt-BR`, `pt-PT`, `es-ES`, `es-MX`, `fr-FR`, `de-DE`, `it-IT`, `nl-NL`, `pl-PL`, `ru-RU`, `uk-UA`, `tr-TR`, `zh-CN`, `zh-TW`, `ja-JP`, `ko-KR`, `id-ID` (`SupportedLocale`), com suporte também a aliases curtos legados (`br`, `en`, `zh`, etc.).
- **Padrão e fallback:** `pt-BR` como locale padrão e `en-US` como fallback obrigatório por chave.
- **Overrides externos seguros:** `YamlTranslationService` suporta geração atômica de arquivos padrão em `languages/<locale>.yml`, sobrescrita por chave e `reload()` atômico via `AtomicReference` sem interromper o broadcast ativo nem sobrescrever arquivos malformados.

### 6.3 Sistema de Comandos Agnóstico (`com.betterlanbroadcasterx.core.command`)
- **`BlbxCommandRouter`** suporta as raízes `/blb`, `/blbx` e `/betterlanbroadcaster`, permissão `betterlanbroadcasterx.admin`, subcomandos `help`, `menu`, `start`, `stop`, `status`, `reload`, `info`, `interfaces` e sugestões de tab-completion sem I/O bloqueante.
- Adaptadores futuros traduzem apenas remetentes nativos para `CommandSender` e delegam `execute(...)` / `suggest(...)`.

### 6.4 Fundação do Painel de Controle (`com.betterlanbroadcasterx.core.menu`) e Limitações de Plataforma
- **`ControlPanelController`** modela um inventário estilo baú de **54 slots** com 8 seções (`MAIN_DASHBOARD`, `BROADCASTING`, `GENERAL_SETTINGS`, `NETWORK_SETTINGS`, `MOTD_SETTINGS`, `LANGUAGE_SETTINGS`, `DIAGNOSTICS`, `INFORMATION`), ícones semânticos (`MenuIcon`), sessões isoladas por usuário (`ControlPanelSession`) e fluxo seguro de edição em 9 passos (`PendingConfigEdit` → validação → confirmação explícita para alterações críticas de rede → aplicação via `BlbxAdminService` → persistência → refresh).
- **Integração no Paper (Fase 3A):** `blbx-platform-paper` implementa a renderização real de 54 slots (`PaperMenuRenderer` + `PaperIconMapper` + `BlbxInventoryHolder`), sessões independentes por jogador com expiração (`PaperGuiSessionManager`), proteção completa de inventário e handoff thread-safe de MOTD via `AsyncChatEvent` (`PaperGuiManager`).
- **Integração no Velocity (Fase 3B):** como o Velocity não oferece inventários estilo Bukkit, `blbx-platform-velocity` não utiliza nenhuma classe Bukkit/Paper e renderiza o mesmo `ControlPanelController` em formato de **Painel de Controle textual/interativo no chat** (`VelocityChatControlPanel`), combinando botões clicáveis Adventure (`ClickEvent.runCommand`) com fallback numerado universal (`/blb menu <número>`), sessões independentes com TTL e edição de MOTD via `/blb menu motd <texto>` (evitando interceptação de chat assinado no Minecraft 1.19.1+). O console utiliza diretamente os subcomandos administrativos.

---

## 7. Adaptador Paper/Purpur e Scheduler Folia Experimental (Fase 3A)

### 7.1 Ciclo de vida e proteção contra vazamento de recursos
- `BetterLANBroadcasterXPaperPlugin` delega o ciclo de vida a `PaperPluginRuntime`, que executa inicialização ordenada (`config.yml` com padrão `pt-BR` em novas instalações, idiomas em `plugins/BetterLANBroadcasterX/lang/`, `PaperServerStatusProvider`, `LanBroadcastEngine`, `DefaultBlbxAdminService`, `ControlPanelController`, `PaperGuiManager`, `BlbxCommandRouter`, listeners e comandos).
- Qualquer falha durante `startup()` aciona `rollbackResources()`, encerrando tarefas agendadas, sessões de GUI, engine, transporte UDP e scheduler, e desabilitando o plugin no servidor.
- `shutdown()` é idempotente (`AtomicBoolean`), encerrando o motor multicast, sockets, sessões e executores de forma segura.

### 7.2 Isolamento Paper vs Folia Experimental
- `RuntimeEnvironmentDetector` detecta o ambiente por marcadores oficiais de classe (`io.papermc.paper.threadedregions.RegionizedServer`, `org.purpurmc.purpur.PurpurConfig`, `io.papermc.paper.configuration.GlobalConfiguration` / `com.destroystokyo.paper.PaperConfig`).
- `PlatformSchedulerFactory` isola completamente `PaperServerScheduler` (Paper/Purpur) de `FoliaExperimentalScheduler` (Folia):
  - `FoliaExperimentalScheduler` **nunca** chama `Server.getScheduler()` (`BukkitScheduler`), utiliza `GlobalRegionScheduler` para tarefas globais, `player.getScheduler()` (`EntityScheduler`) para operações de jogador/inventário, e worker daemon dedicado (`DefaultBlbxScheduler`) para UDP multicast e YAML fora de threads de região.
  - Se `GlobalRegionScheduler` ou `AsyncScheduler` estiverem indisponíveis em um runtime detectado como Folia, a inicialização falha explicitamente com `IllegalStateException` sem recorrer a fallback inseguro.
  - `plugin.yml` **não** declara `folia-supported: true`, preservando o status oficial de **Experimental — not officially supported or production-certified**.

### 7.3 Segurança de Inventário e Sessões da GUI
- Identificação exclusiva via `InventoryHolder` dedicado (`BlbxInventoryHolder` contendo `ownerUuid`, `sessionToken` e `MenuSection`), nunca por comparação de título.
- `PaperGuiManager` cancela incondicionalmente `InventoryClickEvent` e `InventoryDragEvent` quando o inventário superior pertence ao BLBX (bloqueando shift-click, double-click, hotbar swap, offhand swap, drop, drag e cliques no inventário inferior), sem interferir em inventários comuns do jogo.
- Revalidação de posse (`ownerUuid`), token de sessão, expiração (TTL padrão de 10 minutos; input de chat de 60 segundos) e permissão `betterlanbroadcasterx.admin` em cada clique e dentro do scheduler do jogador após claim atômico em `AsyncChatEvent`.

---

## 8. Adaptador Velocity (Fase 3B)

### 8.1 Independência entre Plataformas (6 Módulos)
| Módulo | Depende de | Proibido depender de |
| :--- | :--- | :--- |
| `blbx-core` | `boosted-yaml:1.3.8` | Qualquer API Minecraft/proxy |
| `blbx-platform-paper` | `blbx-core`, `paper-api:1.20.4-R0.1-SNAPSHOT` (`compileOnly`) | Outros adaptadores, Velocity, BungeeCord, Sponge |
| `blbx-platform-bukkit` | `blbx-core`, `spigot-api:1.18.2-R0.1-SNAPSHOT` (`compileOnly`) | Paper, Folia, Adventure, Velocity, BungeeCord, Sponge |
| `blbx-platform-velocity` | `blbx-core`, `velocity-api:3.4.0` (`compileOnly` + `annotationProcessor`) | Paper, Bukkit, Spigot, Folia, BungeeCord, Sponge |
| `blbx-platform-bungeecord` | `blbx-core`, `bungeecord-api:1.20-R0.2` (`compileOnly`) | Paper, Bukkit, Spigot, Folia, Velocity, Sponge |
| `blbx-platform-sponge` | `blbx-core`, `spongeapi:10.0.0` (`compileOnly`) | Paper, Bukkit, Spigot, Folia, Velocity, BungeeCord |

### 8.2 Entrypoint, Lifecycle e Metadados
- `BetterLANBroadcasterXVelocityPlugin` usa `@Plugin` (processado pelo annotation processor oficial do Velocity gerando `velocity-plugin.json` com `id="betterlanbroadcasterx"`, `version` sincronizada com o build Gradle via `VelocityBuildMetadata`, e zero dependências obrigatórias), `@Inject` (`ProxyServer`, SLF4J `Logger`, `@DataDirectory Path`) e `@Subscribe` (`ProxyInitializeEvent` / `ProxyShutdownEvent`).
- `VelocityPluginRuntime` coordena inicialização, rollback completo em falhas parciais (cancelando tarefas, removendo listeners/comandos, fechando engine/transporte/scheduler) e `shutdown()` idempotente.

### 8.3 Scheduler, Placeholders e Porta Real do Proxy
- `VelocityPlatformScheduler` utiliza o `Scheduler` nativo do Velocity (com slots atômicos `TrackedVelocityTask` livres de corrida) para tarefas de proxy e um worker daemon dedicado (`BLBX-Velocity-Worker`) para I/O multicast e persistência YAML.
- `VelocityServerStatusProvider` lê `{online}` de `ProxyServer.getPlayerCount()`, `{max}` de `ProxyConfig.getShowMaxPlayers()` e a porta anunciada diretamente de `ProxyServer.getBoundAddress().getPort()` (jamais presumindo `25565` ou portas de servidores backend).
- `VelocityMotdPlaceholderResolver` resolve `{online}`/`{max}` via `CorePlaceholderResolver` e suporta MiniMessage e códigos `&`.

### 8.4 Painel de Controle Textual/Interativo no Chat
- `VelocityChatControlPanel` + `VelocityPanelSessionManager` consomem diretamente `ControlPanelController` (todas as 8 seções), mantendo sessões isoladas por `UUID` com TTL (10 min; 60 s para prompt de texto), limpeza em `DisconnectEvent`, revalidação de permissão `betterlanbroadcasterx.admin` em cada ação, confirmação/cancelamento de edições críticas de rede e edição de MOTD via `/blb menu motd <texto>`.

---

## 9. Adaptadores Bukkit/Spigot, BungeeCord/Waterfall e Sponge (Fases 3C–3F)

### 9.1 `blbx-platform-bukkit` (Bukkit / CraftBukkit / Spigot)
- Compila exclusivamente contra `org.spigotmc:spigot-api:1.18.2-R0.1-SNAPSHOT` (`api-version: '1.18'`), sem `io.papermc.*` nem Kyori Adventure.
- Implementa GUI real de 54 slots (`BukkitGuiManager`, `BukkitMenuRenderer`, `BlbxBukkitInventoryHolder`) com proteção completa de inventário e handoff thread-safe de `AsyncPlayerChatEvent` para a thread principal via `BukkitPlatformScheduler` (rastreamento atômico de tarefas `TrackedSyncTask`).
- Possui guarda explícita contra execução acidental em Folia (`RegionizedServer`), recusando rodar `BukkitScheduler` de forma insegura e orientando o operador a usar o artefato dedicado Folia experimental.

### 9.2 `blbx-platform-bungeecord` (BungeeCord e Waterfall Legado)
- Compila contra `net.md-5:bungeecord-api:1.20-R0.2` (release estável do Maven Central), atendendo BungeeCord e Waterfall (fork compatível, hoje EOL pela PaperMC) em um único artefato.
- `BungeeServerStatusProvider` extrai `{online}`, `{max}` e a porta TCP real diretamente de `ListenerInfo.getSocketAddress()` sem presumir `25565`.
- `BungeeChatControlPanel` reutiliza `TextControlPanelSessionManager` e `ControlPanelController` com componentes clicáveis `TextComponent` + fallback textual numerado e limpeza no `PlayerDisconnectEvent`.

### 9.3 `blbx-platform-sponge` (SpongeAPI 10)
- Compila contra `org.spongepowered:spongeapi:10.0.0` (release estável Java 17), com metadados oficiais em `META-INF/sponge_plugins.json` e anotação `@Plugin("betterlanbroadcasterx")`.
- Registra `/blb` (aliases `blbx`, `betterlanbroadcaster`) via `RegisterCommandEvent<Command.Raw>` usando delegação segura para `SpongeCommandAdapter` e ciclo de vida `StartingEngineEvent<Server>` / `StoppingEngineEvent<Server>` / `ServerSideConnectionEvent`.
- `SpongeChatControlPanel` utiliza Adventure nativo do Sponge + `TextControlPanelSessionManager` + `ControlPanelController`, sem emular inventários Bukkit nem recorrer a reflexão.
