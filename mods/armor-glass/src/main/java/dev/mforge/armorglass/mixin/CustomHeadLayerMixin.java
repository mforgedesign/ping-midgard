package dev.mforge.armorglass.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.mforge.armorglass.Config;
import dev.mforge.armorglass.GlassBufferSource;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.CustomHeadLayer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.entity.state.PlayerRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Capacetes/chapéus com modelo próprio (os do ItemsAdder no Midgard) não têm camada de armadura: o jogo os desenha
 * como item na cabeça, por esta camada. Sem isto eles ficavam opacos (e o "ocultar armadura" do CPM também não os pega).
 */
@Mixin(CustomHeadLayer.class)
public class CustomHeadLayerMixin {
	private static final String RENDER = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;FF)V";

	@Inject(method = RENDER, at = @At("HEAD"), cancellable = true)
	private void armorglass$skipInvisible(PoseStack pose, MultiBufferSource buffers, int light, LivingEntityRenderState state, float yRot, float xRot, CallbackInfo ci) {
		if (state instanceof PlayerRenderState p && Config.active() && Config.opacityFor(p) <= 0) ci.cancel();
	}

	@ModifyVariable(method = RENDER, at = @At("HEAD"), argsOnly = true)
	private MultiBufferSource armorglass$wrap(MultiBufferSource buffers, PoseStack pose, MultiBufferSource same, int light, LivingEntityRenderState state) {
		if (!(state instanceof PlayerRenderState p) || !Config.active()) return buffers;
		int opacity = Config.opacityFor(p);
		return opacity >= 100 ? buffers : new GlassBufferSource(buffers, opacity * 255 / 100);
	}
}
