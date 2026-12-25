# Cinema Acer · Community

[Historical builds · Histórico de versões](HISTORY.md)

Minecraft cinema client with synchronized seating and video playback.

Cliente de cinema no Minecraft. Serviços de mídia e salas e bibliotecas nativas não incluídos.

### 0.4.1 · Community

Add YouTube playback through the official embedded player with an isolated Chromium profile. Playback requires compatible services. Community endpoints are placeholders and native dependencies are not bundled.

## Build · Compilação

Install JDK 21 and set JAVA_HOME. Run `./gradlew build` (Windows: `gradlew.bat build`). Copy the JAR from `build/libs` to your Fabric 1.21.4 mods folder with Fabric API installed.

Use Java 21 e Fabric API para Minecraft 1.21.4. Baixe o JAR em [Releases](https://github.com/mforgedesign/ping-midgard/releases/tag/cinema-acer-v0.4.1-community) ou compile com o Gradle Wrapper.


This client uses placeholder endpoints. Playback requires compatible room and media services and native libmpv. Review Lib.java before use. The MIT license applies only to original client code.

## Contributing · Contribuições

Open an issue with the version, reproduction steps and expected result. Run the build or tests before submitting a pull request. Relate problemas sem dados pessoais, credenciais ou logs privados.
