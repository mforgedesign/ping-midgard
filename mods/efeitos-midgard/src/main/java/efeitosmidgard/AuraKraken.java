package efeitosmidgard;

import cpmhotkeys.autoridade.*;

import java.util.ArrayList;
import java.util.List;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * The golden Kraken during the tentacle moves: an aura the mestre gives off, a huge see-through head with the mestre inside, its skin a mosaic of yellow
 * pixels, sockets carved out of that skin around glowing white eyes with slit pupils under a heavy frown, and eight arms that leave the
 * snout as on an octopus, the attack's own tentacles (Tentaculos.tubo) in see-through gold: the upper pair hooking
 * outward, the big pair arching down to the ground at each side, a low pair, two falling straight down and a pair rising from the ground behind it. It glows at the edges and throws sparks.
 */
final class AuraKraken {
    /** Each arm's path on the right side: to the side, forward, up, from the head's neck. The left mirrors it. */
    private static final double[][][] CAMINHOS = {
        {{0.35, -1.7, 2.7}, {1.3, -1.5, 2.75}, {2.7, -1.4, 3.1}, {4.4, -1.3, 3.6}, {6.2, -1.1, 3.8}, {8.0, -0.9, 3.3},
                {9.4, -0.7, 2.2}, {10.2, -0.4, 1.0}, {10.4, 0.1, 0.2}, {9.9, 0.7, 0.12}, {9.2, 0.7, 0.45}, {9.3, 0.2, 0.75}},
        {{0.7, -2.1, 2.9}, {1.9, -2.2, 2.7}, {3.2, -2.3, 2.7}, {4.3, -2.3, 3.4}, {4.9, -2.3, 4.7}, {4.8, -2.3, 6.2},
                {4.6, -2.3, 7.6}, {5.0, -2.3, 8.8}, {6.0, -2.3, 9.4}, {7.1, -2.3, 9.0}, {7.4, -2.3, 8.0}, {6.8, -2.3, 7.4},
                {6.2, -2.3, 7.8}},
        {{0.25, -1.4, 2.4}, {0.9, -1.1, 2.0}, {1.9, -0.7, 1.6}, {3.1, -0.1, 1.4}, {4.3, 0.7, 1.2}, {5.2, 1.5, 0.7},
                {5.6, 2.2, 0.15}, {5.3, 2.9, 0.1}, {4.8, 2.7, 0.45}},
        {{0.5, -2.0, 2.3}, {1.2, -2.3, 1.7}, {1.9, -2.5, 1.0}, {2.6, -2.4, 0.4}, {3.2, -2.1, 0.1}, {3.6, -1.6, -0.2}},
        // not from the neck: these come up out of the ground behind the head
        {{3.2, -10.6, -0.6}, {3.4, -10.8, 0.8}, {3.9, -11.0, 2.4}, {4.5, -11.0, 4.0}, {4.9, -10.7, 5.6}, {5.0, -10.4, 7.0},
                {5.5, -10.3, 8.1}, {6.4, -10.3, 8.8}, {7.3, -10.3, 8.6}, {7.6, -10.3, 7.8}, {7.1, -10.3, 7.3}, {6.6, -10.3, 7.6}},
    };
    /** The first arms in the list grow from the head and are part of its sculpture; the rest stand on their own. */
    private static final int DA_CABECA = 4;
    /** The paths were drawn with the head this far behind the mestre; it now stands around the mestre, and they go with it. */
    static {
        for (double[][] caminho : CAMINHOS) {
            for (double[] ponto : caminho) {
                ponto[1] += 4.2;
            }
        }
    }
    private static final double[] GROSSURA = {0.85, 0.75, 0.7, 0.72, 0.8};
    /** Where arms touch the ground, for the splashes: the arm, and the point of its path. */
    private static final int[][] CONTATO = {{0, 8}, {2, 6}, {3, 4}, {4, 1}};
    /** The head: height along it, then radius. It stands thick on the ground: a heavy neck under a bigger dome. */
    private static final double[][] PERFIL = {{0, 3.9}, {0.05, 3.4}, {0.12, 3.1}, {0.28, 3.3}, {0.45, 3.7}, {0.62, 3.85}, {0.78, 3.45},
            {0.9, 2.5}, {1, 0.02}};
    private static final double ALTURA = 9.0, BASE = 0, ATRAS = 0;
    /** How much of the aura is there at its strongest: it is a veil, never a wall. */
    private static final double VEU = 0.5;
    /** How much of that is left on the skin seen from inside the head. */
    private static final double DENTRO = 0.4;
    /** The whole creature, head and arms, against the size it was sculpted at. */
    private static final double TAMANHO = 0.6;
    /** Where the eyes sit on the head, how far round from the front, their size and slant, how deep the sockets go. */
    private static final double OLHO_X = 0.45, OLHO_GIRO = 0.56, ORBITA = 0.95, RAIVA = 0.5, FUNDURA = 0.3, OLHAR = 0;
    /** How far past the skin the sculpted root of an arm runs, and how much wider it starts. */
    private static final double SOBRA = 2.6, RAIZ = 0.6;
    /** How the arms' roots are pulled back, apart and down, into the base of the head. */
    private static final double RECUO = 1.5, ABRE = 1.0, DESCE = 0.5;
    private static final int[] RAMPA = {0x7A4E10, 0x946214, 0xB07C18, 0xC9951E, 0xDDAE28, 0xEDC434, 0xF8D848, 0xFFE866,
            0xFFF39A, 0xFFFBD6};
    /** The head's yellows: khaki at the neck, lemon on the dome. */
    private static final int[] PELE = {0x6E5A2A, 0x8A7236, 0xA58C44, 0xBFA24A, 0xD6B544, 0xE9C93A, 0xF6DC44, 0xFFEA5C, 0xFFF38C,
            0xFFFBC8};
    private static final int LUZ = 0xFFF0A0, OURO = 0xF2B640, BRANCO = 0xFFFDF0, PUPILA = 0x2E2408, FUNDO = 0x3A3612;
    private static final Tentaculos.Tinta TINTA = new Tentaculos.Tinta(RAMPA, 0xFFD84A, 0xFFF4B0, 0xC8901C, 0x8A5A12,
            0xFFF8D8, 0xE8C870, 0x9A6A14, 0xD8A030, 0xFFE866, 0xB07C18, 0xFFFBD6, 1, 0.62, 1, 1);
    private static final int POR_TRECHO = 6, ANEIS = 72, GOMOS = 72;
    private static final double SURGE = 8, SOME = 7;

