package efeitosmidgard;

import cpmhotkeys.autoridade.*;

import java.util.UUID;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import dev.kosmx.playerAnim.core.util.Vec3f;
import net.minecraft.client.Camera;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelTargetBundle;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.PlayerRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Corte: the mestre dashes through his target almost instantly, cutting on the way in and again on the way back,
 * and brakes sliding on the ground, one hand down, looking at the target. Only then comes the consequence: an X of
 * slash lines through the target, black and white impact frames, a zoom with the surroundings blurred, and with
 * the toggle on, Midgard's Golpear is cast at that moment so the damage lands with it. Enfraquecer goes first.
 *
 * <p>Everything is a look: the real entity never moves. Every client with the mod gets one "corte" order with the
 * path's two ends and plays the same timeline; from the start until well after the end no lightning is seen or
 * heard there (the server's Golpear bolt), see the lightning mixins.
 */
public final class Corte {
    static final boolean ANIMADOR = cpmhotkeys.autoridade.Lancador.carregado("playeranimator");
    /** How far the cut can be started. Midgard's Golpear reaches 10 on the server: further off, the cut plays and it may miss. */
    static final double ALCANCE = 20;
    /** Past this many blocks from the mestre a client shows nothing of the moves, whatever the server still tracks. */
    static final double VISTA = 60;
    /** The moves are heard this far, fading in a straight line. */
    private static final double OUVE = 30;
    /** Lightning stays off this long past the end, for a bolt that comes late. */
    private static final long FOLGA_RAIOS = 2_500;
    /** Time after Enfraquecer for the server to have closed spell mode, if it does. */
    static final long ASSENTAR = 400;
    private static final ResourceLocation POS = ResourceLocation.fromNamespaceAndPath("efeitosmidgard", "corte");

    /** Timeline, in ticks from the start. */
    static final double T_DASH = 3, T_FREIA = 3.35, T_VOLTA = 5, T_DESLIZA = 5.35, T_PARA = 8, T_PARADO = 4.25, T_CONSEQ = 19,
            T_LEVANTA = 32, T_FIM = 40;
    /** The cut's marks outlast the body's move: the X and the screen go on this long after the consequence. */
    /** How long the spells may wait for the server's list; the cut itself never waits for them. */
    private static final double T_DESISTE = 140;
    /** The mestre's last cut, over on screen, with its spells still to finish. */
    private static Golpe resto;
    /** The mestre's cut holds here, right before the X, until Golpear goes: X, sound and blood come with the spell. */
    private static final double T_X = T_CONSEQ - 0.3;
    /** How long past the X's time the cut holds for Golpear before it goes on without it. */
    private static final double SEGURA_X = 40;
    /** How long the cut waits for the server's list before going without its spells. */
    private static final double T_SEM_LISTA = 60;
    /** The aim stays on the target this long after Golpear is pressed: the server swings at the crosshair, and late. */
    static final long SOLTA_MS = 2_000;
    /** The mestre's cut waiting for Enfraquecer, which goes first; the picture starts right after it. */
    private static Golpe esperando;
    private static final double DURA_X = 24, DURA_TELA = 28, T_RESTO = T_CONSEQ + DURA_TELA + 1;

    /** Dev test clock in ticks (frames are saved one by one, so real time can't drive it), NaN normally. */
    static double relogio = Double.NaN;

    /** The ghost being drawn now is this many ticks behind (read by CorteAnim). */
    static double atraso;
    private static final boolean EMOTECRAFT = cpmhotkeys.autoridade.Lancador.carregado("emotecraft");
    /** Dev: play only the Emotecraft emote, as the players without this mod see the cut. */
    static final boolean SO_EMOTE = Boolean.getBoolean("autoridade.corte.soemote");

    /** The one cut being played on this client (there is one mestre). */
    private static Golpe atual;
    private static long semRaiosAte;
    private static Preparo preparo;

    private Corte() {}

    // ---------- lightning ----------

    /** True while no lightning may be seen or heard here. */
    public static boolean semRaios() {
        return System.currentTimeMillis() < semRaiosAte;
    }

    static void silenciar(double ticks) {
        semRaiosAte = Math.max(semRaiosAte, System.currentTimeMillis() + (long) (ticks * 50) + FOLGA_RAIOS);
    }

    // ---------- mestre ----------

    /** The panel's Corte, on the player in the crosshair. */
    static void aplicar() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer eu = mc.player;
        if (eu == null || mc.level == null) {
            return;
        }
        if (atual != null || preparo != null || esperando != null) {
            Mestre.mensagem(Component.translatable("message.cpmhotkeys.corte.ocupado"));
            return;
        }
        Entity alvo = Mestre.vivoNaMira();
        if (alvo == null) {
            Mestre.mensagem(Component.translatable("message.cpmhotkeys.corte.sem_mira"));
            return;
        }
        double d = eu.getEyePosition().distanceTo(alvo.position().add(0, alvo.getBbHeight() * 0.6, 0));
        if (Mestre.corteGolpear && d > ALCANCE) {
            Mestre.mensagem(Component.translatable("message.cpmhotkeys.corte.longe", String.format("%.1f", d)));
            return;
        }
        mc.setScreen(null);
        comecar(alvo, Mestre.corteGolpear);
    }

    /** The mestre's cut on {@code alvo}; with {@code magias}, Enfraquecer first and then the cut, as Golpear needs that gap. */
    static void comecar(Entity alvo, boolean magias) {
        LocalPlayer eu = Minecraft.getInstance().player;
        comecar(new Golpe(eu, alvo, eu.position(), alvo.position(), alvo.getBbHeight()), magias);
    }

    /** True while a cut or a Solar Punch runs or waits for its spells. */
    static boolean ocupado() {
        return atual != null || preparo != null || esperando != null;
    }

    /** As above with the blow already made: the Corte or the Solar Punch. */
    static void comecar(Golpe g, boolean magias) {
        if (magias && emRecarga()) {
            return;
        }
        silenciar(T_FIM + 60);
        resto = null;
        g.local = true;
        g.magias = magias;
        if (magias) {
            preparo = new Preparo(g.alvo, g);
            esperando = g;
        } else {
            partir(g);
        }
    }

    /** Enfraquecer is out: the cut starts here and on everyone's screen, from where the target is now. */
    private static void partir(Golpe g) {
        if (g.desiste()) {
            if (g.ligouF && Skills.vistaDepois(g.fMs)) {
                tecla(Minecraft.getInstance().options.keySwapOffhand); // spell mode back off, as it was
            }
            return;
        }
        LocalPlayer eu = Minecraft.getInstance().player;
        Entity alvo = g.alvo;
        g.zerar();
        iniciar(g);
        Vec3 a = eu.position(), t = alvo.position();
        UUID alvoId = alvo.getUUID();
        Mestre.ordem(g.chave(), Mestre.visiveis(), o -> {
            o.addProperty("mestre", eu.getUUID().toString());
            o.addProperty("nome", eu.getGameProfile().getName());
            o.addProperty("alvo", alvoId.toString());
            o.addProperty("alvoN", alvo.getId());
            o.addProperty("ax", a.x);
            o.addProperty("ay", a.y);
            o.addProperty("az", a.z);
            o.addProperty("tx", t.x);
            o.addProperty("ty", t.y);
            o.addProperty("tz", t.z);
            o.addProperty("th", alvo.getBbHeight());
        }, false);
    }

    /** True, telling the mestre, if Golpear is recharging: then nothing of the cut starts. Enfraquecer is just skipped. */
    private static boolean emRecarga() {
        return Recargas.avisar("Golpear");
    }

    private static void tickEspera(Minecraft mc) {
        Golpe g = esperando;
        if (mc.level == null || mc.player == null || g.alvo.isRemoved()) {
            esperando = null;
            preparo = null;
            if (g.ligouF && mc.player != null) {
                tecla(mc.options.keySwapOffhand); // nothing to cast any more
            }
        } else if (preparo == null) {
            esperando = null;
            partir(g);
        }
    }

    /** True while this cut still needs the mestre's aim on the target. */
    private static boolean segura(Golpe g) {
        return g != null && g.local && (!g.acabou()
                || (g.magias && (!g.lancou || System.currentTimeMillis() - g.lancouMs < SOLTA_MS)));
    }

    /** Enfraquecer on its way, before the cut or while it already plays. */
    private static final class Preparo {
        final Entity alvo;
        final Golpe g;
        int etapa, ticks;

        Preparo(Entity alvo, Golpe g) {
            this.alvo = alvo;
            this.g = g;
        }

        /** The aim is free while the list is on its way, and held from Enfraquecer on. */
        boolean mirando() {
            return etapa >= 2;
        }
    }

    /** Mestre's END tick: spell mode on and Enfraquecer, the aim on the target as the cut holds it. */
    private static void tickPreparo(Minecraft mc) {
        Preparo pr = preparo;
        LocalPlayer eu = mc.player;
        if (eu == null || pr.alvo.isRemoved() || pr.g.corrido() > T_DESISTE) {
            pr.g.lancou = true;
            preparo = null;
            return;
        }
        if (pr.mirando()) {
            travar(eu, peito(pr.alvo));
        }
        pr.ticks++;
        switch (pr.etapa) {
            case 0 -> {
                if (Skills.aberta(1_200)) {
                    pr.etapa = 2;
                    pr.ticks = 0;
                } else {
                    tecla(mc.options.keySwapOffhand);
                    pr.g.ligouF = true;
                    pr.g.fMs = System.currentTimeMillis();
                    pr.etapa = 1;
                    pr.ticks = 0;
                }
            }
            case 1 -> {
                if (Skills.vistaDepois(pr.g.fMs) && Skills.slot("enfraquecer") >= 0) {
                    Rede.LOG.info("Corte: lista em {} ms, t={}", System.currentTimeMillis() - pr.g.fMs,
                            String.format("%.1f", pr.g.corrido()));
                    if (emRecarga()) { // a cooldown only this list told about
                        tecla(mc.options.keySwapOffhand);
                        preparo = null;
                        esperando = null;
                        return;
                    }
                    pr.etapa = 2;
                    pr.ticks = 0;
                } else if (pr.g.corrido() > T_SEM_LISTA) {
                    Rede.LOG.info("Corte: a lista nao veio");
                    Mestre.mensagem(Component.translatable("message.cpmhotkeys." + pr.g.chave() + ".sem_lista"));
                    pr.g.lancou = true;
                    pr.g.semX = true;
                    pr.etapa = 3;
                }
            }
            case 2 -> {
                if (pr.ticks < 2) {
                    return; // the aim locks here, and the server must have it before the spell
                }
                int s = Skills.slot("enfraquecer");
                if (Recargas.ativa("Enfraquecer") || (s >= 0 && !Skills.pronta("enfraquecer"))) {
                    Rede.LOG.info("Corte: Enfraquecer em recarga, pulado");
                } else if (s >= 0) {
                    tecla(mc.options.keyHotbarSlots[s]);
                    Rede.LOG.info("Corte: Enfraquecer (slot {}) em t={}", s + 1,
                            String.format("%.1f", pr.g.corrido()));
                    pr.g.cliqueMs = System.currentTimeMillis();
                } else {
                    Mestre.mensagem(Component.translatable("message.cpmhotkeys." + pr.g.chave() + ".sem_magia", "Enfraquecer"));
                }
                pr.etapa = 4;
                pr.ticks = 0;
            }
            case 4 -> {
                if (pr.ticks >= 3) {
                    pr.etapa = 3;
                }
            }
            default -> preparo = null;
        }
    }

    /**
     * Golpear right on the consequence: the number the server gave, pressed. F is Enfraquecer's business only, a second
     * one here would close the mode. The server's list can come late, even after the cut: then this waits, see {@link #resto}.
     */
    private static void tickMagias(Minecraft mc, Golpe g) {
        double t = g.corrido();
        if (!g.magias || preparo != null || g.lancou || t < T_X) {
            return;
        }
        if (t > T_CONSEQ + SEGURA_X || (g.alvo != null && g.alvo.isRemoved())) {
            Rede.LOG.info("Corte: Golpear nao saiu, a lista nao voltou depois do Enfraquecer");
            Mestre.mensagem(Component.translatable("message.cpmhotkeys.corte.sem_magia", "Golpear"));
            g.semGolpear();
            return;
        }
        if (System.currentTimeMillis() - g.cliqueMs < ASSENTAR || !Skills.vistaDepois(g.cliqueMs + 150)) {
            return; // pressed before the server sends the list back after Enfraquecer, Golpear is lost
        }
        int s = Skills.slot("golpear");
        if (s >= 0 && Skills.pronta("golpear")) {
            g.soltar();
            tecla(mc.options.keyHotbarSlots[s]);
            Rede.LOG.info("Corte: Golpear (slot {}) em t={}", s + 1, String.format("%.1f", t));
        } else {
            Rede.LOG.info("Corte: Golpear fora da lista ou em recarga: {}", Skills.lista());
            Mestre.mensagem(Component.translatable("message.cpmhotkeys.corte.sem_magia", "Golpear"));
            g.semGolpear();
        }
    }

    /** After the cut, what is still to go: Golpear with the aim on the target, then spell mode back off. */
    private static void tickResto(Minecraft mc) {
        Golpe g = resto;
        if (mc.level == null || mc.player == null || g.p.isRemoved()) {
            resto = null;
            return;
        }
        travar(mc.player, g.alvoPeito());
        if (System.currentTimeMillis() - g.lancouMs > SOLTA_MS) {
            if (g.ligouF && Skills.vistaDepois(g.fMs)) {
                tecla(mc.options.keySwapOffhand); // spell mode back off, as it was
            }
            resto = null;
        }
    }

    static void tecla(KeyMapping k) {
        KeyMapping.click(cpmhotkeys.autoridade.Plataforma.tecla(k));
    }

    /** The mestre's aim stays on the target's chest: Golpear goes to whoever is in the crosshair. */
    static void travar(LocalPlayer eu, Vec3 alvo) {
        Vec3 d = alvo.subtract(eu.getEyePosition());
        float yaw = (float) (Math.toDegrees(Math.atan2(d.z, d.x)) - 90);
        float pitch = (float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z)));
        eu.setYRot(yaw);
        eu.setXRot(pitch);
        eu.yRotO = yaw;
        eu.xRotO = pitch;
        eu.setYHeadRot(yaw);
        eu.yHeadRotO = yaw;
    }

    /** True while the mestre's own mouse and movement keys do nothing (aim locked on the target). */
    public static boolean travado() {
        return (preparo != null && preparo.mirando()) || segura(atual) || resto != null || Tentaculos.travado();
    }

    /** Called from the START tick and every frame, so nothing turns the view off the target in between. */
    public static void manterMira() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return;
        }
        Vec3 tentaculo = Tentaculos.miraTravada();
        if (tentaculo != null) {
            travar(mc.player, tentaculo);
        } else if (preparo != null && preparo.mirando() && !preparo.alvo.isRemoved()) {
            travar(mc.player, peito(preparo.alvo));
        } else if (segura(atual)) {
            travar(mc.player, atual.alvoPeito());
        } else if (resto != null) {
            travar(mc.player, resto.alvoPeito());
        }
    }

    static Vec3 peito(Entity e) {
        return e.position().add(0, e.getBbHeight() * 0.6, 0);
    }

    // ---------- every client ----------

    /** Makes the blow an order describes. */
    interface Fabrica {
        Golpe de(AbstractClientPlayer p, Entity alvo, Vec3 a, Vec3 t, double h);
    }

    /** The "corte" order. */
    static void receber(JsonObject o) {
        receber(o, Golpe::new);
    }

    /** An order that starts a blow: the Corte or the Solar Punch. */
    static void receber(JsonObject o, Fabrica fabrica) {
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
                // network ids are the server's, the same on every client; the UUID guards against a reused id
                alvo = e != null && e.getUUID().toString().equals(o.get("alvo").getAsString()) ? e : null;
            }
            double h = o.has("th") ? o.get("th").getAsDouble() : 1.8;
            silenciar(T_FIM + 20);
            if (!(m instanceof AbstractClientPlayer mestre)) {
                Rede.LOG.info("Corte de um mestre fora de vista");
                return;
            }
            if (longe(mc, mestre)) {
                return;
            }
            if (m == mc.player && atual != null && atual.local) {
                Rede.LOG.info("Corte: ordem propria ignorada");
                return; // our own order coming back must not take the spells' cut away
            }
            iniciar(fabrica.de(mestre, alvo, m.position().distanceTo(a) < 3 ? m.position() : a,
                    alvo != null ? alvo.position() : t, h));
        } catch (RuntimeException e) {
            Rede.LOG.warn("Corte inválido: {}", o, e);
        }
    }

    private static void iniciar(Golpe g) {
        if (atual != null && ANIMADOR) {
            CorteAnim.parar(atual.p);
        }
        g.emitir();
        if (SO_EMOTE) {
            return; // dev: only what the players without this mod see
        }
        atual = g;
        silenciar(T_FIM + 20);
        if (ANIMADOR) {
            CorteAnim.tocar(g.p, g);
        }
    }

    /** END tick. */
    public static void tick(Minecraft mc) {
        if (preparo != null) {
            tickPreparo(mc);
        }
        if (esperando != null) {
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
        if (g.local && mc.player != null) {
            if (segura(g)) {
                travar(mc.player, g.alvoPeito());
            }
            g.lancar(mc);
        }
        g.atualizarAlvo();
        g.sons(mc);
        if (g.tempo() > g.restoEm()) {
            if (g.local && g.magias) {
                resto = g; // the spells outlast the picture if the list was late
            }
            atual = null;
        }
    }

    // ---------- the cut ----------

    static class Golpe {
        final AbstractClientPlayer p;
        final Entity alvo;
        long inicio = System.nanoTime();
        double inicioRelogio = relogio;
        Vec3 a;
        Vec3 t;
        final double h;
        Vec3 d, pFim, p2, q;
        double dist, t1, t2;
        boolean local, magias, ligouF, lancou, semX;
        long fMs, cliqueMs, lancouMs;
        private double ultimoSom = -1, segurado;
        Pose[] poses;
        double[] tempos;
        /** The mestre's corner camera for this cut, fixed once: x, y, z, yaw, pitch. */
        double[] cena;

        Golpe(AbstractClientPlayer p, Entity alvo, Vec3 a, Vec3 t, double h) {
            this.p = p;
            this.alvo = alvo;
            this.a = a;
            this.t = t;
            this.h = h;
            calcular();
        }

        /** The order's name, also the start of its messages' keys. */
        String chave() {
            return "corte";
        }

        /** Its name as an emote. */
        String titulo() {
            return "Corte";
        }

        /** The last tick the body moves. */
        double fim() {
            return T_FIM;
        }

        /** The picture's time at which it is over on screen, marks included. */
        double restoEm() {
            return T_RESTO;
        }

        /** True if, its spells gone wrong before the start, nothing of it is to be seen. */
        boolean desiste() {
            return false;
        }

        /** Emotecraft relays this to everyone; whoever has this mod plays CorteAnim over it. */
        void emitir() {
            if (local && ANIMADOR && EMOTECRAFT) {
                EmotecraftPonte.tocar(CorteAnim.emote(this), titulo());
            }
        }

        /** The mestre's END tick, for the spell that lands the blow. */
        void lancar(Minecraft mc) {
            tickMagias(mc, this);
        }

        /** Whether the golden ghosts show at {@code t}. */
        boolean fantasma(double t) {
            return t > 2.5 && t < T_PARA + 2;
        }

        /** Ticks between one golden ghost and the next: a slower dash needs them further back. */
        double passoFantasma() {
            return 0.45;
        }

        /** What else it draws, in the lightning buffer. */
        void desenhoExtra(VertexConsumer vc, Matrix4f m, Vec3 cam, double t) {}

        /** The clock starts now, with both where they stand now: the wait left the mestre free to move. */
        void zerar() {
            inicio = System.nanoTime();
            inicioRelogio = relogio;
            a = p.position();
            t = alvo.position();
            calcular();
        }

        /** The picture's time: on the mestre's own cut it holds at {@link #T_X} until Golpear goes. */
        double tempo() {
            double c = corrido() - segurado;
            return local && magias && !lancou ? Math.min(c, T_X) : c;
        }

        /** Time since the start, holds included. */
        double corrido() {
            if (!Double.isNaN(relogio)) {
                return relogio - inicioRelogio;
            }
            return (System.nanoTime() - inicio) / 5e7;
        }

        /** Golpear is out: the picture goes on from the hold, into the X. */
        void soltar() {
            segurado = Math.max(0, corrido() - T_X);
            lancou = true;
            lancouMs = System.currentTimeMillis();
        }

        /** Golpear will not go: no X, no sound, no blood; the mestre just gets up. */
        void semGolpear() {
            soltar();
            semX = true;
            segurado = corrido() - T_LEVANTA;
        }

        boolean acabou() {
            return tempo() > T_FIM;
        }

        /** The path follows its entity until the first cut lands (the dash homes in); then it is fixed. */
        void atualizarAlvo() {
            if (alvo != null && !alvo.isRemoved() && tempo() < t1) {
                t = alvo.position();
                calcular();
            }
        }

        void calcular() {
            Vec3 hz = new Vec3(t.x - a.x, 0, t.z - a.z);
            dist = hz.length();
            if (dist < 0.3) {
                float y = p.getYRot();
                hz = new Vec3(-Math.sin(Math.toRadians(y)), 0, Math.cos(Math.toRadians(y)));
                dist = 0.3;
            }
            d = hz.normalize();
            Vec3 tc = new Vec3(t.x, a.y, t.z);
            if (dist <= 0.3) {
                tc = a.add(d.scale(0.3));
            }
            pFim = tc.add(d.scale(2.5));
            p2 = pFim.add(d.scale(0.5));
            double qd = Math.min(dist, Math.max(1.2, 0.35 * dist));
            q = tc.subtract(d.scale(qd));
            t1 = T_DASH + (T_FREIA - T_DASH) * dist / (dist + 2.5);
            t2 = T_VOLTA + (T_DESLIZA - T_VOLTA) * 3.0 / (3.0 + qd);
            montarPoses();
        }

        /** Where the body is at {@code t} (feet). */
        Vec3 posicao(double t) {
            Vec3 pos;
            if (t < T_DASH) {
                pos = a;
            } else if (t < T_FREIA) {
                pos = a.lerp(pFim, (t - T_DASH) / (T_FREIA - T_DASH));
            } else if (t < T_PARADO) {
                double u = (t - T_FREIA) / (T_PARADO - T_FREIA);
                pos = pFim.lerp(p2, 1 - (1 - u) * (1 - u));
            } else if (t < T_VOLTA) {
                pos = p2;
            } else if (t < T_DESLIZA) {
                pos = p2.lerp(q, (t - T_VOLTA) / (T_DESLIZA - T_VOLTA));
            } else if (t < T_PARA) {
                double u = (t - T_DESLIZA) / (T_PARA - T_DESLIZA);
                pos = q.lerp(a, 1 - (1 - u) * (1 - u));
            } else {
                pos = a;
            }
            // up or down toward the target's height along the way
            double s = Mth.clamp(pos.subtract(a).dot(d) / Math.max(dist, 0.3), 0, 1);
            return new Vec3(pos.x, a.y + (this.t.y - a.y) * s, pos.z);
        }

        /** Which way the body faces: toward the target, turned around past it, then back facing it while sliding. */
        Vec3 frente(double t) {
            double phi = Math.PI * suave(T_FREIA, T_VOLTA, t) + Math.PI * suave(T_DESLIZA, T_PARA + 1, t);
            double c = Math.cos(phi), s = Math.sin(phi);
            return new Vec3(d.x * c - d.z * s, 0, d.x * s + d.z * c);
        }

        Vec3 alvoPeito() {
            if (alvo != null && !alvo.isRemoved()) {
                return peito(alvo);
            }
            return t.add(0, h * 0.6, 0);
        }

        /** How much of the animation shows: eases in, holds, eases back into the normal pose at the end. */
        double peso(double t) {
            return suave(0, 1.5, t) * (1 - suave(T_LEVANTA, T_FIM, t));
        }

        // ---------- poses ----------

        static final class Pose {
            final float agacha, inclina, rola, dobraTronco, cotoveloD, cotoveloE, joelhoD, joelhoE;
            final Vec3f bracoD, bracoE, pernaD, pernaE;
            final float[] v;

            Pose(float... v) {
                this.v = v;
                agacha = v[0];
                inclina = v[1];
                rola = v[2];
                dobraTronco = v[3];
                bracoD = new Vec3f(v[4], v[5], v[6]);
                cotoveloD = v[7];
                bracoE = new Vec3f(v[8], v[9], v[10]);
                cotoveloE = v[11];
                pernaD = new Vec3f(v[12], v[13], v[14]);
                joelhoD = v[15];
                pernaE = new Vec3f(v[16], v[17], v[18]);
                joelhoE = v[19];
            }
        }

        //                                agacha inclina rola dobra | bracoD x y z cot | bracoE x y z cot | pernaD x y z joelho | pernaE x y z joelho
        private static final Pose PREPARO = new Pose(-0.25f, -0.35f, 0, 0.2f, 0.7f, 0, 0.5f, 0.3f, -0.6f, 0.3f, -0.2f, 0.6f,
                -0.6f, 0, 0, 0.9f, 0.5f, 0, 0, 0.6f);
        private static final Pose CORRIDA = new Pose(-0.35f, -0.75f, 0, 0.25f, 0.9f, 0.3f, 0.9f, 0.2f, 0.6f, 0, -0.3f, 0.4f,
                -1.0f, 0, 0, 1.0f, 0.8f, 0, 0, 0.3f);
        private static final Pose CORTE1 = new Pose(-0.35f, -0.6f, -0.15f, 0.25f, -1.5f, -0.9f, -0.2f, 0.1f, 0.6f, 0, -0.4f, 0.4f,
                -1.0f, 0, 0, 1.0f, 0.8f, 0, 0, 0.3f);
        private static final Pose FREIO = new Pose(-0.4f, -0.3f, 0, 0.3f, -1.2f, -0.7f, 0.2f, 0.2f, -0.5f, 0, -0.7f, 0.3f,
                -1.2f, 0, 0.3f, 1.2f, 1.0f, 0, -0.3f, 0.8f);
        private static final Pose CORRIDA2 = new Pose(-0.35f, -0.75f, 0, 0.25f, -1.6f, -1.0f, -0.3f, 0.2f, 0.6f, 0, -0.3f, 0.4f,
                -1.0f, 0, 0, 1.0f, 0.8f, 0, 0, 0.3f);
        private static final Pose CORTE2 = new Pose(-0.4f, -0.55f, 0.15f, 0.25f, -1.0f, 0.9f, 1.2f, 0.1f, 0.6f, 0, -0.4f, 0.4f,
                -1.0f, 0, 0, 1.0f, 0.8f, 0, 0, 0.3f);
        static final Pose DESLIZE = new Pose(-0.44f, -0.55f, 0.3f, 0.2f, 0.45f, 0.1f, 0.45f, 0.7f, -0.75f, 0, -0.05f, 0.15f,
                -1.75f, 0, 0.15f, 0.6f, 0.68f, 0, -0.05f, 0.7f);

        void montarPoses() {
            double c1 = Math.max(T_DASH + 0.05, t1 - 0.4), c2 = Math.max(T_VOLTA + 0.05, t2 - 0.4);
            tempos = new double[] {1.5, T_DASH, c1, t1 + 0.6, T_PARADO, T_VOLTA - 0.3, T_VOLTA, c2, t2 + 0.6, T_PARA + 0.5, T_LEVANTA};
            poses = new Pose[] {PREPARO, CORRIDA, CORRIDA, CORTE1, FREIO, FREIO, CORRIDA2, CORRIDA2, CORTE2, DESLIZE,
                    DESLIZE};
            for (int i = 1; i < tempos.length; i++) {
                tempos[i] = Math.max(tempos[i], tempos[i - 1] + 0.05);
            }
        }

        Pose pose(double t) {
            if (t <= tempos[0]) {
                return poses[0];
            }
            for (int i = 1; i < tempos.length; i++) {
                if (t < tempos[i]) {
                    float u = (float) suave(tempos[i - 1], tempos[i], t);
                    float[] x = poses[i - 1].v, y = poses[i].v, r = new float[x.length];
                    for (int k = 0; k < r.length; k++) {
                        r[k] = x[k] + (y[k] - x[k]) * u;
                    }
                    return new Pose(r);
                }
            }
            return poses[poses.length - 1];
        }

        // ---------- sound ----------

        void sons(Minecraft mc) {
            double t = tempo();
            double antes = ultimoSom;
            ultimoSom = t;
            Vec3 aqui = posicao(t);
            if (passou(antes, t, 0.3)) {
                som(mc, a, SoundEvents.PLAYER_ATTACK_SWEEP, 0.5f, 0.5f);
            }
            if (passou(antes, t, T_DASH)) {
                som(mc, a, SoundEvents.BREEZE_WIND_CHARGE_BURST.value(), 0.9f, 1.6f);
                som(mc, a, SoundEvents.TRIDENT_RIPTIDE_1.value(), 0.7f, 1.8f);
            }
            if (passou(antes, t, t1)) {
                som(mc, this.t, SoundEvents.PLAYER_ATTACK_SWEEP, 1.0f, 1.8f);
            }
            if (passou(antes, t, T_VOLTA)) {
                som(mc, p2, SoundEvents.BREEZE_WIND_CHARGE_BURST.value(), 0.8f, 1.8f);
            }
            if (passou(antes, t, t2)) {
                som(mc, this.t, SoundEvents.PLAYER_ATTACK_SWEEP, 1.0f, 1.5f);
            }
            // skidding: gravel under the feet, fading
            for (double k = T_FREIA; k < T_PARADO; k += 1) {
                if (passou(antes, t, k)) {
                    som(mc, aqui, SoundEvents.GRAVEL_STEP, (float) (0.9 - (k - T_FREIA) * 0.2), 0.8f);
                }
            }
            for (double k = T_DESLIZA; k < T_PARA; k += 2) {
                if (passou(antes, t, k)) {
                    float f = (float) (1 - (k - T_DESLIZA) / (T_PARA - T_DESLIZA));
                    som(mc, aqui, k == T_DESLIZA ? SoundEvents.GRAVEL_HIT : SoundEvents.GRAVEL_STEP, 0.3f + 0.7f * f,
                            0.7f + 0.2f * f);
                }
            }
            if (!semX && passou(antes, t, T_CONSEQ)) {
                Vec3 c = alvoPeito();
                // the X opens: one sharp blade slice and a short wet gush, nothing that rings on
                som(mc, c, SOM_X, 1.0f, 1.0f);
            }
            if (passou(antes, t, T_LEVANTA + 1)) {
                som(mc, a, SoundEvents.ARMOR_EQUIP_GENERIC.value(), 0.6f, 1.2f);
            }
        }

        static boolean passou(double antes, double agora, double marco) {
            return antes < marco && agora >= marco;
        }

        private static final SoundEvent SOM_X = SoundEvent.createVariableRangeEvent(
                ResourceLocation.fromNamespaceAndPath("efeitosmidgard", "corte_x"));

        private static void som(Minecraft mc, Vec3 em, SoundEvent s, float vol, float tom) {
            soar(mc, em, s, vol, tom);
        }
    }

    static double suave(double de, double ate, double t) {
        double u = Mth.clamp((t - de) / (ate - de), 0, 1);
        return u * u * (3 - 2 * u);
    }

    // ---------- camera ----------

    /** Shake for Tremor, in degrees. */
    public static float tremor() {
        Golpe g = atual;
        if (g == null || !perto(g)) {
            return 0;
        }
        double t = g.tempo();
        double k = 0;
        k = Math.max(k, pico(t, g.t1, 0.7, 3));
        k = Math.max(k, pico(t, g.t2, 0.7, 3));
        if (!g.semX) {
            k = Math.max(k, pico(t, T_CONSEQ, 3.0, 8));
        }
        return (float) k;
    }

    private static double pico(double t, double em, double forca, double dura) {
        if (t < em) {
            return 0;
        }
        return forca * Math.exp(-(t - em) / dura * 3);
    }

    /** A sharp, unsmoothed pitch kick on the consequence, in degrees. */
    public static float chute() {
        Golpe g = atual;
        if (g == null || !perto(g)) {
            return 0;
        }
        double t = g.tempo() - T_CONSEQ;
        return t < 0 || g.semX ? 0 : (float) (-2.2 * Math.exp(-t / 2.5) * Math.cos(t * 1.3));
    }

    /** First person: the mestre's eyes ride along with his body. Offset from the real eyes, or null. */
    public static Vec3 olhos(float pt) {
        Golpe g = atual;
        Minecraft mc = Minecraft.getInstance();
        if (g == null || !g.local || !ANIMADOR || !mc.options.getCameraType().isFirstPerson()) {
            return null;
        }
        double t = g.tempo();
        double w = g.peso(t);
        Vec3 rel = g.posicao(t).subtract(g.p.getPosition(pt)).scale(w);
        return rel.add(0, g.pose(t).agacha * w * 0.8, 0);
    }

    /** The view the mestre had before the cut took it over, or null when the corner camera is not on. */
    private static net.minecraft.client.CameraType antesCena;

    /**
     * The mestre's own client only, while his cut runs: a third-person view from about 5 blocks off, at a corner of
     * the run, framing him and the target; the view he had comes back when it ends. x, y, z, yaw, pitch, or null.
     */
    public static double[] cinema(float pt) {
        Golpe g = atual;
        Minecraft mc = Minecraft.getInstance();
        if (g == null || !g.local || g.p != mc.player || mc.level == null) {
            if (antesCena != null) {
                mc.options.setCameraType(antesCena);
                antesCena = null;
            }
            return null;
        }
        if (antesCena == null) {
            antesCena = mc.options.getCameraType();
        }
        if (mc.options.getCameraType() != net.minecraft.client.CameraType.THIRD_PERSON_BACK) {
            // held for the whole cut: the emote ending or another mod may put the first person back halfway
            mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
        }
        if (g.cena == null) {
            g.cena = enquadrar(mc, g);
        }

        return g.cena;
    }

    private static double[] enquadrar(Minecraft mc, Golpe g) {
        Vec3 de = g.a, ate = g.t;
        Vec3 dir = new Vec3(ate.x - de.x, 0, ate.z - de.z);
        dir = dir.lengthSqr() < 1e-4 ? Vec3.directionFromRotation(0, g.p.getYRot()).multiply(1, 0, 1).normalize()
                : dir.normalize();
        Vec3 olho = de.add(0, 1.6, 0);
        Vec3 melhor = null;
        double folga = -1;
        for (int lado = -1; lado <= 1; lado += 2) {
            // behind and to one side, 5 blocks from the start, a little above; the side with more room wins
            Vec3 lateral = new Vec3(-dir.z * lado, 0, dir.x * lado);
            Vec3 quer = de.add(dir.scale(-3.0)).add(lateral.scale(4.0)).add(0, 2.2, 0);
            var hit = mc.level.clip(new net.minecraft.world.level.ClipContext(olho, quer,
                    net.minecraft.world.level.ClipContext.Block.VISUAL, net.minecraft.world.level.ClipContext.Fluid.NONE,
                    g.p));
            Vec3 pos = quer;
            if (hit.getType() != net.minecraft.world.phys.HitResult.Type.MISS) {
                Vec3 v = hit.getLocation().subtract(olho);
                pos = olho.add(v.scale(Math.max(0, (v.length() - 0.3) / v.length())));
            }
            double livre = pos.distanceTo(olho);
            if (livre > folga + 0.01) {
                folga = livre;
                melhor = pos;
            }
        }
        Vec3 foco = de.add(ate).scale(0.5).add(0, 0.9, 0);
        Vec3 para = foco.subtract(melhor);
        double yaw = Math.toDegrees(Math.atan2(para.z, para.x)) - 90;
        double pitch = -Math.toDegrees(Math.atan2(para.y, Math.hypot(para.x, para.z)));
        return new double[] {melhor.x, melhor.y, melhor.z, yaw, pitch};
    }

    /** Whether whoever is watching is the one being cut, from inside their own head. */
    private static boolean vitima(Minecraft mc, Golpe g) {
        return g.alvo != null && g.alvo == mc.getCameraEntity() && mc.options.getCameraType().isFirstPerson();
    }

    /** Minecraft stops a sound at 16 blocks unless it is played louder, so the fading is done here: quiet ones stay quiet. */
    static void soar(Minecraft mc, Vec3 em, SoundEvent s, float vol, float tom) {
        double d = mc.gameRenderer.getMainCamera().getPosition().distanceTo(em);
        if (d < OUVE) {
            mc.getSoundManager().play(new SimpleSoundInstance(s.location(), SoundSource.PLAYERS, vol * (float) (1 - d / OUVE), tom,
                    mc.level.random, false, 0, SoundInstance.Attenuation.NONE, em.x, em.y, em.z, false));
        }
    }

    static boolean longe(Minecraft mc, Player mestre) {
        return mestre != mc.player && mc.player != null && mc.player.distanceTo(mestre) > VISTA;
    }

    private static boolean perto(Golpe g) {
        Minecraft mc = Minecraft.getInstance();
        return mc.gameRenderer.getMainCamera().getPosition().distanceTo(g.t) < 48;
    }

    // ---------- drawing ----------

    /** AFTER_ENTITIES: the golden ghosts of the dash and the slash lines. */
    public static void desenhar(Cena ctx) {
        Golpe g = atual;
        Minecraft mc = Minecraft.getInstance();
        if (g == null || mc.level == null) {
            return;
        }
        Camera cam = ctx.camera();
        Vec3 c = cam.getPosition();
        float pt = ctx.pt();
        PoseStack pose = ctx.matrixStack() != null ? ctx.matrixStack() : new PoseStack();
        MultiBufferSource.BufferSource fonte = mc.renderBuffers().bufferSource();
        double t = g.tempo();
        try {
            if (ANIMADOR && g.fantasma(t)) {
                fantasmas(mc, g, pose, fonte, c, pt, t);
            }
        } catch (RuntimeException e) {
            Rede.LOG.warn("Corte: fantasma falhou", e);
        } finally {
            atraso = 0;
        }
        VertexConsumer vc = fonte.getBuffer(RenderType.lightning());
        Matrix4f m = pose.last().pose();
        Vec3 sobe = new Vec3(0, 1.0, 0);
        // the blade's streak along each dash, gone in a few ticks
        rastro(vc, m, c, g.a.add(sobe), g.pFim.add(sobe), t, g.t1, 0.3f);
        rastro(vc, m, c, g.p2.add(sobe), g.q.add(sobe), t, g.t2, 0.3f);
        // the consequence: an X through the target, facing the camera
        if (!g.semX && t >= T_CONSEQ - 0.2 && t < T_CONSEQ + DURA_X) {
            Vector3f l = cam.getLeftVector(), u = cam.getUpVector();
            Vec3 dir = new Vec3(-l.x, -l.y, -l.z), cima = new Vec3(u.x, u.y, u.z);
            Vec3 e1 = dir.add(cima.scale(0.85)).normalize(), e2 = dir.subtract(cima.scale(0.85)).normalize();
            Vec3 centro = vitima(mc, g) ? c.add(new Vec3(cam.getLookVector()).scale(1.6)) : g.alvoPeito();
            corteX(vc, m, c, centro, e1, t - T_CONSEQ + 0.2);
            corteX(vc, m, c, centro, e2.scale(-1), t - T_CONSEQ - 0.6);
        }
        g.desenhoExtra(vc, m, c, t);
        fonte.endBatch(RenderType.lightning());
    }

    private static void rastro(VertexConsumer vc, Matrix4f m, Vec3 cam, Vec3 de, Vec3 ate, double t, double em,
            float largura) {
        double u = t - em;
        if (u < -0.6 || u > 14 || de.distanceToSqr(ate) < 1e-4) {
            return;
        }
        float a = (float) (u < 0 ? (u + 0.6) / 0.6 : 1 - suave(3, 14, u));
        // past both ends of the dash
        Vec3 alem = ate.subtract(de).normalize().scale(1.5);
        Vec3 x = de.subtract(alem), y = ate.add(alem);
        faixa(vc, m, cam, x, y, largura * 2.2f, 0xFFC94A, a * 0.5f);
        faixa(vc, m, cam, x, y, largura * 0.5f, 0xFFFFFF, a * 0.95f);
    }

    /** One stroke of the X: drawn out from one end in a tick and a half, then thins and fades. */
    private static void corteX(VertexConsumer vc, Matrix4f m, Vec3 cam, Vec3 centro, Vec3 eixo, double u) {
        if (u < 0) {
            return;
        }
        double meio = 4.2;
        double cresce = Mth.clamp(u / 1.5, 0, 1);
        float some = (float) (1 - suave(14, 23, u));
        float fino = (float) (1 - 0.6 * suave(12, 23, u));
        Vec3 de = centro.subtract(eixo.scale(meio));
        Vec3 ate = de.add(eixo.scale(meio * 2 * cresce));
        faixa(vc, m, cam, de, ate, 0.95f * fino, 0xFF3B2F, 0.6f * some);
        faixa(vc, m, cam, de, ate, 0.5f * fino, 0xFFD27A, 0.85f * some);
        faixa(vc, m, cam, de, ate, 0.16f * fino, 0xFFFFFF, 1.0f * some);
    }

    /** A strip from {@code de} to {@code ate} facing the camera, pointed at both ends. */
    static void faixa(VertexConsumer vc, Matrix4f m, Vec3 cam, Vec3 de, Vec3 ate, float largura, int cor,
            float alfa) {
        if (alfa <= 0.01f || de.distanceToSqr(ate) < 1e-4) {
            return;
        }
        Vec3 meio = de.add(ate).scale(0.5);
        Vec3 lado = ate.subtract(de).cross(meio.subtract(cam));
        if (lado.lengthSqr() < 1e-8) {
            return;
        }
        lado = lado.normalize().scale(largura / 2);
        int r = cor >> 16 & 255, gr = cor >> 8 & 255, b = cor & 255, a = (int) (Mth.clamp(alfa, 0, 1) * 255);
        Vec3[] q = {de, meio.subtract(lado), ate, meio.add(lado)};
        // both windings, so it shows from either side
        for (int[] ordem : new int[][] {{0, 1, 2, 3}, {3, 2, 1, 0}}) {
            for (int i : ordem) {
                Vec3 v = q[i].subtract(cam);
                vc.addVertex(m, (float) v.x, (float) v.y, (float) v.z).setColor(r, gr, b, i == 0 || i == 2 ? 0 : a);
            }
        }
    }

    /** Six golden copies of the body, each a little further back in the timeline: the speed's afterimage. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void fantasmas(Minecraft mc, Golpe g, PoseStack pose, MultiBufferSource.BufferSource fonte, Vec3 cam,
            float pt, double t) {
        EntityRenderer r = mc.getEntityRenderDispatcher().getRenderer(g.p);
        Vec3 agora = g.posicao(t);
        Vec3 e = g.p.getPosition(pt);
        boolean sombreado = sombreado();
        RenderType tipoOuro = sombreado ? RenderType.entityTranslucentEmissive(g.p.getSkin().texture())
                : RenderType.lightning();
        boolean primeira = g.p == mc.getCameraEntity() && mc.options.getCameraType().isFirstPerson();
        for (int k = 6; k >= 1; k--) {
            double atr = k * g.passoFantasma();
            double sep = g.posicao(t - atr).distanceTo(agora);
            float a = (float) (Mth.clamp(sep / 1.5, 0, 1) * 0.3 * (1 - k / 7.0) * g.peso(t));
            if (primeira) {
                a *= (float) Mth.clamp((g.posicao(t - atr).distanceTo(agora) - 0.8) / 1.5, 0, 1);
            }
            if (a < 0.02f) {
                continue;
            }
            atraso = atr;
            EntityRenderState s = r.createRenderState(g.p, pt);
            s.nameTag = null;
            if (s instanceof PlayerRenderState ps) {
                ps.scoreText = null;
            }
            int alfa = (int) (a * (sombreado ? 190 : 255));
            // a stack of its own: a renderer that throws leaves its pushes behind, and the level's must stay balanced
            PoseStack sua = new PoseStack();
            sua.last().pose().set(pose.last().pose());
            sua.last().normal().set(pose.last().normal());
            sua.translate(e.x - cam.x, e.y - cam.y, e.z - cam.z);
            r.render(s, sua, tipo -> ouro(fonte, tipo, tipoOuro, sombreado, alfa), LightTexture.FULL_BRIGHT);
        }
        atraso = 0;
        fonte.endBatch(tipoOuro);
    }

    /**
     * True while an Iris shader pack is on. Packs take the lightning type for a bolt and blow it up into a white
     * glare, and tint the real body next to it; there the ghosts draw as a translucent emissive entity instead.
     */
    private static boolean sombreado() {
        try {
            Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            Object iris = api.getMethod("getInstance").invoke(null);
            return (Boolean) api.getMethod("isShaderPackInUse").invoke(iris);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            return false;
        }
    }

    /**
     * The consumer a ghost draws with. An enchanted item asks for its glint and its own type and joins the two,
     * which must be different objects (the same one twice throws); the glint draws nothing here, or each vertex
     * would land twice in the buffer.
     */
    private static VertexConsumer ouro(MultiBufferSource fonte, RenderType tipo, RenderType tipoOuro, boolean textura,
            int alfa) {
        boolean brilho = tipo.toString().contains("glint");
        return new Ouro(brilho ? null : fonte.getBuffer(tipoOuro), textura, 255, 196, 70, alfa);
    }

    /**
     * Takes any geometry and keeps only its shape, in one flat glowing colour; with no buffer, it draws nothing. With
     * textura the entity format's UV, overlay, light and normal pass through, for the translucent type.
     */
    private static final class Ouro implements VertexConsumer {
        private final VertexConsumer b;
        private final boolean textura;
        private final int r, g, bl, a;

        Ouro(VertexConsumer b, boolean textura, int r, int g, int bl, int a) {
            this.b = b;
            this.textura = textura;
            this.r = r;
            this.g = g;
            this.bl = bl;
            this.a = a;
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            if (b != null) {
                b.addVertex(x, y, z).setColor(r, g, bl, a);
            }
            return this;
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            if (textura && b != null) {
                b.setUv(u, v);
            }
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            if (textura && b != null) {
                b.setUv1(u, v);
            }
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            if (textura && b != null) {
                b.setUv2(u, v);
            }
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            if (textura && b != null) {
                b.setNormal(x, y, z);
            }
            return this;
        }
    }

    // ---------- impact frames ----------

    /** Black and white frames, zoom and blurred surroundings, after the world and before the HUD. */
    public static void depoisDoMundo(Minecraft mc, float pt, com.mojang.blaze3d.resource.GraphicsResourceAllocator recursos) {
        Golpe g = atual;
        if (g == null || mc.level == null || !perto(g)) {
            return;
        }
        double t = g.tempo();
        double u = t - T_CONSEQ;
        double mono = 0, inverte = 0, zoom = 0, borrao = 0;
        // a flash on each cut
        for (double c : new double[] {g.t1, g.t2}) {
            if (t >= c && t < c + 1.2) {
                mono = Math.max(mono, 0.85);
            }
        }
        if (!g.semX && u >= 0 && u < DURA_TELA) {
            mono = Math.max(mono, 1 - suave(16, 20, u));
            inverte = (u < 1 || (u >= 2.2 && u < 2.9)) ? 1 : 0;
            zoom = 0.08 * suave(-0.01, 0.6, u) * (1 - suave(13, 26, u));
            borrao = 0.9 * (1 - suave(15, 27, u));
        }
        if (mono <= 0.003 && zoom <= 0.0005 && borrao <= 0.003) {
            return;
        }
        PostChain pos = mc.getShaderManager().getPostChain(POS, LevelTargetBundle.MAIN_TARGETS);
        if (pos == null) {
            return;
        }
        double[] tela = vitima(mc, g) ? null : Temor.naTela(mc, pt, g.alvoPeito());
        pos.setUniform("Radius", 6);
        pos.setUniform("Mono", (float) mono);
        pos.setUniform("Inverte", (float) inverte);
        pos.setUniform("Zoom", (float) zoom);
        pos.setUniform("Borrao", (float) borrao);
        pos.setUniform("CentroX", (float) (tela == null ? 0.5 : tela[0]));
        pos.setUniform("CentroY", (float) (tela == null ? 0.5 : tela[1]));
        pos.setUniform("Claro", sombreado() ? 1f : 0f);
        pos.process(mc.getMainRenderTarget(), recursos);
    }

    /** Dev test: the local player cuts {@code alvo}, no spells, no order sent. */
    static void testar(Entity alvo) {
        Minecraft mc = Minecraft.getInstance();
        Golpe g = new Golpe(mc.player, alvo, mc.player.position(), alvo.position(), alvo.getBbHeight());
        testar(g);
    }

    static void testar(Golpe g) {
        g.local = true;
        iniciar(g);
    }

    static Golpe atual() {
        return atual;
    }
}
