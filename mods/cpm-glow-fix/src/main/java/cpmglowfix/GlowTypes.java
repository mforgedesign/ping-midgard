package cpmglowfix;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;


import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.TriState;

/**
 * Render type de "glow" do CPM com escrita de profundidade.
 *
 * O CPM desenha as partes brilhantes com o RenderType.eyes do vanilla, que so
 * escreve cor (sem profundidade). Com um shader pack do Iris, o ceu e pintado
 * num passe deferred nos pixels onde a profundidade ainda esta vazia, entao o
 * brilho na frente do ceu e apagado. Este tipo e igual ao eyes (mesmo shader,
 * mesma mistura aditiva, o pack continua tratando como emissivo), mas grava a
 * profundidade, e o ceu passa a respeitar o pixel.
 */
public final class GlowTypes extends RenderType {
	private static final boolean IRIS = Plataforma.modCarregado("iris")
			&& !Boolean.getBoolean("cpmglowfix.disable");
	private static final ResourceLocation WHITE = ResourceLocation.withDefaultNamespace("textures/misc/white.png");
	private static final Map<ResourceLocation, RenderType> CACHE = new ConcurrentHashMap<>();

	private GlowTypes(String name, VertexFormat format, VertexFormat.Mode mode, int size, boolean crumbling, boolean sort, Runnable setup, Runnable clear) {
		super(name, format, mode, size, crumbling, sort, setup, clear);
	}

	/** True quando o Iris esta carregado e com um shader pack ligado. */
	public static boolean shadersOn() {
		return IRIS && IrisCompat.shaderPackInUse();
	}

	public static RenderType glowing(ResourceLocation texture) {
		return CACHE.computeIfAbsent(texture, GlowTypes::build);
	}

	public static RenderType glowingColor() {
		return glowing(WHITE);
	}

	private static RenderType build(ResourceLocation texture) {
		CompositeState state = CompositeState.builder()
				.setShaderState(RENDERTYPE_EYES_SHADER)
				.setTextureState(new TextureStateShard(texture, TriState.FALSE, false))
				.setTransparencyState(ADDITIVE_TRANSPARENCY)
				.setWriteMaskState(COLOR_DEPTH_WRITE)
				.createCompositeState(false);
		RenderType type = create("cpmglowfix_eyes", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS,
				1536, false, true, state);
		if (IRIS) IrisCompat.markDecal(type);
		return type;
	}
}
