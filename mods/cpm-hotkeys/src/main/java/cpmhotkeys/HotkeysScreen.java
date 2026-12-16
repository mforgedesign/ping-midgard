package cpmhotkeys;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Checkbox;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/** "Hotkeys de Model": the key and the model of each slot, plus the auto-reload settings. */
public class HotkeysScreen extends Screen {
    private static final int WIDTH = 310;

    private final Screen parent;
    private final Button[] keyButtons = new Button[Config.SLOTS];
    private final Button[] modelButtons = new Button[Config.SLOTS];
    /** Slot whose key is being recorded, -1 when none. */
    private int recording = -1;
    private final int[] labelX = new int[Config.SLOTS], labelY = new int[Config.SLOTS];

    public HotkeysScreen(Screen parent) {
        super(Component.translatable("screen.cpmhotkeys.title"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int left = (width - WIDTH) / 2, top = 24;
        // the 10 rows go between the title and the bottom bar, in two columns when one doesn't fit
        int space = height - top - BOTTOM - 4;
        int columns = space >= Config.SLOTS * 21 ? 1 : 2;
        int rows = Config.SLOTS / columns;
        int rowHeight = Math.max(21, Math.min(24, space / rows));
        int columnWidth = columns == 1 ? WIDTH : Math.min(230, (width - 30) / 2);
        int labelWidth = columns == 1 ? 65 : 50, keyWidth = columns == 1 ? 85 : 60;
        int modelWidth = columnWidth - labelWidth - keyWidth - 5;
        int firstColumn = (width - columns * columnWidth - (columns - 1) * 10) / 2;
        for (int i = 0; i < Config.SLOTS; i++) {
            int slot = i, x = firstColumn + (i / rows) * (columnWidth + 10), y = top + (i % rows) * rowHeight;
            labelX[i] = x;
            labelY[i] = y + 6;
            keyButtons[i] = addRenderableWidget(Button.builder(Component.empty(), b -> {
                recording = slot;
                refresh();
            }).bounds(x + labelWidth, y, keyWidth, 20).build());
            modelButtons[i] = addRenderableWidget(Button.builder(Component.empty(),
                    b -> minecraft.setScreen(new ModelPickerScreen(this, slot)))
                    .bounds(x + labelWidth + keyWidth + 5, y, modelWidth, 20).build());
        }
        int y = height - BOTTOM + 4;
        addRenderableWidget(CycleButton.onOffBuilder(Config.detectReload)
                .create(left, y, 205, 20, Component.translatable("screen.cpmhotkeys.detect"), (b, on) -> {
                    Config.detectReload = on;
                    Config.save();
                })).setTooltip(Tooltip.create(Component.translatable("screen.cpmhotkeys.detect.dica")));
        addRenderableWidget(new RadiusSlider(left + 210, y, 100))
                .setTooltip(Tooltip.create(Component.translatable("screen.cpmhotkeys.radius.dica")));
        addRenderableWidget(Button.builder(Component.translatable("screen.cpmhotkeys.atalhos.ver"),
                b -> minecraft.setScreen(new AtalhosScreen(this))).bounds(width - 74, 4, 70, 16).build());
        addRenderableWidget(Button.builder(Component.translatable("screen.cpmhotkeys.gestos.ver"),
                b -> minecraft.setScreen(new GestosScreen(this))).bounds(4, 4, 70, 16).build());
        y += 24;
        autoButton = addRenderableWidget(Button.builder(Component.empty(), b -> {
            Config.cycleNext();
            CpmHotkeys.resetAutoReload();
            refresh();
        }).bounds(left, y, 150, 20).tooltip(Tooltip.create(Component.translatable("screen.cpmhotkeys.auto.dica"))).build());
        extraButton(0, left + 155, y, 155);
        y += 24;
        for (int i = 1; i < 5; i++) extraButton(i, left + (i - 1) * 78, y, i == 4 ? 76 : 74);
        y += 24;
        extraButton(5, left, y, 102);
        extraButton(6, left + 106, y, 98);
        addRenderableWidget(Button.builder(Component.literal("Toggle"),
                b -> minecraft.setScreen(new ModelPickerScreen(this, -1)))
                .bounds(left + 208, y, 102, 20)
                .tooltip(Tooltip.create(Component.translatable("screen.cpmhotkeys.toggle.tip"))).build());
        y += 24;
        addRenderableWidget(Checkbox.builder(Component.translatable("screen.cpmhotkeys.ao_logar"), font)
                .pos(left, y).selected(Config.showShortcuts).onValueChange((c, on) -> {
                    Config.showShortcuts = on;
                    Config.save();
                }).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> onClose())
                .bounds(left + 210, y, 100, 20).build());
        refresh();
    }

    /** Space under the slot rows: five rows of settings. */
    private static final int BOTTOM = 126;
    /** Lang keys of the extra key buttons, matching CpmHotkeys.extraBindings(). */
    private static final String[] EXTRA = {"painel", "next", "previous", "reload", "toggle_auto", "vestir", "tirar"};
    private final Button[] extraButtons = new Button[EXTRA.length];
    private Button autoButton;

    private void extraButton(int i, int x, int y, int w) {
        KeyMapping binding = CpmHotkeys.extraBindings()[i];
        extraButtons[i] = addRenderableWidget(Button.builder(Component.empty(), b -> {
            recording = Config.SLOTS + i;
            refresh();
        }).bounds(x, y, w, 20).tooltip(Tooltip.create(Component.translatable(binding.getName()))).build());
    }

    private KeyMapping binding(int index) {
        return index < Config.SLOTS ? CpmHotkeys.slotBinding(index) : CpmHotkeys.extraBindings()[index - Config.SLOTS];
    }

    private void refresh() {
        int auto = Config.cycleValue();
        autoButton.setMessage(auto == 0 ? Component.translatable("screen.cpmhotkeys.auto.off")
                : Component.translatable("screen.cpmhotkeys.auto.ciclo", Config.formatInterval(auto)));
        for (int i = 0; i < EXTRA.length; i++) {
            KeyMapping extra = CpmHotkeys.extraBindings()[i];
            Component key = extra.isUnbound() ? Component.literal("—") : extra.getTranslatedKeyMessage();
            String label = Component.translatable("screen.cpmhotkeys.tecla." + EXTRA[i]).getString() + ": ";
            int room = extraButtons[i].getWidth() - 8 - font.width(label);
            Component shown = Component.literal(fit(key.getString(), Math.max(10, room)));
            extraButtons[i].setMessage(recording == Config.SLOTS + i
                    ? Component.literal(label).append(Component.literal("> ").append(shown.copy().withStyle(ChatFormatting.WHITE,
                            ChatFormatting.UNDERLINE)).append(" <").withStyle(ChatFormatting.YELLOW))
                    : Component.literal(label).append(shown));
        }
        for (int i = 0; i < Config.SLOTS; i++) {
            Component key = CpmHotkeys.slotBinding(i).getTranslatedKeyMessage();
            keyButtons[i].setMessage(i == recording
                    ? Component.literal("> ").append(key.copy().withStyle(ChatFormatting.WHITE, ChatFormatting.UNDERLINE))
                            .append(" <").withStyle(ChatFormatting.YELLOW)
                    : key);
            String model = Config.slots[i];
            modelButtons[i].setMessage(model.isEmpty()
                    ? Component.translatable("screen.cpmhotkeys.no_model").withStyle(ChatFormatting.GRAY)
                    : CpmHotkeys.modelExists(model)
                            ? Component.literal(fit(CpmHotkeys.displayName(model), modelButtons[i].getWidth() - 8))
                            : Component.literal(fit(CpmHotkeys.displayName(model), modelButtons[i].getWidth() - 8))
                                    .withStyle(ChatFormatting.RED));
        }
    }

    /** Drops the folder, then cuts the end with "…", until {@code name} fits in {@code width}. */
    private String fit(String name, int width) {
        if (font.width(name) > width && name.contains("/")) {
            name = name.substring(name.lastIndexOf('/') + 1);
        }
        if (font.width(name) > width) {
            name = font.plainSubstrByWidth(name, width - font.width("…")) + "…";
        }
        return name;
    }

    /** Called by ModelPickerScreen; "" empties the slot. */
    void setModel(int slot, String model) {
        Config.slots[slot] = model;
        Config.save();
    }

    private void setKey(InputConstants.Key key) {
        KeyMapping binding = binding(recording);
        binding.setKey(key);
        KeyMapping.resetMapping();
        minecraft.options.save();
        recording = -1;
        refresh();
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (recording >= 0) {
            setKey(keyCode == GLFW.GLFW_KEY_ESCAPE ? InputConstants.UNKNOWN : InputConstants.getKey(keyCode, scanCode));
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (recording >= 0) {
            setKey(InputConstants.Type.MOUSE.getOrCreate(button));
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        graphics.drawCenteredString(font, title, width / 2, 8, 0xFFFFFF);
        for (int i = 0; i < Config.SLOTS; i++) {
            graphics.drawString(font, Component.translatable("screen.cpmhotkeys.slot", i + 1), labelX[i], labelY[i], 0xFFFFFF);
        }
    }

    @Override
    public void onClose() {
        Config.save();
        minecraft.setScreen(parent);
    }

    /** Detection radius in blocks, Config.MIN_RADIUS to Config.MAX_RADIUS. */
    private static final class RadiusSlider extends AbstractSliderButton {
        RadiusSlider(int x, int y, int width) {
            super(x, y, width, 20, Component.empty(),
                    (double) (Config.detectRadius - Config.MIN_RADIUS) / (Config.MAX_RADIUS - Config.MIN_RADIUS));
            updateMessage();
        }

        private int blocks() {
            return Config.clampRadius(Config.MIN_RADIUS + (int) Math.round(value * (Config.MAX_RADIUS - Config.MIN_RADIUS)));
        }

        @Override
        protected void updateMessage() {
            setMessage(Component.translatable("screen.cpmhotkeys.radius", blocks()));
        }

        @Override
        protected void applyValue() {
            Config.detectRadius = blocks();
        }
    }
}
