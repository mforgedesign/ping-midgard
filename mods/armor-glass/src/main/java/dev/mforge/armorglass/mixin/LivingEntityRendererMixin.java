package dev.mforge.armorglass.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.mforge.armorglass.Deferred;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Envia a passada de cor da armadura quando o jogador termina de ser desenhado (todas as camadas já escreveram a profundidade). */
@Mixin(LivingEntityRenderer.class)
public class LivingEntityRendererMixin {
	private static final String RENDER = "render(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V";

	@Inject(method = RENDER, at = { @At("HEAD"), @At("TAIL") })
	private void armorglass$flush(LivingEntityRenderState state, PoseStack pose, MultiBufferSource buffers, int light, CallbackInfo ci) {
		Deferred.flush();
	}
}
