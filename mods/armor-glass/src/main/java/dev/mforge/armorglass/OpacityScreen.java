package dev.mforge.armorglass;

import com.mojang.blaze3d.platform.InputConstants;
import dev.mforge.armorglass.fix.ArmorFixConfig;
import dev.mforge.armorglass.fix.ArmorFixConfig.AtlasMode;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.ChatFormatting;
import org.lwjgl.glfw.GLFW;

/**
 * Painel do F9, em duas abas:
 * Transparência (liga/desliga, opacidade global, jogadores online com ajuste individual) e
 * Opções (correção de armaduras do Midgard e atalhos).
 * Sem fundo escuro na tela toda, para ver a armadura mudando ao vivo (melhor em F5).
 */
public class OpacityScreen extends Screen {
	private static final int HINT = 0xFFB8B8B8, OWN = 0xFFFFC94A, WHITE = 0xFFFFFFFF, ROW_H = 26;
	private static int lastTab;
	private int tab = lastTab;
	private final Screen parent;
	private int panelW, left, listTop, listBottom;
	private String searchText = "";
	private EditBox search;
	private PlayerList list;
	private int lastCount = -1;
	private KeyMapping listening;

	public OpacityScreen(Screen parent) {
		super(Component.translatable("armorglass.screen.title"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		panelW = Math.min(340, width - 16);
		left = (width - panelW) / 2;
		int tabW = (panelW - 4) / 2;
		addRenderableWidget(Button.builder(Component.translatable("armorglass.tab.glass"), b -> setTab(0))
				.bounds(left, 4, tabW, 18).build());
		addRenderableWidget(Button.builder(Component.translatable("armorglass.tab.options"), b -> setTab(1))
				.bounds(left + panelW - tabW, 4, tabW, 18).build());
		if (tab == 0) initGlass();
		else initOptions();
		addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> onClose())
				.bounds(width / 2 - 75, height - 26, 150, 20).build());
	}

	private void setTab(int t) {
		tab = lastTab = t;
		listening = null;
		rebuildWidgets();
	}

	private void initGlass() {
		addRenderableWidget(Button.builder(enabledLabel(), b -> {
			Config.get().enabled = !Config.get().enabled;
			b.setMessage(enabledLabel());
		}).bounds(left, 27, panelW, 20).build());

		addRenderableWidget(new PercentSlider(left, 61, panelW, "armorglass.opacity",
				() -> Config.get().opacity, v -> Config.get().opacity = v));

		search = new EditBox(font, left + 1, 109, panelW - 2, 16, Component.translatable("armorglass.search"));
		search.setHint(Component.translatable("armorglass.search"));
		search.setValue(searchText);
		search.setResponder(s -> { searchText = s; refresh(); });
		addRenderableWidget(search);

		listTop = 129;
		listBottom = height - 50;
		list = new PlayerList(minecraft, width, Math.max(ROW_H, listBottom - listTop), listTop);
		addRenderableWidget(list);
		refresh();
	}

	private void initOptions() {
		list = null;
		addRenderableWidget(Button.builder(atlasLabel(), b -> {
			AtlasMode[] modes = AtlasMode.values();
			ArmorFixConfig.atlasMode = modes[(ArmorFixConfig.atlasMode.ordinal() + 1) % modes.length];
			ArmorFixConfig.save();
			b.setMessage(atlasLabel());
		}).bounds(left, 40, panelW, 20).build());
		addRenderableWidget(Button.builder(glintLabel(), b -> {
			ArmorFixConfig.removeWornGlint = !ArmorFixConfig.removeWornGlint;
			ArmorFixConfig.save();
			b.setMessage(glintLabel());
		}).bounds(left, 76, panelW, 20).build());

		keyRow(ArmorGlass.toggle, 128);
		keyRow(ArmorGlass.opacity, 152);
		addRenderableWidget(net.minecraft.client.gui.components.Checkbox.builder(Component.translatable("armorglass.open_on_login"), font)
				.pos(left, 204).selected(Config.get().openOnLogin).onValueChange((c, on) -> {
					Config.get().openOnLogin = on;
					Config.save();
				}).build());
	}

	/** Botão que mostra a tecla atual (clique e aperte outra) + botão de voltar ao padrão. */
	private void keyRow(KeyMapping key, int y) {
		addRenderableWidget(new Button(left + panelW - 170, y, 110, 20, Component.empty(), b -> listening = key, s -> Component.empty()) {
			@Override
			public void renderWidget(GuiGraphics g, int mouseX, int mouseY, float delta) {
				setMessage(keyLabel(key));
				super.renderWidget(g, mouseX, mouseY, delta);
			}
		});
		addRenderableWidget(Button.builder(Component.translatable("armorglass.key.reset"), b -> {
			listening = null;
			bind(key, key.getDefaultKey());
		}).bounds(left + panelW - 56, y, 56, 20).tooltip(Tooltip.create(Component.translatable("armorglass.tip.reset"))).build());
	}

