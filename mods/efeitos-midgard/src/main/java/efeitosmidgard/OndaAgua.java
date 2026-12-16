package efeitosmidgard;

import cpmhotkeys.autoridade.*;

import java.util.Random;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * The wave of Tentaculos' "onda" move: a curling wall of water that climbs out of the ground just ahead of the mestre,
 * runs along the ground to Terremoto's reach, widening as it goes, and over the last stretch sinks into the ground
 * until nothing is left. The ground is read under each slice, so it follows hills.
 */
final class OndaAgua {
    /** When it starts, how long it runs, how long the first climb out takes; where along the run it starts to sink. */
    private static final double INICIO = 3, CORRE = 30, EMERGE = 9, AFUNDA = 0.62;
    /** Height of the crest, half width at the start and at the end, where it starts. */
    private static final double ALTURA = 3.4, LARGO0 = 2.6, LARGO1 = 6, PARTIDA = 1.5;
    private static final int FATIAS = 30;
    /** The wave's side, from the tail to the foot of its face: distance ahead of the crest, height, 0..1. */
    private static final double[][] PERFIL = {{-3.6, 0}, {-2.9, 0.12}, {-2.1, 0.36}, {-1.3, 0.66}, {-0.6, 0.9}, {-0.1, 1},
            {0.35, 1.04}, {0.75, 0.97}, {0.95, 0.82}, {0.8, 0.68}, {0.5, 0.62}, {0.3, 0.48}, {0.28, 0.3}, {0.5, 0.14},
            {0.95, 0.04}, {1.4, 0}};
    /** Where the lip is, for the foam. */
    private static final int LABIO0 = 5, LABIO1 = 9;
    private static final int ESPUMA = 0xEAFDFF;

    private final Tentaculos.Golpe g;
    private final Random rnd = new Random();
    private double yRef;
    private boolean afundou;

    OndaAgua(Tentaculos.Golpe g) {
        this.g = g;
        yRef = g.a.y;
    }

    double fim() {
        return INICIO + CORRE + 4;
    }

    /** How far along the run it is, 0..1. */
    private static double andou(double t) {
        return Mth.clamp((t - INICIO) / CORRE, 0, 1);
    }

    /** Distance of the crest from the mestre. */
    private double crista(double t) {
        double k = andou(t);
        return Mth.lerp(k * (1.25 - 0.25 * k), PARTIDA, g.dist);
    }

    private double largura(double t) {
        return Mth.lerp(Corte.suave(0, 0.7, andou(t)), LARGO0, LARGO1);
    }

    /** How far below its full height it stands: all of it at first and at the end. */
    private static double fundo(double t) {
        double sobe = 1 - Corte.suave(INICIO, INICIO + EMERGE, t);
        double desce = Corte.suave(AFUNDA, 1, andou(t));
        return ALTURA * 1.12 * Math.max(sobe, desce);
    }

    private Vec3 ponto(double t, double w, double adiante) {
        Vec3 f = g.frente, s = new Vec3(-f.z, 0, f.x);
        // the ends trail behind the middle, like a crescent
        double atras = 1.9 * w * w;
        return g.a.add(f.scale(crista(t) + adiante - atras)).add(s.scale(w * largura(t)));
    }

    /** The ground along the crest: one height per slice, smoothed so a block's step doesn't cut the water. */
    private double[] solo(Minecraft mc, double t) {
        Vec3 meio = ponto(t, 0, 0);
        yRef = Tentaculos.chao(mc, meio.x, yRef, meio.z);
        double[] y = new double[FATIAS + 1];
        for (int i = 0; i <= FATIAS; i++) {
            Vec3 q = ponto(t, 2.0 * i / FATIAS - 1, 0);
            y[i] = Tentaculos.chao(mc, q.x, yRef, q.z);
        }
        double[] liso = new double[FATIAS + 1];
        for (int i = 0; i <= FATIAS; i++) {
            double soma = 0;
            for (int d = -2; d <= 2; d++) {
                soma += y[Mth.clamp(i + d, 0, FATIAS)];
            }
            liso[i] = soma / 5;
        }
        return liso;
    }

    void efeitos(Minecraft mc, double t, double antes) {
        double k = andou(t);
        Vec3 meio = ponto(t, 0, 0);
        if (antes < INICIO && t >= INICIO) {
            Tentaculos.Golpe.som(mc, meio, SoundEvents.PLAYER_SPLASH_HIGH_SPEED, 1.4f, 0.55f);
            Tentaculos.Golpe.som(mc, meio, SoundEvents.TRIDENT_RIPTIDE_3.value(), 0.8f, 0.6f);
            for (int i = 0; i < 90; i++) {
                Vec3 q = ponto(t, rnd.nextDouble() * 2 - 1, rnd.nextDouble() * 1.5 - 0.5);
                gota(mc, q.x, yRef + 0.1, q.z, ParticleTypes.SPLASH, 0.5);
            }
        }
        if (t < INICIO || k >= 1) {
            return;
        }
        if ((int) t != (int) antes && (int) t % 5 == 0) {
            Tentaculos.Golpe.som(mc, meio, SoundEvents.GENERIC_SPLASH, 1.0f, 0.5f + rnd.nextFloat() * 0.2f);
        }
        if (!afundou && k >= AFUNDA) {
            afundou = true;
            Tentaculos.Golpe.som(mc, meio, SoundEvents.BUCKET_EMPTY, 1.2f, 0.5f);
            Tentaculos.Golpe.som(mc, meio, SoundEvents.PLAYER_SPLASH_HIGH_SPEED, 0.9f, 0.45f);
        }
        double alto = Math.max(0, ALTURA - fundo(t));
        Vec3 f = g.frente;
        for (int i = 0; i < 16; i++) {
            Vec3 q = ponto(t, rnd.nextDouble() * 2 - 1, 0.5);
            mc.level.addParticle(i % 4 == 0 ? ParticleTypes.BUBBLE_POP : ParticleTypes.SPLASH, q.x, yRef + alto, q.z,
                    f.x * 0.3, 0.1 + rnd.nextDouble() * 0.2, f.z * 0.3);
        }
        for (int i = 0; i < 10; i++) {
            Vec3 q = ponto(t, rnd.nextDouble() * 2 - 1, 1.2);
            gota(mc, q.x, yRef + 0.1, q.z, i % 3 == 0 ? ParticleTypes.FISHING : ParticleTypes.SPLASH, 0.3);
        }
    }

