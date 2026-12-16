package combatemidgard.mixin;

import combatemidgard.Combate;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Every swing this client sees (its own, or another player's from the server's animate packet): Ataques épicos. */
@Mixin(LivingEntity.class)
public abstract class SwingMixin {
    @Inject(method = "swing(Lnet/minecraft/world/InteractionHand;Z)V", at = @At("HEAD"))
    private void cpmhotkeys$ataque(InteractionHand hand, boolean updateSelf, CallbackInfo ci) {
        Combate.swing((LivingEntity) (Object) this, hand);
    }
}
