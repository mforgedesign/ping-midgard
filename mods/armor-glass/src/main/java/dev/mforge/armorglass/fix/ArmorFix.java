package dev.mforge.armorglass.fix;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import dev.mforge.armorglass.Plataforma;
import net.minecraft.resources.ResourceLocation;

/** Correção de armaduras do Midgard. Lógica comum; as entradas dos loaders chamam iniciar() e recarregou(). */
public final class ArmorFix {
	/** Id do ouvinte de recarga de recursos (o mesmo nos dois loaders). */
	public static final ResourceLocation RECARGA = ResourceLocation.fromNamespaceAndPath("armorglass", "atlas_cache");
	public static final String MOD_ID = "armorglass";
	public static final Logger LOGGER = LoggerFactory.getLogger("armorglass-fix");

	/** IrisApi.getInstance().isShaderPackInUse(), resolvido uma vez; null sem Iris. */
	private static MethodHandle shaderPackInUse;

	public static void iniciar() {
		ArmorFixConfig.load();
		shaderPackInUse = findIris();

		LOGGER.info("Midgard Armor Fix: atlasMode={}, removeWornGlint={}, iris={}",
				ArmorFixConfig.atlasMode, ArmorFixConfig.removeWornGlint, shaderPackInUse != null);
	}

	/** Se o atlas de armaduras do ItemsAdder deve ser recortado em Java neste frame. */
	public static boolean atlasFixActive() {
		return switch (ArmorFixConfig.atlasMode) {
			case ALWAYS -> true;
			case OFF -> false;
			case AUTO -> true; // sem shader o RenderType da camada de vidro também não usa o core shader do pack, então o atlas sai esticado igual
		};
	}

	private static boolean isShaderPackInUse() {
		if (shaderPackInUse == null) {
			return false;
		}
		try {
			return (boolean) shaderPackInUse.invokeExact();
		} catch (Throwable t) {
			LOGGER.warn("Falha ao consultar o Iris; assumindo shader ligado", t);
			shaderPackInUse = MethodHandles.constant(boolean.class, true);
			return true;
		}
	}

	private static MethodHandle findIris() {
		if (!Plataforma.carregado("iris")) {
			return null;
		}
		try {
			Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
			MethodHandles.Lookup lookup = MethodHandles.publicLookup();
			Object instance = lookup.findStatic(api, "getInstance", MethodType.methodType(api)).invoke();
			return lookup.findVirtual(api, "isShaderPackInUse", MethodType.methodType(boolean.class))
					.bindTo(instance)
					.asType(MethodType.methodType(boolean.class));
		} catch (Throwable t) {
			LOGGER.warn("Iris presente mas a API nao foi encontrada; o recorte vai ficar sempre ligado", t);
			return MethodHandles.constant(boolean.class, true);
		}
	}

	/** Depois de cada recarga dos recursos do client. */
	public static void recarregou() {
		ShaderArmorAtlas.clearCache();
	}
}
