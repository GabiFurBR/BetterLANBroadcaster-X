# Relatório Consolidado de Expansão Multiplataforma — BetterLANBroadcasterX (BLBX)
## Fases 3C, 3D, 3E, 3F e 4

**Projeto:** BetterLANBroadcasterX (`BLBX`)  
**Identidade:** `com.betterlanbroadcasterx` | Comando `/blb` (`/blbx`, `/betterlanbroadcaster`) | Permissão `betterlanbroadcasterx.admin` | Licença GNU GPL v3.0  
**Status da Entrega:** Todos os **6 módulos**, **7 JARs** (6 artefatos distribuíveis + 1 Core), **5 verificadores automatizados de artefatos** e **171 testes unitários/integração** compilam e passam em uma única execução do Gradle. Pronto para a rodada única de homologação manual pelo proprietário nas plataformas ainda pendentes.

---

## 1. Adaptadores Implementados

| Fase | Módulo | Plataformas | Estratégia |
| :--- | :--- | :--- | :--- |
| **3A (+ A-01..A-03)** | `:blbx-platform-paper` | Paper, Purpur, Folia *(experimental)* | Adaptador Paper/Adventure com GUI 54 slots + scheduler Folia experimental isolado em artefato separado (`shadowJarFoliaExperimental`). |
| **3B** | `:blbx-platform-velocity` | Velocity | Adaptador Velocity 3.4+ (`@Plugin`, `SimpleCommand`, painel interativo/textual em chat, porta real `getBoundAddress()`). |
| **3C / 3D** | `:blbx-platform-bukkit` | Spigot, Bukkit / CraftBukkit | Adaptador Bukkit puro (`spigot-api:1.18.2-R0.1-SNAPSHOT`, sem Paper/Adventure/Folia), GUI 54 slots nativa Bukkit, guarda explícita recusando execução acidental em Folia. |
| **3E** | `:blbx-platform-bungeecord` | BungeeCord, Waterfall *(legado)* | Adaptador único via `bungeecord-api:1.20-R0.2` (Maven Central), `bungee.yml`, `ListenerInfo`, painel interativo/textual `TextComponent` + fallback numerado. |
| **3F** | `:blbx-platform-sponge` | Sponge (SpongeAPI 10) | Adaptador independente via `spongeapi:10.0.0`, `META-INF/sponge_plugins.json`, `Command.Raw`, `StartingEngineEvent<Server>` / `StoppingEngineEvent<Server>`, painel interativo/textual Adventure nativo. |

---

## 2. Arquitetura Final

- **Fronteira absoluta no `blbx-core`:** 100% puro Java 17 (`0` imports de Bukkit, Spigot, Paper, Purpur, Folia, Velocity, BungeeCord, Sponge, PlaceholderAPI ou bStats).
- **Componentes compartilhados promovidos para o `blbx-core` (reduzindo duplicação entre os 5 adaptadores):**
  - `com.betterlanbroadcasterx.core.placeholder.LegacyColorFormatter`: tradução pura Java `&` → `§` e detecção de tags MiniMessage, reutilizada por Paper, Bukkit/Spigot, Velocity, BungeeCord e Sponge.
  - `com.betterlanbroadcasterx.core.menu.TextControlPanelSessionManager`: gerenciador de sessões por `UUID` com indexação numerada, TTL configurável, expiração de prompt de texto e `purgeExpired()`, reutilizado diretamente por BungeeCord e Sponge.
- **Isolamento cruzado validado estaticamente:**
  - `blbx-core`: `0` imports de plataforma.
  - `blbx-platform-paper`: `0` imports de Bukkit-adapter, Velocity, BungeeCord ou Sponge.
  - `blbx-platform-bukkit`: `0` imports de Paper (`io.papermc`), Adventure (`net.kyori`), Velocity, BungeeCord ou Sponge.
  - `blbx-platform-velocity`: `0` imports de Paper, Bukkit, BungeeCord ou Sponge.
  - `blbx-platform-bungeecord`: `0` imports de Paper, Bukkit, Velocity ou Sponge.
  - `blbx-platform-sponge`: `0` imports de Paper, Bukkit, Velocity ou BungeeCord.
- **Protocolo idêntico em todas as plataformas:** IPv4 multicast `224.0.2.60`, porta UDP `4445`, TTL `1`, UTF-8, intervalo padrão `1500 ms`, formato `[MOTD]<motd>[/MOTD][AD]<port>[/AD]`, servido exclusivamente pelo `LanBroadcastEngine` e `LanPacketCodec` do `blbx-core`.

---

