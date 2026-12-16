package pingmidgard;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * Roda de pings, aberta segurando a tecla de ping. Soltar a tecla sobre um setor usa aquele ping
 * (centro = padrao; vazio abre a configuracao dele; engrenagem abre as configs). O setor sob o mouse
 * expande a subopcao "Pingar a mim mesmo". Soltar fora da roda cancela. Clicar num setor abre a
 * configuracao dele.
 */
final class TelaRoda extends Screen {
    private final PingMod.Mira mira;
    private int sobre = Ui.CENTRO;
    /** Mouse na subopcao "Pingar a mim mesmo" do setor {@link #sobre}. */
    private boolean mim;
    private boolean feito;
    private final Roda roda = new Roda(1);

    TelaRoda(PingMod.Mira mira) {
        super(Component.literal("Roda de pings"));
        this.mira = mira;
        for (Perfil.Slot s : Perfil.SLOTS) if (s.img != null) Imagens.textura(s.img);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float pt) {
        g.fill(0, 0, width, height, 0x40000000);
    }

    @Override
    public void tick() {
        if (System.getProperty("pingmidgard.debugtela") != null) return; // teste: a roda fica aberta
        if (!Ui.apertada(PingMod.tecla)) soltar();
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        super.render(g, mx, my, pt);
        // a roda sobe e encolhe o bastante para a dica (ate 3 linhas) caber acima da hotbar
        roda.escala(Math.max(0.6f, Math.min(1.25f, (height - 96) / (2f * Roda.ALCANCE))));
        int alc = Math.round(Roda.ALCANCE * roda.escala());
        int cx = width / 2, cy = Math.max(6 + alc, (height - 90 - 2 * alc) / 2 + alc);
        // a subopcao so existe depois de expandida: quem chega de fora da roda nao cai nela
        mim = Roda.temSub(sobre) && roda.naSub(mx, my, cx, cy, sobre);
        if (!mim) sobre = roda.setor(mx, my, cx, cy, false);
        roda.desenhar(g, font, cx, cy, sobre, Ui.NENHUM);
        roda.desenharSub(g, font, cx, cy, sobre, mim);
        int yDica = cy + alc + 16; // abaixo da faixa da subopcao
        List<String[]> l = new ArrayList<>();
        if (sobre == Ui.NENHUM) {
            l.add(new String[]{"Solte", " para cancelar"});
            Roda.dica(g, font, cx, yDica, "Cancelar", l);
            return;
        }
        if (mim) {
            l.add(new String[]{"Solte", " para marcar onde você está"});
            Roda.dica(g, font, cx, yDica, "Pingar a mim mesmo", l);
            return;
        }
        if (sobre == Ui.CONFIG) {
            l.add(new String[]{"Solte", " para abrir as configurações"});
        } else if (sobre != Ui.CENTRO && Perfil.SLOTS[sobre].vazio()) {
            l.add(new String[]{"Solte ou clique", " para configurar"});
        } else {
            l.add(new String[]{"Solte", " para usar"});
            l.add(new String[]{"Clique", " para configurar"});
        }
        String atalho = PingMod.nomeAtalho(sobre);
        if (atalho != null) l.add(new String[]{"", "Atalho: " + atalho});
        Roda.dica(g, font, cx, yDica, Ui.nomeSetor(sobre), l);
    }

    private void soltar() {
        if (feito || minecraft == null) return;
        feito = true;
        int s = sobre;
        if (mim) {
            pingarMim(s);
        } else if (s == Ui.NENHUM) {
            minecraft.setScreen(null);
        } else if (s == Ui.CONFIG) {
            minecraft.setScreen(new TelaConfig(null));
        } else if (s != Ui.CENTRO && Perfil.SLOTS[s].vazio()) {
            minecraft.setScreen(new TelaSlot(s, null));
        } else {
            minecraft.setScreen(null);
            PingMod.pingar(minecraft, s, mira);
        }
    }

    private void pingarMim(int slot) {
        minecraft.setScreen(null);
        PingMod.pingar(minecraft, slot, PingMod.miraPropria(minecraft));
    }

    @Override
    public boolean keyReleased(int key, int scan, int mods) {
        if (PingMod.tecla.matches(key, scan)) {
            soltar();
            return true;
        }
        return super.keyReleased(key, scan, mods);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (PingMod.tecla.matches(key, scan)) return true;
        int atalho = PingMod.slotDaTecla(key, scan);
        if (atalho > 0 && minecraft != null) {
            feito = true;
            PingMod.pingarSlot(minecraft, atalho, mira);
            return true;
        }
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            feito = true;
            onClose();
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int botao) {
        if (PingMod.tecla.matchesMouse(botao)) {
            soltar();
            return true;
        }
        return super.mouseReleased(mx, my, botao);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int botao) {
        if (PingMod.tecla.matchesMouse(botao)) return true;
        int atalho = PingMod.slotDoMouse(botao);
        if (atalho > 0 && minecraft != null) {
            feito = true;
            PingMod.pingarSlot(minecraft, atalho, mira);
            return true;
        }
        if (botao != 0 || minecraft == null) return super.mouseClicked(mx, my, botao);
        int s = sobre;
        if (s == Ui.NENHUM) return true;
        feito = true;
        if (mim) {
            pingarMim(s);
            return true;
        }
        minecraft.setScreen(s == Ui.CONFIG ? new TelaConfig(null) : new TelaSlot(s, null));
        return true;
    }
}
