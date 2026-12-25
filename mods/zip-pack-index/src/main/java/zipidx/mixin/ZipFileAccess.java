package zipidx.mixin;

import java.util.zip.ZipFile;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(targets = "net.minecraft.server.packs.FilePackResources$SharedZipFileAccess")
public interface ZipFileAccess {
	@Invoker("getOrCreateZipFile")
	ZipFile zipidx$zip();
}
