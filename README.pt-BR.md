<p align="center">
  <img src="assets/blbx-banner.png" alt="BetterLANBroadcasterX. One broadcaster. Every platform." width="900" />
</p>

<p align="center"><a href="README.md">English</a> · <strong>Português (Brasil)</strong> · <a href="README.zh-CN.md">简体中文</a></p>

<p align="center">
  <a href="https://modrinth.com/plugin/betterlanbroadcaster-x"><img src="assets/badges/modrinth.svg" alt="Disponível no Modrinth" height="48" /></a>
  <a href="https://github.com/GabiFurBR/BetterLANBroadcaster-X/wiki/In%C3%ADcio"><img src="assets/badges/docs.svg" alt="Ler a documentação" height="48" /></a>
</p>

<p align="center">
  <img src="assets/cards/banner-pt.png" alt="Sem o BLBX cada jogador digita o endereço. Com o BLBX o servidor aparece sozinho." width="900" />
</p>

O **BetterLANBroadcasterX (BLBX)** mostra o seu servidor de Minecraft na tela **Multijogador** de todo mundo que está na mesma rede local. Os jogadores não digitam endereço e não instalam nada.

Ele usa a descoberta de LAN do próprio Minecraft, a mesma dos mundos "Abrir em LAN". No Fabric e NeoForge, você também pode usar no seu próprio jogo, nos mundos que abre para a LAN.

## Veja funcionando

O servidor não aparece? O `/blb doctor` diz o motivo e como resolver:

<p align="center">
  <img src="assets/cards/doctor-problem-pt.png" alt="Saída do /blb doctor: o servidor só aceita conexões deste computador, com a solução" width="720" />
</p>

Um comando muda o texto da lista, com cores e valores do servidor:

<p align="center">
  <img src="assets/cards/setmotd-pt.png" alt="/blb setmotd com {server} e {version}, e o texto que aparece na lista" width="720" />
</p>

Sem servidor? No Fabric e NeoForge, o menu do próprio jogo ganha um botão para escolher como o seu mundo é anunciado:

<p align="center">
  <img src="assets/cards/lan-world-pt.png" alt="A tela do BLBX no jogo: anunciar este mundo, texto que aparece na lista, prévia e rede" width="720" />
</p>

## Recursos

- **Um JAR para toda a família Bukkit:** Bukkit, CraftBukkit, Spigot, Paper, Purpur e Folia (experimental).
- **Proxies, Sponge e mods:** Velocity, BungeeCord, Waterfall, Sponge, Fabric e NeoForge têm cada um o seu arquivo.
- **Painel de controle** com `/blb menu`: menu em baú na família Bukkit e menu clicável no chat nas outras plataformas.
- **Placeholders no MOTD:** `{online}`, `{max}`, `{version}` e `{server}` em todas, e também PlaceholderAPI no Bukkit, Spigot, Paper e Purpur.
- **Mundos abertos para LAN** no Fabric e NeoForge: anunciados em todas as suas redes, inclusive VPNs que se comportam como uma LAN, com o texto que você escolher. O Minecraft sozinho usa uma rede só.
- **Placas de rede** escolhidas automaticamente, ou escolhidas e excluídas por você. Placas que aparecem ou voltam, como Wi-Fi e VPN, são detectadas.
- **18 idiomas** incluídos, todos editáveis.
- **Aviso de atualização** para o console e os administradores. Nada é baixado sozinho.

## Qual arquivo baixar?

