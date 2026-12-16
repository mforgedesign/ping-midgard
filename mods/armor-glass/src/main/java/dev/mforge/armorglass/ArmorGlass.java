package dev.mforge.armorglass;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;

/** Lógica comum aos dois loaders; as entradas são ArmorGlassFabric e ArmorGlassNeoForge. */
public final class ArmorGlass {
	public static final Logger LOG = LoggerFactory.getLogger("armorglass");
	private static final String CATEGORY = "key.categories.armorglass";
	public static KeyMapping toggle, opacity;
	/** Abrir o painel ao logar: espera a tela ficar livre 60 ticks seguidos (CPM Hotkeys espera 20, Ping 40),
	 *  assim os paineis de cada mod aparecem um depois do outro, nunca um por cima do outro. */
	private static final int LOGIN_WAIT = 60;
	private static boolean loginPending;
	private static int freeTicks;

	/** Carrega a config e cria as teclas; quem chama registra as teclas no loader. */
	public static List<KeyMapping> iniciar() {
		Config.load();
		toggle = new KeyMapping("key.armorglass.toggle", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_F7, CATEGORY);
		opacity = new KeyMapping("key.armorglass.opacity", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_F9, CATEGORY);
		return List.of(toggle, opacity);
	}

	/** Fim de cada tick do client. */
	public static void tick(Minecraft mc) {
		while (toggle.consumeClick()) {
			Config.get().enabled = !Config.get().enabled;
			Config.save();
			announce(mc);
		}
		while (opacity.consumeClick()) mc.setScreen(new OpacityScreen(mc.screen));
		if (loginPending && mc.player != null) {
			freeTicks = mc.screen == null && mc.getOverlay() == null ? freeTicks + 1 : 0;
			if (freeTicks >= LOGIN_WAIT) {
				loginPending = false;
				mc.setScreen(new OpacityScreen(null));
			}
		}
		SelfTest.tick(mc);
	}

	/** Entrou num servidor/mundo. */
	public static void entrou() {
		loginPending = Config.get().openOnLogin;
		freeTicks = 0;
	}

	/** Saiu do servidor/mundo. */
	public static void saiu() {
		loginPending = false;
	}

	static void announce(Minecraft mc) {
		if (mc.player == null) return;
		Component state = Component.translatable(Config.active() ? "armorglass.on" : "armorglass.off");
		mc.player.displayClientMessage(Component.translatable("armorglass.toast", state, Config.get().opacity), true);
	}
}
