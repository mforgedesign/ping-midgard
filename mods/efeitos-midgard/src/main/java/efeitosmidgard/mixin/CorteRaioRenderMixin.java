package efeitosmidgard.mixin;

import cpmhotkeys.autoridade.*;
import efeitosmidgard.*;

import com.mojang.blaze3d.vertex.PoseStack;

import efeitosmidgard.Corte;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LightningBoltRenderer;
import net.minecraft.client.renderer.entity.state.LightningBoltRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** During a Corte, no bolt is drawn. */
@Mixin(LightningBoltRenderer.class)
public abstract class CorteRaioRenderMixin {
    @Inject(method = "render(Lnet/minecraft/client/renderer/entity/state/LightningBoltRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At("HEAD"), cancellable = true)
    private void cpmhotkeys$semRaio(LightningBoltRenderState s, PoseStack pose, MultiBufferSource fonte, int luz,
            CallbackInfo ci) {
        if (Corte.semRaios()) {
            ci.cancel();
        }
    }
}
