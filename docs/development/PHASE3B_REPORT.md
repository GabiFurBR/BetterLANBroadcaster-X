# Relatório da Fase 3B — BetterLANBroadcasterX (BLBX)
## Adaptador Velocity

**Projeto:** BetterLANBroadcasterX (`BLBX`)  
**Identidade:** `com.betterlanbroadcasterx` | Plugin ID `betterlanbroadcasterx` | Comando `/blb` (`/blbx`, `/betterlanbroadcaster`) | Permissão `betterlanbroadcasterx.admin` | Licença GNU GPL v3.0  
**Status da Fase 3B:** Implementação, build multi-módulo, inspeção do Shadow JAR e suíte automatizada **concluídos**; homologação em proxy Velocity real e rede LAN física **pendente de execução pelo proprietário**.

---

## 1. Resumo

A Fase 3B implementou a integração oficial do BetterLANBroadcasterX para proxies **Velocity** no módulo independente `:blbx-platform-velocity`, reutilizando integralmente o `blbx-core` (`LanBroadcastEngine`, `LanPacketCodec`, `YamlConfigStore`, `YamlTranslationService`, `DefaultBlbxAdminService`, `BlbxCommandRouter` e `ControlPanelController`) sem qualquer acoplamento com `:blbx-platform-paper` ou APIs Bukkit/Paper.

---

## 2. Arquitetura

- Separação estrita em 3 módulos independentes:
  - `:blbx-core` — lógica de negócio compartilhada, 100% pura Java 17 (0 imports Minecraft/proxy).
  - `:blbx-platform-paper` — adaptador Paper/Purpur (e Folia experimental isolado), 0 imports Velocity.
  - `:blbx-platform-velocity` — adaptador Velocity, 0 imports Bukkit/Paper/Spigot/Folia.
- Nenhuma duplicação de `LanBroadcastEngine`, protocolo LAN, persistência YAML, traduções ou lógica administrativa.
- A interface `/blb menu` no Velocity adapta o mesmo `ControlPanelController` do Core para um **Painel de Controle interativo/textual no chat** (com botões clicáveis Adventure e fallback numerado), preservando paridade funcional com as 8 seções do Core sem simular inventários Bukkit.

---

## 3. Módulo Criado

| Módulo | Caminho | Responsabilidade |
| :--- | :--- | :--- |
| `:blbx-platform-velocity` | `blbx-platform-velocity/` | Adaptador Velocity 3.4+ (entrypoint `@Plugin`, lifecycle com rollback, scheduler próprio, comandos/aliases, painel interativo/textual em chat, placeholders reais do proxy, porta real de bind e empacotamento Shadow JAR). |

---

## 4. Arquivos Criados

### Build e Recursos (`blbx-platform-velocity`)
- `blbx-platform-velocity/build.gradle.kts`
- `blbx-platform-velocity/src/main/resources/velocity-default-config.yml`

### Código de Produção (`blbx-platform-velocity/src/main/java/com/betterlanbroadcasterx/velocity/`)
- `BetterLANBroadcasterXVelocityPlugin.java`
- `VelocityPluginRuntime.java`
- `platform/VelocityBlbxLogger.java`
- `platform/VelocityServerStatusProvider.java`
- `platform/VelocityMotdPlaceholderResolver.java`
- `scheduler/VelocityPlatformScheduler.java`
- `command/VelocityCommandSender.java`
- `command/VelocityCommandAdapter.java`
- `panel/VelocityPanelSessionManager.java`
- `panel/VelocityChatControlPanel.java`
- *(Gerado no build: `build/generated/sources/blbxMetadata/java/main/com/betterlanbroadcasterx/velocity/VelocityBuildMetadata.java`)*

### Testes Automatizados (`blbx-platform-velocity/src/test/java/com/betterlanbroadcasterx/velocity/`)
- `VelocityPluginRuntimeTest.java`
- `command/VelocityCommandAdapterTest.java`
- `panel/VelocityChatControlPanelTest.java`
- `scheduler/VelocitySchedulerAndPlatformTest.java`

### Documentação
- `PHASE3B_REPORT.md`

---

## 5. Arquivos Modificados

- `settings.gradle.kts` — adição de `include(":blbx-platform-velocity")`.
- `gradle/libs.versions.toml` — adição de `velocity-api = "3.4.0"`.
- `README.md` — atualizado com as correções da Fase 3A, módulo `:blbx-platform-velocity` e todos os artefatos gerados.
- `ARCHITECTURE.md` — atualizado com o módulo `:blbx-platform-velocity`, tabela de isolamento entre módulos e seção 8 detalhando a arquitetura Velocity.
- `PHASE3A_REPORT.md` — adicionada a seção `Post-Audit Corrections` (`A-01`, `A-02`, `A-03`).

