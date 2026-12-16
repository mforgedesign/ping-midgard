package dev.mforge.armorglass;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.state.PlayerRenderState;
import net.minecraft.world.entity.Entity;

public class Config {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Path FILE = Plataforma.config().resolve("armorglass.json");
	private static Config instance = new Config();

	public boolean enabled = true;
	/** Opacidade global da armadura, 0-100 %. */
	public int opacity = 35;
	/** Ajustes individuais: UUID do jogador -> opacidade 0-100 %. Quem não está aqui segue o global. */
	public Map<String, Integer> players = new HashMap<>();
	/** Abre o painel (F9) ao entrar num servidor. */
	public boolean openOnLogin = false;

	public static Config get() { return instance; }

	public static boolean active() { return instance.enabled; }

	public static Integer override(UUID id) { return instance.players.get(id.toString()); }

	public static void setOverride(UUID id, Integer value) {
		if (value == null) instance.players.remove(id.toString());
		else instance.players.put(id.toString(), Math.clamp(value, 0, 100));
	}

	public static int opacityFor(UUID id) {
		Integer o = override(id);
		return o != null ? o : instance.opacity;
	}

	/** Opacidade que vale para o jogador sendo desenhado (pelo id de entidade do render state). */
	public static int opacityFor(PlayerRenderState state) {
		var level = Minecraft.getInstance().level;
		Entity e = level == null ? null : level.getEntity(state.id);
		return e == null ? instance.opacity : opacityFor(e.getUUID());
	}

	public static void load() {
		try {
			if (Files.exists(FILE)) instance = GSON.fromJson(Files.readString(FILE), Config.class);
		} catch (Exception e) {
			ArmorGlass.LOG.warn("Config invalida, usando padrao", e);
		}
		if (instance == null) instance = new Config();
		if (instance.players == null) instance.players = new HashMap<>();
		instance.opacity = Math.clamp(instance.opacity, 0, 100);
	}

	public static void save() {
		try {
			Files.writeString(FILE, GSON.toJson(instance));
		} catch (Exception e) {
			ArmorGlass.LOG.warn("Nao deu para salvar a config", e);
		}
	}
}