    private AuraKraken() {}

    private record Quadro(Vec3 pe, Vec3 f, Vec3 s) {
        Vec3 em(double lado, double frente, double alto) {
            return pe.add(s.scale(lado)).add(f.scale(frente)).add(0, alto, 0);
        }

        /** A point of the sculpture, which is kept as side, height, front. */
        Vec3 mundo(Vec3 l, double cresce) {
            return em(l.x * cresce, l.z * cresce, l.y * cresce);
        }
    }

    private static final Quadro UNI = new Quadro(Vec3.ZERO, new Vec3(0, 0, 1), new Vec3(1, 0, 0));

    /** Where an eye looks, and the two directions across it: toward the middle of the head, and up. */
    private record Olho(Vec3 c, Vec3 e, Vec3 dentro, Vec3 cima) {
        Vec3 em(double x, double y, double z) {
            return c.add(dentro.scale(x)).add(cima.scale(y)).add(e.scale(z));
        }
    }

    /**
     * Head and arm roots as one body: one field, melted where they meet, and one mesh over it (surface nets), so there is
     * no second surface under the skin and no line where an arm begins. The sockets, folds and mosaic run over it, and
     * far along each root it has already become the arm's own glass, which is where the free tube takes over. It doesn't
     * move, so it is worked out once, at full size.
     */
    private static final class Escultura {
        /** The size of a cell of the field, and so of a pixel of the skin. */
        private static final double H = 0.2;
        /** How far along each arm the sculpture hands over to the free tube. */
        static final double[] SOLTA = new double[CAMINHOS.length];
        private static final double[][][] BOLAS = new double[DA_CABECA * 2][][];
        /** What the skin does at each height and angle around the head. */
        private static final double[][] RELEVO = new double[ANEIS + 1][GOMOS], LUZES = new double[ANEIS + 1][GOMOS],
                SOLTO = new double[ANEIS + 1][GOMOS];
        /** The mesh: corners, how each one breathes, whether the outline may pass through it. */
        static Vec3[] V, FOLEGO;
        static boolean[] LINHA;
        /** Its quads: four corners, outward normal, height on the head, light, how far it became arm, its cell. */
        static int[][] QUAD, CELA;
        static Vec3[] NORMAL;
        static double[] ALTO, TOM, FUNDE;
        /** Corners and quads either side of each edge. */
        static int[][] ARESTA;

        static {
            for (int b = 0; b < DA_CABECA; b++) {
                raiz(b);
            }
            Olho[] olhos = {olho(UNI, -1, 1), olho(UNI, 1, 1)};
            for (int k = 0; k <= ANEIS; k++) {
                for (int j = 0; j < GOMOS; j++) {
                    pele(k, j, (double) k / ANEIS, olhos);
                }
            }
            malha();
        }

        private static void raiz(int b) {
            double sai = 0;
            for (; sai < 0.7; sai += 0.015) {
                if (campoCabeca(caminho(UNI, b, 1, sai, 0, 1)) > 0) {
                    break;
                }
            }
            double fim = sai, andou = 0;
            Vec3 antes = caminho(UNI, b, 1, sai, 0, 1);
            while (andou < SOBRA && fim < 0.9) {
                fim += 0.005;
                Vec3 p = caminho(UNI, b, 1, fim, 0, 1);
                andou += p.distanceTo(antes);
                antes = p;
            }
            SOLTA[b] = fim;
            for (int lado = -1; lado <= 1; lado += 2) {
                List<double[]> bolas = new ArrayList<>();
                for (double u = Math.max(0, sai - 0.1); u <= fim + 1e-6; u += 0.008) {
                    Vec3 p = caminho(UNI, b, lado, u, 0, 1);
                    double r = 0.985 * grossura(b, u) * (1 + RAIZ * (1 - Corte.suave(sai - 0.02, fim, u)));
                    bolas.add(new double[] {p.x, p.y, p.z, r});
                }
                BOLAS[b * 2 + (lado + 1) / 2] = bolas.toArray(new double[0][]);
            }
        }

        /** A table's value at a height and angle of the head. */
        private static double tabela(double[][] t, double x, double an) {
            double a = Mth.clamp(x, 0, 1) * ANEIS, c = (an / (2 * Math.PI) + 1) % 1 * GOMOS;
            int k = Math.min((int) a, ANEIS - 1), j = (int) c % GOMOS, j2 = (j + 1) % GOMOS;
            double u = a - k, v = c - (int) c;
            return Mth.lerp(u, Mth.lerp(v, t[k][j], t[k][j2]), Mth.lerp(v, t[k + 1][j], t[k + 1][j2]));
        }

        private static double angulo(Vec3 p) {
            Vec3 d = p.subtract(centro(UNI, Mth.clamp(p.y / ALTURA, 0, 1), 1));
            return Math.atan2(d.z, d.x);
        }

        private static double campoCabeca(Vec3 p) {
            double x = Mth.clamp(p.y / ALTURA, 0, 1);
            Vec3 d = p.subtract(centro(UNI, x, 1));
            return Math.hypot(d.x, d.z) - raio(x) - tabela(RELEVO, x, Math.atan2(d.z, d.x)) + Math.max(0, p.y - ALTURA);
        }

        /** The lesser of two, rounded off where they are within {@code k} of each other: this is the melt. */
        private static double derrete(double a, double b, double k) {
            double h = Math.max(k - Math.abs(a - b), 0) / k;
            return Math.min(a, b) - h * h * k / 4;
        }

        private static void pele(int k, int j, double x, Olho[] olhos) {
            double an = 2 * Math.PI * j / GOMOS;
            Vec3 p = superficie(UNI, x, an, 1, 1);
            // low down the skin falls in folds, the drapes that become the arms
            double dobra = (1 - Corte.suave(0.08, 0.32, x)) * Math.cos(8 * an);
            double saia = 1 - Corte.suave(0, 0.14, x);
            double fora = 0.3 * plano(k, j) + (0.25 + 0.4 * saia) * dobra, luz = 0.8 * dobra, solto = 1;
            for (Olho o : olhos) {
                // the socket is carved out of the skin itself: a flat pit, a thick lip, a groove around it, the brow
                Vec3 d = p.subtract(o.c);
                double ex = d.dot(o.dentro) / ORBITA, ey = d.dot(o.cima) / ORBITA;
                if (d.dot(o.e) < -2 || ex * ex + ey * ey > 9) {
                    continue;
                }
                double rho = Math.pow(Math.pow(Math.abs(ex), 3.2) + Math.pow(Math.abs(ey), 3.2), 1 / 3.2);
                double fosso = 1 - Corte.suave(0.8, 1.02, rho), cima = Math.max(0, ey);
                solto = Math.min(solto, Corte.suave(1.5, 2.4, rho));
                double labio = Math.exp(-Math.pow((rho - 1.25) / 0.34, 2));
                double testa = Math.exp(-Math.pow((ey - 1.4) / 0.36, 2)) * (1 - Corte.suave(1.2, 2, Math.abs(ex)));
                fora += Math.max(0.32 * labio * (1 + 0.4 * cima), 0.3 * testa) - FUNDURA * fosso;
                luz += labio * (0.8 + 1.0 * cima) + 1.2 * testa - 5 * fosso - 0.7 * Math.exp(-Math.pow((rho - 1.72) / 0.3, 2));
            }
            RELEVO[k][j] = fora;
            LUZES[k][j] = luz;
            SOLTO[k][j] = solto;
        }

