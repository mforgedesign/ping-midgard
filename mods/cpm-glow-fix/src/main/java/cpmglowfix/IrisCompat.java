package cpmglowfix;

import net.irisshaders.batchedentityrendering.impl.BlendingStateHolder;
import net.irisshaders.batchedentityrendering.impl.TransparencyType;
import net.irisshaders.iris.api.v0.IrisApi;
import net.minecraft.client.renderer.RenderType;

/** Isolado: so e carregado quando o Iris esta presente. */
final class IrisCompat {
	private IrisCompat() {}

	static boolean shaderPackInUse() {
		return IrisApi.getInstance().isShaderPackInUse();
	}

	/** Mesma ordem de desenho que o CPM usa para o glow (depois dos opacos). */
	static void markDecal(RenderType type) {
		if (type instanceof BlendingStateHolder holder) holder.setTransparencyType(TransparencyType.DECAL);
	}
}
