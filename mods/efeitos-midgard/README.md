# Efeitos de Midgard · Community

[Historical builds · Histórico de versões](HISTORY.md)

Visual effects and roleplay animations for Fabric.

Efeitos visuais e animações para personagens de Midgard.

## Build · Compilação

Install JDK 21 and set JAVA_HOME. Run `./gradlew build` (Windows: `gradlew.bat build`). Copy the JAR from `build/libs` to your Fabric 1.21.4 mods folder with Fabric API installed.

Use Java 21 e Fabric API para Minecraft 1.21.4. Baixe o JAR em [Releases](https://github.com/mforgedesign/ping-midgard/releases/tag/efeitos-midgard-v1.0.3-community) ou compile com o Gradle Wrapper.


## Dependencies · Dependências

Before building, place the following third-party JARs in libs/ or set MIDGARD_MODS to your local mods directory. Obtenha as dependências separadamente e coloque os JARs em libs/ antes de compilar.

- CustomPlayerModels-Fabric-1.21.4-0.6.27a.jar
- cloth-config-17.0.144-fabric.jar
- emotecraft-fabric-for-MC1.21.4-2.5.8.jar
- iris-fabric-1.8.8+mc1.21.4.jar
- modmenu-13.0.4.jar
- player-animation-lib-fabric-2.0.5+1.21.4.jar
- sodium-fabric-0.6.13+mc1.21.4.jar

Also required in libs/ or EXTRA_MODS: autoridadedomar-1.0.0.jar. These dependencies are not bundled.

Animation assets by Epic Fight and Weapons of Miracles are excluded from the MIT license. [Credits and permissions](src/main/resources/assets/efeitosmidgard/ataques/CREDITS.md).

## Contributing · Contribuições

Open an issue with the version, reproduction steps and expected result. Run the build or tests before submitting a pull request. Relate problemas sem dados pessoais, credenciais ou logs privados.
