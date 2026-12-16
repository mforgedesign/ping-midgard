package pingmidgard;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.tinyfd.TinyFileDialogs;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** Configura um ping da roda: imagem, texto e quem ve. O slot 0 (padrao) so tem o "quem ve". */
final class TelaSlot extends Screen {
    private final int slot;
    private final Screen anterior;
    private final Perfil.Slot ed;

    private EditBox texto;
    private Button escolher, remover, salvar, fundo;
    /** "Remover fundo" ligado (vale para a sessao toda). */
    private static boolean tirarFundo;
    /** Ultimo arquivo escolhido nesta tela, para refazer quando o "Remover fundo" muda. */
    private Path ultimo;
    private volatile boolean enviando;
    private Component status = Component.literal("PNG, JPG, GIF ou BMP (pode arrastar pra cá).");
    private int corStatus = 0xFF808080;

    private final Ui.Lista lista = new Ui.Lista(new Ui.Linha() {
        @Override
        public void desenhar(GuiGraphics g, PingMod.Pessoa p, int x, int y, int w, int mx, int my) {
            Ui.caixa(g, x + w - 18, y + 5, ed.ve(p.nome()), Ui.dentro(mx, my, x, y, w, Ui.Lista.ALT));
        }

        @Override
        public boolean clicar(PingMod.Pessoa p, int x, int y, int w, double mx, double my) {
            String n = p.nome();
            ed.marcar(n, !ed.ve(n));
            return true;
        }
    }, this::salvos); // salvos que sairam continuam na lista (em cinza) e marcados

    private java.util.Collection<String> salvos() {
        return ed.nomes;
    }

    TelaSlot(int slot, Screen anterior) {
        super(Component.literal(slot == 0 ? "Ping padrão" : "Ping " + slot));
        this.slot = slot;
        this.anterior = anterior;
        this.ed = Perfil.SLOTS[slot].copia();
    }

    private int x0() {
        return slot == 0 ? width / 2 - 110 : width / 2 - 205;
    }

