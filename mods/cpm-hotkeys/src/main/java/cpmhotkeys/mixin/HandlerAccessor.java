package cpmhotkeys.mixin;

import java.util.function.Supplier;
import com.tom.cpm.shared.definition.ModelDefinition;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.gen.Accessor;

@Pseudo
@Mixin(targets = "com.tom.cpm.shared.animation.AnimationHandler", remap = false)
public interface HandlerAccessor {
    @Accessor(value = "player", remap = false)
    Supplier<ModelDefinition> cpmhotkeys$player();
}
