# BetterLANBroadcasterX (BLBX)

<p align="center">
  <img src="assets/blbx-logo.png" alt="BetterLANBroadcasterX Logo" width="160" />
</p>

<h3 align="center">One broadcaster. Every platform.</h3>

<p align="center">
  <strong>Uma solução independente e multiplataforma para descoberta automática de servidores Minecraft na rede local.</strong>
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Java-17+-ED8B00?style=flat-square&logo=openjdk&logoColor=white" alt="Java 17+" />
  <img src="https://img.shields.io/badge/Gradle-9.9.4-02303A?style=flat-square&logo=gradle&logoColor=white" alt="Gradle 9.9.4" />
  <img src="https://img.shields.io/badge/Platforms-10-8B5CF6?style=flat-square" alt="10 platforms" />
  <img src="https://img.shields.io/badge/Modules-6-6366F1?style=flat-square" alt="6 modules" />
  <img src="https://img.shields.io/badge/License-GPL--3.0-blue?style=flat-square" alt="GPL-3.0" />
</p>

---

## Visão geral

**BetterLANBroadcasterX (BLBX)** é uma evolução independente e multiplataforma do conceito BetterLANBroadcaster, desenvolvida para anunciar servidores e proxies Minecraft através do protocolo nativo de descoberta LAN.

Utilizando UDP Multicast IPv4, o BLBX permite que clientes Minecraft compatíveis na mesma rede local encontrem automaticamente um servidor na tela de **Multiplayer**, sem precisar inserir manualmente seu endereço IP ou sua porta.

O projeto foi desenvolvido com uma arquitetura modular: toda a lógica compartilhada de protocolo, rede, persistência e administração fica centralizada no `blbx-core`, enquanto adaptadores específicos integram o sistema às diferentes plataformas Minecraft.

### Principais características

- **Multiplataforma:** suporte a Paper, Purpur, Folia, Spigot, Bukkit, Velocity, BungeeCord, Waterfall e Sponge.
- **Protocolo nativo:** compatibilidade de comunicação com o mecanismo de descoberta LAN do Minecraft.
- **Arquitetura modular:** núcleo compartilhado e adaptadores independentes por plataforma.
- **Painel administrativo:** interface gráfica em plataformas compatíveis e painel interativo por chat nas demais.
- **Multicast NIO:** transporte de rede implementado com Java NIO.
- **Internacionalização:** 18 idiomas integrados, com suporte a arquivos de tradução.
- **Configuração centralizada:** gerenciamento de parâmetros de transmissão e preferências administrativas.

---

## Protocolo de descoberta LAN

Todas as plataformas utilizam a mesma implementação de protocolo, fornecida pelo `blbx-core`. Isso evita divergências entre adaptadores e preserva a compatibilidade de comunicação com clientes Minecraft.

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

O TTL padrão de `1` restringe o alcance do multicast ao enlace local, conforme o comportamento esperado para descoberta LAN.

---

## Arquitetura

O BLBX é organizado em seis módulos Gradle independentes, com responsabilidades bem definidas.

| Módulo | Plataformas | Interface administrativa |
| :--- | :--- | :--- |
| `blbx-core` | Núcleo compartilhado, Java puro | Modelo abstrato de oito seções e `TextControlPanelSessionManager` |
| `blbx-platform-paper` | Paper, Purpur e Folia experimental | GUI de 54 slots com Adventure |
| `blbx-platform-bukkit` | Spigot, Bukkit e CraftBukkit | GUI de 54 slots com Bukkit puro |
| `blbx-platform-velocity` | Velocity | Painel interativo por chat e fallback numerado |
| `blbx-platform-bungeecord` | BungeeCord e Waterfall | Painel por chat com `TextComponent` |
| `blbx-platform-sponge` | SpongeAPI 10 | Painel por chat com Adventure |

### Princípios arquiteturais

- **Core independente:** o módulo central não depende das APIs de plataformas Minecraft.
- **Implementação compartilhada:** protocolo, transporte, persistência e lógica administrativa são centralizados.
- **Adaptadores isolados:** cada plataforma possui sua própria camada de integração.
- **Compatibilidade controlada:** os artefatos são compilados com bytecode Java 17.
- **Separação de interfaces:** plataformas com suporte a inventários utilizam GUI; as demais utilizam interfaces textuais.

Para entender os componentes e suas responsabilidades em profundidade, consulte [ARCHITECTURE.md](docs/architecture/ARCHITECTURE.md).

---

## Plataformas e compatibilidade

