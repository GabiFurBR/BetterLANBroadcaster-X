# BetterLANBroadcasterX (BLBX)

<p align="center">
  <img src="assets/blbx-logo.png" alt="BetterLANBroadcasterX Logo" width="160" />
</p>

<h3 align="center">One broadcaster. Every platform.</h3>

<p align="center">
  <strong>Uma solução independente e multiplataforma da NeoLabs para descoberta automática de servidores Minecraft na rede local.</strong>
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Version-2.4.0-0EA5E9?style=flat-square" alt="Version 2.4.0" />
  <img src="https://img.shields.io/badge/Java-17+-ED8B00?style=flat-square&logo=openjdk&logoColor=white" alt="Java 17+" />
  <img src="https://img.shields.io/badge/Gradle-9.9.4-02303A?style=flat-square&logo=gradle&logoColor=white" alt="Gradle 9.9.4" />
  <img src="https://img.shields.io/badge/Artifacts-6%20Platforms-8B5CF6?style=flat-square" alt="6 Platform Artifacts" />
  <img src="https://img.shields.io/badge/Modules-7-6366F1?style=flat-square" alt="7 modules" />
  <img src="https://img.shields.io/badge/License-GPL--3.0-blue?style=flat-square" alt="GPL-3.0" />
</p>

<p align="center">
  📖 <strong>Wiki:</strong>
  <a href="https://github.com/GabiFurBR/BetterLANBroadcaster-X/wiki/In%C3%ADcio">Português</a> ·
  <a href="https://github.com/GabiFurBR/BetterLANBroadcaster-X/wiki">English</a>
</p>

<p align="center">
  <img src="assets/cards/banner-pt.png" alt="Sem o BLBX cada jogador digita o endereço. Com o BLBX o servidor aparece sozinho." width="900" />
</p>

---

## Visão geral

**BetterLANBroadcasterX (BLBX)** é uma evolução independente e multiplataforma do conceito BetterLANBroadcaster, desenvolvida para anunciar servidores e proxies Minecraft através do protocolo nativo de descoberta LAN.

Utilizando UDP Multicast IPv4, o BLBX permite que clientes Minecraft compatíveis na mesma rede local encontrem automaticamente um servidor na tela de **Multiplayer**, sem precisar inserir manualmente seu endereço IP ou sua porta.

Desde a versão **2.1.0**, toda a família Bukkit (**Bukkit, CraftBukkit, Spigot, Paper, Purpur e Folia experimental**) foi consolidada em **um único artefato distributável** (`BetterLANBroadcasterX-2.4.0.jar`), eliminando a necessidade de escolher entre JARs diferentes para servidores baseados em Bukkit.

### Principais características

- **Artefato unificado para o ecossistema Bukkit:** um único JAR atende Bukkit, CraftBukkit, Spigot, Paper, Purpur e Folia (experimental), com detecção automática de ambiente e isolamento de bytecode verificado em build.
- **Suporte dedicado a proxies e Sponge:** artefatos independentes para Velocity, BungeeCord/Waterfall e SpongeAPI 10.
- **Mods para Fabric e NeoForge:** mesmos recursos em servidores dedicados com Minecraft 26.1 ou mais novo. Os jogadores não precisam instalar nada.
- **Diagnóstico com `/blb doctor`:** confere o que pode impedir o servidor de aparecer na tela **Multiplayer** (transmissão, interfaces de rede, porta e configurações) e diz como resolver, sem pausar a transmissão.
- **Aviso de atualização:** o console e os administradores são avisados quando sai uma versão nova no Modrinth para o Minecraft do servidor. Nada é baixado automaticamente.
- **Protocolo nativo:** 100% compatível com o mecanismo de descoberta LAN do Minecraft (`224.0.2.60:4445`).
- **Arquitetura modular:** núcleo compartilhado (`blbx-core`) sem nenhuma dependência de APIs Minecraft.
- **Painel administrativo:** GUI real de 54 slots no ecossistema Bukkit (com renderização Adventure RGB automática no Paper/Purpur/Folia e legado no Spigot/Bukkit) e painel interativo por chat nos proxies, Sponge, Fabric e NeoForge.
- **Multicast NIO confiável:** transporte em Java NIO (`DatagramChannel`) com seleção/exclusão de interfaces, detecção automática de placas que aparecem ou voltam (Wi-Fi, VPN), cleanup determinístico e zero bloqueio de threads do servidor.
- **Internacionalização:** 18 idiomas integrados com overrides YAML externos e recarga segura sem interromper broadcasts.

