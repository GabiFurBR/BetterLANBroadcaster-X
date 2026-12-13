# BetterLANBroadcasterX (BLBX) — Relatório de Conclusão da Fase 2A

> **Fase:** Fase 2A — Motor Runtime Multicast e Persistência YAML
> **Status:** Concluída e validada (`BUILD SUCCESSFUL`, 88/88 testes JUnit 5 aprovados, 0 warnings)
> **Próximo passo:** Aguardando autorização explícita do proprietário antes de iniciar a Fase 2B ou qualquer adaptador de plataforma.

---

## 1. Resumo das Entregas da Fase 2A

Todos os contratos e testes da Fase 1 foram preservados sem reescritas desnecessárias. Sobre a fundação existente, foram implementados exatamente os dois pilares autorizados na Fase 2A dentro de `blbx-core`:

### A. Motor Runtime Multicast IPv4 (`DatagramChannel`)
1. **`JvmNetworkInterfaceProvider`** (`blbx-core/src/main/java/com/betterlanbroadcasterx/core/network/JvmNetworkInterfaceProvider.java`)
   - Implementa `NetworkInterfaceProvider` usando `java.net.NetworkInterface.getNetworkInterfaces()`.
   - Coleta todos os endereços IPv4 não-loopback por NIC e isola `SocketException` individuais para que um adaptador virtual defeituoso não aborte a enumeração completa.
2. **`NioDatagramMulticastTransport`** (`blbx-core/src/main/java/com/betterlanbroadcasterx/core/network/NioDatagramMulticastTransport.java`)
   - Implementa `MulticastTransport` usando Java NIO `DatagramChannel.open(StandardProtocolFamily.INET)`.
   - Configura explicitamente `IP_MULTICAST_TTL` (padrão `1`) e `IP_MULTICAST_IF` por interface selecionada, realizando `bind(new InetSocketAddress(0))` em porta efêmera wildcard (sem `join()` no emissor).
   - Resolve o endereço multicast `224.0.2.60:4445` (ou customizado validado) puramente via `InetAddress.getByAddress(octets)` — **zero consultas DNS**.
   - Mantém estado imutável em `AtomicReference<TransportState>`: `open(...)` cria todos os novos canais antes da troca atômica e fechamento dos antigos, impedindo que uma falha destrua um conjunto ativo. `sendAll(...)` e `activeInterfaces()` são totalmente lock-free.
   - `close()` libera explicitamente todos os canais e agrega eventuais erros secundários com `addSuppressed`.
3. **`DefaultBlbxScheduler`** (`blbx-core/src/main/java/com/betterlanbroadcasterx/core/platform/DefaultBlbxScheduler.java`)
   - Implementação single-thread daemon (`ScheduledThreadPoolExecutor(1)`, thread `"BLBX-Broadcaster"`) com `setRemoveOnCancelPolicy(true)`, `allowCoreThreadTimeOut(true)` (60 s) e `close()` determinístico com `shutdownNow()` + `awaitTermination(2s)`.
4. **`LanBroadcastEngine`** (`blbx-core/src/main/java/com/betterlanbroadcasterx/core/runtime/LanBroadcastEngine.java`)
   - Implementa `BroadcasterLifecycle` orquestrando `LanPacketCodec`, `NetworkInterfaceProvider`, `NetworkInterfaceSelector`, `MulticastTransport`, `ServerStatusProvider`, `PlaceholderResolver`, `BlbxScheduler`, `BroadcasterStateMachine` e `BlbxLogger`.
   - **Sem locks compartilhados durante I/O de rede:** operações `start`, `reconfigure`, `stop`, `shutdown` e ciclos periódicos são serializados sobre o scheduler single-thread; `state()` e `status()` são 100% lock-free (`AtomicReference`), comprovado em teste automatizado com `sendAll()` bloqueado em `CountDownLatch`.
   - **Reconfiguração econômica e segura:** alterações apenas de MOTD/porta/debug não reabrem sockets; alterações de intervalo reagendam sem recriar sockets; alterações de rede só substituem canais se o novo conjunto abrir com sucesso.
   - **Cache de payload UTF-8** por `(online, max, port, motdTemplate)` e **recuperação throttled** após falhas (padrão 5 s, injetável via relógio monotônico para testes determinísticos).
   - **Encerramento determinístico:** `shutdown()` cancela tarefas, fecha o transporte e finaliza o scheduler próprio fora da thread do próprio scheduler (evitando auto-bloqueio em `awaitTermination`).