        private static double junta(Vec3 p) {
            return Corte.suave(0.3, 2.2, campoCabeca(p));
        }

        private static void malha() {
            // the box that holds it all
            double[] lo = {-5, -0.3, -ATRAS - 5}, hi = {5, ALTURA + 0.4, -ATRAS + 5};
            for (double[][] bolas : BOLAS) {
                for (double[] o : bolas) {
                    for (int e = 0; e < 3; e++) {
                        lo[e] = e == 1 ? lo[e] : Math.min(lo[e], o[e] - o[3] - 0.4);
                        hi[e] = Math.max(hi[e], o[e] + o[3] + 0.4);
                    }
                }
            }
            int nx = (int) Math.ceil((hi[0] - lo[0]) / H) + 1, ny = (int) Math.ceil((hi[1] - lo[1]) / H) + 1,
                    nz = (int) Math.ceil((hi[2] - lo[2]) / H) + 1;
            int passoY = nx, passoZ = nx * ny;
            float[] f = new float[nx * ny * nz], um = new float[f.length];
            // each arm on its own, then the arms into each other: their roots run together into a mantle
            java.util.Arrays.fill(f, 9);
            for (double[][] bolas : BOLAS) {
                java.util.Arrays.fill(um, 9);
                for (double[] o : bolas) {
                    double alcance = o[3] + 1.6;
                    int x0 = Math.max(0, (int) ((o[0] - alcance - lo[0]) / H)), x1 = Math.min(nx - 1, (int) ((o[0] + alcance - lo[0]) / H) + 1);
                    int y0 = Math.max(0, (int) ((o[1] - alcance - lo[1]) / H)), y1 = Math.min(ny - 1, (int) ((o[1] + alcance - lo[1]) / H) + 1);
                    int z0 = Math.max(0, (int) ((o[2] - alcance - lo[2]) / H)), z1 = Math.min(nz - 1, (int) ((o[2] + alcance - lo[2]) / H) + 1);
                    for (int z = z0; z <= z1; z++) {
                        for (int y = y0; y <= y1; y++) {
                            for (int x = x0; x <= x1; x++) {
                                double dx = lo[0] + x * H - o[0], dy = lo[1] + y * H - o[1], dz = lo[2] + z * H - o[2];
                                int i = x + y * passoY + z * passoZ;
                                um[i] = (float) Math.min(um[i], Math.sqrt(dx * dx + dy * dy + dz * dz) - o[3]);
                            }
                        }
                    }
                }
                for (int i = 0; i < f.length; i++) {
                    f[i] = (float) derrete(f[i], um[i], 0.9);
                }
            }
            // then the head, keeping the arms out of the sockets
            for (int z = 0; z < nz; z++) {
                for (int y = 0; y < ny; y++) {
                    for (int x = 0; x < nx; x++) {
                        int i = x + y * passoY + z * passoZ;
                        Vec3 p = new Vec3(lo[0] + x * H, lo[1] + y * H, lo[2] + z * H);
                        double cabeca = campoCabeca(p), perto = 1 - Corte.suave(0.3, 1.4, cabeca);
                        double braco = f[i] + 3 * perto * (1 - tabela(SOLTO, p.y / ALTURA, angulo(p)));
                        f[i] = (float) derrete(cabeca, braco, 1.3);
                    }
                }
            }
            // a corner in every cell the surface goes through, where it crosses the cell's edges on average
            int[] canto = new int[f.length];
            java.util.Arrays.fill(canto, -1);
            List<Vec3> vs = new ArrayList<>();
            int[][] pares = {{0, 1}, {2, 3}, {4, 5}, {6, 7}, {0, 2}, {1, 3}, {4, 6}, {5, 7}, {0, 4}, {1, 5}, {2, 6}, {3, 7}};
            for (int z = 0; z + 1 < nz; z++) {
                for (int y = 0; y + 1 < ny; y++) {
                    for (int x = 0; x + 1 < nx; x++) {
                        int i = x + y * passoY + z * passoZ;
                        double[] c = new double[8];
                        boolean dentro = false, fora = false;
                        for (int e = 0; e < 8; e++) {
                            c[e] = f[i + (e & 1) + ((e >> 1) & 1) * passoY + (e >> 2) * passoZ];
                            dentro |= c[e] < 0;
                            fora |= c[e] >= 0;
                        }
                        if (!dentro || !fora) {
                            continue;
                        }
                        double sx = 0, sy = 0, sz = 0;
                        int n = 0;
                        for (int[] a : pares) {
                            if ((c[a[0]] < 0) != (c[a[1]] < 0)) {
                                double k = c[a[0]] / (c[a[0]] - c[a[1]]);
                                sx += Mth.lerp(k, a[0] & 1, a[1] & 1);
                                sy += Mth.lerp(k, (a[0] >> 1) & 1, (a[1] >> 1) & 1);
                                sz += Mth.lerp(k, a[0] >> 2, a[1] >> 2);
                                n++;
                            }
                        }
                        canto[i] = vs.size();
                        vs.add(new Vec3(lo[0] + (x + sx / n) * H, lo[1] + (y + sy / n) * H, lo[2] + (z + sz / n) * H));
                    }
                }
            }
            // a quad across every grid line the surface cuts
            List<int[]> quads = new ArrayList<>(), celas = new ArrayList<>();
            int[][] eixos = {{1, passoY, passoZ}, {passoY, passoZ, 1}, {passoZ, 1, passoY}};
            for (int z = 1; z + 1 < nz; z++) {
                for (int y = 1; y + 1 < ny; y++) {
                    for (int x = 1; x + 1 < nx; x++) {
                        int i = x + y * passoY + z * passoZ;
                        for (int[] e : eixos) {
                            boolean aqui = f[i] < 0;
                            if (aqui == f[i + e[0]] < 0) {
                                continue;
                            }
                            int a = canto[i], b = canto[i - e[1]], c = canto[i - e[1] - e[2]], d = canto[i - e[2]];
                            if (a < 0 || b < 0 || c < 0 || d < 0) {
                                continue;
                            }
                            quads.add(aqui == (e[0] == 1 || e[0] == passoY || e[0] == passoZ) ? new int[] {a, b, c, d} : new int[] {d, c, b, a});
                            celas.add(new int[] {x, y, z});
                        }
                    }
                }
            }
            V = vs.toArray(new Vec3[0]);
            QUAD = quads.toArray(new int[0][]);
            CELA = celas.toArray(new int[0][]);
            for (int vez = 0; vez < 2; vez++) {
                alisa();
            }
            // what each quad and corner is
            int nq = QUAD.length;
            NORMAL = new Vec3[nq];
            ALTO = new double[nq];
            TOM = new double[nq];
            FUNDE = new double[nq];
            for (int i = 0; i < nq; i++) {
                int[] q = QUAD[i];
                Vec3 meio = V[q[0]].add(V[q[1]]).add(V[q[2]]).add(V[q[3]]).scale(0.25);
                Vec3 n = V[q[2]].subtract(V[q[0]]).cross(V[q[3]].subtract(V[q[1]]));
                // which way is out: where the field rises
                double sobe = 0.15;
                Vec3 g = n.lengthSqr() < 1e-12 ? new Vec3(0, 1, 0) : n.normalize();
                int[] ce = CELA[i];
                if (valor(f, lo, nx, ny, nz, meio.add(g.scale(sobe))) < valor(f, lo, nx, ny, nz, meio.subtract(g.scale(sobe)))) {
                    g = g.scale(-1);
                }
                NORMAL[i] = g;
                ALTO[i] = Mth.clamp(meio.y / ALTURA, 0, 1);
                TOM[i] = tabela(LUZES, ALTO[i], angulo(meio));
                FUNDE[i] = junta(meio);
            }
            FOLEGO = new Vec3[V.length];
            LINHA = new boolean[V.length];
            for (int i = 0; i < V.length; i++) {
                Vec3 p = V[i];
                double x = Mth.clamp(p.y / ALTURA, 0, 1), an = angulo(p), j = junta(p);
                FOLEGO[i] = new Vec3(Math.cos(an), 0, Math.sin(an)).scale(raio(x) * (1 - j));
                LINHA[i] = j < 0.2 && p.y > 1.5 && tabela(SOLTO, x, an) > 0.99;
            }
            java.util.Map<Long, Integer> visto = new java.util.HashMap<>();
            List<int[]> arestas = new ArrayList<>();
            for (int i = 0; i < nq; i++) {
                for (int e = 0; e < 4; e++) {
                    int a = QUAD[i][e], b = QUAD[i][(e + 1) % 4];
                    long chave = (long) Math.min(a, b) * V.length + Math.max(a, b);
                    Integer outro = visto.remove(chave);
                    if (outro == null) {
                        visto.put(chave, i);
                    } else {
                        arestas.add(new int[] {a, b, outro, i});
                    }
                }
            }
            ARESTA = arestas.toArray(new int[0][]);
        }

