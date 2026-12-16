package pingmidgard;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.CoreShaders;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4fStack;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Marcas ativas e o desenho delas: anel fino e suave no topo do bloco, uma linha de luz
 * e uma seta-gema de cabeca para baixo flutuando em cima. Atras de paredes vira um fantasma.
 */
final class Marcas {
    /** face = lado do bloco marcado (o anel fica deitado nele); alvo = jogador marcado (a marca o segue). */
    private record Marca(UUID de, String nome, String dim, BlockPos pos, long criada, int cor, String img,
                         String texto, Direction face, UUID alvo, long dur) {}

    private static final List<Marca> ATIVAS = new ArrayList<>();
    private static final MultiBufferSource.BufferSource TEXTO = MultiBufferSource.immediate(new ByteBufferBuilder(2048));

    /** Ate essa distancia a marca tem tamanho real; depois cresce para manter o tamanho na tela. */
    private static final double TAMANHO_REAL_ATE = 18;
    /** Alem disso a marca e desenhada mais perto (encolhida na mesma proporcao), longe do plano de corte. */
    private static final double MAX_DESENHO = 160;
    private static final Vector3f LUZ = new Vector3f(0.35f, 1f, 0.55f).normalize();

    // dimensoes em blocos, origem no centro do topo do bloco marcado
    private static final int SEG = 64;
    private static final float CHAO = 0.02f;
    private static final float ANEL_R = 0.44f, ANEL_W = 0.035f, ANEL_PENA = 0.09f;
    private static final float GEMA_Y = 0.80f, GEMA_ALT = 0.40f, GEMA_LARG = 0.17f, GEMA_TOPO = 0.07f;
    private static final float LINHA_W = 0.010f;

    private enum Passo { FANTASMA, SOLIDO, EFEITO }

    static final boolean JM = net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("journeymap");

    private Marcas() {}

    /** cor null = automatica pelo uuid; img = sha256 do png que substitui a seta (ou null). */
    static void adicionar(UUID de, String nome, String dim, BlockPos pos, Integer cor, String img,
                          String texto, Direction face, UUID alvo, int segundos) {
        tirar(de); // uma marca por jogador: a nova substitui a anterior
        if (img != null) Imagens.textura(img); // ja comeca a baixar
        ATIVAS.add(new Marca(de, nome, dim, pos.immutable(), System.currentTimeMillis(),
                cor != null ? cor : cor(de), img, texto, face != null ? face : Direction.UP, alvo,
                Perfil.duracao(segundos) * 1000L));
        if (JM) JMapa.mostrar(de, nome, dim, pos, cor != null ? cor : cor(de), Perfil.duracao(segundos) * 1000L);
    }

    /** Tira a marca ativa de {@code de}, se houver. */
    static void tirar(UUID de) {
        ATIVAS.removeIf(m -> m.de.equals(de));
        if (JM) JMapa.tirar(de);
    }

    static void limpar() {
        ATIVAS.clear();
        if (JM) JMapa.limpar();
    }

    /** Cor fixa por jogador (RGB), em tom pastel. */
    static int cor(UUID de) {
        float h = (de.hashCode() & 0xFFFF) / 65536f;
        return Mth.hsvToRgb(h, 0.45f, 1f);
    }

