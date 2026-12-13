# BetterLANBroadcasterX (BLBX) — Relatório de Conclusão da Fase 2B

> **Fase:** Fase 2B — Sistema de Administração, Internacionalização (18 Idiomas) e Fundação do Painel de Controle
> **Status:** Concluída e validada (`BUILD SUCCESSFUL`, 105/105 testes JUnit 5 aprovados, 0 warnings)
> **Próximo passo:** Aguardando autorização explícita do proprietário antes de iniciar a Fase 3 (adaptadores de plataforma).

---

## 1. Novos Pacotes, Classes e Recursos Criados

Todos os contratos e testes das Fases 1 e 2A foram preservados integralmente. As novas funcionalidades foram adicionadas dentro de `blbx-core` sem nenhuma dependência nova no Gradle e sem qualquer acoplamento a APIs Minecraft:

### 1.1 Internacionalização (`com.betterlanbroadcasterx.core.i18n` + `resources/languages/`)
- `SupportedLocale.java` — Enum com os **18 locales oficiais** (`en-US`, `pt-BR`, `pt-PT`, `es-ES`, `es-MX`, `fr-FR`, `de-DE`, `it-IT`, `nl-NL`, `pl-PL`, `ru-RU`, `uk-UA`, `tr-TR`, `zh-CN`, `zh-TW`, `ja-JP`, `ko-KR`, `id-ID`), padrão `pt-BR`, fallback obrigatório `en-US` e parser flexível aceitando códigos BCP-47 (hífen/underscore, case-insensitive) e aliases curtos legados (`br`, `en`, `zh`, etc.).
- `TranslationService.java`, `YamlTranslationService.java`, `TranslationReloadResult.java`, `TranslationValidationResult.java`.
- `blbx-core/src/main/resources/languages/*.yml` — **18 arquivos YAML embutidos**, todos com exatamente o mesmo conjunto canônico de chaves validado em teste automatizado.

### 1.2 Camada Administrativa Compartilhada (`com.betterlanbroadcasterx.core.admin`)
- `BlbxAdminService.java` e `DefaultBlbxAdminService.java` — Ponto central único para iniciar/parar broadcast (com persistência assíncrona de `broadcast-enabled`), consultar status, recarregar configuração e traduções, aplicar/validar alterações de configuração, gerenciar interfaces/exclusões/idioma e coletar diagnósticos.
- `AdminOperationResult.java`, `InterfaceDiagnostics.java`, `AdminDiagnostics.java`.

### 1.3 Sistema de Comandos Agnóstico (`com.betterlanbroadcasterx.core.command`)
- `BlbxCommandRouter.java` — Roteador, validador, verificador de permissão e gerador de sugestões de tab-completion para as raízes `/blb`, `/blbx` e `/betterlanbroadcaster` e subcomandos `help`, `menu`, `start`, `stop`, `status`, `reload`, `info` e `interfaces`.
- `CommandSender.java`, `CommandContext.java`, `CommandExecutionResult.java`, `SubcommandDefinition.java`, `ControlPanelOpener.java`.
- `PermissionSubject.java` (em `com.betterlanbroadcasterx.core.platform`) — Contrato fino de autorização compartilhado por remetentes de comando e visualizadores do Painel de Controle.

### 1.4 Fundação do Painel de Controle (`com.betterlanbroadcasterx.core.menu`)
- `ControlPanelController.java` — Controlador independente de plataforma para layout estilo baú de **54 slots** com 8 seções e fluxo seguro de edição.
- `MenuSection.java`, `MenuIcon.java`, `MenuActionType.java`, `MenuAction.java`, `MenuEntry.java`, `MenuView.java`, `PendingConfigEdit.java`, `ControlPanelSession.java`, `MenuInteractionResult.java`.

---

## 2. Arquitetura de Comandos e Serviços Compartilhados

