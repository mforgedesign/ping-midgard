package cpmhotkeys;

import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudLayerRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.rendering.v1.IdentifiedLayer;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.entity.state.PlayerRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/**
 * The client events this mod hooks, on Fabric. The NeoForge build has its own class with this name and these
 * signatures (pport/neoforge/cpm-hotkeys); everything else is shared.
 */
public final class Plataforma {
    private Plataforma() {}

    public static void registrarTecla(KeyMapping k) {
        KeyBindingHelper.registerKeyBinding(k);
    }

    /** The key a binding is set to now. */
    public static InputConstants.Key tecla(KeyMapping k) {
        return KeyBindingHelper.getBoundKeyOf(k);
    }

    public static void fimTick(Consumer<Minecraft> c) {
        ClientTickEvents.END_CLIENT_TICK.register(c::accept);
    }

    public static void inicioTick(Consumer<Minecraft> c) {
        ClientTickEvents.START_CLIENT_TICK.register(c::accept);
    }

    /** Once, when the client has finished starting. */
    public static void aoIniciar(Runnable r) {
        ClientLifecycleEvents.CLIENT_STARTED.register(mc -> r.run());
    }

    public static void aoEntrar(Runnable r) {
        ClientPlayConnectionEvents.JOIN.register((handler, sender, mc) -> r.run());
    }

    /** On leaving a server, run on the client thread. */
    public static void aoSair(Runnable r) {
        ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> mc.execute(r));
    }

    /** Drawn after the whole HUD. */
    public static void hud(BiConsumer<GuiGraphics, DeltaTracker> c) {
        HudRenderCallback.EVENT.register(c::accept);
    }

    /** A HUD layer under the misc overlays (and so under the hotbar and chat), like the blindness effect. */
    public static void camadaHud(String id, BiConsumer<GuiGraphics, DeltaTracker> c) {
        HudLayerRegistrationCallback.EVENT.register(d -> d.attachLayerBefore(IdentifiedLayer.MISC_OVERLAYS,
                ResourceLocation.fromNamespaceAndPath("cpmhotkeys", id), c::accept));
    }

    public static void camadaJogador(Function<PlayerRenderer, RenderLayer<PlayerRenderState, PlayerModel>> f) {
        LivingEntityFeatureRendererRegistrationCallback.EVENT.register((tipo, r, ajuda, ctx) -> {
            if (r instanceof PlayerRenderer p) {
                ajuda.register(f.apply(p));
            }
        });
    }

    /** Client command {@code /raiz sub}; the action returns the chat feedback, or null for none. */
    public static void comando(String raiz, String sub, Supplier<Component> acao) {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registries) -> dispatcher.register(
                literal(raiz).then(literal(sub).executes(c -> {
                    Component r = acao.get();
                    if (r != null) {
                        c.getSource().sendFeedback(r);
                    }
                    return 1;
                }))));
    }
}