## 3. Plataformas Suportadas e 4. Intervalos de Versões (Matriz Fase 4)

| Plataforma | Minecraft / API verificada | Java mínimo (runtime) | Artefato | Status |
| :--- | :--- | :---: | :--- | :--- |
| **Paper** | Compilado contra `paper-api:1.20.4-R0.1-SNAPSHOT` (`api-version: '1.20'`); compatível `1.20.4`–`1.21.11` | Java 17 (`1.20.4`) / Java 21 (`1.20.5+`) | `BetterLANBroadcasterX-Paper-0.1.0-SNAPSHOT.jar` | Homologado inicialmente em `1.21.11` pelo proprietário; revalidação pós-expansão recomendada |
| **Purpur** | Fork Paper `1.20.4`–`1.21.x` (detecção via `PurpurConfig`) | Java 17 (`1.20.4`) / Java 21 (`1.20.5+`) | `BetterLANBroadcasterX-Paper-0.1.0-SNAPSHOT.jar` | Compilado + testado por mock; homologação real pendente |
| **Folia** | API Paper/Folia `1.20.4`–`1.21.11` (`GlobalRegionScheduler`, `EntityScheduler`, `AsyncScheduler`) | Java 17 (`1.20.4`) / Java 21 (`1.20.5+`) | `BetterLANBroadcasterX-Paper-Folia-Experimental-0.1.0-SNAPSHOT.jar` | **Experimental** *(homologação inicial em `1.21.11`; not officially supported or production-certified)* |
| **Spigot** | Compilado contra `spigot-api:1.18.2-R0.1-SNAPSHOT` (`api-version: '1.18'`); compatível `1.18`–`1.21.x` | Java 17 (`1.18`–`1.20.4`) / Java 21 (`1.20.5+`) | `BetterLANBroadcasterX-Bukkit-Spigot-0.1.0-SNAPSHOT.jar` | Compilado + testes aprovados; homologação manual pendente |
| **Bukkit / CraftBukkit** | API Bukkit `1.18+` (`1.18`–`1.21.x`) | Java 17 (`1.18`–`1.20.4`) / Java 21 (`1.20.5+`) | `BetterLANBroadcasterX-Bukkit-Spigot-0.1.0-SNAPSHOT.jar` | Compilado + testes aprovados; homologação manual pendente |
| **Velocity** | Compilado contra `velocity-api:3.4.0` (compatível `3.4.x`–`4.x`) | Java 17 (`3.4.x`) / Java 21 (`3.5+` / `4.x`) | `BetterLANBroadcasterX-Velocity-0.1.0-SNAPSHOT.jar` | Homologado inicialmente em `4.1.0-SNAPSHOT` pelo proprietário; revalidação pós-expansão recomendada |
| **BungeeCord** | Compilado contra `bungeecord-api:1.20-R0.2` (Maven Central); compatível `1.20`–`1.21.x` | Java 17 (`1.20`) / Java 21 (`1.21+`) | `BetterLANBroadcasterX-BungeeCord-0.1.0-SNAPSHOT.jar` | Compilado + testes aprovados; homologação manual pendente |
| **Waterfall** | Compatível via `bungeecord-api:1.20-R0.2` (`1.20`–`1.21`) em artefato único com BungeeCord | Java 17 (`1.20`) / Java 21 (`1.21`) | `BetterLANBroadcasterX-BungeeCord-0.1.0-SNAPSHOT.jar` | **Legado** *(EOL pela PaperMC)*; homologação manual pendente |
| **Sponge** | Compilado contra `spongeapi:10.0.0` (MC `1.19.4`, `org.gradle.jvm.version = 17`) | Java 17 | `BetterLANBroadcasterX-Sponge-0.1.0-SNAPSHOT.jar` | Compilado + testes aprovados; homologação manual pendente |

---

## 5. Requisitos de Java e Estratégia de Compatibilidade

### Verificação empírica de bytecode (`javap -v`)
Todos os 6 módulos compilam com `options.release.set(17)` → **`major version: 61`** (Java 17), compilados no ambiente com Oracle JDK `25.0.3`.

### Análise de versões antigas (Java 8 / Java 11) e gerações SpongeAPI 11+ (Java 21)
1. **Servidores legados Java 8 / 11 (Minecraft `1.8`–`1.16.5`):**
   - `blbx-core` utiliza recursos da linguagem Java 17 (`record`, switch expressions, `List.copyOf`, `String.isBlank`, `Files.readString`) e baseline oficialmente aprovado em Java 17.
   - Criar variantes Java 8 exigiria reescrever praticamente todo o `blbx-core` sem `record`/pattern matching ou manter um fork paralelo de baixa demanda frente ao ecossistema atual (`1.18+` exige Java 17+; `1.20.5+` exige Java 21+). **Decisão técnica:** preservar Java 17 como baseline sem prometer execução em JVMs Java 8/11.
