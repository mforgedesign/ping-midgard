package dev.mforge.armorglass.fix;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.mojang.blaze3d.platform.NativeImage;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;

/**
 * Atlas de armaduras de couro do ItemsAdder ("armors_rendering" por core shader).
 *
 * <p>O pack junta várias armaduras numa textura só, lado a lado, em fatias de 64x32 (V1 = 16 no shader).
 * O core shader {@code rendertype_armor_cutout_no_cull} escolhe a fatia comparando a cor de tingimento do couro
 * com o pixel (64*i, 0) de cada fatia. Shaders do Iris substituem esse core shader, e o modelo recebe o atlas
 * inteiro esticado (as "linhas finas picotadas"). Aqui a mesma escolha é feita em Java, e a fatia vira uma
 * textura 64x32 comum.
 *
 * <p>Layout lido pelo shader, por fatia i >= 1 (a fatia 0 é o couro tingível normal):
 * <ul>
 * <li>(64i, 0): cor de couro que seleciona a fatia;</li>
 * <li>(64i+1, 0): animação — R = quadros, G = velocidade, B = interpolar (rgb multiplicado por a*255);</li>
 * <li>(64i+2, 0): propriedades — G = 1 tinge com a cor do couro, G = 0 não tinge; R = 1 usa a fatia i+1 como
 * máscara de brilho, R &gt; 1 a fatia inteira brilha.</li>
 * </ul>
 * O marcador que liga tudo isso é o pixel (0, 1) branco opaco.
 */
public final class ShaderArmorAtlas {
	private static final int SLOT_W = 64;
	private static final int FRAME_H = 32;
	/** Constante V2 do shader: velocidade base da animação. */
	private static final float ANIM_SPEED = 50.0F;
	private static final int WHITE = 0xFFFFFFFF;

	/** Como desenhar uma camada: textura recortada, máscara de brilho opcional, cor e luz. */
	public record Slice(ResourceLocation texture, ResourceLocation glow, boolean tinted, boolean fullBright) {
		public int color(int dyeColor) {
			return tinted ? dyeColor : WHITE;
		}
	}

	private static final Map<ResourceLocation, Optional<ShaderArmorAtlas>> CACHE = new HashMap<>();
	private static final List<ResourceLocation> REGISTERED = new ArrayList<>();

	private final String idPrefix;
	private final NativeImage image;
	private final int slots;
	private final int frames;
	private final int[] keyColor;
	private final boolean[] animated;
	private final float[] animFrames;
	private final float[] animSpeed;
	private final float[] propR;
	private final float[] propG;
	/** Fatia já montada por (fatia, quadro). */
	private final Map<Integer, Slice> slices = new HashMap<>();

	private ShaderArmorAtlas(ResourceLocation source, NativeImage image) {
		this.idPrefix = "atlas/" + source.getNamespace() + "/" + source.getPath().replace(".png", "");
		this.image = image;
		this.slots = image.getWidth() / SLOT_W;
		this.frames = image.getHeight() / FRAME_H;
		this.keyColor = new int[slots];
		this.animated = new boolean[slots];
		this.animFrames = new float[slots];
		this.animSpeed = new float[slots];
		this.propR = new float[slots];
		this.propG = new float[slots];
		for (int i = 1; i < slots; i++) {
			keyColor[i] = image.getPixel(SLOT_W * i, 0);
			int anim = image.getPixel(SLOT_W * i + 1, 0);
			int props = image.getPixel(SLOT_W * i + 2, 0);
			animated[i] = anim != 0;
			animFrames[i] = scaled(anim, 16);
			animSpeed[i] = scaled(anim, 8);
			propR[i] = scaled(props, 16);
			propG[i] = scaled(props, 8);
		}
	}

	/** Canal do pixel depois do {@code rgb *= a * 255} do shader. */
	private static float scaled(int argb, int shift) {
		int channel = (argb >>> shift) & 0xFF;
		int alpha = argb >>> 24;
		return channel / 255.0F * alpha;
	}

	/**
	 * Fatia a usar para esta camada de armadura, ou {@code null} se a textura não é um atlas do ItemsAdder
	 * (aí a renderização segue normal).
	 */
	public static Slice resolve(ResourceLocation texture, int dyeColor) {
		ShaderArmorAtlas atlas = CACHE.computeIfAbsent(texture, ShaderArmorAtlas::load).orElse(null);
		return atlas == null ? null : atlas.slice(dyeColor);
	}

