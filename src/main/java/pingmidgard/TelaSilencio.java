package pingmidgard;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Silenciar pings: todos (sempre ou por 1 hora) ou por jogador (sempre ou por 1 hora). A lista mostra
 * quem tem o mod e está conectado agora, mais os silenciados que saíram (em cinza).
 * Para o mestre (config/autoridade/mestre.key aceito pelo Worker) aparece o controle mestre: pausa os
 * pings de todo mundo ou de jogadores escolhidos, para todos no servidor.
 */
final class TelaSilencio extends Screen {
    private static final long HORA = 3_600_000L;
    private static final int LARG_BOTOES = 150, LARG_MESTRE = 56;
    private final Screen anterior;
    private EditBox busca;
    private Button todos, umaHora, mestreTodos;
    private boolean mudou;
    /** Layout montado com ou sem o controle mestre. */
    private boolean comMestre;

    private final Ui.Lista lista = new Ui.Lista(new Ui.Linha() {
        @Override
        public void desenhar(GuiGraphics g, PingMod.Pessoa p, int x, int y, int w, int mx, int my) {
            Long ate = Perfil.MUDOS.get(p.chave());
            long agora = System.currentTimeMillis();
            boolean sempre = ate != null && ate == Long.MAX_VALUE;
            boolean hora = ate != null && !sempre && ate > agora;
            Ui.botao(g, font, x + w - 150, y + 3, 76, 16,
                    Component.literal(sempre ? "Silenciado" : "Silenciar"), sempre, mx, my);
            Ui.botao(g, font, x + w - 70, y + 3, 64, 16,
                    Component.literal(hora ? "Faltam " + Math.max(1, (ate - agora + 59_999) / 60_000) + "m" : "Por 1 hora"),
                    hora, mx, my);
            if (comMestre) {
                boolean calado = Rede.calarNomes.contains(p.chave());
                Ui.botao(g, font, x + w - LARG_BOTOES - LARG_MESTRE - 4, y + 3, LARG_MESTRE, 16,
                        Component.literal(calado ? "§6Pausado" : "Pausar"), calado, mx, my);
            }
        }

        @Override
        public boolean clicar(PingMod.Pessoa p, int x, int y, int w, double mx, double my) {
            String n = p.chave();
            if (comMestre && Ui.dentro(mx, my, x + w - LARG_BOTOES - LARG_MESTRE - 4, y + 3, LARG_MESTRE, 16)) {
                Set<String> l = new LinkedHashSet<>(Rede.calarNomes);
                if (!l.remove(n)) l.add(n);
                Rede.enviarCalar(Rede.calarTodos, l);
                return true;
            }
            Long ate = Perfil.MUDOS.get(n);
            long agora = System.currentTimeMillis();
            boolean sempre = ate != null && ate == Long.MAX_VALUE;
            boolean hora = ate != null && !sempre && ate > agora;
            if (Ui.dentro(mx, my, x + w - 150, y + 3, 76, 16)) {
                if (sempre) Perfil.MUDOS.remove(n);
                else Perfil.MUDOS.put(n, Long.MAX_VALUE);
            } else if (Ui.dentro(mx, my, x + w - 70, y + 3, 64, 16)) {
                if (hora) Perfil.MUDOS.remove(n);
                else Perfil.MUDOS.put(n, agora + HORA);
            } else {
                return false;
            }
            mudou = true;
            return true;
        }
    }, TelaSilencio::salvos);

    TelaSilencio(Screen anterior) {
        super(Component.literal("Silenciar pings"));
        this.anterior = anterior;
    }

    /** Silenciados ainda valendo (e, para o mestre, os pausados) continuam na lista mesmo fora do servidor. */
    private static Collection<String> salvos() {
        long agora = System.currentTimeMillis();
        Collection<String> l = new ArrayList<>();
        Perfil.MUDOS.forEach((n, ate) -> {
            if (ate > agora) l.add(n);
        });
        if (Rede.mestre) l.addAll(Rede.calarNomes);
        return l;
    }

