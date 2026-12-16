package combatemidgard;

import java.util.Random;

import cpmhotkeys.autoridade.Emotes;
import cpmhotkeys.autoridade.EmotecraftPonte;
import net.minecraft.client.Minecraft;

/**
 * The mestre's punches: three per hand. Punching again while the last one is back on guard throws the other hand
 * from the guard, with a different punch; a click before the last one lands waits for it.
 */
public final class Socos {
    /** From a punch's start: until then a new click waits; until GUARDA the guard holds and the next one chains. */
    private static final long PRONTO = 600, GUARDA = 1100;
    private static final Random SORTE = new Random();

    /** soco_*.json: 28 ticks. */
    private static final long DURA = 1400;

    private static long desde, ate;
    private static boolean direita, pendente;
    private static int ultima = -1;

    private Socos() {}

    static void golpe() {
        long agora = System.currentTimeMillis();
        if (desde != 0 && agora - desde < PRONTO) {
            pendente = true;
            return;
        }
        pendente = false;
        boolean combo = desde != 0 && agora - desde < GUARDA && EmotecraftPonte.tocando();
        direita = !combo || !direita;
        int v = SORTE.nextInt(ultima < 0 ? 3 : 2);
        if (ultima >= 0 && v >= ultima) {
            v++;
        }
        ultima = v;
        desde = agora;
        ate = Emotes.soco(direita, v + 1, combo) ? agora + DURA : 0;
    }

    /** A punch of the mestre's is on screen: no vanilla swing over it (LocalPlayerMixin). */
    public static boolean tocando() {
        return System.currentTimeMillis() < ate;
    }

    /** Mestre's tick: throws a waiting punch once the last one landed. */
    static void tick() {
        if (pendente && System.currentTimeMillis() - desde >= PRONTO) {
            golpe();
        }
    }

    /** The plain left click with an empty hand, while Soco Poderoso is on: only the punch, no order. */
    public static void ataqueComum(Minecraft mc) {
        if (Combate.lutaLocal() && Combate.socoPoderoso && !Combate.ativoLocal() && mc.player != null && mc.player.getMainHandItem().isEmpty()) {
            golpe();
        }
    }
}
