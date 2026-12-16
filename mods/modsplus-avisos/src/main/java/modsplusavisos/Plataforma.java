package modsplusavisos;

import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.entrypoint.EntrypointContainer;
import net.fabricmc.loader.api.entrypoint.PreLaunchEntrypoint;
import net.fabricmc.loader.api.metadata.ModOrigin;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** O que muda entre Fabric e NeoForge. A versão NeoForge (mesmo nome) fica em pport/neoforge/modsplus-avisos. */
final class Plataforma {
    private Plataforma() { }

    /** Sufixo dos manifestos do site: o Fabric usa catalogo.json, o NeoForge catalogo-neoforge.json. */
    static final String SUFIXO = "";

    static Path config() { return FabricLoader.getInstance().getConfigDir(); }

    static Path jogo() { return FabricLoader.getInstance().getGameDir(); }

    static boolean carregado(String mod) { return FabricLoader.getInstance().isModLoaded(mod); }

    static Optional<String> versao(String mod) {
        return FabricLoader.getInstance().getModContainer(mod).map(m -> m.getMetadata().getVersion().getFriendlyString());
    }

    static Optional<String> nome(String mod) {
        return FabricLoader.getInstance().getModContainer(mod).map(m -> m.getMetadata().getName());
    }

    /** O jar do mod, ou null (ambiente de dev, pasta de classes). */
    static Path jarDoMod(String mod) {
        ModContainer eu = FabricLoader.getInstance().getModContainer(mod).orElse(null);
        if (eu == null || eu.getOrigin().getKind() != ModOrigin.Kind.PATH) return null;
        return eu.getOrigin().getPaths().get(0);
    }

    /** id do mod -> classe Atualizador do Mods Plus (registrada como preLaunch). */
    static Map<String, Class<?>> atualizadores() {
        Map<String, Class<?>> m = new HashMap<>();
        for (EntrypointContainer<PreLaunchEntrypoint> e
                : FabricLoader.getInstance().getEntrypointContainers("preLaunch", PreLaunchEntrypoint.class)) {
            try {
                Class<?> k = e.getEntrypoint().getClass();
                if (k.getSimpleName().equals("Atualizador")) m.put(e.getProvider().getMetadata().getId(), k);
            } catch (Throwable ignored) { }
        }
        return m;
    }

    static List<AbstractWidget> botoes(Screen screen) { return Screens.getButtons(screen); }
}