    /** Chamado pelo evento de render do loader (Fabric: WorldRenderEvents.LAST; NeoForge: RenderLevelStageEvent). */
    static void desenhar(Camera cam, float parcialTick, org.joml.Matrix4f posicao) {
        if (ATIVAS.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        long agora = System.currentTimeMillis();
        ATIVAS.removeIf(m -> agora - m.criada > m.dur);
        String dim = mc.level.dimension().location().toString();
        List<Marca> aqui = ATIVAS.stream().filter(m -> m.dim.equals(dim)).toList();
        if (aqui.isEmpty()) return;

        Vec3 olho = cam.getPosition();
        parcial = parcialTick;

        // Mesma matriz de visao que o mundo usou neste quadro. Com shaders do Iris o balanco do
        // dano e da caminhada vem nela (e nao na projecao); sem ela a marca "solta" do bloco.
        Matrix4fStack mv = RenderSystem.getModelViewStack();
        mv.pushMatrix();
        mv.set(posicao);

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.setShader(CoreShaders.POSITION_COLOR);

        // 1) fantasma: atravessa paredes, translucido
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        lote(aqui, olho, agora, Passo.FANTASMA);
        // 2) gema solida, com profundidade
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        lote(aqui, olho, agora, Passo.SOLIDO);
        // 3) anel, brilho, pulso e linha de luz (sem gravar profundidade)
        RenderSystem.depthMask(false);
        lote(aqui, olho, agora, Passo.EFEITO);
        // 4) imagens personalizadas no lugar da gema: fantasma atraves de paredes, depois normal
        imagens(aqui, cam, olho, agora);

        // nome e distancia acima da gema
        RenderSystem.disableDepthTest();
        Font fonte = mc.font;
        PoseStack ps = new PoseStack();
        for (Marca m : aqui) {
            Pincel p = pincel(m, olho, agora);
            Imagens.Pronta img = Imagens.textura(m.img);
            float alto = p.extra + (img != null ? GEMA_Y + alturaImg(img) + 0.22f : GEMA_Y + GEMA_ALT + GEMA_TOPO + 0.30f);
            Vector3f topo = p.ponto(0, alto + p.flutua, 0);
            float sc = (float) Math.max(0.018, 0.0022 * topo.length());
            ps.pushPose();
            ps.translate(topo.x, topo.y, topo.z);
            ps.mulPose(cam.rotation());
            ps.scale(sc, -sc, sc);
            int a = Math.max(8, (int) (p.fade * 255)) << 24;
            MutableComponent txt = Component.literal(m.nome).withColor(m.cor);
            if (m.texto != null) txt.append(Component.literal(" · " + m.texto).withColor(0xFFFFFF));
            txt.append(Component.literal("  " + Math.round(p.dist) + " m").withColor(0xDADADA));
            fonte.drawInBatch(txt, -fonte.width(txt) / 2f, 0, a | 0xFFFFFF, true, ps.last().pose(), TEXTO,
                    Font.DisplayMode.SEE_THROUGH, 0, LightTexture.FULL_BRIGHT);
            ps.popPose();
        }
        TEXTO.endBatch();

        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
        mv.popMatrix();
    }

    /**
     * Pings fora do campo de visao: uma seta no canto da tela aponta para onde olhar, com o nome e a
     * distancia. Chamado pelo evento de HUD; so desenha o que nao aparece na tela.
     */
    static void bordas(net.minecraft.client.gui.GuiGraphics g, float parcialTick) {
        if (ATIVAS.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.options.hideGui) return;
        Camera cam = mc.gameRenderer.getMainCamera();
        String dim = mc.level.dimension().location().toString();
        long agora = System.currentTimeMillis();
        Vec3 olho = cam.getPosition();
        Vector3f frente = cam.getLookVector(), esq = cam.getLeftVector(), cima = cam.getUpVector();
        int W = g.guiWidth(), H = g.guiHeight();
        double tanV = Math.tan(Math.toRadians(mc.options.fov().get()) / 2);
        double tanH = tanV * W / (double) H;
        float cx = W / 2f, cy = H / 2f, margem = 22f;
        Font fonte = mc.font;
        for (Marca m : ATIVAS) {
            if (!m.dim.equals(dim) || agora - m.criada > m.dur) continue;
            Vec3 alvo = m.pos.getCenter().add(0, 0.8, 0);
            if (m.alvo != null) {
                for (Player pl : mc.level.players()) {
                    if (pl.getUUID().equals(m.alvo)) {
                        alvo = pl.getPosition(parcialTick).add(0, pl.getBbHeight() + 0.1, 0);
                        break;
                    }
                }
            }
            Vec3 v = alvo.subtract(olho);
            double dist = v.length();
            if (dist < 1e-3) continue;
            Vector3f d = new Vector3f((float) v.x, (float) v.y, (float) v.z);
            double f = d.dot(frente), l = d.dot(esq), u = d.dot(cima);
            if (f > 0.05) {
                double nx = l / f / tanH, ny = u / f / tanV; // -1..1 na tela
                if (Math.abs(nx) < 0.97 && Math.abs(ny) < 0.97) continue; // visivel: ja tem a marca no mundo
            }
            // direcao na tela (x para a direita, y para baixo); atras de voce so importa o lado
            double sx = -l, sy = -u;
            double n = Math.hypot(sx, sy);
            if (n < 1e-4) { sx = 0; sy = 1; n = 1; }
            sx /= n; sy /= n;
            double ex = cx - margem, ey = cy - margem;
            double t = Math.min(sx != 0 ? ex / Math.abs(sx) : 1e9, sy != 0 ? ey / Math.abs(sy) : 1e9);
            float px = (float) (cx + sx * t), py = (float) (cy + sy * t);
            float fade = Mth.clamp((m.dur - (agora - m.criada)) / 600f, 0f, 1f);
            int a = Math.max(20, (int) (fade * 255));
            float ang = (float) Math.atan2(sy, sx);
            var ps = g.pose();
            ps.pushPose();
            ps.translate(px, py, 0);
            ps.mulPose(com.mojang.math.Axis.ZP.rotation(ang));
            int cor = (a << 24) | m.cor, sombra = ((a * 2 / 3) << 24) | 0x101010;
            // seta apontando para +x: triangulo de linhas (sombra um pouco maior por baixo)
            for (int i = -7; i <= 7; i++) {
                int meio = Math.max(0, (7 - i) * 6 / 14 + (i < -3 ? 1 : 0));
                g.fill(i, -meio - 1, i + 1, meio + 2, sombra);
            }
            for (int i = -6; i <= 6; i++) {
                int meio = Math.max(0, (6 - i) * 5 / 12);
                g.fill(i, -meio, i + 1, meio + 1, cor);
            }
            ps.popPose();
            String txt = m.nome + " " + Math.round(dist) + " m";
            int tw = fonte.width(txt);
            // texto do lado de dentro da seta, sem sair da tela
            float tx = Mth.clamp(px - (float) sx * 0.0f - tw / 2f - (float) sx * (tw / 2f + 12), 2, W - tw - 2);
            float ty = Mth.clamp(py - 4 - (float) sy * 14, 2, H - 10);
            g.drawString(fonte, txt, (int) tx, (int) ty, (a << 24) | 0xFFFFFF, true);
        }
    }

    private static void lote(List<Marca> marcas, Vec3 olho, long agora, Passo passo) {
        BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (Marca m : marcas) {
            Pincel p = pincel(m, olho, agora);
            p.bb = bb;
            boolean semImg = Imagens.textura(m.img) == null;
            switch (passo) {
                case FANTASMA -> {
                    p.mult = 0.30f;
                    anel(p);
                    if (semImg) gema(p);
                }
                case SOLIDO -> {
                    p.mult = 1f;
                    if (semImg) gema(p);
                }
                case EFEITO -> {
                    p.mult = 1f;
                    anel(p);
                    pulso(p);
                    if (p.extra == 0) linha(p);
                }
            }
        }
        MeshData mesh = bb.build();
        if (mesh != null) BufferUploader.drawWithShader(mesh);
    }

    /** Altura (em blocos, antes da escala) da imagem que substitui a gema: cabe em 0.8 x 1.1. */
    private static float alturaImg(Imagens.Pronta img) {
        return Math.min(0.8f, 1.1f / Math.max(0.05f, img.proporcao()));
    }

    /** Imagem do jogador virada para a camera, com a base onde ficaria a ponta da gema. */
    private static void imagens(List<Marca> marcas, Camera cam, Vec3 olho, long agora) {
        Vector3f dir = new Vector3f(cam.getLeftVector()).negate();
        Vector3f cima = new Vector3f(cam.getUpVector());
        RenderSystem.setShader(CoreShaders.POSITION_TEX_COLOR);
        for (int fantasma = 1; fantasma >= 0; fantasma--) {
            if (fantasma == 1) RenderSystem.disableDepthTest();
            else RenderSystem.enableDepthTest();
            RenderSystem.depthMask(false);
            for (Marca m : marcas) {
                Imagens.Pronta img = Imagens.textura(m.img);
                if (img == null) continue;
                Pincel p = pincel(m, olho, agora);
                p.giroAtual = 0;
                float e = Math.max(0f, p.surge);
                float h = alturaImg(img);
                float hh = h / 2f * p.s * e, hw = h * img.proporcao() / 2f * p.s * e;
                Vector3f c = p.ponto(0, p.extra + GEMA_Y + p.flutua + h / 2f, 0);
                float a = Mth.clamp(p.fade * (fantasma == 1 ? 0.30f : 1f), 0f, 1f);
                RenderSystem.setShaderTexture(0, img.loc());
                BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
                canto(bb, c, dir, cima, -hw, hh, 0, 0, a);
                canto(bb, c, dir, cima, -hw, -hh, 0, 1, a);
                canto(bb, c, dir, cima, hw, -hh, 1, 1, a);
                canto(bb, c, dir, cima, hw, hh, 1, 0, a);
                MeshData mesh = bb.build();
                if (mesh != null) BufferUploader.drawWithShader(mesh);
            }
        }
        RenderSystem.setShader(CoreShaders.POSITION_COLOR);
    }

    private static void canto(BufferBuilder bb, Vector3f c, Vector3f dir, Vector3f cima, float x, float y, float u, float v, float a) {
        bb.addVertex(c.x + dir.x * x + cima.x * y, c.y + dir.y * x + cima.y * y, c.z + dir.z * x + cima.z * y)
                .setUv(u, v).setColor(1f, 1f, 1f, a);
    }

    /** Estado de desenho de uma marca: origem relativa a camera, escala, giro e animacao. */
    private static Pincel pincel(Marca m, Vec3 olho, long agora) {
        Pincel p = new Pincel();
        float t = (agora - m.criada) / 1000f;
        float dur = m.dur / 1000f;
        p.t = t;
        float sai = Mth.clamp((dur - t) / 0.6f, 0f, 1f);
        p.fade = sai * sai * (3 - 2 * sai);
        p.surge = voltaSuave(Mth.clamp(t / 0.45f, 0f, 1f));
        // desce do alto ao aparecer, flutua de leve e sobe um pouco ao sumir
        p.flutua = 0.05f * Mth.sin(t * 2.6f) + (1 - p.surge) * 0.9f + (1 - p.fade) * 0.25f;
        p.giro = t * 1.1f;
        Vec3 o = origem(m, p);
        double cx = o.x - olho.x, cy = o.y - olho.y, cz = o.z - olho.z;
        double d = Math.sqrt(cx * cx + cy * cy + cz * cz);
        p.dist = d;
        double s = Math.max(1, d / TAMANHO_REAL_ATE);
        double k = d > MAX_DESENHO ? MAX_DESENHO / d : 1;
        p.ox = (float) (cx * k);
        p.oy = (float) (cy * k);
        p.oz = (float) (cz * k);
        p.s = (float) (s * k);
        int c = m.cor;
        p.r = (c >> 16 & 255) / 255f;
        p.g = (c >> 8 & 255) / 255f;
        p.b = (c & 255) / 255f;
        return p;
    }

    private static float parcial = 1f;

    /**
     * Ponto onde a marca nasce e a base local: o eixo "para cima" da marca e a normal da face
     * marcada (anel deitado no topo, de pe numa parede, de cabeca para baixo no teto). Jogador
     * marcado: anel nos pes e a seta acima da cabeca, seguindo enquanto ele estiver visivel.
     */
    private static Vec3 origem(Marca m, Pincel p) {
        Minecraft mc = Minecraft.getInstance();
        if (m.alvo != null && mc.level != null) {
            for (Player pl : mc.level.players()) {
                if (pl.getUUID().equals(m.alvo)) {
                    p.extra = pl.getBbHeight() + 0.1f;
                    return pl.getPosition(parcial);
                }
            }
        }
        Direction f = m.alvo != null ? Direction.UP : m.face;
        Vector3f n = f.step();
        p.ey.set(n);
        if (f.getAxis() == Direction.Axis.Y) {
            p.ex.set(1, 0, 0);
            p.ez.set(0, 0, f == Direction.UP ? 1 : -1);
        } else {
            p.ez.set(0, 1, 0);
            p.ex.set(new Vector3f(p.ey).cross(p.ez));
        }
        if (m.alvo != null) {
            // jogador fora de vista: fica onde ele estava (pos = bloco dos pes)
            p.extra = 1.9f;
            return new Vec3(m.pos.getX() + 0.5, m.pos.getY(), m.pos.getZ() + 0.5);
        }
        Vec3 c = m.pos.getCenter();
        return new Vec3(c.x + n.x * 0.5, c.y + n.y * 0.5, c.z + n.z * 0.5);
    }

    /** Ease-out com um pequeno passo alem do fim (efeito "mola"). */
    private static float voltaSuave(float x) {
        float c1 = 1.4f, c3 = c1 + 1, u = x - 1;
        return 1 + c3 * u * u * u + c1 * u * u;
    }

    // ---------- formas ----------

    /** Anel fino com bordas que se desfazem, e um veu de brilho bem leve por dentro. */
    private static void anel(Pincel p) {
        p.giroAtual = 0;
        float e = Math.max(0, p.surge) * (1 + (1 - p.fade) * 0.12f);
        float ri = (ANEL_R - ANEL_W) * e, ro = (ANEL_R + ANEL_W) * e, f = ANEL_PENA * e;
        float a = p.fade * p.mult;
        faixa(p, ri - f, ri, 0, a * 0.9f, 0.35f);
        faixa(p, ri, ro, a * 0.9f, a * 0.9f, 0.35f);
        faixa(p, ro, ro + f, a * 0.9f, 0, 0.35f);
        // veu: transparente no centro, mais forte perto do anel
        faixa(p, 0, ri - f, 0, a * 0.16f, 0f);
    }

    /** Onda que nasce no anel e se espalha, repetindo com calma. */
    private static void pulso(Pincel p) {
        p.giroAtual = 0;
        float fase = (p.t / 1.6f) % 1f;
        float r = ANEL_R + fase * 0.85f, w = 0.016f + fase * 0.02f;
        float a = p.fade * (1 - fase) * (1 - fase) * 0.55f * Math.max(0, p.surge);
        faixa(p, r - w - 0.05f, r - w, 0, a, 0.25f);
        faixa(p, r - w, r + w, a, a, 0.25f);
        faixa(p, r + w, r + w + 0.05f, a, 0, 0.25f);
    }

    /** Linha de luz fina ligando a ponta da gema ao chao, sempre virada para a camera. */
    private static void linha(Pincel p) {
        p.giroAtual = 0;
        // direcao da camera no plano local da marca (x, z), e a perpendicular a ela
        float vx = p.ox * p.ex.x + p.oy * p.ex.y + p.oz * p.ex.z, vz = p.ox * p.ez.x + p.oy * p.ez.y + p.oz * p.ez.z;
        float px = -vz, pz = vx, n = (float) Math.sqrt(px * px + pz * pz);
        if (n < 1e-4f) return;
        px = px / n * LINHA_W;
        pz = pz / n * LINHA_W;
        float yTopo = p.extra + GEMA_Y + p.flutua - 0.04f, yBase = CHAO + 0.01f;
        if (yTopo <= yBase) return;
        float a = p.fade * 0.55f * Math.max(0, p.surge);
        float[] claro = branco(p, 0.5f);
        p.cor(claro[0], claro[1], claro[2], a);
        Vector3f t0 = p.ponto(-px, yTopo, -pz), t1 = p.ponto(px, yTopo, pz);
        p.cor(claro[0], claro[1], claro[2], a * 0.15f);
        Vector3f b1 = p.ponto(px, yBase, pz), b0 = p.ponto(-px, yBase, -pz);
        p.v(b0, a * 0.15f);
        p.v(b1, a * 0.15f);
        p.v(t1, a);
        p.v(t0, a);
    }

    /**
     * Seta-gema de cabeca para baixo: piramide de 4 lados apontando para o bloco, com um
     * tampo baixo em cima (como um diamante lapidado). Ponta na cor do jogador, topo mais claro.
     */
    private static void gema(Pincel p) {
        p.giroAtual = p.giro;
        float a = p.fade * p.mult;
        if (a <= 0.004f) return;
        float y0 = p.extra + GEMA_Y + p.flutua, y1 = y0 + GEMA_ALT, y2 = y1 + GEMA_TOPO;
        float w = GEMA_LARG, wt = GEMA_LARG * 0.45f;
        Vector3f bico = p.ponto(0, y0, 0);
        Vector3f[] cinta = {p.ponto(w, y1, 0), p.ponto(0, y1, w), p.ponto(-w, y1, 0), p.ponto(0, y1, -w)};
        Vector3f[] mesa = {p.ponto(wt, y2, 0), p.ponto(0, y2, wt), p.ponto(-wt, y2, 0), p.ponto(0, y2, -wt)};
        Vector3f centro = p.ponto(0, (y0 + y2) / 2, 0);
        for (int i = 0; i < 4; i++) {
            int j = (i + 1) % 4;
            // pavilhao (parte de baixo): da ponta ate a cinta
            float luz = p.luz(bico, cinta[i], cinta[j], centro);
            p.tri(bico, cinta[i], cinta[j], luz, 0f, 0.38f, a);
            // coroa (parte de cima): da cinta ate a mesa
            luz = p.luz(cinta[i], cinta[j], mesa[j], centro);
            p.quad(cinta[i], cinta[j], mesa[j], mesa[i], luz, 0.42f, 0.62f, a);
        }
        float luz = p.luz(mesa[0], mesa[1], mesa[2], centro);
        p.quad(mesa[0], mesa[1], mesa[2], mesa[3], luz, 0.70f, 0.70f, a);
        p.giroAtual = 0;
    }

    /** Coroa circular no chao entre os raios r0 e r1, com alfa indo de a0 a a1 e cor clareada. */
    private static void faixa(Pincel p, float r0, float r1, float a0, float a1, float clareia) {
        if (r1 <= r0 || (a0 <= 0.004f && a1 <= 0.004f)) return;
        float[] c = branco(p, clareia);
        p.cor(c[0], c[1], c[2], 1);
        for (int i = 0; i < SEG; i++) {
            float t0 = Mth.TWO_PI * i / SEG, t1 = Mth.TWO_PI * (i + 1) / SEG;
            float c0 = Mth.cos(t0), s0 = Mth.sin(t0), c1 = Mth.cos(t1), s1 = Mth.sin(t1);
            p.v(p.ponto(c0 * r0, CHAO, s0 * r0), a0);
            p.v(p.ponto(c0 * r1, CHAO, s0 * r1), a1);
            p.v(p.ponto(c1 * r1, CHAO, s1 * r1), a1);
            p.v(p.ponto(c1 * r0, CHAO, s1 * r0), a0);
        }
    }

    /** Cor do jogador misturada com branco. */
    private static float[] branco(Pincel p, float k) {
        return new float[]{Mth.lerp(k, p.r, 1f), Mth.lerp(k, p.g, 1f), Mth.lerp(k, p.b, 1f)};
    }

    private static final class Pincel {
        BufferBuilder bb;
        float ox, oy, oz, s;
        float r, g, b, mult = 1f;
        float t, fade, surge, flutua, giro, giroAtual;
        /** Altura extra da seta (jogador marcado: acima da cabeca). */
        float extra;
        double dist;
        /** Base local: ey = normal da face marcada. */
        final Vector3f ex = new Vector3f(1, 0, 0), ey = new Vector3f(0, 1, 0), ez = new Vector3f(0, 0, 1);
        private float cr, cg, cb;

        /** Ponto local (centro da face marcada = origem) para relativo a camera. */
        Vector3f ponto(float x, float y, float z) {
            float c = Mth.cos(giroAtual), sn = Mth.sin(giroAtual);
            float lx = (x * c - z * sn) * s, ly = y * s, lz = (x * sn + z * c) * s;
            return new Vector3f(ex.x * lx + ey.x * ly + ez.x * lz + ox,
                    ex.y * lx + ey.y * ly + ez.y * lz + oy,
                    ex.z * lx + ey.z * ly + ez.z * lz + oz);
        }

        void cor(float r, float g, float b, float ignorado) {
            cr = r;
            cg = g;
            cb = b;
        }

        void v(Vector3f p, float a) {
            bb.addVertex(p.x, p.y, p.z).setColor(cr, cg, cb, Mth.clamp(a, 0f, 1f));
        }

        /** Luz de uma face pela normal (virada para longe do ponto "dentro"). */
        float luz(Vector3f a, Vector3f b2, Vector3f c, Vector3f dentro) {
            Vector3f n = new Vector3f(b2).sub(a).cross(new Vector3f(c).sub(a));
            if (n.lengthSquared() < 1e-12f) return 1f;
            n.normalize();
            Vector3f meio = new Vector3f(a).add(b2).add(c).div(3);
            if (n.dot(meio.sub(dentro)) < 0) n.negate();
            return 0.70f + 0.40f * Math.max(0f, n.dot(LUZ));
        }

        /** Triangulo (quad degenerado): o primeiro vertice com clareamento k0, os outros com k1. */
        void tri(Vector3f a, Vector3f b2, Vector3f c, float luz, float k0, float k1, float alfa) {
            tom(luz, k0);
            v(a, alfa);
            tom(luz, k1);
            v(b2, alfa);
            v(c, alfa);
            v(c, alfa);
        }

        /** Quad: os dois primeiros vertices com clareamento k0, os dois ultimos com k1. */
        void quad(Vector3f a, Vector3f b2, Vector3f c, Vector3f d, float luz, float k0, float k1, float alfa) {
            tom(luz, k0);
            v(a, alfa);
            v(b2, alfa);
            tom(luz, k1);
            v(c, alfa);
            v(d, alfa);
        }

        private void tom(float luz, float k) {
            cr = Math.min(1f, Mth.lerp(k, r, 1f) * luz);
            cg = Math.min(1f, Mth.lerp(k, g, 1f) * luz);
            cb = Math.min(1f, Mth.lerp(k, b, 1f) * luz);
        }
    }
}
