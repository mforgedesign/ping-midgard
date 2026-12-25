package miniaturacpm.mixin;

import com.mojang.blaze3d.pipeline.RenderTarget;
import miniaturacpm.cache.PaperdollCache;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Os tipos de desenho de entidade religam a "tela principal"; enquanto a miniatura e pintada, ela e a nossa textura. */
@Mixin(Minecraft.class)
public class PaperdollTelaMixin {
    @Inject(method = "method_1522()Lnet/minecraft/class_276;", at = @At("HEAD"), cancellable = true, remap = false)
    private void miniatura$tela(CallbackInfoReturnable<RenderTarget> c) {
        if (PaperdollCache.offscreen) c.setReturnValue(PaperdollCache.alvo());
    }
}