        /** The field at a point, from the nearest grid node. */
        private static float valor(float[] f, double[] lo, int nx, int ny, int nz, Vec3 p) {
            int x = Mth.clamp((int) Math.round((p.x - lo[0]) / H), 0, nx - 1), y = Mth.clamp((int) Math.round((p.y - lo[1]) / H), 0, ny - 1),
                    z = Mth.clamp((int) Math.round((p.z - lo[2]) / H), 0, nz - 1);
            return f[x + y * nx + z * nx * ny];
        }

        /** Takes the steps of the grid out of the skin: each corner halfway to the middle of its neighbours. */
        private static void alisa() {
            double[][] soma = new double[V.length][4];
            for (int[] q : QUAD) {
                for (int e = 0; e < 4; e++) {
                    int a = q[e];
                    for (int lado = 1; lado <= 3; lado += 2) {
                        Vec3 b = V[q[(e + lado) % 4]];
                        soma[a][0] += b.x;
                        soma[a][1] += b.y;
                        soma[a][2] += b.z;
                        soma[a][3]++;
                    }
                }
            }
            for (int i = 0; i < V.length; i++) {
                if (soma[i][3] > 0) {
                    V[i] = V[i].scale(0.5).add(new Vec3(soma[i][0], soma[i][1], soma[i][2]).scale(0.5 / soma[i][3]));
                }
            }
        }
    }

    private static Quadro quadro(Tentaculos.Golpe g, float pt) {
        Vec3 f = g.frente;
        return new Quadro(g.p.getPosition(pt), f, new Vec3(-f.z, 0, f.x));
    }

    private static Olho olho(Quadro q, int lado, double cresce) {
        double an = Math.PI / 2 - lado * OLHO_GIRO;
        Vec3 c = superficie(q, OLHO_X, an, cresce, 1);
        Vec3 e = q.s.scale(Math.cos(an)).add(q.f.scale(Math.sin(an))).add(0, -0.05, 0).normalize();
        Vec3 dentro = q.s.scale(-lado), cima = new Vec3(0, 1, 0);
        dentro = dentro.subtract(e.scale(dentro.dot(e))).normalize();
        cima = cima.subtract(e.scale(cima.dot(e))).normalize();
        // turned so its inner corner comes down: the anger
        double cs = Math.cos(RAIVA), sn = Math.sin(RAIVA);
        return new Olho(c, e, dentro.scale(cs).subtract(cima.scale(sn)), cima.scale(cs).add(dentro.scale(sn)));
    }

    private static Vec3 centro(Quadro q, double x, double cresce) {
        // the bottom juts forward, the dome falls back
        return q.em(0, (-ATRAS + 0.25 * (1 - x) * (1 - x) - 0.55 * x * x) * cresce, (BASE + ALTURA * x) * cresce);
    }

    private static Vec3 superficie(Quadro q, double x, double an, double cresce, double respira) {
        double r = raio(x) * cresce * respira;
        return centro(q, x, cresce).add(q.s.scale(Math.cos(an) * r)).add(q.f.scale(Math.sin(an) * r));
    }

