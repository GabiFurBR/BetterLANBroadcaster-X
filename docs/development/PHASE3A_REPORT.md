# Relatório da Fase 3A — BetterLANBroadcasterX (BLBX)
## Adaptador Paper/Purpur, GUI Administrativa de 54 Slots e Scheduler Folia Experimental

**Projeto:** BetterLANBroadcasterX (`BLBX`)  
**Identidade:** `com.betterlanbroadcasterx` | Comando `/blb` (`/blbx`, `/betterlanbroadcaster`) | Permissão `betterlanbroadcasterx.admin` | Licença GNU GPL v3.0  
**Status da Fase 3A:** Implementação, build, inspeção do Shadow JAR e suíte automatizada **concluídos**; homologação em servidores reais (Paper, Purpur, Folia experimental e rede LAN real) **pendente de execução pelo proprietário** (não há instância ativa de servidor Minecraft neste ambiente).

---

## 1. Resumo da Implementação

A Fase 3A entregou o primeiro adaptador de plataforma funcional do BetterLANBroadcasterX (`blbx-platform-paper`), conectando os contratos agnósticos do `blbx-core` ao ecossistema Paper/Purpur sem duplicar lógica de negócio e sem introduzir nenhuma API Minecraft no núcleo.

Foram entregues:
- Módulo Gradle independente `blbx-platform-paper` produzindo o artefato distribuível `BetterLANBroadcasterX-Paper-0.1.0-SNAPSHOT.jar` (698.087 bytes) com BoostedYAML relocado para `com.betterlanbroadcasterx.libs.boostedyaml`.
- Ciclo de vida determinístico (`BetterLANBroadcasterXPaperPlugin` + `PaperPluginRuntime`) com rollback completo em caso de falha parcial na inicialização e `shutdown()` idempotente.
- Alinhamento do idioma padrão em novas instalações Paper para `pt-BR` (`/paper-default-config.yml`) mantendo 100% de compatibilidade com configurações antigas (`en`, `br`, etc.) e com todos os testes anteriores do `blbx-core`.
- Ponte de comandos e tab-completion (`/blb`, `/blbx`, `/betterlanbroadcaster`) delegando integralmente ao `BlbxCommandRouter`.
- GUI administrativa real em inventário de **54 slots** integrada às 8 seções do `ControlPanelController`, com `BlbxInventoryHolder`, proteção completa contra manipulação de inventário, sessões isoladas por jogador com expiração e entrada de MOTD via `AsyncChatEvent` com cancelamento e validação.
- Scheduler Paper (`PaperServerScheduler`) e scheduler **Folia experimental isolado** (`FoliaExperimentalScheduler`), claramente marcado como *Experimental — not officially supported or production-certified*.

---

## 2. Novos Módulos

| Módulo | Caminho | Responsabilidade |
| :--- | :--- | :--- |
| `:blbx-platform-paper` | `blbx-platform-paper/` | Adaptador Paper/Purpur (com scheduler Folia experimental isolado), GUI de 54 slots, comandos, listeners, empacotamento Shadow JAR. |

---

## 3. Arquivos Criados

### Build e Recursos (`blbx-platform-paper`)
- `blbx-platform-paper/build.gradle.kts`
- `blbx-platform-paper/src/main/resources/plugin.yml`
- `blbx-platform-paper/src/main/resources/paper-default-config.yml`

### Código de Produção (`blbx-platform-paper/src/main/java/com/betterlanbroadcasterx/paper/`)
- `BetterLANBroadcasterXPaperPlugin.java`
- `PaperPluginRuntime.java`
- `platform/ServerRuntimeFlavor.java`
- `platform/RuntimeEnvironmentDetector.java`
- `platform/PaperBlbxLogger.java`
- `platform/PaperServerStatusProvider.java`
- `platform/PaperMotdPlaceholderResolver.java`
- `scheduler/PaperPlatformScheduler.java`
- `scheduler/PaperServerScheduler.java`
- `scheduler/FoliaExperimentalScheduler.java`
- `scheduler/PlatformSchedulerFactory.java`
- `command/PaperCommandSender.java`
- `command/PaperCommandExecutor.java`
- `gui/BlbxInventoryHolder.java`
- `gui/PaperIconMapper.java`
- `gui/PaperMenuRenderer.java`
- `gui/PaperGuiSessionManager.java`
- `gui/PaperGuiManager.java`

