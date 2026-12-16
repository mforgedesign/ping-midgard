package cpmhotkeys.mixin.bendcpm;

import com.tom.cpl.math.MatrixStack;
import com.tom.cpm.shared.model.render.ModelRenderManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.gen.Invoker;

@Pseudo
@Mixin(targets = "com.tom.cpm.shared.model.render.ModelRenderManager$RedirectHolder", remap = false)
public interface RedirectHolderInvoker {
    @SuppressWarnings("rawtypes")
    @Invoker("setupTransform")
    void cpmhotkeys$setupTransform(MatrixStack stack, ModelRenderManager.RedirectRenderer part, boolean pre);
}