    static void desenhar(MultiBufferSource.BufferSource fonte, Matrix4f m, Vec3 cam, Vec3 bl, Vec3 bu, Tentaculos.Golpe g,
            double t, float pt) {
        double forca = Corte.suave(0, SURGE - 2, t) * (1 - Corte.suave(g.fim - SOME, g.fim, t));
        if (forca <= 0.01) {
            return;
        }
        Quadro q = quadro(g, pt);
        double cresce = TAMANHO * Corte.suave(0, SURGE, t);
        // from behind the camera looks through its back, so it thins out
        double frente = cam.subtract(q.pe).dot(q.f);
        double traco = Corte.suave(-3, 0, frente), vista = 0.6 + 0.4 * traco, veu = forca * VEU;
        double aceso = forca * Corte.suave(SURGE - 3, SURGE + 2, t) * (0.88 + 0.12 * Math.sin(t * 0.5));
        Tentaculos.Tinta braco = TINTA.com(TINTA.corpo(), veu), corpo = TINTA.com(TINTA.corpo(), veu * vista);
        List<Vec3> brilhos = new ArrayList<>();
        List<Tentaculos.Anel[]> tubos = new ArrayList<>();
        List<Vec3[]> contorno = new ArrayList<>();
        // the glow on the ground goes before the body leaves its depth, or the body's shape is cut out of it
        chao(fonte.getBuffer(RenderType.lightning()), m, cam, q, forca);
        fonte.endBatch(RenderType.lightning());
        // first only the depth of the whole body, then its colour: only the layer nearest the eye shows, whatever lies
        // behind it inside the glass
        RenderSystem.colorMask(false, false, false, false);
        corpo(fonte.getBuffer(RenderType.debugQuads()), m, cam, q, cresce, braco, corpo, t, aceso, brilhos, tubos, contorno);
        fonte.endBatch(RenderType.debugQuads());
        RenderSystem.colorMask(true, true, true, true);
        brilhos.clear();
        tubos.clear();
        contorno.clear();
        VertexConsumer vc = fonte.getBuffer(RenderType.debugQuads());
        corpo(vc, m, cam, q, cresce, braco, corpo, t, aceso, brilhos, tubos, contorno);
        Vec3 meio = q.em(0, (-ATRAS - 0.3) * cresce, (BASE + ALTURA * 0.5) * cresce);
        Vec3 olhar = cam.subtract(meio).normalize();
        for (Vec3[] e : contorno) {
            Vec3 d0 = fora(e[0], meio, olhar).scale(0.06), d1 = fora(e[1], meio, olhar).scale(0.06);
            int a = (int) (235 * veu * traco);
            Tentaculos.vert(vc, m, cam, e[0], LUZ, a);
            Tentaculos.vert(vc, m, cam, e[1], LUZ, a);
            Tentaculos.vert(vc, m, cam, e[1].add(d1), LUZ, a);
            Tentaculos.vert(vc, m, cam, e[0].add(d0), LUZ, a);
        }
        faiscas(vc, m, cam, bl, bu, q, forca, t);
        fonte.endBatch(RenderType.debugQuads());

        VertexConsumer luz = fonte.getBuffer(RenderType.lightning());
        for (Tentaculos.Anel[] nos : tubos) {
            halo(luz, m, cam, nos, veu);
        }
        for (Vec3[] e : contorno) {
            Vec3 d0 = fora(e[0], meio, olhar).scale(0.75), d1 = fora(e[1], meio, olhar).scale(0.75);
            fita(luz, m, cam, e[0], e[1], e[1].add(d1), e[0].add(d0), (int) (60 * veu * traco));
        }
        for (int i = 0; i < brilhos.size(); i++) {
            double pisca = 0.5 + 0.5 * Math.sin(t * 0.5 + i * 1.7);
            brilho(luz, m, cam, bl, bu, brilhos.get(i), 0.1 + 0.1 * Tentaculos.hash(i, 8, 1), LUZ, (int) (255 * forca * pisca));
        }
        int a = (int) (255 * aceso);
        for (int lado = -1; lado <= 1; lado += 2) {
            Olho ol = olho(q, lado, cresce);
            if (ol.e.dot(cam.subtract(ol.c)) <= 0) {
                continue; // from inside the head, or behind it, its eyes look away
            }
            Vec3 o = ol.em(0, 0, 0.1);
            o = o.add(cam.subtract(o).normalize());
            clarao(luz, m, cam, bl, bu, o, 1.7 * cresce, OURO, a / 7);
            clarao(luz, m, cam, bl, bu, o, 0.7 * cresce, BRANCO, a / 6);
        }
        fonte.endBatch(RenderType.lightning());
    }

    private static void corpo(VertexConsumer vc, Matrix4f m, Vec3 cam, Quadro q, double cresce, Tentaculos.Tinta braco,
            Tentaculos.Tinta corpo, double t, double aceso, List<Vec3> brilhos, List<Tentaculos.Anel[]> tubos,
            List<Vec3[]> contorno) {
        for (int b = 0; b < CAMINHOS.length; b++) {
            for (int lado = -1; lado <= 1; lado += 2) {
                braco(vc, m, cam, q, b, lado, cresce, braco, t, brilhos, tubos);
            }
        }
        cabeca(vc, m, cam, q, cresce, corpo, braco, t, contorno);
        for (int lado = -1; lado <= 1; lado += 2) {
            Olho o = olho(q, lado, cresce);
            if (o.e.dot(cam.subtract(o.c)) > 0) {
                // as solid as the head from the start, or the depth it leaves is a hole to the world behind: it only lights up late
                globo(vc, m, cam, q, o, cresce, 1 + 0.02 * Math.sin(t * 0.25), (int) (255 * corpo.forca()),
                        aceso / Math.max(0.01, corpo.forca()));
            }
        }
    }

    private static void placa(VertexConsumer vc, Matrix4f m, Vec3 cam, Vec3 c, Vec3 l, Vec3 u, int cor, int a) {
        Tentaculos.vert(vc, m, cam, c.add(l).add(u), cor, a);
        Tentaculos.vert(vc, m, cam, c.subtract(l).add(u), cor, a);
        Tentaculos.vert(vc, m, cam, c.subtract(l).subtract(u), cor, a);
        Tentaculos.vert(vc, m, cam, c.add(l).subtract(u), cor, a);
    }

    /** Which way is out of the head at this point of its outline, seen from the camera. */
    private static Vec3 fora(Vec3 p, Vec3 meio, Vec3 olhar) {
        Vec3 d = p.subtract(meio);
        return d.subtract(olhar.scale(d.dot(olhar))).normalize();
    }