---

## Veja funcionando

O servidor não aparece? O `/blb doctor` diz o motivo e como resolver:

<p align="center">
  <img src="assets/cards/doctor-problem-pt.png" alt="Saída do /blb doctor: o servidor só aceita conexões deste computador, com a solução" width="720" />
</p>

O texto da lista muda com um comando, com cores e valores do servidor:

<p align="center">
  <img src="assets/cards/setmotd-pt.png" alt="/blb setmotd com {server} e {version}, e o texto que aparece na lista" width="720" />
</p>

---

## Qual JAR baixar?

<p>
  <img src="assets/badges/bukkit.svg" alt="Disponível para Bukkit" height="48" />
  <img src="assets/badges/spigot.svg" alt="Disponível para Spigot" height="48" />
  <img src="assets/badges/paper.svg" alt="Disponível para Paper" height="48" />
  <img src="assets/badges/purpur.svg" alt="Disponível para Purpur" height="48" />
  <img src="assets/badges/folia.svg" alt="Disponível para Folia" height="48" />
  <img src="assets/badges/sponge.svg" alt="Disponível para Sponge" height="48" />
  <img src="assets/badges/velocity.svg" alt="Disponível para Velocity" height="48" />
  <img src="assets/badges/bungeecord.svg" alt="Disponível para BungeeCord" height="48" />
  <img src="assets/badges/waterfall.svg" alt="Disponível para Waterfall" height="48" />
  <img src="assets/badges/fabric.svg" alt="Disponível para Fabric" height="48" />
  <img src="assets/badges/neoforge.svg" alt="Disponível para NeoForge" height="48" />
</p>

Escolha o arquivo correspondente ao ecossistema do seu servidor ou proxy:

| Seu servidor / proxy | Artefato para download |
| :--- | :--- |
| **Bukkit, CraftBukkit, Spigot, Paper, Purpur ou Folia (experimental)** | `BetterLANBroadcasterX-2.4.0.jar` |
| **Velocity** | `BetterLANBroadcasterX-Velocity-2.4.0.jar` |
| **BungeeCord ou Waterfall (legado)** | `BetterLANBroadcasterX-Bungee-2.4.0.jar` |
| **Sponge** | `BetterLANBroadcasterX-Sponge-2.4.0.jar` |
| **Fabric** (requer Fabric API) | `BetterLANBroadcasterX-Fabric-2.4.0.jar` |
| **NeoForge** | `BetterLANBroadcasterX-NeoForge-2.4.0.jar` |

> **Biblioteca interna (apenas para desenvolvedores):** `blbx-core-2.4.0.jar` já é empacotado automaticamente dentro de cada JAR de plataforma (com `BoostedYAML` relocado em `com.betterlanbroadcasterx.libs.boostedyaml`). Usuários finais **não** devem instalar `blbx-core`.

---

## Protocolo de descoberta LAN

Todas as plataformas compartilham a mesma implementação de protocolo em `blbx-core`:

| Parâmetro | Valor padrão |
| :--- | :--- |
| Transporte | UDP Multicast IPv4 |
| Implementação | Java NIO (`DatagramChannel`) |
| Endereço multicast | `224.0.2.60` |
| Porta UDP | `4445` |
| TTL | `1` |
| Codificação | UTF-8 |
| Intervalo de transmissão | `1500 ms` |

**Formato do pacote:**

```text
[MOTD]<motd>[/MOTD][AD]<port>[/AD]
```

O TTL padrão de `1` restringe o multicast ao enlace local, preservando o comportamento esperado para descoberta em rede local.

---

## Arquitetura

O BLBX é organizado em **7 módulos Gradle** com fronteiras estritas de dependência:

