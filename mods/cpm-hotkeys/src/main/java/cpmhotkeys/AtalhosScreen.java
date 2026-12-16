package cpmhotkeys;

import java.util.ArrayList;
import java.util.List;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Checkbox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

/**
 * Shown on joining a world: every CPM Hotkeys binding with what it does and its key, rebindable in place. The keys
 * are the same KeyMappings as the Controls screen, so a change here shows there and the other way around.
 */
public class AtalhosScreen extends Screen {
    private static final int LARGURA_MAX = 440;
    private static final int LINHA = 24;
    private static final int TITULO_SECAO = 14;
    private static final int TECLA_W = 92;
    private static final int FUNDO = 0xE0101418, BORDA = 0xFF2C3440, SECAO = 0xFF7FC8FF, DESC = 0xFF9AA4B0;

    private final Screen parent;
    /** Rows in order; a null binding is a section title. */
    private final List<Linha> linhas = new ArrayList<>();
    private KeyMapping gravando;
    /** Full description of the row under the mouse when it did not fit, shown as a tooltip. */
    private String dica;
    private double rolagem;
    private int largura, painelX, painelY, painelH, listaTopo, listaFim;

    private record Linha(KeyMapping binding, String secao) {}

    public AtalhosScreen(Screen parent) {
        super(Component.translatable("screen.cpmhotkeys.atalhos.title"));
        this.parent = parent;
        String atual = null;
        for (KeyMapping k : CpmHotkeys.BINDINGS) {
            String secao = k.getName().contains(".mestre.") ? "mestre"
                    : k.getName().contains(".slot") ? "slots" : "models";
            if (!secao.equals(atual)) {
                linhas.add(new Linha(null, secao));
                atual = secao;
            }
            linhas.add(new Linha(k, secao));
        }
    }