2. **SpongeAPI 11–17 (Minecraft `1.20.6`–`1.21.x`):**
   - Verificado diretamente nos arquivos `.module` oficiais do repositório SpongePowered:
     - `spongeapi:8.2.0` → `jvm = 8`
     - `spongeapi:9.0.0` e `10.0.0` → `jvm = 17`
     - `spongeapi:11.0.0` até `17.0.0` → `jvm = 21`
   - `blbx-platform-sponge` foi compilado contra a última release estável Java 17 (`spongeapi:10.0.0`), declarando `"version": "10.0.0"` em `META-INF/sponge_plugins.json` para não violar a semântica semver do carregador Sponge nem prometer versões não testadas. Caso o proprietário deseje suporte específico a SpongeAPI 12–17 (MC `1.21.x`), um módulo variante `blbx-platform-sponge-api12` com toolchain Java 21 poderá ser criado sem alterar o baseline Java 17 do `blbx-core`.
3. **BungeeCord e Waterfall em um único artefato:**
   - Waterfall é um fork binariamente compatível com a API BungeeCord (`net.md-5:bungeecord-api`). Compilar contra `1.20-R0.2` (release estável no Maven Central) gera bytecode Java 17 compatível tanto com BungeeCord `1.20`–`1.21.x` quanto com builds legados do Waterfall sem necessidade de dois artefatos distintos.

---

## 6. Dependências

| Dependência | Versão | Repositório | Escopo | Motivo |
| :--- | :--- | :--- | :--- | :--- |
| `dev.dejvokep:boosted-yaml` | `1.3.8` | Maven Central | `implementation` (`blbx-core`) — **relocada** nos Shadow JARs para `com.betterlanbroadcasterx.libs.boostedyaml` | Persistência YAML 1.2 com preservação de comentários e 0 transitivas runtime. |
| `io.papermc.paper:paper-api` | `1.20.4-R0.1-SNAPSHOT` | PaperMC | `compileOnly` + `testImplementation` (`blbx-platform-paper`) | API Paper/Purpur/Folia Java 17 (PaperMC publica `paper-api` exclusivamente como `-R0.1-SNAPSHOT`). |
| `org.spigotmc:spigot-api` | `1.18.2-R0.1-SNAPSHOT` | SpigotMC Snapshots | `compileOnly` + `testImplementation` (`blbx-platform-bukkit`) | API Bukkit/Spigot Java 17 (SpigotMC publica `spigot-api` exclusivamente como `-R0.1-SNAPSHOT`). |
| `org.jetbrains:annotations` | `24.1.0` | Maven Central | `compileOnly` + `testCompileOnly` (`blbx-platform-bukkit`) | Elimina avisos `[classfile]` do `javac` referentes a `@Contract` referenciado por `spigot-api:1.18.2`. |
| `com.velocitypowered:velocity-api` | `3.4.0` | PaperMC | `compileOnly` + `annotationProcessor` + `testImplementation` (`blbx-platform-velocity`) | Release estável Java 17 com `@Plugin` processor oficial. |
| `net.md-5:bungeecord-api` | `1.20-R0.2` | Maven Central (+ `libraries.minecraft.net` p/ `brigadier`) | `compileOnly` + `testImplementation` (`blbx-platform-bungeecord`) | Release estável compatível com BungeeCord e Waterfall. |
| `org.spongepowered:spongeapi` | `10.0.0` | SpongePowered | `compileOnly` + `testImplementation` (`blbx-platform-sponge`) | Release estável Java 17 da geração SpongeAPI 10. |
| `org.junit:junit-bom` / `junit-jupiter` | `5.14.5` | Maven Central | `testImplementation` (todos) | Testes automatizados JUnit 5. |
| `org.mockito:mockito-core` | `5.25.0` | Maven Central | `testImplementation` (adaptadores) | Mocks determinísticos sem servidor ativo. |

---

## 7. Testes Executados

Comando executado:

```powershell
.\gradlew.bat clean test build --warning-mode=all --no-daemon --no-build-cache
```

