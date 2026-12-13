# BetterLANBroadcasterX (BLBX) — Relatório de Auditoria Técnica e Avaliação Arquitetural (Fase 0)

> **Escopo:** Auditoria exclusivamente analítica (somente leitura) dos projetos históricos e da referência atual do ecossistema BetterLANBroadcaster, antes de qualquer implementação do **BetterLANBroadcasterX (BLBX)**.
> **Restrições observadas:** Nenhuma modificação foi feita em `BLB Archive\` nem em `BLB-Velocity-Reference\`. Nenhum código Java, arquivo de build ou dependência foi criado/baixado. Nenhum resultado de teste em runtime foi inventado.

---

## 1. Resumo Executivo

A auditoria baseada em evidências do workspace `E:\VSCode\Plugins` revelou fatos críticos que contradizem nomes de diretórios, tags Git e afirmações de documentação, além de estabelecer uma base técnica sólida para o desenho do **BetterLANBroadcasterX (BLBX)**:

1. **A tentativa multiplataforma anterior (`BLB Archive\BetterLANBroadcaster-2.0.0-multiplatform-source`) não possui código-fonte algum.** O diretório contém **zero arquivos** — apenas uma árvore vazia de subpastas `target/` (`core` e `sponge5`..`sponge14`). Não há arquitetura reutilizável ali; o BLBX precisa nascer de um desenho multiplataforma próprio.
2. **O núcleo de rede mais maduro está em `BLB-Velocity-Reference` (`MulticastBroadcaster.java`, v1.1.1)**, mas o repositório de referência contém **regressões de empacotamento e higiene de release**:
   - O `pom.xml` publicado no commit `18fc840` (`release: BLB 1.1.1`) é **byte-a-byte idêntico** ao `pom.xml` antigo da versão `1.1` (SHA-256 `DA5D2FD3...`), esquecendo de incorporar as correções de shading que existiam em `BLB Archive\BetterLANBroadcaster-1.1.1\pom.xml`. Com isso, a referência empacota `adventure-text-minimessage` e `configurate-yaml` sem relocação.
   - O arquivo `BetterLANBroadcaster-main.zip` (406.720 bytes), commitado no repositório de referência, é na verdade um arquivo **7z (LZMA2)** renomeado para `.zip` contendo um backup completo com `.git/` e `target/`.
   - A tag Git `v1.1.1` aponta para o commit `5075eab` (`release: v1.0.3`), e não para `18fc840` (`release: BLB 1.1.1`).
3. **O BLB original (`BetterLANBroadcaster-original`, v1.2.2) possui suporte a Folia tecnicamente inseguro**, apesar de declarar `folia-supported: true` em `plugin.yml`. Sua thread de broadcast chama `PlaceholderAPI.setPlaceholders(player, text)` fora da thread principal/de região, viola o modelo de concorrência do Folia, cria e fecha um `DatagramSocket` novo a cada ciclo e não possui sincronização nos campos mutáveis.
4. **Há divergências funcionais relevantes entre o BLB original e a referência Velocity** que precisam ser harmonizadas no BLBX: persistência de `broadcast-enabled` nos comandos `/blb start`/`stop` (presente no original, perdida na Velocity), arquivos de idioma editáveis em disco (presentes no original, apenas classpath na Velocity), e integração opcional com `PlaceholderAPI` (apenas no original).
5. **Licenciamento:** Tanto o BLB original (`myxxr`) quanto a referência Velocity (`GabiFurBR`) estão sob **GNU GPL v3.0**. Qualquer reaproveitamento de código implica manter compatibilidade com GPLv3 e preservar os créditos originais.

---

## 2. Inventário do Workspace e Fontes

Workspace raiz: `E:\VSCode\Plugins` (excluindo diretórios gerados `target/`, `build/`, `.gradle/`, `.idea/`, `.git/` da contagem de fontes, registrando sua presença apenas quando relevante para diagnóstico).

### 2.1 Visão geral dos diretórios relevantes

| Diretório | Papel real verificado | Possui `.git`? | Arquivos de fonte Java | Recursos / Config / i18n | Observações críticas |
| :--- | :--- | :---: | :---: | :---: | :--- |
| `BetterLANBroadcasterX\` | Diretório do novo projeto BLBX | Não | 0 | 0 | Vazio antes da criação deste `AUDIT_REPORT.md`. |
| `BLB-Velocity-Reference\` | Repositório de referência atual (Velocity v1.1.1) | Sim | 5 (`.java`) | `config.yml`, 18 `messages_*.yml` | Contém `BetterLANBroadcaster-main.zip` (7z de 406 KB) rastreado no Git; `pom.xml` desatualizado (`1.1`). |
| `BLB Archive\BetterLANBroadcaster-main\` | Cópia local do repo Velocity no commit `18fc840` | Sim | 5 (`.java`) | `config.yml`, 18 `messages_*.yml` | Fontes idênticas à referência; difere apenas por CRLF/LF em 3 metadados e por possuir remote `upstream` + branches extras. |
| `BLB Archive\BetterLANBroadcaster-main - Copy\` | Snapshot Velocity `v1.0.3` (`5075eab`) + WIP local `v1.1` | Sim | 5 (`.java`) | `config.yml`, 8 `messages_*.yml` | Possui modificações não commitadas em `pom.xml` e `BetterLANBroadcaster.java` (adição inicial do bStats 3.2.1). |
| `BLB Archive\BetterLANBroadcaster-1.1.1\` | Pacote da auditoria/revisão `1.1.1` (sem `src/`) | Não | 0 (apenas `.class` em `target/`) | Apenas em `target/classes/` | Contém `pom.xml` corrigido (`1.1.1`), JAR compilado em `target/` e docs em `ignored/` (`AUDIT_REPORT.md`, `CHANGELOG.md`, `REVISED_CODE.md`, `TEST_PLAN.md`). |
| `BLB Archive\BetterLANBroadcaster-original\` | Código-fonte do BLB original (Spigot/Bukkit `v1.2.2`, `myxxr`) | Não | 4 (`.java`) | `config.yml`, `plugin.yml`, 2 `messages_*.yml` | Pacote `com.lanmulticast`; inclui `mvnw.cmd` e 3 workflows GitHub Actions. |
| `BLB Archive\BetterLANBroadcaster-2.0.0-multiplatform-source\` | Tentativa multiplataforma anterior | Não | **0** | **0** | **ZERO arquivos no diretório inteiro**; apenas pastas vazias `core/target/...` e `sponge/sponge5..sponge14/target/...`. |
| `BLB Archive\BetterLANBroadcaster-velocity-backup\` | Backup vazio de build Velocity | Não | **0** | **0** | **ZERO arquivos**; apenas diretórios vazios `target/classes`, `target/generated-sources`, etc. |
| `BLB Archive\BetterLANBroadcaster\` | Stub de pasta de dados de runtime | Não | **0** | 3 arquivos **0 bytes** | `config.yml` (0 B), `lang/messages_en.yml` (0 B), `lang/messages_zh.yml` (0 B). |

### 2.2 Inventário de código-fonte verificado

**`BLB-Velocity-Reference\src\main\`** (pacote `com.betterlanbroadcaster`):
- `java/com/betterlanbroadcaster/BetterLANBroadcaster.java` (343 linhas, 11.391 B)
- `java/com/betterlanbroadcaster/MulticastBroadcaster.java` (797 linhas, 28.392 B)
- `java/com/betterlanbroadcaster/CommandHandler.java` (431 linhas, 15.067 B)
- `java/com/betterlanbroadcaster/Config.java` (456 linhas, 16.449 B)
- `java/com/betterlanbroadcaster/Language.java` (190 linhas, 6.381 B)
- `resources/config.yml` (49 linhas)
- `resources/lang/messages_{br,cs,de,en,es,fr,id,it,ja,ko,nl,pl,ru,sv,tr,uk,vi,zh}.yml` (18 arquivos, exatamente 76 linhas e 64 chaves cada)
- Build/CI: `pom.xml`, `.github/workflows/build.yml`, `.mvn/wrapper/maven-wrapper.{jar,properties}` (sem scripts `mvnw`/`mvnw.cmd`), `LICENSE` (GPLv3), `README.md`.

**`BLB Archive\BetterLANBroadcaster-original\src\main\`** (pacote `com.lanmulticast`):
- `java/com/lanmulticast/BetterLANBroadcaster.java` (145 linhas, 5.016 B)
- `java/com/lanmulticast/MulticastBroadcaster.java` (222 linhas, 6.640 B)
- `java/com/lanmulticast/CommandHandler.java` (276 linhas, 11.095 B)
- `java/com/lanmulticast/LanguageManager.java` (99 linhas, 3.357 B)
- `resources/config.yml` (24 linhas), `resources/plugin.yml` (20 linhas), `resources/lang/messages_{en,zh}.yml` (2 arquivos, 52 linhas em `en`).
- Build/CI: `pom.xml`, `mvnw.cmd`, `.mvn/wrapper/*`, `.github/workflows/{build,maven,maven-publish}.yml`, `LICENSE` (GPLv3), `README.md`.

### 2.3 Ambiente de toolchain local verificado (somente leitura)
- **JDK instalado:** Oracle JDK `25.0.3` (`C:\Program Files\Java\jdk-25.0.3`). Nenhum JDK 17 ou 21 instalado separadamente foi encontrado nos caminhos padrão do Windows.
- **Maven instalado:** Apache Maven `3.9.16` (`C:\Program Files\Apache\Maven`).
- **Gradle instalado:** Não encontrado no `PATH` (Gradle Wrapper seria necessário caso Gradle seja escolhido).
- **Testes automatizados existentes:** **0 arquivos de teste (`src/test/`)** em todos os projetos auditados.

---

## 3. Histórico de Versões e Repositórios

O histórico Git de `BLB-Velocity-Reference` revela que o port para Velocity foi construído **diretamente sobre o histórico de commits do repositório upstream Bukkit** (`https://github.com/myxxr/BetterLANBroadcaster.git`), mantendo a genealogia Git contínua:

### 3.1 Linha do tempo verificada via `git log`

| Fase | Commits chave | Data | Autor | Evolução verificada |
| :--- | :--- | :---: | :--- | :--- |
| **Upstream Bukkit 1.0.0–1.2.2** | `504e158` → `9145306` | 2026-06-30 a 2026-07-23 | `Immyxxr` / `myxxr` | Criação do BLB Bukkit (`1.0.0`), GPLv3, `{online}/{max}` (`1.1.0`), MiniMessage + PlaceholderAPI + `folia-supported: true` (`1.2.0`), persistência de `broadcast-enabled` em start/stop (`1.2.2`, commit `22d888d`). |
| **Port Velocity 1.0.0–1.0.3** | `45fed86` → `5075eab` | 2026-09-03 a 2026-09-05 | `GabiFur_BR` | Port completo para Velocity 3.4.0 / Java 21, troca para pacote `com.betterlanbroadcaster`, Configurate YAML, `DatagramChannel` multi-interface, expansão para 8 idiomas (`en, br, zh, es, de, fr, ja, ru`). |
| **WIP local v1.1** | Working tree de `BetterLANBroadcaster-main - Copy` | 2026-10-02 | Local (não commitado) | Adição de `bstats-velocity:3.2.1` (ID `34465`) e `maven-shade-plugin:3.6.1`, versão `1.1`. Empacotado acidentalmente como `BetterLANBroadcaster-main.zip` (formato 7z). |
| **Auditoria & Revisão 1.1.1** | `BLB Archive\BetterLANBroadcaster-1.1.1\` | 2026-10-02 | Revisão técnica | Refatoração profunda de concorrência, cache de payload, exclusão de interfaces, sanitização/truncamento UTF-8, correção do `pom.xml` e compilação de `BetterLANBroadcaster-1.1.1.jar`. |
| **Release Velocity 1.1.1** | `4f92b09`, `18fc840` | 2026-10-03 | `GabiFur_BR` | Integração das 5 classes Java `1.1.1`, novo `config.yml`, expansão para **18 idiomas** e novo `README.md`. **Porém**, o `pom.xml` da revisão `1.1.1` não foi copiado e o arquivo `BetterLANBroadcaster-main.zip` foi commitado por acidente. |

### 3.2 Anomalias de versionamento e tags Git identificadas

- **Arquivo / Origem:** `BLB-Velocity-Reference\.git` (tags e commit `18fc840`)
- **O que existe de fato:**
  - `1.0.0`, `1.1.0` e `v1.1.0` apontam todas para o mesmo commit `490e165` (Bukkit 1.1.0).
  - `v1.0.0` aponta para `73b3346` (commit de licença GPLv3).
  - `v1.0.3` aponta para `7e489ee` (um commit antes de `5075eab release: v1.0.3`).
  - **`v1.1.1` aponta para `5075eab` (`release: v1.0.3`), deixando `18fc840` (`release: BLB 1.1.1`) sem tag.**
  - `BetterLANBroadcaster-main` possui branches extras (`backup-main` em `a136bac` e `origin/gabifurbr-velocity-compatibility` em `1b6313d` com `VELOCITY_COMPATIBILITY.md`) e remote `upstream`.
- **Por que importa:** O workflow `.github/workflows/build.yml` gera GitHub Releases a partir de tags `v*`; uma tag `v1.1.1` apontando para `v1.0.3` faz o CI publicar o código errado sob o rótulo `v1.1.1`.
- **Recomendação:** O BLBX deve iniciar um **repositório Git completamente independente**, com convenção única de tags SemVer (`v0.1.0`, `v1.0.0`) e proteção contra commit de binários/arquivos compactados no `.gitignore`.
- **Confiança:** `HIGH`

---

## 4. Auditoria da Referência Velocity (`BLB-Velocity-Reference`)

Abaixo estão os achados verificados linha a linha nas 5 classes Java, `pom.xml`, `config.yml`, `README.md` e nos 18 arquivos `messages_*.yml`.

### 4.1 Divergência de versão e defeitos críticos de shading no `pom.xml`
- **Fonte:** `BLB-Velocity-Reference\pom.xml` (linhas 9–11, 44–55, 90–115) vs `BetterLANBroadcaster.java` (linha 29)
- **O que o código faz:** `pom.xml` declara `<groupId>com.myxxr</groupId>`, `<version>1.1</version>`, `adventure-text-minimessage:4.26.1` e `configurate-yaml:4.2.0` com escopo `compile` (padrão), e o `maven-shade-plugin` reloca **apenas** `org.bstats`. Não exclui assinaturas `META-INF/*.SF|DSA|RSA` nem configura `ServicesResourceTransformer`. Enquanto isso, `BetterLANBroadcaster.VERSION` é `"1.1.1"`.
- **Por que importa:**
  1. Velocity 3.4.0 já fornece `adventure-text-minimessage` no classpath; embutir uma cópia não relocada no fat JAR gera risco de `LinkageError` / conflito de versão com o proxy e outros plugins.
  2. Embutir `org.spongepowered.configurate` sem relocação colide com outros plugins Velocity que usam Configurate.
  3. Mesmo no `pom.xml` corrigido de `BLB Archive\BetterLANBroadcaster-1.1.1\pom.xml`, a inspeção do JAR compilado (`BetterLANBroadcaster-1.1.1.jar`) provou vazamento sem relocação de `io.leangen.geantyref`, `net.kyori.option`, anotações de compilação (`org.checkerframework`, `com.google.errorprone`, `org.jetbrains.annotations`, `org.jspecify`) e entradas Multi-Release em `META-INF/versions/9/org/spongepowered/configurate/...`.
- **Recomendação:** No BLBX, usar um novo `groupId` próprio, marcar todas as APIs fornecidas pela plataforma (incluindo Adventure no Velocity e Paper) como `compileOnly`/`provided`, relocar **todas** as dependências embutidas e suas transitivas (ou preferir YAML mais leve / gerenciado por plataforma) e filtrar anotações/assinaturas no JAR final.
- **Confiança:** `HIGH`

### 4.2 Incompatibilidade entre `README.md` (`broadcast-port: auto`) e `Config.java`
- **Fonte:** `BLB-Velocity-Reference\README.md` (linha 158) vs `Config.java#validateAndApplyDefaults` (linhas 175–180) e `Config.java#readSettings` (linha 218)
- **O que o código faz:** `Config.java` lê `broadcast-port` exclusivamente via `node.get(Integer.class)`. Se o administrador configurar `broadcast-port: auto` (exatamente como exemplificado no `README.md`), `readInt` captura `SerializationException`, registra warning no console (`broadcast-port is invalid or out of range. Using 0 (auto).`) e reescreve o arquivo com `0`. Além disso, o `README.md` exemplifica `broadcast-enabled: true`, enquanto `config.yml` e `Config.java` usam padrão `false`.
- **Por que importa:** Gera alertas enganosos e sobrescrita inesperada de configuração válida documentada pelo próprio projeto.
- **Recomendação:** Aceitar tanto `0` quanto a string `"auto"` (case-insensitive) na leitura de `broadcast-port`, mantendo compatibilidade retroativa com configurações existentes.
- **Confiança:** `HIGH`

### 4.3 Regressão: `/blb start` e `/blb stop` não persistem `broadcast-enabled`
- **Fonte:** `CommandHandler.java#handleStart` (linhas 62–80), `#handleStop` (linhas 82–100) e `Config.java#setBroadcastEnabled` (linhas 343–345)
- **O que o código faz:** `handleStart` e `handleStop` apenas iniciam/param o broadcaster em memória, sem atualizar `broadcast-enabled` no `config.yml`. O método `Config.setBroadcastEnabled(boolean)` existe na classe `Config`, mas é código morto (nunca chamado).
- **Por que importa:** Ao reiniciar o proxy após o administrador executar `/blb start` (ou `/blb stop`), o plugin volta ao estado anterior do arquivo, quebrando a expectativa estabelecida desde o BLB original v1.2.2 (`22d888d`).
- **Recomendação:** Definir explicitamente com o proprietário (Seção 17) se `/blb start` e `/blb stop` devem persistir `broadcast-enabled` em disco (comportamento do original v1.2.2) ou se devem ser efêmeros (com opção explícita). O mais esperado por administradores de servidores Minecraft é persistir o estado.
- **Confiança:** `HIGH`

### 4.4 Strings de sintaxe hardcoded em português dentro de `CommandHandler.java`
- **Fonte:** `CommandHandler.java` (linhas 145, 212, 257)
- **O que o código faz:** Envia sintaxes literais em português — `"/blb setmotd <texto>"`, `"/blb setport <porta|auto>"`, `"/blb setinterface <nome|ip|auto>"` — independentemente do idioma configurado.
- **Por que importa:** Quebra a experiência multilíngue em todos os outros 17 idiomas suportados.
- **Recomendação:** Mover todos os usos/sintaxes para chaves i18n (ou padronizar argumentos localizados via sistema de mensagens).
- **Confiança:** `HIGH`

### 4.5 Impossibilidade de definir Display Name com espaços via `/blb setinterface`
- **Fonte:** `CommandHandler.java#handleSetInterface` (linhas 255–265) vs `MulticastBroadcaster.java#findConfiguredInterface` (linhas 410–431)
- **O que o código faz:** `MulticastBroadcaster` suporta selecionar interfaces pelo `displayName` (no Windows, quase sempre contém espaços, ex.: `"Realtek PCIe GbE Family Controller"` ou `"Radmin VPN"`). Porém `handleSetInterface` exige `if (args.length != 2)`, rejeitando qualquer nome com espaço.
- **Por que importa:** Impede o uso prático da seleção manual por `displayName` via comando no Windows.
- **Recomendação:** Juntar `args[1..n]` com `String.join(" ", ...)` (similar ao `handleSetMotd`), permitindo nomes de interface com espaços.
- **Confiança:** `HIGH`

### 4.6 Logs de debug invisíveis por padrão devido ao uso misto de `logger.debug()` e `logger.info()`
- **Fonte:** `MulticastBroadcaster.java#maybeLogDebugSummary` (linha 671) vs `#logDebug` (linhas 709–713) e `BetterLANBroadcaster.java` (linhas 117, 265, 313)
- **O que o código faz:** `maybeLogDebugSummary` registra no nível `INFO` com prefixo `[DEBUG]`, enquanto `logDebug` (usado para listar interfaces ativas e excluídas na inicialização) chama `plugin.getLogger().debug(...)`.
- **Por que importa:** Na configuração padrão do Log4j2 do Velocity (e JUL/Paper), logs em nível `DEBUG` são descartados antes de chegar ao console. Assim, ativar `debug: true` no plugin **não exibe quais interfaces foram selecionadas ou ignoradas**, frustrando o diagnóstico de rede.
- **Recomendação:** No BLBX, quando `config.debug == true`, emitir mensagens diagnósticas via `INFO` com prefixo padronizado `[DEBUG]` (respeitando rate-limit), reservando `logger.debug` apenas para rastreamento interno opcional.
- **Confiança:** `HIGH`

### 4.7 Duplicação de whitelist de idiomas, chaves não usadas e ausência de customização em disco
- **Fonte:** `Config.java` (linhas 34–36), `Language.java` (linhas 18–20, 59–79, 115–125) e `CommandHandler.java#handleHelp` (linhas 342–355)
- **O que o código faz:**
  1. Os 18 códigos de idioma estão duplicados em dois `Set.of(...)` distintos (`Config` e `Language`).
  2. `Language` lê arquivos exclusivamente de dentro do JAR (`getResourceAsStream("/lang/messages_...")`), sem permitir override em `<dataDirectory>/lang/`.
  3. `Language.format(path, args)` faz `.replace("{0}", ...)` sequencial: se `args[0]` (ex.: um MOTD) contiver literalmente `"{1}"`, o segundo argumento corromperá o primeiro.
  4. Quatro chaves presentes nos 18 arquivos YAML (`plugin.stopping`, `help.help`, `error.reload-failed`, `error.configuration-error`) não são usadas pelo Java (incluindo `help.help`, omitida em `handleHelp`).
  5. Os 18 arquivos possuem consistência estrutural verificada (64 chaves idênticas em todos os 18 arquivos).
- **Por que importa:** Impede traduções customizadas pelo usuário, duplica manutenção e cria bug sutil de substituição de placeholders posicionais.
- **Recomendação:** Centralizar catálogo de idiomas em uma única fonte no `core`, suportar overrides externos em `<dataDir>/lang/` com fallback por chave para o recurso embutido e depois para `en`, e usar substituição de single-pass (regex/parser) em vez de `.replace()` encadeado.
- **Confiança:** `HIGH`

### 4.8 Detalhes de UX no `/blb status` e formatação de MOTD
- **Fonte:** `CommandHandler.java#handleStatus` (linhas 117–121) e `BetterLANBroadcaster.java#formatMiniMessage` (linhas 302–316)
- **O que o código faz:**
  1. Em `handleStatus`, se `broadcast-port` for `0` (`auto`) e o broadcaster estiver parado (`broadcaster.getPort() == 0`), exibe `Port: 0` em vez de `auto (25565)`.
  2. `formatMiniMessage` deserializa MiniMessage, serializa com `LegacyComponentSerializer.legacySection()`, e **depois** chama `translateColorCodes(legacy)` — o que converte inclusive `&` literais que deveriam permanecer texto dentro de tags MiniMessage.
- **Por que importa:** Confunde administradores no `/blb status` e pode alterar texto literal contendo `&` (ex.: `R&D`, `A&B` se seguido de dígito/letra hex como `&b`).
- **Recomendação:** Resolver e exibir `auto (<porta efetiva>)` no status; no pipeline de MOTD, definir ordem determinística e documentada entre MiniMessage e códigos legados `&`, evitando reprocessar saída já serializada quando o texto usar MiniMessage puro (ou converter `&` de forma controlada antes/apenas fora de tags).
- **Confiança:** `HIGH`

---

## 5. Diferenças Entre Versões Velocity

A comparação entre os quatro artefatos Velocity no workspace (`BetterLANBroadcaster-main - Copy`, `BetterLANBroadcaster-1.1.1`, `BetterLANBroadcaster-main` e `BLB-Velocity-Reference`) esclarece exatamente o que mudou entre `v1.0.3`, o WIP `v1.1` e a `v1.1.1`:

| Aspecto | `main - Copy` (HEAD `5075eab` = `v1.0.3`) | `main - Copy` (working tree não commitado = WIP `v1.1`) | `BetterLANBroadcaster-1.1.1` (arquivo `BLB Archive`) | `BLB-Velocity-Reference` & `BetterLANBroadcaster-main` (`18fc840`) |
| :--- | :--- | :--- | :--- | :--- |
| **Versão `pom.xml` vs Java** | `1.0.3` / `1.0.3` | `1.1` / `1.1` | `1.1.1` / `1.1.1` (em `.class`) | **`1.1` (`pom.xml`) / `1.1.1` (Java)** *(divergente)* |
| **bStats** | Ausente | Adicionado (`3.2.1`, ID `34465`), import `SimplePie` não usado | Mantido (`3.2.1`, ID `34465`), `SimplePie` removido, `try/catch` defensivo | Igual à `1.1.1` |
| **Shading `pom.xml`** | Sem `maven-shade-plugin` | Reloca apenas `org.bstats`; Adventure e Configurate ficam sem relocação | Adventure `provided`, Configurate + bStats relocados, filtros `META-INF/*.SF|DSA|RSA`, `ServicesResourceTransformer` | **Idêntico ao WIP `v1.1` (regressão: perdeu correções do `1.1.1/pom.xml`)** |
| **Arquitetura `MulticastBroadcaster`** | Novo executor a cada start; `ArrayList` sem lock em `broadcastSafely()`; `bind(ipv4, 0)`; `SO_REUSEADDR`; sem cache; descarta pacote >1400B; sem refresh de interface | Idêntico ao `v1.0.3` | Broadcaster único + 1 `ScheduledThreadPoolExecutor`; lock unificado; `bind(0.0.0.0:0)`; cache de payload; sanitização + truncamento UTF-8; `network-interface-exclude`; refresh com throttling (5s); rate-limit de logs; estatísticas | Igual à `1.1.1` |
| **Config & Language** | SnakeYAML direto em `Language`; carregamento no construtor; 8 idiomas (`en,br,zh,es,de,fr,ja,ru`); `setLanguage` só aceitava 3 idiomas; `set()` + `save()` duplicados; `broadcast-delay-ms: 100` no YAML | Idêntico ao `v1.0.3` | Configurate unificado em `Config` e `Language`; carregamento adiado para `ProxyInitializeEvent`; snapshot imutável `Config.Settings`; escrita transacional com rollback nos comandos; `1500 ms` padronizado; **18 idiomas** no JAR compilado (docs ainda diziam 8) | Igual à `1.1.1` com **18 idiomas** em `src/main/resources/lang/` |
| **Arquivo espúrio `.zip`** | Não rastreado | `BetterLANBroadcaster-main.zip` (untracked, 7z com `.git/` e WIP `v1.1`) | Não presente | **Commitado no Git** em `18fc840` |

### Diferença específica entre `BLB-Velocity-Reference` e `BLB Archive\BetterLANBroadcaster-main`
- **Verificação por SHA-256:** Todos os arquivos `.java`, `pom.xml`, `config.yml`, `README.md`, `.github/workflows/build.yml` e os 18 `messages_*.yml` são **100% idênticos**.
- **Únicas diferenças:** Fins de linha (CRLF vs LF) em `.gitignore`, `LICENSE` e `.mvn/wrapper/maven-wrapper.properties`, além da configuração Git local (`BetterLANBroadcaster-main` possui remote `upstream` e branches `backup-main` / `origin/gabifurbr-velocity-compatibility`).

---

## 6. Protocolo do BLB Original e Compatibilidade

Auditado diretamente em `BLB Archive\BetterLANBroadcaster-original` (`com.lanmulticast`, v1.2.2).

### 6.1 Contrato de rede nativo do Minecraft LAN Discovery (obrigatório preservar)
- **Transporte:** UDP Multicast IPv4
- **Endereço de grupo:** `224.0.2.60`
- **Porta UDP de destino:** `4445`
- **TTL recomendado:** `1` (escopo de enlace local; o BLB original não configurava TTL explicitamente, herdando o default do SO — manter `TTL = 1` como na referência Velocity é superior e seguro)
- **Formato de payload:** `[MOTD]<motd>[/MOTD][AD]<port>[/AD]`
- **Codificação:** `UTF-8`
- **Intervalo padrão:** `1500 ms` (cadência nativa do `LanServerPinger` do Minecraft)
- **Semântica de porta:** `<port>` é a porta TCP anunciada aos clientes para conexão ao servidor/proxy (`broadcast-port: 0` / `auto` resolve a porta de escuta da plataforma).

### 6.2 Comportamentos do BLB original relevantes para compatibilidade

| Comportamento | Original BLB v1.2.2 (`com.lanmulticast`) | Velocity Reference v1.1.1 (`com.betterlanbroadcaster`) | Recomendação para BLBX |
| :--- | :--- | :--- | :--- |
| Comando principal e alias | `/betterlanbroadcaster` (alias `/blb`) | `/blb` (alias `/betterlanbroadcaster`) | Suportar `/blb` e `/betterlanbroadcaster` (e considerar `/blbx` como alias opcional). |
| Permissão administrativa | `betterlanbroadcaster.admin` (`default: op` no Bukkit) | `betterlanbroadcaster.admin` | Preservar `betterlanbroadcaster.admin` ou migrar com alias/permissão documentada (aprovação do dono). |
| `/blb` sem argumentos | Mostra `version` (`CommandHandler.java:34-36`) | Mostra `help` (`CommandHandler.java:40-43`) | Padronizar em `help` (melhor UX) ou confirmar com proprietário. |
| Persistência de `start`/`stop` | **Sim** (`broadcast-enabled` gravado em `config.yml`) | **Não** (apenas runtime) | Preservar persistência configurável/padrão (confirmar na Seção 17). |
| Placeholders no MOTD | `{online}`, `{max}` + **PlaceholderAPI** (softdepend) | `{online}`, `{max}` | Manter `{online}`/`{max}` no `core`; suportar PlaceholderAPI **apenas** em plataformas Bukkit/Paper onde for seguro (nunca em thread off-main insegura ou Folia player-scoped). |
| Cores no MOTD | MiniMessage (via reflexão) + `&` legado → `§` | Adventure MiniMessage + `&` legado → `§` | Suportar MiniMessage + `&` legado em todas as plataformas de forma consistente. |
| Arquivos de idioma | Extraídos para `<dataFolder>/lang/` (editáveis pelo admin); 2 idiomas (`en`, `zh`) | Apenas recursos embutidos no JAR; 18 idiomas | Embutir os 18 idiomas e permitir sobrescrita externa em `<dataFolder>/lang/`. |
| Chaves de `config.yml` | `language`, `debug`, `motd`, `broadcast-enabled`, `broadcast-delay-ms`, `broadcast-port` | Mesmas chaves + `network-interface`, `network-interface-exclude` | Manter compatibilidade total com esse esquema de chaves (e aceitar `broadcast-port: auto` além de `0`). |

### 6.3 Problemas verificados no BLB original que NÃO devem ser herdados
1. **Falso suporte a Folia (`plugin.yml:5`, `BetterLANBroadcaster.java:113-126`, `MulticastBroadcaster.java:192-208`):** A thread do `ScheduledExecutorService` chama `getServer().getOnlinePlayers().iterator().next()` e invoca `PlaceholderAPI.setPlaceholders(player, text)` fora de qualquer region/main thread. **Confiança:** `HIGH`.
2. **Shading quebrado para Spigot puro (`pom.xml:39-52`):** O comentário afirma que `adventure-api` é fornecida pelo Spigot — **isso é falso** (apenas Paper/Purpur/Folia incluem Adventure; Spigot não). Em Spigot puro, a classe `MiniMessage` empacotada sem `adventure-api` falha com `NoClassDefFoundError`. **Confiança:** `HIGH`.
3. **Criação de `DatagramSocket` por pacote sem seleção de interface (`MulticastBroadcaster.java:168-171`):** Abre e fecha um socket UDP a cada 1,5s sem `IP_MULTICAST_IF`, sem IPv4 explícito e sem TTL explícito. Falha frequentemente em hosts Windows com múltiplas NICs/VPNs. **Confiança:** `HIGH`.
4. **Exceção não tratada mata silenciosamente o scheduler (`MulticastBroadcaster.java:151,158-181`):** `sendBroadcast()` captura apenas `UnknownHostException` e `IOException`; qualquer `RuntimeException` (ex.: bug em expansão PlaceholderAPI) encerra permanentemente o `scheduleAtFixedRate`. **Confiança:** `HIGH`.
5. **Ausência total de sincronização/volatilidade (`MulticastBroadcaster.java:35-40`):** `motd`, `port`, `delayMs`, `running`, `debug` são lidos na thread do scheduler e mutados na thread de comandos sem `volatile` nem lock. **Confiança:** `HIGH`.
6. **Sanitização incompleta (`MulticastBroadcaster.java:213-221`):** Só sanitiza marcadores `[MOTD]`/`[AD]` na entrada bruta (case-sensitive), **antes** da expansão do PlaceholderAPI, e não remove caracteres de controle nem limita tamanho do datagrama. **Confiança:** `HIGH`.

---

## 7. Avaliação da Arquitetura Multiplataforma Anterior

- **Fonte inspecionada:** `E:\VSCode\Plugins\BLB Archive\BetterLANBroadcaster-2.0.0-multiplatform-source`
- **O que existe de fato:**
  - Uma subpasta `BetterLANBroadcaster-2.0.0-multiplatform\` contendo **exatamente zero arquivos** (nem mesmo ocultos ou em `target/`).
  - Apenas a estrutura de diretórios vazios:
    - `core/target/classes/com/betterlanbroadcaster/core`
    - `sponge/sponge5/target/...` até `sponge/sponge14/target/...` (10 diretórios Sponge vazios).
- **Por que importa:** O nome da pasta (`2.0.0-multiplatform-source`) sugere um código-fonte multiplataforma existente, mas na prática não há **nenhum `.java`, `pom.xml`, `build.gradle` ou recurso** preservado ali. Além disso, o foco estrutural remanescente (`sponge5`..`sponge14`, 10 módulos separados por API do Sponge) não corresponde aos alvos atuais do BLBX (Bukkit/Spigot/Paper/Purpur/Folia/Velocity/BungeeCord) e representaria fragmentação excessiva de manutenção.
- **Veredito:** **Inexistente / Inaproveitável.** Nada pode nem deve ser reutilizado desse diretório.
- **Confiança:** `HIGH`

---

## 8. Inventário de Funcionalidades

Comparativo consolidado de funcionalidades presentes no ecossistema existente e o que deve compor o BLBX:

| Funcionalidade | Original BLB (1.2.2) | Velocity Ref (1.1.1) | Preservar no BLBX? | Observações técnicas |
| :--- | :---: | :---: | :---: | :--- |
| Broadcast UDP multicast `224.0.2.60:4445` (TTL 1, UTF-8) | Sim (TTL implícito) | Sim (explícito) | **Sim (Core)** | Base do protocolo nativo Minecraft LAN. |
| Multi-interface automática (`network-interface: auto`) | Não | Sim | **Sim (Core)** | Essencial para Windows/Linux com Ethernet, Wi-Fi e VPNs. |
| Seleção manual de interface (nome, display name, IPv4) | Não | Sim | **Sim (Core)** | Corrigir parser de comando para aceitar espaços no display name. |
| Exclusão de interfaces (`network-interface-exclude`) | Não | Sim | **Sim (Core)** | Essencial para filtrar WSL, Docker, Hyper-V, VPNs indesejadas. |
| Recuperação automática de interfaces após falha (throttled) | Não | Sim (5s) | **Sim (Core)** | Aprimorar para evitar bloqueio de lock durante enumeração de NICs. |
| Cache de payload UTF-8 + truncamento seguro por code point | Não | Sim (1400 B) | **Sim (Core)** | Corrigir caso de borda de `§` pendente no truncamento. |
| Sanitização pós-resolução de `[MOTD]`/`[AD]` e chars de controle | Parcial | Sim | **Sim (Core)** | Garantir sanitização sempre após placeholders e formatação. |
| Placeholders `{online}` e `{max}` | Sim | Sim | **Sim (Core via SPI)** | Provedor thread-safe por plataforma. |
| Formatação MiniMessage + códigos legados `&` | Sim (quebrado no Spigot) | Sim | **Sim (Core/Adapter)** | Corrigir ordenação e empacotamento por plataforma. |
| PlaceholderAPI (opcional) | Sim (inseguro async/Folia) | N/A | **Opcional (Bukkit/Paper)** | Somente com isolamento thread-safe e desativado/restrito no Folia. |
| Comandos `/blb` & `/betterlanbroadcaster` + Tab-complete | 10 subcomandos | 11 subcomandos (`+setinterface`) | **Sim (Core + Adapter)** | Unificar lógica de subcomandos no `core`; adaptador só delega entrada/saída. |
| Status detalhado (interfaces ativas, pacotes, falhas, último envio) | Básico | Avançado | **Sim (Core)** | Usar snapshot atômico; exibir porta efetiva quando `auto`. |
| Debug com rate-limit | Spam por pacote | Rate-limited (5s/10s) | **Sim (Core)** | Corrigir `logDebug` para sair em `INFO [DEBUG]` quando `debug: true`. |
| Multilíngue com fallback para `en` | 2 idiomas (editáveis em disco) | 18 idiomas (apenas JAR) | **Sim (Core)** | Combinar os 18 idiomas + suporte a override em disco. |
| Hot-reload (`/blb reload`) com reconciliação de estado | Sim | Sim | **Sim (Core)** | Manter rollback transacional nos comandos `set*`. |
| Persistência de `broadcast-enabled` em `start`/`stop` | Sim | Não | **Recomendado Sim** | Confirmar com proprietário (Seção 17). |
| Métricas bStats | Sim (ID `32441`) | Sim (ID `34465`) | **Opcional (novos IDs)** | Nunca reutilizar IDs dos projetos anteriores; novos IDs por plataforma ou opt-in. |

---

## 9. Avaliação de Rede e Thread-Safety

Análise detalhada baseada em `BLB-Velocity-Reference\src\main\java\com\betterlanbroadcaster\MulticastBroadcaster.java`.

### 9.1 Aspectos tecnicamente sólidos (a preservar)
- **Família de protocolo explícita:** `DatagramChannel.open(StandardProtocolFamily.INET)` força IPv4, evitando falhas comuns em JVMs dual-stack (IPv6 default no Linux/Windows) ao enviar para `224.0.2.60`.
- **Seleção explícita de interface de saída:** `StandardSocketOptions.IP_MULTICAST_IF` + `IP_MULTICAST_TTL = 1`.
- **Bind em wildcard (`new InetSocketAddress(0)`):** Correto para emissor multicast puro (sem `join()`), tornando o socket mais resiliente a renovações DHCP/VPN.
- **Reuso de recursos:** Um único `ScheduledThreadPoolExecutor(1)` daemon, destino `InetSocketAddress` cacheado, cache de `byte[]` do payload e 1 `ByteBuffer` por ciclo com `rewind()`.
- **Troca segura na reconfiguração:** Só fecha os sockets antigos depois de criar com sucesso o novo conjunto; evita recriar sockets se apenas MOTD/porta/delay/debug mudou.

### 9.2 Achados e riscos de rede / concorrência a corrigir no BLBX

#### N1 — Lock `synchronized (this)` mantido durante I/O de rede e enumeração de NICs
- **Fonte:** `MulticastBroadcaster.java#broadcastSafely` (linhas 478–527) e `#maybeRefreshInterfacesAfterFailure` (linhas 641–658)
- **O que o código faz:** A tarefa periódica segura o monitor `synchronized (this)` durante todo o loop de `channel.send(...)` e durante `NetworkInterface.getNetworkInterfaces()` + criação/fechamento de canais no refresh de erro. Enquanto isso, `CommandHandler` segura `synchronized (plugin)` e chama métodos `synchronized` de `MulticastBroadcaster` (`reconfigure`, `stop`, `getActiveInterfaces`, etc.).
- **Por que importa:**
  1. Se uma interface VPN/driver travar em `send()` ou `getNetworkInterfaces()`, comandos administrativos (inclusive na **main thread** de Bukkit/Paper/Spigot!) ficarão bloqueados aguardando o lock! No Paper/Spigot, bloquear a main thread em comando causa queda imediata de TPS / watchdog timeout.
  2. Embora hoje não haja deadlock AB-BA porque `broadcastSafely` não chama métodos `synchronized` do `plugin`, a dependência implícita dessa regra é frágil para evolução futura.
- **Recomendação:**
  - Usar um **ator/executor single-thread** ou snapshots imutáveis (`AtomicReference<BroadcastSnapshot>`) para leituras (`/blb status` nunca bloqueia por I/O!).
  - Executar operações de rede (`start`/`reconfigure`/`stop`) de forma assíncrona ou com fila dedicada no executor de rede, nunca segurando lock da main thread do servidor de jogo durante enumeração de NICs.
- **Confiança:** `HIGH`

#### N2 — Seleção de apenas o primeiro IPv4 da interface (risco APIPA `169.254.x.x` e multi-IP)
- **Fonte:** `MulticastBroadcaster.java#findIPv4Address` (linhas 433–442), `#isExcluded` (linhas 390–408), `#findConfiguredInterface` (linhas 410–431)
- **O que o código faz:** Retorna o primeiro `Inet4Address` não-loopback da interface e ignora eventuais endereços IPv4 secundários na mesma NIC.
- **Por que importa:** Se uma NIC tiver endereço link-local APIPA (`169.254.x.x`) ou IP secundário antes do IP LAN principal, a correspondência por IPv4 em `network-interface` e `network-interface-exclude` pode falhar e o diagnóstico exibirá o IP errado.
- **Recomendação:** Coletar todos os IPv4 não-loopback da NIC para matching de seleção/exclusão, priorizando endereços não link-local (`!address.isLinkLocalAddress()`) para exibição e diagnóstico.
- **Confiança:** `HIGH`

#### N3 — Truncamento UTF-8 pode deixar caractere `§` órfão no fim do MOTD
- **Fonte:** `MulticastBroadcaster.java#truncateUtf8` (linhas 599–622)
- **O que o código faz:** Trunca por code point UTF-8 para respeitar `MAX_PACKET_SIZE = 1400`, mas não verifica se o último caractere preservado é `\u00A7` (`§`).
- **Por que importa:** Um `§` solto no final pode ser renderizado como lixo visual em alguns clientes Minecraft.
- **Recomendação:** Após `truncateUtf8`, remover `\u00A7` pendente no final da string.
- **Confiança:** `HIGH`

#### N4 — Encerramento sem `awaitTermination` e divergência de documentação sobre keep-alive
- **Fonte:** `MulticastBroadcaster.java#shutdown` (linhas 177–190) e construtor (linhas 88–90)
- **O que o código faz:** `shutdown()` chama `scheduler.shutdownNow()` e retorna imediatamente; o construtor não configura `allowCoreThreadTimeOut(true)` (contrariando a afirmação do antigo `AUDIT_REPORT.md` da pasta `1.1.1`).
- **Por que importa:** Durante unload/reload, a thread pode ainda estar finalizando um ciclo enquanto a JVM descarrega o classloader do plugin.
- **Recomendação:** Em `shutdown()`, aguardar `scheduler.awaitTermination(2, TimeUnit.SECONDS)` após `shutdownNow()`, e configurar `setKeepAliveTime` + `allowCoreThreadTimeOut(true)` caso se queira liberar a thread quando o broadcast estiver parado por longos períodos.
- **Confiança:** `HIGH`

#### N5 — Leitura não-atômica no `/blb status` e chamada a `server.getPlayerCount()` de thread externa
- **Fonte:** `CommandHandler.java#handleStatus` (linhas 108–132) e `MulticastBroadcaster.java#broadcastSafely` (linhas 488–489)
- **O que o código faz:** `handleStatus` realiza várias chamadas separadas ao `broadcaster` e `config` sem snapshot único. Além disso, em Velocity `server.getPlayerCount()` é thread-safe, mas em plataformas Bukkit/Spigot/Paper/Folia, chamar APIs do servidor diretamente da thread UDP pode se tornar inseguro dependendo do método (especialmente `PlaceholderAPI` ou leituras de entidades).
- **Por que importa:** No BLBX multiplataforma, o `core` não pode presumir que o `PlatformAdapter` é sempre thread-safe para consultas complexas a partir da thread UDP.
- **Recomendação:** Expor `BroadcasterStatusSnapshot` imutável em `MulticastBroadcaster`, e definir contrato estrito na interface `ServerInfoProvider` do `core`: implementações de plataforma devem garantir leituras lock-free/thread-safe (ex.: contadores atômicos ou snapshot atualizado por eventos/scheduler apropriado da plataforma).
- **Confiança:** `HIGH`

---

## 10. Matriz de Compatibilidade de Plataformas

Critérios de rigor aplicados (sem resultados de teste inventados):
- `VERIFIED`: Compilado e validado em runtime na plataforma alvo (nenhuma plataforma recebe este status na Fase 0, pois esta fase é somente auditoria estática sem execução de servidores).
- `PARTIALLY VERIFIED`: Contrato de API e/ou artefato compilado verificado diretamente no código auditado do workspace, faltando execução/validação em servidor real na arquitetura BLBX.
- `NOT VERIFIED`: Tecnicamente plausível pela documentação/arquitetura da plataforma, mas sem código-fonte válido ou seguro verificado no workspace.
- `NOT FEASIBLE`: Inviável como alvo oficial suportado devido a descontinuação (EOL) ou limitações estruturais.

| Plataforma | Status (Fase 0) | Java mínimo típico | Ciclo de vida / APIs relevantes | Riscos e requisitos específicos | Viabilidade no BLBX |
| :--- | :---: | :---: | :--- | :--- | :--- |
| **Velocity (3.4.0+)** | `PARTIALLY VERIFIED` | Java 17+ (ref. usa 21) | `@Plugin` (annotation processor → `velocity-plugin.json`), Guice `@Inject`, `ProxyInitializeEvent` / `ProxyShutdownEvent`, `SimpleCommand`, Adventure nativo. | Corrigir `pom.xml`/build para não embutir Adventure e relocar dependências internas; novo ID bStats. | **Alta (Onda 1)** |
| **Paper (1.20.4+ / 1.21+)** | `PARTIALLY VERIFIED` | Java 17 (1.20.4) / Java 21 (1.20.5+/1.21+) | `JavaPlugin`, `paper-plugin.yml` ou `plugin.yml`, Adventure/MiniMessage nativo, `Server.getPort()`, eventos de join/quit. | Nunca bloquear main thread com enumeração de NICs ou I/O; PlaceholderAPI somente com cache/snapshot seguro; não embutir Adventure no módulo Paper. | **Alta (Onda 1)** |
| **Purpur (1.20.4+ / 1.21+)** | `PARTIALLY VERIFIED` | Java 17 / Java 21 | Fork 100% compatível com Paper API. | Nenhuma API específica do Purpur é necessária; suportado automaticamente pelo artefato Paper (requer validação em runtime). | **Alta (Onda 1 via Paper)** |
| **Spigot (1.20.4+ / 1.21+)** | `PARTIALLY VERIFIED` | Java 17 / Java 21 | `JavaPlugin`, `plugin.yml`, `CommandExecutor`/`TabCompleter`, `ChatColor`. | **Não possui Kyori Adventure nativo** (erro encontrado no BLB original!). Exige shading + relocação completa de Adventure (`adventure-api`, `minimessage`, `legacy-serializer`) ou adaptador sem Adventure. | **Alta (Onda 1 ou 2)** |
| **Bukkit (CraftBukkit puro)** | `NOT VERIFIED` | Java 17 / Java 21 | Subconjunto da Spigot API. | Quase inexistente em produção frente a Spigot/Paper; mesma ausência de Adventure que Spigot; versões antigas (<1.13) têm divergências de `plugin.yml`/Java 8. Suportável apenas em 1.20+ via módulo Bukkit/Spigot, sem prometer 1.8–1.16. | **Média (via Spigot 1.20+, sem suporte legado 1.8)** |
| **Folia (1.20.4+ / 1.21+)** | `NOT VERIFIED` | Java 17 / Java 21 | `folia-supported: true`, `AsyncScheduler`, `GlobalRegionScheduler`, `EntityScheduler`. **`Bukkit.getScheduler()` lança `UnsupportedOperationException`.** | **NUNCA presumir compatibilidade apenas por compilar com Bukkit/Paper.** A thread UDP do `core` é segura se não tocar estado de região/entidade; `online`/`max` devem ser lidos de forma segura; **PlaceholderAPI com `Player` é inseguro e deve ser desabilitado (ou restrito a placeholders globais testados)**. Exige teste real em servidor Folia antes de declarar suporte. | **Alta (Onda 2, após validação real em Folia)** |
| **BungeeCord (1.20+ / 1.21+)** | `NOT VERIFIED` | Java 17+ | `net.md_5.bungee.api.plugin.Plugin`, `bungee.yml`, `Command` + `TabExecutor`, JUL `Logger`, múltiplos `ListenerInfo`. | Sem código existente no workspace; não possui Adventure nativo (exige shading/relocação); múltiplos `ListenerInfo` tornam `broadcast-port: auto` ambíguo (necessita regra determinística: 1º listener + aviso no log). | **Média-Alta (Onda 2)** |
| **Waterfall** | `NOT FEASIBLE` | Java 17 | Fork legado de BungeeCord. | **Oficialmente arquivado e descontinuado (EOL) pela PaperMC desde março de 2024.** Não justifica módulo dedicado nem compromisso de suporte. No máximo, compatibilidade passiva/não garantida via artefato BungeeCord. | **Não recomendado (sem suporte oficial)** |

---

## 11. Avaliação Maven vs Gradle

Análise comparativa focada em um projeto **multi-módulo** (`core` + adaptadores de plataforma) com shading/relocação e artefatos separados por plataforma.

| Critério | Gradle (Kotlin DSL + Version Catalog + Shadow) | Maven (Multi-módulo + `maven-shade-plugin`) |
| :--- | :--- | :--- |
| **Gestão de dependências multi-módulo** | **Superior.** `gradle/libs.versions.toml` centraliza versões; plugins de convenção (`buildSrc`/`build-logic`) eliminam repetição; distinção limpa entre `compileOnly`, `implementation` e `api`. | **Boa, porém verbosa.** `<dependencyManagement>` no POM pai funciona bem, mas exige mais boilerplate XML em cada submódulo. |
| **Shading e relocação** | **Superior.** `com.gradleup.shadow` integra-se nativamente ao grafo de dependências, evita facilmente vazar anotações de compilação (`checker-qual`, `jspecify`, `errorprone`), suporta exclusão de assinaturas e `relocate` limpo por módulo. | **Funcional, porém frágil sem configuração extensa.** Como evidenciado no JAR `BetterLANBroadcaster-1.1.1.jar`, o `maven-shade-plugin` vazou `geantyref`, `net.kyori.option`, anotações de compilação e entradas `META-INF/versions/9/` não relocadas. |
| **Artefatos por plataforma e dev loop** | **Superior para Minecraft.** Gera JARs nomeados por plataforma em `build/libs/`, tem ecossistema padrão da indústria Paper/Velocity (`run-paper`, `run-velocity`, substituição de tokens em `plugin.yml`/`paper-plugin.yml`/`bungee.yml`). | **Adequado.** Requer plugins adicionais (`resources` filtering, `templating-maven-plugin`) e não possui tarefas nativas equivalentes ao `run-paper`/`run-velocity`. |
| **Compatibilidade Java / Toolchains** | **Excelente com Java Toolchains** (um módulo pode compilar com Java 17 e outro com Java 21 automaticamente). **Atenção ao ambiente local:** o host atual possui apenas **JDK 25.0.3** — exige **Gradle 9.x** (que suporta JDK 25) ou instalação paralela de JDK 21. | **Excelente no ambiente local atual.** Apache Maven `3.9.16` já está instalado e funciona hoje sobre JDK 25 usando `<release>17</release>` ou `<release>21</release>` no `maven-compiler-plugin`. |
| **Builds reproduzíveis** | Suportado via Wrapper (`gradlew`), `isPreserveFileTimestamps = false`, `isReproducibleFileOrder = true` e `verification-metadata.xml`. | Suportado via Wrapper (`mvnw`), `<project.build.outputTimestamp>` e `maven-artifact-plugin`. |
| **Estratégia de testes** | Execução incremental/paralela rápida com JUnit 5 + Mockito + AssertJ; build cache nativo reduz tempo de CI. | JUnit 5 via Surefire funciona perfeitamente, porém com recompilação/execução multi-módulo menos incremental que Gradle. |

### Recomendação de sistema de build
- **Recomendação principal:** **Gradle (Kotlin DSL + `libs.versions.toml` + Gradle Wrapper 9.x + `com.gradleup.shadow`)**, por ser o padrão moderno de plugins multiplataforma no ecossistema PaperMC/Velocity e evitar com muito mais segurança os vazamentos de shading comprovados nesta auditoria.
- **Alternativa viável:** **Maven multi-módulo (com `mvnw` e configuração rigorosa de `<artifactSet>`/`<relocations>`)**, caso o proprietário priorize zero curva de aprendizado e compatibilidade imediata com o Maven 3.9.16 já instalado localmente.
- **Confiança:** `HIGH`

---

## 12. Arquitetura Recomendada para o BLBX

### 12.1 Estrutura de módulos (independente de repositórios anteriores)

```text
BetterLANBroadcasterX/
├── blbx-core/                  # 100% agnóstico de plataforma (Java puro + YAML + SLF4J/Logger SPI)
│   ├── protocol/               # Constantes 224.0.2.60:4445, TTL=1, payload builder, sanitização, truncamento UTF-8
│   ├── network/                # InterfaceDiscovery, InterfaceFilter (auto/manual/exclude), MulticastBroadcaster, StatusSnapshot
│   ├── config/                 # ConfigService, BlbxSettings (imutável), validação + compatibilidade port=0|"auto"
│   ├── i18n/                   # MessageService (18 idiomas + override em disco + fallback seguro single-pass)
│   ├── command/                # BlbxCommandProcessor (toda a lógica de subcomandos, validações e tab-complete)
│   ├── motd/                   # MotdPipeline (placeholders -> formatador -> sanitização -> truncamento)
│   └── spi/                    # Interfaces de contrato: PlatformBridge, ServerInfoProvider, CommandAudience, TextFormatter, PluginLogger, MetricsHook
├── blbx-platform-velocity/     # Adaptador Velocity 3.4+ (Guice, SimpleCommand, Adventure nativo, bStats Velocity)
├── blbx-platform-paper/        # Adaptador Paper/Purpur/Folia (paper-plugin.yml ou plugin.yml com folia-supported, Adventure nativo, Async/Global safety, PAPI opcional seguro)
├── blbx-platform-spigot/       # (Opcional ou unificado com Bukkit) Adaptador Spigot/Bukkit 1.20+ com Adventure shaded & relocado
└── blbx-platform-bungeecord/   # (Onda 2) Adaptador BungeeCord (bungee.yml, ListenerInfo, Adventure shaded & relocado)
```

> **Nota arquitetural sobre Paper vs Spigot/Folia:** Em vez de duplicar dois módulos quase idênticos (`platform-paper` e `platform-spigot`), existe uma alternativa muito limpa: um módulo único **`blbx-platform-bukkit`** (compatível com Spigot, Paper, Purpur e Folia via detecção segura em runtime de Folia/Paper/Adventure/PAPI), **ou** separar **`blbx-platform-paper`** (leve, sem Adventure shaded, nativo para Paper/Purpur/Folia) de **`blbx-platform-spigot`** (com Adventure shaded). A separação mantém o JAR do Paper extremamente enxuto e elimina conflitos de classe com o Adventure do Paper; o módulo unificado reduz a quantidade de JARs publicados (decisão listada na Seção 17).

### 12.2 Separação clara de responsabilidades

- **Fica no `blbx-core`:**
  - Protocolo LAN Minecraft (`224.0.2.60:4445`, TTL `1`, UTF-8, `[MOTD]...[/MOTD][AD]...[/AD]`).
  - Descoberta, filtragem (`auto`, manual, `exclude`), criação de `DatagramChannel` IPv4 e ciclo de vida do `ScheduledThreadPoolExecutor`.
  - Sanitização, truncamento UTF-8 seguro (sem `§` pendente) e cache do payload.
  - Configuração YAML imutável (`BlbxSettings`), validação e escrita atômica/transacional.
  - Internacionalização (`18` idiomas embutidos + suporte a arquivos customizados em disco + fallback em cascata).
  - Parser e regras de negócio de todos os subcomandos `/blb` (incluindo rollback em falha de reconfiguração e geração de sugestões de autocomplete).
  - Estatísticas e `StatusSnapshot` imutável.
- **Fica nos adaptadores de plataforma:**
  - Bootstrap e ciclo de vida (`onEnable`/`onDisable` no Bukkit/Paper/BungeeCord; `@Plugin` + `ProxyInitializeEvent`/`ProxyShutdownEvent` no Velocity).
  - Registro de comandos, permissões e envio de mensagens formatadas (`CommandAudience`).
  - Fornecimento thread-safe de `onlinePlayers`, `maxPlayers` e `boundPort` (`ServerInfoProvider`).
  - Integração opcional com `PlaceholderAPI` (exclusivamente no adaptador Bukkit/Paper, respeitando regras de thread-safety e desativação segura no Folia).
  - Integração com `bStats` específico da plataforma (com novos IDs).
  - Descritores de plataforma (`velocity-plugin.json`, `plugin.yml` / `paper-plugin.yml`, `bungee.yml`).

### 12.3 Eliminação de dependências desnecessárias e riscos
- **Pacote raiz novo e independente:** ex. `io.github.gabifurbr.blbx` ou `dev.blbx` / `com.betterlanbroadcasterx` (nunca `com.myxxr` nem `com.lanmulticast`, para evitar qualquer colisão de namespace e preservar a independência do projeto).
- **YAML no `core`:** Avaliar `SnakeYAML` (relocado) ou `BoostedYAML` (relocado, preserva comentários e faz auto-update de versão de config) vs `Configurate 4.2` (pesado: puxa `geantyref`, `net.kyori.option`, Multi-Release JAR interno). Para um arquivo simples de 8 chaves, **`BoostedYAML` ou `SnakeYAML` relocado** é muito mais leve e limpo para shading multiplataforma do que Configurate!

---

## 13. Componentes Reutilizáveis

Conceitos e peças lógicas da referência Velocity (`BLB-Velocity-Reference`, v1.1.1) que são sólidos e podem ser portados/adaptados para o `blbx-core` (respeitando GPLv3 e créditos):

| Componente | Origem | Aproveitamento recomendado | Confiança |
| :--- | :--- | :--- | :---: |
| **Motor de sockets IPv4 multicast** (`DatagramChannel`, `INET`, `IP_MULTICAST_IF`, `TTL=1`, wildcard bind, cache de payload, throttling de refresh/logs) | `BLB-Velocity-Reference\MulticastBroadcaster.java` | **Reutilizar o design e algoritmos**, refatorando para desacoplar da classe `BetterLANBroadcaster` (via SPI), remover I/O sob lock compartilhado e corrigir edge cases N1–N5. | `HIGH` |
| **Catálogo de 18 traduções** (`messages_*.yml`) | `BLB-Velocity-Reference\src\main\resources\lang\*.yml` | **Reutilizar integralmente** como base inicial dos 18 idiomas, ajustando marca/branding para BLBX e adicionando chaves faltantes (sintaxes localizadas, `help.help`). | `HIGH` |
| **Modelo de snapshot imutável de configuração** (`Config.Settings` + escrita transacional) | `BLB-Velocity-Reference\Config.java` | **Reutilizar o padrão** (record imutável + cópia antes de persistir), migrando o backend YAML para abstração limpa e adicionando suporte a `broadcast-port: auto`. | `HIGH` |
| **Fluxo de rollback nos comandos `set*`** | `BLB-Velocity-Reference\CommandHandler.java` | **Reutilizar o padrão** de salvar estado anterior e reverter se a reconfiguração falhar, movendo a lógica para o `blbx-core`. | `HIGH` |
| **Esquema base de `config.yml`** | `BLB-Velocity-Reference\src\main\resources\config.yml` | **Reutilizar nomes de chaves** para familiaridade de administradores migrando do BLB/BLB-Velocity. | `HIGH` |

---

## 14. Componentes Que Devem Ser Reescritos

| Componente | Motivo técnico baseado em evidências | Confiança |
| :--- | :--- | :---: |
| **Classe principal / bootstrap (`BetterLANBroadcaster.java`)** | Fortemente acoplada ao Velocity (na referência) ou ao Bukkit (no original). Deve ser dividida em `BlbxRuntime` no `core` + entrypoints mínimos por plataforma. | `HIGH` |
| **Camada de comandos (`CommandHandler.java`)** | Mistura API do Velocity (`SimpleCommand`, `CommandSource`) com lógica de negócio; contém sintaxes hardcoded em português; bloqueia `displayName` com espaços; omite persistência de `start`/`stop`. Deve ser reescrita como `BlbxCommandProcessor` agnóstico + wrappers finos. | `HIGH` |
| **Sistema de idiomas (`Language.java` / `LanguageManager.java`)** | Velocity não suporta arquivos editáveis em disco e tem substituição `.replace()` vulnerável a colisão de `{1}`; Original usa `YamlConfiguration` do Bukkit e `MessageFormat` (que exige escapar aspas simples `''`). Deve ser reescrito no `core`. | `HIGH` |
| **Pipeline de MOTD e formatação de cores** | Acoplado a `BetterLANBroadcaster` / `ChatColor` / Adventure; ordem de tradução `&` pós-MiniMessage incorreta; PAPI inseguro em background no original. Deve ser reescrito como pipeline determinístico e testável no `core`. | `HIGH` |
| **Configuração de build e empacotamento (`pom.xml`)** | `pom.xml` da referência está quebrado/desatualizado (`1.1`, sem relocação de Configurate, Adventure embutido); `pom.xml` do original mente sobre `adventure-api` no Spigot; até o `1.1.1/pom.xml` vazou transitivas sem relocação. Deve ser escrito do zero para arquitetura multi-módulo. | `HIGH` |
| **Suíte de testes automatizados** | **Inexistente** em todos os projetos auditados. Deve ser criada do zero (JUnit 5) cobrindo protocolo, sanitização, truncamento UTF-8, validação de config, i18n, parsing de comandos e filtro de interfaces. | `HIGH` |

---

## 15. Riscos Conhecidos e Dívida Técnica

1. **Risco de licenciamento (GPLv3):** Tanto `myxxr/BetterLANBroadcaster` quanto `GabiFurBR/BetterLANBroadcaster-velocity` são licenciados sob GNU GPLv3. Reutilizar código (incluindo traduções/motor multicast) obriga o BLBX a ser distribuído sob GPLv3 com preservação dos avisos de copyright/autoria. (Confiança: `HIGH`)
2. **Risco de bloqueio da Main Thread em Bukkit/Spigot/Paper:** Se comandos `/blb start`, `/blb setinterface` ou `/blb reload` executarem `NetworkInterface.getNetworkInterfaces()` ou `DatagramChannel.open()` sincronamente na main thread do servidor de jogo, servidores Windows com muitos adaptadores virtuais/VPN podem sofrer picos de lag. Operações de rede devem ser despachadas assincronamente com feedback seguro ao remetente. (Confiança: `HIGH`)
3. **Risco de falsa compatibilidade com Folia:** Qualquer acesso a `Bukkit.getScheduler()`, `Player` ou `PlaceholderAPI` fora da thread correta quebrará em Folia. Suporte a Folia só pode ser anunciado após execução real e verificação em servidor Folia. (Confiança: `HIGH`)
4. **Risco de colisão de classloader (Adventure / YAML / bStats):** Especialmente em Spigot (sem Adventure) vs Paper/Velocity (com Adventure). Embutir Adventure sem relocação quebra Paper/Velocity; omitir Adventure quebra Spigot/BungeeCord. (Confiança: `HIGH`)
5. **Risco de ambiguidade de porta no BungeeCord:** Proxies BungeeCord podem declarar múltiplos `listeners` em portas diferentes; `broadcast-port: auto` precisa de política documentada (primeiro listener configurado + log explícito). (Confiança: `HIGH`)
6. **Risco de rede inerente ao UDP Multicast:** Firewalls do SO, isolamento de clientes Wi-Fi (AP Isolation), VLANs e VPNs em camada 3 (ex.: Tailscale sem multicast L2) podem bloquear `224.0.2.60:4445` independentemente do plugin. Documentação clara e comando de diagnóstico (`/blb interfaces` ou `/blb status` detalhado) mitigam suporte. (Confiança: `HIGH`)
7. **Risco de toolchain local (JDK 25):** Como o ambiente atual tem apenas JDK 25.0.3, escolher Gradle exige Gradle 9.x (ou instalar JDK 21) para evitar erro de incompatibilidade de bytecode do daemon Gradle. (Confiança: `HIGH`)
8. **Risco de colisão de telemetria bStats:** Reutilizar ID `32441` ou `34465` contaminaria métricas dos projetos anteriores. (Confiança: `HIGH`)

---

## 16. Roadmap de Implementação Recomendado

Progressão incremental, verificável e de baixo risco (a ser iniciada **somente após aprovação da Fase 0**):

- **Fase 1 — Fundação e `blbx-core`:**
  - Inicializar projeto multi-módulo independente (`BetterLANBroadcasterX`), `.gitignore` rígido, licença e CI (GitHub Actions).
  - Implementar `blbx-core`: protocolo LAN, `MulticastBroadcaster` (corrigindo N1–N5), `ConfigService`, `MessageService` (18 idiomas + override em disco), `MotdPipeline`, `BlbxCommandProcessor` e interfaces SPI.
  - Criar suíte de testes unitários JUnit 5 com alta cobertura sobre protocolo, sanitização, truncamento UTF-8, i18n, config e comandos.
- **Fase 2 — Plataformas Onda 1 (Velocity + Paper/Purpur):**
  - Implementar `blbx-platform-velocity` (paridade funcional + correções sobre `BLB-Velocity-Reference`).
  - Implementar `blbx-platform-paper` (compatível com Paper e Purpur, operações de rede fora da main thread, Adventure nativo, PlaceholderAPI opcional thread-safe).
  - Validar em servidores reais (Velocity 3.4+ e Paper 1.21+) com cliente Minecraft real em LAN.
- **Fase 3 — Expansão Onda 2 (Spigot/Bukkit + Folia + BungeeCord):**
  - Implementar/validar suporte a **Spigot 1.20.4+** (com Adventure devidamente shaded e relocado, testado em Spigot puro sem Paper).
  - Validar e endurecer suporte real a **Folia** em servidor Folia real (sem `BukkitScheduler`, sem acesso cross-region a entidades/PAPI).
  - Implementar `blbx-platform-bungeecord` (tratamento de múltiplos listeners, Adventure relocado, teste em BungeeCord real).
- **Fase 4 — Polimento, Observabilidade e Release 1.0.0:**
  - Registrar novos IDs bStats (se aprovado), adicionar comando opcional `/blb interfaces` para listar NICs elegíveis/excluídas, revisar documentação de migração, validar reprodutibilidade de build e publicar `v1.0.0`.

---

## 17. Questões Que Exigem Aprovação do Proprietário

Antes de iniciar a Fase 1, as seguintes decisões arquiteturais e de produto precisam de aprovação explícita:

1. **Sistema de build:** Aprovar **Gradle (Kotlin DSL + Wrapper 9.x + Shadow)** (recomendado) ou preferir **Maven multi-módulo** (alinhado ao Maven 3.9.16 já instalado localmente)?
2. **Versão mínima do Java:** Aprovar **Java 17** no `blbx-core` e adaptadores (compatível com MC 1.20.4+, Velocity 3.3+/3.4+ e BungeeCord, rodando também em Java 21/25) ou fixar **Java 21** como mínimo global (alinhado ao Paper/Folia 1.21+ e à referência Velocity)?
3. **Empacotamento Paper vs Spigot/Bukkit:** Preferir **artefatos separados** (`BLBX-Paper` enxuto + `BLBX-Spigot` com Adventure relocado) ou um **artefato único `BLBX-Bukkit`** que funcione em Spigot, Paper, Purpur e Folia?
4. **Identidade técnica (GroupId / Package / Permissão / Comandos):**
   - Qual `groupId` e pacote Java raiz adotar (ex.: `io.github.gabifurbr.blbx` ou `com.betterlanbroadcasterx`)?
   - Manter a permissão `betterlanbroadcaster.admin` (para migração transparente) ou adotar `betterlanbroadcasterx.admin` (ou `blbx.admin`)?
   - Manter `/blb` e `/betterlanbroadcaster` e adicionar `/blbx` como alias?
5. **Persistência de `/blb start` e `/blb stop`:** `/blb start` e `/blb stop` devem **persistir `broadcast-enabled` em `config.yml`** (como no BLB original v1.2.2) ou atuar apenas em runtime (como na referência Velocity v1.1.1)?
6. **Comportamento de `/blb` sem argumentos:** Exibir `help` (referência Velocity) ou `version` (BLB original)?
7. **Licença do BLBX:** Confirmar **GNU GPL v3.0** (obrigatório caso reutilizemos qualquer código/tradução do BLB original ou da referência Velocity) ou exigir implementação 100% clean-room sob outra licença?
8. **Telemetria bStats:** Incluir bStats no BLBX com **novos IDs dedicados por plataforma** (a serem criados pelo proprietário) ou remover bStats / deixá-lo desativado até a release?
9. **PlaceholderAPI:** Incluir integração opcional com PlaceholderAPI no módulo Paper/Spigot (apenas placeholders seguros em cache/main-thread, desabilitada no Folia) ou manter apenas `{online}` e `{max}` inicialmente?
10. **Waterfall:** Confirmar a decisão de **não suportar Waterfall oficialmente** (EOL pela PaperMC), limitando-se à compatibilidade passiva não garantida via módulo BungeeCord.

---

## Síntese Final: Fatos Verificados vs Recomendações Arquiteturais

### A. Fatos Verificados (100% comprovados por inspeção direta do workspace)
- `BLB Archive\BetterLANBroadcaster-2.0.0-multiplatform-source` possui **0 arquivos** (apenas pastas `target/` vazias de `core` e `sponge5..sponge14`).
- `BLB Archive\BetterLANBroadcaster-velocity-backup` possui **0 arquivos**; `BLB Archive\BetterLANBroadcaster` possui 3 arquivos de **0 bytes**.
- `BLB-Velocity-Reference` e `BLB Archive\BetterLANBroadcaster-main` estão no commit `18fc840` com fontes idênticas; ambos contêm o `pom.xml` antigo da `v1.1` (SHA-256 idêntico ao de `BetterLANBroadcaster-main - Copy`) sem relocação do Configurate e com Adventure não marcado como `provided`.
- `BLB Archive\BetterLANBroadcaster-1.1.1` contém o `pom.xml` corrigido (`1.1.1`) e o JAR compilado (que ainda assim vazou `geantyref`, `net.kyori.option`, anotações de compilação e `META-INF/versions/9/` sem relocação), mas não possui `src/`.
- `BetterLANBroadcaster-main.zip` (406 KB) commitado na referência Velocity é um arquivo **7z (LZMA2)** renomeado para `.zip` contendo `.git/` e um snapshot do WIP `v1.1`.
- A tag `v1.1.1` em `BLB-Velocity-Reference` aponta para `5075eab` (`v1.0.3`), não para `18fc840`.
- `BLB Archive\BetterLANBroadcaster-original` (v1.2.2) declara `folia-supported: true`, mas executa `PlaceholderAPI` com `Player` a partir de uma thread `ScheduledExecutorService` sem sincronização, recria `DatagramSocket` a cada envio e assume erroneamente que Spigot fornece `adventure-api`.
- Todos os projetos auditados estão sob licença **GNU GPL v3.0** e não possuem testes automatizados.
- O ambiente local possui **JDK 25.0.3** e **Apache Maven 3.9.16** (sem Gradle global).

### B. Recomendações Arquiteturais (propostas para aprovação do proprietário)
- **Arquitetura recomendada:** Multi-módulo limpo (`blbx-core` + adaptadores finos de plataforma + SPI thread-safe), usando `BoostedYAML` ou `SnakeYAML` relocado em vez de Configurate, e motor multicast derivado/endurecido a partir da referência Velocity 1.1.1 (corrigindo lock de I/O, multi-IPv4, `§` órfão, `awaitTermination` e `debug` em `INFO`).
- **Sistema de build recomendado:** **Gradle (Kotlin DSL + Version Catalog + Wrapper 9.x + `com.gradleup.shadow`)**, com **Maven multi-módulo** como alternativa viável caso se priorize uso imediato do Maven 3.9.16 local.
- **Versão mínima de Java recomendada:** **Java 17** no `core` (compatível com Java 17, 21 e 25; alternativa: Java 21 se o foco for exclusivamente MC 1.20.5+/1.21+ e Velocity 3.4+).
- **Primeiras plataformas recomendadas (Onda 1):** **Velocity 3.4+** e **Paper/Purpur 1.20.4+/1.21+**, seguidas na Onda 2 por **Spigot**, **Folia** (com validação real) e **BungeeCord** (**Waterfall fora do escopo oficial**).
- **Funcionalidades a preservar obrigatoriamente:** Protocolo `224.0.2.60:4445` (TTL 1, UTF-8, `[MOTD]...[/MOTD][AD]...[/AD]`), multi-interface (`auto`, manual, `exclude`), recuperação throttled de NICs, cache/sanitização/truncamento de payload, `{online}`/`{max}`, MiniMessage + `&` legado, comandos `/blb` com rollback e status detalhado, e 18 idiomas com fallback para `en` + override em disco.

---

*Fim da Auditoria de Fase 0. Aguardando aprovação explícita do proprietário antes de iniciar qualquer implementação na Fase 1.*