    /** A round light facing the camera, gone at its edge. */
    private static void clarao(VertexConsumer luz, Matrix4f m, Vec3 cam, Vec3 bl, Vec3 bu, Vec3 c, double r, int cor, int a) {
        int fatias = 20;
        for (int i = 0; i < fatias; i++) {
            double a0 = 2 * Math.PI * i / fatias, a1 = 2 * Math.PI * (i + 1) / fatias;
            Vec3 p0 = c.add(bl.scale(Math.cos(a0) * r)).add(bu.scale(Math.sin(a0) * r));
            Vec3 p1 = c.add(bl.scale(Math.cos(a1) * r)).add(bu.scale(Math.sin(a1) * r));
            Tentaculos.vert(luz, m, cam, c, cor, a);
            Tentaculos.vert(luz, m, cam, p0, cor, 0);
            Tentaculos.vert(luz, m, cam, p1, cor, 0);
            Tentaculos.vert(luz, m, cam, c, cor, a);
            Tentaculos.vert(luz, m, cam, c, cor, a);
            Tentaculos.vert(luz, m, cam, p1, cor, 0);
            Tentaculos.vert(luz, m, cam, p0, cor, 0);
            Tentaculos.vert(luz, m, cam, c, cor, a);
        }
    }

    /** A little four-pointed star, always facing the camera. */
    private static void brilho(VertexConsumer vc, Matrix4f m, Vec3 cam, Vec3 bl, Vec3 bu, Vec3 c, double r, int cor, int a) {
        placa(vc, m, cam, c, bl.scale(r), bu.scale(r * 0.16), cor, a);
        placa(vc, m, cam, c, bl.scale(r * 0.16), bu.scale(r), cor, a);
        placa(vc, m, cam, c, bl.scale(r * 0.36), bu.scale(r * 0.36), cor, a);
    }

    /** Water thrown up where the arms touch the ground. */
    static void efeitos(Minecraft mc, Tentaculos.Golpe g, double t) {
        if (t < SURGE || t > g.fim - SOME) {
            return;
        }
        Quadro q = quadro(g, 1);
        for (int[] b : CONTATO) {
            double[] ponta = CAMINHOS[b[0]][b[1]];
            for (int lado = -1; lado <= 1; lado += 2) {
                Vec3 o = q.em(lado * ponta[0] * TAMANHO, ponta[1] * TAMANHO, 0.1);
                mc.level.addParticle(ParticleTypes.SPLASH, o.x, o.y, o.z, 0, 0.2, 0);
            }
        }
    }

    private static Vec3 curva(double[][] c, double u) {
        double x = u * (c.length - 1);
        int i = Math.min((int) x, c.length - 2);
        double k = x - i;
        double[] a = c[Math.max(i - 1, 0)], b = c[i], d = c[i + 1], e = c[Math.min(i + 2, c.length - 1)];
        return new Vec3(catmull(a[0], b[0], d[0], e[0], k), catmull(a[1], b[1], d[1], e[1], k), catmull(a[2], b[2], d[2], e[2], k));
    }

    private static double catmull(double a, double b, double c, double d, double k) {
        return 0.5 * (2 * b + (c - a) * k + (2 * a - 5 * b + 4 * c - d) * k * k + (3 * b - a - 3 * c + d) * k * k * k);
    }

    private static Vec3 caminho(Quadro q, int b, int lado, double u, double balanca, double cresce) {
        Vec3 p = curva(CAMINHOS[b], u);
        double raiz = Math.pow(Math.max(0, 1 - 3 * u), 2);
        return q.em(cresce * lado * (p.x + balanca * 0.7 + ABRE * raiz), cresce * (p.y - RECUO * raiz),
                cresce * (p.z + balanca - DESCE * raiz));
    }

    private static double grossura(int b, double u) {
        return GROSSURA[b] * Math.pow(1 - u, 0.6) + 0.05;
    }

    /** One arm, laid along its path and handed to the attack's tentacle body, suckers on the inside of its curves. */
    private static void braco(VertexConsumer vc, Matrix4f m, Vec3 cam, Quadro q, int b, int lado, double cresce,
            Tentaculos.Tinta ti, double t, List<Vec3> brilhos, List<Tentaculos.Anel[]> tubos) {
        double[][] c = CAMINHOS[b];
        int total = (c.length - 1) * POR_TRECHO;
        int n = Math.max(2, (int) (total * cresce / TAMANHO));
        double fase = 6.28 * Tentaculos.hash(b, lado + 2, 4);
        Vec3[] centro = new Vec3[n + 1];
        double[] r = new double[n + 1];
        double solta = Escultura.SOLTA[b];
        for (int k = 0; k <= n; k++) {
            double u = (double) k / total;
            // still at the sculpture, free further along
            double livre = Corte.suave(solta, solta + 0.2, u);
            centro[k] = caminho(q, b, lado, u, 0.24 * u * Math.sin(u * 5 + t * 0.14 + fase) * livre, cresce);
            // it swells in steps, the chunks along the arm
            double degrau = 1 + 0.14 * (Tentaculos.hash(k / 3, b, lado + 2) - 0.5) * livre;
            r[k] = grossura(b, u) * degrau * (0.86 + 0.14 * Corte.suave(solta - 0.1, solta + 0.02, u)) * cresce;
        }
        int k0 = Math.max(1, (int) (solta * total) - 3);
        if (n <= k0 + 1) {
            return;
        }
        Vec3 antes = new Vec3(0, 1, 0);
        Tentaculos.Anel[] nos = new Tentaculos.Anel[n + 1 - k0];
        for (int k = k0; k <= n; k++) {
            Vec3 tg = centro[Math.min(k + 1, n)].subtract(centro[Math.max(k - 1, 0)]).normalize();
            // carried along from the ring before, so the arm doesn't twist in its bends
            Vec3 a = antes.subtract(tg.scale(antes.dot(tg)));
            a = a.lengthSqr() < 1e-4 ? q.f : a.normalize();
            antes = a;
            nos[k - k0] = new Tentaculos.Anel(centro[k], tg.cross(a), a.scale(-1), r[k], k * 0.5);
            if (Tentaculos.hash(k, b, lado + 70) > 0.5) {
                brilhos.add(nos[k - k0].em(6.28 * Tentaculos.hash(k, b, lado + 71), 1.04));
            }
        }
        Tentaculos.tubo(vc, m, cam, nos, q.pe.y, 40 + 3 * b + lado, ti, 1.25, 4);
        tubos.add(nos);
    }

