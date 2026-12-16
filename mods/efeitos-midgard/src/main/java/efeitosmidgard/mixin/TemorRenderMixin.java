package efeitosmidgard.mixin;

import cpmhotkeys.autoridade.*;
import efeitosmidgard.*;

import com.mojang.blaze3d.resource.CrossFrameResourcePool;

import efeitosmidgard.Temor;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Temor's blurred view, over the world and hand but under the HUD. */
@Mixin(GameRenderer.class)
public abstract class TemorRenderMixin {
    @Shadow @Final private Minecraft minecraft;
    @Shadow @Final private CrossFrameResourcePool resourcePool;

    @Inject(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/GameRenderer;renderLevel(Lnet/minecraft/client/DeltaTracker;)V",
            shift = At.Shift.AFTER))
    private void cpmhotkeys$temor(DeltaTracker delta, boolean renderLevel, CallbackInfo ci) {
        Temor.depoisDoMundo(minecraft, delta.getGameTimeDeltaPartialTick(true), resourcePool);
        efeitosmidgard.Corte.depoisDoMundo(minecraft, delta.getGameTimeDeltaPartialTick(true), resourcePool);
    }
}
