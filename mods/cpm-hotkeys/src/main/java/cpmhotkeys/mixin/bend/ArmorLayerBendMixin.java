package cpmhotkeys.mixin.bend;

import cpmhotkeys.bend.Bend;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.world.entity.EquipmentSlot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Armour is a model of its own: without this it stays straight while the body under it bends, and the body pokes out. */
@Mixin(HumanoidArmorLayer.class)
public abstract class ArmorLayerBendMixin {
    @Inject(method = "setPartVisibility", at = @At("HEAD"))
    private void cpmhotkeys$bendArmor(HumanoidModel<?> model, EquipmentSlot slot, CallbackInfo ci) {
        Bend.armadura(model.head, model.body, model.rightArm, model.leftArm, model.rightLeg, model.leftLeg);
    }
}