| Módulo | Plataformas atendidas | Interface administrativa |
| :--- | :--- | :--- |
| `blbx-core` | Núcleo compartilhado (Java 17 puro, 0 APIs Minecraft) | Modelo abstrato de 8 seções e `TextControlPanelSessionManager` |
| `blbx-platform-bukkit` | Bukkit, CraftBukkit, Spigot, Paper, Purpur e Folia (experimental) | GUI de 54 slots (Adventure RGB no Paper/Purpur/Folia; Bukkit legado no Spigot/Bukkit) |
| `blbx-platform-velocity` | Velocity 3.4+ / 4.x | Painel interativo por chat (Adventure) + fallback numerado |
| `blbx-platform-bungeecord` | BungeeCord e Waterfall (legado) | Painel interativo por chat (`TextComponent`) + fallback numerado |
| `blbx-platform-sponge` | SpongeAPI 10 | Painel interativo por chat (Adventure) + fallback numerado |
| `blbx-platform-fabric` | Fabric, Minecraft 26.1+ | Painel interativo por chat + fallback numerado |
| `blbx-platform-neoforge` | NeoForge, Minecraft 26.1+ | Painel interativo por chat + fallback numerado |

Fabric e NeoForge compilam o mesmo código, que fica em `blbx-modded-common/`. Cada módulo só contém a classe de entrada e os metadados do loader.

### Isolamento de compatibilidade no artefato Bukkit unificado

- Todas as classes centrais do módulo `blbx-platform-bukkit` utilizam apenas APIs Bukkit padrão (`api-version: '1.18'`).
- Recursos opcionais de Paper, Adventure e Folia ficam isolados exclusivamente em `com.betterlanbroadcasterx.bukkit.compat.paper` e só são carregados em tempo de execução quando as respectivas classes e métodos existem no servidor.
- A tarefa Gradle `verifyBukkitArtifact` inspeciona o constant pool de todos os arquivos `.class` fora de `compat/paper` e falha o build caso haja qualquer vazamento de referência a `io/papermc/`, `com/destroystokyo/`, `net/kyori/` ou `org/purpurmc/`.

Para detalhes completos dos contratos e fluxos internos, consulte [docs/architecture/ARCHITECTURE.md](docs/architecture/ARCHITECTURE.md).

---

## Matriz de compatibilidade e status do Folia

**Baseline de bytecode:** os plugins compilam com `--release 17` (`major version 61`). Fabric e NeoForge usam Java 25, exigido pelo Minecraft 26.1+. O Java mínimo em execução depende da versão do próprio servidor Minecraft.

| Plataforma | API / versão de referência | Java mínimo | Artefato | Situação |
| :--- | :--- | :--- | :--- | :--- |
| **Paper** | API `1.20.4+` (`api-version: 1.18`); testado em `1.21.11` e `26.2` | 17 / 21 | `BetterLANBroadcasterX-2.4.0.jar` | Testado em servidor real |
| **Purpur** | Compatível via API Paper `1.18+` | 17 / 21 | `BetterLANBroadcasterX-2.4.0.jar` | Testado em servidor real (`1.21.11`) |
| **Spigot** | API Bukkit/Spigot `1.18+` (zero linkage Paper/Adventure) | 17 / 21 | `BetterLANBroadcasterX-2.4.0.jar` | Testado em servidor real (`1.21.11`) |
| **Bukkit / CraftBukkit** | API Bukkit `1.18+` | 17 / 21 | `BetterLANBroadcasterX-2.4.0.jar` | Testado em servidor real (`1.21.11`) |
| **Folia** | `GlobalRegionScheduler`, `EntityScheduler`, `AsyncScheduler` | 17 / 21 | `BetterLANBroadcasterX-2.4.0.jar` | **Experimental** (homologação inicial em `1.21.11`) |
| **Velocity** | `velocity-api:3.4.0`; testado em `4.1.0-SNAPSHOT` | 17 / 21 | `BetterLANBroadcasterX-Velocity-2.4.0.jar` | Testado em servidor real |
| **BungeeCord** | `bungeecord-api:1.20-R0.2` | 17 / 21 | `BetterLANBroadcasterX-Bungee-2.4.0.jar` | Testado em servidor real (`26.1`) |
| **Waterfall** | Compatível via API BungeeCord | 17 / 21 | `BetterLANBroadcasterX-Bungee-2.4.0.jar` | Legado (EOL pela PaperMC) |
| **Sponge** | `spongeapi:10.0.0` (Minecraft `1.19.4+`) | 17 / 21 | `BetterLANBroadcasterX-Sponge-2.4.0.jar` | Testado em servidor real (`1.21.10`) |
| **Fabric** | Fabric Loader `0.18+`, Fabric API, Minecraft `26.1+` | 25 | `BetterLANBroadcasterX-Fabric-2.4.0.jar` | Testado em servidor real (`26.1.2`, `26.2`, `26.3` e `26.4`) |
| **NeoForge** | NeoForge `26.1+` | 25 | `BetterLANBroadcasterX-NeoForge-2.4.0.jar` | Testado em servidor real (`26.1.2`, `26.2`, `26.3` e `26.4` beta) |