    @Override
    protected void init() {
        int y0 = 30;
        int lx = slot == 0 ? x0() : width / 2 + 5, lw = slot == 0 ? 220 : 210;
        if (slot != 0) {
            int x = x0();
            String t = texto != null ? texto.getValue() : (ed.texto != null ? ed.texto : "");
            texto = new EditBox(font, x, y0 + 12, 200, 20, Component.literal("Texto"));
            texto.setMaxLength(24);
            texto.setValue(t);
            texto.setHint(Component.literal("Texto (opcional), ex.: Perigo").withColor(0xFF707070));
            addRenderableWidget(texto);
            escolher = addRenderableWidget(Button.builder(Component.literal("Escolher imagem…"), b -> abrirArquivo())
                    .bounds(x, y0 + 40, 98, 20).build());
            remover = addRenderableWidget(Button.builder(Component.literal("Sem imagem"), b -> {
                ed.img = null;
                ultimo = null;
                mostrar("Sem imagem: usa a seta padrão.", 0xFFA0A0A0);
                atualizar();
            }).bounds(x + 102, y0 + 40, 98, 20).build());
            fundo = addRenderableWidget(Button.builder(textoFundo(), b -> {
                tirarFundo = !tirarFundo;
                b.setMessage(textoFundo());
                if (ultimo != null) usarArquivo(ultimo);
            }).bounds(x, y0 + 64, 200, 20).tooltip(Tooltip.create(Component.literal(
                    "Deixa transparente o fundo liso (branco, cor sólida) em volta do desenho. "
                    + "Feito para imagens simples; desligue se cortar parte do desenho."))).build());
            addRenderableWidget(new Ui.BotaoTecla(x, y0 + 88, 200, "Atalho deste ping", PingMod.teclasSlot[slot]));
            addRenderableWidget(new Duracao(x, y0 + 112, 200));
        }
        addRenderableWidget(Button.builder(Component.literal("Marcar todos"), b -> ed.todos(true))
                .bounds(lx, y0 + 12, lw / 2 - 2, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Desmarcar todos"), b -> ed.todos(false))
                .bounds(lx + lw / 2 + 2, y0 + 12, lw / 2 - 2, 20).build());
        lista.posicao(lx, y0 + 36, lw, Math.max(44, height - 30 - (y0 + 36) - 6));
        lista.atualizar(p -> true);

        int by = height - 26;
        salvar = addRenderableWidget(Button.builder(Component.literal("Salvar"), b -> salvar())
                .bounds(width / 2 - 102, by, 100, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Cancelar"), b -> onClose())
                .bounds(width / 2 + 2, by, 100, 20).build());
        atualizar();
    }

    private void atualizar() {
        if (escolher != null) escolher.active = !enviando;
        if (fundo != null) fundo.active = !enviando;
        if (remover != null) remover.active = !enviando && ed.img != null;
        if (salvar != null) salvar.active = !enviando;
    }

    @Override
    public void tick() {
        if (minecraft.level != null && minecraft.level.getGameTime() % 40 == 0) lista.atualizar(p -> true);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        super.render(g, mx, my, pt);
        g.drawCenteredString(font, title, width / 2, 10, 0xFFFFFFFF);
        int y0 = 30;
        int lx = slot == 0 ? x0() : width / 2 + 5;
        int quantos = 0;
        int online = 0;
        for (PingMod.Pessoa p : lista.itens()) {
            if (!p.online()) continue;
            online++;
            if (ed.ve(p.nome())) quantos++;
        }
        String quem = ed.exceto && ed.nomes.isEmpty() ? "todos" : quantos + " de " + online + " online";
        g.drawString(font, Component.literal("Quem vê este ping: " + quem), lx, y0, 0xFFA0A0A0);
        lista.desenhar(g, font, mx, my, "Ninguém mais com o mod ping conectado agora.");

        if (slot != 0) {
            int x = x0();
            g.drawString(font, Component.literal("Texto que aparece junto do nome"), x, y0, 0xFFA0A0A0);
            // previa: imagem (ou seta) com o nome e o texto
            int py = y0 + 140, lado = 52;
            g.fill(x, py, x + 200, py + lado + 4, 0x60000000);
            int cor = 0xFF000000 | (Perfil.cor != null ? Perfil.cor : Marcas.cor(Ui.eu()));
            int icx = x + 2 + lado / 2, icy = py + 2 + lado / 2;
            if (!Ui.imagem(g, ed.img, icx, icy, lado)) {
                if (ed.img != null) g.drawCenteredString(font, "…", icx, icy - 4, 0xFFA0A0A0);
                else Ui.seta(g, icx, icy, cor, 16);
            }
            String nome = Perfil.apelido != null ? Perfil.apelido : Minecraft.getInstance().getUser().getName();
            g.drawString(font, nome, x + lado + 8, py + 10, cor);
            String t = texto.getValue().trim();
            if (!t.isEmpty()) g.drawString(font, "· " + t, x + lado + 8, py + 22, 0xFFFFFFFF);
            g.drawString(font, "12 m", x + lado + 8, py + 34, 0xFFDADADA);
            g.drawWordWrap(font, status, x, py + lado + 10, 200, corStatus);
        } else {
            g.drawCenteredString(font, Component.literal("O ping padrão (toque rápido) usa a seta e seu nome.").withColor(0xFF909090),
                    width / 2, height - 40, 0xFF909090);
        }
    }

    @Override
    public boolean mouseClicked(double mx, double my, int botao) {
        if (Ui.BotaoTecla.mouse(botao)) return true;
        if (botao == 0 && lista.clicar(mx, my)) return true;
        return super.mouseClicked(mx, my, botao);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        return lista.rolar(mx, my, sy) || super.mouseScrolled(mx, my, sx, sy);
    }

    private void mostrar(String t, int cor) {
        status = Component.literal(t);
        corStatus = cor;
    }

    /** Quanto tempo o ping fica na tela: 3 a 30 s, de 1 em 1. */
    private final class Duracao extends AbstractSliderButton {
        Duracao(int x, int y, int w) {
            super(x, y, w, 20, Component.empty(),
                    (double) (ed.duracao - Perfil.DUR_MIN) / (Perfil.DUR_MAX - Perfil.DUR_MIN));
            updateMessage();
        }

        private int segundos() {
            return Perfil.duracao(Perfil.DUR_MIN + (int) Math.round(value * (Perfil.DUR_MAX - Perfil.DUR_MIN)));
        }

        @Override
        protected void updateMessage() {
            setMessage(Component.literal("Duração na tela: " + segundos() + " s"));
        }

        @Override
        protected void applyValue() {
            ed.duracao = segundos();
        }
    }

    // ---------- imagem ----------

    private void abrirArquivo() {
        if (enviando) return;
        Thread t = new Thread(() -> {
            String escolhido;
            try (MemoryStack pilha = MemoryStack.stackPush()) {
                String[] tipos = {"*.png", "*.jpg", "*.jpeg", "*.gif", "*.bmp", "*.tif", "*.tiff"};
                PointerBuffer filtro = pilha.mallocPointer(tipos.length);
                for (String tipo : tipos) filtro.put(pilha.UTF8(tipo));
                filtro.flip();
                escolhido = TinyFileDialogs.tinyfd_openFileDialog("Imagem do ping", null, filtro,
                        "Imagens (PNG, JPG, GIF, BMP)", false);
            }
            if (escolhido != null) {
                Path p = Path.of(escolhido);
                Minecraft.getInstance().execute(() -> usarArquivo(p));
            }
        }, "PingMidgard-Arquivo");
        t.setDaemon(true);
        t.start();
    }

    @Override
    public void onFilesDrop(List<Path> arquivos) {
        if (slot != 0 && !arquivos.isEmpty()) usarArquivo(arquivos.get(0));
    }

    private void usarArquivo(Path arquivo) {
        if (enviando) return;
        if (!Files.isRegularFile(arquivo)) {
            mostrar("Isso não é um arquivo de imagem.", 0xFFFF7070);
            return;
        }
        ultimo = arquivo;
        boolean comFundo = tirarFundo;
        enviando = true;
        mostrar("Comprimindo e enviando…", 0xFFE0E0A0);
        atualizar();
        Thread t = new Thread(() -> {
            String erro = null, hash = null;
            int kb = 0, tirados = -1;
            try {
                if (Files.size(arquivo) > 64L * 1024 * 1024) throw new java.io.IOException("Arquivo grande demais (máx. 64 MB).");
                Perfil.Comprimida c = Perfil.comprimir(Files.readAllBytes(arquivo), comFundo);
                byte[] png = c.png();
                tirados = c.fundo();
                kb = (png.length + 1023) / 1024;
                hash = Perfil.enviar(png);
                Imagens.guardar(hash, png);
            } catch (Exception e) {
                erro = e.getMessage() != null ? e.getMessage() : e.toString();
            }
            String h2 = hash, e2 = erro;
            int k2 = kb, t2 = tirados;
            Minecraft.getInstance().execute(() -> {
                enviando = false;
                if (e2 != null) {
                    mostrar("Não deu: " + e2, 0xFFFF7070);
                } else {
                    ed.img = h2;
                    Imagens.textura(h2);
                    String extra = t2 > 0 ? " Fundo removido." : t2 == 0 ? " (Não achei fundo liso para tirar.)" : "";
                    mostrar("Imagem enviada (" + k2 + " KB)." + extra + " Clique em Salvar.", 0xFF90E090);
                }
                if (minecraft != null && minecraft.screen == this) atualizar();
            });
        }, "PingMidgard-Envio");
        t.setDaemon(true);
        t.start();
    }

    private static Component textoFundo() {
        return Component.literal("Remover fundo: " + (tirarFundo ? "§aSim" : "Não"));
    }

    private void salvar() {
        if (texto != null) {
            ed.texto = Perfil.limparApelido(texto.getValue());
        }
        Perfil.SLOTS[slot].copiarDe(ed);
        Perfil.salvar();
        Perfil.confirmar();
        onClose();
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (Ui.BotaoTecla.tecla(key, scan)) return true;
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public void onClose() {
        Ui.BotaoTecla.soltar();
        minecraft.setScreen(anterior);
    }
}
