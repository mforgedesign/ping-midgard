package zipidx.mixin;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.io.Reader;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Punchy parses every model of every pack on each reload, twice, but only ever looks up the ones its own mapping files
 * name. Read the mappings first and parse just those.
 */
@Pseudo
@Mixin(targets = "punchy.client.model.ResourcePackGeoRegistry", remap = false)
public abstract class PunchyMixin {
	@Shadow @Final private static Map<ResourceLocation, Object> MODEL_BONES;
	@Shadow @Final private static Map<ResourceLocation, ResourceLocation> TARGET_TO_MODEL;
	@Unique private static boolean zipidx$skipped;

	@Inject(method = "loadModelBones", at = @At("HEAD"), cancellable = true, require = 0)
	private static void zipidx$skip(ResourceManager manager, CallbackInfo ci) {
		zipidx$skipped = true;
		ci.cancel();
	}

	@Inject(method = "loadMappings", at = @At("TAIL"), require = 0)
	private static void zipidx$onlyMapped(ResourceManager manager, CallbackInfo ci) {
		if (!zipidx$skipped) {
			return;
		}
		zipidx$skipped = false;
		if (TARGET_TO_MODEL.isEmpty()) {
			return;
		}
		try {
			Method parse = Class.forName("punchy.client.model.ResourcePackGeoRegistry").getDeclaredMethod("parseModelAsBones", JsonObject.class);
			parse.setAccessible(true);
			for (ResourceLocation id : new HashSet<>(TARGET_TO_MODEL.values())) {
				Resource resource = manager.getResource(id).orElse(null);
				if (resource == null) {
					continue;
				}
				try (Reader reader = new InputStreamReader(resource.open(), StandardCharsets.UTF_8)) {
					Object model = parse.invoke(null, JsonParser.parseReader(reader).getAsJsonObject());
					if (model != null) {
						MODEL_BONES.put(id, model);
					}
				} catch (Exception ignored) {
					// Punchy skips the models it cannot read, too
				}
			}
		} catch (ReflectiveOperationException ignored) {
			// another Punchy version: it goes on without these bones
		}
	}
}