### Testes Automatizados (`blbx-platform-paper/src/test/java/com/betterlanbroadcasterx/paper/`)
- `PaperPluginRuntimeTest.java`
- `command/PaperCommandExecutorTest.java`
- `gui/PaperGuiManagerTest.java`
- `scheduler/PaperSchedulerAndFoliaTest.java`

### Documentação
- `PHASE3A_REPORT.md`

---

## 4. Arquivos Modificados

- `settings.gradle.kts` — inclusão de `include(":blbx-platform-paper")`.
- `gradle/libs.versions.toml` — adição de `paper-api = "1.20.4-R0.1-SNAPSHOT"` e `mockito = "5.25.0"` (verificados em `repo.papermc.io` e Maven Central).
- `blbx-core/src/main/java/com/betterlanbroadcasterx/core/config/YamlConfigStore.java` — adição retrocompatível do construtor `YamlConfigStore(Path configFile, Executor asyncExecutor, String defaultConfigResource)` para permitir que o adaptador Paper gere `config.yml` padrão com `language: pt-BR` sem alterar o comportamento dos contratos e testes do `blbx-core`.
- `README.md` — atualizado para refletir a conclusão da Fase 3A e o artefato Paper.
- `ARCHITECTURE.md` — atualizado com o módulo `blbx-platform-paper`, GUI de 54 slots e isolamento Paper/Folia experimental.

---

## 5. Dependências Adicionadas

| Dependência | Escopo | Módulo | Empacotada no JAR? | Finalidade |
| :--- | :--- | :--- | :--- | :--- |
| `io.papermc.paper:paper-api:1.20.4-R0.1-SNAPSHOT` | `compileOnly` + `testImplementation` | `blbx-platform-paper` | **Não** (verificado: 0 entradas `org/bukkit`, `io/papermc` ou `net/kyori`) | API Paper/Bukkit, Adventure nativo, `AsyncChatEvent` e interfaces de scheduler Folia (`GlobalRegionScheduler`, `EntityScheduler`, `AsyncScheduler`). |
| `org.mockito:mockito-core:5.25.0` | `testImplementation` | `blbx-platform-paper` | **Não** | Mocks determinísticos de `Server`, `Plugin`, `Player`, `Inventory`, `InventoryClickEvent` e schedulers Paper/Folia em testes unitários. |

**Dependências runtime de `blbx-core` (inalteradas):** apenas `dev.dejvokep:boosted-yaml:1.3.8` (verificado via `:blbx-core:dependencies --configuration runtimeClasspath`).

---

## 6. Decisões Arquiteturais

1. **Integridade total do `blbx-core`:** zero importações de Bukkit, Spigot, Paper, Purpur, Folia, Velocity, BungeeCord, PlaceholderAPI ou bStats no núcleo (verificado por busca estática e classpath).
2. **Nenhuma duplicação de lógica de negócio:** comandos (`PaperCommandExecutor`) e GUI (`PaperGuiManager`) operam exclusivamente sobre `BlbxCommandRouter`, `ControlPanelController` e `BlbxAdminService`.
3. **Metadados via `plugin.yml` apenas:** `paper-plugin.yml` não foi criado porque `plugin.yml` provê suporte nativo a declaração de comandos/aliases e permissões em Paper e Purpur `1.20.4+` sem exigir registro imperativo extra ou introduzir inconsistências entre carregadores; `folia-supported: true` foi omitido deliberadamente.
4. **Identificação robusta da GUI (`BlbxInventoryHolder`):** todos os inventários gerados pelo BLBX carregam um `InventoryHolder` imutável com `ownerUuid`, `sessionToken` e `MenuSection`, eliminando dependência frágil de comparação de título.
5. **Compatibilidade cross-version Paper 1.20.4–1.21.x:** evitado `Enchantment.DURABILITY` (renomeado para `UNBREAKING` na 1.20.5+/1.21+) no destaque de itens da GUI; utilizados apenas `Material` estáveis desde a 1.14 e formatação Adventure (`NamedTextColor` + `TextDecoration.BOLD`).
6. **Alinhamento seguro de idioma padrão (`pt-BR`):** novas instalações Paper geram `config.yml` com `language: pt-BR` e arquivos em `plugins/BetterLANBroadcasterX/lang/`, preservando leitura completa de configurações antigas (`language: en`, `language: br`, etc.).
7. **Status de jogadores lock-free:** `PaperServerStatusProvider` mantém `AtomicInteger` atualizado em `PlayerJoinEvent`/`PlayerQuitEvent` e cache de `maxPlayers`/`serverPort`, garantindo que a thread de broadcast UDP nunca chame APIs Bukkit fora da thread do servidor.

