package modsplusavisos;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Consumer;

/**
 * Na tela inicial, logo abaixo do Multijogador e no lugar do botão do Realms, avisa quando há
 * um Mods Plus novo ou uma atualização esperando reiniciar. Um clique instala tudo e reabre o
 * jogo. Sem nada pendente o botão some e o Realms volta.
 */
public final class Avisos {
    private static volatile String status;   // texto do botão durante a instalação
    private static volatile boolean ocupado;

    private static final Map<Screen, Botao> nasTelas = new WeakHashMap<>();

    /** Chamado pela entrada do loader (AvisosFabric / AvisosNeoForge) ao iniciar o client. */
    static void iniciar() {
        Estado.recalcular();
        Thread t = new Thread(Estado::atualizar, "ModsPlus-Avisos");
        t.setDaemon(true);
        t.start();
        Notas.iniciar();
    }

    /** Depois do init de uma tela; {@code adicionar} põe o widget na tela. */
    static void telaIniciada(Screen screen, Consumer<AbstractWidget> adicionar) {
        if (!(screen instanceof TitleScreen)) return;
        Botao b = new Botao();
        adicionar.accept(b);
        nasTelas.put(screen, b);
        atualizar(screen, b);
    }

    /** Depois do tick da tela aberta. O catálogo chega da internet alguns segundos depois, e o
     *  FancyMenu do Midgard move os botões depois do init: refaz texto e posição a cada tick. */
    static void telaTick(Screen screen) {
        Botao b = nasTelas.get(screen);
        if (b != null) atualizar(screen, b);
    }

    /** Muda para "Instalar Agora" quando o mouse passa por cima. */
    static final class Botao extends Button {
        Component normal = Component.empty();
        AbstractWidget realms;   // escondido por nós; volta quando não houver aviso

        Botao() { super(0, 0, 200, 20, Component.empty(), b -> instalar(), DEFAULT_NARRATION); }

        @Override
        protected void renderWidget(GuiGraphics g, int mx, int my, float delta) {
            setMessage(status != null ? Component.literal(status)
                    : isHovered() && active ? Component.literal("§aInstalar Agora ⬇") : normal);
            super.renderWidget(g, mx, my, delta);
        }
    }

    private static void atualizar(Screen screen, Botao b) {
        AbstractWidget multi = null, realms = null;
        for (AbstractWidget w : Plataforma.botoes(screen)) {
            if (w == b) continue;
            if (eh(w.getMessage(), "menu.online", "Minecraft Realms")) realms = w;
            else if (w.visible && eh(w.getMessage(), "menu.multiplayer", "Multiplayer", "Multijogador")) multi = w;
        }
        List<Estado.Aviso> lista = Estado.avisos();
        b.visible = multi != null && (!lista.isEmpty() || status != null);
        if (realms != null) {
            if (b.visible && realms.visible) { realms.visible = false; b.realms = realms; }
            else if (!b.visible && b.realms == realms) { realms.visible = true; b.realms = null; }
        }
        if (b.visible) {
            b.setX(multi.getX());
            b.setY(multi.getY() + multi.getHeight() + 4);
            b.setWidth(multi.getWidth());
        }
        abrirEspaco(screen, b);
        if (!b.visible) return;
        b.active = !ocupado;
        if (lista.isEmpty()) return;

        boolean soNovos = lista.stream().allMatch(a -> a.tipo() == Estado.Tipo.NOVO);
        b.normal = Component.literal(soNovos ? "§e+ Novo Mod Plus Disponível [Clique]"
                : "§e+ Nova Atualização Disponível [Clique]");
        StringBuilder dica = new StringBuilder();
        for (Estado.Aviso x : lista) {
            if (dica.length() > 0) dica.append("\n\n");
            dica.append(x.tipo() == Estado.Tipo.NOVO ? "§aNovo mod: §f" : "§6Atualização: §f")
                .append(x.titulo()).append(' ').append(x.versao());
            if (x.tipo() == Estado.Tipo.NOVO) dica.append("\n§7").append(x.desc());
        }
        dica.append("\n\n§7O jogo fecha e abre de novo sozinho para valer.");
        String texto = dica.toString();
        if (!texto.equals(ultimaDica) || b.getTooltip() == null) {
            b.setTooltip(Tooltip.create(Component.literal(texto)));
            ultimaDica = texto;
        }
    }

