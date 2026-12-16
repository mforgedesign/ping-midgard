package miniaturacpm.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import miniaturacpm.PaperdollHud;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.entity.state.PlayerRenderState;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Suppresses player nametags and CPM status labels (priority < 900) inside the HUD paperdoll. */
@Mixin(value = PlayerRenderer.class, priority = 800)
public abstract class PlayerRendererMixin {
    @Inject(method = "renderNameTag(Lnet/minecraft/client/renderer/entity/state/PlayerRenderState;Lnet/minecraft/network/chat/Component;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At("HEAD"), cancellable = true)
    private void miniaturacpm$hidePlayerNameTag(PlayerRenderState state, Component text, PoseStack pose, MultiBufferSource buffers, int light, CallbackInfo ci) {
        if (PaperdollHud.isRendering()) {
            ci.cancel();
        }
    }
}
