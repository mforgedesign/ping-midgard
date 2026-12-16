package cpmhotkeys.mixin.bendcpm;

import net.minecraft.client.model.geom.ModelPart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.gen.Accessor;

@Pseudo
@Mixin(targets = "com.tom.cpm.client.PlayerRenderManager$RedirectModelRendererBase", remap = false)
public interface RedirectBaseAccessor {
    @Accessor("parent")
    ModelPart cpmhotkeys$parent();
}
