package pingmidgard;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Checkbox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.util.List;

/** Configuracoes do ping, com a roda ao lado: clicar numa fatia configura aquele ping. */
final class TelaConfig extends Screen {
    private static final String DICA_TECLA =
            "Tocar na tecla abaixo aciona o ping padrão. Tocar e segurar abre a roda de pings.";
    private static final int COLUNA = 240, VAO = 24;

    private final Screen anterior;
    private final Roda roda = new Roda(1);
    private int rx, ry, colX, secPing, secAtalhos, dicaY;
    private List<FormattedCharSequence> dica = List.of();

    TelaConfig(Screen anterior) {
        super(Component.literal("Configurações de ping"));
        this.anterior = anterior;
    }

    @Override
    protected void init() {
        dica = font.split(Component.literal(DICA_TECLA), COLUNA);
        // altura da coluna: 2 titulos de secao, 3 botoes, dica, 2 botoes de tecla, caixa e Concluido
        int topo = 24, livre = height - topo - 6;
        int alturaCol = 12 + 3 * 24 + 12 + dica.size() * 10 + 4 + 2 * 24 + 4 + 24 + 20;
        // folga entre os grupos: generosa quando cabe, apertada em janelas pequenas
        int folga = Math.max(2, Math.min(14, (livre - alturaCol) / 3));
        alturaCol += 2 * folga;
        int y = topo + Math.max(0, (livre - alturaCol) / 2);

        // roda do lado esquerdo, do tamanho que couber (sobra espaco para a legenda embaixo)
        float esc = Math.max(0.6f, Math.min(1.1f, Math.min((livre - 22) / (2f * Roda.ALCANCE),
                (width - COLUNA - VAO - 16) / (2f * Roda.ALCANCE))));
        roda.escala(esc);
        int alc = Math.round(Roda.ALCANCE * esc);
        int total = 2 * alc + VAO + COLUNA;
        int esq = Math.max(6, (width - total) / 2);
        rx = esq + alc;
        ry = topo + livre / 2 - 6;
        colX = esq + 2 * alc + VAO;
        int x = colX, w = Math.min(COLUNA, width - x - 6);

        secPing = y;
        y += 12;
        addRenderableWidget(Button.builder(Component.literal("Nome e cor do ping…"),
                b -> minecraft.setScreen(new TelaPerfil(this))).bounds(x, y, w, 20).build());
        y += 24;
        addRenderableWidget(Button.builder(Component.literal("Quem vê o ping padrão…"),
                b -> minecraft.setScreen(new TelaSlot(Ui.CENTRO, this))).bounds(x, y, w, 20).build());
        y += 24;
        addRenderableWidget(Button.builder(Component.literal("Silenciar pings…"),
                b -> minecraft.setScreen(new TelaSilencio(this))).bounds(x, y, w / 2 - 2, 20).build());
        addRenderableWidget(new Volume(x + w / 2 + 2, y, w - w / 2 - 2));
        y += 24 + folga;
        secAtalhos = y;
        y += 12;
        dicaY = y;
        y += dica.size() * 10 + 4;
        addRenderableWidget(new Ui.BotaoTecla(x, y, w, "Pingar / roda", PingMod.tecla));
        y += 24;
        addRenderableWidget(new Ui.BotaoTecla(x, y, w, "Abrir configs", PingMod.teclaConfig));
        y += 24 + 4;
        addRenderableWidget(Checkbox.builder(Component.literal("Abrir configs sempre ao logar"), font)
                .pos(x, y).selected(Perfil.abrirAoLogar)
                .onValueChange((c, sel) -> {
                    Perfil.abrirAoLogar = sel;
                    Perfil.salvar();
                }).build());
        y += 24 + folga;
        addRenderableWidget(Button.builder(Component.literal("Concluído"), b -> onClose())
                .bounds(x, y, w, 20).build());
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        super.render(g, mx, my, pt);
        g.drawCenteredString(font, title, width / 2, 8, 0xFFFFFFFF);
        secao(g, "PING", secPing);
        secao(g, "ATALHOS", secAtalhos);
        for (int i = 0; i < dica.size(); i++) g.drawString(font, dica.get(i), colX, dicaY + i * 10, 0xFF9AA0AA, false);

        int s = roda.setor(mx, my, rx, ry, false);
        roda.desenhar(g, font, rx, ry, s == Ui.CONFIG ? Ui.NENHUM : s, Ui.CONFIG);
        int baixo = ry + Math.round(Roda.ALCANCE * roda.escala()) + 6;
        if (s != Ui.NENHUM && s != Ui.CONFIG) {
            Roda.dica(g, font, rx, baixo - 2, Ui.nomeSetor(s), List.<String[]>of(new String[]{"Clique", " para configurar"}));
        } else {
            g.drawCenteredString(font, Component.literal("Clique num ping para configurar"), rx, baixo, 0xFF9AA0AA);
        }
    }

    /** Titulo de secao: texto pequeno com um filete ate o fim da coluna. */
    private void secao(GuiGraphics g, String nome, int y) {
        g.drawString(font, nome, colX, y, Roda.acento(), false);
        int fim = colX + Math.min(COLUNA, width - colX - 6);
        g.fill(colX + font.width(nome) + 6, y + 4, fim, y + 5, 0x40FFFFFF);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int botao) {
        if (Ui.BotaoTecla.mouse(botao)) return true;
        int s = botao == 0 ? roda.setor(mx, my, rx, ry, false) : Ui.NENHUM;
        if (s != Ui.NENHUM && s != Ui.CONFIG) {
            minecraft.setScreen(new TelaSlot(s, this));
            return true;
        }
        return super.mouseClicked(mx, my, botao);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (Ui.BotaoTecla.tecla(key, scan)) {
            rebuildWidgets();
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    /** Volume dos pings que eu ouco (0 a 100 %); toca o som ao soltar para ouvir como ficou. */
    private final class Volume extends net.minecraft.client.gui.components.AbstractSliderButton {
        Volume(int x, int y, int w) {
            super(x, y, w, 20, Component.empty(), Perfil.volume / 100.0);
            updateMessage();
        }

        @Override
        protected void updateMessage() {
            int v = (int) Math.round(value * 100);
            setMessage(Component.literal(v == 0 ? "Som: desligado" : "Som: " + v + "%"));
        }

        @Override
        protected void applyValue() {
            Perfil.volume = (int) Math.round(value * 100);
        }

        @Override
        public void onRelease(double mx, double my) {
            super.onRelease(mx, my);
            Perfil.salvar();
            PingMod.som(minecraft, null);
        }
    }

    @Override
    public void onClose() {
        Ui.BotaoTecla.soltar();
        minecraft.setScreen(anterior);
    }
}