---

## 6. Dependências

| Dependência | Escopo | Módulo | Empacotada no JAR? | Finalidade |
| :--- | :--- | :--- | :---: | :--- |
| `project(":blbx-core")` | `implementation` | `blbx-platform-velocity` | **Sim** | Núcleo compartilhado + BoostedYAML 1.3.8 (relocado para `com.betterlanbroadcasterx.libs.boostedyaml`). |
| `com.velocitypowered:velocity-api:3.4.0` | `compileOnly` + `annotationProcessor` + `testImplementation` | `blbx-platform-velocity` | **Não** | API Velocity, Guice DI, Adventure (`Component`, `MiniMessage`, `ClickEvent`, `HoverEvent`), SLF4J e annotation processor oficial (`velocity-plugin.json`). |
| `org.junit.jupiter` (`5.14.5`) + `org.mockito:mockito-core:5.25.0` | `testImplementation` | `blbx-platform-velocity` | **Não** | Testes unitários determinísticos. |

---

## 7. Versão Velocity API

- **Versão escolhida:** `com.velocitypowered:velocity-api:3.4.0` (release estável e reproduzível verificada em `https://repo.papermc.io/repository/maven-public/`).
- **Justificativa:**
  1. Release fixa não-snapshot (`3.4.0`), garantindo builds reproduzíveis.
  2. Publicada com atributo Gradle `org.gradle.jvm.version = 17`, permitindo compilar `:blbx-platform-velocity` em **bytecode Java 17** (`--release 17`) sem elevar o requisito do projeto, mantendo compatibilidade com Velocity `3.4.x` (Java 17+) e `3.5.x` (Java 21+).
  3. Fornece nativamente Adventure `4.26.1` (incluindo `MiniMessage`, `LegacyComponentSerializer`, `PlainTextComponentSerializer`), SLF4J `2.0.17` e Guice `6.0.0`, evitando shading desnecessário.

---

## 8. Java Mínimo

| Módulo | Bytecode Alvo (`--release`) | Verificação `javap -v` | Requisitos em Runtime |
| :--- | :---: | :---: | :--- |
| `blbx-core` | Java 17 | `major version: 61` | Java 17+ |
| `blbx-platform-paper` | Java 17 | `major version: 61` | Paper/Purpur 1.20.4 (Java 17+) até 1.21.x (Java 21+) |
| `blbx-platform-velocity` | Java 17 | `major version: 61` | Velocity 3.4.x (Java 17+) e 3.5.x (Java 21+) |

Compilado no ambiente com Oracle JDK `25.0.3` usando `--release 17` em todos os módulos.

---

## 9. Metadados do Plugin

Gerados automaticamente pelo annotation processor oficial do Velocity a partir de `@Plugin` em `BetterLANBroadcasterXVelocityPlugin` e gravados em `velocity-plugin.json` dentro do JAR:

```json
{"id":"betterlanbroadcasterx","name":"BetterLANBroadcasterX","version":"0.1.0-SNAPSHOT","description":"One broadcaster. Every platform. Native Minecraft LAN multicast discovery for Velocity proxies.","authors":["GabiFurBR","myxxr"],"dependencies":[],"main":"com.betterlanbroadcasterx.velocity.BetterLANBroadcasterXVelocityPlugin"}
```

- Nenhuma dependência obrigatória desnecessária (não depende de LuckPerms).
- Versão sincronizada automaticamente com o `project.version` do Gradle via `GenerateVelocityBuildMetadataTask`.

---

## 10. Comandos

Registrados via `CommandManager.metaBuilder("blb").aliases("blbx", "betterlanbroadcaster").plugin(plugin).build()` em `VelocityPluginRuntime`:

- Raiz: `/blb`
- Aliases: `/blbx`, `/betterlanbroadcaster`
- Subcomandos delegados ao `BlbxCommandRouter`: `help`, `menu`, `start`, `stop`, `status`, `reload`, `info`, `interfaces` (comando sem argumentos exibe ajuda).
- Permissão obrigatória: `betterlanbroadcasterx.admin`, verificada no `BlbxCommandRouter`, no `VelocityCommandAdapter.suggest(...)` e em todas as ações internas do `VelocityChatControlPanel`.
- Console: executa todos os subcomandos administrativos normalmente e recebe feedback claro caso execute `/blb menu`.
- Tab-completion não-bloqueante para subcomandos e para ações de sessão do `/blb menu <...>`.

---

## 11. Interface Administrativa Textual (Control Panel)

