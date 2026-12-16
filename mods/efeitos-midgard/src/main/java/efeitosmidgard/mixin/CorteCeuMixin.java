package efeitosmidgard.mixin;

import cpmhotkeys.autoridade.*;
import efeitosmidgard.*;

import efeitosmidgard.Corte;
import net.minecraft.client.multiplayer.ClientLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** During a Corte, the sky doesn't flash for a bolt. */
@Mixin(ClientLevel.class)
public abstract class CorteCeuMixin {
    @Inject(method = "setSkyFlashTime", at = @At("HEAD"), cancellable = true)
    private void cpmhotkeys$semClarao(int t, CallbackInfo ci) {
        if (t > 0 && Corte.semRaios()) {
            ci.cancel();
        }
    }
}