| Módulo | Classes de Teste | Executados | Aprovados | Falhas | Erros | Ignorados | Verificador de Artefato |
| :--- | :---: | :---: | :---: | :---: | :---: | :---: | :--- |
| `:blbx-core` | 13 | 107 | **107** | 0 | 0 | 0 | — |
| `:blbx-platform-paper` | 4 | 33 | **33** | 0 | 0 | 0 | `verifyPaperArtifacts` **PASS** |
| `:blbx-platform-bukkit` | 1 | 5 | **5** | 0 | 0 | 0 | `verifyBukkitArtifact` **PASS** |
| `:blbx-platform-velocity` | 4 | 16 | **16** | 0 | 0 | 0 | `verifyVelocityArtifact` **PASS** |
| `:blbx-platform-bungeecord` | 1 | 5 | **5** | 0 | 0 | 0 | `verifyBungeeArtifact` **PASS** |
| `:blbx-platform-sponge` | 1 | 5 | **5** | 0 | 0 | 0 | `verifySpongeArtifact` **PASS** |
| **Total** | **24** | **171** | **171** | **0** | **0** | **0** | **5 / 5 PASS** |

### Warnings investigados e relatados com transparência
1. **`blbx-platform-bungeecord` (`2` warnings de compilação em produção + `2` em testes):** `[deprecation] ProxyConfig in net.md_5.bungee.api has been deprecated` em `BungeeServerStatusProvider.java` (linhas 38 e 62) e `BungeeAdapterTest.java` (linha 378). **Origem:** a própria API oficial `ProxyServer.getConfig()` do `bungeecord-api:1.20-R0.2` retorna `ProxyConfig`, que o upstream marcou como `@Deprecated` sem oferecer substituto público na mesma assinatura. Não foi suprimido com `@SuppressWarnings` para manter total transparência.
2. **Aviso de agente dinâmico do Mockito no JDK 25 (apenas em tempo de execução dos testes):** `Mockito is currently self-attaching...` / `Sharing is only supported for boot loader classes...`. **Origem:** carregamento dinâmico do `byte-buddy-agent` pelo Mockito `5.25.0` sobre JDK 25; inexistente nos artefatos de produção.
3. **Warnings do Gradle (`--warning-mode=all`):** `0` (Configuration Cache reutilizado com sucesso).

---

## 8. Testes Não Executados (Homologação Manual)

Não houve instância ativa de servidores/proxies reais executada pelo agente durante esta entrega. Os testes automatizados com mocks cobrem contratos, concorrência, rollback e empacotamento, mas **não substituem homologação em servidores reais**.

---

## 9. Artefatos Gerados (Tamanhos e SHA-256)

| Artefato | Caminho Absoluto | Tamanho | Entradas | SHA-256 |
| :--- | :--- | ---: | :---: | :--- |
| **Core** | `E:\VSCode\Plugins\BetterLANBroadcasterX\blbx-core\build\libs\blbx-core-0.1.0-SNAPSHOT.jar` | `195.293 bytes` (`190,72 KB`) | 107 | `21f107010d9fb3208b23de36594e0a71b19398c6c3b68a9f4b0dc745f55f1802` |
| **Paper / Purpur (oficial)** | `E:\VSCode\Plugins\BetterLANBroadcasterX\blbx-platform-paper\build\libs\BetterLANBroadcasterX-Paper-0.1.0-SNAPSHOT.jar` | `708.333 bytes` (`691,73 KB`) | 487 | `d136f84095ca460c35513c8a1a4538bd2a7c462b656c23281e0f3ccab95a6d26` |
| **Folia Experimental** | `E:\VSCode\Plugins\BetterLANBroadcasterX\blbx-platform-paper\build\libs\BetterLANBroadcasterX-Paper-Folia-Experimental-0.1.0-SNAPSHOT.jar` | `708.375 bytes` (`691,77 KB`) | 487 | `65fed569a4e9e830844d823606d57c5266656a68ff050ad3e0785c3fc006b152` |
| **Bukkit / Spigot** | `E:\VSCode\Plugins\BetterLANBroadcasterX\blbx-platform-bukkit\build\libs\BetterLANBroadcasterX-Bukkit-Spigot-0.1.0-SNAPSHOT.jar` | `695.691 bytes` (`679,39 KB`) | 480 | `668a41107cce56085f6435a3eab40f6d10827ecf5e92da6c23a201edbd8a855a` |
| **Velocity** | `E:\VSCode\Plugins\BetterLANBroadcasterX\blbx-platform-velocity\build\libs\BetterLANBroadcasterX-Velocity-0.1.0-SNAPSHOT.jar` | `693.218 bytes` (`676,97 KB`) | 476 | `518d3d81c61d4c87176e601a4121c9ed0bfcbf7535b5936903ab161bcfeb3738` |
| **BungeeCord / Waterfall** | `E:\VSCode\Plugins\BetterLANBroadcasterX\blbx-platform-bungeecord\build\libs\BetterLANBroadcasterX-BungeeCord-0.1.0-SNAPSHOT.jar` | `686.080 bytes` (`670,00 KB`) | 473 | `3ccdff87da899fd072a1cb04201a896fdc215c6735ad862c6a9a829ab365681d` |
| **Sponge (API 10)** | `E:\VSCode\Plugins\BetterLANBroadcasterX\blbx-platform-sponge\build\libs\BetterLANBroadcasterX-Sponge-0.1.0-SNAPSHOT.jar` | `692.520 bytes` (`676,29 KB`) | 474 | `2fb647a89ba0722253ac1a0201ef92c6ed999bf1fd8c7b5793e6f56bdb6a7889` |