    private static String ultimaDica;

    /** Quanto descemos cada botão (o "Mods" do Mod Menu e os de baixo), para desfazer depois. */
    private static final Map<AbstractWidget, Integer> descidos = new WeakHashMap<>();

    /**
     * Desce uma linha os botões que ficariam embaixo do nosso (o "Mods" do Mod Menu, Opções, Sair),
     * para cada um ter a sua linha. Se o FancyMenu reposicionar um botão, a posição nova vira a base.
     */
    private static void abrirEspaco(Screen screen, Botao b) {
        int passo = b.getHeight() + 4;
        int esq = b.getX() - 30, dir = b.getX() + b.getWidth() + 30;
        // Só desce se algum botão está mesmo embaixo do nosso (no menu padrão o Realms some e não precisa).
        boolean cobre = false;
        for (AbstractWidget w : Plataforma.botoes(screen)) {
            if (w == b || w == b.realms || !w.visible) continue;
            Integer posto = descidos.get(w);
            int base = posto != null && w.getY() == posto ? posto - passo : w.getY();
            if (base < b.getY() + b.getHeight() && base + w.getHeight() > b.getY()
                    && w.getX() < b.getX() + b.getWidth() && w.getX() + w.getWidth() > b.getX()) cobre = true;
        }
        for (AbstractWidget w : Plataforma.botoes(screen)) {
            if (w == b || w == b.realms) continue;
            Integer posto = descidos.get(w);
            boolean nosso = posto != null && w.getY() == posto;
            int base = nosso ? posto - passo : w.getY();
            boolean descer = cobre && b.visible && w.visible
                    && base + w.getHeight() > b.getY()
                    && w.getX() < dir && w.getX() + w.getWidth() > esq;
            if (descer) {
                if (!nosso) { w.setY(base + passo); descidos.put(w, base + passo); }
            } else if (nosso) {
                w.setY(base);
                descidos.remove(w);
            } else if (posto != null) {
                descidos.remove(w);
            }
        }
    }

    private static boolean eh(Component c, String chave, String... nomes) {
        if (c.getContents() instanceof TranslatableContents t && t.getKey().equals(chave)) return true;
        String s = c.getString().strip();
        if (s.equalsIgnoreCase(I18n.get(chave))) return true;
        for (String n : nomes) if (s.equalsIgnoreCase(n)) return true;
        return false;
    }

    /** Baixa os mods novos, marca tudo como pendente e reinicia o jogo. */
    public static void instalar() {
        if (ocupado) return;
        List<Estado.Aviso> lista = Estado.avisos();
        if (lista.isEmpty()) return;
        ocupado = true;
        Minecraft mc = Minecraft.getInstance();
        Thread t = new Thread(() -> {
            try {
                for (Estado.Aviso a : lista) {
                    if (a.tipo() != Estado.Tipo.NOVO) continue;
                    status = "Baixando " + a.titulo() + "...";
                    Rede.baixar(a.item(), Estado.pastaMods());
                    Estado.marcarPendente(a.mod(), a.versao());
                }
                status = "Reiniciando o jogo...";
                if (Reiniciar.preparar(Estado.pastaMods())) {
                    Thread.sleep(500);
                    mc.execute(mc::stop);
                    return;
                }
                status = "Instalado: feche e abra o jogo";
            } catch (Throwable e) {
                System.out.println("[Mods Plus Avisos] falhou: " + e);
                status = "Não deu certo, tente de novo";
                ocupado = false;
                try { Thread.sleep(4000); } catch (InterruptedException ignored) { }
                status = null;
                Estado.recalcular();
            }
        }, "ModsPlus-Instalar");
        t.setDaemon(true);
        t.start();
    }
}
