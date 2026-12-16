package cpmhotkeys.mixin;

import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Supplier;
import com.tom.cpm.shared.animation.AnimationEngine;
import com.tom.cpm.shared.animation.AnimationState;
import com.tom.cpm.shared.animation.IAnimation;
import com.tom.cpm.shared.definition.ModelDefinition;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * CPM poses always loop. A model marks a pose as "play once and hold the last frame" by giving it a cycle of at
 * least 5 minutes (the motion at the start, the final frame repeated after it): without this mod it replays every
 * cycle; with it the time stops just before the end, so the pose holds until it is changed. A blink (model resend)
 * loads a new ModelDefinition: a held pose that starts within 2 s of that load jumps straight to its last frame, so
 * the state comes back without replaying the motion. require = 0: on another CPM version the pose keeps its cycle.
 */
@Pseudo
@Mixin(targets = "com.tom.cpm.shared.animation.AnimationHandler$PlayingAnim", remap = false)
public abstract class PoseSeguraMixin {
    @Unique private static final int CICLO_MINIMO = 300_000;
    @Unique private static final long JANELA_NS = 2_000_000_000L;
    @Unique private static final Map<ModelDefinition, Long> VISTO = new WeakHashMap<>();

    @Shadow private IAnimation currentAnimation;
    @Unique private boolean cpmhotkeys$direto;

    @Inject(method = "<init>", at = @At("RETURN"), require = 0)
    private void cpmhotkeys$criado(@org.spongepowered.asm.mixin.injection.Coerce Object handler, @org.spongepowered.asm.mixin.injection.Coerce Object next, long inicio, CallbackInfo ci) {
        try {
            Supplier<ModelDefinition> s = ((HandlerAccessor) handler).cpmhotkeys$player();
            ModelDefinition def = s == null ? null : s.get();
            if (def == null) return;
            long agora = System.nanoTime();
            long visto;
            synchronized (VISTO) { visto = VISTO.computeIfAbsent(def, d -> agora); }
            cpmhotkeys$direto = agora - visto < JANELA_NS;
        } catch (Throwable ignored) {}
    }

    @Inject(method = "getTime", at = @At("RETURN"), cancellable = true, require = 0)
    private void cpmhotkeys$segurar(AnimationState state, long tempo, CallbackInfoReturnable<Long> cir) {
        if (currentAnimation == null) return;
        int dur = currentAnimation.getDuration(AnimationEngine.AnimationMode.PLAYER);
        if (dur < CICLO_MINIMO) return;
        if (cpmhotkeys$direto || cir.getReturnValueJ() >= dur - 1) cir.setReturnValue((long) dur - 1);
    }
}
