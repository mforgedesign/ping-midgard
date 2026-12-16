package miniaturacpm;

import com.mojang.blaze3d.platform.Lighting;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;

/**
 * Renders a live miniature of the local player in the bottom-right corner using Minecraft's real
 * EntityRenderDispatcher, so CPM models, vanilla skins, CPM gestures, and Emotecraft emotes stay
 * 100% synchronized with what is actually loaded on the player.
 */
public final class PaperdollHud {
    private static boolean rendering;

    private PaperdollHud() {}

    public static boolean isRendering() {
        return rendering;
    }

    public static void render(GuiGraphics graphics, DeltaTracker deltaTracker) {
        if (!Config.enabled) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.options.hideGui) {
            return;
        }
        if (mc.screen != null) {
            // ConfigScreen draws its own foreground preview; only keep HUD active over ChatScreen if enabled.
            if (!(Config.showInChat && mc.screen instanceof ChatScreen)) {
                return;
            }
        }
        drawBox(graphics, deltaTracker);
    }

    public static void drawBox(GuiGraphics graphics, DeltaTracker deltaTracker) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null) {
            return;
        }
        EntityRenderDispatcher dispatcher = mc.getEntityRenderDispatcher();
        if (dispatcher.camera == null) {
            return;
        }

        int sw = graphics.guiWidth();
        int sh = graphics.guiHeight();
        int w = Math.min(Config.width, Math.max(24, sw - 4));
        int h = Math.min(Config.height, Math.max(24, sh - 4));
        int x1 = Mth.clamp(sw - Config.marginX - w, 0, Math.max(0, sw - w));
        int y1 = Mth.clamp(sh - Config.marginY - h, 0, Math.max(0, sh - h));
        int x2 = x1 + w;
        int y2 = y1 + h;

        if (Config.bgOpacity > 0) {
            int alpha = Math.round(Config.bgOpacity * 255.0f / 100.0f);
            int bgColor = (alpha << 24) | 0x0D141A;
            graphics.fill(x1, y1, x2, y2, bgColor);
        }
        if (Config.showBorder) {
            int borderColor = 0x99364E5E;
            graphics.fill(x1, y1, x2, y1 + 1, borderColor);
            graphics.fill(x1, y2 - 1, x2, y2, borderColor);
            graphics.fill(x1, y1 + 1, x1 + 1, y2 - 1, borderColor);
            graphics.fill(x2 - 1, y1 + 1, x2, y2 - 1, borderColor);
        }

        float partialTick = deltaTracker.getGameTimeDeltaPartialTick(true);
        renderPlayer(graphics, player, x1 + 1, y1 + 1, x2 - 1, y2 - 1, partialTick);

        if (Config.showStatusDot) {
            CpmStateReader.Status status = CpmStateReader.read(player);
            int dotColor = status.dotColor;
            if (status == CpmStateReader.Status.LOADING) {
                float pulse = 0.5f + 0.5f * Mth.sin((System.currentTimeMillis() % 1000L) / 1000.0f * Mth.TWO_PI);
                int a = Math.round((0.35f + 0.65f * pulse) * 255.0f);
                dotColor = (a << 24) | (dotColor & 0x00FFFFFF);
            }
            int dx = x2 - 6;
            int dy = y1 + 3;
            graphics.fill(dx, dy, dx + 3, dy + 3, dotColor);
        }
    }

    private static void renderPlayer(GuiGraphics graphics, LocalPlayer player, int x1, int y1, int x2, int y2, float partialTick) {
        if (x2 <= x1 || y2 <= y1) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        EntityRenderDispatcher dispatcher = mc.getEntityRenderDispatcher();

        float savedBodyRot = player.yBodyRot;
        float savedBodyRotO = player.yBodyRotO;
        float savedYRot = player.getYRot();
        float savedYRotO = player.yRotO;
        float savedXRot = player.getXRot();
        float savedXRotO = player.xRotO;
        float savedHeadRot = player.yHeadRot;
        float savedHeadRotO = player.yHeadRotO;

        float bodyYaw = 180.0f + Config.yawOffset;
        float headYaw = bodyYaw;
        float headPitch = 0.0f;
        if (Config.followHead) {
            float relYaw = Mth.clamp(Mth.wrapDegrees(savedHeadRot - savedBodyRot), -35.0f, 35.0f);
            headYaw = bodyYaw + relYaw;
            headPitch = Mth.clamp(savedXRot, -25.0f, 25.0f);
        }

        player.yBodyRot = bodyYaw;
        player.yBodyRotO = bodyYaw;
        player.setYRot(headYaw);
        player.yRotO = headYaw;
        player.setXRot(headPitch);
        player.xRotO = headPitch;
        player.yHeadRot = headYaw;
        player.yHeadRotO = headYaw;

        float boxW = x2 - x1;
        float boxH = y2 - y1;
        float anchorX = x1 + boxW * 0.5f;
        float anchorY = y2 - Math.max(8.0f, boxH * 0.14f);

        float entityScale = Math.max(0.1f, player.getScale());
        float renderScale = Config.scale / entityScale;

        Quaternionf poseRot = new Quaternionf().rotateZ((float) Math.PI);
        Quaternionf camRot = new Quaternionf();
        poseRot.mul(camRot);

        graphics.enableScissor(x1, y1, x2, y2);
        graphics.pose().pushPose();
        graphics.pose().translate(anchorX, anchorY, 150.0);
        graphics.pose().scale(renderScale, renderScale, -renderScale);
        graphics.pose().mulPose(poseRot);
        graphics.flush();
        Lighting.setupForEntityInInventory();

        dispatcher.overrideCameraOrientation(camRot.conjugate(new Quaternionf()).rotateY((float) Math.PI));
        dispatcher.setRenderShadow(false);
        rendering = true;
        try {
            graphics.drawSpecial(bufferSource -> dispatcher.render(
                    player, 0.0, 0.0, 0.0, partialTick, graphics.pose(), bufferSource, LightTexture.FULL_BRIGHT));
            graphics.flush();
        } finally {
            rendering = false;
            dispatcher.setRenderShadow(true);
            graphics.pose().popPose();
            Lighting.setupFor3DItems();
            graphics.disableScissor();

            player.yBodyRot = savedBodyRot;
            player.yBodyRotO = savedBodyRotO;
            player.setYRot(savedYRot);
            player.yRotO = savedYRotO;
            player.setXRot(savedXRot);
            player.xRotO = savedXRotO;
            player.yHeadRot = savedHeadRot;
            player.yHeadRotO = savedHeadRotO;
        }
    }
}
