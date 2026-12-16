package zipidx.mixin;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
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

/**
 * ZipResourcePack.findResources walks every entry of the zip on each call, and a resource reload calls it once per
 * namespace per loader, so a big server pack (tens of thousands of entries, 150+ namespaces) gets walked millions of
 * times. Keep a sorted index per open zip and visit only the entries under the requested folder.
 */
@Mixin(FilePackResources.class)
public abstract class ZipResourcePackMixin {
    private static final Map<ZipFile, ZipEntry[]> INDEX = Collections.synchronizedMap(new WeakHashMap<>());
    private static final Comparator<ZipEntry> BY_NAME = Comparator.comparing(ZipEntry::getName);

    @Shadow @Final static Logger LOGGER;
    // the zip wrapper (ZipResourcePack.ZipFileWrapper) is a private class, so reach it reflectively
    private static Field wrapperField;
    private static Method openMethod;

    @Shadow protected abstract String addPrefix(String path);

    @Inject(method = "listResources", at = @At("HEAD"), cancellable = true)
    private void zipidx$findResources(PackType type, String namespace, String prefix, PackResources.ResourceOutput consumer, CallbackInfo ci) {
        ci.cancel();
        ZipFile zip = open();
        if (zip == null) {
            return;
        }
        // same paths as the vanilla method
        String namespaceDir = addPrefix(type.getDirectory() + "/" + namespace + "/");
        String start = namespaceDir + prefix + "/";
        ZipEntry[] entries = INDEX.computeIfAbsent(zip, ZipResourcePackMixin::index);
        int i = Arrays.binarySearch(entries, new ZipEntry(start), BY_NAME);
        for (i = i < 0 ? -i - 1 : i; i < entries.length; i++) {
            ZipEntry entry = entries[i];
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

    private ZipFile open() {
        try {
            if (openMethod == null) {
                Field field = FilePackResources.class.getDeclaredField("field_45038");
                field.setAccessible(true);
                Method method = field.getType().getDeclaredMethod("method_52426");
                method.setAccessible(true);
                wrapperField = field;
                openMethod = method;
            }
            return (ZipFile) openMethod.invoke(wrapperField.get(this));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Zip Pack Index: cannot open zip of " + this, e);
        }
    }

    private static ZipEntry[] index(ZipFile zip) {
        List<ZipEntry> files = new ArrayList<>();
        for (ZipEntry entry : Collections.list(zip.entries())) {
            if (!entry.isDirectory()) {
                files.add(entry);
            }
        }
        ZipEntry[] sorted = files.toArray(new ZipEntry[0]);
        Arrays.sort(sorted, BY_NAME);
        return sorted;
    }
}
