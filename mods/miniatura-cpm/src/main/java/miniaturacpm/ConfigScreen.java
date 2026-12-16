package miniaturacpm;

import java.util.function.IntConsumer;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

/** Settings screen opened from Mod Menu, /miniatura, or keybind, with a live corner preview. */
public class ConfigScreen extends Screen {
    private static final int COL_W = 152;
    private static final int GAP = 8;

    private final Screen parent;

    public ConfigScreen(Screen parent) {
        super(Component.translatable("screen.miniaturacpm.title"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int totalW = COL_W * 2 + GAP;
        int leftX = Math.max(12, (width - totalW) / 2);
        int rightX = leftX + COL_W + GAP;
        int y = 32;
        int row = 24;

        addRenderableWidget(CycleButton.onOffBuilder(Config.enabled)
                .create(leftX, y, COL_W, 20, Component.translatable("option.miniaturacpm.enabled"), (b, v) -> {
                    Config.enabled = v;
                    Config.save();
                }));
        addRenderableWidget(new IntSlider(rightX, y, COL_W, "option.miniaturacpm.scale",
                Config.MIN_SCALE, Config.MAX_SCALE, Config.scale, v -> Config.scale = v));
        y += row;

        addRenderableWidget(new IntSlider(leftX, y, COL_W, "option.miniaturacpm.width",
                Config.MIN_WIDTH, Config.MAX_WIDTH, Config.width, v -> Config.width = v));
        addRenderableWidget(new IntSlider(rightX, y, COL_W, "option.miniaturacpm.height",
                Config.MIN_HEIGHT, Config.MAX_HEIGHT, Config.height, v -> Config.height = v));
        y += row;

        addRenderableWidget(new IntSlider(leftX, y, COL_W, "option.miniaturacpm.margin_x",
                Config.MIN_MARGIN, Config.MAX_MARGIN, Config.marginX, v -> Config.marginX = v));
        addRenderableWidget(new IntSlider(rightX, y, COL_W, "option.miniaturacpm.margin_y",
                Config.MIN_MARGIN, Config.MAX_MARGIN, Config.marginY, v -> Config.marginY = v));
        y += row;

        addRenderableWidget(new IntSlider(leftX, y, COL_W, "option.miniaturacpm.yaw",
                Config.MIN_YAW, Config.MAX_YAW, Config.yawOffset, v -> Config.yawOffset = v));
        addRenderableWidget(CycleButton.onOffBuilder(Config.followHead)
                .create(rightX, y, COL_W, 20, Component.translatable("option.miniaturacpm.follow_head"), (b, v) -> {
                    Config.followHead = v;
                    Config.save();
                }));
        y += row;

        addRenderableWidget(new IntSlider(leftX, y, COL_W, "option.miniaturacpm.bg_opacity",
                0, 100, Config.bgOpacity, v -> Config.bgOpacity = v));
        addRenderableWidget(CycleButton.onOffBuilder(Config.showBorder)
                .create(rightX, y, COL_W, 20, Component.translatable("option.miniaturacpm.border"), (b, v) -> {
                    Config.showBorder = v;
                    Config.save();
                }));
        y += row;

        addRenderableWidget(CycleButton.onOffBuilder(Config.showInChat)
                .create(leftX, y, COL_W, 20, Component.translatable("option.miniaturacpm.show_in_chat"), (b, v) -> {
                    Config.showInChat = v;
                    Config.save();
                }));
        addRenderableWidget(CycleButton.onOffBuilder(Config.showStatusDot)
                .create(rightX, y, COL_W, 20, Component.translatable("option.miniaturacpm.status_dot"), (b, v) -> {
                    Config.showStatusDot = v;
                    Config.save();
                }));
        y += row + 6;

        addRenderableWidget(Button.builder(Component.translatable("button.miniaturacpm.reset"), b -> {
            Config.resetDefaults();
            rebuildWidgets();
        }).bounds(leftX, y, COL_W, 20).build());
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onClose())
                .bounds(rightX, y, COL_W, 20).build());
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        graphics.drawCenteredString(font, title, width / 2, 12, 0xFFFFFF);
        if (Config.enabled && minecraft != null && minecraft.player != null && minecraft.level != null) {
            PaperdollHud.drawBox(graphics, minecraft.getDeltaTracker());
        }
    }

    @Override
    public void onClose() {
        Config.save();
        if (minecraft != null) {
            minecraft.setScreen(parent);
        }
    }

    private static final class IntSlider extends AbstractSliderButton {
        private final String langKey;
        private final int min;
        private final int max;
        private final IntConsumer setter;

        IntSlider(int x, int y, int width, String langKey, int min, int max, int current, IntConsumer setter) {
            super(x, y, width, 20, Component.empty(), (double) (current - min) / (double) Math.max(1, max - min));
            this.langKey = langKey;
            this.min = min;
            this.max = max;
            this.setter = setter;
            updateMessage();
        }

        private int currentValue() {
            return Mth.clamp(min + (int) Math.round(value * (max - min)), min, max);
        }

        @Override
        protected void updateMessage() {
            setMessage(Component.translatable(langKey, currentValue()));
        }

        @Override
        protected void applyValue() {
            setter.accept(currentValue());
            Config.save();
        }
    }
}
