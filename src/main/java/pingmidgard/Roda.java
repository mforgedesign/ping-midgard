package pingmidgard;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.Util;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import org.joml.Matrix4f;

import java.util.List;
import java.util.Locale;

/**
 * Roda de pings em forma de disco: 7 fatias (6 pings + ajustes) separadas por filetes claros, em
 * volta de um circulo central (ping padrao) com anel na cor do jogador. Cada fatia mostra o PNG do
 * ping, o nome embaixo e o atalho, se houver. Guarda o estado das animacoes, entao cada tela tem a
 * sua instancia.
 */
final class Roda {
    /** Raios (pixels da interface, antes da escala): circulo central, inicio das fatias, borda. */
    static final float R_CENTRO = 21, R_IN = 26, R_OUT = 108;
    /** Quanto a roda ocupa a partir do centro, contando o destaque. */
    static final int ALCANCE = 112;
    private static final int FATIAS = Perfil.PINGS + 1;
    private static final float PASSO = 360f / FATIAS;
    /** Subopcao "Pingar a mim mesmo": faixa logo depois da fatia e a etiqueta com o nome. */
    private static final float SUB_IN = R_OUT + 5, SUB_OUT = R_OUT + 21, ETIQUETA_L = 86, ETIQUETA_A = 13;
    private static final String SUB_NOME = "Pingar a mim mesmo";

    private float escala;
    private final long aberta = Util.getMillis();
    private final float[] brilho = new float[FATIAS + 1];
    private long ultimo = Util.getMillis();
    private int subDe = Ui.NENHUM;
    private long subDesde;

    Roda(float escala) {
        this.escala = escala;
    }

    void escala(float e) {
        escala = e;
    }

    float escala() {
        return escala;
    }

    // ---------- geometria ----------

    /** Angulo (graus, 0 = direita, sentido horario na tela) do meio da fatia {@code s} (1..10).
     *  Ajustes fica no norte; os pings 1..9 seguem no sentido horario. */
    static float meio(int s) {
        return -90 + (s == Ui.CONFIG ? 0 : s) * PASSO;
    }

    /** Setor sob o mouse. {@code longe}: fora do disco ainda conta pelo angulo (roda de soltar). */
    int setor(double mx, double my, int cx, int cy, boolean longe) {
        double dx = (mx - cx) / escala, dy = (my - cy) / escala, d = Math.sqrt(dx * dx + dy * dy);
        if (d <= R_IN) return Ui.CENTRO;
        if (!longe && d > R_OUT + 2) return Ui.NENHUM;
        double a = Math.toDegrees(Math.atan2(dy, dx)) + 90 + PASSO / 2;
        a = ((a % 360) + 360) % 360;
        int i = (int) (a / PASSO) % FATIAS;
        return i == 0 ? Ui.CONFIG : i;
    }

    /** Setores que expandem a subopcao: o ping padrao e os pings configurados. */
    static boolean temSub(int s) {
        return s == Ui.CENTRO || (s >= 1 && s <= Perfil.PINGS && !Perfil.SLOTS[s].vazio());
    }

    /** Retangulo {x0, y0, x1, y1} da etiqueta do setor {@code s}, em relacao ao centro, sem escala. */
    private static float[] etiqueta(int s) {
        if (s == Ui.CENTRO) return new float[]{-ETIQUETA_L / 2, R_IN + 1, ETIQUETA_L / 2, R_IN + 1 + ETIQUETA_A};
        double a = Math.toRadians(meio(s));
        float r = (SUB_IN + SUB_OUT) / 2, ax = (float) Math.cos(a) * r, ay = (float) Math.sin(a) * r;
        float x0 = Math.abs(ax) < 1 ? -ETIQUETA_L / 2 : ax >= 0 ? ax : ax - ETIQUETA_L; // fatia no sul: centrada
        return new float[]{x0, ay - ETIQUETA_A / 2, x0 + ETIQUETA_L, ay + ETIQUETA_A / 2};
    }

    /** Mouse sobre a subopcao do setor {@code s} (a faixa, na direcao dele, ou a etiqueta). */
    boolean naSub(double mx, double my, int cx, int cy, int s) {
        double dx = (mx - cx) / escala, dy = (my - cy) / escala, d = Math.sqrt(dx * dx + dy * dy);
        float[] e = etiqueta(s);
        if (dx >= e[0] && dx <= e[2] && dy >= e[1] && dy <= e[3]) return true;
        return s != Ui.CENTRO && d > R_OUT + 2 && d <= SUB_OUT && setor(mx, my, cx, cy, true) == s;
    }

    static int acento() {
        return 0xFF000000 | (Perfil.cor != null ? Perfil.cor : Marcas.cor(Ui.eu()));
    }

    // ---------- desenho ----------

