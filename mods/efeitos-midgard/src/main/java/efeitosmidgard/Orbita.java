package efeitosmidgard;

import cpmhotkeys.autoridade.*;

import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;

/**
 * Under an effect the player can't turn, but in third person (Emotecraft's view while an emote plays) the mouse still
 * orbits the camera around them: MouseHandlerMixin feeds the turns here and CameraMixin applies them to the view only.
 */
public final class Orbita {
    private static float yaw, pitch;

    private Orbita() {}

    /** Third person under an effect: the mouse orbits the camera. */
    public static boolean livre(Minecraft mc) {
        return Efeito.ativo() && !mc.options.getCameraType().isFirstPerson();
    }

    /** Same scale as Entity.turn. */
    public static void girar(double dx, double dy) {
        yaw += (float) dx * 0.15f;
        pitch += (float) dy * 0.15f;
    }

    public static float yaw() {
        return yaw;
    }

    /** The extra pitch, kept so the view's total stays within straight up / down. */
    public static float pitch(float base) {
        pitch = Mth.clamp(pitch, -90 - base, 90 - base);
        return pitch;
    }

    public static void zerar() {
        yaw = 0;
        pitch = 0;
    }
}
