package efeitosmidgard;

import cpmhotkeys.autoridade.*;

import java.util.UUID;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * Servo side of Soco Poderoso: facing the mestre, the servo walks about 5 blocks backwards with the back key (plain
 * walking, so the server sees nothing odd) under the thrown-back pose, against the wall if one is in the way, then
 * face down on the ground and up again.
 */
final class Soco {
    private enum Fase { ESPERA, VOO, PAREDE, CHAO }

    /** Ticks: waiting for the mestre's fist to land, the longest walk, the wall, on the ground (soco_chao). */
    private static final int ESPERA = 3, VOO_MAX = 30, PAREDE = 12, CHAO = 66;
    private static final double DISTANCIA = 5;
    private static final Input TRAS = new Input(false, true, false, false, false, false, false);

    private static Fase fase;
    private static int ticks;
    private static Vec3 inicio;

    private Soco() {}

    static void iniciar(LocalPlayer p, UUID mestre) {
        Player m = mestre == null ? null : p.level().getPlayerByUUID(mestre);
        if (m != null && m.position().subtract(p.position()).multiply(1, 0, 1).lengthSqr() > 1e-4) {
            // facing the punch, so walking back takes the servo away from the mestre
            Vec3 d = m.position().subtract(p.position());
            float yaw = (float) (Mth.atan2(-d.x, d.z) * Mth.RAD_TO_DEG);
            p.setYRot(yaw);
            p.yRotO = yaw;
            p.setYHeadRot(yaw);
            p.setYBodyRot(yaw);
        }
        inicio = p.position();
        fase = Fase.ESPERA;
        ticks = 0;
    }

    /** The keys while walking back; null otherwise (the effect's none). */
    static Input entrada() {
        return fase == Fase.VOO ? TRAS : null;
    }

    /** One tick of the effect; true when the servo is up again. */
    static boolean tick(LocalPlayer p) {
        ticks++;
        switch (fase) {
            case ESPERA -> {
                if (ticks >= ESPERA) {
                    passar(Fase.VOO, "soco_voo");
                }
            }
            case VOO -> {
                double feito = p.position().subtract(inicio).multiply(1, 0, 1).length();
                if (p.horizontalCollision && ticks > 1) {
                    passar(Fase.PAREDE, "soco_parede");
                } else if (feito >= DISTANCIA || ticks >= VOO_MAX) {
                    passar(Fase.CHAO, "soco_chao");
                }
            }
            case PAREDE -> {
                if (ticks >= PAREDE) {
                    passar(Fase.CHAO, "soco_chao");
                }
            }
            case CHAO -> {
                return ticks >= CHAO;
            }
        }
        return false;
    }

    private static void passar(Fase nova, String emote) {
        fase = nova;
        ticks = 0;
        Emotes.tocar(emote);
    }
}