    /**
     * Desenha a roda centrada em (cx, cy). {@code sobre}: setor sob o mouse (destacado);
     * {@code fixo}: setor marcado como ativo (os ajustes, na tela de configs), ou {@link Ui#NENHUM}.
     */
    void desenhar(GuiGraphics g, Font font, int cx, int cy, int sobre, int fixo) {
        long agora = Util.getMillis();
        float dt = Math.min(0.1f, (agora - ultimo) / 1000f);
        ultimo = agora;
        for (int s = 0; s <= FATIAS; s++) {
            float alvo = s == sobre ? 1 : 0;
            brilho[s] += (alvo - brilho[s]) * Math.min(1, dt * 16);
        }
        float t = Math.min(1, (agora - aberta) / 160f);
        float abre = 1 - (1 - t) * (1 - t) * (1 - t); // ease-out
        int acento = acento(), alfa = (int) (255 * abre);
        float esc = escala * (0.9f + 0.1f * abre);

        g.pose().pushPose();
        g.pose().translate(cx, cy, 0);
        g.pose().scale(esc, esc, 1);

        g.drawSpecial(fonte -> {
            VertexConsumer v = fonte.getBuffer(RenderType.gui());
            Matrix4f m = g.pose().last().pose();
            // fatias: escuras, mais claras para a borda; a destacada clareia e cresce um pouco
            for (int s = 1; s <= FATIAS; s++) {
                float b = brilho[s], fora = 4 * b;
                float a0 = meio(s) - PASSO / 2, a1 = meio(s) + PASSO / 2;
                int dentro = mix(0xC8141619, 0xE02A2F36, b), borda = mix(0xB0262A30, 0xE8414852, b);
                arco(v, m, R_IN, R_OUT + fora, a0, a1, mult(dentro, alfa), mult(borda, alfa));
                // faixa na borda: cor do jogador quando destacada (ou fixa)
                float f = Math.max(b, s == fixo ? 0.7f : 0);
                if (f > 0.01f) {
                    int c = mult(mix(0x00FFFFFF & acento, acento, f), alfa);
                    arco(v, m, R_OUT + fora - 3, R_OUT + fora, a0, a1, c, c);
                }
            }
            // filetes claros entre as fatias (largura constante)
            for (int s = 1; s <= FATIAS; s++) {
                float fora = 4 * Math.max(brilho[s], brilho[s == 1 ? FATIAS : s - 1]);
                filete(v, m, meio(s) - PASSO / 2, R_IN, R_OUT + fora, 1.6f, mult(0x70C8CCD2, alfa));
            }
            // contorno fino de fora e o vao entre o centro e as fatias
            int rim = mult(0x28FFFFFF, alfa), vao = mult(0x60000000, alfa);
            arco(v, m, R_OUT, R_OUT + 1, 0, 360, rim, rim);
            arco(v, m, R_CENTRO, R_IN, 0, 360, vao, vao);
            // centro: disco escuro com anel grosso na cor do jogador
            float bc = brilho[Ui.CENTRO], rc = R_CENTRO + 1.5f * bc;
            arco(v, m, 0, rc - 3.5f, 0, 360, mult(mix(0xF0101215, 0xF0262B32, bc), alfa),
                    mult(mix(0xF0181B20, 0xF0303640, bc), alfa));
            int anel = mult(mix(darken(acento), acento, 0.55f + 0.45f * bc), alfa);
            arco(v, m, rc - 3.5f, rc, 0, 360, anel, anel);
        });

        // conteudo de cada fatia
        g.pose().translate(0, 0, 1);
        for (int s = 1; s <= FATIAS; s++) {
            float b = brilho[s], r = (R_IN + R_OUT) / 2 + 2 + 2 * b;
            double a = Math.toRadians(meio(s));
            g.pose().pushPose();
            g.pose().translate((float) Math.cos(a) * r, (float) Math.sin(a) * r, 0);
            conteudo(g, font, s, b, alfa);
            g.pose().popPose();
        }
        g.pose().pushPose();
        float zc = 1 + 0.15f * brilho[Ui.CENTRO];
        g.pose().scale(zc, zc, 1);
        Ui.seta(g, 0, 1, mult(0xFFFFFFFF, alfa), 7);
        g.pose().popPose();
        g.pose().popPose();
    }

