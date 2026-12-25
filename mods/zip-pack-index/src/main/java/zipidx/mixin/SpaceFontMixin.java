package zipidx.mixin;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.UnboundedMapCodec;
import java.util.Map;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import zipidx.FastMapCodec;

@Mixin(targets = "com.mojang.blaze3d.font.SpaceProvider$Definition")
public abstract class SpaceFontMixin {
	@Redirect(method = "method_51733", remap = false, require = 0,
		at = @At(value = "INVOKE", target = "Lcom/mojang/serialization/codecs/UnboundedMapCodec;fieldOf(Ljava/lang/String;)Lcom/mojang/serialization/MapCodec;"))
	private static MapCodec<Map<Integer, Float>> zipidx$fast(UnboundedMapCodec<Integer, Float> codec, String name) {
		return new FastMapCodec<>(codec).fieldOf(name);
	}
}
