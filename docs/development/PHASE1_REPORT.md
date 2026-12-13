# BetterLANBroadcasterX (BLBX) — Relatório de Conclusão da Fase 1

> **Fase:** Fase 1 — Fundação, Sistema de Build e Arquitetura do Core
> **Status:** Concluída e validada (`BUILD SUCCESSFUL`, 73/73 testes JUnit 5 aprovados, 0 warnings)
> **Próximo passo:** Aguardando aprovação explícita do proprietário antes de iniciar a Fase 2.

---

## 1. Estado Inicial e Integridade do Workspace

Antes de qualquer alteração na Fase 1, foi registrado o estado inicial do diretório:

- **Estado inicial de `E:\VSCode\Plugins\BetterLANBroadcasterX\`:** continha exclusivamente o arquivo `AUDIT_REPORT.md` (64.933 bytes, criado na Fase 0).
- **Diretórios somente leitura preservados sem modificação:**
  - `E:\VSCode\Plugins\BLB Archive\` — intocado.
  - `E:\VSCode\Plugins\BLB-Velocity-Reference\` — intocado (`git status --short` vazio).
- **Controle de versão:** Nenhum repositório Git (`.git`) foi criado em `BetterLANBroadcasterX`; nenhum commit, push ou publicação de artefatos foi realizado.
- **Preservação de arquivos:** `AUDIT_REPORT.md` permaneceu integralmente preservado.

---

## 2. O Que Foi Criado

### 2.1 Fundação Gradle e metadados do projeto
- `settings.gradle.kts` — Projeto multi-módulo `BetterLANBroadcasterX` incluindo `:blbx-core`.
- `build.gradle.kts` — Convenções globais (`group = "com.betterlanbroadcasterx"`, `version = "0.1.0-SNAPSHOT"`), compilação Java 17 via `--release 17` com `-Xlint:all`, `-Xlint:-processing`, JARs reproduzíveis (`isPreserveFileTimestamps = false`, `isReproducibleFileOrder = true`), `withSourcesJar()`, JUnit Platform e declaração do plugin Shadow (`apply false`).
- `gradle.properties` — Build cache, execução paralela, configuration cache e UTF-8.
- `gradle/libs.versions.toml` — Version Catalog centralizado com versões verificadas.
- `gradlew`, `gradlew.bat`, `gradle/wrapper/gradle-wrapper.jar`, `gradle/wrapper/gradle-wrapper.properties` — **Gradle Wrapper 9.9.4** oficial com `distributionSha256Sum` verificado.
- `.gitignore` — Regras limpas impedindo commit de `build/`, `.gradle/`, IDEs e arquivos compactados (`.zip`, `.7z`).
- `LICENSE` — Licença **GNU General Public License v3.0 (GPLv3)**.
- `README.md`, `ARCHITECTURE.md` e `PHASE1_REPORT.md` — Documentação em português (Brasil).

### 2.2 Módulo `blbx-core` (`blbx-core/build.gradle.kts` + 22 classes/interfaces/records)
- **Identidade (`com.betterlanbroadcasterx.core`):**
  - `BlbxIdentity.java` — Constantes canônicas (`BetterLANBroadcasterX`, `BLBX`, slogan, `/blb`, aliases `blbx`/`betterlanbroadcaster`, permissão `betterlanbroadcasterx.admin`, `{online}`, `{max}`).
- **Protocolo (`com.betterlanbroadcasterx.core.protocol`):**
  - `LanDiscoveryProtocol.java` — Constantes imutáveis do protocolo (`224.0.2.60`, `4445`, TTL `1`, `1500 ms`, `UTF-8`, marcadores `[MOTD]`/`[/MOTD]`/`[AD]`/`[/AD]`, limite conservador `1400` bytes).
  - `LanBroadcastPacket.java` — Record imutável validado (MOTD não-nulo, porta `1..65535`).
  - `LanPacketCodec.java` — Codec determinístico UTF-8 (codificação com sanitização case-insensitive de marcadores e caracteres C0/DEL, truncamento seguro por code point sem `§` órfão no fim; decodificação estrita rejeitando UTF-8 malformado, portas inválidas, marcadores aninhados ou lixo estrutural).
  - `ProtocolException.java` — Exceção de domínio para violações de protocolo.
- **Configuração (`com.betterlanbroadcasterx.core.config`):**
  - `BroadcastConfig.java` — Record imutável com `Builder` cobrindo todas as configurações planejadas (inclusive `metricsEnabled` para opt-out de bStats).
  - `ConfigValidator.java` — Validação determinística e offline (incluindo `parseServerPort` aceitando `"auto"` e `0..65535`, e validação numérica estrita de IPv4 multicast `224.0.0.0/4` sem DNS).
  - `ConfigStore.java` — Contrato SPI de persistência síncrona e assíncrona (`saveAsync` para segurança futura no Paper/Folia).
  - `ConfigValidationException.java` — Exceção de domínio para configuração inválida.
- **Rede (`com.betterlanbroadcasterx.core.network`):**
  - `NetworkInterfaceDescriptor.java` — Descriptor imutável com suporte a múltiplos IPv4 por NIC e priorização de IPv4 não link-local sobre APIPA (`169.254.x.x`).
  - `NetworkInterfaceProvider.java` — SPI para enumeração de NICs desacoplada do SO.
  - `NetworkInterfaceSelector.java` — Política determinística de seleção `auto`, manual (nome, display name com espaços, qualquer IPv4) e exclusões (`network-interface-exclude`).
  - `NetworkInterfaceSelectionException.java` — Exceção explícita para seleção impossível/excluída/inelegível.
  - `MulticastTransport.java` — Contrato SPI `AutoCloseable` para o futuro motor IPv4 `DatagramChannel`, documentando todas as garantias de concorrência, limpeza e recuperação throttled.
  - `BroadcasterStatus.java` — Snapshot imutável de estado e contadores para leitura sem contenção de locks.
- **Ciclo de Vida (`com.betterlanbroadcasterx.core.lifecycle`):**
  - `BroadcasterState.java` — Enum explícito (`STOPPED`, `STARTING`, `RUNNING`, `STOPPING`, `FAILED`, `SHUTDOWN`).
  - `BroadcasterStateMachine.java` — Máquina de estados lock-free (`AtomicReference`) validando transições legais e bloqueando reinício após `SHUTDOWN`.
  - `BroadcasterLifecycle.java` — Contrato assíncrono (`CompletableFuture`) de ciclo de vida.
- **Placeholders (`com.betterlanbroadcasterx.core.placeholder`):**
  - `PlaceholderContext.java`, `PlaceholderResolver.java`, `CorePlaceholderResolver.java` (substituição single-pass determinística de `{online}` e `{max}`) e `ServerStatusProvider.java` (contrato thread-safe para plataformas).
- **SPI de Plataforma (`com.betterlanbroadcasterx.core.platform`):**
  - `BlbxLogger.java` (com `noop()` para testes), `BlbxScheduler.java`, `ScheduledTaskHandle.java` e `BlbxPlatform.java`.

### 2.3 Suíte de testes automatizados (5 classes JUnit 5)
- `LanPacketCodecTest.java`
- `BroadcastConfigTest.java`
- `NetworkInterfaceSelectorTest.java`
- `BroadcasterStateMachineTest.java`
- `CorePlaceholderResolverTest.java`

---

## 3. O Que Foi Intencionalmente Adiado (Fora do Escopo da Fase 1)

Conforme a autorização da Fase 1, os itens abaixo **não** foram implementados:
- Adaptadores de plataforma: Velocity, Paper, Purpur, Spigot, Folia e BungeeCord (Waterfall permanece fora do escopo oficial).
- Motor multicast completo com `DatagramChannel` IPv4 em rede real.
- Implementação concreta de leitura/gravação YAML (aguardando confirmação da escolha entre BoostedYAML `1.3.8` e SnakeYAML `2.7`).
- Sistema completo de comandos (`/blb`) e sistema completo de internacionalização (18 idiomas).
- Integração opcional com PlaceholderAPI.
- Registro e telemetria bStats.
- Pipelines de CI/CD, GitHub Releases, publicação no Modrinth e deploy em produção.

---

## 4. Dependências e Versões Selecionadas (Todas Verificadas)

Nenhuma versão foi inventada; todas foram verificadas diretamente nos repositórios oficiais (`services.gradle.org`, Maven Central e Gradle Plugin Portal):

| Artefato / Ferramenta | Versão verificada | Escopo no projeto | Origem da verificação |
| :--- | :---: | :--- | :--- |
| **Gradle Wrapper** | `9.9.4` | Build tool (SHA-256 `b2e94884...`) | `services.gradle.org/versions/current` (suporte nativo a JDK 17–25) |
| **`com.gradleup.shadow`** | `9.6.1` | Plugin root (`apply false`; reservado para módulos de plataforma) | Gradle Plugin Portal (`maven-metadata.xml`) |
| **`org.junit:junit-bom`** | `5.14.5` | `testImplementation` (`blbx-core`) | Maven Central (`maven-metadata.xml`, última estável da linha JUnit 5.x) |
| **`org.junit.jupiter:junit-jupiter`** | gerenciada pelo BOM (`5.14.5`) | `testImplementation` (`blbx-core`) | Maven Central |
| **`org.junit.platform:junit-platform-launcher`** | gerenciada pelo BOM (`5.14.5`) | `testRuntimeOnly` (`blbx-core`) | Maven Central |

### Bibliotecas YAML avaliadas (não adicionadas ainda na Fase 1)
- **`dev.dejvokep:boosted-yaml:1.3.8`** (Maven Central): YAML 1.2, preservação nativa de comentários e auto-update de schema, **0 dependências transitivas runtime**, relocação em 1 regra (`dev.dejvokep.boostedyaml`). **Recomendada para Fase 2.**
- **`org.yaml:snakeyaml:2.7`** (Maven Central): YAML 1.1 baixo nível, **0 dependências transitivas runtime**, porém sem preservação nativa de comentários nem auto-updater.

---

## 5. Resultados de Build, Bytecode e Fronteira de Dependências

- **Comando executado:** `.\gradlew.bat clean test build --warning-mode=all --no-daemon`
- **Ambiente de execução:** Oracle JDK `25.0.3` (Windows 10 amd64) com Gradle Wrapper `9.9.4`.
- **Resultado do build:** `BUILD SUCCESSFUL` (exit code `0`, configuration cache armazenado com sucesso).
- **Warnings reportados (`--warning-mode=all` e `-Xlint:all`):** **0 warnings de compilação e 0 warnings de deprecação do Gradle.**
- **Verificação de bytecode (`javap -v` em `LanPacketCodec.class`):**
  - `minor version: 0`
  - `major version: 61` (**Java 17 confirmado**).
- **Verificação de acoplamento do `blbx-core`:**
  - `compileClasspath` e `runtimeClasspath` do `blbx-core` possuem **zero dependências externas** (100% JDK 17 puro).
  - Busca estática em `blbx-core/src/main/java` por imports de Bukkit, Spigot, Paper, Folia, Velocity, BungeeCord, PlaceholderAPI e bStats retornou **0 ocorrências**.

---

## 6. Resultados dos Testes Automatizados (JUnit 5)

Relatórios gerados em `blbx-core/build/test-results/test/`:

| Classe de teste | Executados | Aprovados | Falhas | Erros | Ignorados | Tempo |
| :--- | :---: | :---: | :---: | :---: | :---: | :---: |
| `BroadcastConfigTest` | 34 | 34 | 0 | 0 | 0 | 0,432 s |
| `LanPacketCodecTest` | 28 | 28 | 0 | 0 | 0 | 0,203 s |
| `NetworkInterfaceSelectorTest` | 5 | 5 | 0 | 0 | 0 | 0,039 s |
| `BroadcasterStateMachineTest` | 3 | 3 | 0 | 0 | 0 | 0,013 s |
| `CorePlaceholderResolverTest` | 3 | 3 | 0 | 0 | 0 | 0,025 s |
| **Total** | **73** | **73** | **0** | **0** | **0** | **0,712 s** |

Todos os testes são determinísticos, executam offline e não exigem nenhum servidor Minecraft.

---

## 7. Limitações Conhecidas da Fase 1

1. **`blbx-core` ainda é uma fundação de contratos, protocolo e políticas:** ainda não envia pacotes UDP reais pela rede nem lê/grava arquivos `config.yml` em disco (intencionalmente reservado para a Fase 2).
2. **Testes executados na JVM local (JDK 25.0.3):** o bytecode gerado foi verificado como Java 17 (`major version: 61`) via `--release 17`, mas a execução dos testes em JVMs Java 17 e Java 21 reais ainda não foi rodada localmente (pode ser coberta na matriz de CI em fase posterior).
3. **Sem integração de plataforma ainda:** nenhum JAR de plugin executável em Velocity/Paper/Spigot/Folia/BungeeCord é gerado nesta fase.

---

## 8. Riscos e Recomendações para a Fase 2

### Decisões recomendadas para aprovação antes da Fase 2
1. **Confirmar backend YAML:** Aprovar **BoostedYAML `1.3.8`** (recomendado pela preservação de comentários, auto-update de config e zero transitivas runtime) vs **SnakeYAML `2.7`**.
2. **Definir escopo da Fase 2:** Recomenda-se que a Fase 2 implemente:
   - Motor multicast IPv4 real no `blbx-core` (`DatagramChannel`, `StandardProtocolFamily.INET`, `IP_MULTICAST_IF`, `TTL`, wildcard bind, cache de payload, recuperação throttled, executor dedicado sem bloqueio de lock durante I/O).
   - `ConfigStore` YAML (usando o backend aprovado) + sistema de i18n (18 idiomas + override em disco) + `BlbxCommandProcessor` agnóstico de plataforma.
   - Testes automatizados adicionais cobrindo transporte com doubles/loopback seguro, persistência em diretório temporário (`@TempDir`), i18n e processamento de comandos.
   - Em seguida (Fase 2B ou Fase 3), os primeiros adaptadores da **Onda 1**: `blbx-platform-velocity` e `blbx-platform-paper`.

### Riscos a monitorar na Fase 2
- **Concorrência no motor multicast:** manter a disciplina estabelecida na Fase 1 — nenhuma operação de rede ou enumeração de `NetworkInterface` pode bloquear o lock lido por comandos ou rodar na main/region thread de servidores Paper/Folia.
- **Relocação no Shadow plugin:** ao introduzir a dependência YAML (e futuramente Adventure em Spigot/BungeeCord e bStats nos adaptadores), sempre validar o JAR sombreado com inspeção de entradas (`jar tf`) para garantir zero vazamento de pacotes não relocados.
