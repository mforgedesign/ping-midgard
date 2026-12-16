# Mods Plus Avisos · Community

[Historical builds · Histórico de versões](HISTORY.md)

Minecraft Fabric client for signed mod announcements and updates.

Consulte novidades e atualizações no menu inicial do Minecraft. O cliente verifica a assinatura do catálogo com uma chave pública.

## Build · Compilação

Install JDK 21 and set JAVA_HOME. Run `./gradlew build` (Windows: `gradlew.bat build`). Copy the JAR from `build/libs` to your Fabric 1.21.4 mods folder with Fabric API installed.

Use Java 21 e Fabric API para Minecraft 1.21.4. Baixe o JAR em [Releases](https://github.com/mforgedesign/modsplus-avisos/releases) ou compile com o Gradle Wrapper.

## Network · Rede

Community builds use `-Dmodsplus.site=http://127.0.0.1:8787` by default. Supply a compatible service you trust for online features. No backend or private signing material is included.

Esta edição usa um endereço local de exemplo. Os recursos de rede dependem de um serviço compatível, distribuído separadamente. O JAR é compilado a partir deste código, sem o atualizador injetado pelo site de distribuição.

## Contributing · Contribuições

Open an issue with the version, reproduction steps and expected result. Run the build or tests before submitting a pull request. Relate problemas sem dados pessoais, credenciais ou logs privados.

## Related mod · Outro mod

[Zip Pack Index](https://github.com/mforgedesign/modsplus-avisos/tree/zip-pack-index) lives on its own branch. [Download](https://github.com/mforgedesign/modsplus-avisos/releases/tag/zip-pack-index-v1.0.0-community) · [Histórico](https://github.com/mforgedesign/modsplus-avisos/blob/zip-pack-index/HISTORY.md).