---

## 7. Configuração Java

| Escopo | Bytecode Alvo (`--release`) | Verificação `javap -v` | JDK de Compilação no Ambiente |
| :--- | :--- | :--- | :--- |
| `blbx-core` | Java 17 (`options.release.set(17)`) | `major version: 61` (confirmado) | Oracle JDK `25.0.3` |
| `blbx-platform-paper` | Java 17 (`options.release.set(17)`) | `major version: 61` (confirmado) | Oracle JDK `25.0.3` |
| `boosted-yaml:1.3.8` (relocado) | Java 8 | `major version: 52` | — |

- `paper-api:1.20.4-R0.1-SNAPSHOT` declara atributo Gradle `org.gradle.jvm.version = 17`, permitindo compilar o adaptador inteiro em bytecode Java 17 sem elevar o requisito de Java do projeto.
- Em servidores Paper/Purpur **1.20.5+ / 1.21+**, o servidor exige Java 21 em runtime, mas carrega bytecode Java 17 com total compatibilidade retroativa.

---

## 8. Compatibilidade Paper

- **API alvo:** `io.papermc.paper:paper-api:1.20.4-R0.1-SNAPSHOT` (`api-version: '1.20'`).
- **Faixa prevista:** Paper `1.20.4` até `1.21.x` (sem uso de encantamentos ou materiais renomeados).
- **Recursos utilizados:** Adventure nativo (`Component`, `MiniMessage`, `LegacyComponentSerializer`), `AsyncChatEvent`, `BukkitScheduler` (via `PaperServerScheduler`), `InventoryHolder` personalizado.
- **Status de homologação em servidor real:** **A executar** (não houve servidor Paper real em execução neste ambiente).

---

## 9. Compatibilidade Purpur

- **Detecção de runtime:** `RuntimeEnvironmentDetector` identifica `org.purpurmc.purpur.PurpurConfig` e classifica `ServerRuntimeFlavor.PURPUR` (refletido nos logs de inicialização e na seção `INFORMATION` da GUI).
- **Execução:** utiliza `PaperServerScheduler` e os mesmos contratos Paper/Adventure.
- **Status de homologação em servidor real:** **A executar**.

---

## 10. Estado Experimental do Folia

> **Status oficial:** `Experimental — not officially supported or production-certified.`

- **Detecção:** via marcador oficial `io.papermc.paper.threadedregions.RegionizedServer`.
- **Isolamento estrito (`FoliaExperimentalScheduler`):**
  - Nunca invoca `Server.getScheduler()` (`BukkitScheduler`), verificado por testes automatizados (`verify(server, never()).getScheduler()`).
  - Operações globais usam `Server.getGlobalRegionScheduler()`.
  - Operações de jogador/inventário/chat usam `player.getScheduler()` (`EntityScheduler`), verificando `player.isOnline()` e tratando aposentadoria da entidade com segurança.
  - Multicast UDP e persistência YAML rodam exclusivamente em worker daemon dedicado (`BLBX-Folia-Worker`), nunca em threads de região.
  - Se `GlobalRegionScheduler` ou `AsyncScheduler` não estiverem disponíveis, falha explicitamente com `IllegalStateException` sem fallback inseguro para `BukkitScheduler`.
