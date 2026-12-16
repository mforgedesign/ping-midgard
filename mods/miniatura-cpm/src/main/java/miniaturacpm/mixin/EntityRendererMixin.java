package miniaturacpm.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import miniaturacpm.PaperdollHud;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Suppresses entity nametags while rendering the HUD paperdoll miniature. */
@Mixin(EntityRenderer.class)
public abstract class EntityRendererMixin {
    @Inject(method = "renderNameTag", at = @At("HEAD"), cancellable = true)
    private void miniaturacpm$hideNameTag(EntityRenderState state, Component text, PoseStack pose, MultiBufferSource buffers, int light, CallbackInfo ci) {
        if (PaperdollHud.isRendering()) {
            ci.cancel();
        }
    }
}