Implementada por `VelocityChatControlPanel` + `VelocityPanelSessionManager`, reutilizando integralmente `ControlPanelController` (8 seções: `MAIN_DASHBOARD`, `BROADCASTING`, `GENERAL_SETTINGS`, `NETWORK_SETTINGS`, `MOTD_SETTINGS`, `LANGUAGE_SETTINGS`, `DIAGNOSTICS`, `INFORMATION`):

- **Botões interativos Adventure:** cada opção acionável inclui `ClickEvent.runCommand("/<alias> menu <n>")` e `HoverEvent.showText(...)` com lore e comando.
- **Fallback textual universal:** todas as entradas são numeradas (`[1] ...`, `[2] ...`) com rodapé explícito (`Use /blb menu <number> | back | confirm | save | cancel | close`), funcionando em qualquer versão de cliente conectada ao proxy.
- **Edição segura de MOTD sem risco de signed-chat kick:** utiliza `/blb menu motd <texto>` (com `ClickEvent.suggestCommand`) e `/blb menu cancel`, submetendo o texto ao `ControlPanelController.submitTextInput(...)` sem interceptar nem cancelar `PlayerChatEvent`.
- **Segurança e sessões:** sessões isoladas por `UUID` com `sessionToken`, TTL configurável (10 min de inatividade; 60 s para prompt de entrada), limpeza periódica via scheduler do Velocity, limpeza imediata em `DisconnectEvent`, revalidação de permissão `betterlanbroadcasterx.admin` em cada interação e confirmação obrigatória para alterações críticas de rede.
- **Enriquecimento de informações:** seção `INFORMATION` exibe plataforma `Velocity`, versão real do proxy (`ProxyServer.getVersion()`) e versão Java.

---

## 12. Scheduler

Implementado em `VelocityPlatformScheduler` (sem reutilizar nenhuma classe de Paper/Folia/Bukkit):

- Utiliza `ProxyServer.getScheduler().buildTask(plugin, ...)` para tarefas assíncronas e periódicas do proxy (como limpeza de sessões expiradas), rastreadas com o mesmo mecanismo atômico livre de corrida (`TrackedVelocityTask` registrado antes da submissão, limpeza em `complete()`, cancelamento imediato e idempotente em caso de `close()` concorrente).
- Isola o motor multicast UDP e a persistência YAML em um worker daemon dedicado single-threaded (`DefaultBlbxScheduler("BLBX-Velocity-Worker")`), impedindo bloqueio de threads de rede/Netty do proxy.
- `close()` idempotente cancela todas as tarefas rastreadas e encerra o executor.

---

## 13. Placeholders

- `VelocityServerStatusProvider`:
  - `{online}`: `Math.max(0, proxyServer.getPlayerCount())`
  - `{max}`: `proxyServer.getConfiguration().getShowMaxPlayers()` (retorna `0` de forma segura se indisponível, sem inventar valores)
- `VelocityMotdPlaceholderResolver`: resolve `{online}` e `{max}` via `CorePlaceholderResolver`, suportando tags Adventure `MiniMessage` e códigos legacy `&` convertidos para `§`.
- PlaceholderAPI não foi introduzido nesta fase (fora de escopo).

---

## 14. Configuração

- Reutiliza integralmente `YamlConfigStore`, `BroadcastConfig`, `YamlTranslationService` e os 18 catálogos de idiomas do `blbx-core`.
- Diretório oficial injetado por `@DataDirectory Path`: `plugins/betterlanbroadcasterx/` contendo `config.yml` (gerado a partir de `/velocity-default-config.yml` com `language: pt-BR`, `broadcast-port: 0` e comentários preservados) e `lang/*.yml` (`pt-BR` padrão, `en-US` fallback).
- Preserva configurações legadas (`language: en`, etc.) e nunca sobrescreve arquivos YAML malformados.

---

## 15. Multicast

- Reutiliza integralmente `LanBroadcastEngine`, `NioDatagramMulticastTransport`, `JvmNetworkInterfaceProvider`, `NetworkInterfaceSelector` e `LanPacketCodec`.
- **Porta real do proxy:** `VelocityServerStatusProvider.detectedServerPort()` lê diretamente `ProxyServer.getBoundAddress().getPort()` (anunciando a porta de entrada real do proxy Velocity, nunca assumindo `25565` nem a porta de um backend aleatório). Quando `broadcast-port` é configurado explicitamente na `config.yml`, o valor validado da configuração prevalece.
- Protocolo integralmente preservado: IPv4 multicast `224.0.2.60`, porta UDP `4445`, TTL `1`, UTF-8, intervalo padrão `1500 ms`, formato `[MOTD]<motd>[/MOTD][AD]<port>[/AD]`.

