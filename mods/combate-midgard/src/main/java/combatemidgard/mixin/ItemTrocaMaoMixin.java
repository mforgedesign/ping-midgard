package combatemidgard.mixin;

import combatemidgard.Combate;
import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * During a mirrored Ataque épico the items change hands on the model, so the spear really goes to the other hand
 * between two blows. Only what is drawn: the inventory stays as it is.
 */
@Mixin(ArmedEntityRenderState.class)
public abstract class ItemTrocaMaoMixin {
    @Redirect(method = "extractArmedEntityRenderState",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;getItemHeldByArm(Lnet/minecraft/world/entity/HumanoidArm;)Lnet/minecraft/world/item/ItemStack;"))
    private static ItemStack cpmhotkeys$trocaMao(LivingEntity e, HumanoidArm braco) {
        return e.getItemHeldByArm(Combate.maoTrocada(e) ? braco.getOpposite() : braco);
    }
}
