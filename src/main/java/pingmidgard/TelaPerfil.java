package pingmidgard;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Checkbox;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import java.util.UUID;
import java.util.function.DoubleConsumer;

/** Tela para escolher apelido e cor do ping (as imagens ficam em cada ping da roda). */
final class TelaPerfil extends Screen {
    private final Screen anterior;

    private EditBox apelido;
    private Checkbox automatica;
    private Barra matiz, saturacao, brilho;
    private Button salvar;

    private float h, s, v;
    private boolean corAuto;

    TelaPerfil(Screen anterior) {
        super(Component.literal("Nome e cor do ping"));
        this.anterior = anterior;
        corAuto = Perfil.cor == null;
        int rgb = corAuto ? Marcas.cor(eu()) : Perfil.cor;
        float[] hsv = hsv(rgb);
        h = hsv[0];
        s = hsv[1];
        v = hsv[2];
    }

    private UUID eu() {
        String a = apelido != null ? Perfil.limparApelido(apelido.getValue()) : Perfil.apelido;
        return Perfil.idPublico(Minecraft.getInstance().getUser().getProfileId(), a);
    }

    @Override
    protected void init() {
        int cx = width / 2, x = cx - 100;
        int y0 = Math.max(4, height / 2 - 112);

        String texto = apelido != null ? apelido.getValue() : (Perfil.apelido != null ? Perfil.apelido : "");
        apelido = new EditBox(font, x, y0 + 24, 200, 20, Component.literal("Apelido"));
        apelido.setMaxLength(24);
        apelido.setValue(texto);
        apelido.setHint(Component.literal(Minecraft.getInstance().getUser().getName()).withColor(0xFF707070));
        addRenderableWidget(apelido);

        automatica = Checkbox.builder(Component.literal("Cor automática"), font)
                .pos(x, y0 + 48).selected(corAuto)
                .onValueChange((c, sel) -> {
                    corAuto = sel;
                    if (sel) {
                        float[] a = hsv(Marcas.cor(eu()));
                        h = a[0];
                        s = a[1];
                        v = a[2];
                        matiz.definir(h);
                        saturacao.definir(s);
                        brilho.definir(v);
                    }
                    atualizar();
                }).build();
        addRenderableWidget(automatica);

        matiz = addRenderableWidget(new Barra(x, y0 + 72, "Matiz", h, val -> h = (float) val));
        saturacao = addRenderableWidget(new Barra(x, y0 + 94, "Saturação", s, val -> s = (float) val));
        brilho = addRenderableWidget(new Barra(x, y0 + 116, "Brilho", v, val -> v = (float) val));

        salvar = addRenderableWidget(Button.builder(Component.literal("Salvar"), b -> salvar())
                .bounds(cx - 100, y0 + 150, 98, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Cancelar"), b -> onClose())
                .bounds(cx + 2, y0 + 150, 98, 20).build());
        atualizar();
    }

    private void atualizar() {
        matiz.active = saturacao.active = brilho.active = !corAuto;
    }

    private int corAtual() {
        return corAuto ? Marcas.cor(eu()) : Mth.hsvToRgb(h, s, v) & 0xFFFFFF;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        super.render(g, mx, my, pt);
        int cx = width / 2, x = cx - 100;
        int y0 = Math.max(4, height / 2 - 112);
        g.drawCenteredString(font, title, cx, y0, 0xFFFFFFFF);
        g.drawString(font, Component.literal("Apelido (substitui seu nick no ping)"), x, y0 + 13, 0xFFA0A0A0);

        // amostra da cor
        int c = 0xFF000000 | corAtual();
        g.fill(x + 206, y0 + 72, x + 236, y0 + 136, 0xFF202020);
        g.fill(x + 207, y0 + 73, x + 235, y0 + 135, c);

        // previa: seta na cor escolhida com o nome
        int px = x, py = y0 + 140;
        String nome = apelido.getValue().isBlank() ? Minecraft.getInstance().getUser().getName() : apelido.getValue().trim();
        g.drawString(font, nome, px, py - 2, c);
        g.drawString(font, "12 m", px + font.width(nome) + 6, py - 2, 0xFFDADADA);
    }

    // ---------- salvar ----------

    private void salvar() {
        Perfil.apelido = Perfil.limparApelido(apelido.getValue());
        Perfil.cor = corAuto ? null : corAtual();
        Perfil.salvar();
        Rede.enviarPerfil();
        onClose();
    }

    @Override
    public void onClose() {
        if (minecraft != null) minecraft.setScreen(anterior);
    }

    // ---------- cor ----------

    private static float[] hsv(int rgb) {
        float r = (rgb >> 16 & 255) / 255f, g = (rgb >> 8 & 255) / 255f, b = (rgb & 255) / 255f;
        float max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b)), d = max - min;
        float hue = 0;
        if (d > 0) {
            if (max == r) hue = ((g - b) / d) % 6f;
            else if (max == g) hue = (b - r) / d + 2;
            else hue = (r - g) / d + 4;
            hue /= 6f;
            if (hue < 0) hue += 1;
        }
        return new float[]{hue, max == 0 ? 0 : d / max, max};
    }

    private static final class Barra extends AbstractSliderButton {
        private final String nome;
        private final DoubleConsumer muda;

        Barra(int x, int y, String nome, double inicial, DoubleConsumer muda) {
            super(x, y, 200, 20, Component.empty(), inicial);
            this.nome = nome;
            this.muda = muda;
            updateMessage();
        }

        void definir(double x) {
            value = x;
            updateMessage();
        }

        @Override
        protected void updateMessage() {
            setMessage(Component.literal(nome + ": " + Math.round(value * 100) + "%"));
        }

        @Override
        protected void applyValue() {
            muda.accept(value);
        }
    }
}