- **Lógica 100% compartilhada:** `BlbxCommandRouter` e `ControlPanelController` não acessam `LanBroadcastEngine` nem `YamlConfigStore` diretamente; ambos operam exclusivamente sobre `BlbxAdminService`.
- **Comandos implementados:**
  - `/blbx` (sem argumentos) e `/blbx help`: exibe ajuda localizada com todos os subcomandos em ordem determinística (`LinkedHashMap` imutável).
  - `/blbx menu`: verifica permissão e `sender.supportsGraphicalMenu()`; em remetentes suportados abre `MAIN_DASHBOARD` via `ControlPanelOpener`; em console ou Velocity retorna status `UNSUPPORTED` com mensagem localizada.
  - `/blbx start` / `/blbx stop`: previne inícios/paradas duplicados, opera via `BroadcasterLifecycle` e persiste `broadcast-enabled` de forma não bloqueante (`saveAsync`).
  - `/blbx status`: exibe habilitação automática, estado runtime, multicast (`address:port`, `TTL`), porta anunciada, intervalo, interface configurada, interfaces ativas, contadores e último erro.
  - `/blbx reload`: recarrega e valida `config.yml` antes de aplicar (sem aplicação parcial nem destruição de arquivos malformados), recarrega traduções e reconcilia o broadcaster.
  - `/blbx info`: exibe nome, versão, slogan, protocolo nativo, estado atual e locale ativo (sem inventar dados de plataforma).
  - `/blbx interfaces`: classifica interfaces detectadas como `SELECTED`, `EXCLUDED`, `INELIGIBLE` ou `AVAILABLE`, reportando eventuais erros de seleção.
- **Permissão e Tab-complete:** Todos os comandos e sugestões exigem `betterlanbroadcasterx.admin`. Sugestões são geradas sem I/O bloqueante (incluindo helpers para locales e interfaces já ativas em cache).

---

## 3. Internacionalização: 18 Locales, Proveniência e Overrides Externos

### 3.1 Os 18 locales suportados
1. `en-US` (Fallback obrigatório)
2. `pt-BR` (Locale padrão)
3. `pt-PT`
4. `es-ES`
5. `es-MX`
6. `fr-FR`
7. `de-DE`
8. `it-IT`
9. `nl-NL`
10. `pl-PL`
11. `ru-RU`
12. `uk-UA`
13. `tr-TR`
14. `zh-CN`
15. `zh-TW`
16. `ja-JP`
17. `ko-KR`
18. `id-ID`

### 3.2 Qualidade e proveniência das traduções (transparência)
- Os 18 catálogos YAML em `blbx-core/src/main/resources/languages/` foram **gerados/estruturados para o novo esquema de chaves estáveis do BLBX** (com placeholders nomeados `{state}`, `{port}`, `{interval}`, `{address}`, `{ttl}`, `{error}`, etc., e novas seções de Painel de Controle, diagnósticos e comandos).
- A terminologia técnica de LAN multicast e comandos foi mantida coerente com os arquivos GPLv3 existentes de `BLB-Velocity-Reference` nos idiomas compartilhados (`en`, `br`, `es`, `fr`, `de`, `it`, `nl`, `pl`, `ru`, `uk`, `tr`, `zh`, `ja`, `ko`, `id`), com variantes dedicadas adicionadas para `pt-PT`, `es-MX` e `zh-TW`.
- **Aviso explícito:** Estas traduções **não passaram por revisão linguística humana profissional**; foram verificadas automaticamente quanto à sintaxe YAML válida, paridade de chaves em todos os 18 arquivos e preservação de tokens de placeholders.

### 3.3 Comportamento de overrides externos (`languages/<locale>.yml`)
- Quando configurado com diretório externo (`languagesDirectory`) e `generateMissingFiles = true`, arquivos ausentes são gerados atomicamente a partir dos recursos embutidos sem sobrescrever arquivos existentes.
-Overrides válidos têm precedência por chave; chaves ausentes no override caem em cascata para o recurso embutido do locale → `en-US` → própria chave (nunca lançando exceção).
- Arquivos YAML externos malformados ou com valores não escalares são reportados em `TranslationReloadResult` e `validate(locale)` **sem jamais sobrescrever ou apagar o arquivo do usuário em disco** e **sem interromper o broadcast ativo** (`AtomicReference<CatalogSnapshot>`).

