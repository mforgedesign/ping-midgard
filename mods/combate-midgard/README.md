# Combate de Midgard · Community

[Historical builds · Histórico de versões](HISTORY.md)

Roleplay abilities for Minecraft Fabric.

Habilidades para personagens de RPG no Minecraft.

## Build · Compilação

Install JDK 21 and set JAVA_HOME. Run `./gradlew build` (Windows: `gradlew.bat build`). Copy the JAR from `build/libs` to your Fabric 1.21.4 mods folder with Fabric API installed.

Use Java 21 e Fabric API para Minecraft 1.21.4. Baixe o JAR em [Releases](https://github.com/mforgedesign/ping-midgard/releases/tag/combate-midgard-v1.0.0-community) ou compile com o Gradle Wrapper.


## Dependencies · Dependências

Before building, place the following third-party JARs in libs/ or set MIDGARD_MODS to your local mods directory. Obtenha as dependências separadamente e coloque os JARs em libs/ antes de compilar.

- CustomPlayerModels-Fabric-1.21.4-0.6.27a.jar
- cloth-config-17.0.144-fabric.jar
- emotecraft-fabric-for-MC1.21.4-2.5.8.jar
- modmenu-13.0.4.jar
- player-animation-lib-fabric-2.0.5+1.21.4.jar

Also required in libs/ or EXTRA_MODS: autoridadedomar-1.0.0.jar and efeitos-midgard-1.0.0.jar. These dependencies are not bundled.

## Contributing · Contribuições

Open an issue with the version, reproduction steps and expected result. Run the build or tests before submitting a pull request. Relate problemas sem dados pessoais, credenciais ou logs privados.
