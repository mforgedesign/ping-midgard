package combatemidgard;

import cpmhotkeys.autoridade.Mestre;
import cpmhotkeys.autoridade.Painel;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/**
 * A screen of the Combate de Midgard (the Combate and Ensinar): its own header, not the Autoridade's panel with its
 * tabs. Same look as the panel's header: title, connection chip and close.
 */
abstract class PainelCombate extends Painel {
    PainelCombate(String titulo) {
        super(titulo);
    }

    /** Frame and header, with the given title key. Sets the frame fields the screen draws in. */
    protected void cabecalho(GuiGraphics g, int mx, int my, String chaveTitulo) {
        zonas.clear();
        w = Math.min(520, width - 20);
        x = (width - w) / 2;
        top = 8;
        bottom = height - 8;
        caixa(g, x, top, w, bottom - top, FUNDO);
        caixa(g, x, top, w, 30, CABECALHO);
        g.fill(x, top + 30, x + w, top + 31, ACENTO_ESCURO);

        Component titulo = Component.translatable(chaveTitulo).withStyle(ChatFormatting.BOLD);
        g.drawString(font, titulo, x + PAD, top + 11, TEXTO, false);
        Component con = Component.translatable(Mestre.conectado ? "screen.cpmhotkeys.mestre.conectado"
                : "screen.cpmhotkeys.mestre.desconectado");
        int cw = font.width(con) + 20, cx = x + w - cw - 30;
        boolean cabe = cx >= x + PAD + font.width(titulo) + 14;
        if (!cabe) {
            // no room past the title: just the dot, its words in a tooltip
            cw = 16;
            cx = x + w - cw - 30;
            zonas.add(new Zona(cx, top + 8, cw, 14, null, con, null));
        }
        caixa(g, cx, top + 8, cw, 14, 0xFF0A1A22);
        caixa(g, cx + 6, top + 13, 4, 4, Mestre.conectado ? OK : PERIGO);
        if (cabe) {
            g.drawString(font, con, cx + 14, top + 11, Mestre.conectado ? TEXTO : PERIGO, false);
        }
        botaoIcone(g, x + w - 24, top + 6, "✕", APAGADO, mx, my, this::onClose, null);
    }
}