- **Metadados:** `folia-supported: true` **não** foi adicionado ao `plugin.yml`. Por esse motivo, um servidor Folia só carregará este artefato se o operador realizar homologação controlada com `folia-supported` habilitado em build de teste dedicada ou quando a promoção oficial for autorizada.
- **Status de homologação em servidor real:** **A executar**.

---

## 11. Funcionalidades da GUI (54 Slots)

- Layout de 54 slots (6 linhas x 9 colunas) derivado diretamente de `MenuView` / `ControlPanelController`.
- **Todas as 8 seções integradas:**
  1. `MAIN_DASHBOARD` (estado do broadcaster, intervalo, interface, multicast, idioma, prévia do MOTD, diagnósticos e atalhos para todas as seções)
  2. `BROADCASTING` (iniciar/parar broadcast e status do ciclo de vida via `BlbxAdminService`)
  3. `GENERAL_SETTINGS` (estado inicial, intervalo, porta, debug, métricas)
  4. `NETWORK_SETTINGS` (modo automático/manual, interfaces detectadas, exclusões, endereço multicast, porta UDP, TTL — alterações críticas exigem confirmação explícita)
  5. `MOTD_SETTINGS` (prévia atual, edição via chat com `AsyncChatEvent`, validação antes da aplicação, comando `cancel`/`cancelar`, confirmação e salvamento)
  6. `LANGUAGE_SETTINGS` (seleção entre os 18 idiomas disponíveis)
  7. `DIAGNOSTICS` (interfaces detectadas, selecionadas, excluídas, estado do transporte/engine, última falha)
  8. `INFORMATION` (nome, versão, protocolo, licença e enriquecimento dinâmico com plataforma detectada, versão do servidor e versão Java)
- **Segurança de inventário:** bloqueio total de movimentação, shift-click, double-click, hotbar swap (`NUMBER_KEY`), `SWAP_OFFHAND`, `DROP`/`CONTROL_DROP`, drag e cliques no inventário inferior enquanto o menu estiver aberto, sem bloquear inventários comuns.
- **Sessões:** independentes por `UUID` com `sessionToken`, expiração automática (10 min de inatividade; 60 s para entrada de MOTD via chat), limpeza periódica, limpeza em `InventoryCloseEvent` e `PlayerQuitEvent`, bloqueio de acesso cruzado entre jogadores e revalidação de permissão `betterlanbroadcasterx.admin` em cada clique.

---

## 12. Testes Executados

Comando executado:

```powershell
.\gradlew.bat clean test build --warning-mode=all --no-daemon --no-build-cache
```

### Escopo coberto em `blbx-platform-paper` (4 classes, 29 testes)
- **`PaperPluginRuntimeTest` (8 testes):** inicialização com geração de `config.yml` (`language: pt-BR`) e `lang/*.yml`; leitura de configuração legada (`language: en`); encerramento idempotente com fechamento único do transporte; rollback em falha por comando ausente; rollback em YAML malformado preservando arquivo do usuário; rollback em falha de leitura do `ConfigStore`; erro de persistência em mutação administrativa sem corromper o runtime; seleção do scheduler Folia experimental sem invocar `BukkitScheduler`.
- **`PaperCommandExecutorTest` (7 testes):** `/blb`, `/blbx` e `/betterlanbroadcaster` sem argumentos exibindo ajuda; negação sem permissão; bloqueio de `/blb menu` para console; abertura de `/blb menu` para jogador autorizado; tab-completion para autorizados e lista vazia para não autorizados; subcomando inválido exibindo erro com orientação de ajuda; relato localizado de falha administrativa.
- **`PaperGuiManagerTest` (7 testes):** abertura de 54 slots e navegação por todas as 8 seções (incluindo enriquecimento de `INFORMATION`); bloqueio de todos os tipos de manipulação de inventário e drag preservando inventários comuns; sessões independentes por jogador, proteção contra clique por outro jogador, limpeza no `PlayerQuitEvent` e expiração por `Clock`; revogação de permissão no meio da sessão e limpeza no `InventoryCloseEvent`; confirmação obrigatória e cancelamento de mudança crítica de rede; validação/rejeição/cancelamento/salvamento de MOTD via `AsyncChatEvent`; troca de idioma pela seção `LANGUAGE_SETTINGS`.
- **`PaperSchedulerAndFoliaTest` (7 testes):** detecção de Paper, Purpur, Folia e Bukkit; seleção do `FoliaExperimentalScheduler` sem chamar `BukkitScheduler`; falha explícita sem fallback inseguro quando schedulers Folia são nulos; roteamento para `GlobalRegionScheduler` e `EntityScheduler` + cancelamento no `close()`; execução, isolamento de exceções, cancelamento e encerramento no `PaperServerScheduler`; contagem lock-free de jogadores no `PaperServerStatusProvider`; resolução de `{online}`/`{max}`, códigos `&` e MiniMessage no `PaperMotdPlaceholderResolver`.