### B. Persistência YAML Segura (`BoostedYAML 1.3.8`)
1. **Verificação empírica prévia de `dev.dejvokep:boosted-yaml:1.3.8`** (Maven Central):
   - Artefato verificado: `450.917` bytes, SHA-256 `17EE775046240F7D83BA0DE69F79AAF20AD2EE2506928F160BC4407BA550C3AF`.
   - Bytecode: `major version: 52` (**Java 8**, totalmente compatível com Java 17, 21 e 25).
   - Dependências transitivas em runtime: **0** (SnakeYAML Engine já vem embutido e relocado internamente sob `dev.dejvokep.boostedyaml.libs.*`).
   - Multi-Release JAR: contém apenas `META-INF/versions/11/module-info.class`.
   - Requisito de empacotamento futuro (Shadow nos módulos de plataforma): **relocação necessária** (`dev.dejvokep.boostedyaml` → `com.betterlanbroadcasterx.libs.boostedyaml`) + exclusão de `META-INF/versions/*/module-info.class` para evitar conflito com outros plugins que usem BoostedYAML.
   - Declarado em `blbx-core` com escopo `implementation` (não `api`), mantendo a biblioteca encapsulada fora dos contratos públicos do core.
2. **Template padrão:** `blbx-core/src/main/resources/config.yml` (comentado, com todos os defaults compatíveis com o protocolo LAN).
3. **`YamlConfigStore`** (`blbx-core/src/main/java/com/betterlanbroadcasterx/core/config/YamlConfigStore.java`):
   - Implementa `ConfigStore` (`load`, `reload`, `save`, `saveAsync`).
   - Cria `config.yml` padrão comentado automaticamente quando ausente, via escrita atômica.
   - Preserva comentários existentes e chaves customizadas desconhecidas ao salvar atualizações.
   - Suporta `broadcast-port: 0` e `broadcast-port: auto`.
   - **Proteção rigorosa de dados do usuário:** parse via `InputStream` com `createFileIfAbsent=false` e `autoUpdate=false`; YAML malformado, raiz não-mapeada ou valores/tipos inválidos disparam `IOException` ou `ConfigValidationException` **sem jamais sobrescrever ou alterar o arquivo do usuário em disco**.
   - **Escritas atômicas:** gravação completa em arquivo temporário no mesmo diretório + `FileChannel.force(true)` + `Files.move(..., REPLACE_EXISTING, ATOMIC_MOVE)` (com fallback seguro para `REPLACE_EXISTING`), garantindo que arquivos parcialmente escritos nunca fiquem visíveis.
   - **Execução não-bloqueante:** `saveAsync(BroadcastConfig)` executa fora da thread chamadora com `ReentrantLock` exclusivo para I/O de disco (nunca compartilhado com I/O de rede).

---

## 2. Dependências do `blbx-core` Verificadas

Verificado via `.\gradlew.bat :blbx-core:dependencies --configuration runtimeClasspath --no-daemon`:

```text
runtimeClasspath - Runtime classpath of source set 'main'.
\--- dev.dejvokep:boosted-yaml:1.3.8
```

- **Dependências runtime:** apenas `dev.dejvokep:boosted-yaml:1.3.8` (0 transitivas).
- **Dependências de teste:** `org.junit:junit-bom:5.14.5`, `org.junit.jupiter:junit-jupiter`, `org.junit.platform:junit-platform-launcher`.
- **Dependências de APIs Minecraft:** **0** (verificado tanto no grafo Gradle quanto por busca estática de imports em `blbx-core/src/main/java` — 0 ocorrências de Bukkit, Spigot, Paper, Folia, Velocity, BungeeCord, PlaceholderAPI ou bStats).

---

## 3. Resultados de Build e Testes Automatizados

### Build e warnings
- **Comando executado:** `.\gradlew.bat clean test build --warning-mode=all --no-daemon`
- **Resultado:** `BUILD SUCCESSFUL` (exit code `0`, configuration cache armazenado).
- **Warnings (`-Xlint:all` + `--warning-mode=all`):** **0 warnings de compilação e 0 warnings do Gradle.**
- **Bytecode Java 17 verificado (`javap -v`):**
  - `LanBroadcastEngine.class` → `major version: 61`
  - `NioDatagramMulticastTransport.class` → `major version: 61`
  - `YamlConfigStore.class` → `major version: 61`

### Testes JUnit 5 (`blbx-core/build/test-results/test/`)

