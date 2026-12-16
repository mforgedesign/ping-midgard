package efeitosmidgard.mixin;

import cpmhotkeys.autoridade.*;
import efeitosmidgard.*;

import efeitosmidgard.Corte;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LightningBolt;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** During a Corte, a bolt that reaches this client is dropped before it flashes or thunders. */
@Mixin(LightningBolt.class)
public abstract class CorteRaioMixin {
    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void cpmhotkeys$semRaio(CallbackInfo ci) {
        Entity e = (Entity) (Object) this;
        if (e.level().isClientSide() && Corte.semRaios()) {
            e.discard();
            ci.cancel();
        }
    }
}
