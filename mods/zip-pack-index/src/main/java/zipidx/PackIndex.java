package zipidx;

import java.util.Arrays;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Files of one open zip sorted by name, so a folder is a binary search away instead of a walk over the whole zip. */
public final class PackIndex {
	private static final Comparator<ZipEntry> BY_NAME = Comparator.comparing(ZipEntry::getName);
	private static final Map<ZipFile, PackIndex> OPEN = new WeakHashMap<>();

	private final ZipEntry[] files;
	private final String[] names;
	private final Map<String, Set<String>> folders = new ConcurrentHashMap<>();

	private PackIndex(ZipFile zip) {
		ZipEntry[] all = new ZipEntry[zip.size()];
		String[] allNames = new String[all.length];
		int files = 0;
		int names = 0;
		for (Enumeration<? extends ZipEntry> e = zip.entries(); e.hasMoreElements();) {
			ZipEntry entry = e.nextElement();
			allNames[names++] = entry.getName();
			if (!entry.isDirectory()) {
				all[files++] = entry;
			}
		}
		this.files = Arrays.copyOf(all, files);
		this.names = Arrays.copyOf(allNames, names);
		Arrays.sort(this.files, BY_NAME);
	}

	public static PackIndex of(ZipFile zip) {
		synchronized (OPEN) {
			return OPEN.computeIfAbsent(zip, PackIndex::new);
		}
	}

	/** Position of the first file whose name is not before {@code start}. */
	public int first(String start) {
		int i = Arrays.binarySearch(files, new ZipEntry(start), BY_NAME);
		return i < 0 ? -i - 1 : i;
	}

	public int size() {
		return files.length;
	}

	public ZipEntry get(int i) {
		return files[i];
	}

	/** Names directly under {@code root} (which ends with a slash), as FilePackResources.extractNamespace gives them. */
	public Set<String> folders(String root) {
		return folders.computeIfAbsent(root, r -> {
			Set<String> found = new LinkedHashSet<>();
			for (String name : names) {
				if (name.startsWith(r)) {
					int slash = name.indexOf('/', r.length());
					found.add(slash == -1 ? name.substring(r.length()) : name.substring(r.length(), slash));
				}
			}
			return found;
		});
	}
}