### Status do suporte ao Folia

- O artefato unificado `BetterLANBroadcasterX-2.4.0.jar` declara `folia-supported: true` no `plugin.yml` (ignorado por Bukkit, Spigot, Paper e Purpur).
- Quando `io.papermc.paper.threadedregions.RegionizedServer` é detectado em tempo de execução, o BLBX ativa automaticamente `FoliaRegionScheduler`:
  - **Nunca** invoca `Server.getScheduler()` (`BukkitScheduler`), falhando explicitamente caso os schedulers regionais estejam indisponíveis.
  - Operações de jogador, mensagens e abertura/fechamento de inventário são encaminhadas via `EntityScheduler` (`player.getScheduler()`).
  - Operações globais usam `GlobalRegionScheduler`, e todo I/O de rede UDP e persistência YAML roda em worker daemon dedicado fora das threads de região.
  - Entrada de chat para edição de MOTD via `AsyncChatEvent` nunca acessa estado do jogador off-thread, despachando validação e permissões ao `EntityScheduler`.
- **Limitação explícita:** embora o BLBX tenha passado por homologação inicial em **Folia 1.21.11** (inicialização, comandos e captura multicast via Wireshark), testes de carga multi-região prolongados da GUI em produção ainda não foram executados; portanto, o suporte ao Folia permanece classificado como **Experimental**.

### Limitações conhecidas

- Servidores legados que exigem **Java 8 ou Java 11** (ex.: 1.8–1.16) não são suportados por este conjunto de artefatos Java 17. No Sponge, versões acima do Minecraft `1.21.10` ainda não foram testadas.
- O **PlaceholderAPI** funciona no MOTD em Bukkit, Spigot, Paper e Purpur. O anúncio vai para a rede toda, então placeholders que dependem de um jogador não têm valor. No Folia, é preciso uma versão do PlaceholderAPI compatível com ele, e essa combinação ainda não foi testada.
- A telemetria anônima **bStats** existe na família Bukkit, Velocity, BungeeCord/Waterfall e Sponge, e pode ser desligada com `metrics-enabled: false`. No Sponge ela também precisa ser permitida em `config/sponge/metrics.conf`. Fabric e NeoForge não enviam dados.
- Fabric e NeoForge funcionam apenas em servidores dedicados. O acesso aos comandos exige operador de nível 3 ou maior.
- Em proxies (Velocity, BungeeCord/Waterfall), Sponge, Fabric e NeoForge, o painel administrativo opera via interface interativa/numerada em chat, não via inventário gráfico.

---

## Instalação e uso

1. Baixe o JAR correspondente ao seu servidor ou proxy na seção **Qual JAR baixar?**.
2. Coloque o arquivo na pasta de plugins da plataforma (`plugins/`, ou `mods/` no Sponge, Fabric e NeoForge).
3. Inicie o servidor ou proxy. Os arquivos `config.yml` e `lang/*.yml` serão gerados automaticamente. Com `language: auto`, o plugin usa o idioma do sistema ou inglês, se ele não for suportado.
4. Pronto: a transmissão já começa ligada e o servidor aparece na tela **Multiplayer** da rede local. Para desligar, use `/blb stop`.

> **Atualizando da 2.1.0 ou anterior?** Seu `config.yml` é mantido. Se ele tiver `broadcast-enabled: false`, execute `/blb start` uma vez.
>
> **Vindo da 1.x no Velocity?** Na primeira vez que a 2.3.0 liga, ela importa as configurações de `plugins/betterlanbroadcaster/config.yml`. Apague o JAR antigo para o servidor não ser anunciado duas vezes.