O BLBX possui suporte planejado para diferentes gerações de servidores e proxies Minecraft. A tabela abaixo diferencia versões verificadas, homologações iniciais e plataformas ainda aguardando validação manual.

**Baseline de compilação:** todos os módulos utilizam `--release 17`, produzindo bytecode Java 17 (`major version 61`).

O Java mínimo em execução depende da plataforma e da versão do próprio servidor.

| Plataforma | API / versão de referência | Java mínimo | Situação |
| :--- | :--- | :--- | :--- |
| Paper | API `1.20.4-R0.1-SNAPSHOT`; homologação em `1.21.11` | 17 / 21 | Homologação inicial |
| Purpur | API Paper `1.20.4+` | 17 / 21 | Homologação manual pendente |
| Folia | API Paper/Folia `1.20.4+` | 17 / 21 | Experimental |
| Spigot | `spigot-api:1.18.2-R0.1-SNAPSHOT` | 17 / 21 | Build e testes aprovados |
| Bukkit / CraftBukkit | API Bukkit `1.18+` | 17 / 21 | Build e testes aprovados |
| Velocity | `velocity-api:3.4.0` | 17 / 21 | Homologação inicial em `4.1.0-SNAPSHOT` |
| BungeeCord | `bungeecord-api:1.20-R0.2` | 17 / 21 | Build e testes aprovados |
| Waterfall | Compatibilidade via BungeeCord API | 17 / 21 | Legado; homologação pendente |
| Sponge | `spongeapi:10.0.0` | 17 | Build e testes aprovados |

### Artefatos por plataforma

| Plataforma | Arquivo |
| :--- | :--- |
| Paper / Purpur | `BetterLANBroadcasterX-Paper-0.1.0-SNAPSHOT.jar` |
| Folia | `BetterLANBroadcasterX-Paper-Folia-Experimental-0.1.0-SNAPSHOT.jar` |
| Spigot / Bukkit | `BetterLANBroadcasterX-Bukkit-Spigot-0.1.0-SNAPSHOT.jar` |
| Velocity | `BetterLANBroadcasterX-Velocity-0.1.0-SNAPSHOT.jar` |
| BungeeCord / Waterfall | `BetterLANBroadcasterX-BungeeCord-0.1.0-SNAPSHOT.jar` |
| Sponge | `BetterLANBroadcasterX-Sponge-0.1.0-SNAPSHOT.jar` |
| Core | `blbx-core-0.1.0-SNAPSHOT.jar` |

> **Atenção:** Folia é distribuído separadamente como experimental e não possui certificação de produção. Build e testes automatizados aprovados não significam, por si só, homologação manual em todas as versões.

As versões legadas que exigem Java 8/11 e SpongeAPI 11–17 não fazem parte da compatibilidade prometida por este conjunto de artefatos.

Para detalhes sobre as decisões de compatibilidade e a estratégia de versões Java, consulte [MULTIPLATFORM_EXPANSION_REPORT.md](docs/releases/MULTIPLATFORM_EXPANSION_REPORT.md).

---

## Instalação

1. Identifique a plataforma utilizada pelo seu servidor ou proxy.
2. Escolha o JAR correspondente na tabela de artefatos.
3. Coloque o arquivo no diretório de plugins da plataforma.
4. Inicie o servidor ou proxy.
5. Configure a transmissão conforme necessário.

O BLBX gera automaticamente seus arquivos de configuração e idiomas no diretório de dados da plataforma.

### Configuração inicial

Em instalações novas, o idioma padrão é `pt-BR`.

A transmissão pode ser habilitada de duas maneiras:

- Configurando `broadcast-enabled: true` no `config.yml`.
- Executando `/blb start` com a permissão administrativa necessária.

**Permissão administrativa:**

```text
betterlanbroadcasterx.admin
```

**Comandos:**

| Comando | Descrição |
| :--- | :--- |
| `/blb` | Comando principal |
| `/blb start` | Inicia a transmissão |
| `/blb menu` | Abre o painel administrativo |
| `/blbx` | Alias |
| `/betterlanbroadcaster` | Alias |

Os comandos disponíveis podem variar conforme a plataforma e os recursos de interface suportados.

---

## Compilação e desenvolvimento

O projeto utiliza Gradle e Java, com um núcleo compartilhado e módulos específicos por plataforma.

### Requisitos

- JDK 17 ou superior.
- Gradle Wrapper 9.9.4, incluído no repositório.
- Git para obter o código-fonte.

