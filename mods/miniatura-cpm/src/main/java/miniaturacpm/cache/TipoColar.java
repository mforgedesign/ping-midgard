package miniaturacpm.cache;

import com.mojang.blaze3d.platform.GlStateManager; import com.mojang.blaze3d.systems.RenderSystem; import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.renderer.*;
import org.lwjgl.opengl.GL11;

/** Cola a textura da miniatura (cores ja multiplicadas pelo alfa) na ordem normal do HUD, inclusive quando outro mod agrupa os desenhos. */
final class TipoColar extends RenderType {
    static int textura;
    static final RenderType TIPO = new TipoColar();
    private TipoColar() {
        super("miniaturacpm_colar", DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 256, false, false, () -> {
            RenderSystem.setShader(CoreShaders.POSITION_TEX_COLOR); RenderSystem.setShaderTexture(0, textura); RenderSystem.enableDepthTest(); RenderSystem.depthFunc(GL11.GL_LEQUAL);
            RenderSystem.enableBlend(); GlStateManager._blendFuncSeparate(GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
        }, () -> { RenderSystem.disableBlend(); RenderSystem.defaultBlendFunc(); RenderSystem.setShaderTexture(0, 0); });
    }
}