### Escopo preservado em `blbx-core` (12 classes, 105 testes)
- Todos os testes das Fases 1, 2A e 2B continuaram passando integralmente sem modificações ou remoções.

---

## 13. Resultados dos Testes e Artefatos

| Módulo | Arquivos de Teste | Executados | Aprovados | Falhas | Erros | Ignorados |
| :--- | :---: | :---: | :---: | :---: | :---: | :---: |
| `:blbx-core` | 12 | 105 | **105** | 0 | 0 | 0 |
| `:blbx-platform-paper` | 4 | 29 | **29** | 0 | 0 | 0 |
| **Total** | **16** | **134** | **134** | **0** | **0** | **0** |

- **Warnings de compilação (`-Xlint:all`):** 0.
- **Warnings de Gradle (`--warning-mode=all`):** 0.
- **Aviso da JVM durante execução dos testes Mockito em JDK 25:** `Java HotSpot(TM) 64-Bit Server VM warning: Sharing is only supported for boot loader classes because bootstrap classpath has been appended` (aviso padrão do CDS da JVM quando o agente ByteBuddy do Mockito anexa em tempo de teste; não ocorre em produção nem indica erro de código).

### Inspeção do Shadow JAR
- **Artefato distribuível:** `blbx-platform-paper/build/libs/BetterLANBroadcasterX-Paper-0.1.0-SNAPSHOT.jar` — **698.087 bytes (681,73 KB)**.
- **Artefato thin:** `blbx-platform-paper/build/libs/BetterLANBroadcasterX-Paper-0.1.0-SNAPSHOT-thin.jar` — **50.025 bytes (48,85 KB)**.
- **Artefato core:** `blbx-core/build/libs/blbx-core-0.1.0-SNAPSHOT.jar` — **188.815 bytes (184,39 KB)**.
- **Conteúdo verificado no Shadow JAR:** 482 entradas totais (`23` classes Paper, `68` classes Core, `292` classes BoostedYAML relocadas em `com/betterlanbroadcasterx/libs/boostedyaml/`, `18` catálogos em `languages/*.yml`, `plugin.yml` com `version: '0.1.0-SNAPSHOT'` e sem `folia-supported: true`, `paper-default-config.yml`, `config.yml`, `LICENSE`).
- **Verificações negativas:** `0` entradas `dev/dejvokep/`, `0` entradas `org/bukkit/`, `io/papermc/`, `net/kyori/` ou `org/spigotmc/`, `0` entradas `META-INF/*.SF|DSA|RSA` ou `META-INF/maven/`.

---

## 14. Testes Pendentes (Matriz de Validação em Servidor Real)

| Ambiente | Resultado | Observação |
| :--- | :---: | :--- |
| **Paper** (`1.20.4` / `1.21.x`) | **A executar** | Não há servidor Paper rodando neste ambiente; homologação real necessária antes de produção. |
| **Purpur** (`1.20.4` / `1.21.x`) | **A executar** | Detecção de `PurpurConfig` verificada por teste unitário; execução real pendente. |
| **Folia experimental** | **A executar** | `folia-supported: true` omitido deliberadamente; homologação controlada separada pendente. |
| **Multicast em rede real (LAN)** | **A executar** | Codec e motor validados por testes unitários; recebimento físico por cliente Minecraft na tela Multiplayer em outra máquina na mesma LAN ainda precisa ser validado. |

