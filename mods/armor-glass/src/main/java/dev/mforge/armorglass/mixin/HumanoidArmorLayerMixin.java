package dev.mforge.armorglass.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.mforge.armorglass.Config;
import dev.mforge.armorglass.GlassBufferSource;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.entity.state.PlayerRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Só jogadores: troca o buffer da camada de armadura por um translúcido (ou pula a 0%). */
@Mixin(HumanoidArmorLayer.class)
public class HumanoidArmorLayerMixin {
	private static final String RENDER = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/client/renderer/entity/state/HumanoidRenderState;FF)V";

	@Inject(method = RENDER, at = @At("HEAD"), cancellable = true)
	private void armorglass$skipInvisible(PoseStack pose, MultiBufferSource buffers, int light, HumanoidRenderState state, float yRot, float xRot, CallbackInfo ci) {
		if (state instanceof PlayerRenderState p && Config.active() && Config.opacityFor(p) <= 0) ci.cancel();
	}

	@ModifyVariable(method = RENDER, at = @At("HEAD"), argsOnly = true)
	private MultiBufferSource armorglass$wrap(MultiBufferSource buffers, PoseStack pose, MultiBufferSource same, int light, HumanoidRenderState state) {
		if (!(state instanceof PlayerRenderState p) || !Config.active()) return buffers;
		int opacity = Config.opacityFor(p);
		return opacity >= 100 ? buffers : new GlassBufferSource(buffers, opacity * 255 / 100);
	}
}