    private void gota(Minecraft mc, double x, double y, double z, ParticleOptions tipo, double forca) {
        mc.level.addParticle(tipo, x, y, z, (rnd.nextDouble() - 0.5) * 0.3, forca * (0.5 + rnd.nextDouble()),
                (rnd.nextDouble() - 0.5) * 0.3);
    }

    /** How much of what is behind the water it hides. */
    private static final int ALFA = 185;

    void desenhar(MultiBufferSource.BufferSource fonte, Matrix4f m, Vec3 cam, Vec3 bl, Vec3 bu, double t) {
        Minecraft mc = Minecraft.getInstance();
        if (t < INICIO || andou(t) >= 1) {
            return;
        }
        double[] solo = solo(mc, t);
        double fundo = fundo(t);
        int linhas = PERFIL.length;
        Vec3[][] p = new Vec3[FATIAS + 1][linhas];
        boolean[][] fora = new boolean[FATIAS + 1][linhas];
        for (int i = 0; i <= FATIAS; i++) {
            double w = 2.0 * i / FATIAS - 1;
            // lower toward the ends, and rippling along the crest
            double pontas = Math.sqrt(Math.max(0, 1 - w * w * w * w));
            double crespa = 1 + 0.07 * Math.sin(w * 9 + t * 0.5) + 0.04 * Math.sin(w * 21 - t * 0.8);
            for (int j = 0; j < linhas; j++) {
                double h = PERFIL[j][1] * ALTURA * pontas * crespa - fundo;
                Vec3 q = ponto(t, w, PERFIL[j][0] * (0.55 + 0.45 * pontas));
                fora[i][j] = h > 0;
                p[i][j] = new Vec3(q.x, solo[i] + Math.max(h, 0), q.z);
            }
        }
        // first only its depth: through the near face you see the world, not the far face of the water
        for (int passo = 0; passo < 2; passo++) {
            RenderSystem.colorMask(passo == 1, passo == 1, passo == 1, passo == 1);
            VertexConsumer vc = fonte.getBuffer(RenderType.debugQuads());
            for (int i = 0; i < FATIAS; i++) {
                for (int j = 0; j + 1 < linhas; j++) {
                    if (!(fora[i][j] || fora[i + 1][j] || fora[i][j + 1] || fora[i + 1][j + 1])) {
                        continue; // still under the ground
                    }
                    int cor = cor(i, j, t);
                    Tentaculos.faixa(vc, m, cam, p[i][j], p[i + 1][j], p[i + 1][j + 1], p[i][j + 1], cor, ALFA);
                }
            }
            fonte.endBatch(RenderType.debugQuads());
        }
        VertexConsumer luz = fonte.getBuffer(RenderType.lightning());
        rastro(luz, m, cam, t);
        for (int i = 0; i < FATIAS; i++) {
            if (fora[i][LABIO0 + 1] && fora[i + 1][LABIO0 + 1]) {
                Vec3 a = p[i][LABIO0 + 1], b = p[i + 1][LABIO0 + 1];
                Tentaculos.faixa(luz, m, cam, a, b, b.add(0, 0.14, 0), a.add(0, 0.14, 0), 0x9FF8FF, 110);
            }
        }
        fonte.endBatch(RenderType.lightning());
    }

    /** Depth by height on the ramp, streaks running up the face, foam on the lip. */
    private static int cor(int i, int j, double t) {
        int linhas = PERFIL.length;
        double alto = (PERFIL[j][1] + PERFIL[j + 1][1]) / 2;
        int corre = (int) Math.floor(t * 0.6);
        double h = Tentaculos.hash(i / 2, j + corre, 5);
        if (j >= LABIO0 && j <= LABIO1 && h > 0.25 || j == linhas - 2 && h > 0.5) {
            return h > 0.7 ? ESPUMA : Tentaculos.RAMPA[8];
        }
        // the hollow under the lip is the darkest water
        double idx = 1.5 + 5.5 * alto - (j > LABIO1 ? 1.6 : 0) + (h - 0.5) * 2.2;
        return Tentaculos.RAMPA[Mth.clamp((int) Math.round(idx), 0, 8)];
    }

    /** Foam left on the ground behind it, fading. */
    private void rastro(VertexConsumer luz, Matrix4f m, Vec3 cam, double t) {
        double feito = crista(t) - PARTIDA;
        for (int i = 0; i < 120; i++) {
            double atras = 4 + 7 * Tentaculos.hash(i, 1, 9);
            if (atras > feito + 4) {
                continue;
            }
            double w = 2 * Tentaculos.hash(i, 2, 9) - 1;
            Vec3 q = ponto(t, w, -atras);
            int a = (int) (70 * (1 - (atras - 4) / 7) * (0.5 + 0.5 * Math.sin(t * 0.4 + i)));
            if (a > 3) {
                Tentaculos.celula(luz, m, cam, new Vec3(q.x, yRef + 0.04, q.z), 0.11, 0x8FEFFF, a);
            }
        }
    }
}
