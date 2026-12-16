package cpmhotkeys.mixin.bend;

import cpmhotkeys.bend.BendSource;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.renderer.entity.state.PlayerRenderState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Reads this frame's bends from playerAnimator once the pose is set. */
@Mixin(value = PlayerModel.class, priority = 2100)
public abstract class PlayerModelBendMixin {
    @Shadow
    @Final
    private boolean slim;

    @Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/PlayerRenderState;)V", at = @At("RETURN"))
    private void cpmhotkeys$readBends(PlayerRenderState state, CallbackInfo ci) {
        BendSource.read((PlayerModel) (Object) this, slim, state);
    }
}