---

## 15. Problemas Conhecidos

1. **Aviso CDS da JVM nos testes com Mockito no JDK 25:** o agente dinâmico do Mockito gera 1 linha de aviso `Sharing is only supported for boot loader classes...` ao executar `:blbx-platform-paper:test` em JDK 25 (impacto zero no plugin compilado).
2. **Sufixo de cancelamento do prompt de MOTD em inglês:** `PaperGuiManager` acrescenta `" (type 'cancel' to abort)"` ao prompt localizado `menu.motd.edit_prompt` (aceitando tanto `cancel` quanto `cancelar` no chat). Pode ser movido para uma chave dedicada nos 18 arquivos de idioma em revisão futura.
3. **Recarga de `PaperServerStatusProvider`:** a contagem de jogadores online usa `PlayerJoinEvent`/`PlayerQuitEvent` sem chamadas Bukkit off-thread; em reloads artificiais via gerenciadores de plugin de terceiros (PlugMan), a contagem inicial só é sincronizada no `startup()`.
4. **Carregamento no Folia sem `folia-supported: true`:** conforme exigido pela regra de não declarar suporte oficial, servidores Folia recusarão carregar o JAR padrão até que uma homologação controlada habilite `folia-supported: true` em build de teste específica.

---

## 16. Limitações

- Este plugin **não deve ser considerado pronto para produção** enquanto os 4 itens da matriz de homologação em servidor real e rede LAN física permanecerem em estado `A executar`.
- A edição de MOTD na GUI utiliza chat input (`AsyncChatEvent`) com timeout de 60 segundos e cancelamento explícito; não implementa Anvil GUI para evitar dependências NMS/externas ou fragilidade entre versões.
- Não inclui nesta fase adaptadores Velocity, Spigot independente ou BungeeCord, nem integrações com PlaceholderAPI ou bStats.

---

## 17. Instruções Reproduzíveis para Homologação

### A. Homologação em Paper e Purpur (`1.20.4` ou `1.21.x`)
1. Copie `blbx-platform-paper/build/libs/BetterLANBroadcasterX-Paper-0.1.0-SNAPSHOT.jar` para `plugins/` de um servidor Paper (e repita separadamente em Purpur).
2. Inicie o servidor e verifique nos logs:
   - Ausência de exceções ou avisos de classloader.
   - Criação de `plugins/BetterLANBroadcasterX/config.yml` (com `language: pt-BR`) e `plugins/BetterLANBroadcasterX/lang/*.yml`.
   - Linha de inicialização confirmando plataforma (`Paper` ou `Purpur`) e idioma ativo.
3. No console do servidor, execute:
   - `/blb` (deve exibir ajuda).
   - `/blb info`, `/blb status`, `/blb interfaces`, `/blb reload`.
   - `/blb menu` (deve ser bloqueado no console com mensagem localizada).
4. Com um jogador **sem** `betterlanbroadcasterx.admin`:
   - Teste `/blb status`, `/blb menu` e tab-completion (deve negar execução e não sugerir subcomandos).
5. Com um jogador **com** `betterlanbroadcasterx.admin` (OP):
   - Execute `/blb`, `/blbx` e `/betterlanbroadcaster` com tab-completion.
   - Execute `/blb menu` e navegue pelas 8 seções do painel de 54 slots.
   - Tente mover itens com clique esquerdo/direito, shift-click, double-click, teclas `1-9`, tecla `F` (offhand), tecla `Q` (drop) e arraste (drag); nenhum item deve sair ou entrar no menu, e seu inventário normal deve continuar funcional após fechar o menu.
   - Em **Network Settings**, altere a interface e verifique o fluxo *stage → confirmação obrigatória → cancelamento* e *stage → confirmação → salvamento*.
   - Em **MOTD Settings**, teste entrada inválida (`[MOTD][/MOTD]`), cancelamento (`cancel`) e novo MOTD válido com `{online}/{max}` e MiniMessage/cores `&`.
   - Em **Language Settings**, alterne para `en-US` e volte para `pt-BR`, confirmando atualização imediata das mensagens.
   - Execute `/blb start`, aguarde 3 segundos e execute `/blb stop`, verificando `broadcast-enabled` persistido em `config.yml`.