---

## 16. Testes Executados

Comando executado:

```powershell
.\gradlew.bat clean test build --warning-mode=all --no-daemon --no-build-cache
```

### Suíte `:blbx-platform-velocity` (4 classes, 16 testes)
- **`VelocityPluginRuntimeTest` (5 testes):** inicialização gerando `config.yml` (`pt-BR`) e `lang/*.yml`, registro de comandos/listeners e `shutdown()` idempotente; preservação de config legada (`language: en`) e rollback sem corrupção em YAML malformado; rollback parcial em `CommandManager` ausente; fluxo completo de multicast com porta real do proxy (`25577`), exclusão de interface (`docker0`), resolução de `{online}`/`{max}` e recuperação após erro transitório; falha de leitura no `ConfigStore`.
- **`VelocityCommandAdapterTest` (4 testes):** `/blb`, `/blbx` e `/betterlanbroadcaster` sem argumentos; execução de todos os subcomandos (`help`, `start`, `stop`, `status`, `reload`, `info`, `interfaces`) via console e bloqueio de `menu` no console; negação sem permissão, tab-completion filtrada e subcomando desconhecido; abertura de `/blbx menu` por jogador autorizado e sugestões de tab-complete de sessão.
- **`VelocityChatControlPanelTest` (4 testes):** renderização de botões clicáveis (`ClickEvent.runCommand`), fallback textual numerado e navegação por todas as 8 seções (com enriquecimento `INFORMATION`); sessões independentes por jogador, limpeza no `DisconnectEvent`, revogação de permissão e expiração por TTL; confirmação obrigatória, cancelamento e salvamento de edição crítica de rede; validação/rejeição/salvamento de MOTD via `/blb menu motd`, troca de idioma (`en-US`) e fechamento de sessão.
- **`VelocitySchedulerAndPlatformTest` (3 testes):** rastreamento atômico de tarefas imediatas, atrasadas, exceções, conclusão concorrente durante registro e `close()` simultâneo com cancelamento idempotente (sem `Thread.sleep()`); `VelocityServerStatusProvider` com porta real (`25577`) e fallback seguro `0` sem inventar `25565`; `VelocityMotdPlaceholderResolver` com `{online}`, `{max}`, `&` e MiniMessage.

---

## 17. Resultados

| Módulo | Arquivos de Teste | Executados | Aprovados | Falhas | Erros | Ignorados |
| :--- | :---: | :---: | :---: | :---: | :---: | :---: |
| `:blbx-core` | 12 | 105 | **105** | 0 | 0 | 0 |
| `:blbx-platform-paper` | 4 | 33 | **33** | 0 | 0 | 0 |
| `:blbx-platform-velocity` | 4 | 16 | **16** | 0 | 0 | 0 |
| **Total** | **20** | **154** | **154** | **0** | **0** | **0** |

- **Warnings de compilação (`-Xlint:all`) e Gradle (`--warning-mode=all`):** `0`.
- **Verificações de artefato:** `:blbx-platform-paper:verifyPaperArtifacts` e `:blbx-platform-velocity:verifyVelocityArtifact` **aprovadas**; Configuration Cache reutilizado com zero problemas.
- **Aviso da JVM nos testes Mockito em JDK 25:** `Java HotSpot(TM) 64-Bit Server VM warning: Sharing is only supported for boot loader classes because bootstrap classpath has been appended` (aviso CDS padrão em tempo de teste; ausente em produção).

---

## 18. Artefatos

| Artefato | Caminho Absoluto | Tamanho | Verificação |
| :--- | :--- | ---: | :--- |
| **Velocity (distribuível)** | `E:\VSCode\Plugins\BetterLANBroadcasterX\blbx-platform-velocity\build\libs\BetterLANBroadcasterX-Velocity-0.1.0-SNAPSHOT.jar` | `687.312 bytes` (`671,20 KB`) | 473 entradas; `velocity-plugin.json` válido; 292 classes BoostedYAML relocadas; 0 `dev/dejvokep`; 0 APIs Velocity/Bukkit/Kyori; 18 idiomas; `velocity-default-config.yml`. |
| **Paper/Purpur oficial** | `E:\VSCode\Plugins\BetterLANBroadcasterX\blbx-platform-paper\build\libs\BetterLANBroadcasterX-Paper-0.1.0-SNAPSHOT.jar` | `702.427 bytes` (`685,96 KB`) | 484 entradas; sem `folia-supported: true`; BoostedYAML relocado; 0 APIs do servidor. |
| **Folia experimental** | `E:\VSCode\Plugins\BetterLANBroadcasterX\blbx-platform-paper\build\libs\BetterLANBroadcasterX-Paper-Folia-Experimental-0.1.0-SNAPSHOT.jar` | `702.469 bytes` (`686,00 KB`) | 484 entradas (equivalência estrutural verificada); com `folia-supported: true` e descrição experimental. |
| **Core** | `E:\VSCode\Plugins\BetterLANBroadcasterX\blbx-core\build\libs\blbx-core-0.1.0-SNAPSHOT.jar` | `188.815 bytes` (`184,39 KB`) | 104 entradas; Java 17 (`major 61`); 0 APIs Minecraft/proxy. |