| Classe de teste | Origem | Executados | Aprovados | Falhas | Erros | Ignorados | Tempo |
| :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: |
| `BroadcastConfigTest` | Fase 1 | 34 | 34 | 0 | 0 | 0 | 0,290 s |
| `LanPacketCodecTest` | Fase 1 | 28 | 28 | 0 | 0 | 0 | 0,093 s |
| `NetworkInterfaceSelectorTest` | Fase 1 | 5 | 5 | 0 | 0 | 0 | 0,018 s |
| `BroadcasterStateMachineTest` | Fase 1 | 3 | 3 | 0 | 0 | 0 | 0,010 s |
| `CorePlaceholderResolverTest` | Fase 1 | 3 | 3 | 0 | 0 | 0 | 0,011 s |
| `YamlConfigStoreTest` | **Fase 2A** | 7 | 7 | 0 | 0 | 0 | 0,226 s |
| `LanBroadcastEngineTest` | **Fase 2A** | 6 | 6 | 0 | 0 | 0 | 0,048 s |
| `NioDatagramMulticastTransportTest` | **Fase 2A** | 2 | 2 | 0 | 0 | 0 | 0,027 s |
| **Total** | — | **88** | **88** | **0** | **0** | **0** | **0,723 s** |

---

## 4. Integridade do Workspace e Diretórios de Referência

- `E:\VSCode\Plugins\BLB-Velocity-Reference`: intocado (`git status --short` vazio).
- `E:\VSCode\Plugins\BLB Archive`: intocado (todos os timestamps preservados).
- `E:\VSCode\Plugins\BetterLANBroadcasterX\.git`: ausente (nenhum repositório Git criado).
- Arquivos anteriores (`AUDIT_REPORT.md`, `PHASE1_REPORT.md`, `LICENSE`) preservados; `README.md` e `ARCHITECTURE.md` atualizados.

---

## 5. Limitações Conhecidas e Itens Não Testados Nesta Fase

1. **Entrega multicast real em rede física (`224.0.2.60:4445`) não foi testada nos testes unitários automatizados:**
   - Propositalmente, a suíte unitária usa dublês controlados (`FakeTransport`, `ManualScheduler`, relógio monotônico simulado) e não depende da existência de uma NIC física multicast-capable, de firewall liberado ou de um cliente Minecraft em LAN.
   - A validação de entrega multicast real de ponta a ponta (pacote recebido por cliente Minecraft na tela Multiplayer) deve ser realizada durante a integração de plataforma nas fases seguintes (Onda 1: Velocity e Paper).
2. **Testes executados apenas em JDK 25.0.3 (compilando com `--release 17`):**
   - O bytecode `major version: 61` (Java 17) foi verificado diretamente, mas a execução dos testes sobre runtimes JDK 17 e JDK 21 ainda não foi validada localmente.
3. **Escopo intencionalmente pendente (Fases 2B+):**
   - Sistema de comandos `/blb`, sistema de internacionalização (18 idiomas + overrides em disco), adaptadores de plataforma (Velocity, Paper/Purpur, Spigot, Folia, BungeeCord), PlaceholderAPI, bStats e CI/CD permanecem fora da Fase 2A.

---

## 6. Recomendações para a Próxima Fase (Fase 2B)

Antes de implementar os primeiros adaptadores de plataforma (Onda 1: Velocity e Paper), recomenda-se uma **Fase 2B** focada no restante da lógica compartilhada em `blbx-core`:
1. **Sistema de internacionalização (`MessageService`)** com os 18 idiomas embutidos (reutilizando o catálogo validado da referência Velocity com branding BLBX), suporte a overrides externos em `<dataDir>/lang/` e substituição single-pass de placeholders (eliminando colisão `{0}`/`{1}`).
2. **Processador agnóstico de comandos (`BlbxCommandProcessor`)** para `/blb` (aliases `/blbx`, `/betterlanbroadcaster`, permissão `betterlanbroadcasterx.admin`, `/blb` sem argumentos exibindo `help`, persistência assíncrona de `broadcast-enabled` em `/blb start`/`stop`, suporte a `displayName` com espaços em `/blb setinterface`, rollback em falha de reconfiguração e autocomplete barato).
3. **Pipeline de formatação de MOTD** (contrato `TextFormatter` no `core` + tradução segura de códigos legados `&` → `§`), preparando a ponte limpa para Adventure MiniMessage nos adaptadores.

---

*Fim da Fase 2A. Aguardando autorização explícita do proprietário antes de iniciar a Fase 2B ou qualquer adaptador de plataforma.*