6. Execute `/stop` no servidor e confirme desligamento limpo sem exceções ou threads `BLBX-Paper-Worker` travando o processo.

### B. Homologação de Multicast em Rede Real (LAN)
1. Com o servidor Paper rodando na máquina A e `/blb start` ativo (`broadcast-enabled: true`, `224.0.2.60:4445`, `ttl: 1`), garanta que o firewall local permita tráfego UDP multicast de saída na porta `4445` (e TCP na porta do servidor, padrão `25565`).
2. Em uma segunda máquina na mesma sub-rede LAN (ou cliente local na mesma rede), abra o Minecraft Java Edition → **Multiplayer** → aguarde até 3 segundos na seção *Scanning for games on your local network*.
3. Confirme que o servidor aparece automaticamente com o MOTD renderizado corretamente e que a conexão funciona pela entrada descoberta na LAN.
4. Execute `/blb stop` e confirme que a entrada deixa de ser anunciada após o timeout do cliente.

### C. Homologação Separada em Folia Experimental
1. **Não misture resultados com Paper/Purpur.**
2. Para teste controlado em ambiente Folia isolado, gere uma cópia de homologação adicionando temporariamente `folia-supported: true` ao `plugin.yml` de teste (sem alterar a versão oficial até aprovação).
3. Verifique nos logs:
   - Aviso explícito de ativação do scheduler experimental (`Folia environment detected. Activating experimental Folia scheduler...`).
   - Ausência total de `UnsupportedOperationException` de `BukkitScheduler`.
4. Teste `/blb start`, `/blb status`, `/blb menu`, navegação na GUI, edição de MOTD via chat e `/stop` sob carga leve, confirmando ausência de violações de thread de região/entidade.

---

## Post-Audit Corrections

Após a auditoria técnica da entrega inicial da Fase 3A, três itens de hardening (`A-01`, `A-02` e `A-03`) foram investigados, corrigidos e validados antes do início da Fase 3B (Velocity).

### A-01 — Acesso ao jogador durante `AsyncChatEvent` (Prioridade: Alta)
- **Problema original:** `PaperGuiManager.onAsyncChat(AsyncChatEvent)` invocava `player.hasPermission(...)` e repassava `player::hasPermission` diretamente para `ControlPanelController.submitTextInput(...)` / `render(...)` a partir da thread assíncrona de chat, violando o modelo de threading do Paper e do Folia (`EntityScheduler`).
- **Causa:** A validação de permissão e o consumo do estado de entrada de texto ocorriam diretamente no handler assíncrono, além de `textInputDeadline` não possuir claim atômico contra duas mensagens simultâneas.
- **Correção aplicada:**
  - `PaperGuiSessionManager`: `textInputDeadline` convertido para `AtomicReference<Instant>` com método atômico `claimAwaitingTextInput(UUID)` via `compareAndSet`, impedindo duplicidade de submissões.
  - `PaperGuiManager`: `onAsyncChat` executa apenas leitura thread-safe de `UUID`, claim atômico do token da sessão, cancelamento do evento e extração do texto imutável da Adventure `Component`; em seguida, despacha `processClaimedChatInputOnPlayerThread(...)` via `scheduler.runForPlayer(player, ...)`, onde a permissão, validade/expiração da sessão e a chamada ao `ControlPanelController` (usando snapshot imutável `VERIFIED_ADMIN_SUBJECT`) ocorrem no contexto correto da thread principal (Paper) ou `EntityScheduler` (Folia).
- **Testes adicionados (`PaperGuiManagerTest`):**
  - `asyncChatDefersPermissionCheckAndProcessingToPlayerSchedulerAndPreventsDuplicates`
  - `asyncChatAbortsCleanlyWhenSessionExpiresOrPermissionRevokedBeforePlayerThreadRuns`
