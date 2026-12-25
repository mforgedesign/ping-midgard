package zipidx.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** JourneyMap unpacks its theme icons again on every launch, reading its whole jar once per theme. Once per version is enough. */
@Pseudo
@Mixin(targets = "journeymap.client.io.ThemeLoader", remap = false)
public abstract class JourneyMapMixin {
	@WrapOperation(method = "initialize", require = 0, at = @At(value = "INVOKE", remap = false,
		target = "Ljourneymap/client/io/FileHandler;copyResources(Ljava/io/File;Lnet/minecraft/class_2960;Ljava/lang/String;Z)Z"))
	private static boolean zipidx$once(File dir, ResourceLocation from, String name, boolean overwrite, Operation<Boolean> copy) {
		String version = FabricLoader.getInstance().getModContainer("journeymap").map(m -> m.getMetadata().getVersion().getFriendlyString()).orElse("");
		Path mark = dir.toPath().resolve(name).resolve(".zipidx-" + version.replaceAll("[^A-Za-z0-9._-]", "_"));
		if (Files.exists(mark)) {
			return true;
		}
		boolean done = copy.call(dir, from, name, overwrite);
		if (done) {
			try {
				Files.createFile(mark);
			} catch (IOException ignored) {
				// copied again next time
			}
		}
		return done;
	}
}