    /** The soft light around an arm: a ribbon at each edge, fading out. */
    private static void halo(VertexConsumer luz, Matrix4f m, Vec3 cam, Tentaculos.Anel[] nos, double forca) {
        int a = (int) (60 * forca), n = nos.length;
        Vec3[] s = new Vec3[n];
        for (int k = 0; k < n; k++) {
            Vec3 tg = nos[Math.min(k + 1, n - 1)].c().subtract(nos[Math.max(k - 1, 0)].c());
            s[k] = tg.cross(cam.subtract(nos[k].c())).normalize();
        }
        for (int k = 0; k + 1 < n; k++) {
            Vec3 c0 = nos[k].c(), c1 = nos[k + 1].c();
            double w0 = nos[k].w(), w1 = nos[k + 1].w();
            for (int lado = -1; lado <= 1; lado += 2) {
                Vec3 p0 = c0.add(s[k].scale(lado * w0 * 0.85)), p1 = c1.add(s[k + 1].scale(lado * w1 * 0.85));
                Vec3 o0 = c0.add(s[k].scale(lado * (w0 + 0.32))), o1 = c1.add(s[k + 1].scale(lado * (w1 + 0.32)));
                fita(luz, m, cam, p0, p1, o1, o0, a);
            }
        }
    }

    /** A quad seen from both sides, bright on the first two corners and gone on the others. */
    private static void fita(VertexConsumer luz, Matrix4f m, Vec3 cam, Vec3 a, Vec3 b, Vec3 c, Vec3 d, int alfa) {
        Tentaculos.vert(luz, m, cam, a, OURO, alfa);
        Tentaculos.vert(luz, m, cam, b, OURO, alfa);
        Tentaculos.vert(luz, m, cam, c, OURO, 0);
        Tentaculos.vert(luz, m, cam, d, OURO, 0);
        Tentaculos.vert(luz, m, cam, d, OURO, 0);
        Tentaculos.vert(luz, m, cam, c, OURO, 0);
        Tentaculos.vert(luz, m, cam, b, OURO, alfa);
        Tentaculos.vert(luz, m, cam, a, OURO, alfa);
    }

    private static double raio(double x) {
        for (int i = 0; i + 1 < PERFIL.length; i++) {
            if (x <= PERFIL[i + 1][0]) {
                double k = (x - PERFIL[i][0]) / (PERFIL[i + 1][0] - PERFIL[i][0]);
                return PERFIL[i][1] + (PERFIL[i + 1][1] - PERFIL[i][1]) * k;
            }
        }
        return PERFIL[PERFIL.length - 1][1];
    }

    /** A bump of the broad planes the head is cut into: it goes from one corner of a coarse grid to the next. */
    private static double plano(double k, double j) {
        double passo = 9;
        int a = (int) (k / passo), b = (int) (j / passo), voltas = (int) (GOMOS / passo);
        double u = k / passo - a, v = j / passo - b;
        double h0 = Mth.lerp(v, Tentaculos.hash(a, b % voltas, 61), Tentaculos.hash(a, (b + 1) % voltas, 61));
        double h1 = Mth.lerp(v, Tentaculos.hash(a + 1, b % voltas, 61), Tentaculos.hash(a + 1, (b + 1) % voltas, 61));
        return Mth.lerp(u, h0, h1) - 0.5;
    }

    private static void cabeca(VertexConsumer vc, Matrix4f m, Vec3 cam, Quadro q, double cresce, Tentaculos.Tinta ti,
            Tentaculos.Tinta braco, double t, List<Vec3[]> contorno) {
        double folego = 0.02 * Math.sin(t * 0.25);
        Vec3[] v = new Vec3[Escultura.V.length];
        for (int i = 0; i < v.length; i++) {
            v[i] = q.mundo(Escultura.V[i].add(Escultura.FOLEGO[i].scale(folego)), cresce);
        }
        boolean[] ve = new boolean[Escultura.QUAD.length];
        for (int i = 0; i < ve.length; i++) {
            ve[i] = retalho(vc, m, cam, q, v, i, ti, braco);
        }
        // where what is seen meets what is not: the outline
        for (int[] e : Escultura.ARESTA) {
            if (ve[e[2]] != ve[e[3]] && Escultura.LINHA[e[0]] && Escultura.LINHA[e[1]]) {
                contorno.add(new Vec3[] {v[e[0]], v[e[1]]});
            }
        }
    }

    /**
     * One pixel of the skin: patches of yellows, brighter up the dome, on what looks up and at the
     * rim, turning into the arm's own glass along the root. Says if it faces the camera.
     */
    private static boolean retalho(VertexConsumer vc, Matrix4f m, Vec3 cam, Quadro q, Vec3[] v, int i, Tentaculos.Tinta ti,
            Tentaculos.Tinta braco) {
        int[] c = Escultura.QUAD[i], cela = Escultura.CELA[i];
        Vec3 a = v[c[0]], b = v[c[1]], d = v[c[2]], e = v[c[3]], l = Escultura.NORMAL[i];
        Vec3 meio = a.add(d).scale(0.5);
        Vec3 n = q.s.scale(l.x).add(q.f.scale(l.z)).add(0, l.y, 0);
        // its inside is drawn too: from outside the depth pass hides it, from inside it is the veil all around the camera
        double olha = n.dot(cam.subtract(meio).normalize());
        boolean ve = olha > 0;
        olha = Math.abs(olha);
        double borda = 1 - olha, x = Escultura.ALTO[i], junta = Escultura.FUNDE[i];
        // from inside it is only a golden tint: no sockets, and light enough to see the world through
        double tom = ve ? Escultura.TOM[i] : Math.max(0, Escultura.TOM[i]) + 2;
        int r = cela[1], k = cela[0] * 31 + cela[2];
        // see-through low down, solid gold on the dome and in the sockets
        double corpo = tom < -2.5 ? 0.97 : 0.8 + 0.15 * Corte.suave(0.15, 0.55, x);
        // the same everywhere: skin fading near the camera still writes depth, and that shows as a hole
        double alfa = 255 * ti.forca() * Math.min(1, corpo + 0.45 * borda * borda) * (ve ? 1 : DENTRO);
        double luz = 1.8 + 3.4 * Corte.suave(0.25, 0.7, x) + n.y + 1.2 * olha + 0.9 * (Tentaculos.hash(r, k, 60) - 0.5)
                + 2.5 * borda * borda + tom;
        double h = 0.5 * Tentaculos.hash(r / 4, cela[0] / 3 * 31 + cela[2] / 3, 51)
                + 0.3 * Tentaculos.hash(r / 2, cela[0] / 2 * 31 + cela[2] / 2, 52) + 0.2 * Tentaculos.hash(r, k, 53);
        int cor = PELE[Mth.clamp((int) Math.round(luz + 3.8 * (h - 0.5)), 0, PELE.length - 1)];
        if (junta > 0.01) {
            // toward the arm the skin turns into the arm's own glass
            int vidro = Tentaculos.pele(TINTA, 44, r, k, n.y, n.y, 0.2);
            cor = Tentaculos.mistura(cor, Tentaculos.mistura(vidro, TINTA.brilho(), 0.85 * borda * borda), junta);
            alfa = Mth.lerp(junta, alfa, braco.alfa(cam, meio, borda));
        }
        Tentaculos.vert(vc, m, cam, a, cor, (int) alfa);
        Tentaculos.vert(vc, m, cam, b, cor, (int) alfa);
        Tentaculos.vert(vc, m, cam, d, cor, (int) alfa);
        Tentaculos.vert(vc, m, cam, e, cor, (int) alfa);
        return ve;
    }