    /** Expande a subopcao do setor {@code s}; {@code ativa} = o mouse esta nela. */
    void desenharSub(GuiGraphics g, Font font, int cx, int cy, int s, boolean ativa) {
        if (!temSub(s)) {
            subDe = Ui.NENHUM;
            return;
        }
        long agora = Util.getMillis();
        if (s != subDe) {
            subDe = s;
            subDesde = agora;
        }
        float t = Math.min(1, (agora - subDesde) / 120f), abre = 1 - (1 - t) * (1 - t);
        int acento = acento(), alfa = Math.max(8, (int) (255 * abre));
        g.pose().pushPose();
        g.pose().translate(cx, cy, 5);
        g.pose().scale(escala, escala, 1);
        if (s != Ui.CENTRO) {
            float a0 = meio(s) - PASSO / 2 + 1, a1 = meio(s) + PASSO / 2 - 1, r1 = SUB_IN + (SUB_OUT - SUB_IN) * abre;
            int cor = mult(ativa ? mix(0xE02A2F36, acento, 0.5f) : 0xC8141619, alfa);
            g.drawSpecial(fonte -> arco(fonte.getBuffer(RenderType.gui()), g.pose().last().pose(), SUB_IN, r1, a0, a1, cor, cor));
        }
        g.pose().translate(0, 0, 1);
        float[] e = etiqueta(s);
        int x0 = Math.round(e[0]), y0 = Math.round(e[1]), x1 = Math.round(e[2]), y1 = Math.round(e[3]);
        g.fill(x0, y0, x1, y1, mult(ativa ? 0xF02A2F36 : 0xE0101215, alfa));
        g.fill(x0, y1 - 1, x1, y1, mult(ativa ? acento : 0x30FFFFFF, alfa));
        g.pose().pushPose();
        g.pose().translate((x0 + x1) / 2f, y0 + 3, 0);
        g.pose().scale(0.75f, 0.75f, 1);
        g.drawCenteredString(font, SUB_NOME, 0, 0, mult(ativa ? 0xFFFFFFFF : 0xFFC0C6CE, alfa));
        g.pose().popPose();
        g.pose().popPose();
    }

    /** Icone (um pouco acima do meio), nome embaixo em caixa alta e o atalho, se houver. */
    private static void conteudo(GuiGraphics g, Font font, int s, float b, int alfa) {
        int branco = mult(mix(0xFFE6E8EC, 0xFFFFFFFF, b), alfa), apagado = mult(mix(0xFF8C929C, 0xFFC0C6CE, b), alfa);
        String atalho = s == Ui.CONFIG ? null : PingMod.nomeAtalho(s);
        int iy = atalho != null ? -9 : -6;
        float zoom = 1 + 0.12f * b;
        String nome;
        boolean vivo = true;
        g.pose().pushPose();
        g.pose().translate(0, iy, 0);
        g.pose().scale(zoom, zoom, 1);
        if (s == Ui.CONFIG) {
            engrenagem(g, branco);
            nome = "Ajustes";
        } else {
            Perfil.Slot sl = Perfil.SLOTS[s];
            if (sl.vazio()) {
                g.fill(-6, 0, 7, 1, apagado);
                g.fill(0, -6, 1, 7, apagado);
                nome = "Vazio";
                vivo = false;
            } else {
                if (!Ui.imagem(g, sl.img, 0, 0, 22)) {
                    if (sl.img != null) g.drawCenteredString(font, "…", 0, -4, apagado);
                    else Ui.seta(g, 0, 1, branco, 7);
                }
                nome = sl.texto != null && !sl.texto.isBlank() ? sl.texto : "Ping " + s;
            }
        }
        g.pose().popPose();
        // nome, pequeno e em caixa alta
        g.pose().pushPose();
        g.pose().translate(0, iy + 15, 0);
        g.pose().scale(0.7f, 0.7f, 1);
        String n = nome.toUpperCase(Locale.ROOT);
        if (font.width(n) > 54) n = font.plainSubstrByWidth(n, 54 - font.width("…")) + "…";
        g.drawCenteredString(font, n, 0, 0, vivo ? branco : apagado);
        g.pose().popPose();
        if (atalho != null) tecla(g, font, atalho, 0, iy + 23, alfa);
    }

