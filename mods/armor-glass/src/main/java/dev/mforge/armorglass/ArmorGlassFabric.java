package dev.mforge.armorglass;

import dev.mforge.armorglass.fix.ArmorFix;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManager;

/** Entrada Fabric: liga os eventos do Fabric à lógica comum (ArmorFix, ArmorGlass). */
public final class ArmorGlassFabric implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		ArmorFix.iniciar();
		ResourceManagerHelper.get(PackType.CLIENT_RESOURCES).registerReloadListener(new SimpleSynchronousResourceReloadListener() {
			@Override
			public ResourceLocation getFabricId() { return ArmorFix.RECARGA; }

			@Override
			public void onResourceManagerReload(ResourceManager manager) { ArmorFix.recarregou(); }
		});
		ArmorGlass.iniciar().forEach(KeyBindingHelper::registerKeyBinding);
		ClientTickEvents.END_CLIENT_TICK.register(ArmorGlass::tick);
		ClientPlayConnectionEvents.JOIN.register((handler, sender, mc) -> ArmorGlass.entrou());
		ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> ArmorGlass.saiu());
	}
}
