package cpmhotkeys;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import net.fabricmc.loader.api.FabricLoader;

/**
 * Loader facts with no Minecraft types, safe from mixin plugins and the early updater. The NeoForge build has its
 * own class with this name (pport/neoforge/cpm-hotkeys).
 */
public final class Lancador {
    /** Manifest entry kind of this loader's jar; the Fabric client ignores "jar-neoforge" and the other way round. */
    public static final String TIPO_JAR = "jar";

    private Lancador() {}

    public static Path config() {
        return FabricLoader.getInstance().getConfigDir();
    }

    public static Path jogo() {
        return FabricLoader.getInstance().getGameDir();
    }

    public static boolean carregado(String mod) {
        return FabricLoader.getInstance().isModLoaded(mod);
    }

    public static boolean dev() {
        return FabricLoader.getInstance().isDevelopmentEnvironment();
    }

    public static Optional<String> versao() {
        return FabricLoader.getInstance().getModContainer("cpmhotkeys")
                .map(c -> c.getMetadata().getVersion().getFriendlyString());
    }

    /** Where this mod was loaded from: one jar in a real install, build folders in dev. */
    public static List<Path> origem() {
        return FabricLoader.getInstance().getModContainer("cpmhotkeys").map(m -> m.getOrigin().getPaths()).orElse(List.of());
    }

    /** Fabric opens a mod's jar lazily; open it now, while it still has its name, before the updater renames it. */
    public static void abrirJar() {
        FabricLoader.getInstance().getModContainer("cpmhotkeys").ifPresent(m -> m.getRootPaths());
    }
}
