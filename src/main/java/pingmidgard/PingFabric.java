package pingmidgard;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;

/** Entrada Fabric: liga os eventos do Fabric API à lógica comum de {@link PingMod}. */
public final class PingFabric implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        PingMod.iniciar().forEach(KeyBindingHelper::registerKeyBinding);
        ClientTickEvents.END_CLIENT_TICK.register(PingMod::tick);
        ClientPlayConnectionEvents.JOIN.register((handler, sender, mc) ->
                PingMod.entrou(mc, handler.getConnection().getRemoteAddress()));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> PingMod.saiu());
        if (Marcas.JM) net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(c -> JMapa.tick());
        WorldRenderEvents.LAST.register(ctx -> Marcas.desenhar(ctx.camera(),
                ctx.tickCounter().getGameTimeDeltaPartialTick(false), ctx.positionMatrix()));
        net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback.EVENT.register((g, delta) -> Marcas.bordas(g, delta.getGameTimeDeltaPartialTick(false)));
        WorldRenderEvents.LAST.register(ctx -> Cegos.desenhar(ctx.camera(),
                ctx.tickCounter().getGameTimeDeltaPartialTick(false), ctx.positionMatrix()));
    }
}