    /** Pequena tecla (caixa com o nome do atalho) centrada em x, com o topo em y. */
    private static void tecla(GuiGraphics g, Font font, String nome, int x, int y, int alfa) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(0.7f, 0.7f, 1);
        if (font.width(nome) > 88) nome = font.plainSubstrByWidth(nome, 88 - font.width("…")) + "…";
        int w = font.width(nome) + 6;
        g.fill(-w / 2, 0, w - w / 2, 11, mult(0x50FFFFFF, alfa));
        g.fill(-w / 2 + 1, 1, w - w / 2 - 1, 10, mult(0xE0101215, alfa));
        g.drawString(font, nome, -w / 2 + 3, 2, mult(0xFFFFE080, alfa), false);
        g.pose().popPose();
    }

    /** Engrenagem de 8 dentes, centrada em (0, 0). */
    private static void engrenagem(GuiGraphics g, int cor) {
        g.drawSpecial(fonte -> {
            VertexConsumer v = fonte.getBuffer(RenderType.gui());
            Matrix4f m = g.pose().last().pose();
            arco(v, m, 2.5f, 6, 0, 360, cor, cor);
            for (int i = 0; i < 8; i++) {
                float a = i * 45;
                arco(v, m, 5.5f, 8.5f, a - 12, a + 12, cor, cor);
            }
        });
    }

    /**
     * Dica centrada em {@code cx}, com o topo em {@code y}: nome na primeira linha e acoes no formato
     * {"Solte", " para usar"} (a primeira parte na cor do jogador).
     */
    static void dica(GuiGraphics g, Font font, int cx, int y, String nome, List<String[]> acoes) {
        int acento = acento();
        int w = font.width(nome);
        for (String[] a : acoes) w = Math.max(w, font.width(a[0] + a[1]));
        int h = 7 + 11 + acoes.size() * 10, bw = w + 16;
        int x = Math.max(2, Math.min(g.guiWidth() - bw - 2, cx - bw / 2));
        y = Math.max(2, Math.min(g.guiHeight() - h - 2, y));
        g.pose().pushPose();
        g.pose().translate(0, 0, 400);
        g.fill(x, y, x + bw, y + h, 0xE0101215);
        g.fill(x, y + h - 1, x + bw, y + h, 0x30FFFFFF);
        g.fill(x, y, x + bw, y + 2, acento);
        g.drawCenteredString(font, nome, x + bw / 2, y + 6, 0xFFFFFFFF);
        for (int i = 0; i < acoes.size(); i++) {
            String[] a = acoes.get(i);
            int lw = font.width(a[0] + a[1]), lx = x + (bw - lw) / 2, ly = y + 17 + i * 10;
            g.drawString(font, Component.literal(a[0]), lx, ly, acento);
            g.drawString(font, a[1], lx + font.width(a[0]), ly, 0xFFA8AEB8);
        }
        g.pose().popPose();
    }

    // ---------- primitivas ----------

    /** Pedaco de anel entre os raios r0 e r1 e os angulos a0 e a1 (graus), cor de dentro para fora. */
    private static void arco(VertexConsumer v, Matrix4f m, float r0, float r1, float a0, float a1, int c0, int c1) {
        int passos = Math.max(2, (int) Math.ceil((a1 - a0) / 4));
        for (int i = 0; i < passos; i++) {
            double b0 = Math.toRadians(a0 + (a1 - a0) * i / passos), b1 = Math.toRadians(a0 + (a1 - a0) * (i + 1) / passos);
            float c0x = (float) Math.cos(b0), c0y = (float) Math.sin(b0), c1x = (float) Math.cos(b1), c1y = (float) Math.sin(b1);
            // mesma ordem do GuiGraphics.fill (fora/inicio, dentro/inicio, dentro/fim, fora/fim)
            v.addVertex(m, c0x * r1, c0y * r1, 0).setColor(c1);
            v.addVertex(m, c0x * r0, c0y * r0, 0).setColor(c0);
            v.addVertex(m, c1x * r0, c1y * r0, 0).setColor(c0);
            v.addVertex(m, c1x * r1, c1y * r1, 0).setColor(c1);
        }
    }

    /** Filete reto de largura {@code w} no angulo {@code a}, de r0 a r1. */
    private static void filete(VertexConsumer v, Matrix4f m, float a, float r0, float r1, float w, int cor) {
        double b = Math.toRadians(a);
        float dx = (float) Math.cos(b), dy = (float) Math.sin(b), nx = -dy * w / 2, ny = dx * w / 2;
        v.addVertex(m, dx * r1 - nx, dy * r1 - ny, 0).setColor(cor);
        v.addVertex(m, dx * r0 - nx, dy * r0 - ny, 0).setColor(cor);
        v.addVertex(m, dx * r0 + nx, dy * r0 + ny, 0).setColor(cor);
        v.addVertex(m, dx * r1 + nx, dy * r1 + ny, 0).setColor(cor);
    }

    /** Mistura duas cores ARGB. */
    static int mix(int a, int b, float t) {
        t = Math.max(0, Math.min(1, t));
        int r = 0;
        for (int sh = 0; sh < 32; sh += 8) {
            int ca = (a >>> sh) & 255, cb = (b >>> sh) & 255;
            r |= Math.round(ca + (cb - ca) * t) << sh;
        }
        return r;
    }

    private static int darken(int cor) {
        return mix(cor, 0xFF000000, 0.45f);
    }

    /** Multiplica o alfa da cor por {@code alfa}/255 (para a animacao de abrir). */
    static int mult(int cor, int alfa) {
        int a = ((cor >>> 24) * alfa) / 255;
        return (a << 24) | (cor & 0xFFFFFF);
    }
}