Em **todos os 6 Shadow JARs distribuíveis**, foi verificado automaticamente:
- `292` classes BoostedYAML relocadas em `com/betterlanbroadcasterx/libs/boostedyaml/`
- `0` classes não-relocadas em `dev/dejvokep/`
- `0` classes de API de servidor/proxy empacotadas (`org/bukkit`, `org/spigotmc`, `io/papermc`, `com/velocitypowered`, `net/md_5`, `org/spongepowered`, `net/kyori`)
- `18` arquivos de idiomas em `languages/*.yml`
- `0` assinaturas `META-INF/*.SF|DSA|RSA`, `0` entradas `META-INF/maven/**` e `0` entradas duplicadas.

---

## 10. Limitações

1. **SpongeAPI 11–17 (MC `1.20.6`–`1.21.x`, Java 21):** o artefato atual declara `spongeapi: 10.0.0` (MC `1.19.4`, Java 17). Suporte formal a SpongeAPI 12+ em MC `1.21.x` requer uma variante dedicada compilada com Java 21 e validada contra o carregador Sponge daquela geração.
2. **Servidores Java 8/11 (MC `1.8`–`1.16.5`):** fora do escopo do baseline Java 17.
3. **MiniMessage em Bukkit/Spigot e BungeeCord:** como esses servidores/proxies não embarcam Kyori Adventure nativamente, os adaptadores Bukkit/Spigot e BungeeCord suportam `{online}`, `{max}` e códigos de cor legacy `&` sem sombrear Adventure desnecessariamente (Paper, Velocity e Sponge suportam ambos: MiniMessage + `&`).
4. **Folia:** permanece em status **Experimental — not officially supported or production-certified**, em JAR separado.
5. **Waterfall:** projeto oficialmente arquivado/EOL pela PaperMC; mantido como compatibilidade **Legado** via artefato BungeeCord.

---

## 11. Pendências para a Rodada Única de Homologação Manual

| Plataforma | O que validar na homologação manual |
| :--- | :--- |
| **Spigot / CraftBukkit (`1.18`–`1.21.x`)** | Carregamento de `BetterLANBroadcasterX-Bukkit-Spigot-0.1.0-SNAPSHOT.jar`, geração de `config.yml` (`pt-BR`) e `lang/*.yml`, `/blb`, `/blbx`, `/betterlanbroadcaster`, GUI de 54 slots (proteção contra shift-click/drag/hotbar), edição de MOTD via chat, `/blb start`/`stop`/`reload`, descoberta LAN e `/stop` limpo. |
| **Purpur (`1.20.4`–`1.21.x`)** | Carregamento de `BetterLANBroadcasterX-Paper-0.1.0-SNAPSHOT.jar`, detecção de `Purpur` no log e seção `INFORMATION`, GUI de 54 slots e descoberta LAN. |
| **BungeeCord e Waterfall (`1.20`–`1.21.x`)** | Carregamento de `BetterLANBroadcasterX-BungeeCord-0.1.0-SNAPSHOT.jar`, detecção da porta real do `ListenerInfo`, comandos no console e jogador, painel interativo `/blb menu` (cliques + fallback `/blb menu <n>` + `/blb menu motd <texto>`), desconexão limpando sessão e descoberta LAN do proxy. |
| **Sponge (SpongeVanilla / SpongeForge API 10 — MC `1.19.4`)** | Carregamento via `META-INF/sponge_plugins.json`, comandos `/blb`/`/blbx`/`/betterlanbroadcaster`, painel Adventure `/blb menu`, `Server.boundAddress()`, desconexão e desligamento limpo. |
| **Paper `1.21.11`, Folia `1.21.11` (experimental) e Velocity `4.1.0-SNAPSHOT`** | Revalidação rápida pós-refatoração do `LegacyColorFormatter` compartilhado e novos JARs (verificando Wireshark / tela Multiplayer LAN). |
