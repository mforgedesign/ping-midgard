package dev.mforge.armorglass;

import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.mforge.armorglass.mixin.CompositeRenderTypeAccessor;
import dev.mforge.armorglass.mixin.CompositeStateAccessor;
import dev.mforge.armorglass.mixin.EmptyTextureStateShardInvoker;
import java.util.Optional;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

/**
 * Troca qualquer RenderType com textura pelas duas passadas de {@link GlassTypes}: a profundidade vai direto para o buffer,
 * a cor (com alfa escalado) fica guardada em {@link Deferred} e só é enviada no fim do jogador, depois de todas as peças.
 * Vale para armadura vanilla, trims, capacetes-item e modelos trocados por outros mods (CPM/EMF), que só usam o buffer recebido.
 * O brilho de encantamento é descartado: translúcido ele vira uma casca opaca por cima da skin.
 */
public record GlassBufferSource(MultiBufferSource delegate, int alpha) implements MultiBufferSource {
	@Override
	public VertexConsumer getBuffer(RenderType type) {
		if (type.toString().contains("glint")) return NoopConsumer.INSTANCE;
		Optional<ResourceLocation> tex = texture(type);
		if (tex.isEmpty()) return new AlphaConsumer(delegate.getBuffer(type), alpha);
		VertexConsumer depth = delegate.getBuffer(GlassTypes.depth(tex.get()));
		return new Deferred.Recorder(depth, Deferred.batch(delegate, GlassTypes.color(tex.get()), alpha));
	}

	private static Optional<ResourceLocation> texture(RenderType type) {
		if (!(type instanceof CompositeRenderTypeAccessor composite)) return Optional.empty();
		Object state = composite.armorglass$state();
		Object tex = ((CompositeStateAccessor) state).armorglass$textureState();
		return ((EmptyTextureStateShardInvoker) tex).armorglass$cutoutTexture();
	}

	record AlphaConsumer(VertexConsumer d, int alpha) implements VertexConsumer {
		@Override public VertexConsumer addVertex(float x, float y, float z) { d.addVertex(x, y, z); return this; }
		@Override public VertexConsumer setColor(int r, int g, int b, int a) { d.setColor(r, g, b, a * alpha / 255); return this; }
		@Override public VertexConsumer setUv(float u, float v) { d.setUv(u, v); return this; }
		@Override public VertexConsumer setUv1(int u, int v) { d.setUv1(u, v); return this; }
		@Override public VertexConsumer setUv2(int u, int v) { d.setUv2(u, v); return this; }
		@Override public VertexConsumer setNormal(float x, float y, float z) { d.setNormal(x, y, z); return this; }

		@Override
		public void addVertex(float x, float y, float z, int color, float u, float v, int overlay, int light, float nx, float ny, float nz) {
			int a = (color >>> 24) * alpha / 255;
			d.addVertex(x, y, z, (a << 24) | (color & 0xFFFFFF), u, v, overlay, light, nx, ny, nz);
		}
	}

	enum NoopConsumer implements VertexConsumer {
		INSTANCE;
		@Override public VertexConsumer addVertex(float x, float y, float z) { return this; }
		@Override public VertexConsumer setColor(int r, int g, int b, int a) { return this; }
		@Override public VertexConsumer setUv(float u, float v) { return this; }
		@Override public VertexConsumer setUv1(int u, int v) { return this; }
		@Override public VertexConsumer setUv2(int u, int v) { return this; }
		@Override public VertexConsumer setNormal(float x, float y, float z) { return this; }
		@Override public void addVertex(float x, float y, float z, int c, float u, float v, int o, int l, float nx, float ny, float nz) {}
	}
}
