package dev.mforge.armorglass;

import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;

/** Guarda a passada de cor da armadura de um jogador até todas as peças terem escrito a profundidade. Só na thread de render. */
public final class Deferred {
	private record Key(MultiBufferSource buffers, RenderType type, int alpha) { }
	private static final Map<Key, List<float[]>> PENDING = new LinkedHashMap<>();

	private Deferred() { }

	static List<float[]> batch(MultiBufferSource buffers, RenderType type, int alpha) {
		return PENDING.computeIfAbsent(new Key(buffers, type, alpha), k -> new ArrayList<>());
	}

	/** Chamado no fim (e, por segurança, no começo) da renderização de cada entidade viva. */
	public static void flush() {
		if (PENDING.isEmpty()) return;
		for (Map.Entry<Key, List<float[]>> e : PENDING.entrySet()) {
			Key k = e.getKey();
			VertexConsumer out = k.buffers().getBuffer(k.type());
			for (float[] v : e.getValue()) {
				int color = Float.floatToRawIntBits(v[3]);
				int a = (color >>> 24) * k.alpha() / 255;
				out.addVertex(v[0], v[1], v[2], (a << 24) | (color & 0xFFFFFF), v[4], v[5],
						Float.floatToRawIntBits(v[6]), Float.floatToRawIntBits(v[7]), v[8], v[9], v[10]);
			}
		}
		PENDING.clear();
	}

	/** Escreve a profundidade na hora e copia o vértice para a passada de cor. Aceita a API completa e a encadeada. */
	static final class Recorder implements VertexConsumer {
		private final VertexConsumer depth;
		private final List<float[]> color;
		private float[] cur;

		Recorder(VertexConsumer depth, List<float[]> color) { this.depth = depth; this.color = color; }

		private float[] cur() { return cur; }

		@Override public VertexConsumer addVertex(float x, float y, float z) {
			depth.addVertex(x, y, z);
			cur = new float[] { x, y, z, Float.intBitsToFloat(-1), 0, 0, 0, 0, 0, 1, 0 };
			color.add(cur);
			return this;
		}
		@Override public VertexConsumer setColor(int r, int g, int b, int a) {
			depth.setColor(r, g, b, a);
			cur()[3] = Float.intBitsToFloat((a & 255) << 24 | (r & 255) << 16 | (g & 255) << 8 | (b & 255));
			return this;
		}
		@Override public VertexConsumer setUv(float u, float v) { depth.setUv(u, v); cur()[4] = u; cur()[5] = v; return this; }
		@Override public VertexConsumer setUv1(int u, int v) { depth.setUv1(u, v); cur()[6] = Float.intBitsToFloat(u & 0xFFFF | v << 16); return this; }
		@Override public VertexConsumer setUv2(int u, int v) { depth.setUv2(u, v); cur()[7] = Float.intBitsToFloat(u & 0xFFFF | v << 16); return this; }
		@Override public VertexConsumer setNormal(float x, float y, float z) { depth.setNormal(x, y, z); cur()[8] = x; cur()[9] = y; cur()[10] = z; return this; }

		@Override
		public void addVertex(float x, float y, float z, int c, float u, float v, int overlay, int light, float nx, float ny, float nz) {
			depth.addVertex(x, y, z, c, u, v, overlay, light, nx, ny, nz);
			color.add(new float[] { x, y, z, Float.intBitsToFloat(c), u, v, Float.intBitsToFloat(overlay), Float.intBitsToFloat(light), nx, ny, nz });
			cur = null;
		}
	}
}