---

## 4. Arquitetura do Painel de Controle, Estratégia Paper e Limitações Velocity

### 4.1 Modelo abstrato de 54 slots
- **8 seções implementadas:** `MAIN_DASHBOARD`, `BROADCASTING`, `GENERAL_SETTINGS`, `NETWORK_SETTINGS`, `MOTD_SETTINGS`, `LANGUAGE_SETTINGS` (exibindo todos os 18 locales), `DIAGNOSTICS` e `INFORMATION`.
- **Fluxo seguro de edição (9 passos):**
  1. Abrir seção → 2. Ler valores atuais → 3. Criar `PendingConfigEdit` → 4. Validar via `BroadcastConfig`/`ConfigValidator` (e sanitização de protocolo no MOTD) → 5. Exibir valor atual vs proposto na barra inferior → 6. Exigir **confirmação explícita** (`SLOT_CONFIRM`) para chaves críticas de rede (`network-interface`, `network-interface-exclude`, `broadcast-port`, `multicast-address`, `multicast-port`, `ttl`) ou permitir cancelamento (`SLOT_CANCEL`) → 7. Aplicar via `BlbxAdminService` → 8. Persistir via `ConfigStore.saveAsync` → 9. Atualizar a `MenuView`.
- **Edição de MOTD neutra:** não pressupõe interface Anvil; solicita entrada de texto (`MenuActionType.REQUEST_TEXT_INPUT`) e valida via `submitTextInput(...)`, mostrando prévia sanitizada (`LanPacketCodec.sanitizeMotd`) antes de salvar.

### 4.2 Estratégia de integração futura (Paper vs Velocity)
- **Futuro adaptador Paper:** mapeará cada `MenuIcon` para um `Material` nativo, renderizará `MenuView` (54 slots, título, lore, destaque) em um `Inventory` Bukkit/Paper, cancelará `InventoryClickEvent` e encaminhará cliques para `ControlPanelController.handleClick(...)`; ao receber `requestsTextInput = true`, coletará texto de forma compatível (chat prompt ou dialog) e chamará `submitTextInput(...)`.
- **Limitação do Velocity:** Velocity não possui inventários estilo baú/Bukkit. O futuro adaptador Velocity retornará `supportsGraphicalMenu() = false` em seu `CommandSender`, usando exclusivamente comandos e feedback em chat sem simular GUIs incompatíveis.

---

## 5. Resultados de Build, Bytecode e Testes Automatizados

### Build e fronteira de dependências
- **Comando executado:** `.\gradlew.bat clean test build --warning-mode=all --no-daemon`
- **Resultado:** `BUILD SUCCESSFUL` (exit code `0`, configuration cache reutilizado).
- **Warnings (`-Xlint:all` + `--warning-mode=all`):** **0 warnings.**
- **Bytecode Java 17 (`javap -v`):** `major version: 61` verificado em `YamlTranslationService`, `DefaultBlbxAdminService`, `BlbxCommandRouter` e `ControlPanelController`.
- **Isolamento do `blbx-core`:** **0 imports** de Bukkit, Spigot, Paper, Folia, Velocity, BungeeCord, PlaceholderAPI ou bStats; dependência runtime inalterada (apenas `dev.dejvokep:boosted-yaml:1.3.8`).
- **Integridade do workspace:** `BLB-Velocity-Reference` e `BLB Archive` intocados; nenhum `.git` criado em `BetterLANBroadcasterX`.

### Suíte JUnit 5 (12 classes — 105 testes)

