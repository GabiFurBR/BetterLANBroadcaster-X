<p align="center">
  <img src="assets/blbx-logo.png" alt="BetterLANBroadcasterX Logo" width="140" />
</p>

# BetterLANBroadcasterX (BLBX)

> **One broadcaster. Every platform.**

**BetterLANBroadcasterX (BLBX)** é uma evolução independente e multiplataforma do conceito BetterLANBroadcaster para anunciar servidores e proxies Minecraft na rede local (LAN) utilizando o protocolo nativo de descoberta multicast IPv4 do Minecraft.

Com o BLBX, clientes Minecraft compatíveis na mesma rede local descobrem automaticamente o servidor na tela de **Multiplayer** sem necessidade de digitar IP ou porta manualmente.

---

## Propósito e Protocolo

Todas as plataformas compartilham exatamente a mesma implementação de protocolo no `blbx-core`, preservando compatibilidade de fio (wire compatibility) com o Minecraft vanilla e com o BetterLANBroadcaster original:

- **Transporte:** UDP Multicast IPv4 (`DatagramChannel`)
- **Endereço multicast padrão:** `224.0.2.60`
- **Porta UDP padrão:** `4445`
- **TTL padrão:** `1` (escopo de enlace local)
- **Codificação:** `UTF-8`
- **Formato do pacote:** `[MOTD]<motd>[/MOTD][AD]<port>[/AD]`
- **Intervalo padrão:** `1500 ms`

---

## Arquitetura Multiplataforma (6 Módulos)

| Módulo | Plataformas atendidas | Painel de Controle (`/blb menu`) | Artefato distribuível |
| :--- | :--- | :--- | :--- |
| **`blbx-core`** | Núcleo compartilhado (100% puro Java 17, 0 APIs Minecraft) | Modelo abstrato de 8 seções + `TextControlPanelSessionManager` | `blbx-core-0.1.0-SNAPSHOT.jar` |
| **`blbx-platform-paper`** | **Paper**, **Purpur** e **Folia** *(experimental separado)* | GUI real de 54 slots (Adventure + `BlbxInventoryHolder`) | `BetterLANBroadcasterX-Paper-0.1.0-SNAPSHOT.jar` e `BetterLANBroadcasterX-Paper-Folia-Experimental-0.1.0-SNAPSHOT.jar` |
| **`blbx-platform-bukkit`** | **Spigot** e **Bukkit / CraftBukkit** | GUI real de 54 slots (Bukkit puro, sem Paper/Adventure) | `BetterLANBroadcasterX-Bukkit-Spigot-0.1.0-SNAPSHOT.jar` |
| **`blbx-platform-velocity`** | **Velocity** | Painel interativo/textual em chat (Adventure + fallback numerado) | `BetterLANBroadcasterX-Velocity-0.1.0-SNAPSHOT.jar` |
| **`blbx-platform-bungeecord`** | **BungeeCord** e **Waterfall** *(legado)* | Painel interativo/textual em chat (`TextComponent` + fallback numerado) | `BetterLANBroadcasterX-BungeeCord-0.1.0-SNAPSHOT.jar` |
| **`blbx-platform-sponge`** | **Sponge** (SpongeAPI 10) | Painel interativo/textual em chat (Adventure nativo + fallback numerado) | `BetterLANBroadcasterX-Sponge-0.1.0-SNAPSHOT.jar` |

Para detalhes completos da arquitetura, consulte [ARCHITECTURE.md](ARCHITECTURE.md). Para o relatório completo da expansão multiplataforma, consulte [MULTIPLATFORM_EXPANSION_REPORT.md](MULTIPLATFORM_EXPANSION_REPORT.md).

---

## Matriz de Compatibilidade

> **Baseline de bytecode:** todos os 6 módulos compilam com `--release 17` (**Java 17**, `major version: 61`). O requisito mínimo de Java em runtime segue o maior valor entre Java 17 e o requisito do próprio servidor/proxy Minecraft.

| Plataforma | Minecraft / API verificada | Java mínimo (runtime) | Artefato | Status |
| :--- | :--- | :---: | :--- | :--- |
| **Paper** | API `1.20.4-R0.1-SNAPSHOT` (compatível `1.20.4`–`1.21.11`; homologado em `1.21.11`) | Java 17 (`1.20.4`) / Java 21 (`1.20.5+`) | `BetterLANBroadcasterX-Paper-0.1.0-SNAPSHOT.jar` | Homologação inicial em `1.21.11` |
| **Purpur** | API Paper `1.20.4+` (`1.20.4`–`1.21.x`) | Java 17 (`1.20.4`) / Java 21 (`1.20.5+`) | `BetterLANBroadcasterX-Paper-0.1.0-SNAPSHOT.jar` | Aguardando homologação manual |
| **Folia** | API Paper/Folia `1.20.4+` (homologado inicialmente em `1.21.11`) | Java 17 (`1.20.4`) / Java 21 (`1.20.5+`) | `BetterLANBroadcasterX-Paper-Folia-Experimental-0.1.0-SNAPSHOT.jar` | **Experimental** *(not officially supported or production-certified)* |
| **Spigot** | `spigot-api:1.18.2-R0.1-SNAPSHOT` (`api-version: '1.18'`, compatível `1.18`–`1.21.x`) | Java 17 (`1.18`–`1.20.4`) / Java 21 (`1.20.5+`) | `BetterLANBroadcasterX-Bukkit-Spigot-0.1.0-SNAPSHOT.jar` | Build + testes aprovados; homologação manual pendente |
| **Bukkit / CraftBukkit** | API Bukkit `1.18+` (`1.18`–`1.21.x`) | Java 17 (`1.18`–`1.20.4`) / Java 21 (`1.20.5+`) | `BetterLANBroadcasterX-Bukkit-Spigot-0.1.0-SNAPSHOT.jar` | Build + testes aprovados; homologação manual pendente |
| **Velocity** | `velocity-api:3.4.0` (compatível `3.4.x`–`4.x`; homologado em `4.1.0-SNAPSHOT`) | Java 17 (`3.4.x`) / Java 21 (`3.5+` / `4.x`) | `BetterLANBroadcasterX-Velocity-0.1.0-SNAPSHOT.jar` | Homologação inicial em `4.1.0-SNAPSHOT` |
| **BungeeCord** | `bungeecord-api:1.20-R0.2` (compatível `1.20`–`1.21.x`) | Java 17 (`1.20`) / Java 21 (`1.21+`) | `BetterLANBroadcasterX-BungeeCord-0.1.0-SNAPSHOT.jar` | Build + testes aprovados; homologação manual pendente |
| **Waterfall** | Compatível via `bungeecord-api:1.20-R0.2` (`1.20`–`1.21`) | Java 17 (`1.20`) / Java 21 (`1.21`) | `BetterLANBroadcasterX-BungeeCord-0.1.0-SNAPSHOT.jar` | **Legado** *(EOL pela PaperMC)*; homologação manual pendente |
| **Sponge** | `spongeapi:10.0.0` (MC `1.19.4`) | Java 17 | `BetterLANBroadcasterX-Sponge-0.1.0-SNAPSHOT.jar` | Build + testes aprovados; homologação manual pendente |

