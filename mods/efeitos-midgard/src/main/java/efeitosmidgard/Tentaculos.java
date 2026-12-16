package efeitosmidgard;

import cpmhotkeys.autoridade.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Tentaculos: the mestre crouches and puts a hand on the ground, and one of three things answers. In the line a row of
 * tentacles twice a player's height bursts out one after another from in front of him up to Terremoto's reach; in
 * "emergir" a single big one comes up right under the target with Midgard's Golpear; in "onda" a wall of water comes
 * out of the ground and runs to that same reach with Terremoto, sinking back before it ends. The tentacles bring a
 * golden Kraken around him (AuraKraken), the wave is OndaAgua. All of it is drawn here (no Emotecraft emote): players
 * without the mod see only the real spells.
 */
public final class Tentaculos {
    /** Terremoto's reach on the server. */
    static final double ALCANCE = 19;
    /** Timeline, in ticks: arm up, Terremoto, first tentacle, then one every PASSO; each rises, stays, sinks. */
    static final double T_ERGUE = 4, T_TERREMOTO = 4, T_PRIMEIRO = 4, PASSO = 1.3, SOBE = 4, FICA = 6, DESCE = 7;
    /** Spacing of the tentacles along the line, in blocks, and the most there are. */
    private static final double ESPACO = 1.9;
    private static final int MAX = 9;
    /** Emergir: when the flash under the target ends and the tentacle comes up; how long the crouch outlasts it. */
    private static final double T_SOB = 4, FOLGA_SOB = 10;
    /** Emergir: Golpear goes with the tentacle halfway up, and the aim stays this long after it for the server. */
    /** How long the spell may wait for the server's list; the move itself never waits for it. */
    private static final double DESISTE = 120;
    /** How long the move waits for the server's list before going anyway. */
    private static final long SEM_LISTA_MS = 3_000;
    /** The mestre's last move, over on screen, with its spell still to finish. */
    private static Golpe resto;
    private static final double T_GOLPEAR = T_SOB + SOBE * 0.6, SOLTA_MIRA = 40;

    /** The three moves; they share the order, the crouch and the casting. */
    enum Modo {
        LINHA, SOB, ONDA;

        boolean kraken() {
            return this != ONDA;
        }

        String magia() {
            return this == SOB ? "golpear" : "terremoto";
        }

        String nome() {
            return this == SOB ? "Golpear" : "Terremoto";
        }

        double quando() {
            return this == SOB ? T_GOLPEAR : T_TERREMOTO;
        }
    }

    private static Golpe atual;
    /** The mestre's move waiting for the server's list, so the spell lands with the picture. */
    private static Modo esperaModo;
    private static Entity esperaAlvo;
    private static long esperaF;
    private static boolean esperaOlhou;

    private Tentaculos() {}

    // ---------- mestre ----------

    /** The panel's Tentaculos: an area skill, so it goes at once, straight ahead to its full reach. */
    static void aplicar() {
        area(Modo.LINHA);
    }

    /** The wave: the same reach as the line, with the same spell. */
    static void aplicarOnda() {
        area(Modo.ONDA);
    }

    private static void area(Modo modo) {
        LocalPlayer eu = Minecraft.getInstance().player;
        if (eu != null && livre()) {
            lancar(null, modo);
        }
    }

    /** The tentacle under the target, on the living thing in the crosshair. */
    static void aplicarSob() {
        LocalPlayer eu = Minecraft.getInstance().player;
        if (eu == null || !livre()) {
            return;
        }
        Entity alvo = Mestre.vivoNaMira();
        if (alvo == null) {
            Mestre.mensagem(Component.translatable("message.cpmhotkeys.tentaculos.sem_mira"));
            return;
        }
        double d = eu.getEyePosition().distanceTo(peito(alvo));
        if (d > Corte.ALCANCE) {
            Mestre.mensagem(Component.translatable("message.cpmhotkeys.emergir.longe", String.format("%.1f", d)));
            return;
        }
        lancar(alvo, Modo.SOB);
    }

