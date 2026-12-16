package cpmglowfix.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.tom.cpm.client.CustomRenderTypes;

import cpmglowfix.GlowTypes;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

@Mixin(value = CustomRenderTypes.class, remap = false)
public abstract class CustomRenderTypesMixin {

	/** RenderMode.GLOW (cubos com "Glow" ligado). Chamado a cada frame pelo CPM. */
	@Inject(method = "glowingEyes", at = @At("HEAD"), cancellable = true)
	private static void cpmglowfix$glowingEyes(ResourceLocation texture, CallbackInfoReturnable<RenderType> cir) {
		if (GlowTypes.shadersOn()) cir.setReturnValue(GlowTypes.glowing(texture));
	}

	/** RenderMode.COLOR_GLOW (cubos de cor solida com glow). */
	@Inject(method = "entityColorEyes", at = @At("HEAD"), cancellable = true)
	private static void cpmglowfix$entityColorEyes(CallbackInfoReturnable<RenderType> cir) {
		if (GlowTypes.shadersOn()) cir.setReturnValue(GlowTypes.glowingColor());
	}
}
