package cpmhotkeys.mixin.bendcpm;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import cpmhotkeys.bend.Bend;
import org.joml.Quaternionf;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * CPM's stand-in for a vanilla part draws either the CPM model or, without one, the original part. Head and arms
 * turn here with a bent torso (both cases); the original part keeps only its limb bend so it is not turned twice.
 * The method is listed under its dev (Mojang) and production (intermediary) names: CPM's class is not remapped
 * by our refmap.
 */
@Pseudo
@Mixin(targets = "com.tom.cpm.client.PlayerRenderManager$RedirectModelRendererVanilla", remap = false)
public abstract class RedirectVanillaBendMixin {
    @Unique
    private boolean cpmhotkeys$turned;

    @Inject(method = {
            "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V",
            "method_22699(Lnet/minecraft/class_4587;Lnet/minecraft/class_4588;III)V"
    }, at = @At("HEAD"))
    private void cpmhotkeys$torsoTurn(PoseStack pose, VertexConsumer consumer, int light, int overlay, int color, CallbackInfo ci) {
        cpmhotkeys$turned = false;
        if (!Bend.active()) return;
        Object original = ((RedirectBaseAccessor) this).cpmhotkeys$parent();
        Bend.Entry e = Bend.get(this);
        if (e == null) e = Bend.get(original);
        if (e == null) return;
        Bend.bendOnly(original, e);
        Bend.bendOnly(this, e);
        Quaternionf torso = Bend.torso();
        if (e.upper && torso != null) {
            pose.pushPose();
            pose.translate(0f, Bend.TORSO_PIVOT_Y, 0f);
            pose.mulPose(torso);
            pose.translate(0f, -Bend.TORSO_PIVOT_Y, 0f);
            cpmhotkeys$turned = true;
        }
    }

    @Inject(method = {
            "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V",
            "method_22699(Lnet/minecraft/class_4587;Lnet/minecraft/class_4588;III)V"
    }, at = @At("RETURN"))
    private void cpmhotkeys$torsoTurnEnd(PoseStack pose, VertexConsumer consumer, int light, int overlay, int color, CallbackInfo ci) {
        if (cpmhotkeys$turned) {
            cpmhotkeys$turned = false;
            pose.popPose();
        }
    }
}