---

## 19. Homologação

**Status:** **Pendente** (não há proxy Velocity ativo neste ambiente; testes automatizados com mocks não substituem homologação real).

### Roteiro reproduzível de homologação no Velocity
1. Copie `blbx-platform-velocity/build/libs/BetterLANBroadcasterX-Velocity-0.1.0-SNAPSHOT.jar` para a pasta `plugins/` de um proxy Velocity `3.4.x` (ou `3.5.x`).
2. Configure `bind` no `velocity.toml` (ex.: `0.0.0.0:25577` ou `0.0.0.0:25565`) e inicie o proxy.
3. Confirme nos logs:
   - Carregamento de `betterlanbroadcasterx` sem erros de classloader.
   - Criação de `plugins/betterlanbroadcasterx/config.yml` (`language: pt-BR`) e `plugins/betterlanbroadcasterx/lang/*.yml`.
   - Log informando a porta real detectada (`boundPort=...`).
4. No console do proxy, execute `/blb`, `/blbx`, `/betterlanbroadcaster`, `/blb info`, `/blb status`, `/blb interfaces`, `/blb start`, `/blb reload`, `/blb stop` e `/blb menu` (confirmando bloqueio limpo do menu no console).
5. Conecte um jogador **sem** `betterlanbroadcasterx.admin` e valide negação nos comandos e tab-complete vazio.
6. Conecte um jogador **com** `betterlanbroadcasterx.admin`:
   - Execute `/blb menu` e navegue pelas 8 seções clicando nos itens e também digitando `/blb menu <número>`.
   - Em **Network Settings**, teste *stage → confirmação obrigatória → cancelamento* e *stage → confirmação → salvamento*.
   - Em **MOTD Settings**, teste `/blb menu motd [MOTD][/MOTD]` (rejeitado), `/blb menu motd &aProxy LAN ({online}/{max})` e `/blb menu save`.
   - Em **Language Settings**, troque para `en-US` e retorne para `pt-BR`.
7. Com `/blb start` ativo, abra o Minecraft Java Edition em outro dispositivo na mesma LAN (tela **Multiplayer**) e confirme descoberta automática na porta real do proxy Velocity, exibição correta do MOTD com `{online}/{max}` e conexão funcional ao proxy.
8. Execute `/end` (desligamento) e reinicie o proxy, verificando encerramento limpo sem threads `BLBX-Velocity-Worker` pendentes e retomada automática respeitando `broadcast-enabled` persistido.

---

## 20. Limitações

- Homologação em proxy Velocity real e descoberta multicast UDP em LAN física permanecem pendentes (plugin não certificado para produção até execução da homologação real).
- Velocity não possui inventários Bukkit; o Control Panel é operado exclusivamente via chat interativo/comandos (`/blb menu`).
- Não inclui nesta fase BungeeCord, Spigot independente, PlaceholderAPI ou bStats.

---

## 21. Problemas Conhecidos

1. **Homologação real pendente:** Paper, Purpur, Folia experimental, Velocity e entrega física de multicast em LAN aguardam execução em servidores/proxies reais.
2. **Aviso CDS da JVM nos testes Mockito (JDK 25):** linha informativa de bootstrap classpath durante `:blbx-platform-paper:test` e `:blbx-platform-velocity:test` (sem impacto nos artefatos de produção).
3. **Rodapé de ajuda do painel Velocity:** a linha de fallback `Use /<label> menu <number> | back | confirm | save | cancel | close` está em texto técnico conciso em inglês (assim como o sufixo `" (type 'cancel' to abort)"` no Paper); ambos podem ser movidos para chaves dedicadas nos 18 catálogos de idioma em uma revisão futura.
4. **Detecção de porta no Velocity:** caso `ProxyServer.getBoundAddress()` retorne porta `0` (ex.: ambiente de teste ou proxy ainda sem bind), é necessário configurar explicitamente `broadcast-port` em `config.yml`, pois o adaptador nunca assume `25565` arbitrariamente.