	private Component keyLabel(KeyMapping key) {
		if (key == listening)
			return Component.literal("> ").append(key.getTranslatedKeyMessage().copy().withStyle(ChatFormatting.YELLOW)).append(" <");
		MutableComponent label = key.getTranslatedKeyMessage().copy();
		return conflict(key) ? label.withStyle(ChatFormatting.RED) : label;
	}

	private boolean conflict(KeyMapping key) {
		if (key.isUnbound()) return false;
		for (KeyMapping other : minecraft.options.keyMappings)
			if (other != key && other.same(key)) return true;
		return false;
	}

	private void bind(KeyMapping key, InputConstants.Key value) {
		key.setKey(value);
		KeyMapping.resetMapping();
		minecraft.options.save();
	}

	@Override
	public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
		if (listening != null) {
			if (keyCode != GLFW.GLFW_KEY_ESCAPE) bind(listening, InputConstants.getKey(keyCode, scanCode));
			listening = null;
			return true;
		}
		return super.keyPressed(keyCode, scanCode, modifiers);
	}

	private static Component enabledLabel() {
		return Component.translatable("armorglass.enabled",
				Component.translatable(Config.active() ? "armorglass.on" : "armorglass.off"));
	}

	private static Component atlasLabel() {
		return Component.translatable("armorglass.fix.atlas",
				Component.translatable("armorglass.fix.atlas." + ArmorFixConfig.atlasMode.name().toLowerCase(Locale.ROOT)));
	}

	private static Component glintLabel() {
		return Component.translatable("armorglass.fix.glint",
				Component.translatable(ArmorFixConfig.removeWornGlint ? "armorglass.fix.glint.hidden" : "armorglass.fix.glint.shown"));
	}

	/** Remonta a lista: você primeiro, depois os outros em ordem alfabética, filtrados pela busca. */
	private void refresh() {
		if (list == null || minecraft.getConnection() == null) return;
		String q = searchText.trim().toLowerCase(Locale.ROOT);
		UUID self = minecraft.player == null ? null : minecraft.player.getUUID();
		List<PlayerInfo> online = new ArrayList<>(minecraft.getConnection().getOnlinePlayers());
		lastCount = online.size();
		online.sort(Comparator.<PlayerInfo, Boolean>comparing(p -> !p.getProfile().getId().equals(self))
				.thenComparing(p -> p.getProfile().getName().toLowerCase(Locale.ROOT)));
		List<Row> rows = new ArrayList<>();
		for (PlayerInfo p : online)
			if (p.getProfile().getName().toLowerCase(Locale.ROOT).contains(q))
				rows.add(new Row(p, p.getProfile().getId().equals(self)));
		list.replaceEntries(rows);
		list.setScrollAmount(0);
	}

	@Override
	public void tick() {
		if (list != null && minecraft.getConnection() != null && minecraft.getConnection().getOnlinePlayers().size() != lastCount) refresh();
	}

	/** Só painéis semitransparentes atrás dos controles; o mundo continua visível. */
	@Override
	public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float delta) {
		if (tab == 0) {
			g.fill(left - 6, 0, left + panelW + 6, listTop - 2, 0xA0000000);
			g.fill(left - 6, listBottom + 2, left + panelW + 6, height, 0xA0000000);
		} else {
			g.fill(left - 6, 0, left + panelW + 6, height, 0xA0000000);
		}
	}

	@Override
	public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
		super.render(g, mouseX, mouseY, delta);
		int tabW = (panelW - 4) / 2;
		g.fill(tab == 0 ? left : left + panelW - tabW, 22, tab == 0 ? left + tabW : left + panelW, 24, OWN);

		if (tab == 0) {
			Component f7 = ArmorGlass.toggle.getTranslatedKeyMessage();
			g.drawString(font, Config.active() ? Component.translatable("armorglass.hint.toggle", f7) : Component.translatable("armorglass.hint.off"), left + 2, 50, HINT);
			g.drawString(font, Component.translatable("armorglass.hint.global"), left + 2, 84, HINT);
			g.drawString(font, Component.translatable("armorglass.players"), left + 2, 98, WHITE);
			if (list.children().isEmpty())
				g.drawCenteredString(font, Component.translatable("armorglass.empty"), width / 2, listTop + 10, HINT);
			g.drawCenteredString(font, Component.translatable("armorglass.hint.list"), width / 2, listBottom + 8, HINT);
		} else {
			g.drawString(font, Component.translatable("armorglass.fix.title"), left + 2, 29, WHITE);
			g.drawString(font, Component.translatable("armorglass.fix.atlas.hint." + ArmorFixConfig.atlasMode.name().toLowerCase(Locale.ROOT)), left + 2, 63, HINT);
			g.drawString(font, Component.translatable("armorglass.fix.glint.hint"), left + 2, 99, HINT);
			g.drawString(font, Component.translatable("armorglass.keys"), left + 2, 116, WHITE);
			g.drawString(font, Component.translatable(ArmorGlass.toggle.getName()), left + 2, 134, WHITE);
			g.drawString(font, Component.translatable(ArmorGlass.opacity.getName()), left + 2, 158, WHITE);
			boolean clash = conflict(ArmorGlass.toggle) || conflict(ArmorGlass.opacity);
			g.drawString(font, Component.translatable(listening != null ? "armorglass.keys.listening" : "armorglass.keys.hint"), left + 2, 177, listening != null ? OWN : HINT);
			if (clash) g.drawString(font, Component.translatable("armorglass.keys.conflict"), left + 2, 189, 0xFFFF6060);
		}
	}

	@Override
	public boolean isPauseScreen() { return false; }

	@Override
	public void onClose() {
		Config.save();
		minecraft.setScreen(parent);
	}

	void setSearch(String text) { if (search != null) search.setValue(text); }

	static void openTab(int t) { lastTab = t; }

	/** Slider 0-100 % ligado a um valor; {@link #sync()} relê o valor (ex.: quando o global muda). */
	private static class PercentSlider extends AbstractSliderButton {
		private final String key;
		private final IntSupplier get;
		private final IntConsumer set;

		PercentSlider(int x, int y, int w, String key, IntSupplier get, IntConsumer set) {
			super(x, y, w, 20, Component.empty(), get.getAsInt() / 100.0);
			this.key = key;
			this.get = get;
			this.set = set;
			updateMessage();
		}

		void sync() {
			value = get.getAsInt() / 100.0;
			updateMessage();
		}

		@Override
		protected void updateMessage() {
			setMessage(Component.translatable(key, (int) Math.round(value * 100)));
		}

		@Override
		protected void applyValue() {
			set.accept((int) Math.round(value * 100));
		}
	}

	private class PlayerList extends ContainerObjectSelectionList<Row> {
		PlayerList(Minecraft mc, int w, int h, int y) {
			super(mc, w, h, y, ROW_H);
		}

		@Override
		public int getRowWidth() { return panelW; }

		@Override
		public void replaceEntries(Collection<Row> rows) { super.replaceEntries(rows); }
	}

	private class Row extends ContainerObjectSelectionList.Entry<Row> {
		private final PlayerInfo info;
		private final UUID id;
		private final boolean self;
		private final PercentSlider slider;
		private final Button sync;

		Row(PlayerInfo info, boolean self) {
			this.info = info;
			this.id = info.getProfile().getId();
			this.self = self;
			slider = new PercentSlider(0, 0, 100, "armorglass.pct", () -> Config.opacityFor(id), v -> Config.setOverride(id, v));
			slider.setTooltip(Tooltip.create(Component.translatable("armorglass.tip.slider")));
			sync = Button.builder(Component.translatable("armorglass.sync"), b -> {
				Config.setOverride(id, null);
				slider.sync();
			}).size(70, 20).tooltip(Tooltip.create(Component.translatable("armorglass.tip.sync"))).build();
		}

		@Override
		public void render(GuiGraphics g, int index, int top, int x, int w, int h, int mouseX, int mouseY, boolean hovered, float delta) {
			boolean own = Config.override(id) != null;
			slider.sync(); // segue o global ao vivo (ou o valor próprio, se mudou por fora)
			sync.active = own;

			if (own) {
				g.fill(x, top, x + w, top + h, 0x50FFC94A);
				g.fill(x, top, x + 2, top + h, OWN);
			} else if (hovered) {
				g.fill(x, top, x + w, top + h, 0x30FFFFFF);
			}
			PlayerFaceRenderer.draw(g, info.getSkin(), x + 5, top + (h - 16) / 2, 16);

			int sliderX = x + w - 70 - 4 - slider.getWidth() - 4;
			int nameW = sliderX - (x + 26) - 4;
			String name = info.getProfile().getName();
			Component label = self ? Component.translatable("armorglass.you", name) : Component.literal(name);
			g.drawString(font, font.plainSubstrByWidth(label.getString(), nameW), x + 26, top + 3, WHITE);
			g.drawString(font, Component.translatable(own ? "armorglass.state.own" : "armorglass.state.global"),
					x + 26, top + 13, own ? OWN : HINT);

			int wy = top + (h - 20) / 2;
			slider.setPosition(sliderX, wy);
			slider.render(g, mouseX, mouseY, delta);
			sync.setPosition(x + w - 70 - 2, wy);
			sync.render(g, mouseX, mouseY, delta);
		}

		@Override
		public List<? extends GuiEventListener> children() { return List.of(slider, sync); }

		@Override
		public List<? extends NarratableEntry> narratables() { return List.of(slider, sync); }
	}
}
