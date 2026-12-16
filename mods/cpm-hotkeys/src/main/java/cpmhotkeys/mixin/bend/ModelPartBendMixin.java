package cpmhotkeys.mixin.bend;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import cpmhotkeys.bend.Bend;
import cpmhotkeys.bend.BendingConsumer;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Quaternionf;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Vanilla player parts: bends the limbs and torso, and turns head and arms with a bent torso. */
@Mixin(ModelPart.class)
public abstract class ModelPartBendMixin {
    @Unique
    private boolean cpmhotkeys$turned;

    @Inject(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V", at = @At("HEAD"))
    private void cpmhotkeys$torsoTurn(PoseStack pose, VertexConsumer consumer, int light, int overlay, int color, CallbackInfo ci) {
        cpmhotkeys$turned = false;
        if (!Bend.active()) return;
        Bend.Entry e = Bend.get(this);
        Quaternionf torso = Bend.torso();
        if (e != null && e.upper && torso != null) {
            pose.pushPose();
            pose.translate(0f, Bend.TORSO_PIVOT_Y, 0f);
            pose.mulPose(torso);
            pose.translate(0f, -Bend.TORSO_PIVOT_Y, 0f);
            cpmhotkeys$turned = true;
        }
    }

    @Inject(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V", at = @At("RETURN"))
    private void cpmhotkeys$torsoTurnEnd(PoseStack pose, VertexConsumer consumer, int light, int overlay, int color, CallbackInfo ci) {
        if (cpmhotkeys$turned) {
            cpmhotkeys$turned = false;
            pose.popPose();
        }
    }

    @ModifyVariable(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/geom/ModelPart;translateAndRotate(Lcom/mojang/blaze3d/vertex/PoseStack;)V", shift = At.Shift.AFTER),
            argsOnly = true)
    private VertexConsumer cpmhotkeys$bend(VertexConsumer consumer, @Local(argsOnly = true) PoseStack pose) {
        if (!Bend.active() || consumer instanceof BendingConsumer) return consumer;
        Bend.Entry e = Bend.get(this);
        if (e == null || e.part == null) return consumer;
        PoseStack.Pose last = pose.last();
        return new BendingConsumer(consumer, e.part, last.pose(), last.normal());
    }
}
