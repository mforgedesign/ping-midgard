package efeitosmidgard.mixin;

import cpmhotkeys.autoridade.*;
import efeitosmidgard.*;

import efeitosmidgard.Corte;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** During a Corte, no thunder or bolt impact is heard. */
@Mixin(SoundManager.class)
public abstract class CorteSomMixin {
    @Inject(method = "play(Lnet/minecraft/client/resources/sounds/SoundInstance;)V", at = @At("HEAD"), cancellable = true)
    private void cpmhotkeys$semTrovao(SoundInstance s, CallbackInfo ci) {
        if (s != null && Corte.semRaios() && s.getLocation().getPath().contains("lightning_bolt")) {
            ci.cancel();
        }
    }
}
