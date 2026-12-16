package efeitosmidgard.mixin;

import cpmhotkeys.autoridade.*;
import efeitosmidgard.*;

import cpmhotkeys.autoridade.Efeito;
import net.minecraft.client.player.ClientInput;
import net.minecraft.client.player.KeyboardInput;
import net.minecraft.world.entity.player.Input;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Under the Autoridade do Mar the movement keys are the mestre's, aproximar / afastar's or none, never the player's. */
@Mixin(KeyboardInput.class)
public abstract class KeyboardInputMixin {
    @Inject(method = "tick", at = @At("TAIL"))
    private void cpmhotkeys$autoridade(CallbackInfo ci) {
        Input in = efeitosmidgard.Corte.travado() ? Input.EMPTY : Efeito.entrada();
        if (in == null) {
            return;
        }
        ClientInput self = (ClientInput) (Object) this;
        self.keyPresses = in;
        self.forwardImpulse = (in.forward() ? 1 : 0) - (in.backward() ? 1 : 0);
        self.leftImpulse = (in.left() ? 1 : 0) - (in.right() ? 1 : 0);
    }
}