    @Override
    protected void init() {
        largura = Math.min(width - 16, LARGURA_MAX);
        painelH = Math.min(height - 16, 300);
        painelX = (width - largura) / 2;
        painelY = (height - painelH) / 2;
        listaTopo = painelY + 40;
        listaFim = painelY + painelH - 52;
        int baixo = painelY + painelH - 46;
        int y = painelY + painelH - 24;
        addRenderableWidget(Button.builder(Component.translatable("screen.cpmhotkeys.atalhos.controles"),
                b -> minecraft.setScreen(new KeyBindsScreen(this, minecraft.options)))
                .bounds(painelX + 10, y, 160, 18).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> onClose())
                .bounds(painelX + largura - 110, y, 100, 18).build());
        rolagem = Mth.clamp(rolagem, 0, maxRolagem());
    }

    private int alturaLista() {
        int h = 0;
        for (Linha l : linhas) {
            h += l.binding == null ? TITULO_SECAO : LINHA;
        }
        return h;
    }

    private double maxRolagem() {
        return Math.max(0, alturaLista() - (listaFim - listaTopo));
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float pt) {
        super.renderBackground(g, mx, my, pt);
        g.fill(painelX, painelY, painelX + largura, painelY + painelH, FUNDO);
        g.renderOutline(painelX, painelY, largura, painelH, BORDA);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        super.render(g, mx, my, pt);
        g.drawCenteredString(font, title, width / 2, painelY + 8, 0xFFFFFF);
        g.drawCenteredString(font, Component.translatable("screen.cpmhotkeys.atalhos.dica"), width / 2, painelY + 22, DESC);

        g.enableScissor(painelX + 1, listaTopo, painelX + largura - 1, listaFim);
        int y = listaTopo - (int) rolagem;
        dica = null;
        for (Linha l : linhas) {
            if (l.binding == null) {
                if (y + TITULO_SECAO > listaTopo && y < listaFim) {
                    g.drawString(font, Component.translatable("screen.cpmhotkeys.atalhos.secao." + l.secao),
                            painelX + 10, y + 4, SECAO);
                }
                y += TITULO_SECAO;
                continue;
            }
            if (y + LINHA > listaTopo && y < listaFim) {
                linha(g, l.binding, y, mx, my);
            }
            y += LINHA;
        }
        g.disableScissor();
        if (dica != null) {
            g.renderTooltip(font, font.split(Component.literal(dica), 220), mx, my);
        }
        if (maxRolagem() > 0) {
            int trilho = listaFim - listaTopo;
            int barra = Math.max(16, trilho * trilho / alturaLista());
            int by = listaTopo + (int) ((trilho - barra) * (rolagem / maxRolagem()));
            g.fill(painelX + largura - 5, by, painelX + largura - 2, by + barra, 0xFF56606C);
        }
    }

    private void linha(GuiGraphics g, KeyMapping k, int y, int mx, int my) {
        int textoW = largura - TECLA_W - 30;
        g.drawString(font, font.plainSubstrByWidth(I18n.get(k.getName()), textoW), painelX + 10, y + 2, 0xFFFFFF);
        String desc = descricao(k);
        g.drawString(font, font.plainSubstrByWidth(desc, textoW), painelX + 10, y + 12, DESC);
        if (font.width(desc) > textoW && dentroLista(my) && mx >= painelX + 10 && mx < painelX + 10 + textoW
                && my >= y && my < y + LINHA) {
            dica = desc;
        }
        int bx = painelX + largura - TECLA_W - 12, by = y + 2;
        boolean sobre = dentroLista(my) && mx >= bx && mx < bx + TECLA_W && my >= by && my < by + 18;
        boolean vazia = k.isUnbound();
        g.fill(bx, by, bx + TECLA_W, by + 18, k == gravando ? 0xFF4A3A10 : sobre ? 0xFF34404E : 0xFF222A34);
        g.renderOutline(bx, by, TECLA_W, 18, k == gravando ? 0xFFF5B83D : sobre ? 0xFF7FC8FF : BORDA);
        Component texto = k == gravando
                ? Component.literal("> ").append(k.getTranslatedKeyMessage()).append(" <").withStyle(ChatFormatting.YELLOW)
                : vazia ? Component.translatable("screen.cpmhotkeys.atalhos.sem_tecla").withStyle(ChatFormatting.DARK_GRAY)
                        : k.getTranslatedKeyMessage();
        g.drawCenteredString(font, texto, bx + TECLA_W / 2, by + 5, 0xFFFFFF);
    }

    /** What the binding does; a slot's text names its model. */
    private static String descricao(KeyMapping k) {
        String nome = k.getName();
        String id = nome.substring(nome.lastIndexOf('.') + 1);
        if (id.startsWith("slot")) {
            String model = Config.slots[Integer.parseInt(id.substring(4)) - 1];
            return model.isEmpty() ? I18n.get("screen.cpmhotkeys.atalhos.desc.slot_vazio")
                    : I18n.get("screen.cpmhotkeys.atalhos.desc.slot", CpmHotkeys.displayName(model));
        }
        String chave = "screen.cpmhotkeys.atalhos.desc." + (nome.contains(".mestre.") ? "mestre." : "") + id;
        return I18n.exists(chave) ? I18n.get(chave) : "";
    }

    private boolean dentroLista(double my) {
        return my >= listaTopo && my < listaFim;
    }

    /** The binding whose key box is under the mouse, or null. */
    private KeyMapping teclaEm(double mx, double my) {
        if (!dentroLista(my)) {
            return null;
        }
        int bx = painelX + largura - TECLA_W - 12;
        int y = listaTopo - (int) rolagem;
        for (Linha l : linhas) {
            int h = l.binding == null ? TITULO_SECAO : LINHA;
            if (l.binding != null && mx >= bx && mx < bx + TECLA_W && my >= y + 2 && my < y + 20) {
                return l.binding;
            }
            y += h;
        }
        return null;
    }

    private void definir(InputConstants.Key key) {
        gravando.setKey(key);
        KeyMapping.resetMapping();
        minecraft.options.save();
        gravando = null;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (gravando != null) {
            definir(InputConstants.Type.MOUSE.getOrCreate(button));
            return true;
        }
        KeyMapping k = teclaEm(mx, my);
        if (k != null) {
            if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
                gravando = k;
                definir(InputConstants.UNKNOWN);
            } else {
                gravando = k;
            }
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (gravando != null) {
            definir(keyCode == GLFW.GLFW_KEY_ESCAPE ? InputConstants.UNKNOWN : InputConstants.getKey(keyCode, scanCode));
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        rolagem = Mth.clamp(rolagem - dy * LINHA, 0, maxRolagem());
        return true;
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }
}
