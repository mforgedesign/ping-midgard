package zipidx.mixin;

import java.util.HashSet;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.FilePackResources;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.IoSupplier;
import org.slf4j.Logger;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import zipidx.PackIndex;

/**
 * Vanilla walks every entry of the zip on each call, and a resource reload calls it once per namespace per loader, so a
 * big server pack (40,000 entries, 200 namespaces) gets walked millions of times. Visit only the requested folder.
 */
@Mixin(FilePackResources.class)
public abstract class ZipResourcePackMixin {
	@Shadow @Final static Logger LOGGER;
	@Shadow @Final private FilePackResources.SharedZipFileAccess zipFileAccess;

	@Shadow protected abstract String addPrefix(String path);

	@Inject(method = "listResources", at = @At("HEAD"), cancellable = true)
	private void zipidx$listResources(PackType type, String namespace, String prefix, PackResources.ResourceOutput consumer, CallbackInfo ci) {
		ci.cancel();
		ZipFile zip = ((ZipFileAccess) (Object) zipFileAccess).zipidx$zip();
		if (zip == null) {
			return;
		}
		String namespaceDir = addPrefix(type.getDirectory() + "/" + namespace + "/");
		String start = namespaceDir + prefix + "/";
		PackIndex index = PackIndex.of(zip);
		for (int i = index.first(start); i < index.size(); i++) {
			ZipEntry entry = index.get(i);
			String name = entry.getName();
			if (!name.startsWith(start)) {
				break;
			}
			String path = name.substring(namespaceDir.length());
			ResourceLocation id = ResourceLocation.tryBuild(namespace, path);
			if (id != null) {
				consumer.accept(id, IoSupplier.create(zip, entry));
			} else {
				LOGGER.warn("Invalid path in datapack: {}:{}, ignoring", namespace, path);
			}
		}
	}

	@Inject(method = "getNamespaces", at = @At("HEAD"), cancellable = true)
	private void zipidx$getNamespaces(PackType type, CallbackInfoReturnable<Set<String>> cir) {
		ZipFile zip = ((ZipFileAccess) (Object) zipFileAccess).zipidx$zip();
		if (zip == null) {
			cir.setReturnValue(Set.of());
			return;
		}
		Set<String> valid = new HashSet<>();
		for (String name : PackIndex.of(zip).folders(addPrefix(type.getDirectory() + "/"))) {
			if (name.isEmpty()) {
				continue;
			}
			if (ResourceLocation.isValidNamespace(name)) {
				valid.add(name);
			} else {
				LOGGER.warn("Non [a-z0-9_.-] character in namespace {} in pack {}, ignoring", name, zip.getName());
			}
		}
		cir.setReturnValue(valid);
	}
}
