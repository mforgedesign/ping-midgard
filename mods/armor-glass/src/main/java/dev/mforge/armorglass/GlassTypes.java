package dev.mforge.armorglass;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.TriState;

/**
 * Armadura em duas passadas: primeiro só a profundidade de todas as peças, depois a cor só onde a profundidade é igual.
 * Assim cada pixel recebe uma camada só (sem ficar "mais forte" onde as peças se sobrepõem).
 * No Iris as duas vão para a categoria DECAL, desenhada depois do corpo (senão o corpo CPM podia sumir atrás da armadura).
 */
public abstract class GlassTypes extends RenderType {
	private static final Map<ResourceLocation, RenderType> DEPTH = new HashMap<>(), COLOR = new HashMap<>();

	private GlassTypes() { super(null, null, null, 0, false, false, null, null); }

	public static RenderType depth(ResourceLocation tex) {
		return DEPTH.computeIfAbsent(tex, t -> make("armorglass_depth", t, LEQUAL_DEPTH_TEST, DEPTH_WRITE));
	}

	public static RenderType color(ResourceLocation tex) {
		return COLOR.computeIfAbsent(tex, t -> make("armorglass_color", t, EQUAL_DEPTH_TEST, COLOR_WRITE));
	}

	private static RenderType make(String name, ResourceLocation tex, DepthTestStateShard depth, WriteMaskStateShard mask) {
		RenderType type = create(name, DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 1536,
				CompositeState.builder()
						.setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_SHADER)
						.setTextureState(new TextureStateShard(tex, TriState.FALSE, false))
						.setTransparencyState(TRANSLUCENT_TRANSPARENCY)
						.setCullState(NO_CULL)
						.setLightmapState(LIGHTMAP)
						.setOverlayState(OVERLAY)
						.setDepthTestState(depth)
						.setWriteMaskState(mask)
						.createCompositeState(false));
		IrisOrder.markDecal(type);
		return type;
	}

	/** Reflexão para não depender do Iris na compilação nem quebrar sem ele. */
	static final class IrisOrder {
		private static final java.lang.reflect.Method SET;
		private static final Object DECAL;
		static {
			java.lang.reflect.Method set = null; Object decal = null;
			try {
				Class<?> holder = Class.forName("net.irisshaders.batchedentityrendering.impl.BlendingStateHolder");
				Class<?> kind = Class.forName("net.irisshaders.batchedentityrendering.impl.TransparencyType");
				set = holder.getMethod("setTransparencyType", kind);
				for (Object c : kind.getEnumConstants()) if (((Enum<?>) c).name().equals("DECAL")) decal = c;
			} catch (ReflectiveOperationException | LinkageError ignored) { }
			SET = decal == null ? null : set; DECAL = decal;
		}
		static void markDecal(RenderType type) {
			if (SET == null || !SET.getDeclaringClass().isInstance(type)) return;
			try { SET.invoke(type, DECAL); } catch (ReflectiveOperationException e) { ArmorGlass.LOG.warn("Iris: não deu para ordenar a armadura", e); }
		}
	}
}
