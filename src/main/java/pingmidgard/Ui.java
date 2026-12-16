package pingmidgard;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/** Pedacos de interface usados por varias telas: a roda, o botao de atalho e a lista de jogadores. */
final class Ui {
    private Ui() {}

    // ---------- roda ----------

    /** Setores: 0 = centro (ping padrao), 1..9 = pings personalizados, 10 = configuracoes. */
    static final int CENTRO = 0, CONFIG = Perfil.PINGS + 1, NENHUM = -1;

    /** Nome curto do setor para as dicas. */
    static String nomeSetor(int s) {
        if (s == CENTRO) return "Ping padrão";
        if (s == CONFIG) return "Configurações";
        Perfil.Slot sl = Perfil.SLOTS[s];
        if (sl.vazio()) return "Ping " + s + " (vazio)";
        return "Ping " + s + (sl.texto != null ? " · " + sl.texto : "");
    }

    static void seta(GuiGraphics g, int cx, int cy, int cor, int meia) {
        for (int i = 0; i < meia; i++) {
            int m = meia - i;
            g.fill(cx - m, cy - meia / 2 + i, cx + m, cy - meia / 2 + i + 1, cor);
        }
    }

    /** Desenha a imagem do ping centrada (cabendo em {@code lado}); false se ainda nao carregou. */
    static boolean imagem(GuiGraphics g, String hash, int cx, int cy, int lado) {
        Imagens.Pronta pr = hash != null ? Imagens.textura(hash) : null;
        if (pr == null) return false;
        int w = pr.proporcao() >= 1 ? lado : Math.max(1, Math.round(lado * pr.proporcao()));
        int h = pr.proporcao() >= 1 ? Math.max(1, Math.round(lado / pr.proporcao())) : lado;
        g.blit(RenderType::guiTextured, pr.loc(), cx - w / 2, cy - h / 2, 0, 0, w, h, w, h);
        return true;
    }

    static java.util.UUID eu() {
        Minecraft mc = Minecraft.getInstance();
        return Perfil.idPublico(mc.getUser().getProfileId(), Perfil.apelido);
    }

    // ---------- atalhos ----------

    /** Botao que, clicado, espera a proxima tecla (ou botao do meio/lateral do mouse) para o atalho. */
    static final class BotaoTecla extends Button {
        private static BotaoTecla escutando;
        private final KeyMapping mapa;
        private final String nome;

        BotaoTecla(int x, int y, int w, String nome, KeyMapping mapa) {
            super(x, y, w, 20, Component.empty(), b -> {
                escutando = (BotaoTecla) b;
                ((BotaoTecla) b).texto();
            }, DEFAULT_NARRATION);
            this.mapa = mapa;
            this.nome = nome;
            if (escutando != null && escutando.mapa == mapa) escutando = this;
            texto();
        }

        private void texto() {
            Component k = mapa.getTranslatedKeyMessage();
            if (escutando == this) setMessage(Component.literal(nome + ": > ").append(k.copy().withColor(0xFFFF55)).append(" <"));
            else setMessage(Component.literal(nome + ": ").append(k));
        }

        private void definir(InputConstants.Key k) {
            mapa.setKey(k);
            KeyMapping.resetMapping();
            Minecraft.getInstance().options.save();
            escutando = null;
            texto();
        }

        /** Repasse do keyPressed da tela; true se consumiu. ESC cancela, Backspace limpa. */
        static boolean tecla(int key, int scan) {
            BotaoTecla b = escutando;
            if (b == null) return false;
            if (key == GLFW.GLFW_KEY_ESCAPE) {
                escutando = null;
                b.texto();
            } else if (key == GLFW.GLFW_KEY_BACKSPACE || key == GLFW.GLFW_KEY_DELETE) {
                b.definir(InputConstants.UNKNOWN);
            } else {
                b.definir(InputConstants.getKey(key, scan));
            }
            return true;
        }

        /** Repasse do mouseClicked da tela (antes do super); aceita botoes do meio/laterais. */
        static boolean mouse(int botao) {
            BotaoTecla b = escutando;
            if (b == null) return false;
            if (botao >= 2) {
                b.definir(InputConstants.Type.MOUSE.getOrCreate(botao));
                return true;
            }
            escutando = null;
            b.texto();
            return false;
        }

        static void soltar() {
            escutando = null;
        }
    }

    /** Tecla do mapa fisicamente apertada agora (teclado ou mouse). */
    static boolean apertada(KeyMapping mapa) {
        InputConstants.Key k = Plataforma.tecla(mapa);
        long jan = Minecraft.getInstance().getWindow().getWindow();
        if (k.getType() == InputConstants.Type.MOUSE) return GLFW.glfwGetMouseButton(jan, k.getValue()) == GLFW.GLFW_PRESS;
        if (k.getType() == InputConstants.Type.KEYSYM && k.getValue() >= 0) return InputConstants.isKeyDown(jan, k.getValue());
        return mapa.isDown();
    }

