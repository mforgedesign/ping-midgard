package combatemidgard;

import com.mojang.blaze3d.platform.InputConstants;
import cpmhotkeys.autoridade.Hotkey;
import cpmhotkeys.autoridade.Mestre;
import cpmhotkeys.autoridade.Painel;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/**
 * The Combate screen (its key: Tela de combate): the Ataques épicos switches (Epic combos, Soco Poderoso) and the keys of the moves that
 * need no servo (Corte, Tentáculos) next to the combat ones, rebindable here like in Controls.
 */
public class CombateScreen extends PainelCombate {
    /** The shortcut waiting for a key, or null. */
    private KeyMapping capturando;

    public CombateScreen() {
        super("screen.cpmhotkeys.combate.titulo");
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float delta) {
        super.render(g, mx, my, delta);
        cabecalho(g, mx, my, "screen.combatemidgard.combate.titulo");
        int ix = x + PAD, iw = w - 2 * PAD, y = top + 40;
        if (Cartas.chaveMudou()) {
            g.drawString(font, cortar(Component.translatable("screen.combatemidgard.combate.chave_mudou"), iw), ix, y,
                    PERIGO, false);
            y += 16;
        }

        rotulo(g, "screen.cpmhotkeys.combate.secao.animacoes", ix, y);
        y += 12;
        marcador(g, ix, y, mx, my, Component.translatable("screen.cpmhotkeys.mestre.combate"), Combate.ligado,
                Combate::alternar);
        int aw = 90;
        botao(g, ix + iw - aw, y - 1, aw, 13, Combate.nomeArma(Combate.arma), CARTAO, Combate.ligado ? TEXTO : APAGADO,
                true, mx, my, Combate::proximaArma);
        y += 14;
        g.drawString(font, cortar(Component.translatable("screen.cpmhotkeys.combate.ligado.desc"), iw - 14), ix + 14, y,
                APAGADO, false);
        y += 16;
        marcador(g, ix, y, mx, my, Component.translatable("screen.cpmhotkeys.mestre.soco_poderoso"), Combate.socoPoderoso,
                () -> {
                    Combate.socoPoderoso = !Combate.socoPoderoso;
                    Combate.mudou(); // saves, and tells the servos the empty hand punches Epic now
                });
        botao(g, ix + iw - aw, y - 1, aw, 13, Combate.nomeEstilo(Combate.estilo), CARTAO,
                Combate.ativo() ? TEXTO : APAGADO, true, mx, my, Combate::proximoEstilo);
        y += 14;
        g.drawString(font, cortar(Component.translatable("screen.cpmhotkeys.combate.socos.desc"), iw - 14), ix + 14, y,
                APAGADO, false);
        y += 16;
        marcador(g, ix, y, mx, my, Component.translatable("screen.cpmhotkeys.combate.nao_errar"), Combate.naoAnimarErro,
                Combate::alternarErro);
        y += 14;
        g.drawString(font, cortar(Component.translatable("screen.cpmhotkeys.combate.nao_errar.desc"), iw - 14), ix + 14,
                y, APAGADO, false);
        y += 22;
        if (Combate.dono()) {
            y -= 6;
            marcador(g, ix, y, mx, my, Component.literal("Sort ALL"), Combate.sortAll, Combate::alternarSortAll);
            y += 14;
            g.drawString(font, cortar(Component.literal("Sorteia entre todas as animações, seja qual for o item."),
                    iw - 14), ix + 14, y, APAGADO, false);
            y += 22;
        }

        g.fill(ix, y - 6, ix + iw, y - 5, BORDA);
        rotulo(g, "screen.cpmhotkeys.combate.secao.atalhos", ix, y);
        if (Cartas.podeEnsinar()) {
            botao(g, ix + iw - 120, y - 2, 120, 13, Component.translatable("screen.combatemidgard.ensinar"), CARTAO, TEXTO,
                    true, mx, my, () -> minecraft.setScreen(new EnsinarScreen(this)));
        }
        y += 12;
        // two columns: seven rows in one would run past the footer at the GUI scale a 1080p screen gets by default
        int cw = (iw - 12) / 2, ix2 = ix + cw + 12, y2 = y;
        y = atalho(g, ix, y, cw, mx, my, Mestre.corteTecla, "screen.cpmhotkeys.combate.tecla.corte");
        y = atalho(g, ix, y, cw, mx, my, Mestre.solarTecla, "screen.cpmhotkeys.combate.tecla.solar");
        y = atalho(g, ix, y, cw, mx, my, Mestre.tentaculosTecla, "screen.cpmhotkeys.combate.tecla.tentaculos");
        atalho(g, ix, y, cw, mx, my, Mestre.emergirTecla, "screen.cpmhotkeys.combate.tecla.emergir");
        y2 = atalho(g, ix2, y2, cw, mx, my, Mestre.ondaTecla, "screen.cpmhotkeys.combate.tecla.onda");
        y2 = atalho(g, ix2, y2, cw, mx, my, Combate.combate, "screen.cpmhotkeys.combate.tecla.combate");
        atalho(g, ix2, y2, cw, mx, my, Combate.combateArma, "screen.cpmhotkeys.combate.tecla.arma");

        rodape(g, capturando != null ? "screen.cpmhotkeys.combate.dica_tecla" : "screen.cpmhotkeys.combate.dica", mx, my);
    }

    /** One shortcut row: its name, and a button with its key that waits for a new one when clicked. */
    private int atalho(GuiGraphics g, int ix, int y, int iw, int mx, int my, Hotkey h, String chave) {
        // the skill keys (corte, solar...) only exist on the mestre's client; students just get the combat keys
        if (h == null) return y;
        KeyMapping k = h.binding();
        int bw = 84;
        g.drawString(font, cortar(Component.translatable(chave), iw - bw - 6), ix, y + 4, TEXTO, false);
        Component c;
        if (capturando == k) {
            c = Component.literal("> ").append(Component.translatable("screen.cpmhotkeys.combate.aperte"))
                    .append(" <").withStyle(ChatFormatting.YELLOW);
        } else if (k.isUnbound()) {
            c = Component.translatable("screen.cpmhotkeys.combate.sem_tecla");
        } else {
            c = k.getTranslatedKeyMessage();
        }
        botao(g, ix + iw - bw, y, bw, 16, cortar(c, bw - 6), capturando == k ? ACENTO_ESCURO : CARTAO,
                k.isUnbound() && capturando != k ? APAGADO : TEXTO, true, mx, my,
                () -> capturando = capturando == k ? null : k);
        return y + 20;
    }

    private void definir(InputConstants.Key tecla) {
        capturando.setKey(tecla);
        KeyMapping.resetMapping();
        minecraft.options.save();
        capturando = null;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (capturando != null) {
            switch (key) {
                case GLFW.GLFW_KEY_ESCAPE -> capturando = null;
                case GLFW.GLFW_KEY_BACKSPACE, GLFW.GLFW_KEY_DELETE -> definir(InputConstants.UNKNOWN);
                default -> definir(InputConstants.getKey(key, scan));
            }
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    /** While waiting for a key, the middle and side mouse buttons are taken as the key; other clicks go on. */
    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (capturando != null && button >= 2) {
            definir(InputConstants.Type.MOUSE.getOrCreate(button));
            return true;
        }
        boolean r = super.mouseClicked(mx, my, button);
        if (!r) {
            capturando = null;
        }
        return r;
    }
}