| Classe de teste | Fase | Executados | Aprovados | Falhas | Erros | Ignorados | Tempo |
| :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: |
| `BroadcastConfigTest` | 1 | 34 | 34 | 0 | 0 | 0 | 0,503 s |
| `LanPacketCodecTest` | 1 | 28 | 28 | 0 | 0 | 0 | 0,149 s |
| `NetworkInterfaceSelectorTest` | 1 | 5 | 5 | 0 | 0 | 0 | 0,056 s |
| `BroadcasterStateMachineTest` | 1 | 3 | 3 | 0 | 0 | 0 | 0,032 s |
| `CorePlaceholderResolverTest` | 1 | 3 | 3 | 0 | 0 | 0 | 0,021 s |
| `YamlConfigStoreTest` | 2A | 7 | 7 | 0 | 0 | 0 | 0,206 s |
| `LanBroadcastEngineTest` | 2A | 6 | 6 | 0 | 0 | 0 | 0,059 s |
| `NioDatagramMulticastTransportTest` | 2A | 2 | 2 | 0 | 0 | 0 | 0,032 s |
| `YamlTranslationServiceTest` | **2B** | 5 | 5 | 0 | 0 | 0 | 0,627 s |
| `DefaultBlbxAdminServiceTest` | **2B** | 4 | 4 | 0 | 0 | 0 | 1,236 s |
| `BlbxCommandRouterTest` | **2B** | 4 | 4 | 0 | 0 | 0 | 0,615 s |
| `ControlPanelControllerTest` | **2B** | 4 | 4 | 0 | 0 | 0 | 0,276 s |
| **Total** | — | **105** | **105** | **0** | **0** | **0** | **3,812 s** |

---

## 6. Limitações Conhecidas

1. **GUI testada apenas em nível de modelo agnóstico:** os testes verificam `ControlPanelController`, slots, navegação, permissões e fluxo de edição em memória; **nenhuma GUI dentro do cliente Minecraft foi renderizada ou testada nesta fase** (isso ocorrerá no adaptador Paper na Fase 3).
2. **Alinhamento de default em `config.yml` vs `TranslationService`:** para preservar integralmente os testes da Fase 1 e Fase 2A sem quebrar contratos já validados, `BroadcastConfig.DEFAULT_LANGUAGE` permanece `"en"` (mapeado para `en-US` via `SupportedLocale.parse`), enquanto `YamlTranslationService` adota `pt-BR` como locale padrão quando nenhum idioma explícito é fornecido. Caso o proprietário deseje que `config.yml` recém-gerado também passe a gravar `language: pt-BR` por padrão, esse ajuste pontual pode ser autorizado na Fase 3.
3. **Sem adaptadores de plataforma ou entrega multicast física validada ainda:** Velocity, Paper/Purpur, Spigot, Folia, BungeeCord, renderização Adventure/MiniMessage, PlaceholderAPI e bStats permanecem fora de escopo até autorização da Fase 3.

---

## 7. Próximos Passos Recomendados (Fase 3)

Com o `blbx-core` agora completo (protocolo, motor multicast NIO, persistência YAML segura, 18 idiomas, serviços administrativos, comandos e modelo do Painel de Controle), recomenda-se para a **Fase 3 (Onda 1 de Plataformas)**:
1. Criar **`blbx-platform-velocity`**: adaptador Velocity 3.4+ (Guice, `SimpleCommand`, Adventure nativo, `supportsGraphicalMenu() = false`, Shadow relocando `dev.dejvokep.boostedyaml`).
2. Criar **`blbx-platform-paper`**: adaptador Paper/Purpur com renderizador nativo do **Painel de Controle de 54 slots** (`Inventory`, `ItemStack`, mapeamento de `MenuIcon`, prompt de texto seguro para MOTD), Adventure nativo e Shadow relocando `dev.dejvokep.boostedyaml`.
3. Validar em servidores reais (Velocity e Paper) a descoberta LAN multicast real (`224.0.2.60:4445`), comandos `/blb`/`/blbx` e a GUI no Paper.

---

*Fim da Fase 2B. Aguardando autorização explícita do proprietário antes de iniciar a Fase 3.*
