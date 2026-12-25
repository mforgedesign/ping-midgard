package zipidx.mixin;

import com.mojang.blaze3d.font.GlyphProvider;
import com.mojang.blaze3d.font.TrueTypeGlyphProvider;
import java.util.List;
import net.minecraft.client.gui.font.FontManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import zipidx.Glyphs;

/** This step only warms the glyphs up and throws the answers away, and only TrueType glyphs have something to warm. */
@Mixin(FontManager.class)
public abstract class FontManagerMixin {
	@Inject(method = "finalizeProviderLoading", at = @At("HEAD"), cancellable = true)
	private void zipidx$warm(List<GlyphProvider.Conditional> list, GlyphProvider.Conditional fallback, CallbackInfo ci) {
		for (GlyphProvider.Conditional c : list) {
			if (!Glyphs.known(c.provider())) {
				return;
			}
		}
		ci.cancel();
		list.add(0, fallback);
		for (GlyphProvider.Conditional c : list) {
			GlyphProvider p = c.provider();
			var characters = Glyphs.supported(p);
			if (p instanceof TrueTypeGlyphProvider) {
				characters.stream().filter(i -> i != 32).forEach(p::getGlyph);
			}
		}
	}
}
