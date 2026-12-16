package cpmhotkeys.mixin.bendcpm;

import com.tom.cpl.math.Mat4f;
import com.tom.cpl.math.MatrixStack;
import com.tom.cpl.render.VBuffers;
import com.tom.cpm.shared.model.render.ModelRenderManager;
import cpmhotkeys.bend.Bend;
import cpmhotkeys.bend.CpmBendBuffer;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * CPM replaces the player's parts with its own; their cubes reach the screen through the VBuffers handed out here,
 * once per part per frame. A bent limb gets buffers that bend what CPM draws for it.
 */
@Pseudo
@Mixin(targets = "com.tom.cpm.client.PlayerRenderManager$RedirectModelRendererBase", remap = false)
public abstract class RedirectBaseBendMixin {
    @Shadow
    protected ModelPart parent;

    @SuppressWarnings({"rawtypes", "unchecked"})
    @Inject(method = "getVBuffers()Lcom/tom/cpl/render/VBuffers;", at = @At("RETURN"), cancellable = true)
    private void cpmhotkeys$bendBuffers(CallbackInfoReturnable<VBuffers> cir) {
        VBuffers buffers = cir.getReturnValue();
        if (buffers == null || !Bend.active()) return;
        Bend.Entry e = Bend.get(this);
        if (e == null) e = Bend.get(parent);
        if (e == null || e.part == null) return;
        // The same frame CPM's doRender0 builds for this part before drawing its cubes.
        ModelRenderManager.RedirectRenderer rr = (ModelRenderManager.RedirectRenderer) (Object) this;
        MatrixStack stack = new MatrixStack();
        RedirectHolderInvoker holder = (RedirectHolderInvoker) rr.getHolder();
        holder.cpmhotkeys$setupTransform(stack, rr, true);
        rr.translateRotate(stack);
        holder.cpmhotkeys$setupTransform(stack, rr, false);
        Mat4f mat = stack.getLast().getMatrix();
        Matrix4f partMatrix = new Matrix4f().set(mat.toArray()).transpose();   // CPM stores rows, JOML columns
        Bend.Part part = e.part;
        cir.setReturnValue(buffers.map(b -> new CpmBendBuffer(b, part, partMatrix)));
    }
}
