package cpmhotkeys.mixin;

import com.tom.cpm.shared.parts.anim.menu.AbstractDropdownButtonData;
import cpmhotkeys.Guarda;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * A pick in a dropdown of the CPM menu goes through Guarda first, so a choice with a transition is not applied before
 * the animation. require = 0: on another CPM version the game still starts and Guarda reverts the choice a tick later.
 */
@Pseudo
@Mixin(targets = "com.tom.cpm.shared.gui.gesture.GestureDropdown", remap = false)
public abstract class SeletorMixin {
    @Redirect(method = "lambda$new$1", require = 0, at = @At(value = "INVOKE",
            target = "Lcom/tom/cpm/shared/parts/anim/menu/AbstractDropdownButtonData;set(Ljava/lang/String;)V"))
    private void cpmhotkeys$escolher(AbstractDropdownButtonData menu, String novo) {
        if (!Guarda.escolher(menu, novo)) {
            menu.set(novo);
        }
    }
}