O passo a passo de cada plataforma, todas as opções do `config.yml` e a solução de problemas estão na [wiki](https://github.com/GabiFurBR/BetterLANBroadcaster-X/wiki/In%C3%ADcio).

### Comandos e permissões

- **Permissão administrativa:** `betterlanbroadcasterx.admin` (padrão: `op` no Bukkit)
- **Aliases:** `/blb`, `/blbx`, `/betterlanbroadcaster`

| Comando | Descrição |
| :--- | :--- |
| `/blb` ou `/blb help` | Exibe a ajuda organizada por grupos |
| `/blb menu` | Abre o Painel de Controle (GUI 54 slots no Bukkit; chat interativo nas demais plataformas) |
| `/blb start` | Inicia o broadcast LAN e persiste `broadcast-enabled: true` |
| `/blb stop` | Encerra o broadcast LAN, libera sockets e persiste `broadcast-enabled: false` |
| `/blb status` | Mostra estado, porta anunciada, multicast, TTL, interfaces ativas e estatísticas |
| `/blb doctor` | Descobre por que o servidor não aparece na rede local e diz como resolver |
| `/blb interfaces [all]` | Lista as interfaces em uso, disponíveis e excluídas; `all` mostra também as que não podem ser usadas |
| `/blb reload` | Recarrega e valida `config.yml` e traduções sem corromper arquivos inválidos |
| `/blb info` | Exibe versão, protocolo, plataforma e idioma ativo |
| `/blb setmotd <texto>` | Muda o MOTD (aceita `{online}`, `{max}`, `{version}`, `{server}` e cores `&`) |
| `/blb setport <porta\|auto>` | Muda a porta anunciada |
| `/blb setdelay <ms>` | Muda o intervalo entre os anúncios |
| `/blb setinterface <nome\|IP\|auto>` | Escolhe a interface de rede |
| `/blb debug [on\|off]` | Mostra ou muda os logs de depuração |

---

## Compilação e testes (Desenvolvedores)

### Requisitos

- JDK 25, exigido para compilar os módulos Fabric e NeoForge. Os plugins continuam compatíveis com Java 17.
- Gradle Wrapper `9.9.4` incluso no repositório.

### Executar build completo e verificações

**Windows (PowerShell / CMD):**

```powershell
.\gradlew.bat clean test build --warning-mode=all --no-daemon --no-build-cache
```

**Linux / macOS:**

```bash
./gradlew clean test build --warning-mode=all --no-daemon --no-build-cache
```

Os artefatos finais são gerados em `<module>/build/libs/` e validados automaticamente durante `check` pelas tarefas:
- `verifyBukkitArtifact` (inclui validação de isolamento de bytecode para Bukkit/Spigot)
- `verifyVelocityArtifact`
- `verifyBungeeArtifact`
- `verifySpongeArtifact`
- `verifyFabricArtifact`
- `verifyNeoForgeArtifact`

---

## Documentação e histórico técnico

Consulte o índice completo em [docs/README.md](docs/README.md):

- [Arquitetura técnica (ARCHITECTURE.md)](docs/architecture/ARCHITECTURE.md)
- [Auditoria inicial (AUDIT_REPORT.md)](docs/audits/AUDIT_REPORT.md)
- [Relatórios históricos das fases 1 a 4](docs/development/PHASE1_REPORT.md) e [Expansão Multiplataforma](docs/releases/MULTIPLATFORM_EXPANSION_REPORT.md)

---

## Licença e créditos

O BetterLANBroadcasterX é distribuído sob a **GNU General Public License v3.0 (GPLv3)** — consulte [LICENSE](LICENSE).

Projeto independente desenvolvido pela **NeoLabs**, inspirado no trabalho original de **myxxr** (*BetterLANBroadcaster*) e na adaptação Velocity de **GabiFurBR** (*BetterLANBroadcaster-Velocity*).

<p align="center">
  <strong>BetterLANBroadcasterX</strong><br />
  <sub>One broadcaster. Every platform.</sub>
</p>
