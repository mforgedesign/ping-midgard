package miniaturacpm.cache;

import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.ProjectionType;
import miniaturacpm.Config;
import miniaturacpm.MiniaturaCpmClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL30;

/**
 * Cache da miniatura: o modelo do jogador e desenhado num alvo proprio no maximo
 * 30 vezes por segundo e, nos outros quadros, so e colado no HUD.
 * Fundo, borda e ponto de status continuam sendo desenhados ao vivo pelo original.
 */
public final class PaperdollCache {
    /** Resultado de plan(): deixa o original desenhar ao vivo. */
    public static final int PASS = 0;
    /** Cola a textura atual no HUD. */
    public static final int BLIT = 1;
    /** Redesenha o modelo no alvo e depois cola. */
    public static final int REFRESH = 2;

    private static final long FRAME_NANOS = 1_000_000_000L / 30L;
    /** Mesma profundidade em que o original desenha o modelo (translate z = 150). */
    private static final float Z = 150.0F;

    /** Quando true, o mixin nao intercepta (chamada aninhada ao original). */
    public static boolean bypass;
    /** Quando true, estamos desenhando dentro do alvo: scissor de janela fica desligado. */
    public static boolean offscreen;

    public static com.mojang.blaze3d.pipeline.RenderTarget alvo() { return target; }
    private static boolean broken;
    private static boolean warned;
    private static boolean active;

    private static TextureTarget target;

    // chave do cache: mudanca em qualquer um destes campos redesenha na hora
    private static int kW = -1;
    private static int kH = -1;
    private static int kScale = -1;
    private static int kWin = -1;
    private static int kHin = -1;
    private static int kCfgScale = Integer.MIN_VALUE;
    private static int kYaw = Integer.MIN_VALUE;
    private static boolean kFollow;
    private static Object kPlayer;
    private static long lastDraw;

    // estado salvo antes de ligar o alvo
    private static int svFbo;
    private static final int[] svViewport = new int[4];
    private static boolean svScissor;
    private static final int[] svScissorBox = new int[4];
    private static boolean svBlendOn;
    private static final int[] svBlendFn = new int[4];
    private static boolean svDepthMask;
    private static Matrix4f svProj;
    private static ProjectionType svType;

    private PaperdollCache() {}

    public static int plan(LocalPlayer p, int x0, int y0, int x1, int y1) {
        if (bypass || offscreen || broken || x1 <= x0 || y1 <= y0) {
            return PASS;
        }
        try {
            Minecraft mc = Minecraft.getInstance();
            int s = (int) mc.getWindow().getGuiScale();
            int win = mc.getWindow().getWidth();
            int hin = mc.getWindow().getHeight();
            int w = x1 - x0;
            int h = y1 - y0;
            long now = System.nanoTime();
            boolean changed = target == null || kW != w || kH != h || kScale != s
                    || kWin != win || kHin != hin || kPlayer != p
                    || kCfgScale != Config.scale || kYaw != Config.yawOffset
                    || kFollow != Config.followHead;
            if (!changed && now - lastDraw < FRAME_NANOS) {
                return BLIT;
            }
            kW = w;
            kH = h;
            kScale = s;
            kWin = win;
            kHin = hin;
            kPlayer = p;
            kCfgScale = Config.scale;
            kYaw = Config.yawOffset;
            kFollow = Config.followHead;
            lastDraw = now;
            return REFRESH;
        } catch (Throwable t) {
            fail(t);
            return PASS;
        }
    }

    /** Liga o alvo proprio: flush, salva estado GL, recorta a projecao para a caixa e limpa. */
    private static GuiGraphics proprio;
    private static net.minecraft.client.renderer.MultiBufferSource.BufferSource pecas;