<p>
  <a href="https://modrinth.com/plugin/betterlanbroadcaster-x/versions?l=bukkit"><img src="assets/badges/bukkit.svg" alt="Disponível para Bukkit" height="48" /></a>
  <a href="https://modrinth.com/plugin/betterlanbroadcaster-x/versions?l=spigot"><img src="assets/badges/spigot.svg" alt="Disponível para Spigot" height="48" /></a>
  <a href="https://modrinth.com/plugin/betterlanbroadcaster-x/versions?l=paper"><img src="assets/badges/paper.svg" alt="Disponível para Paper" height="48" /></a>
  <a href="https://modrinth.com/plugin/betterlanbroadcaster-x/versions?l=purpur"><img src="assets/badges/purpur.svg" alt="Disponível para Purpur" height="48" /></a>
  <a href="https://modrinth.com/plugin/betterlanbroadcaster-x/versions?l=folia"><img src="assets/badges/folia.svg" alt="Disponível para Folia" height="48" /></a>
  <a href="https://modrinth.com/plugin/betterlanbroadcaster-x/versions?l=sponge"><img src="assets/badges/sponge.svg" alt="Disponível para Sponge" height="48" /></a>
  <a href="https://modrinth.com/plugin/betterlanbroadcaster-x/versions?l=velocity"><img src="assets/badges/velocity.svg" alt="Disponível para Velocity" height="48" /></a>
  <a href="https://modrinth.com/plugin/betterlanbroadcaster-x/versions?l=bungeecord"><img src="assets/badges/bungeecord.svg" alt="Disponível para BungeeCord" height="48" /></a>
  <a href="https://modrinth.com/plugin/betterlanbroadcaster-x/versions?l=waterfall"><img src="assets/badges/waterfall.svg" alt="Disponível para Waterfall" height="48" /></a>
  <a href="https://modrinth.com/plugin/betterlanbroadcaster-x/versions?l=fabric"><img src="assets/badges/fabric.svg" alt="Disponível para Fabric" height="48" /></a>
  <a href="https://modrinth.com/plugin/betterlanbroadcaster-x/versions?l=neoforge"><img src="assets/badges/neoforge.svg" alt="Disponível para NeoForge" height="48" /></a>
</p>

