package miniaturacpm;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.HudLayerRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.IdentifiedLayer;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class MiniaturaCpmClient implements ClientModInitializer {
    public static final String MOD_ID = "miniaturacpm";
    public static final Logger LOG = LoggerFactory.getLogger(MOD_ID);

    private static KeyMapping toggleKey;
    private static KeyMapping configKey;

    @Override
    public void onInitializeClient() {
        Config.load();

        toggleKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.miniaturacpm.toggle",
                InputConstants.UNKNOWN.getValue(),
                "key.miniaturacpm.category"));
        configKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.miniaturacpm.config",
                InputConstants.UNKNOWN.getValue(),
                "key.miniaturacpm.category"));

        HudLayerRegistrationCallback.EVENT.register(drawer -> drawer.attachLayerBefore(
                IdentifiedLayer.DEBUG,
                ResourceLocation.fromNamespaceAndPath(MOD_ID, "paperdoll"),
                PaperdollHud::render));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player == null) {
                return;
            }
            while (toggleKey.consumeClick()) {
                Config.enabled = !Config.enabled;
                Config.save();
                client.gui.setOverlayMessage(
                        Component.translatable(Config.enabled ? "message.miniaturacpm.on" : "message.miniaturacpm.off"),
                        false);
            }
            while (configKey.consumeClick()) {
                client.setScreen(new ConfigScreen(client.screen));
            }
        });

        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registries) -> dispatcher.register(
                literal("miniatura")
                        .executes(ctx -> {
                            Minecraft mc = Minecraft.getInstance();
                            mc.execute(() -> mc.setScreen(new ConfigScreen(null)));
                            return 1;
                        })
                        .then(literal("toggle").executes(ctx -> {
                            Config.enabled = !Config.enabled;
                            Config.save();
                            ctx.getSource().sendFeedback(Component.translatable(
                                    Config.enabled ? "message.miniaturacpm.on" : "message.miniaturacpm.off"));
                            return 1;
                        }))
                        .then(literal("status").executes(ctx -> {
                            Minecraft mc = Minecraft.getInstance();
                            CpmStateReader.Status status = CpmStateReader.read(mc.player);
                            ctx.getSource().sendFeedback(Component.translatable(
                                    "message.miniaturacpm.status",
                                    Component.translatable(status.translationKey)));
                            return 1;
                        }))));
    }
}
