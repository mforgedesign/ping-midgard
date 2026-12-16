package combatemidgard.mixin;

import combatemidgard.Combate;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.entity.state.PlayerRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * While an Ataque épico plays on a player, the vanilla arm swing doesn't: otherwise every click restarts it and it
 * shows through the fade between two blows. Only the third-person model; the first-person hand still swings.
 */
@Mixin(PlayerRenderer.class)
public abstract class AtaqueSemSwingMixin {
    @Inject(method = "extractRenderState(Lnet/minecraft/client/player/AbstractClientPlayer;Lnet/minecraft/client/renderer/entity/state/PlayerRenderState;F)V",
            at = @At("TAIL"))
    private void cpmhotkeys$semSwing(AbstractClientPlayer p, PlayerRenderState s, float pt, CallbackInfo ci) {
        if (Combate.animando(p)) {
            s.attackTime = 0;
        }
    }
}
