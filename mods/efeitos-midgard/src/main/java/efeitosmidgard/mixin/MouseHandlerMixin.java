package efeitosmidgard.mixin;

import cpmhotkeys.autoridade.*;
import efeitosmidgard.*;

import cpmhotkeys.autoridade.Efeito;
import efeitosmidgard.Orbita;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The player doesn't follow the mouse under the Autoridade do Mar; in third person the mouse orbits the camera instead
 * (see Orbita), otherwise movement is thrown away, not saved up.
 */
@Mixin(MouseHandler.class)
public abstract class MouseHandlerMixin {
    @Shadow @Final private Minecraft minecraft;
    @Shadow private double accumulatedDX;
    @Shadow private double accumulatedDY;

    @Inject(method = "turnPlayer", at = @At("HEAD"), cancellable = true)
    private void cpmhotkeys$noTurn(double time, CallbackInfo ci) {
        if (efeitosmidgard.Corte.travado()) {
            accumulatedDX = 0;
            accumulatedDY = 0;
            ci.cancel();
            return;
        }
        if (Efeito.ativo()) {
            if (Orbita.livre(minecraft) && minecraft.isWindowActive() && minecraft.screen == null) {
                // the vanilla mouse curve, without smoothing
                double s = minecraft.options.sensitivity().get() * 0.6 + 0.2, e = s * s * s * 8.0;
                Orbita.girar(accumulatedDX * e, accumulatedDY * e * (minecraft.options.invertYMouse().get() ? -1 : 1));
            }
            accumulatedDX = 0;
            accumulatedDY = 0;
            ci.cancel();
        }
    }
}
