package cpmhotkeys;

import java.util.List;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

/** One key per button (or dropdown option) of the current model's gesture menu. */
public class GestosScreen extends Screen {
    private static final int LINHA = 22;
    private static final int TECLA_W = 92;

    private final Screen parent;
    private List<Gestos.Acao> acoes = List.of();
    private Gestos.Acao gravando;
    private double rolagem;
    private int largura, x0, topo, fim;

    private final String model;
    private final boolean toggles;
    private boolean requested;
    private String status = "loading";

    public GestosScreen(Screen parent) {
        this(parent, null);
    }

    GestosScreen(Screen parent, String model) {
        super(Component.translatable(model == null ? "screen.cpmhotkeys.gestos.title" : "screen.cpmhotkeys.toggle.title"));
        this.parent = parent;
        this.toggles = model != null;
        this.model = toggles ? model : Gestos.modelo();
    }

    @Override
    protected void init() {
        largura = Math.min(width - 16, 380);
        x0 = (width - largura) / 2;
        topo = 42;
        fim = height - 32;
        if (!toggles) {
            acoes = Gestos.acoes();
        } else if (!requested) {
            requested = true;
            Gestos.toggles(model, minecraft).whenCompleteAsync((list, error) -> {
                if (minecraft.screen != this) return;
                status = error == null ? "empty" : "error";
                if (list != null) acoes = list;
            }, minecraft);
        }
        rolagem = Mth.clamp(rolagem, 0, maxRolagem());
        addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> { if (toggles) parent.onClose(); else onClose(); })
                .bounds(width / 2 - 50, height - 26, 100, 20).build());
    }

    private double maxRolagem() {
        return Math.max(0, acoes.size() * LINHA - (fim - topo));
    }

    private static String rotulo(Gestos.Acao a) {
        if (a.opcao() == null) {
            return a.botao();
        }
        String opcao = a.opcao().equals(Gestos.PROXIMA) ? I18n.get("screen.cpmhotkeys.gestos.proxima")
                : a.opcao().isBlank() ? I18n.get("screen.cpmhotkeys.gestos.nenhum") : a.opcao();
        return a.botao() + ": " + opcao;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        super.render(g, mx, my, pt);
        g.drawCenteredString(font, title, width / 2, 8, 0xFFFFFF);
        String modelo = model;
        String sub = toggles && acoes.isEmpty() ? I18n.get("screen.cpmhotkeys.toggle." + status)
                : acoes.isEmpty() ? I18n.get("screen.cpmhotkeys.gestos.vazio")
                : I18n.get("screen.cpmhotkeys.gestos.dica", CpmHotkeys.displayName(modelo));
        g.drawCenteredString(font, font.plainSubstrByWidth(sub, width - 8), width / 2, 24, 0x9AA4B0);
        g.enableScissor(x0, topo, x0 + largura, fim);
        int y = topo - (int) rolagem;
        for (Gestos.Acao a : acoes) {
            if (y + LINHA > topo && y < fim) {
                g.drawString(font, font.plainSubstrByWidth(rotulo(a), largura - TECLA_W - 16), x0 + 4, y + 7, 0xFFFFFF);
                int bx = x0 + largura - TECLA_W - 8;
                InputConstants.Key key = Gestos.tecla(model, a);
                g.fill(bx, y + 2, bx + TECLA_W, y + 20, a.equals(gravando) ? 0xFF4A3A10 : 0xFF222A34);
                g.renderOutline(bx, y + 2, TECLA_W, 18, a.equals(gravando) ? 0xFFF5B83D : 0xFF2C3440);
                Component texto = a.equals(gravando) ? Component.literal("> ... <").withStyle(ChatFormatting.YELLOW)
                        : key.equals(InputConstants.UNKNOWN) ? Component.literal("—").withStyle(ChatFormatting.DARK_GRAY)
                                : key.getDisplayName();
                g.drawCenteredString(font, texto, bx + TECLA_W / 2, y + 7, 0xFFFFFF);
            }
            y += LINHA;
        }
        g.disableScissor();
        if (maxRolagem() > 0) {
            int trilho = fim - topo;
            int barra = Math.max(16, trilho * trilho / (acoes.size() * LINHA));
            int by = topo + (int) ((trilho - barra) * (rolagem / maxRolagem()));
            g.fill(x0 + largura - 4, by, x0 + largura - 1, by + barra, 0xFF56606C);
        }
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (gravando != null) {
            gravar(InputConstants.Type.MOUSE.getOrCreate(button));
            return true;
        }
        int bx = x0 + largura - TECLA_W - 8;
        if (my >= topo && my < fim && mx >= (toggles ? x0 : bx) && mx < bx + TECLA_W) {
            int i = (int) ((my - topo + rolagem) / LINHA);
            if (i >= 0 && i < acoes.size()) {
                if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
                    Gestos.definir(model, acoes.get(i), InputConstants.UNKNOWN);
                } else {
                    gravando = acoes.get(i);
                }
                return true;
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    private void gravar(InputConstants.Key key) {
        Gestos.definir(model, gravando, key);
        gravando = null;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (gravando != null) {
            gravar(keyCode == GLFW.GLFW_KEY_ESCAPE ? InputConstants.UNKNOWN : InputConstants.getKey(keyCode, scanCode));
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
