package efeitosmidgard;

import cpmhotkeys.autoridade.*;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.PlayerRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;

import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * The golden aura of a punch, the colour of the Corte's ghosts: it lights on the fist as the blow leaves, runs up the
 * arm and fades. Shells of the arm itself, so it follows the pose and the bend of whatever model the player wears.
 * Each client draws it by itself, like the blows.
 */
final class AuraPunhos extends RenderLayer<PlayerRenderState, PlayerModel> {
    /** Ticks of one aura, the ticks it takes to climb the arm, and how far up it gets (1: the shoulder). */
    private static final float DURA = 12, SOBE = 5, ALTURA = 0.9f;
    /** Each shell's size, opacity and colour, from the hot core out. */
    private static final float[][] CASCAS = {{1.1f, 0.6f, 255, 228, 150}, {1.22f, 0.32f, 255, 196, 70},
            {1.38f, 0.15f, 255, 165, 40}};

    private static int jogador = -1;
    private static boolean forte;
    /** When each hand's aura started (game ticks): right, left. */
    private static final float[] INICIO = {-1000, -1000};

    AuraPunhos(RenderLayerParent<PlayerRenderState, PlayerModel> pai) {
        super(pai);
    }

    /** Lights the aura of hand {@code membro} (R or L) of p now. */
    static void acender(AbstractClientPlayer p, char membro, boolean forteAgora) {
        if (jogador != p.getId()) {
            INICIO[0] = INICIO[1] = -1000;
        }
        jogador = p.getId();
        forte = forteAgora;
        INICIO[membro == 'R' ? 0 : 1] = agora(Minecraft.getInstance());
    }

    private static float agora(Minecraft mc) {
        return mc.level == null ? 0 : mc.level.getGameTime() + mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource fonte, int luz, PlayerRenderState s, float yRot, float xRot) {
        if (s.id != jogador) {
            return;
        }
        float t = agora(Minecraft.getInstance());
        braco(pose, fonte, luz, getParentModel().rightArm, t - INICIO[0]);
        braco(pose, fonte, luz, getParentModel().leftArm, t - INICIO[1]);
    }

    private static void braco(PoseStack pose, MultiBufferSource fonte, int luz, ModelPart b, float u) {
        if (u < 0 || u >= DURA) {
            return;
        }
        float forca = Math.min(1, u / 1.5f) * (1 - Mth.clamp((u - DURA * 0.5f) / (DURA * 0.5f), 0, 1));
        float alcance = Math.max(0.2f, Math.min(1, u / SOBE) * ALTURA);
        float pulso = 1 + 0.05f * Mth.sin(u * 2.4f), mais = forte ? 1.3f : 1;
        // the shoulder and the arm's length, where the vertices will be: how far up each one is comes from them
        pose.pushPose();
        b.translateAndRotate(pose);
        Matrix4f m = pose.last().pose();
        Vector3f ombro = m.transformPosition(0, -2 / 16f, 0, new Vector3f());
        float comprimento = ombro.distance(m.transformPosition(0, 10 / 16f, 0, new Vector3f()));
        pose.popPose();
        float px = b.x / 16, py = b.y / 16, pz = b.z / 16;
        for (float[] c : CASCAS) {
            float e = 1 + (c[0] - 1) * pulso * mais;
            pose.pushPose();
            pose.translate(px, py, pz);
            pose.scale(e, e, e);
            pose.translate(-px, -py, -pz);
            b.render(pose, new Brilho(fonte.getBuffer(RenderType.lightning()), ombro, comprimento * 0.8f * e, alcance,
                    (int) c[2], (int) c[3], (int) c[4], Math.min(1, c[1] * forca * mais)), luz, OverlayTexture.NO_OVERLAY);
            pose.popPose();
        }
    }

    /** Any geometry, in one flat colour: full on the hand, gone past where the aura has climbed to. */
    private static final class Brilho implements VertexConsumer {
        private final VertexConsumer b;
        private final Vector3f ombro;
        private final float comprimento, alcance, alfa;
        private final int r, g, bl;

        Brilho(VertexConsumer b, Vector3f ombro, float comprimento, float alcance, int r, int g, int bl, float alfa) {
            this.b = b;
            this.ombro = ombro;
            this.comprimento = comprimento;
            this.alcance = alcance;
            this.r = r;
            this.g = g;
            this.bl = bl;
            this.alfa = alfa;
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            float mao = Math.min(1, ombro.distance(x, y, z) / comprimento);
            float a = alfa * Mth.clamp((mao - (1 - alcance)) / 0.35f, 0, 1);
            b.addVertex(x, y, z).setColor(r, g, bl, (int) (a * 255));
            return this;
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            return this;
        }
    }
}
