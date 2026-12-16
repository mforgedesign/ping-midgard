package combatemidgard;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import cpmhotkeys.autoridade.Mestre;
import cpmhotkeys.autoridade.Painel;
import cpmhotkeys.autoridade.Rede;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;

/**
 * Ensinar: who may fight with the Combate. Lists the players of the server, with the key the Worker knows for each
 * (quem; only a professor's card uses it). The mestre gives and takes back cards, and makes professors; a professor
 * gives student cards only.
 */
public class EnsinarScreen extends PainelCombate {
    private final Screen volta;
    /** The room as the Worker last listed it (uuid, name, key); refreshed by Atualizar and on opening. */
    private List<Cartas.Pessoa> sala = List.of();
    /** Index into Condicoes.todas() for the next student card. */
    private int condicao;

    public EnsinarScreen(Screen volta) {
        super("screen.combatemidgard.ensinar.titulo");
        this.volta = volta;
        pedir();
    }

    private void pedir() {
        Cartas.pedirQuem(lista -> sala = lista);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float delta) {
        super.render(g, mx, my, delta);
        cabecalho(g, mx, my, "screen.combatemidgard.ensinar.titulo");
        int ix = x + PAD, iw = w - 2 * PAD, y = top + 40;

        rotulo(g, "screen.combatemidgard.ensinar.secao", ix, y);
        int bw = 80;
        botao(g, ix + iw - bw, y - 2, bw, 13, Component.translatable("screen.combatemidgard.ensinar.atualizar"), CARTAO,
                TEXTO, true, mx, my, this::pedir);
        int cw = 200;
        botao(g, ix + iw - bw - 6 - cw, y - 2, cw, 13,
                Component.translatable("screen.combatemidgard.ensinar.condicao", nomeCondicao()), CARTAO, TEXTO, true,
                mx, my, () -> condicao = (condicao + 1) % Condicoes.todas().size());
        y += 16;

        List<Cartas.Pessoa> gente = gente();
        if (gente.isEmpty()) {
            g.drawString(font, Component.translatable("screen.combatemidgard.ensinar.sem_gente"), ix, y, APAGADO, false);
        }
        for (Cartas.Pessoa p : gente) {
            if (y + 16 > height - 40) {
                break; // the rest is past the footer: the list is short on purpose (a few players at a time)
            }
            linha(g, p, ix, y, iw, mx, my);
            y += 20;
        }
        rodape(g, "screen.combatemidgard.ensinar.dica", mx, my);
    }

    /** One player: name, card, and the buttons this client may use on him. */
    private void linha(GuiGraphics g, Cartas.Pessoa p, int ix, int y, int iw, int mx, int my) {
        String nome = p.nome() == null ? "?" : p.nome();
        Cartas.Carta c = Cartas.de(p.uuid());
        Cartas.Papel papel = c == null ? Cartas.Papel.NENHUM : c.papel();
        g.drawString(font, cortar(Component.literal(nome), 120), ix, y + 4, TEXTO, false);
        g.drawString(font, Component.translatable("screen.combatemidgard.papel." + papel.chave), ix + 124, y + 4,
                APAGADO, false);
        // buttons from the right: the mestre makes and takes back professors; a teacher gives and takes students
        List<Object[]> botoes = new ArrayList<>();
        if (Rede.MESTRE) {
            if (papel == Cartas.Papel.PROFESSOR) {
                botoes.add(new Object[] {"screen.combatemidgard.ensinar.tirar_professor", Cartas.Papel.NENHUM});
            } else {
                botoes.add(new Object[] {"screen.combatemidgard.ensinar.professor", Cartas.Papel.PROFESSOR});
            }
        }
        if (papel == Cartas.Papel.ALUNO) {
            botoes.add(new Object[] {"screen.combatemidgard.ensinar.esquecer", Cartas.Papel.NENHUM});
        }
        botoes.add(new Object[] {"screen.combatemidgard.ensinar.aluno", Cartas.Papel.ALUNO});
        int fim = ix + iw;
        for (Object[] b : botoes) {
            String chave = (String) b[0];
            Cartas.Papel alvo = (Cartas.Papel) b[1];
            Component t = Component.translatable(chave);
            int w = font.width(t) + 12;
            fim -= w;
            botao(g, fim, y, w, 16, t, CARTAO, TEXTO, true, mx, my, () -> emitir(p, alvo));
            fim -= 4;
        }
    }

    /**
     * Sends a card for {@code p} with the chosen condition (students only) and says what happened. A professor's card
     * needs the key the Worker has for him: without it nothing is sent.
     */
    private void emitir(Cartas.Pessoa p, Cartas.Papel papel) {
        if (papel == Cartas.Papel.PROFESSOR && p.pub() == null) {
            Mestre.mensagem(Component.translatable("screen.combatemidgard.ensinar.sem_chave"));
            return;
        }
        List<String> condicoes = papel == Cartas.Papel.ALUNO ? List.of(Condicoes.todas().get(condicao).id()) : List.of();
        String nome = p.nome() == null ? "?" : p.nome();
        if (Cartas.emitir(p, papel, condicoes)) {
            Mestre.mensagem(Component.translatable("screen.combatemidgard.ensinar.enviada", nome));
            pedir();
        } else {
            Mestre.mensagem(Component.translatable("screen.combatemidgard.ensinar.falhou"));
        }
    }

    /** The room as the server lists it, each with the key the Worker has for him (quem); then those only quem knows. */
    private List<Cartas.Pessoa> gente() {
        Map<UUID, String> chaves = new HashMap<>();
        for (Cartas.Pessoa p : sala) {
            chaves.put(p.uuid(), p.pub());
        }
        UUID eu = eu();
        List<Cartas.Pessoa> out = new ArrayList<>();
        Set<UUID> vistos = new HashSet<>();
        ClientPacketListener con = Minecraft.getInstance().getConnection();
        if (con != null) {
            for (PlayerInfo i : con.getOnlinePlayers()) {
                UUID u = i.getProfile().getId();
                if (u.equals(eu)) {
                    continue;
                }
                out.add(new Cartas.Pessoa(u, i.getProfile().getName(), chaves.get(u)));
                vistos.add(u);
            }
        }
        for (Cartas.Pessoa p : sala) {
            if (!vistos.contains(p.uuid()) && !p.uuid().equals(eu)) {
                out.add(p);
            }
        }
        return out;
    }

    private Component nomeCondicao() {
        List<Condicoes.Condicao> todas = Condicoes.todas();
        return todas.get(condicao).nome();
    }

    private static UUID eu() {
        return Minecraft.getInstance().getUser().getProfileId();
    }

    @Override
    public void onClose() {
        minecraft.setScreen(volta);
    }
}