    private static boolean livre() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return false;
        }
        if (esperaModo != null || (atual != null && atual.local && !atual.acabou())) {
            Mestre.mensagem(Component.translatable("message.cpmhotkeys.tentaculos.ocupado"));
            return false;
        }
        return true;
    }

    /** F now, from the tick, and the move when the list is there, so the spell lands with it. */
    private static void lancar(Entity alvo, Modo modo) {
        Minecraft.getInstance().setScreen(null);
        if (Recargas.avisar(modo.nome())) {
            return;
        }
        esperaModo = modo;
        esperaAlvo = alvo;
        esperaF = 0;
        esperaOlhou = false;
    }

    private static void tickEspera(Minecraft mc) {
        LocalPlayer eu = mc.player;
        Entity alvo = esperaAlvo;
        if (eu == null || mc.level == null || (alvo != null && alvo.isRemoved())) {
            if (esperaF != 0 && eu != null) {
                tecla(mc.options.keySwapOffhand); // nothing to cast any more
            }
            esperaModo = null;
            return;
        }
        if (!esperaOlhou) {
            esperaOlhou = true;
            if (!Skills.aberta(1_200)) {
                tecla(mc.options.keySwapOffhand);
                esperaF = System.currentTimeMillis();
            }
        }
        if (esperaF == 0 || (Skills.vistaDepois(esperaF) && Skills.slot(esperaModo.magia()) >= 0)
                || System.currentTimeMillis() - esperaF > SEM_LISTA_MS) {
            Modo modo = esperaModo;
            esperaModo = null;
            if (Recargas.avisar(modo.nome())) { // a cooldown only this list told about
                if (esperaF != 0) {
                    tecla(mc.options.keySwapOffhand);
                }
                return;
            }
            partir(eu, alvo, modo, esperaF);
        }
    }

    /** The list is there: the move starts here and on everyone's screen, from where things are now. */
    private static void partir(LocalPlayer eu, Entity alvo, Modo modo, long fMs) {
        Vec3 t = alvo != null ? alvo.position() : aFrente(eu);
        Golpe g = new Golpe(eu, alvo, eu.position(), t, modo);
        g.local = true;
        g.magias = true;
        g.olhou = true;
        g.ligouF = fMs != 0;
        g.fMs = fMs;
        iniciar(g);
        Vec3 a = eu.position();
        Mestre.ordem("tentaculos", Mestre.visiveis(), o -> {
            o.addProperty("mestre", eu.getUUID().toString());
            o.addProperty("nome", eu.getGameProfile().getName());
            // with no target, a UUID no one has, so older clients also just use the point
            o.addProperty("alvo", (alvo != null ? alvo.getUUID() : new UUID(0, 0)).toString());
            if (alvo != null) {
                o.addProperty("alvoN", alvo.getId());
            }
            o.addProperty("modo", modo.name());
            o.addProperty("ax", a.x);
            o.addProperty("ay", a.y);
            o.addProperty("az", a.z);
            o.addProperty("tx", t.x);
            o.addProperty("ty", t.y);
            o.addProperty("tz", t.z);
        }, false);
    }

    /** The end of the line: Terremoto's full reach straight ahead, whatever the crosshair is on. */
    private static Vec3 aFrente(LocalPlayer eu) {
        Vec3 v = eu.getLookAngle();
        Vec3 h = new Vec3(v.x, 0, v.z);
        h = h.lengthSqr() < 1e-6 ? Vec3.directionFromRotation(0, eu.getYRot()) : h.normalize();
        return eu.position().add(h.scale(ALCANCE));
    }

    private static void tecla(KeyMapping k) {
        KeyMapping.click(cpmhotkeys.autoridade.Plataforma.tecla(k));
    }

    private static Vec3 peito(Entity e) {
        return e.position().add(0, e.getBbHeight() * 0.6, 0);
    }

    // ---------- every client ----------

    /** The "tentaculos" order. */
    static void receber(JsonObject o) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        try {
            Player m = mc.level.getPlayerByUUID(UUID.fromString(o.get("mestre").getAsString()));
            if (m == null && o.has("nome")) {
                for (Player p : mc.level.players()) {
                    if (p.getGameProfile().getName().equalsIgnoreCase(o.get("nome").getAsString())) {
                        m = p;
                    }
                }
            }
            Vec3 a = new Vec3(o.get("ax").getAsDouble(), o.get("ay").getAsDouble(), o.get("az").getAsDouble());
            Vec3 t = new Vec3(o.get("tx").getAsDouble(), o.get("ty").getAsDouble(), o.get("tz").getAsDouble());
            Entity alvo = mc.level.getPlayerByUUID(UUID.fromString(o.get("alvo").getAsString()));
            if (alvo == null && o.has("alvoN")) {
                Entity e = mc.level.getEntity(o.get("alvoN").getAsInt());
                alvo = e != null && e.getUUID().toString().equals(o.get("alvo").getAsString()) ? e : null;
            }
            if (!(m instanceof AbstractClientPlayer mestre)) {
                Rede.LOG.info("Tentaculos de um mestre fora de vista");
                return;
            }
            if (Corte.longe(mc, mestre)) {
                return;
            }
            if (m == mc.player && atual != null && atual.local) {
                Rede.LOG.info("Tentaculos: ordem propria ignorada");
                return; // our own order coming back must not take the spell's gesture away
            }
            Modo modo = o.has("modo") ? Modo.valueOf(o.get("modo").getAsString()) : Modo.LINHA;
            iniciar(new Golpe(mestre, alvo, m.position().distanceTo(a) < 3 ? m.position() : a,
                    alvo != null ? alvo.position() : t, modo));
        } catch (RuntimeException e) {
            Rede.LOG.warn("Tentaculos invalido: {}", o, e);
        }
    }

    private static void iniciar(Golpe g) {
        if (atual != null && Corte.ANIMADOR) {
            TentaculoAnim.parar(atual.p);
        }
        atual = g;
        if (Corte.ANIMADOR) {
            TentaculoAnim.tocar(g.p, g);
        }
    }

    /** END tick. */
    public static void tick(Minecraft mc) {
        if (esperaModo != null) {
            tickEspera(mc);
        }
        if (resto != null) {
            tickResto(mc);
        }
        Golpe g = atual;
        if (g == null) {
            return;
        }
        if (mc.level == null || g.p.isRemoved()) {
            atual = null;
            return;
        }
        double t = g.tempo();
        if (g.local && mc.player != null) {
            if (g.magias && !g.lancou) {
                magia(mc, g, t);
            }
        }
        g.efeitos(mc);
        if (t > g.fim + 1) {
            if (g.local && g.magias) {
                resto = g; // the spell outlasts the picture if the list was late
            }
            atual = null;
        }
    }

    /** After the move, what is still to go: the spell, then spell mode back off. */
    private static void tickResto(Minecraft mc) {
        Golpe g = resto;
        if (mc.level == null || mc.player == null || g.p.isRemoved()) {
            resto = null;
            return;
        }
        double t = g.tempo();
        boolean mira = g.modo == Modo.SOB && g.alvo != null && !g.alvo.isRemoved();
        if (mira) {
            Corte.travar(mc.player, g.alvoPeito());
        }
        if (!g.lancou) {
            magia(mc, g, t);
        } else if (t > g.lancouEm + (mira ? SOLTA_MIRA : 8)) {
            if (g.ligouF && Skills.vistaDepois(g.fMs)) {
                tecla(mc.options.keySwapOffhand); // spell mode back off, as it was
            }
            resto = null;
        }
    }

    /**
     * Spell mode comes on during the gesture, from the tick and never from a screen's click: one F at most, a second one
     * would close it. Then the number the server gave, pressed, as soon as the list is there.
     */
    private static void magia(Minecraft mc, Golpe g, double t) {
        if (!g.olhou) {
            g.olhou = true;
            if (!Skills.aberta(1_200)) {
                ligar(mc, g, System.currentTimeMillis());
            }
        }
        double quando = g.modo.quando();
        if (t < quando) {
            return;
        }
        int s = Skills.slot(g.modo.magia());
        if (s >= 0 && (!g.ligouF || Skills.vistaDepois(g.fMs))) {
            tecla(mc.options.keyHotbarSlots[s]);
            g.lancou = true;
            g.lancouEm = t;
            Rede.LOG.info("Tentaculos: {} (slot {}) em t={}", g.modo.nome(), s + 1, String.format("%.1f", t));
        } else if (t > quando + DESISTE) {
            g.lancou = true;
            g.lancouEm = t;
            Rede.LOG.info("Tentaculos: {} nao saiu, slot {}, F {}, lista: {}", g.modo.nome(), s + 1, g.ligouF,
                    Skills.lista());
            Mestre.mensagem(Component.translatable("message.cpmhotkeys.tentaculos.sem_magia", g.modo.nome()));
        }
    }

    private static void ligar(Minecraft mc, Golpe g, long agora) {
        tecla(mc.options.keySwapOffhand);
        g.ligouF = true;
        g.fMs = agora;
    }

    /** Emergir only: Golpear hits what the crosshair is on, so the aim stays on the target until it has gone. */
    static boolean travado() {
        return miraTravada() != null;
    }

    /** Where the aim is held, or null when it is free. */
    static Vec3 miraTravada() {
        return segura(atual) ? atual.alvoPeito() : segura(resto) ? resto.alvoPeito() : null;
    }

    private static boolean segura(Golpe g) {
        return g != null && g.local && g.magias && g.modo == Modo.SOB && g.alvo != null && !g.alvo.isRemoved()
                && (!g.lancou || g.tempo() < g.lancouEm + SOLTA_MIRA);
    }

    static void testar(Entity alvo) {
        Minecraft mc = Minecraft.getInstance();
        Golpe g = new Golpe(mc.player, alvo, mc.player.position(), alvo.position(), Modo.valueOf(System.getProperty("autoridade.teste.tentmodo", "LINHA")));
        g.local = true;
        iniciar(g);
    }

    static Golpe atual() {
        return atual;
    }

    // ---------- the gesture ----------

    /** One tentacle: where it comes up, how big, when. */
    static final class Tent {
        Vec3 base;
        final Vec3 f;
        final double escala, inicio, fase;
        boolean saiu, desceu, bateu;
        double lado = 1;

        Tent(Vec3 base, Vec3 f, double escala, double inicio, double fase) {
            this.base = base;
            this.f = f;
            this.escala = escala;
            this.inicio = inicio;
            this.fase = fase;
        }

        boolean visivel(double t) {
            return t > inicio && t < inicio + SOBE + FICA + DESCE;
        }
    }

    static final class Golpe {
        final AbstractClientPlayer p;
        final Entity alvo;
        final long inicio = System.nanoTime();
        final double inicioRelogio = Corte.relogio;
        final Vec3 a, t;
        final Modo modo;
        final List<Tent> tents = new ArrayList<>();
        final double fim;
        /** The line's direction, flat, and how far it goes. */
        final Vec3 frente;
        final double dist;
        boolean local, magias, ligouF, lancou, olhou;
        long fMs;
        double lancouEm;
        /** The wave's place and sounds. */
        final OndaAgua onda;
        private double ultimo = -1;
        private final Random rnd = new Random();

        Golpe(AbstractClientPlayer p, Entity alvo, Vec3 a, Vec3 t, Modo modo) {
            this.p = p;
            this.alvo = alvo;
            this.a = a;
            this.t = t;
            this.modo = modo;
            Vec3 hz = new Vec3(t.x - a.x, 0, t.z - a.z);
            dist = hz.length();
            Vec3 f = dist < 0.3 ? Vec3.directionFromRotation(0, p.getYRot()).multiply(1, 0, 1).normalize()
                    : hz.normalize();
            frente = f;
            onda = modo == Modo.ONDA ? new OndaAgua(this) : null;
            if (modo == Modo.ONDA) {
                fim = onda.fim();
                return;
            }
            if (modo == Modo.SOB) {
                Tent te = new Tent(sobAlvo(), f, 1.7, T_SOB, 0);
                tents.add(te);
                fim = T_SOB + SOBE + FICA + DESCE + FOLGA_SOB;
                return;
            }
            // an uneven run from near the feet: random gaps, random sides, random beats; the last, biggest one
            // comes down right on the target
            double ultimo = Math.max(1.2, dist - VAO * 1.3 * 0.85);
            int n = Mth.clamp(1 + (int) Math.round((ultimo - 1.2) / ESPACO), 1, MAX);
            double[] ss = new double[n];
            double soma = 0;
            for (int i = 0; i < n; i++) {
                soma += i == 0 ? 0 : 0.45 + rnd.nextDouble() * 1.1;
                ss[i] = soma;
            }
            Minecraft mc = Minecraft.getInstance();
            double quando = T_PRIMEIRO, ultimoLado = 0;
            for (int i = 0; i < n; i++) {
                boolean grande = i == n - 1;
                double s = n == 1 ? ultimo : 1.2 + (ultimo - 1.2) * ss[i] / soma;
                Vec3 xz = a.add(f.scale(s));
                double y = a.y + (t.y - a.y) * Mth.clamp(s / Math.max(dist, 0.3), 0, 1);
                double chao = chao(mc, xz.x, y, xz.z);
                // off the line by up to half a block, mostly away from the previous one; the strip stays 2 wide
                double desvio = grande ? 0 : -Math.signum(ultimoLado + 0.01) * (0.1 + rnd.nextDouble() * 0.4);
                if (rnd.nextInt(4) == 0) {
                    desvio = -desvio;
                }
                ultimoLado = desvio;
                Vec3 lado = new Vec3(-f.z, 0, f.x).scale(desvio);
                // a little turned off the line too
                double giro = grande ? 0 : (rnd.nextDouble() - 0.5) * 0.6;
                Vec3 fi = new Vec3(f.x * Math.cos(giro) - f.z * Math.sin(giro), 0, f.x * Math.sin(giro) + f.z * Math.cos(giro));
                tents.add(new Tent(new Vec3(xz.x, chao, xz.z).add(lado), fi, grande ? 1.3 : 0.8 + 0.25 * rnd.nextDouble(),
                        quando, i * 1.7));
                tents.get(i).lado = desvio < 0 ? -1 : 1;
                // uneven beats: some pairs almost together, some with a pause
                if (i + 1 < n) {
                    quando += i + 2 == n ? 1.5 + rnd.nextDouble() * 1.5 : PASSO * (0.4 + rnd.nextDouble() * 1.8);
                }
            }
            fim = quando + SOBE + FICA + DESCE;
        }

        double tempo() {
            if (!Double.isNaN(Corte.relogio)) {
                return Corte.relogio - inicioRelogio;
            }
            return (System.nanoTime() - inicio) / 5e7;
        }

        boolean acabou() {
            return tempo() > fim;
        }

        Vec3 alvoPeito() {
            if (alvo != null && !alvo.isRemoved()) {
                return peito(alvo);
            }
            return t.add(0, 1.1, 0);
        }

        /** The ground under the target, or under where it was. */
        private Vec3 sobAlvo() {
            Vec3 q = alvo != null && !alvo.isRemoved() ? alvo.position() : t;
            return new Vec3(q.x, chao(Minecraft.getInstance(), q.x, q.y, q.z), q.z);
        }

        /** How much of the crouch shows. */
        double peso(double t) {
            return Corte.suave(0, T_ERGUE, t) * (1 - Corte.suave(fim - 8, fim, t));
        }

        // ---------- particles and sound ----------

        void efeitos(Minecraft mc) {
            double t = tempo();
            double antes = ultimo;
            ultimo = t;
            if (antes < 0.5 && t >= 0.5) {
                som(mc, a, SoundEvents.TRIDENT_RIPTIDE_3.value(), 0.8f, 0.7f);
            }
            if (onda != null) {
                onda.efeitos(mc, t, antes);
            }
            if (modo.kraken() && (int) t != (int) antes) {
                AuraKraken.efeitos(mc, this, t);
            }
            if (modo == Modo.SOB && !tents.get(0).saiu) {
                tents.get(0).base = sobAlvo(); // it follows the target until it breaks out
            }
            if (antes < T_ERGUE && t >= T_ERGUE) {
                som(mc, a, SoundEvents.TRIDENT_THUNDER.value(), 0.35f, 1.6f);
                som(mc, a, SoundEvents.CONDUIT_ACTIVATE, 0.9f, 1.3f);
            }
            for (int i = 0; i < tents.size(); i++) {
                Tent te = tents.get(i);
                boolean grande = i == tents.size() - 1;
                if (!te.saiu && t >= te.inicio) {
                    te.saiu = true;
                    som(mc, te.base, SoundEvents.PLAYER_SPLASH_HIGH_SPEED, grande ? 1.3f : 0.45f, grande ? 0.6f : 0.75f + 0.1f * (i % 3));
                    som(mc, te.base, SoundEvents.GENERIC_SPLASH, grande ? 0.8f : 0.4f, 0.6f);
                    if (grande) {
                        som(mc, te.base, SoundEvents.ELDER_GUARDIAN_AMBIENT, 0.6f, 0.5f);
                        som(mc, te.base, SoundEvents.TRIDENT_HIT, 1.0f, 0.6f);
                    }
                    jorro(mc, te, grande ? 60 : 35, 0.55);
                }
                double u = t - te.inicio;
                if (u > 0 && u < SOBE) {
                    jorro(mc, te, 6, 0.4);
                } else if (u >= SOBE && u < SOBE + FICA && rnd.nextInt(3) == 0) {
                    // water running off the body
                    Vec3[] eixo = eixo(te, t);
                    Vec3 q = eixo[1 + rnd.nextInt(eixo.length - 2)];
                    mc.level.addParticle(ParticleTypes.DRIPPING_WATER, q.x, q.y, q.z, 0, 0, 0);
                }
                if (!te.bateu && grande && u >= MERGULHO * (SOBE + FICA + DESCE)) {
                    // the big one's curl comes down on the target
                    te.bateu = true;
                    Vec3[] ex = eixo(te, t);
                    Vec3 ponta = ex[ex.length - 1];
                    ponta = new Vec3(ponta.x, chao(mc, ponta.x, ponta.y + 0.5, ponta.z), ponta.z);
                    som(mc, ponta, SoundEvents.PLAYER_SPLASH_HIGH_SPEED, 1.2f, 0.6f);
                    som(mc, ponta, SoundEvents.TRIDENT_HIT_GROUND, 1.0f, 0.5f);
                    for (int k = 0; k < 60; k++) {
                        double ang = rnd.nextDouble() * Math.PI * 2, rr = 0.8 * te.escala * rnd.nextDouble();
                        mc.level.addParticle(k % 4 == 0 ? ParticleTypes.BUBBLE_POP : ParticleTypes.SPLASH,
                                ponta.x + Math.cos(ang) * rr, ponta.y + 0.1, ponta.z + Math.sin(ang) * rr,
                                Math.cos(ang) * 0.3, 0.3 + rnd.nextDouble() * 0.5, Math.sin(ang) * 0.3);
                    }
                }
                if (!te.desceu && u >= SOBE + FICA) {
                    te.desceu = true;
                    som(mc, te.base, SoundEvents.BUCKET_EMPTY, 0.7f, 0.6f);
                    jorro(mc, te, 20, 0.45);
                }
            }
        }

        private void jorro(Minecraft mc, Tent te, int n, double raio) {
            for (int k = 0; k < n; k++) {
                double ang = rnd.nextDouble() * Math.PI * 2, r = raio * te.escala * Math.sqrt(rnd.nextDouble());
                double x = te.base.x + Math.cos(ang) * r, z = te.base.z + Math.sin(ang) * r, y = te.base.y + 0.1;
                ParticleOptions tipo = k % 5 == 0 ? ParticleTypes.BUBBLE_POP : k % 3 == 0 ? ParticleTypes.FISHING
                        : ParticleTypes.SPLASH;
                mc.level.addParticle(tipo, x, y, z, Math.cos(ang) * 0.15, 0.25 + rnd.nextDouble() * 0.35,
                        Math.sin(ang) * 0.15);
            }
        }

        static void som(Minecraft mc, Vec3 em, SoundEvent s, float vol, float tom) {
            Corte.soar(mc, em, s, vol, tom);
        }
    }

    /** Top of the ground near (x, y, z): the first block below with a collision box, or y. */
    static double chao(Minecraft mc, double x, double y, double z) {
        if (mc.level == null) {
            return y;
        }
        BlockPos.MutableBlockPos bp = new BlockPos.MutableBlockPos();
        for (int dy = 1; dy >= -5; dy--) {
            bp.set(Mth.floor(x), Mth.floor(y) + dy, Mth.floor(z));
            BlockState st = mc.level.getBlockState(bp);
            VoxelShape sh = st.getCollisionShape(mc.level, bp);
            if (!sh.isEmpty()) {
                return bp.getY() + sh.max(Direction.Axis.Y);
            }
        }
        return y;
    }

    // ---------- the tentacle's shape ----------

    private static final int N = 26;

    /** How far ahead of its hole a tentacle's curl reaches, at scale 1. */
    static final double VAO = 2.2;
    /** When the curl is fully over, as a fraction of its life. */
    static final double MERGULHO = 0.5;

    /**
     * Its centre line, N+1 points from the root (in its hole) to the tip. It never leaves its hole: it shoots up
     * almost straight, curls forward toward the target like a breaking wave, then sinks back down into the hole.
     */
    static Vec3[] eixo(Tent te, double t) {
        double u = t - te.inicio;
        double comp = 3.6 * te.escala, ds = comp / N;
        boolean grande = te.escala > 1.2;
        // how much of it is out: up fast, down a little slower
        double r = Corte.suave(0, SOBE, u) * (1 - Corte.suave(SOBE + FICA, SOBE + FICA + DESCE, u));
        // the curl: starts as it comes out, keeps going a little while it sinks
        double c = Corte.suave(SOBE * 0.85, SOBE + FICA, u);
        c = c * (2 - c);
        double c2 = Corte.suave(SOBE + FICA, SOBE + FICA + DESCE, u);
        double lean = -0.12 + 0.55 * c + 0.1 * c2;
        double bend = 0.25 + (grande ? 1.25 : 1.05) * c + 0.15 * c2;
        double curl = 0.2 + (grande ? 1.2 : 0.85) * c + 0.25 * c2;
        double lado = 0.18 * te.lado * c;
        // it comes out as an S, the wave running up the body, and only then straightens into the curl
        double onda = 0.85 * (1 - Corte.suave(SOBE * 0.7, SOBE + FICA * 0.55, u));
        double corre = u * 0.9;
        Vec3 f = te.f, s = new Vec3(-f.z, 0, f.x), cima = new Vec3(0, 1, 0);
        Vec3[] p = new Vec3[N + 1];
        p[0] = te.base.subtract(0, (1 - r) * comp + 0.15, 0);
        for (int k = 0; k < N; k++) {
            double x = (k + 0.5) / N;
            double th = lean + bend * x + curl * x * x * x + onda * Math.sin(2 * Math.PI * x - corre + 0.6);
            Vec3 dir = cima.scale(Math.cos(th)).add(f.scale(Math.sin(th)));
            double ld = lado * x;
            dir = dir.scale(Math.cos(ld)).add(s.scale(Math.sin(ld)));
            p[k + 1] = p[k].add(dir.scale(ds));
        }
        return p;
    }

    private static double grossura(Tent te, double x) {
        return te.escala * (0.36 * (1 - 0.65 * x * x) * (0.7 + 0.3 * Math.min(1, x * 5)) + 0.025 * Math.sin(x * 9));
    }

    // ---------- drawing ----------

    /** The body's ramp, deep navy to mint, as in the reference's pixel art. */
    static final int[] RAMPA = {0x061628, 0x0A2340, 0x0E3256, 0x12446C, 0x165A80, 0x1A7294, 0x218CA6, 0x37AAB8,
            0x7AD6DE, 0xD0FAFA};
    private static final int OURO = 0xF2B640, OURO_LUZ = 0xFFE08C, OURO2 = 0xB07A22, OURO3 = 0x7A4E12, CREME = 0xF6F0DC,
            CREME2 = 0xCFC6A8, FENDA = 0x13304A, PONTA = 0x218CA6, FUNDO = 0x0A2340;
    private static final int LADOS = 12;

    /**
     * How a tentacle is painted. {@code sobe} lifts the whole ramp, {@code corpo} is how solid it is: below 1 it is
     * see-through, only its camera side is drawn, its rim shines and it thins out right by the camera.
     */
    record Tinta(int[] rampa, int ouro, int ouroLuz, int ouro2, int ouro3, int creme, int creme2, int fenda, int fenda2,
            int ponta, int fundo, int brilho, double sobe, double corpo, double forca, double perto) {
        Tinta com(double corpo, double forca) {
            return new Tinta(rampa, ouro, ouroLuz, ouro2, ouro3, creme, creme2, fenda, fenda2, ponta, fundo, brilho, sobe, corpo,
                    forca, perto);
        }

        boolean vidro() {
            return corpo < 1;
        }

        int alfa(Vec3 cam, Vec3 p, double borda) {
            return alfa(cam, p, borda, corpo);
        }

        int alfa(Vec3 cam, Vec3 p, double borda, double solido) {
            if (solido >= 1) {
                return 255;
            }
            double longe = perto + (1 - perto) * Corte.suave(2, 6.5, cam.distanceTo(p));
            return (int) (255 * forca * longe * Math.min(1, solido + 0.45 * borda * borda));
        }
    }

    private static final Tinta MAR = new Tinta(RAMPA, OURO, OURO_LUZ, OURO2, OURO3, CREME, CREME2, FENDA, 0x2E7D8A, PONTA, FUNDO,
            0xD0FAFA, 0, 1, 1, 0.1);

    /** AFTER_ENTITIES. */
    public static void desenhar(Cena ctx) {
        Golpe g = atual;
        Minecraft mc = Minecraft.getInstance();
        if (g == null || mc.level == null) {
            return;
        }
        Vec3 c = ctx.camera().getPosition();
        Vector3f lf = ctx.camera().getLeftVector(), uf = ctx.camera().getUpVector();
        Vec3 bl = new Vec3(lf.x(), lf.y(), lf.z()), bu = new Vec3(uf.x(), uf.y(), uf.z());
        PoseStack pose = ctx.matrixStack() != null ? ctx.matrixStack() : new PoseStack();
        MultiBufferSource.BufferSource fonte = mc.renderBuffers().bufferSource();
        Matrix4f m = pose.last().pose();
        double t = g.tempo();
        List<Vec3[]> eixos = new ArrayList<>();
        VertexConsumer vc = fonte.getBuffer(RenderType.debugQuads());
        for (Tent te : g.tents) {
            Vec3[] p = te.visivel(t) ? eixo(te, t) : null;
            eixos.add(p);
            if (p != null) {
                corpo(vc, m, c, te, p);
            }
        }
        fonte.endBatch(RenderType.debugQuads());
        vc = fonte.getBuffer(RenderType.debugQuads());
        for (Tent te : g.tents) {
            agua(vc, m, c, bl, bu, te, t);
        }
        fonte.endBatch(RenderType.debugQuads());
        VertexConsumer luz = fonte.getBuffer(RenderType.lightning());
        for (int i = 0; i < g.tents.size(); i++) {
            Tent te = g.tents.get(i);
            ondas(luz, m, c, te, t);
            clarao(luz, m, c, bl, bu, te, t);
            runas(luz, m, c, te, t);
            faiscas(luz, m, c, bl, bu, te, t);
            if (te.visivel(t)) {
                rastro(luz, m, c, te, t);
            }
            if (eixos.get(i) != null) {
                bolhas(luz, m, c, bl, bu, te, eixos.get(i), t);
            }
        }
        fonte.endBatch(RenderType.lightning());
        if (g.onda != null) {
            g.onda.desenhar(fonte, m, c, bl, bu, t);
        }
        if (g.modo.kraken()) {
            float pt = ctx.pt();
            AuraKraken.desenhar(fonte, m, c, bl, bu, g, t, pt);
        }
    }

    private static int semente(Tent te) {
        return (int) (te.fase * 1000) + 17;
    }

    static double hash(int a, int b, int c) {
        long x = a * 0x9E3779B97F4A7C15L ^ b * 0xC2B2AE3D27D4EB4FL ^ c * 0x165667B19E3779F9L;
        x ^= x >>> 31;
        x *= 0xBF58476D1CE4E5B9L;
        x ^= x >>> 29;
        x *= 0x94D049BB133111EBL;
        x ^= x >>> 32;
        return (x >>> 11) * 0x1.0p-53;
    }

    /** One ring of the tube: centre, side, inner (toward the target, where the suckers are), half width, place. */
    record Anel(Vec3 c, Vec3 l, Vec3 k, double w, double s) {
        Anel lerp(Anel o, double u) {
            return new Anel(c.lerp(o.c, u), l.lerp(o.l, u).normalize(), k.lerp(o.k, u).normalize(),
                    Mth.lerp(u, w, o.w), Mth.lerp(u, s, o.s));
        }

        Vec3 em(double a, double esc) {
            return c.add(l.scale(Math.cos(a) * w * esc)).add(k.scale(Math.sin(a) * w * esc));
        }
    }

    /** The colour of one skin pixel: lit from above and from the outer side, mottled with diagonal streaks. */
    static int pele(Tinta ti, int sem, int fila, int j, double fora, double cima, double x) {
        double h = 0.6 * hash(sem, fila - j, 7) + 0.4 * hash(sem, fila, j);
        double idx = ti.sobe() + 3.3 + 3.0 * fora + 1.2 * cima + 0.9 * x + (fila % 5 == 0 ? -0.8 : 0);
        if (h < 0.22) {
            idx -= 1;
        } else if (h > 0.8) {
            idx += 1;
        }
        if (fora > 0.5 && hash(sem, fila, j + 99) > 0.87) {
            idx += 2.6; // the bright specks along the outer side
        }
        return ti.rampa()[Mth.clamp((int) Math.round(idx), 0, ti.rampa().length - 1)];
    }

    private static void corpo(VertexConsumer vc, Matrix4f m, Vec3 cam, Tent te, Vec3[] p) {
        Vec3 s0 = new Vec3(-te.f.z, 0, te.f.x);
        Anel[] nos = new Anel[N + 1];
        for (int k = 0; k <= N; k++) {
            Vec3 tg = p[Math.min(k + 1, N)].subtract(p[Math.max(k - 1, 0)]).normalize();
            Vec3 sx = s0.subtract(tg.scale(s0.dot(tg))).normalize();
            nos[k] = new Anel(p[k], sx, tg.cross(sx), grossura(te, (double) k / N), k);
        }
        tubo(vc, m, cam, nos, te.base.y, semente(te), MAR, te.escala, 2);
    }

    /**
     * A tentacle's body: a 12-sided tube of skin pixels, cut at the ground, with gold-ringed suckers on its inner side,
     * one every {@code cada} rings. {@code esc} sizes the suckers.
     */
    static void tubo(VertexConsumer vc, Matrix4f m, Vec3 cam, Anel[] nos, double chao, int sem, Tinta ti, double esc, int cada) {
        int n = nos.length - 1;
        List<Anel> aneis = new ArrayList<>();
        for (int k = 0; k <= n; k++) {
            double y = nos[k].c.y;
            if (y < chao) {
                if (k < n && nos[k + 1].c.y >= chao) {
                    aneis.add(nos[k].lerp(nos[k + 1], (chao - y) / (nos[k + 1].c.y - y)));
                }
                continue;
            }
            aneis.add(nos[k]);
            if (k < n && nos[k + 1].c.y < chao) {
                aneis.add(nos[k].lerp(nos[k + 1], (y - chao) / (y - nos[k + 1].c.y)));
                break;
            }
        }
        if (aneis.size() < 2) {
            return;
        }
        double passo = 2 * Math.PI / LADOS;
        for (int i = 0; i + 1 < aneis.size(); i++) {
            for (int sub = 0; sub < 2; sub++) {
                Anel a = aneis.get(i).lerp(aneis.get(i + 1), sub / 2.0);
                Anel b = aneis.get(i).lerp(aneis.get(i + 1), (sub + 1) / 2.0);
                int fila = (int) Math.floor(a.s * 2 + 0.01);
                for (int j = 0; j < LADOS; j++) {
                    double a0 = j * passo, a1 = a0 + passo, am = a0 + passo / 2;
                    Vec3 nr = a.l.scale(Math.cos(am)).add(a.k.scale(Math.sin(am)));
                    int cor = pele(ti, sem, fila, j, -Math.sin(am), nr.y, a.s / n);
                    int alfa = 255;
                    if (ti.vidro()) {
                        Vec3 meio = a.em(am, 1);
                        double olha = nr.dot(cam.subtract(meio).normalize());
                        if (olha <= 0) {
                            continue;
                        }
                        double borda = 1 - olha;
                        cor = mistura(cor, ti.brilho(), 0.85 * borda * borda);
                        alfa = ti.alfa(cam, meio, borda);
                    }
                    quad(vc, m, cam, a.em(a0, 1), b.em(a0, 1), b.em(a1, 1), a.em(a1, 1), cor, alfa);
                }
            }
        }
        Anel base = aneis.get(0), ponta = aneis.get(aneis.size() - 1);
        int alfaFim = ti.alfa(cam, ponta.c, 0);
        for (int j = 0; j < LADOS; j++) {
            if (!ti.vidro()) {
                quad(vc, m, cam, base.c, base.c, base.em(j * passo, 1), base.em((j + 1) * passo, 1), ti.fundo(), alfaFim);
            }
            quad(vc, m, cam, ponta.c, ponta.c, ponta.em(j * passo, 1), ponta.em((j + 1) * passo, 1), ti.ponta(), alfaFim);
        }
        // suckers, a little to one side and the other
        for (int k = 2; k <= n - 3; k += cada) {
            if (nos[k].c.y < chao + 0.05 || nos[k + 1].c.y < chao + 0.05) {
                continue;
            }
            Anel a = nos[k].lerp(nos[k + 1], 0.5);
            double alt = (k / cada) % 2 == 0 ? 0.42 : -0.42;
            Vec3 nrm = a.k.scale(Math.cos(alt)).add(a.l.scale(Math.sin(alt)));
            if (ti.vidro() && nrm.dot(cam.subtract(a.c)) < 0) {
                continue;
            }
            Vec3 lat = a.l.scale(Math.cos(alt)).subtract(a.k.scale(Math.sin(alt)));
            Vec3 tm = nos[k + 1].c.subtract(nos[k].c).normalize();
            double f = 0.45 + 0.55 * a.w / (0.44 * esc);
            ventosa(vc, m, cam, a.c.add(nrm.scale(a.w * 0.9)), tm, lat, nrm, 0.25 * esc * f, 0.19 * esc * f, 0.12 * esc * f, ti,
                    ti.alfa(cam, a.c, 0.7));
        }
    }

    /**
     * A sucker as in the reference: a raised gold rim with cut corners, a pale cream plate inside, a dark slit in the
     * middle. {@code ht} along the tentacle, {@code hl} across, {@code h} high.
     */
    private static void ventosa(VertexConsumer vc, Matrix4f m, Vec3 cam, Vec3 c, Vec3 t, Vec3 l, Vec3 n, double ht,
            double hl, double h, Tinta ti, int al) {
        double rt = hl * 0.38;
        Vec3 base = c.subtract(n.scale(h * 0.4));
        // under-rim shadow, a little wider, low
        caixa(vc, m, cam, base, t, l, n, ht * 0.86, hl * 1.04, h * 0.55, ti.ouro3(), ti.ouro3(), al);
        caixa(vc, m, cam, base, t, l, n, ht * 1.04, hl * 0.84, h * 0.55, ti.ouro3(), ti.ouro3(), al);
        caixa(vc, m, cam, base.add(t.scale(ht - rt / 2)), t, l, n, rt / 2, hl * 0.72, h, ti.ouroLuz(), ti.ouro2(), al);
        caixa(vc, m, cam, base.subtract(t.scale(ht - rt / 2)), t, l, n, rt / 2, hl * 0.72, h, ti.ouro(), ti.ouro2(), al);
        caixa(vc, m, cam, base.add(l.scale(hl - rt / 2)), t, l, n, ht * 0.72, rt / 2, h, ti.ouro(), ti.ouro2(), al);
        caixa(vc, m, cam, base.subtract(l.scale(hl - rt / 2)), t, l, n, ht * 0.72, rt / 2, h, ti.ouro(), ti.ouro2(), al);
        for (int a = -1; a <= 1; a += 2) {
            for (int b = -1; b <= 1; b += 2) {
                Vec3 q = base.add(t.scale(a * (ht - rt) * 0.93)).add(l.scale(b * (hl - rt) * 0.93));
                caixa(vc, m, cam, q, t, l, n, rt * 0.5, rt * 0.5, h * 0.9, a > 0 ? ti.ouroLuz() : ti.ouro(), ti.ouro2(), al);
            }
        }
        caixa(vc, m, cam, base, t, l, n, ht - rt * 0.9, hl - rt * 0.9, h * 0.72, ti.creme(), ti.creme2(), al);
        Vec3 topo = base.add(n.scale(h * 0.72 + 0.004));
        retangulo(vc, m, cam, topo, t.scale((ht - rt) * 0.62), l.scale((hl - rt) * 0.34), ti.fenda(), al);
        retangulo(vc, m, cam, topo.add(n.scale(0.002)).add(t.scale((ht - rt) * 0.25)), t.scale((ht - rt) * 0.2),
                l.scale((hl - rt) * 0.14), ti.fenda2(), al);
    }

    /** A box standing on {@code c} along {@code n}, half sizes {@code ht} along t and {@code hl} along l. */
    private static void caixa(VertexConsumer vc, Matrix4f m, Vec3 cam, Vec3 c, Vec3 t, Vec3 l, Vec3 n, double ht,
            double hl, double h, int topo, int lado, int al) {
        Vec3 T = t.scale(ht), L = l.scale(hl), H = n.scale(h);
        Vec3 b0 = c.add(T).add(L), b1 = c.add(T).subtract(L), b2 = c.subtract(T).subtract(L), b3 = c.subtract(T).add(L);
        Vec3 t0 = b0.add(H), t1 = b1.add(H), t2 = b2.add(H), t3 = b3.add(H);
        quad(vc, m, cam, t0, t1, t2, t3, topo, al);
        quad(vc, m, cam, b0, b1, t1, t0, mistura(lado, topo, 0.25), al);
        quad(vc, m, cam, b1, b2, t2, t1, lado, al);
        quad(vc, m, cam, b2, b3, t3, t2, mistura(lado, 0, 0.25), al);
        quad(vc, m, cam, b3, b0, t0, t3, lado, al);
    }

    static int mistura(int a, int b, double k) {
        int r = (int) Mth.lerp(k, a >> 16 & 255, b >> 16 & 255), g = (int) Mth.lerp(k, a >> 8 & 255, b >> 8 & 255),
                bl = (int) Mth.lerp(k, a & 255, b & 255);
        return r << 16 | g << 8 | bl;
    }

    private static void retangulo(VertexConsumer vc, Matrix4f m, Vec3 cam, Vec3 c, Vec3 l, Vec3 t, int cor, int alfa) {
        quad(vc, m, cam, c.add(l).add(t), c.subtract(l).add(t), c.subtract(l).subtract(t), c.add(l).subtract(t), cor, alfa);
    }

    private static void quad(VertexConsumer vc, Matrix4f m, Vec3 cam, Vec3 a, Vec3 b, Vec3 c, Vec3 d, int cor) {
        quad(vc, m, cam, a, b, c, d, cor, 255);
    }

    private static void quad(VertexConsumer vc, Matrix4f m, Vec3 cam, Vec3 a, Vec3 b, Vec3 c, Vec3 d, int cor, int alfa) {
        vert(vc, m, cam, a, cor, alfa);
        vert(vc, m, cam, b, cor, alfa);
        vert(vc, m, cam, c, cor, alfa);
        vert(vc, m, cam, d, cor, alfa);
    }

    static void vert(VertexConsumer vc, Matrix4f m, Vec3 cam, Vec3 v, int cor, int alfa) {
        Vec3 q = v.subtract(cam);
        vc.addVertex(m, (float) q.x, (float) q.y, (float) q.z).setColor(cor >> 16 & 255, cor >> 8 & 255, cor & 255,
                Mth.clamp(alfa, 0, 255));
    }

    static void quadrado(VertexConsumer vc, Matrix4f m, Vec3 cam, Vec3 c, Vec3 l, Vec3 u, double r, int cor,
            int alfa) {
        Vec3 L = l.scale(r), U = u.scale(r);
        vert(vc, m, cam, c.add(L).add(U), cor, alfa);
        vert(vc, m, cam, c.subtract(L).add(U), cor, alfa);
        vert(vc, m, cam, c.subtract(L).subtract(U), cor, alfa);
        vert(vc, m, cam, c.add(L).subtract(U), cor, alfa);
    }


    /** A flat pixel cell on the ground, both faces. */
    static void celula(VertexConsumer vc, Matrix4f m, Vec3 cam, Vec3 c, double r, int cor, int a) {
        faixa(vc, m, cam, c.add(r, 0, r), c.add(r, 0, -r), c.add(-r, 0, -r), c.add(-r, 0, r), cor, a);
    }

    /** A quad seen from both sides. */
    static void faixa(VertexConsumer vc, Matrix4f m, Vec3 cam, Vec3 a, Vec3 b, Vec3 c, Vec3 d, int cor,
            int alfa) {
        vert(vc, m, cam, a, cor, alfa);
        vert(vc, m, cam, b, cor, alfa);
        vert(vc, m, cam, c, cor, alfa);
        vert(vc, m, cam, d, cor, alfa);
        vert(vc, m, cam, d, cor, alfa);
        vert(vc, m, cam, c, cor, alfa);
        vert(vc, m, cam, b, cor, alfa);
        vert(vc, m, cam, a, cor, alfa);
    }

    /** The flash where it is about to come up: a burst of light rays out of the ground. */
    private static void clarao(VertexConsumer vc, Matrix4f m, Vec3 cam, Vec3 bl, Vec3 bu, Tent te, double t) {
        double u = t - te.inicio + 3;
        if (u < 0 || u > 5.5) {
            return;
        }
        double k = u / 5.5, e = te.escala;
        int sem = semente(te);
        int a = (int) (255 * Math.sin(Math.PI * Math.min(1, k * 1.3)));
        for (int i = 0; i < 18; i++) {
            double h1 = hash(sem, 300 + i, 1), h2 = hash(sem, 300 + i, 2);
            double ang = 2 * Math.PI * (i + h1 * 0.6) / 18, inc = 0.35 + 0.9 * h2;
            Vec3 d = new Vec3(Math.cos(ang) * Math.cos(inc), Math.sin(inc), Math.sin(ang) * Math.cos(inc));
            Vec3 lad = new Vec3(-Math.sin(ang), 0, Math.cos(ang)).scale(0.025 * e);
            double len = (0.5 + 0.9 * h1) * e * Math.min(1, k * 2);
            Vec3 b0 = te.base.add(d.scale(0.15 * e)).add(0, 0.05, 0), b1 = b0.add(d.scale(len));
            faixa(vc, m, cam, b0.add(lad), b0.subtract(lad), b1.subtract(lad.scale(0.3)), b1.add(lad.scale(0.3)),
                    i % 3 == 0 ? 0xFFFFFF : 0x7FF4FF, a);
        }
        quadrado(vc, m, cam, te.base.add(0, 0.25 * e, 0), bl, bu, 0.35 * e * (0.6 + k), 0x9FF8FF, a / 2);
        quadrado(vc, m, cam, te.base.add(0, 0.25 * e, 0), bl, bu, 0.18 * e * (0.6 + k), 0xFFFFFF, a);
    }

    /** A glowing circle of runes on the ground under it, from the flash until it is gone. */
    private static void runas(VertexConsumer vc, Matrix4f m, Vec3 cam, Tent te, double t) {
        double u = t - te.inicio + 3, vida = SOBE + FICA + DESCE + 3;
        if (u < 0 || u > vida + 4) {
            return;
        }
        double fade = Corte.suave(0, 3, u) * (1 - Corte.suave(vida, vida + 4, u));
        int a = (int) (200 * fade);
        if (a < 4) {
            return;
        }
        int sem = semente(te);
        double e = te.escala, R = 0.75 * e * (0.7 + 0.3 * Corte.suave(0, 4, u)), cel = 0.055 * Math.max(1, e);
        double gira = u * 0.025, y = te.base.y + 0.035;
        for (int anel = 0; anel < 2; anel++) {
            double r = anel == 0 ? R : R - 6 * cel;
            int seg = (int) (2 * Math.PI * r / cel);
            for (int i = 0; i < seg; i++) {
                double ang = 2 * Math.PI * i / seg;
                celula(vc, m, cam, new Vec3(te.base.x + Math.cos(ang) * r, y, te.base.z + Math.sin(ang) * r),
                        cel / 2, 0x6FF0FF, a);
            }
        }
        // glyphs between the rings: little pixel patterns, turning slowly
        int glifos = 16;
        for (int g = 0; g < glifos; g++) {
            double ang0 = 2 * Math.PI * g / glifos + gira;
            for (int cx = 0; cx < 3; cx++) {
                for (int cy = 0; cy < 4; cy++) {
                    if (hash(sem, g * 7 + cx, cy) < 0.45) {
                        continue;
                    }
                    double r = R - cel * (1.5 + cy);
                    double ang = ang0 + (cx - 1) * cel / r;
                    celula(vc, m, cam, new Vec3(te.base.x + Math.cos(ang) * r, y, te.base.z + Math.sin(ang) * r),
                            cel / 2, 0xBFFAFF, a);
                }
            }
        }
    }

    /** Glowing motes drifting up all around while it is out. */
    private static void faiscas(VertexConsumer vc, Matrix4f m, Vec3 cam, Vec3 bl, Vec3 bu, Tent te, double t) {
        double u = t - te.inicio, vida = SOBE + FICA + DESCE;
        if (u < -2 || u > vida + 8) {
            return;
        }
        double fade = Corte.suave(-2, 1, u) * (1 - Corte.suave(vida, vida + 8, u));
        int sem = semente(te);
        double e = te.escala;
        for (int i = 0; i < 28; i++) {
            double h1 = hash(sem, 400 + i, 1), h2 = hash(sem, 400 + i, 2), h3 = hash(sem, 400 + i, 3);
            double ciclo = 14 + 12 * h3, f = ((u + 40 + h1 * ciclo) % ciclo) / ciclo;
            double ang = 2 * Math.PI * h2, rr = (0.3 + 1.4 * h1) * e;
            Vec3 c = te.base.add(Math.cos(ang) * rr, (0.2 + 3.2 * f) * e * (0.5 + 0.5 * h2), Math.sin(ang) * rr);
            int a = (int) (255 * fade * Math.sin(Math.PI * f));
            double r = (0.025 + 0.035 * h3) * e;
            quadrado(vc, m, cam, c, bl, bu, r * 2.2, 0x2FB8E0, a / 3);
            quadrado(vc, m, cam, c, bl, bu, r, i % 4 == 0 ? 0xFFFFFF : 0x9FF6FF, a);
        }
    }

    /** A streak of light behind the tip while it whips. */
    private static void rastro(VertexConsumer vc, Matrix4f m, Vec3 cam, Tent te, double t) {
        double u = t - te.inicio;
        if (u < SOBE || u > SOBE + FICA + 1) {
            return;
        }
        int n = 7;
        Vec3[] fora = new Vec3[n], dentro = new Vec3[n];
        for (int i = 0; i < n; i++) {
            Vec3[] p = eixo(te, t - i * 0.6);
            fora[i] = p[N];
            dentro[i] = p[N - 6];
        }
        double fade = Corte.suave(SOBE, SOBE + 2, u) * (1 - Corte.suave(SOBE + FICA - 2, SOBE + FICA + 1, u));
        for (int i = 0; i + 1 < n; i++) {
            int a = (int) (220 * fade * (1 - (double) i / n));
            Vec3 o0 = fora[i].lerp(dentro[i], 0.15), o1 = fora[i + 1].lerp(dentro[i + 1], 0.15);
            faixa(vc, m, cam, fora[i], fora[i + 1], o1.lerp(dentro[i + 1], 0.5), o0.lerp(dentro[i], 0.5), 0x5FEFFF,
                    a);
            faixa(vc, m, cam, fora[i], fora[i + 1], o1, o0, 0xFFFFFF, a);
        }
    }

    // ---------- water ----------

    private static final int[] GOTAS = {0xF2FFFF, 0x9FEFFF, 0x3FC0E8, 0x1E78B8};

    /** The dark pool it comes out of, the crown of water thrown up as it rises and as it sinks, the drops. */
    private static void agua(VertexConsumer vc, Matrix4f m, Vec3 cam, Vec3 bl, Vec3 bu, Tent te, double t) {
        double u = t - te.inicio;
        double vida = SOBE + FICA + DESCE;
        if (u < -2 || u > vida + 10) {
            return;
        }
        int sem = semente(te);
        double e = te.escala;
        // pool: pixel grid of dark water with a bright rim and an inner ring
        double raio = 1.15 * e * Corte.suave(-2, 2, u) * (1 - Corte.suave(vida, vida + 10, u));
        if (raio > 0.05) {
            double cel = 0.125, y = te.base.y + 0.012;
            int nc = (int) Math.ceil(raio / cel);
            double bx = Math.floor(te.base.x / cel) * cel, bz = Math.floor(te.base.z / cel) * cel;
            for (int ix = -nc; ix <= nc; ix++) {
                for (int iz = -nc; iz <= nc; iz++) {
                    double x = bx + ix * cel + cel / 2, z = bz + iz * cel + cel / 2;
                    double d = Math.hypot(x - te.base.x, z - te.base.z);
                    if (d > raio) {
                        continue;
                    }
                    double h = hash(sem, ix * 31 + iz, 5);
                    int cor;
                    int a;
                    if (d > raio - cel * (1.2 + 1.4 * hash(sem, ix, iz))) {
                        cor = h > 0.35 ? 0xE6FFFF : 0x8FEAF8;
                        a = 225;
                    } else if (Math.abs(d - raio * 0.6 - 0.1 * Math.sin(u * 0.4)) < cel * 0.6) {
                        cor = 0x3FB0D8;
                        a = 190;
                    } else {
                        cor = h < 0.4 ? 0x0B3550 : h < 0.8 ? 0x0F4A68 : 0x1A6A8C;
                        a = 175;
                    }
                    Vec3 q = new Vec3(x, y, z);
                    vert(vc, m, cam, q.add(cel / 2, 0, cel / 2), cor, a);
                    vert(vc, m, cam, q.add(cel / 2, 0, -cel / 2), cor, a);
                    vert(vc, m, cam, q.add(-cel / 2, 0, -cel / 2), cor, a);
                    vert(vc, m, cam, q.add(-cel / 2, 0, cel / 2), cor, a);
                }
            }
        }
        coroa(vc, m, cam, bl, bu, te, u, sem, te.escala > 1.2 ? 12 : 7, te.escala > 1.2 ? 1.5 : 0.6);
        coroa(vc, m, cam, bl, bu, te, u - SOBE - FICA, sem + 7, 8, 0.7);
    }

    /** Spikes of water around the base and drops thrown out, {@code u} ticks into a splash lasting {@code dur}. */
    private static void coroa(VertexConsumer vc, Matrix4f m, Vec3 cam, Vec3 bl, Vec3 bu, Tent te, double u, int sem,
            double dur, double forca) {
        if (u < 0 || u > dur + 6) {
            return;
        }
        double e = te.escala, k = Math.min(1, u / dur);
        if (u <= dur) {
            for (int i = 0; i < 22; i++) {
                double h1 = hash(sem, 50 + i, 1), h2 = hash(sem, 50 + i, 2);
                double ang = 2 * Math.PI * i / 22 + h1 * 0.3;
                Vec3 d = new Vec3(Math.cos(ang), 0, Math.sin(ang)), s = new Vec3(-d.z, 0, d.x);
                double rr = (0.32 + 0.25 * h2) * e * (1 + 0.6 * k);
                double alto = forca * e * (0.4 + 0.9 * h1) * Math.sin(Math.PI * Math.min(1, k * 1.1));
                if (alto < 0.04) {
                    continue;
                }
                double lg = 0.065 * e * (1 - 0.4 * k);
                Vec3 b = te.base.add(d.scale(rr)).add(0, 0.01, 0);
                Vec3 tp = b.add(d.scale(alto * 0.4)).add(0, alto, 0);
                Vec3[] bb = {b.add(d.scale(lg)).add(s.scale(lg)), b.subtract(d.scale(lg)).add(s.scale(lg)),
                        b.subtract(d.scale(lg)).subtract(s.scale(lg)), b.add(d.scale(lg)).subtract(s.scale(lg))};
                int ab = (int) (200 * (1 - k * 0.5)), at = (int) (235 * (1 - k * 0.4));
                for (int q = 0; q < 4; q++) {
                    Vec3 x0 = bb[q], x1 = bb[(q + 1) % 4];
                    Vec3 y0 = tp.add(x0.subtract(b).scale(0.35)), y1 = tp.add(x1.subtract(b).scale(0.35));
                    vert(vc, m, cam, x0, 0x2FA8D8, ab);
                    vert(vc, m, cam, x1, 0x2FA8D8, ab);
                    vert(vc, m, cam, y1, 0xF2FFFF, at);
                    vert(vc, m, cam, y0, 0xF2FFFF, at);
                }
            }
        }
        for (int i = 0; i < 44; i++) {
            double h1 = hash(sem, 90 + i, 1), h2 = hash(sem, 90 + i, 2), h3 = hash(sem, 90 + i, 3);
            double ang = 2 * Math.PI * h1;
            Vec3 d = new Vec3(Math.cos(ang), 0, Math.sin(ang));
            double vy = (0.2 + 0.2 * h3) * forca * Math.sqrt(e), uu = u - h2 * 2;
            double y = vy * uu - 0.032 * uu * uu;
            if (uu < 0 || y < 0) {
                continue;
            }
            Vec3 q = te.base.add(d.scale(0.3 * e + (0.04 + 0.06 * h2) * e * uu)).add(0, y + 0.05, 0);
            quadrado(vc, m, cam, q, bl, bu, 0.045 * e * (0.6 + 0.8 * h1), GOTAS[(int) (h3 * GOTAS.length)], 230);
        }
    }

    /** Hollow pixel bubbles drifting up beside the body while it is out. */
    private static void bolhas(VertexConsumer vc, Matrix4f m, Vec3 cam, Vec3 bl, Vec3 bu, Tent te, Vec3[] p,
            double t) {
        double u = t - te.inicio;
        if (u < 2 || u > SOBE + FICA + 3) {
            return;
        }
        int sem = semente(te);
        Vec3 s = new Vec3(-te.f.z, 0, te.f.x);
        for (int i = 0; i < 6; i++) {
            double h1 = hash(sem, 200 + i, 1), h2 = hash(sem, 200 + i, 2), h3 = hash(sem, 200 + i, 3);
            double ciclo = 22 + 10 * h2, fase = ((u + h1 * ciclo) % ciclo) / ciclo;
            Vec3 ancora = p[Math.min(N, (int) (N * (0.1 + 0.55 * h2)))];
            double lado = (i % 2 == 0 ? 1 : -1) * (0.5 + 0.35 * h3) * te.escala;
            Vec3 c = ancora.add(s.scale(lado + 0.08 * Math.sin(u * 0.3 + i))).add(te.f.scale(0.2 * (h1 - 0.5)))
                    .add(0, fase * 1.3 * te.escala, 0);
            double rb = (0.06 + 0.07 * h3) * te.escala;
            int a = (int) (230 * Math.sin(Math.PI * fase));
            for (int q = 0; q < 8; q++) {
                double ang = Math.PI * 2 * q / 8;
                Vec3 o = bl.scale(Math.cos(ang) * rb).add(bu.scale(Math.sin(ang) * rb));
                quadrado(vc, m, cam, c.add(o), bl, bu, rb * 0.3, 0x7FE8FF, a);
            }
            quadrado(vc, m, cam, c.add(bl.scale(rb * 0.35)).add(bu.scale(rb * 0.35)), bl, bu, rb * 0.18, 0xFFFFFF, a);
        }
    }

    /** Glowing ripples spreading on the ground where each one comes up, and again where it sinks: pixel rings. */
    private static void ondas(VertexConsumer vc, Matrix4f m, Vec3 cam, Tent te, double t) {
        double u = t - te.inicio + 2;
        anel(vc, m, cam, te, u, 0.4, 2.0);
        anel(vc, m, cam, te, u - 3, 0.3, 1.5);
        anel(vc, m, cam, te, t - te.inicio - SOBE - FICA, 0.35, 1.6);
    }

    private static void anel(VertexConsumer vc, Matrix4f m, Vec3 cam, Tent te, double u, double r0, double r1) {
        if (u < 0 || u > 12) {
            return;
        }
        double k = u / 12;
        double r = (r0 + (r1 - r0) * (1 - (1 - k) * (1 - k))) * te.escala, cel = 0.0625 * Math.max(1, te.escala);
        int a = (int) (210 * (1 - k));
        double y = te.base.y + 0.03;
        int seg = Math.max(24, (int) (2 * Math.PI * r / cel));
        Vec3 x = new Vec3(1, 0, 0), z = new Vec3(0, 0, 1);
        for (int i = 0; i < seg; i++) {
            double ang = 2 * Math.PI * i / seg;
            double px = Math.floor((te.base.x + Math.cos(ang) * r) / cel) * cel + cel / 2;
            double pz = Math.floor((te.base.z + Math.sin(ang) * r) / cel) * cel + cel / 2;
            int cor = i % 3 == 0 ? 0xDFFFFF : 0x5FE8FF;
            Vec3 c = new Vec3(px, y, pz);
            quadrado(vc, m, cam, c, x, z, cel / 2, cor, a);
            // and its underside, so it shows from below too
            Vec3 L = x.scale(cel / 2), U = z.scale(cel / 2);
            vert(vc, m, cam, c.add(L).subtract(U), cor, a);
            vert(vc, m, cam, c.subtract(L).subtract(U), cor, a);
            vert(vc, m, cam, c.subtract(L).add(U), cor, a);
            vert(vc, m, cam, c.add(L).add(U), cor, a);
        }
    }
}