    /**
     * The eye, a sheet of pixels lying on the floor of its socket and bending with the head: dark at the edge, the
     * white bulging out of it, the slit, and the shadow of the brow cutting across the top.
     */
    private static void globo(VertexConsumer vc, Matrix4f m, Vec3 cam, Quadro q, Olho o, double cresce, double respira, int a,
            double acesa) {
        int n = 12;
        Vec3[][] p = new Vec3[2 * n + 1][2 * n + 1];
        for (int i = 0; i <= 2 * n; i++) {
            for (int j = 0; j <= 2 * n; j++) {
                double ex = (double) (i - n) / n, ey = (double) (j - n) / n;
                Vec3 plano = o.em(ex * ORBITA * cresce, ey * ORBITA * cresce, 0);
                double x = Mth.clamp((plano.y - q.pe.y - BASE * cresce) / (ALTURA * cresce), 0, 1);
                Vec3 r = plano.subtract(centro(q, x, cresce));
                double an = Math.atan2(r.dot(q.f), r.dot(q.s));
                Vec3 dir = q.s.scale(Math.cos(an)).add(q.f.scale(Math.sin(an)));
                double bojo = 0.2 * Math.sqrt(Math.max(0, 1 - (ex * ex + ey * ey) / 0.7));
                double sobre = 0.3 * plano(x * ANEIS, (an / (2 * Math.PI) + 1) % 1 * GOMOS) - FUNDURA + 0.07 + bojo;
                p[i][j] = superficie(q, x, an, cresce, respira).add(dir.scale(sobre * cresce));
            }
        }
        for (int i = 0; i < 2 * n; i++) {
            for (int j = 0; j < 2 * n; j++) {
                double ex = (i + 0.5 - n) / n, ey = (j + 0.5 - n) / n;
                double rho = Math.pow(Math.pow(Math.abs(ex), 3.2) + Math.pow(Math.abs(ey), 3.2), 1 / 3.2);
                if (rho > 0.86) {
                    continue;
                }
                int cor = rho < 0.6 ? BRANCO : rho < 0.68 ? 0xFFF0B0 : rho < 0.76 ? 0xB8983A : FUNDO;
                if (ey > 0.2 || ey < -0.66) {
                    cor = FUNDO;
                } else {
                    // the slit stands upright whatever the slant of the eye
                    double cs = Math.cos(0.72 * RAIVA), sn = Math.sin(0.72 * RAIVA), px = ex * cs + ey * sn, py = ey * cs - ex * sn;
                    if (Math.abs(px - OLHAR) < 0.13 * (1 - py * py / 0.45)) {
                        cor = PUPILA;
                    }
                }
                cor = Tentaculos.mistura(FUNDO, cor, Mth.clamp(acesa, 0, 1));
                Tentaculos.vert(vc, m, cam, p[i][j], cor, a);
                Tentaculos.vert(vc, m, cam, p[i + 1][j], cor, a);
                Tentaculos.vert(vc, m, cam, p[i + 1][j + 1], cor, a);
                Tentaculos.vert(vc, m, cam, p[i][j + 1], cor, a);
            }
        }
    }

    private static void chao(VertexConsumer vc, Matrix4f m, Vec3 cam, Quadro q, double forca) {
        int fatias = 24;
        Vec3 c = q.pe.add(0, 0.05, 0);
        int a = (int) (110 * forca);
        for (int i = 0; i < fatias; i++) {
            double a1 = 2 * Math.PI * i / fatias, a2 = 2 * Math.PI * (i + 1) / fatias;
            Vec3 p = c.add(Math.cos(a1) * 9, 0, Math.sin(a1) * 9), r = c.add(Math.cos(a2) * 9, 0, Math.sin(a2) * 9);
            Tentaculos.vert(vc, m, cam, c, OURO, a);
            Tentaculos.vert(vc, m, cam, r, OURO, 0);
            Tentaculos.vert(vc, m, cam, p, OURO, 0);
            Tentaculos.vert(vc, m, cam, c, OURO, a);
            Tentaculos.vert(vc, m, cam, c, OURO, a);
            Tentaculos.vert(vc, m, cam, p, OURO, 0);
            Tentaculos.vert(vc, m, cam, r, OURO, 0);
            Tentaculos.vert(vc, m, cam, c, OURO, a);
        }
    }

    private static void faiscas(VertexConsumer vc, Matrix4f m, Vec3 cam, Vec3 bl, Vec3 bu, Quadro q, double forca, double t) {
        for (int i = 0; i < 130; i++) {
            double ang = 6.28 * Tentaculos.hash(i, 5, 1), dist = 2 + 6 * Tentaculos.hash(i, 5, 2);
            double sobe = (7.5 * Tentaculos.hash(i, 5, 3) + t * (0.05 + 0.05 * Tentaculos.hash(i, 5, 4))) % 7.5;
            double pisca = 0.5 + 0.5 * Math.sin(t * 0.6 + i * 2.1);
            Vec3 o = q.pe.add(Math.cos(ang) * dist, sobe, Math.sin(ang) * dist).subtract(q.f.scale(1.2));
            int cor = i % 3 == 0 ? BRANCO : RAMPA[7], a = (int) (245 * forca * pisca);
            if (i % 4 == 0) {
                brilho(vc, m, cam, bl, bu, o, 0.13 + 0.1 * Tentaculos.hash(i, 5, 5), cor, a);
            } else {
                placa(vc, m, cam, o, bl.scale(0.045), bu.scale(0.045), cor, a);
            }
        }
    }
}