	private Slice slice(int dyeColor) {
		int slot = 0;
		for (int i = 1; i < slots; i++) {
			if (keyColor[i] == dyeColor) {
				slot = i;
				break;
			}
		}

		int frame = 0;
		if (slot > 0 && animated[slot] && animFrames[slot] > 0) {
			Minecraft mc = Minecraft.getInstance();
			long ticks = mc.level == null ? 0 : mc.level.getGameTime();
			float gameTime = (ticks % 24000L) / 24000.0F;
			frame = (int) Math.floor((gameTime * ANIM_SPEED * animSpeed[slot]) % animFrames[slot]);
			frame = Math.max(0, Math.min(frame, frames - 1));
		}

		int key = slot * 4096 + frame;
		Slice slice = slices.get(key);
		if (slice == null) {
			slice = build(slot, frame);
			slices.put(key, slice);
		}
		return slice;
	}

	private Slice build(int slot, int frame) {
		if (slot == 0) {
			return new Slice(upload(slot, frame, -1), null, true, false);
		}
		float r = propR[slot];
		float g = propG[slot];
		boolean known = g == 1.0F || g == 0.0F;
		boolean tinted = g == 1.0F;
		boolean fullBright = known && r > 1.0F;
		ResourceLocation glow = null;
		if (known && r == 1.0F && slot + 1 < slots) {
			glow = upload(slot, frame, slot + 1);
		}
		return new Slice(upload(slot, frame, -1), glow, tinted, fullBright);
	}

	/** Recorta a fatia (e, se {@code maskSlot >= 0}, só os pixels marcados na máscara) e registra a textura. */
	private ResourceLocation upload(int slot, int frame, int maskSlot) {
		String suffix = maskSlot >= 0 ? "_glow" : "";
		ResourceLocation id = ResourceLocation.fromNamespaceAndPath(ArmorFix.MOD_ID,
				idPrefix + "/s" + slot + "_f" + frame + suffix);
		NativeImage out = new NativeImage(SLOT_W, FRAME_H, true);
		int x0 = SLOT_W * slot;
		int y0 = FRAME_H * frame;
		for (int y = 0; y < FRAME_H; y++) {
			for (int x = 0; x < SLOT_W; x++) {
				int pixel = image.getPixel(x0 + x, y0 + y);
				if (maskSlot >= 0) {
					int maskAlpha = image.getPixel(SLOT_W * maskSlot + x, y0 + y) >>> 24;
					pixel = maskAlpha == 0 ? 0 : multiply(pixel, maskAlpha);
				}
				out.setPixel(x, y, pixel);
			}
		}
		// Sem Iris o core shader do pack roda sobre a fatia: apaga o marcador (0,1) (área não usada da textura de armadura)
		// para ele não tratá-la como atlas de novo.
		out.setPixel(0, 1, 0);
		Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(out));
		REGISTERED.add(id);
		return id;
	}

	/** O shader multiplica os quatro canais pela opacidade da máscara. */
	private static int multiply(int argb, int factor) {
		int a = (argb >>> 24) * factor / 255;
		int r = ((argb >>> 16) & 0xFF) * factor / 255;
		int g = ((argb >>> 8) & 0xFF) * factor / 255;
		int b = (argb & 0xFF) * factor / 255;
		return a << 24 | r << 16 | g << 8 | b;
	}

	private static Optional<ShaderArmorAtlas> load(ResourceLocation texture) {
		Optional<Resource> resource = Minecraft.getInstance().getResourceManager().getResource(texture);
		if (resource.isEmpty()) {
			return Optional.empty();
		}
		NativeImage image;
		try (InputStream in = resource.get().open()) {
			image = NativeImage.read(in);
		} catch (IOException e) {
			ArmorFix.LOGGER.warn("Nao consegui ler a textura de armadura {}", texture, e);
			return Optional.empty();
		}

		if (!isAtlas(image)) {
			image.close();
			return Optional.empty();
		}
		ShaderArmorAtlas atlas = new ShaderArmorAtlas(texture, image);
		ArmorFix.LOGGER.info("Atlas de armaduras do ItemsAdder: {} ({} fatias, {} quadros)", texture, atlas.slots, atlas.frames);
		return Optional.of(atlas);
	}

	static boolean isAtlas(NativeImage image) {
		int w = image.getWidth();
		int h = image.getHeight();
		return w >= SLOT_W * 2 && w % SLOT_W == 0 && h >= FRAME_H && h % FRAME_H == 0
				&& image.getPixel(0, 1) == WHITE;
	}

	/** Chamado a cada recarga de resource pack (inclusive quando o servidor manda o pack dele). */
	static void clearCache() {
		for (Optional<ShaderArmorAtlas> atlas : CACHE.values()) {
			atlas.ifPresent(a -> a.image.close());
		}
		CACHE.clear();
		for (ResourceLocation id : REGISTERED) {
			Minecraft.getInstance().getTextureManager().release(id);
		}
		REGISTERED.clear();
	}
}
