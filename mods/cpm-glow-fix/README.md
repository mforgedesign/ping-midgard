# CPM Glow Fix · Community

[Historical builds · Histórico de versões](HISTORY.md)

Rendering fix for glowing Customizable Player Models parts with shaders.

Mantém o brilho do modelo CPM com shaders.

## Build · Compilação

Install JDK 21 and set JAVA_HOME. Run `./gradlew build` (Windows: `gradlew.bat build`). Copy the JAR from `build/libs` to your Fabric 1.21.4 mods folder with Fabric API installed.

Use Java 21 e Fabric API para Minecraft 1.21.4. Baixe o JAR em [Releases](https://github.com/mforgedesign/ping-midgard/releases/tag/cpm-glow-fix-v1.0.0-community) ou compile com o Gradle Wrapper.


## Dependencies · Dependências

Before building, place the following third-party JARs in libs/ or set MIDGARD_MODS to your local mods directory. Obtenha as dependências separadamente e coloque os JARs em libs/ antes de compilar.

- CustomPlayerModels-Fabric-1.21.4-0.6.27a.jar
- iris-fabric-1.8.8+mc1.21.4.jar
- sodium-fabric-0.6.13+mc1.21.4.jar

## Contributing · Contribuições

Open an issue with the version, reproduction steps and expected result. Run the build or tests before submitting a pull request. Relate problemas sem dados pessoais, credenciais ou logs privados.