- **Resultado:** Aprovado (0 chamadas a `player.hasPermission(...)` na thread assíncrona; duplicidade bloqueada; expiração e revogação validadas na thread do jogador).

### A-02 — Corrida no rastreamento de tarefas do `FoliaExperimentalScheduler` (Prioridade: Média)
- **Problema original:** O padrão `ScheduledTask[] holder = new ScheduledTask[1]` em `FoliaExperimentalScheduler` (e padrão equivalente `BukkitTask[]` em `PaperServerScheduler`) permitia que uma tarefa executada imediatamente ou concluída concorrentemente antes de `holder[0] = scheduled; trackedFoliaTasks.add(scheduled);` nunca fosse removida do conjunto rastreado, ou escapasse de um `close()` concorrente.
- **Causa:** Registro da tarefa no `Set` após a chamada ao scheduler da plataforma em vez de antes da submissão.
- **Correção aplicada:** Introduzidos slots de ciclo de vida atômico (`TrackedFoliaTask` em `FoliaExperimentalScheduler` e `TrackedSyncTask` em `PaperServerScheduler`) registrados **antes** da submissão ao scheduler, com linearização contra `closed`, limpeza garantida em `complete()` (incluindo exceções e `retired`), cancelamento imediato em `attach()` caso `close()` ocorra durante o registro e cancelamento estritamente idempotente (`cancelInvoked`).
- **Testes adicionados (`PaperSchedulerAndFoliaTest`):**
  - `foliaTaskTrackingHandlesImmediateAndDelayedCompletionAndExceptionsWithoutLeaks`
  - `foliaTaskTrackingCancelsTaskWhenCloseRacesWithRegistrationAndCompletingMidRegistration` (sem `Thread.sleep()`, usando `CountDownLatch`)
- **Resultado:** Aprovado (`trackedFoliaTaskCount() == 0` em execução imediata, atrasada, exceção, entidade aposentada, conclusão concorrente durante registro e `close()` simultâneo com cancelamento idempotente).

### A-03 — Build experimental Folia dedicado e reproduzível (Prioridade: Média)
- **Problema original:** Não havia tarefa Gradle dedicada para produzir o artefato separado de homologação experimental Folia sem tocar no `plugin.yml` oficial Paper/Purpur.
- **Causa:** `blbx-platform-paper/build.gradle.kts` gerava apenas o Shadow JAR oficial Paper/Purpur.
- **Correção aplicada:**
  - Adicionada task tipada compatível com Configuration Cache `generateFoliaExperimentalPluginYml` (`GenerateFoliaExperimentalPluginYmlTask`), que gera um `plugin.yml` separado com `folia-supported: true` e descrição explicitamente marcada como *Experimental — not officially supported or production-certified*.
  - Adicionada task `shadowJarFoliaExperimental` gerando `BetterLANBroadcasterX-Paper-Folia-Experimental-0.1.0-SNAPSHOT.jar` com as mesmas classes, recursos e relocação do BoostedYAML (`com.betterlanbroadcasterx.libs.boostedyaml`), preservando integralmente o JAR oficial `BetterLANBroadcasterX-Paper-0.1.0-SNAPSHOT.jar` **sem** `folia-supported: true`.
  - Adicionada task automatizada `verifyPaperArtifacts` vinculada ao `check`, validando existência dos dois JARs, ausência/presença exata de `folia-supported: true`, equivalência estrutural de entradas, ausência de duplicatas, relocação de BoostedYAML e ausência de APIs do servidor sombreadas.
- **Resultado:** Aprovado (`:blbx-platform-paper:verifyPaperArtifacts` executado e aprovado no build completo, com Configuration Cache armazenado sem erros).

### Validação pós-correções
- Comando: `.\gradlew.bat clean test build --warning-mode=all --no-daemon --no-build-cache`
- Testes: `blbx-core` (`105/105`) + `blbx-platform-paper` (`33/33`) = **138 testes aprovados, 0 falhas, 0 erros, 0 warnings de compilação/Gradle**.

