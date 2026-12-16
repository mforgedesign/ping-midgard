package dev.mforge.armorglass;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.server.MinecraftServer;

/** Só roda com -Darmorglass.selftest: veste armadura no mundo aberto e tira prints em cada opacidade. */
final class SelfTest {
	private static int tick = -1, waiting;

	private static final boolean LIGADO = System.getProperty("armorglass.selftest") != null;

	/** Chamado a cada tick por ArmorGlass.tick; só faz algo com -Darmorglass.selftest. */
	static void tick(Minecraft mc) {
		if (LIGADO) step(mc);
	}

	private static void step(Minecraft mc) {
		if (mc.player == null || mc.getSingleplayerServer() == null) {
			if (++waiting % 100 == 0) ArmorGlass.LOG.info("selftest esperando, tela: {}", mc.screen == null ? null : mc.screen.getClass().getName());
			if (waiting > 1800) mc.stop();
			return;
		}
		tick++;
		Config c = Config.get();
		switch (tick) {
			case 20 -> server(mc,
					"time set noon", "weather clear", "gamerule doDaylightCycle false",
					"execute at @p run fill ~-4 250 ~-4 ~4 250 ~4 white_concrete",
					"execute at @p run tp @p ~ 251 ~ 180 0",
					// capacete como o do ItemsAdder: equipável sem camada de armadura, desenhado como item na cabeça
					"item replace entity @a armor.head with netherite_helmet[equippable={slot:\"head\"},item_model=\"minecraft:gold_block\"]",
					"item replace entity @a armor.chest with diamond_chestplate[enchantments={levels:{\"minecraft:protection\":1}}]",
					"item replace entity @a armor.legs with iron_leggings[trim={material:\"minecraft:gold\",pattern:\"minecraft:coast\"}]",
					"item replace entity @a armor.feet with golden_boots");
			case 40 -> {
				mc.options.hideGui = true;
				mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
				c.enabled = true; c.opacity = 100;
				Config.setOverride(mc.player.getUUID(), null); // sobra de execuções anteriores
			}
			case 60 -> shot(mc, "1_opaco_100");
			case 70 -> c.opacity = 35;
			case 90 -> shot(mc, "2_translucido_35");
			case 100 -> c.opacity = 0;
			case 120 -> shot(mc, "3_invisivel_0");
			case 130 -> { c.enabled = false; c.opacity = 35; }
			case 150 -> shot(mc, "4_desligado");
			case 160 -> { c.enabled = true; mc.player.connection.sendCommand("emotes play " + System.getProperty("armorglass.selftest")); }
			case 185 -> shot(mc, "5_emote_35");
			case 215 -> shot(mc, "6_emote_35");
			case 230 -> { mc.options.hideGui = false; OpacityScreen.openTab(0); mc.setScreen(new OpacityScreen(null)); }
			case 250 -> shot(mc, "7_painel");
			case 255 -> Config.setOverride(mc.player.getUUID(), 85);
			case 275 -> shot(mc, "8_individual_85");
			case 280 -> { if (mc.screen instanceof OpacityScreen s) s.setSearch("zzz"); }
			case 300 -> shot(mc, "9_busca_vazia");
			case 305 -> { Config.setOverride(mc.player.getUUID(), null); OpacityScreen.openTab(1); mc.setScreen(new OpacityScreen(null)); }
			case 325 -> shot(mc, "10_opcoes");
			case 330 -> { OpacityScreen.openTab(0); mc.stop(); }
			default -> { }
		}
	}

	private static void server(Minecraft mc, String... cmds) {
		MinecraftServer s = mc.getSingleplayerServer();
		s.execute(() -> {
			for (String cmd : cmds) s.getCommands().performPrefixedCommand(s.createCommandSourceStack(), cmd);
		});
	}

	private static void shot(Minecraft mc, String name) {
		Screenshot.grab(mc.gameDirectory, "armorglass_" + name + ".png", mc.getMainRenderTarget(), msg -> ArmorGlass.LOG.info("selftest {}", msg.getString()));
	}
}
