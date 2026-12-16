package dev.mforge.armorglass.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.renderer.item.ItemStackRenderState;

@Mixin(ItemStackRenderState.class)
public interface ItemStackRenderStateAccessor {
	@Accessor("layers")
	ItemStackRenderState.LayerRenderState[] midgardarmorfix$getLayers();

	@Accessor("activeLayerCount")
	int midgardarmorfix$getActiveLayerCount();
}
