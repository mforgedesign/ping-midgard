package cpmglowfix;

import net.fabricmc.loader.api.FabricLoader;

/** O que muda entre Fabric e NeoForge. A versão NeoForge tem o mesmo nome em pport/neoforge/cpm-glowfix. */
final class Plataforma {
	private Plataforma() {}

	static boolean modCarregado(String id) {
		return FabricLoader.getInstance().isModLoaded(id);
	}
}