A compilação foi validada com Oracle JDK 25, gerando bytecode compatível com Java 17 através de `--release 17`.

### Compilar e executar os testes

**Windows — PowerShell / CMD**

```powershell
.\gradlew.bat clean test build --warning-mode=all --no-daemon --no-build-cache
```

**Linux / macOS**

```bash
./gradlew clean test build --warning-mode=all --no-daemon --no-build-cache
```

### Artefatos gerados

Os arquivos JAR são gerados nos diretórios:

```text
<module>/build/libs/
```

Durante a tarefa `check`, o projeto executa verificações automatizadas dos artefatos:

- `verifyPaperArtifacts`
- `verifyBukkitArtifact`
- `verifyVelocityArtifact`
- `verifyBungeeArtifact`
- `verifySpongeArtifact`

---

## Estrutura do projeto

```text
BetterLANBroadcasterX/
│
├── blbx-core/
│   └── src/
│
├── blbx-platform-paper/
│   └── src/
│
├── blbx-platform-bukkit/
│   └── src/
│
├── blbx-platform-velocity/
│   └── src/
│
├── blbx-platform-bungeecord/
│   └── src/
│
├── blbx-platform-sponge/
│   └── src/
│
├── gradle/
├── assets/
│
├── ARCHITECTURE.md
├── AUDIT_REPORT.md
├── MULTIPLATFORM_EXPANSION_REPORT.md
│
├── PHASE1_REPORT.md
├── PHASE2A_REPORT.md
├── PHASE2B_REPORT.md
├── PHASE3A_REPORT.md
├── PHASE3B_REPORT.md
│
├── build.gradle.kts
├── settings.gradle.kts
├── gradle.properties
│
├── gradlew
└── gradlew.bat
```

---

## Documentação e histórico de desenvolvimento

O desenvolvimento do BLBX foi dividido em fases para facilitar auditorias, implementação e validação dos diferentes componentes.

| Fase | Escopo | Documentação |
| :--- | :--- | :--- |
| 0 | Auditoria e avaliação técnica | [AUDIT_REPORT.md](docs/audits/AUDIT_REPORT.md) |
| 1 | Fundação, Gradle e Core | [PHASE1_REPORT.md](docs/development/PHASE1_REPORT.md) |
| 2A | Motor Multicast NIO e persistência YAML | [PHASE2A_REPORT.md](docs/development/PHASE2A_REPORT.md) |
| 2B | Administração, 18 idiomas, comandos e painel abstrato | [PHASE2B_REPORT.md](docs/development/PHASE2B_REPORT.md) |
| 3A | Paper/Purpur, GUI, Folia experimental e correções | [PHASE3A_REPORT.md](docs/development/PHASE3A_REPORT.md) |
| 3B | Adaptador Velocity | [PHASE3B_REPORT.md](docs/development/PHASE3B_REPORT.md) |
| 3C–3F e 4 | Bukkit, BungeeCord, Sponge e expansão multiplataforma | [MULTIPLATFORM_EXPANSION_REPORT.md](docs/releases/MULTIPLATFORM_EXPANSION_REPORT.md) |

Os relatórios representam o histórico técnico de cada etapa. Para informações sobre a arquitetura e o estado atual do projeto, consulte as seções correspondentes deste README e os documentos técnicos específicos.

---

## Identidade do projeto

| Propriedade | Valor |
| :--- | :--- |
| Nome | BetterLANBroadcasterX |
| Abreviação | `BLBX` |
| Group ID | `com.betterlanbroadcasterx` |
| Pacote raiz | `com.betterlanbroadcasterx` |
| Comando principal | `/blb` |
| Permissão administrativa | `betterlanbroadcasterx.admin` |
| Idiomas integrados | 18 |
| Idioma padrão | `pt-BR` |
| Idioma de fallback | `en-US` |
| Licença | GNU General Public License v3.0 |

---

## Licença e créditos

O BetterLANBroadcasterX é distribuído sob os termos da **GNU General Public License v3.0 (GPLv3)**.

Consulte o arquivo [LICENSE](LICENSE) para acessar o texto completo da licença.

O projeto é uma iniciativa independente inspirada no trabalho original de **myxxr**, criador do *BetterLANBroadcaster*, e na adaptação para Velocity desenvolvida por **GabiFurBR**, *BetterLANBroadcaster-Velocity*.

Todos os créditos aos respectivos autores e projetos de referência são reconhecidos.

---

<p align="center">
  <strong>BetterLANBroadcasterX</strong><br />
  <sub>One broadcaster. Every platform.</sub>
</p>