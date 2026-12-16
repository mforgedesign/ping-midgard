package dev.mforge.armorglass.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalIntRef;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import dev.mforge.armorglass.fix.ArmorFix;
import dev.mforge.armorglass.fix.ArmorFixConfig;
import dev.mforge.armorglass.fix.ShaderArmorAtlas;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.layers.EquipmentLayerRenderer;
import net.minecraft.client.resources.model.EquipmentClientInfo;
import net.minecraft.resources.ResourceLocation;

/**
 * Cada camada de armadura vestida passa por aqui: cor da camada -> RenderType com a textura -> desenho.
 * Quando a textura é um atlas do ItemsAdder, a fatia recortada entra no lugar dele.
 */
@Mixin(EquipmentLayerRenderer.class)
abstract class EquipmentLayerRendererMixin {
	private static final String RENDER_LAYERS = "renderLayers(Lnet/minecraft/client/resources/model/EquipmentClientInfo$LayerType;"
			+ "Lnet/minecraft/resources/ResourceKey;Lnet/minecraft/client/model/Model;Lnet/minecraft/world/item/ItemStack;"
			+ "Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I"
			+ "Lnet/minecraft/resources/ResourceLocation;)V";

	@WrapOperation(method = RENDER_LAYERS, at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/entity/layers/EquipmentLayerRenderer;getColorForLayer(Lnet/minecraft/client/resources/model/EquipmentClientInfo$Layer;I)I"))
	private int midgardarmorfix$rememberColor(EquipmentClientInfo.Layer layer, int dyeColor, Operation<Integer> original,
			@Share("color") LocalIntRef color) {
		int result = original.call(layer, dyeColor);
		color.set(result);
		return result;
	}

	@WrapOperation(method = RENDER_LAYERS, at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/RenderType;armorCutoutNoCull(Lnet/minecraft/resources/ResourceLocation;)Lnet/minecraft/client/renderer/RenderType;"))
	private RenderType midgardarmorfix$sliceAtlas(ResourceLocation texture, Operation<RenderType> original,
			@Share("color") LocalIntRef color, @Share("slice") LocalRef<ShaderArmorAtlas.Slice> slice) {
		ShaderArmorAtlas.Slice resolved = ArmorFix.atlasFixActive() ? ShaderArmorAtlas.resolve(texture, color.get()) : null;
		slice.set(resolved);
		return original.call(resolved == null ? texture : resolved.texture());
	}

	@ModifyArg(method = RENDER_LAYERS, at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/entity/ItemRenderer;getArmorFoilBuffer(Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/client/renderer/RenderType;Z)Lcom/mojang/blaze3d/vertex/VertexConsumer;"),
			index = 2)
	private boolean midgardarmorfix$wornGlint(boolean foil) {
		return foil && !ArmorFixConfig.removeWornGlint;
	}

	@WrapOperation(method = RENDER_LAYERS, at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/model/Model;renderToBuffer(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V"))
	private void midgardarmorfix$drawSlice(Model model, PoseStack pose, VertexConsumer consumer, int light, int overlay, int color,
			Operation<Void> original, @Local(argsOnly = true) MultiBufferSource buffers,
			@Share("slice") LocalRef<ShaderArmorAtlas.Slice> slice) {
		ShaderArmorAtlas.Slice resolved = slice.get();
		if (resolved == null) {
			original.call(model, pose, consumer, light, overlay, color);
			return;
		}
		slice.set(null);
		int sliceColor = resolved.color(color);
		original.call(model, pose, consumer, resolved.fullBright() ? LightTexture.FULL_BRIGHT : light, overlay, sliceColor);
		if (resolved.glow() != null) {
			VertexConsumer glow = buffers.getBuffer(RenderType.armorCutoutNoCull(resolved.glow()));
			original.call(model, pose, glow, LightTexture.FULL_BRIGHT, overlay, sliceColor);
		}
	}
}
