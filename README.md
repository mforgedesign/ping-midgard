# Ping de Midgard · Community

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
