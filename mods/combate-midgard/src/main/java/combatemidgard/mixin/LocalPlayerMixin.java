package combatemidgard.mixin;

import combatemidgard.Combate;
import combatemidgard.Socos;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * While the mestre's punch plays, no vanilla arm swing on top of it: only the first-person hand still swings. A click
 * at the air under Não animar ao errar swings here and tells nobody.
 */
@Mixin(LocalPlayer.class)
public abstract class LocalPlayerMixin {
    @Inject(method = "swing", at = @At("HEAD"), cancellable = true)
    private void cpmhotkeys$noSwing(InteractionHand hand, CallbackInfo ci) {
        if (Socos.tocando()) {
            if (Minecraft.getInstance().options.getCameraType().isFirstPerson()) {
                ((LivingEntity) (Object) this).swing(hand, false);
            }
            ci.cancel();
        } else if (Combate.engolirSwing(hand)) {
            ((LivingEntity) (Object) this).swing(hand, false);
            ci.cancel();
        }
    }
}
