# Mods Plus · Minecraft 1.21.4

Ten independent Minecraft mods maintained in one repository. Each includes source code, a Gradle build, a Community release and a historical archive.

Dez mods com código-fonte, instruções de compilação e histórico de versões. O Ping de Midgard fica na raiz para preservar o fluxo de compilação existente. Os outros nove ficam em [mods](mods/). Para compilar, entre na pasta do mod e execute o Gradle Wrapper com Java 21.

| Mod | Fabric · Community | Arquivo / Archive | Features |
|---|---|---|---|
| [Ping de Midgard](./README.md) | [1.9.0](https://github.com/mforgedesign/ping-midgard/releases/tag/v1.9.0-community) | [16 JARs](./HISTORY.md) | Location markers for Minecraft 1.21.4 on Fabric |
| [Mods Plus Avisos](mods/modsplus-avisos/README.md) | [1.1.1](https://github.com/mforgedesign/ping-midgard/releases/tag/modsplus-avisos-v1.1.1-community) | [4 JARs](mods/modsplus-avisos/HISTORY.md) | Minecraft Fabric client for signed mod announcements and updates. |
| [Armor Glass](mods/armor-glass/README.md) | [1.2.0](https://github.com/mforgedesign/ping-midgard/releases/tag/armor-glass-v1.2.0-community) | [5 JARs](mods/armor-glass/HISTORY.md) | Translucent player armor for Fabric and custom player models. |
| [Miniatura CPM](mods/miniatura-cpm/README.md) | [1.0.0](https://github.com/mforgedesign/ping-midgard/releases/tag/miniatura-cpm-v1.0.0-community) | [2 JARs](mods/miniatura-cpm/HISTORY.md) | Live player model preview in the Minecraft HUD. |
| [CPM Glow Fix](mods/cpm-glow-fix/README.md) | [1.0.0](https://github.com/mforgedesign/ping-midgard/releases/tag/cpm-glow-fix-v1.0.0-community) | [4 JARs](mods/cpm-glow-fix/HISTORY.md) | Rendering fix for glowing Customizable Player Models parts with shaders. |
| [CPM Hotkeys](mods/cpm-hotkeys/README.md) | [3.4.0](https://github.com/mforgedesign/ping-midgard/releases/tag/cpm-hotkeys-v3.4.0-community) | [25 JARs](mods/cpm-hotkeys/HISTORY.md) | Keyboard shortcuts and model selection for Customizable Player Models. |
| [Efeitos de Midgard](mods/efeitos-midgard/README.md) | [1.0.3](https://github.com/mforgedesign/ping-midgard/releases/tag/efeitos-midgard-v1.0.3-community) | [4 JARs](mods/efeitos-midgard/HISTORY.md) | Visual effects and roleplay animations for Fabric. |
| [Combate de Midgard](mods/combate-midgard/README.md) | [1.0.0](https://github.com/mforgedesign/ping-midgard/releases/tag/combate-midgard-v1.0.0-community) | [2 JARs](mods/combate-midgard/HISTORY.md) | Roleplay abilities for Minecraft Fabric. |
| [Cinema Acer](mods/cinema-acer/README.md) | [0.3.6](https://github.com/mforgedesign/ping-midgard/releases/tag/cinema-acer-v0.3.6-community) | [10 JARs](mods/cinema-acer/HISTORY.md) | Minecraft cinema client with synchronized seating and video playback. |
| [Zip Pack Index](mods/zip-pack-index/README.md) | [1.1.0](https://github.com/mforgedesign/ping-midgard/releases/tag/zip-pack-index-v1.1.0-community) | [4 JARs](mods/zip-pack-index/HISTORY.md) | Index zipped resource packs to avoid repeated scans. |

The 76 archived JARs include Fabric and NeoForge builds preserved on 2026-12-16. File timestamps are not independently verified release dates. Legacy builds can use their original services. Community builds may require separate services or dependencies. See each README before installing.

Os arquivos históricos incluem variantes de plataforma. Consulte os requisitos de cada projeto. A licença MIT cobre o código original. [Créditos e exceções de animações](mods/efeitos-midgard/src/main/resources/assets/efeitosmidgard/ataques/CREDITS.md).

## Ping de Midgard · Community


[Historical builds · Histórico de versões](HISTORY.md)

Location markers for Minecraft 1.21.4 on Fabric. Share a point of interest with other players through a WebSocket relay.

Aponte para um bloco e use a tecla de ping para marcar o local. A sincronização entre jogadores requer um relay compatível.

## Build · Compilação

Install JDK 21 and set JAVA_HOME. Run `./gradlew build` (Windows: `gradlew.bat build`). Copy the JAR from `build/libs` to your Fabric 1.21.4 mods folder with Fabric API installed.

Use Java 21 e Fabric API para Minecraft 1.21.4. Baixe o JAR em [Releases](https://github.com/mforgedesign/ping-midgard/releases) ou compile com o Gradle Wrapper.

## Network · Rede

Community builds use `-Dpingmidgard.worker=ws://127.0.0.1:8787` by default. Supply a compatible service you trust for online features. No backend or private signing material is included.

Esta edição usa um endereço local de exemplo. Os recursos de rede dependem de um serviço compatível, distribuído separadamente. O JAR é compilado a partir deste código, sem o atualizador injetado pelo site de distribuição.

## Contributing · Contribuições

Open an issue with the version, reproduction steps and expected result. Run the build or tests before submitting a pull request. Relate problemas sem dados pessoais, credenciais ou logs privados.