    /** Devolve um GuiGraphics so nosso: o do HUD pode estar agrupado por outro mod e so desenhar depois. */
    public static GuiGraphics beginOffscreen(GuiGraphics g, int x0, int y0, int x1, int y1) {
        Minecraft mc = Minecraft.getInstance();
        int s = (int) mc.getWindow().getGuiScale();
        int pw = (x1 - x0) * s;
        int ph = (y1 - y0) * s;
        if (target == null || target.width != pw || target.height != ph) {
            if (target != null) {
                target.destroyBuffers();
                target = null;
            }
            target = new TextureTarget(pw, ph, true);
            target.setFilterMode(GL11.GL_NEAREST);
            target.setClearColor(0.0F, 0.0F, 0.0F, 0.0F);
        }

        if (proprio == null) {
            pecas = net.minecraft.client.renderer.MultiBufferSource.immediate(new com.mojang.blaze3d.vertex.ByteBufferBuilder(1 << 20));
            proprio = new GuiGraphics(mc, pecas);
        }
        proprio.pose().last().pose().set(g.pose().last().pose());
        proprio.pose().last().normal().set(g.pose().last().normal());

        active = true;
        svFbo = GL11.glGetInteger(GL30.GL_FRAMEBUFFER_BINDING);
        GL11.glGetIntegerv(GL11.GL_VIEWPORT, svViewport);
        svScissor = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
        GL11.glGetIntegerv(GL11.GL_SCISSOR_BOX, svScissorBox);
        svBlendOn = GL11.glIsEnabled(GL11.GL_BLEND);
        svBlendFn[0] = GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB);
        svBlendFn[1] = GL11.glGetInteger(GL14.GL_BLEND_DST_RGB);
        svBlendFn[2] = GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA);
        svBlendFn[3] = GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA);
        svDepthMask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
        svProj = new Matrix4f(RenderSystem.getProjectionMatrix());
        svType = RenderSystem.getProjectionType();

        Matrix4f crop = cropFor(x0, y0, x1, y1);

        GlStateManager._disableScissorTest();
        target.bindWrite(true);
        GlStateManager._depthMask(true);
        target.clear();
        target.bindWrite(true);
        RenderSystem.setProjectionMatrix(new Matrix4f(crop).mul(svProj), svType);
        offscreen = true;
        return proprio;
    }

    /** Matriz que mapeia a caixa (em coordenadas da GUI) para o NDC inteiro, sem mexer em z. */
    private static Matrix4f cropFor(int x0, int y0, int x1, int y1) {
        Matrix4f m = new Matrix4f(svProj).mul(RenderSystem.getModelViewMatrix());
        Vector4f a = m.transform(new Vector4f(x0, y0, Z, 1.0F));
        Vector4f b = m.transform(new Vector4f(x1, y1, Z, 1.0F));
        float ax = a.x / a.w;
        float ay = a.y / a.w;
        float bx = b.x / b.w;
        float by = b.y / b.w;
        float kx = 2.0F / (bx - ax);
        float ky = 2.0F / (ay - by);
        float mx = (ax + bx) * 0.5F;
        float my = (ay + by) * 0.5F;
        Matrix4f crop = new Matrix4f();
        crop.m00(kx);
        crop.m11(ky);
        crop.m30(-kx * mx);
        crop.m31(-ky * my);
        return crop;
    }

    /** Desliga o alvo e restaura tudo que foi salvo. Seguro mesmo sem begin. */
    public static void endOffscreen(GuiGraphics g) {
        if (!active) {
            offscreen = false;
            return;
        }
        try {
            pecas.endBatch();
        } finally {
            offscreen = false;
            active = false;
            RenderSystem.setProjectionMatrix(svProj, svType);
            GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, svFbo);
            GlStateManager._viewport(svViewport[0], svViewport[1], svViewport[2], svViewport[3]);
            if (svScissor) {
                GlStateManager._enableScissorTest();
                GlStateManager._scissorBox(svScissorBox[0], svScissorBox[1], svScissorBox[2], svScissorBox[3]);
            } else {
                GlStateManager._disableScissorTest();
            }
            restoreBlend();
            GlStateManager._depthMask(svDepthMask);
        }
    }

    /** Cola a textura no HUD na mesma caixa. Premultiplicada: blend ONE / 1-SRC_ALPHA. */
    public static void blit(GuiGraphics g, int x0, int y0, int x1, int y1) {
        if (target == null) {
            throw new IllegalStateException("alvo da miniatura nao existe");
        }
        TipoColar.textura = target.getColorTextureId();
        Matrix4f m = g.pose().last().pose();
        g.drawSpecial(src -> {
            var bb = src.getBuffer(TipoColar.TIPO);
            bb.addVertex(m, x0, y0, Z).setUv(0.0F, 1.0F).setColor(255, 255, 255, 255);
            bb.addVertex(m, x0, y1, Z).setUv(0.0F, 0.0F).setColor(255, 255, 255, 255);
            bb.addVertex(m, x1, y1, Z).setUv(1.0F, 0.0F).setColor(255, 255, 255, 255);
            bb.addVertex(m, x1, y0, Z).setUv(1.0F, 1.0F).setColor(255, 255, 255, 255);
        });
    }

    private static void restoreBlend() {
        if (svBlendOn) {
            GlStateManager._enableBlend();
        } else {
            GlStateManager._disableBlend();
        }
        GlStateManager._blendFuncSeparate(svBlendFn[0], svBlendFn[1], svBlendFn[2], svBlendFn[3]);
    }

    /** Desliga o cache para a sessao e registra uma unica vez no log. */
    public static void fail(Throwable t) {
        broken = true;
        offscreen = false;
        bypass = false;
        if (!warned) {
            warned = true;
            MiniaturaCpmClient.LOG.warn("Miniatura: cache desligado, voltando ao desenho original", t);
        }
    }

    public static boolean isBroken() {
        return broken;
    }
}
