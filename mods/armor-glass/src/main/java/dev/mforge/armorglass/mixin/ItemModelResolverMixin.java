package dev.mforge.armorglass.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.mforge.armorglass.fix.ArmorFixConfig;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * Chapéus e capacetes com modelo próprio são desenhados como item na cabeça (contexto HEAD), não como camada
 * de armadura, então o brilho deles vem daqui.
 */
@Mixin(ItemModelResolver.class)
abstract class ItemModelResolverMixin {
	@Inject(method = "appendItemLayers", at = @At("RETURN"))
	private void midgardarmorfix$noHeadGlint(ItemStackRenderState state, ItemStack stack, ItemDisplayContext context,
			Level level, LivingEntity entity, int seed, CallbackInfo ci) {
		if (context != ItemDisplayContext.HEAD || !ArmorFixConfig.removeWornGlint) {
			return;
		}
		ItemStackRenderStateAccessor accessor = (ItemStackRenderStateAccessor) state;
		ItemStackRenderState.LayerRenderState[] layers = accessor.midgardarmorfix$getLayers();
		for (int i = 0; i < accessor.midgardarmorfix$getActiveLayerCount(); i++) {
			layers[i].setFoilType(ItemStackRenderState.FoilType.NONE);
		}
	}
}
