package dev.mforge.armorglass;

import java.nio.file.Path;

import net.fabricmc.loader.api.FabricLoader;

/** O que muda entre Fabric e NeoForge. A versão NeoForge (mesmo nome) fica em pport/neoforge/armor-glass. */
public final class Plataforma {
	private Plataforma() {}

	public static Path config() { return FabricLoader.getInstance().getConfigDir(); }

	public static boolean carregado(String mod) { return FabricLoader.getInstance().isModLoaded(mod); }
}