Baixe no [Modrinth](https://modrinth.com/plugin/betterlanbroadcaster-x) ou nas [releases do GitHub](https://github.com/GabiFurBR/BetterLANBroadcaster-X/releases). Nos nomes abaixo, `*` é a versão.

| Seu servidor ou proxy | Arquivo | Minecraft | Java |
| :--- | :--- | :--- | :--- |
| Bukkit, CraftBukkit, Spigot, Paper, Purpur, Folia (experimental) | `BetterLANBroadcasterX-*.jar` | 1.18 ou mais novo | 17+ |
| Velocity | `BetterLANBroadcasterX-Velocity-*.jar` | As versões que o seu proxy aceita | 17+ |
| BungeeCord, Waterfall | `BetterLANBroadcasterX-Bungee-*.jar` | As versões que o seu proxy aceita | 17+ |
| Sponge | `BetterLANBroadcasterX-Sponge-*.jar` | 1.19.4 até 1.21.10 | 17+ |
| Fabric (precisa da Fabric API) | `BetterLANBroadcasterX-Fabric-*.jar` | 26.1 ou mais novo | 25 |
| NeoForge | `BetterLANBroadcasterX-NeoForge-*.jar` | 26.1 ou mais novo | 25 |

Os arquivos do Fabric e do NeoForge funcionam em servidores dedicados e no seu próprio jogo.

<details>
<summary><strong>Testado em servidores reais</strong></summary>

| Plataforma | Versões |
| :--- | :--- |
| Paper | 1.21.11 e 26.2 |
| Purpur, Spigot, CraftBukkit, Folia | 1.21.11 |
| Velocity | 4.1.0-SNAPSHOT |
| BungeeCord | 26.1 |
| Waterfall | 26.1 (descontinuado pela PaperMC) |
| Sponge | 1.21.10 |
| Fabric | 26.1.2, 26.2, 26.3 e 26.4 |
| NeoForge | 26.1.2, 26.2, 26.3 e 26.4 beta |

Os mundos abertos para LAN foram testados no jogo de verdade, no Fabric e NeoForge: 26.1, 26.1.2, 26.2, 26.3 e 26.4.1.

As outras versões da tabela anterior devem funcionar, mas não foram testadas. Nem toda versão foi testada de novo a cada lançamento.

</details>

## Instalação

1. Baixe o arquivo do seu servidor ou proxy.
2. Coloque na pasta `plugins`, ou em `mods` no Sponge, Fabric e NeoForge.
3. Ligue o servidor. A transmissão já começa ligada, e ele aparece na tela **Multijogador**. Para desligar, use `/blb stop`.

Em uma rede com proxy, instale o BLBX **só no proxy**.

### Mundos abertos para LAN (Fabric e NeoForge)

1. Coloque o arquivo na pasta `mods` do seu jogo. Seus amigos não precisam dele.
2. Abra o seu mundo, pause e escolha **Abrir em LAN**. No Minecraft 26.3 ou mais novo, escolha **Opções do mundo...**.
3. Clique em **Anúncio na LAN (BLBX)...** para mudar o texto, a rede ou desligar o anúncio.

No Minecraft 26.1, o jogo esconde esse menu enquanto o mundo está aberto, então escolha as opções antes.

> **Atualizando da 2.1.0 ou anterior?** Seu `config.yml` é mantido. Se ele tiver `broadcast-enabled: false`, use `/blb start` uma vez.
>
> **Vindo da 1.x no Velocity?** Na primeira vez que liga, o BLBX importa as configurações de `plugins/betterlanbroadcaster/config.yml`. Apague o JAR antigo para o servidor não ser anunciado duas vezes.

Todas as configurações e a solução de problemas estão na [wiki](https://github.com/GabiFurBR/BetterLANBroadcaster-X/wiki/In%C3%ADcio).

## Comandos

Permissão: `betterlanbroadcasterx.admin`, que os operadores já têm na família Bukkit. No Fabric e NeoForge, operador de nível 3 ou maior. `/blbx` e `/betterlanbroadcaster` também funcionam.

Os comandos são para servidores. Um mundo aberto para LAN é configurado no menu do jogo.

| Comando | O que faz |
| :--- | :--- |
| `/blb help` | Mostra todos os comandos |
| `/blb menu` | Abre o painel de controle |
| `/blb start` | Liga a transmissão e a mantém ligada depois de reiniciar |
| `/blb stop` | Desliga a transmissão e a mantém desligada depois de reiniciar |
| `/blb status` | Mostra o estado, a porta anunciada, as placas em uso e as estatísticas |
| `/blb doctor` | Descobre por que o servidor não aparece e como resolver |
| `/blb interfaces [all]` | Lista as placas de rede; `all` mostra também as que não podem ser usadas |
| `/blb info` | Mostra a versão, a plataforma e o idioma |
| `/blb setmotd <texto>` | Muda o MOTD |
| `/blb setport <porta\|auto>` | Muda a porta anunciada |
| `/blb setdelay <ms>` | Muda o intervalo entre os anúncios |
| `/blb setinterface <nome\|IP\|auto>` | Escolhe a placa de rede |
| `/blb debug [on\|off]` | Mostra ou muda os logs de depuração |
| `/blb reload` | Recarrega a configuração e os idiomas |

## Bom saber

- Funciona na rede local, ou em uma VPN que se comporte como uma. Ele não divulga o seu servidor na internet.
- Somente Minecraft: Java Edition. Servidores que precisam de Java 8 ou 11 não são suportados.
- Para aparecer para quem joga com Forge ou NeoForge, o servidor precisa aceitar conexões em qualquer endereço, o que já é o padrão: `server-ip` vazio, ou `0.0.0.0` no proxy.
- O suporte ao Folia é experimental: ainda não houve testes longos de carga. O PlaceholderAPI no Folia não foi testado.
- O MOTD vai para a rede toda, então placeholders do PlaceholderAPI que dependem de um jogador ficam sem valor.
- As métricas anônimas do [bStats](https://bstats.org) podem ser desligadas com `metrics-enabled: false`. O Sponge também precisa permitir em `config/sponge/metrics.conf`. Fabric e NeoForge não enviam nada.

## Como funciona

A cada 1500 ms, o BLBX envia um pequeno pacote UDP multicast para `224.0.2.60:4445`, onde o Minecraft escuta, e para `[ff75:230::60]:4445`, onde os jogos com Forge e NeoForge escutam. O TTL é 1, então os pacotes não saem da rede local. O conteúdo é:

```text
[MOTD]<motd>[/MOTD][AD]<port>[/AD]
```

## Compilar o código

É preciso ter o JDK 25. Os plugins são compilados para Java 17, e o Gradle Wrapper já vem incluído.

```bash
./gradlew clean build
```

No Windows, use `.\gradlew.bat`. Os arquivos saem em `<módulo>/build/libs/`.

A estrutura do projeto está no [ARCHITECTURE.md](docs/architecture/ARCHITECTURE.md), e os outros documentos técnicos estão em [docs](docs/README.md).

## Licença e créditos

Distribuído sob a [GNU GPL v3.0](LICENSE).

Projeto independente da **NeoLabs**, inspirado no [BetterLANBroadcaster](https://github.com/myxxr/BetterLANBroadcaster) original de **myxxr** e na versão para Velocity de **GabiFurBR**. Os botões das plataformas são baseados no [Devin's Badges](https://github.com/intergrav/devins-badges).

Achou um bug? [Abra uma issue](https://github.com/GabiFurBR/BetterLANBroadcaster-X/issues).