    // ---------- botoes desenhados a mao (dentro de listas) ----------

    static boolean dentro(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && my >= y && mx < x + w && my < y + h;
    }

    static void botao(GuiGraphics g, Font font, int x, int y, int w, int h, Component txt, boolean ligado, int mx, int my) {
        boolean sob = dentro(mx, my, x, y, w, h);
        g.fill(x, y, x + w, y + h, sob ? 0xFFFFFFFF : ligado ? 0xFF8FC8FF : 0xFF5A5A5A);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, ligado ? 0xFF2E4A66 : sob ? 0xFF505050 : 0xFF303030);
        g.drawCenteredString(font, txt, x + w / 2, y + (h - 8) / 2, ligado ? 0xFFFFFFFF : 0xFFD0D0D0);
    }

    static void caixa(GuiGraphics g, int x, int y, boolean marcada, boolean sob) {
        g.fill(x, y, x + 11, y + 11, sob ? 0xFFFFFFFF : 0xFFA0A0A0);
        g.fill(x + 1, y + 1, x + 10, y + 10, 0xFF202020);
        if (marcada) g.fill(x + 3, y + 3, x + 8, y + 8, 0xFF7FE07F);
    }

    // ---------- lista de jogadores (igual a de interacoes sociais: cabeca + nome) ----------

    interface Linha {
        /** Desenha o que fica a direita do nome. */
        void desenhar(GuiGraphics g, PingMod.Pessoa p, int x, int y, int w, int mx, int my);

        /** Clique na linha; true se tratou. */
        boolean clicar(PingMod.Pessoa p, int x, int y, int w, double mx, double my);
    }

    static final class Lista {
        static final int ALT = 22;
        int x, y, w, h;
        private double rolagem;
        private List<PingMod.Pessoa> itens = new ArrayList<>();
        private final Linha linha;
        /** Nicks salvos que aparecem mesmo fora do servidor (em cinza). */
        private final java.util.function.Supplier<java.util.Collection<String>> salvos;

        Lista(Linha linha, java.util.function.Supplier<java.util.Collection<String>> salvos) {
            this.linha = linha;
            this.salvos = salvos;
        }

        void posicao(int x, int y, int w, int h) {
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
        }

        void atualizar(Predicate<PingMod.Pessoa> filtro) {
            List<PingMod.Pessoa> l = new ArrayList<>();
            for (PingMod.Pessoa p : PingMod.pessoas(salvos.get())) if (filtro.test(p)) l.add(p);
            itens = l;
            limitar();
        }

        List<PingMod.Pessoa> itens() {
            return itens;
        }

        private void limitar() {
            rolagem = Math.max(0, Math.min(rolagem, itens.size() * ALT - h));
        }

        void desenhar(GuiGraphics g, Font font, int mx, int my, String vazio) {
            g.fill(x, y, x + w, y + h, 0x80000000);
            if (itens.isEmpty()) {
                g.drawCenteredString(font, vazio, x + w / 2, y + h / 2 - 4, 0xFF909090);
                return;
            }
            g.enableScissor(x, y, x + w, y + h);
            boolean noQuadro = dentro(mx, my, x, y, w, h);
            int mxl = noQuadro ? mx : -9999, myl = noQuadro ? my : -9999;
            for (int i = 0; i < itens.size(); i++) {
                int ry = y + i * ALT - (int) rolagem;
                if (ry + ALT < y || ry > y + h) continue;
                PingMod.Pessoa p = itens.get(i);
                if (dentro(mxl, myl, x, ry, w, ALT)) g.fill(x, ry, x + w, ry + ALT, 0x30FFFFFF);
                PlayerFaceRenderer.draw(g, p.skin(), x + 4, ry + 3, 16);
                g.drawString(font, p.nome(), x + 25, ry + 7, p.online() ? 0xFFFFFFFF : 0xFF808080);
                if (!p.online()) g.drawString(font, "(fora)", x + 29 + font.width(p.nome()), ry + 7, 0xFF606060);
                linha.desenhar(g, p, x, ry, w, mxl, myl);
            }
            g.disableScissor();
            int total = itens.size() * ALT;
            if (total > h) {
                int bh = Math.max(10, h * h / total), by = y + (int) ((h - bh) * rolagem / (total - h));
                g.fill(x + w - 3, by, x + w - 1, by + bh, 0xFFA0A0A0);
            }
        }

        boolean clicar(double mx, double my) {
            if (!dentro(mx, my, x, y, w, h)) return false;
            int i = (int) ((my - y + rolagem) / ALT);
            if (i < 0 || i >= itens.size()) return false;
            int ry = y + i * ALT - (int) rolagem;
            return linha.clicar(itens.get(i), x, ry, w, mx, my);
        }

        boolean rolar(double mx, double my, double dy) {
            if (!dentro(mx, my, x, y, w, h)) return false;
            rolagem -= dy * ALT;
            limitar();
            return true;
        }
    }
}
