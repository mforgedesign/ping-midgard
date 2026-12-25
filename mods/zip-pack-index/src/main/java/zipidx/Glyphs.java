package zipidx;

import com.mojang.blaze3d.font.GlyphProvider;
import com.mojang.blaze3d.font.SpaceProvider;
import com.mojang.blaze3d.font.TrueTypeGlyphProvider;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.IntConsumer;
import net.minecraft.client.gui.font.AllMissingGlyphProvider;
import net.minecraft.client.gui.font.providers.BitmapProvider;
import net.minecraft.client.gui.font.providers.UnihexProvider;

/**
 * Vanilla asks every provider for every character, once per font. A server pack can have 150+ fonts that all include
 * the 60,000+ characters of the default one. Here each provider's characters are read once, as a bit set, and shared.
 */
public final class Glyphs {
	private static final Map<GlyphProvider, BitSet> SUPPORTED = Collections.synchronizedMap(new WeakHashMap<>());

	private Glyphs() {
	}

	/** Only the game's own providers are known to have a glyph for exactly the characters they list. */
	public static boolean known(GlyphProvider p) {
		Class<?> c = p.getClass();
		return c == BitmapProvider.class || c == SpaceProvider.class || c == UnihexProvider.class
			|| c == TrueTypeGlyphProvider.class || c == AllMissingGlyphProvider.class;
	}

	public static BitSet supported(GlyphProvider p) {
		BitSet bits = SUPPORTED.get(p);
		if (bits == null) {
			BitSet read = new BitSet();
			p.getSupportedGlyphs().forEach((IntConsumer) read::set);
			SUPPORTED.put(p, bits = read);
		}
		return bits;
	}

	/** The characters each provider is the first to have, in order; empty for one that is fully covered by earlier ones. */
	public static List<BitSet> firsts(List<GlyphProvider> providers) {
		BitSet seen = new BitSet();
		List<BitSet> out = new ArrayList<>(providers.size());
		for (GlyphProvider p : providers) {
			BitSet own = (BitSet) supported(p).clone();
			own.andNot(seen);
			seen.or(own);
			out.add(own);
		}
		return out;
	}

	/** Same list vanilla builds: drops the providers that never supply a character. */
	public static List<GlyphProvider> active(List<GlyphProvider> providers) {
		Set<GlyphProvider> used = Collections.newSetFromMap(new IdentityHashMap<>());
		List<BitSet> firsts = firsts(providers);
		for (int i = 0; i < providers.size(); i++) {
			if (!firsts.get(i).isEmpty()) {
				used.add(providers.get(i));
			}
		}
		return providers.stream().filter(used::contains).toList();
	}
}
