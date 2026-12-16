package dev.mforge.armorglass.fix;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Properties;

import dev.mforge.armorglass.Plataforma;

/** config/midgard-armorfix.properties: lido ao abrir o jogo, regravado quando muda no painel (F9). */
public final class ArmorFixConfig {
	public enum AtlasMode {
		/** Recorta sempre (com ou sem shaderpack): sem shader o core shader do pack também erra com a armadura translúcida. */
		AUTO,
		/** Recorta sempre. */
		ALWAYS,
		/** Nunca recorta. */
		OFF
	}

	public static AtlasMode atlasMode = AtlasMode.AUTO;
	/** Tira o brilho de encantamento de tudo que está vestido: armaduras e o item na cabeça (chapéus, capacetes). */
	public static boolean removeWornGlint = true;

	private static final String FILE = "midgard-armorfix.properties";

	private ArmorFixConfig() {
	}

	public static void load() {
		Path path = Plataforma.config().resolve(FILE);
		Properties props = new Properties();
		if (Files.exists(path)) {
			try (Reader reader = Files.newBufferedReader(path)) {
				props.load(reader);
			} catch (IOException e) {
				ArmorFix.LOGGER.warn("Nao consegui ler {}, usando o padrao", path, e);
			}
		}

		try {
			atlasMode = AtlasMode.valueOf(props.getProperty("atlasMode", "auto").trim().toUpperCase(Locale.ROOT));
		} catch (IllegalArgumentException e) {
			atlasMode = AtlasMode.AUTO;
		}
		removeWornGlint = Boolean.parseBoolean(props.getProperty("removeWornGlint", "true").trim());

		save(path);
	}

	public static void save() {
		save(Plataforma.config().resolve(FILE));
	}

	private static void save(Path path) {
		Properties props = new Properties();
		props.setProperty("atlasMode", atlasMode.name().toLowerCase(Locale.ROOT));
		props.setProperty("removeWornGlint", Boolean.toString(removeWornGlint));
		try (Writer writer = Files.newBufferedWriter(path)) {
			props.store(writer, """
					Midgard Armor Fix
					atlasMode: auto = corrige as armaduras do ItemsAdder com ou sem shader (recomendado);
					           always = sempre; off = nunca
					removeWornGlint: true = sem brilho de encantamento em armaduras e chapeus vestidos""");
		} catch (IOException e) {
			ArmorFix.LOGGER.warn("Nao consegui salvar {}", path, e);
		}
	}
}