    @Override
    protected void init() {
        comMestre = Rede.mestre;
        int w = comMestre ? 360 : 280, x = width / 2 - w / 2;
        int y = 26;
        if (comMestre) {
            mestreTodos = addRenderableWidget(Button.builder(Component.empty(),
                    b -> Rede.enviarCalar(!Rede.calarTodos, Rede.calarNomes)).bounds(x, y, w, 20).build());
            y += 24;
        }
        todos = addRenderableWidget(Button.builder(Component.empty(), b -> {
            Perfil.silenciarTodos = !Perfil.silenciarTodos;
            mudou = true;
            textos();
        }).bounds(x, y, w / 2 - 2, 20).build());
        umaHora = addRenderableWidget(Button.builder(Component.empty(), b -> {
            Perfil.silenciarTodosAte = Perfil.silenciarTodosAte > System.currentTimeMillis() ? 0 : System.currentTimeMillis() + HORA;
            mudou = true;
            textos();
        }).bounds(x + w / 2 + 2, y, w / 2 - 2, 20).build());
        y += 26;
        String q = busca != null ? busca.getValue() : "";
        busca = new EditBox(font, x, y, w, 18, Component.literal("Buscar"));
        busca.setHint(Component.literal("Buscar jogador…").withColor(0xFF707070));
        busca.setValue(q);
        busca.setResponder(s -> filtrar());
        addRenderableWidget(busca);
        y += 22;
        lista.posicao(x, y, w, Math.max(44, height - 30 - y - 6));
        filtrar();
        addRenderableWidget(Button.builder(Component.literal("Concluído"), b -> onClose())
                .bounds(width / 2 - 100, height - 26, 200, 20).build());
        textos();
    }

    private void filtrar() {
        String q = busca.getValue().trim().toLowerCase();
        lista.atualizar(p -> q.isEmpty() || p.chave().contains(q));
    }

    private void textos() {
        todos.setMessage(Component.literal("Silenciar todos: " + (Perfil.silenciarTodos ? "Sim" : "Não")));
        long falta = Perfil.silenciarTodosAte - System.currentTimeMillis();
        umaHora.setMessage(Component.literal(falta > 0
                ? "Todos por 1 h: faltam " + Math.max(1, (falta + 59_999) / 60_000) + "m"
                : "Silenciar todos por 1 hora"));
        if (mestreTodos != null && comMestre) {
            mestreTodos.setMessage(Component.literal(Rede.calarTodos
                    ? "§6Mestre: pings de TODOS pausados §7(clique para liberar)"
                    : "Mestre: pausar os pings de todos no servidor"));
        }
    }

    @Override
    public void tick() {
        if (comMestre != Rede.mestre) {
            rebuildWidgets();
            return;
        }
        textos();
        if (minecraft.level != null && minecraft.level.getGameTime() % 40 == 0) filtrar();
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        super.render(g, mx, my, pt);
        g.drawCenteredString(font, comMestre ? Component.literal("Silenciar pings · §6Controle mestre") : title, width / 2, 10, 0xFFFFFFFF);
        if (!comMestre && Rede.temChaveMestre()) {
            g.drawCenteredString(font, "Controle mestre: conectando ao servidor de ping…", width / 2, height - 38, 0xFF808080);
        }
        lista.desenhar(g, font, mx, my, busca.getValue().isBlank()
                ? "Ninguém mais com o mod ping conectado agora." : "Ninguém com esse nome.");
    }

    @Override
    public boolean mouseClicked(double mx, double my, int botao) {
        if (botao == 0 && lista.clicar(mx, my)) return true;
        return super.mouseClicked(mx, my, botao);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        return lista.rolar(mx, my, sy) || super.mouseScrolled(mx, my, sx, sy);
    }

    @Override
    public void onClose() {
        if (mudou) {
            Perfil.salvar();
            Rede.enviarSilencio();
        }
        minecraft.setScreen(anterior);
    }
}