*Servidores legados em Java 8/11 (MC `1.8`–`1.16.5`) e SpongeAPI 11–17 (Java 21, MC `1.20.6`–`1.21.x`) não são prometidos neste conjunto de artefatos; veja a análise técnica de estratégia Java em [MULTIPLATFORM_EXPANSION_REPORT.md](MULTIPLATFORM_EXPANSION_REPORT.md).*

---

## Identidade do Projeto

| Propriedade | Valor |
| :--- | :--- |
| **Nome** | BetterLANBroadcasterX (`BLBX`) |
| **Group ID / Pacote raiz** | `com.betterlanbroadcasterx` |
| **Comando principal** | `/blb` |
| **Aliases** | `/blbx`, `/betterlanbroadcaster` |
| **Permissão administrativa** | `betterlanbroadcasterx.admin` |
| **Idiomas embutidos** | 18 idiomas (`pt-BR` padrão em instalações novas; `en-US` fallback obrigatório) |
| **Licença** | GNU General Public License v3.0 (GPLv3) |

---

## Instalação Rápida

1. Escolha o artefato correspondente à sua plataforma na tabela acima e copie-o para a pasta de plugins do servidor/proxy (`plugins/` em Paper, Purpur, Folia, Spigot, Bukkit, Velocity, BungeeCord/Waterfall; `mods/` em SpongeForge/SpongeVanilla conforme loader Sponge).
2. Inicie o servidor/proxy. O BLBX criará automaticamente `config.yml` (com `language: pt-BR`) e `lang/*.yml` no diretório oficial de dados da plataforma.
3. Ajuste `broadcast-enabled: true` ou execute `/blb start` / `/blb menu` com permissão `betterlanbroadcasterx.admin`.

---

## Histórico de Fases e Relatórios

- **Fase 0 — Auditoria e Avaliação Técnica:** [AUDIT_REPORT.md](AUDIT_REPORT.md)
- **Fase 1 — Fundação, Gradle e Core:** [PHASE1_REPORT.md](PHASE1_REPORT.md)
- **Fase 2A — Motor Multicast NIO e Persistência YAML (BoostedYAML 1.3.8):** [PHASE2A_REPORT.md](PHASE2A_REPORT.md)
- **Fase 2B — Administração, 18 Idiomas, Comandos e Control Panel Abstrato:** [PHASE2B_REPORT.md](PHASE2B_REPORT.md)
- **Fase 3A — Paper/Purpur, GUI 54 Slots, Folia Experimental e Correções Pós-Auditoria:** [PHASE3A_REPORT.md](PHASE3A_REPORT.md)
- **Fase 3B — Adaptador Velocity:** [PHASE3B_REPORT.md](PHASE3B_REPORT.md)
- **Fases 3C–3F e 4 — Expansão Multiplataforma (Bukkit/Spigot, BungeeCord/Waterfall, Sponge e Matriz de Versões):** [MULTIPLATFORM_EXPANSION_REPORT.md](MULTIPLATFORM_EXPANSION_REPORT.md)

---

## Como Compilar e Testar

### Requisitos
- **JDK 17 ou superior** (compilado e validado com Oracle JDK 25 produzindo bytecode Java 17 via `--release 17`).
- Utilize o **Gradle Wrapper 9.9.4** incluído no repositório.

### Windows (PowerShell / CMD)
```powershell
.\gradlew.bat clean test build --warning-mode=all --no-daemon --no-build-cache
```

### Linux / macOS
```bash
./gradlew clean test build --warning-mode=all --no-daemon --no-build-cache
```

Os JARs distribuíveis são gerados nas pastas `<modulo>/build/libs/` e todos os artefatos são auditados automaticamente durante `check` (`verifyPaperArtifacts`, `verifyBukkitArtifact`, `verifyVelocityArtifact`, `verifyBungeeArtifact`, `verifySpongeArtifact`).

---

## Licença e Créditos

Distribuído sob a licença **GNU General Public License v3.0** — veja o arquivo [LICENSE](LICENSE).

O BetterLANBroadcasterX é um projeto independente inspirado no trabalho original de **myxxr** (*BetterLANBroadcaster*) e na adaptação para Velocity de **GabiFurBR** (*BetterLANBroadcaster-Velocity*).
