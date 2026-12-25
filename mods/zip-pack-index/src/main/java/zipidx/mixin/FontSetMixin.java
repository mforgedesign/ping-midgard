package zipidx.mixin;

import com.mojang.blaze3d.font.GlyphInfo;
import com.mojang.blaze3d.font.GlyphProvider;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntList;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.Set;
import net.minecraft.client.gui.font.FontOption;
import net.minecraft.client.gui.font.FontSet;
import net.minecraft.client.gui.font.glyphs.BakedGlyph;
import net.minecraft.client.gui.font.glyphs.SpecialGlyphs;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import zipidx.Glyphs;

@Mixin(FontSet.class)
public abstract class FontSetMixin {
	@Shadow @Final private Int2ObjectMap<IntList> glyphsByWidth;
	/** Providers whose widths were not sorted yet: only scrambled (§k) text needs them, so they wait for the first one. */
	@Unique private List<GlyphProvider> zipidx$pending;

	@Inject(method = "selectProviders", at = @At("HEAD"), cancellable = true)
	private void zipidx$select(List<GlyphProvider.Conditional> all, Set<FontOption> options, CallbackInfoReturnable<List<GlyphProvider>> cir) {
		zipidx$pending = null;
		List<GlyphProvider> on = new ArrayList<>();
		for (GlyphProvider.Conditional c : all) {
			if (!Glyphs.known(c.provider())) {
				return;
			}
			if (c.filter().apply(options)) {
				on.add(c.provider());
			}
		}
		List<GlyphProvider> active = Glyphs.active(on);
		zipidx$pending = active;
		cir.setReturnValue(active);
	}

	@Inject(method = "getRandomGlyph", at = @At("HEAD"))
	private void zipidx$widths(GlyphInfo glyph, CallbackInfoReturnable<BakedGlyph> cir) {
		List<GlyphProvider> active = zipidx$pending;
		if (active == null) {
			return;
		}
		zipidx$pending = null;
		List<BitSet> firsts = Glyphs.firsts(active);
		for (int p = 0; p < active.size(); p++) {
			BitSet own = firsts.get(p);
			for (int i = own.nextSetBit(0); i >= 0; i = own.nextSetBit(i + 1)) {
				GlyphInfo info = active.get(p).getGlyph(i);
				if (info != null && info != SpecialGlyphs.MISSING) {
					glyphsByWidth.computeIfAbsent(Mth.ceil(info.getAdvance(false)), w -> new IntArrayList()).add(i);
				}
			}
		}
	}
}
