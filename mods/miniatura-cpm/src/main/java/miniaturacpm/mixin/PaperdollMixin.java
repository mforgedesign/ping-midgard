package miniaturacpm.mixin;

import miniaturacpm.cache.PaperdollCache;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Intercepta PaperdollHud.renderPlayer (nomes intermediarios, remap=false).
 * Nos quadros em que o cache serve, cancela o desenho do modelo e cola a textura.
 * Quando precisa redesenhar, roda o original dentro de um alvo proprio.
 */
@Mixin(targets = "miniaturacpm.PaperdollHud")
public abstract class PaperdollMixin {

    private static final String RENDER_PLAYER =
            "renderPlayer(Lnet/minecraft/class_332;Lnet/minecraft/class_746;IIIIF)V";

    /** Chamada ao original; o mixin a ignora enquanto PaperdollCache.bypass estiver ligado. */
    @Shadow
    private static void renderPlayer(GuiGraphics g, LocalPlayer p, int x0, int y0, int x1, int y1, float pt) {
        throw new AssertionError();
    }

    @Inject(method = RENDER_PLAYER, at = @At("HEAD"), cancellable = true, remap = false)
    private static void miniatura$cache(GuiGraphics g, LocalPlayer p, int x0, int y0, int x1, int y1, float pt,
                                        CallbackInfo ci) {
        if (PaperdollCache.bypass) {
            return;
        }
        int mode = PaperdollCache.plan(p, x0, y0, x1, y1);
        if (mode == PaperdollCache.PASS) {
            return;
        }
        ci.cancel();
        try {
            if (mode == PaperdollCache.REFRESH) {
                PaperdollCache.bypass = true;
                try {
                    GuiGraphics meu = PaperdollCache.beginOffscreen(g, x0, y0, x1, y1);
                    renderPlayer(meu, p, x0, y0, x1, y1, pt);
                } finally {
                    PaperdollCache.endOffscreen(g);
                    PaperdollCache.bypass = false;
                }
            }
            PaperdollCache.blit(g, x0, y0, x1, y1);
        } catch (Throwable t) {
            // log uma vez, desliga o cache e desenha do jeito original neste quadro
            PaperdollCache.fail(t);
            PaperdollCache.bypass = true;
            try {
                renderPlayer(g, p, x0, y0, x1, y1, pt);
            } finally {
                PaperdollCache.bypass = false;
            }
        }
    }

    /** O original chama enableScissor da GUI; dentro do alvo offscreen o recorte fica desligado. */
    @Redirect(method = RENDER_PLAYER,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/class_332;method_44379(IIII)V"),
            remap = false)
    private static void miniatura$enableScissor(GuiGraphics g, int x0, int y0, int x1, int y1) {
        if (!PaperdollCache.offscreen) {
            g.enableScissor(x0, y0, x1, y1);
        }
    }

    /** Par do enableScissor acima: tambem neutralizado dentro do alvo offscreen. */
    @Redirect(method = RENDER_PLAYER,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/class_332;method_44380()V"),
            remap = false)
    private static void miniatura$disableScissor(GuiGraphics g) {
        if (!PaperdollCache.offscreen) {
            g.disableScissor();
        }
    }
}
