package pingmidgard;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.CoreShaders;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4fStack;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Feedback so para quem pingou: um olho riscado acima da cabeca de quem esta por perto e nao vai
 * ver o ping (sem o mod, fora dos alvos do ping, silenciou voce ou esta longe demais da marca).
 * A lista vem do Worker (resposta "cegos"); nada disso e mostrado aos outros.
 */
final class Cegos {
    private static final ResourceLocation ICONE = ResourceLocation.fromNamespaceAndPath("pingmidgard", "textures/cego.png");
    private static final float LADO = 0.42f;

    private static final Set<String> NOMES = new HashSet<>();
    private static String dim;
    private static BlockPos pos;
    private static long ate, desde, dur;

    private Cegos() {}

    /** Nicks de conta (minusculos) dos outros jogadores carregados agora, para o Worker conferir. */
    static List<String> perto() {
        Minecraft mc = Minecraft.getInstance();
        List<String> l = new ArrayList<>();
        if (mc.level == null) return l;
        for (Player p : mc.level.players()) {
            if (p == mc.player) continue;
            l.add(p.getGameProfile().getName().toLowerCase(Locale.ROOT));
            if (l.size() >= 60) break;
        }
        return l;
    }

    /** Novo ping meu: limpa o anterior e espera a resposta do Worker. */
    static void pingou(String d, BlockPos p, int segundos) {
        NOMES.clear();
        dim = d;
        pos = p.immutable();
        desde = System.currentTimeMillis();
        dur = Perfil.duracao(segundos) * 1000L;
        ate = desde + dur;
    }

    /** Resposta do Worker (ou todos, quando o ping nao saiu daqui). */
    static void definir(List<String> nomes) {
        if (System.currentTimeMillis() > ate) return;
        NOMES.clear();
        for (String n : nomes) NOMES.add(n.toLowerCase(Locale.ROOT));
    }

    static void limpar() {
        NOMES.clear();
        ate = 0;
    }

    private static boolean cego(Player p) {
        if (NOMES.contains(p.getGameProfile().getName().toLowerCase(Locale.ROOT))) return true;
        // quem recebe so desenha marcas a ate ALCANCE blocos dele
        return pos != null && Math.sqrt(p.distanceToSqr(pos.getCenter())) > PingMod.ALCANCE;
    }

    static void desenhar(Camera cam, float parcial, org.joml.Matrix4f posicao) {
        long agora = System.currentTimeMillis();
        if (agora > ate) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || !mc.level.dimension().location().toString().equals(dim)) return;
        List<Player> lista = new ArrayList<>();
        for (Player p : mc.level.players()) if (p != mc.player && !p.isInvisibleTo(mc.player) && cego(p)) lista.add(p);
        if (lista.isEmpty()) return;

        float t = (agora - desde) / 1000f, resta = (ate - agora) / 1000f;
        float fade = Mth.clamp(Math.min(t / 0.25f, resta / 0.6f), 0f, 1f);
        Vec3 olho = cam.getPosition();
        Vector3f dir = new Vector3f(cam.getLeftVector()).negate();
        Vector3f cima = new Vector3f(cam.getUpVector());

        Matrix4fStack mv = RenderSystem.getModelViewStack();
        mv.pushMatrix();
        mv.set(posicao);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.depthMask(false);
        RenderSystem.setShader(CoreShaders.POSITION_TEX_COLOR);
        RenderSystem.setShaderTexture(0, ICONE);
        // fantasma fraco atraves de paredes, depois normal
        for (int fantasma = 1; fantasma >= 0; fantasma--) {
            if (fantasma == 1) RenderSystem.disableDepthTest();
            else RenderSystem.enableDepthTest();
            float a = fade * (fantasma == 1 ? 0.35f : 1f);
            BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            for (Player p : lista) {
                Vec3 v = p.getPosition(parcial);
                // acima da plaqueta de nome (que fica em altura + 0.5)
                double y = v.y + p.getBbHeight() + (p.isCrouching() ? 0.75 : 0.95) + 0.04 * Mth.sin(t * 3f);
                double cx = v.x - olho.x, cy = y - olho.y, cz = v.z - olho.z;
                double d = Math.sqrt(cx * cx + cy * cy + cz * cz);
                float h = (float) (LADO / 2 * Math.max(1, d / 24)); // longe, mantem um tamanho legivel
                Vector3f c = new Vector3f((float) cx, (float) cy, (float) cz);
                canto(bb, c, dir, cima, -h, h, 0, 0, a);
                canto(bb, c, dir, cima, -h, -h, 0, 1, a);
                canto(bb, c, dir, cima, h, -h, 1, 1, a);
                canto(bb, c, dir, cima, h, h, 1, 0, a);
            }
            MeshData mesh = bb.build();
            if (mesh != null) BufferUploader.drawWithShader(mesh);
        }
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
        mv.popMatrix();
    }

    private static void canto(BufferBuilder bb, Vector3f c, Vector3f dir, Vector3f cima, float x, float y, float u, float v, float a) {
        bb.addVertex(c.x + dir.x * x + cima.x * y, c.y + dir.y * x + cima.y * y, c.z + dir.z * x + cima.z * y)
                .setUv(u, v).setColor(1f, 1f, 1f, a);
    }
}
