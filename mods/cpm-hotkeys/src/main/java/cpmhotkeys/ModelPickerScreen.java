package cpmhotkeys;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Picks the model of one slot from player_models; a click chooses and goes back. */
public class ModelPickerScreen extends Screen {
    private final HotkeysScreen parent;
    private final int slot;

    public ModelPickerScreen(HotkeysScreen parent, int slot) {
        super(slot < 0 ? Component.translatable("screen.cpmhotkeys.toggle.model")
                : Component.translatable("screen.cpmhotkeys.pick", slot + 1));
        this.parent = parent;
        this.slot = slot;
    }

    @Override
    protected void init() {
        ModelList list = addRenderableWidget(new ModelList(minecraft, width, height - 64, 32));
        if (slot >= 0) list.add("", Component.translatable("screen.cpmhotkeys.no_model").withStyle(ChatFormatting.GRAY));
        for (String model : CpmHotkeys.listModels()) {
            list.add(model, Component.literal(CpmHotkeys.displayName(model)));
        }
        addRenderableWidget(Button.builder(Component.translatable("gui.cancel"), b -> onClose())
                .bounds(width / 2 - 75, height - 26, 150, 20).build());
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        graphics.drawCenteredString(font, title, width / 2, 12, 0xFFFFFF);
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    private void choose(String model) {
        if (slot < 0) {
            minecraft.setScreen(new GestosScreen(this, model));
            return;
        }
        parent.setModel(slot, model);
        onClose();
    }

    private final class ModelList extends ObjectSelectionList<ModelList.Entry> {
        ModelList(Minecraft minecraft, int width, int height, int y) {
            super(minecraft, width, height, y, 18);
        }

        void add(String model, Component label) {
            Entry entry = new Entry(model, label);
            addEntry(entry);
            if (model.equals(slot < 0 ? Gestos.modelo() : Config.slots[slot])) {
                setSelected(entry);
                centerScrollOn(entry);
            }
        }

        @Override
        public int getRowWidth() {
            return 260;
        }

        final class Entry extends ObjectSelectionList.Entry<Entry> {
            private final String model;
            private final Component label;

            Entry(String model, Component label) {
                this.model = model;
                this.label = label;
            }

            @Override
            public void render(GuiGraphics graphics, int index, int top, int left, int width, int height,
                    int mouseX, int mouseY, boolean hovering, float partialTick) {
                graphics.drawString(font, font.width(label) > width - 10 ? Component.literal("…" + font.plainSubstrByWidth(label.getString(), width - 20, true)) : label, left + 4, top + (height - 8) / 2, 0xFFFFFF);
            }

            @Override
            public boolean mouseClicked(double mouseX, double mouseY, int button) {
                choose(model);
                return true;
            }

            @Override
            public Component getNarration() {
                return label;
            }
        }
    }
}
