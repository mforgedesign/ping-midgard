package efeitosmidgard;

import cpmhotkeys.autoridade.*;

/**
 * Camera shake, applied by CameraMixin on top of the real view (it never moves the player's own rotation): a light
 * one while suspended, fear while afastar walks the player away, and Assustar's from {@link Susto#tremor()}. The
 * amplitude eases toward its target so a shake never starts or stops abruptly; several unrelated sines make it read
 * as trembling rather than a wobble.
 */
public final class Tremor {
    /** Degrees while suspended, and while afastar walks the player away. */
    private static final float SUSPENSO = 0.35f, MEDO = 0.5f;
    /** Seconds the amplitude takes to cover most (63%) of the way to its target. */
    private static final double SUAVE = 0.3;

    private static float atual;
    private static long ultimo;

    private Tremor() {}

    /** Shake in degrees right now, 0 for none; called once per frame. */
    public static float amplitude() {
        long agora = System.nanoTime();
        double dt = ultimo == 0 ? 0 : Math.min(0.25, (agora - ultimo) / 1e9);
        ultimo = agora;
        float alvo = Math.max(Math.max(Efeito.suspenso() ? SUSPENSO : 0, Efeito.afastando() ? MEDO : 0),
                Math.max(Math.max(Susto.tremor(), Temor.tremor()), Corte.tremor()));
        atual += (float) ((alvo - atual) * (1 - Math.exp(-dt / SUAVE)));
        if (alvo == 0 && atual < 0.005f) {
            atual = 0;
        }
        return atual;
    }

    /** Yaw and pitch offsets in degrees for an amplitude of 1. */
    public static float yaw(double s) {
        return (float) (0.55 * Math.sin(s * 37.1) + 0.3 * Math.sin(s * 61.7 + 1.3) + 0.15 * Math.sin(s * 103.9 + 4.1));
    }

    public static float pitch(double s) {
        return (float) (0.55 * Math.sin(s * 41.3 + 2.2) + 0.3 * Math.sin(s * 71.9 + 0.7) + 0.15 * Math.sin(s * 97.3 + 5.3));
    }
}
