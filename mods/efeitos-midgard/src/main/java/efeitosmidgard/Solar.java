package efeitosmidgard;

import cpmhotkeys.autoridade.*;

import org.joml.Matrix4f;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Solar Punch: Enfraquecer on the target, a stance while the server gets the list back, then the mestre crosses the
 * distance with the Corte's golden ghosts, drives his left fist into the target's stomach as Golpear goes, and jumps
 * back as fast as he came. A golden burst leaves through the target's back, and a player hit folds and leaves the ground.
 *
 * <p>It is a {@link Corte.Golpe} with another timeline, so spells, aim lock, lightning and drawing are the Corte's. The
 * dash waits in the stance for Golpear to be pressable, because the list comes back at the server's pace: this way the
 * blow itself never stands still, and a Golpear that will not go ends it before anything is seen.
 */
final class Solar {
    /** Midgard's Golpear reaches 10. */
    private static final double ALCANCE = 10;
    /**
     * Timeline, in ticks: the stance holds at T_ESPERA for the list; the dash then takes half a second to the
     * stomach, the fist stays there 750 ms (until T_SAI), the jump back takes a second, and he lands crouched
     * and stands up by T_LEVANTA.
     */
    private static final double T_ESPERA = 2, T_IMPACTO = 12, T_SAI = 27, T_VOLTOU = 47, T_LEVANTA = 53, T_FIM = 59;
    /** The dash's length: always half a second, near or far. */
    private static final double DASH_MIN = 10, DASH_MAX = 10, TICKS_POR_BLOCO = 2.6;
    /** How long the stance waits for Golpear before giving up. */
    private static final double SEGURA = 60;
    /** From the target, where the fist reaches its stomach. */
    private static final double DISTANCIA = 0.9;
    /** How high the jump back goes, and how long the burst lasts. */
    private static final double SALTO = 0.9, DURA_EFEITO = 15;
    private static final double T_FIM_VITIMA = 28;
    /** How long the player hit stays up on the fist. */
    private static final double T_PRESO = T_SAI - T_IMPACTO;

    private Solar() {}

    /** The panel's and the key's Solar Punch, on whoever is in the crosshair. */
    static void aplicar() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer eu = mc.player;
        if (eu == null || mc.level == null) {
            return;
        }
        if (Corte.ocupado()) {
            Mestre.mensagem(Component.translatable("message.cpmhotkeys.solar.ocupado"));
            return;
        }
        Entity alvo = Mestre.vivoNaMira();
        if (alvo == null) {
            Mestre.mensagem(Component.translatable("message.cpmhotkeys.solar.sem_mira"));
            return;
        }
        double d = eu.getEyePosition().distanceTo(Corte.peito(alvo));
        if (d > ALCANCE) {
            Mestre.mensagem(Component.translatable("message.cpmhotkeys.solar.longe", String.format("%.1f", d)));
            return;
        }
        mc.setScreen(null);
        Corte.comecar(new Lance(eu, alvo, eu.position(), alvo.position(), alvo.getBbHeight()), true);
    }

    /** Dev only (CorteTeste): the Solar Punch on this target, at once. */
    static void testar(Entity alvo) {
        LocalPlayer eu = Minecraft.getInstance().player;
        Lance l = new Lance(eu, alvo, eu.position(), alvo.position(), alvo.getBbHeight());
        Corte.testar(l);
        l.testar();
    }

    /** The "solar" order: the start, as the Corte's, or the mestre's word that the dash left or that Golpear failed. */
    static void receber(JsonObject o) {
        if (!o.has("fase")) {
            Corte.receber(o, Lance::new);
            return;
        }
        if (!(Corte.atual() instanceof Lance l) || l.local) {
            return;
        }
        try {
            Corte.silenciar(T_FIM + 20);
            if ("avanco".equals(o.get("fase").getAsString())) {
                l.a = new Vec3(o.get("ax").getAsDouble(), o.get("ay").getAsDouble(), o.get("az").getAsDouble());
                l.t = new Vec3(o.get("tx").getAsDouble(), o.get("ty").getAsDouble(), o.get("tz").getAsDouble());
                l.partir();
            } else {
                l.semGolpear();
            }
        } catch (RuntimeException e) {
            Rede.LOG.warn("Solar inválido: {}", o, e);
        }
    }

    static final class Lance extends Corte.Golpe {
        //                                agacha inclina rola dobra | bracoD x y z cot | bracoE x y z cot | pernaD x y z joelho | pernaE x y z joelho
        private static final Pose GUARDA = new Pose(-0.28f, -0.3f, 0.12f, 0.2f, 0.6f, 0, 0.3f, 0.3f, 0.9f, 0, -0.2f, 1.3f,
                0.5f, 0, 0, 0.6f, -0.7f, 0, 0, 0.9f);
        private static final Pose CORRIDA = new Pose(-0.35f, -0.75f, 0, 0.25f, 0.6f, 0, 0.4f, 0.2f, 1.1f, 0, -0.3f, 1.2f,
                0.8f, 0, 0, 0.3f, -1.0f, 0, 0, 1.0f);
        private static final Pose SOCO = new Pose(-0.42f, -0.35f, -0.3f, 0.25f, 0.9f, 0, 0.35f, 1.5f, -1.45f, 0.2f, 0, 0.6f,
                0.75f, 0, 0, 0.8f, -1.05f, 0, 0, 1.3f);
        /** The fist following a player's stomach up as he leaves the ground. */
        private static final Pose SOCO_ALTO = new Pose(-0.35f, -0.3f, -0.3f, 0.25f, 0.9f, 0, 0.35f, 1.5f, -1.9f, 0.2f, 0, 0.45f,
                0.75f, 0, 0, 0.7f, -1.0f, 0, 0, 1.2f);
        /** In the air going back: arms open, one knee tucked up, the other leg long, reaching for the ground. */
        private static final Pose NO_AR = new Pose(-0.1f, 0.3f, 0, 0.1f, 0.5f, 0, 0.7f, 0.4f, 0.5f, 0, -0.7f, 0.4f,
                1.0f, 0, 0, 1.7f, -0.4f, 0, 0, 0.3f);
        /** The landing: deep crouch, leaning in, both knees taking the weight, arms forward for balance. */
        private static final Pose POUSO = new Pose(-0.75f, -0.5f, 0, 0.3f, 0.9f, 0, 0.6f, 0.4f, 0.9f, 0, -0.6f, 0.4f,
                0.9f, 0, 0, 1.6f, -0.3f, 0, 0, 1.4f);

        private Vec3 ponto;
        private boolean partiu, abortado, semImpacto;
        private double partiuEm, abortouEm, espera, ultimo, parte;

        Lance(AbstractClientPlayer p, Entity alvo, Vec3 a, Vec3 t, double h) {
            super(p, alvo, a, t, h);
            semX = true;
        }

        @Override
        String chave() {
            return "solar";
        }

        @Override
        String titulo() {
            return "Solar Punch";
        }

        @Override
        double fim() {
            return T_FIM;
        }

        @Override
        double restoEm() {
            return T_FIM + 1;
        }

        @Override
        boolean desiste() {
            return lancou; // the list never came: without Golpear nothing of the blow is seen
        }

        @Override
        void emitir() {
            if (partiu) {
                super.emitir(); // the emote has a fixed length, known only from the dash on
            }
        }

        @Override
        void calcular() {
            super.calcular();
            ponto = dist <= DISTANCIA ? a : new Vec3(t.x, a.y, t.z).subtract(d.scale(DISTANCIA));
            // the Corte's streak runs out and back along one line, drawn once; flash and shake come with the fist
            pFim = ponto;
            p2 = ponto;
            q = ponto;
            t1 = T_IMPACTO;
            t2 = T_IMPACTO;
            parte = T_IMPACTO - Mth.clamp((dist - DISTANCIA) * TICKS_POR_BLOCO, DASH_MIN, DASH_MAX);
            montarPoses();
        }

        @Override
        void montarPoses() {
            Pose preso = Corte.ANIMADOR && alvo instanceof AbstractClientPlayer ? SOCO_ALTO : SOCO;
            tempos = new double[] {1.5, parte, parte + 2, T_IMPACTO - 3, T_IMPACTO, T_IMPACTO + 3, T_SAI, T_SAI + 3,
                    T_VOLTOU - 3, T_VOLTOU + 1, T_VOLTOU + 3, T_LEVANTA};
            poses = new Pose[] {GUARDA, GUARDA, CORRIDA, CORRIDA, SOCO, preso, preso, NO_AR, NO_AR, POUSO, POUSO, GUARDA};
        }

        @Override
        double tempo() {
            double c = corrido();
            if (abortado) {
                return T_LEVANTA + c - abortouEm;
            }
            if (!partiu) {
                return Math.min(c, T_ESPERA);
            }
            double u = T_ESPERA + c - partiuEm - espera;
            return local && !lancou ? Math.min(u, T_IMPACTO) : u; // the fist lands with Golpear, not before
        }

        @Override
        boolean acabou() {
            return tempo() > T_FIM;
        }

        @Override
        double peso(double t) {
            return Corte.suave(0, 1.5, t) * (1 - Corte.suave(T_LEVANTA, T_FIM, t));
        }

        @Override
        Vec3 frente(double t) {
            return d;
        }

        @Override
        Vec3 posicao(double t) {
            Vec3 pos = a;
            double sobe = 0;
            if (t >= parte && t < T_IMPACTO) {
                double u = (t - parte) / (T_IMPACTO - parte);
                pos = a.lerp(ponto, u * u); // gathers speed: the weight is all in the arrival
            } else if (t >= T_IMPACTO && t < T_SAI) {
                pos = ponto;
            } else if (t >= T_SAI && t < T_VOLTOU) {
                double u = (t - T_SAI) / (T_VOLTOU - T_SAI);
                pos = ponto.lerp(a, u);
                sobe = SALTO * Math.sin(Math.PI * u);
            }
            double s = Mth.clamp(pos.subtract(a).dot(d) / Math.max(dist, 0.3), 0, 1);
            return new Vec3(pos.x, a.y + (this.t.y - a.y) * s + sobe, pos.z);
        }

        @Override
        boolean fantasma(double t) {
            return t > parte && t < T_VOLTOU + 2;
        }

        @Override
        double passoFantasma() {
            return 1.6;
        }

        /** Dev only (CorteTeste): the whole blow at once, with no list or Golpear. */
        void testar() {
            partir();
            lancou = true;
        }

        /** The dash leaves now on this client. */
        private void partir() {
            calcular();
            partiu = true;
            partiuEm = corrido();
        }

        /** Golpear can go: the mestre leaves, here and on everyone's screen. */
        private void avancar() {
            a = p.position();
            t = alvo.position();
            partir();
            emitir();
            Corte.silenciar(T_FIM + 20);
            Vec3 de = a, para = t;
            Mestre.ordem("solar", Mestre.visiveis(), o -> {
                o.addProperty("fase", "avanco");
                o.addProperty("ax", de.x);
                o.addProperty("ay", de.y);
                o.addProperty("az", de.z);
                o.addProperty("tx", para.x);
                o.addProperty("ty", para.y);
                o.addProperty("tz", para.z);
            }, false);
        }

        @Override
        void lancar(Minecraft mc) {
            if (abortado || lancou) {
                return;
            }
            if (!partiu) {
                if (alvo == null || alvo.isRemoved() || corrido() > SEGURA) {
                    falhar();
                } else if (System.currentTimeMillis() - cliqueMs >= Corte.ASSENTAR && Skills.vistaDepois(cliqueMs + 150)) {
                    if (Skills.slot("golpear") >= 0 && Skills.pronta("golpear")) {
                        avancar();
                    } else {
                        Rede.LOG.info("Solar: Golpear fora da lista ou em recarga: {}", Skills.lista());
                        falhar();
                    }
                }
            } else if (tempo() >= T_IMPACTO) {
                int s = Skills.slot("golpear");
                if (s >= 0 && Skills.pronta("golpear")) {
                    bater(mc);
                    espera = Math.max(0, T_ESPERA + corrido() - partiuEm - T_IMPACTO);
                    lancou = true;
                    lancouMs = System.currentTimeMillis();
                    Corte.tecla(mc.options.keyHotbarSlots[s]);
                    Rede.LOG.info("Solar: Golpear (slot {})", s + 1);
                } else {
                    falhar();
                }
            }
        }

        /** Within the item's reach, its hit lands where the crosshair is, with no swing: the fist that shows is the left. */
        private static void bater(Minecraft mc) {
            if (mc.gameMode != null && mc.hitResult instanceof EntityHitResult hit) {
                mc.gameMode.attack(mc.player, hit.getEntity());
            }
        }

        private void falhar() {
            Mestre.mensagem(Component.translatable("message.cpmhotkeys.solar.sem_magia", "Golpear"));
            semGolpear();
            Mestre.ordem("solar", Mestre.visiveis(), o -> o.addProperty("fase", "falhou"), false);
        }

        /** Before the dash the stance just drops; after it the mestre goes back with no impact at all. */
        @Override
        void semGolpear() {
            if (partiu) {
                semImpacto = true;
            } else {
                abortado = true;
                abortouEm = corrido();
                pFim = a;
                p2 = a;
                q = a;
            }
            t1 = -100;
            t2 = -100;
            lancou = true;
            lancouMs = System.currentTimeMillis() - (abortado ? Corte.SOLTA_MS : 0); // nothing landed: nothing to hold the aim for
        }

        @Override
        void sons(Minecraft mc) {
            double t = tempo();
            double antes = ultimo;
            ultimo = t;
            if (!local && !partiu && !abortado && corrido() > SEGURA + 40) {
                semGolpear(); // the mestre's word never came
            }
            if (abortado) {
                return;
            }
            if (passou(antes, t, parte)) {
                Corte.soar(mc, a, SoundEvents.BREEZE_WIND_CHARGE_BURST.value(), 0.9f, 1.6f);
                Corte.soar(mc, a, SoundEvents.TRIDENT_RIPTIDE_1.value(), 0.7f, 1.8f);
            }
            if (passou(antes, t, T_IMPACTO) && !semImpacto) {
                Vec3 c = alvoPeito();
                Corte.soar(mc, c, SoundEvents.MACE_SMASH_GROUND_HEAVY, 1.0f, 1.1f);
                Corte.soar(mc, c, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1.0f, 0.7f);
                if (Corte.ANIMADOR && alvo instanceof AbstractClientPlayer v) {
                    golpeado(mc, v);
                }
            }
            if (passou(antes, t, T_SAI)) {
                Corte.soar(mc, ponto, SoundEvents.BREEZE_WIND_CHARGE_BURST.value(), 0.8f, 1.8f);
            }
            if (passou(antes, t, T_VOLTOU)) {
                Corte.soar(mc, a, SoundEvents.GRAVEL_HIT, 0.8f, 0.8f);
            }
        }

        /** The player hit folds: every client plays it, and his own also sends it to whoever has only Emotecraft. */
        private void golpeado(Minecraft mc, AbstractClientPlayer v) {
            Vitima g = new Vitima(v, p, v.position(), p.position(), p.getBbHeight());
            g.local = v == mc.player;
            CorteAnim.tocar(v, g);
            g.emitir();
        }

        /** The impact leaving through the target's back: streaks out of the spine and a ring running away from it. */
        @Override
        void desenhoExtra(VertexConsumer vc, Matrix4f m, Vec3 cam, double t) {
            double u = t - T_IMPACTO;
            if (semImpacto || abortado || u < 0 || u > DURA_EFEITO) {
                return;
            }
            Vec3 base = alvo != null && !alvo.isRemoved() ? alvo.position() : this.t;
            Vec3 costas = base.add(0, h * 0.5, 0).add(d.scale(0.35));
            Vec3 lado = new Vec3(-d.z, 0, d.x), cima = new Vec3(0, 1, 0);
            float some = (float) (1 - Corte.suave(DURA_EFEITO - 7, DURA_EFEITO, u));
            double cresce = Mth.clamp(u / 1.5, 0, 1);
            double foge = 0.1 + 0.9 * Corte.suave(0, DURA_EFEITO, u);
            for (int i = 0; i < 10; i++) {
                double ang = i * 2.399963, abre = 0.25 + 0.12 * (i % 4);
                Vec3 dir = d.add(lado.scale(Math.cos(ang) * abre)).add(cima.scale(Math.sin(ang) * abre)).normalize();
                Vec3 de = costas.add(dir.scale(foge));
                Vec3 ate = de.add(dir.scale((1.6 + 0.7 * (i % 3)) * cresce));
                Corte.faixa(vc, m, cam, de, ate, 0.34f, 0xFFC94A, 0.55f * some);
                Corte.faixa(vc, m, cam, de, ate, 0.1f, 0xFFFFFF, 0.95f * some);
            }
            double k = Mth.clamp(u / 7, 0, 1);
            double raio = 0.35 + 1.5 * (1 - (1 - k) * (1 - k));
            Vec3 centro = costas.add(d.scale(0.4 + 0.9 * k));
            float anel = (float) (1 - k);
            for (int i = 0; i < 24; i++) {
                Vec3 de = aro(centro, lado, cima, raio, i - 0.3);
                Vec3 ate = aro(centro, lado, cima, raio, i + 1.3);
                Corte.faixa(vc, m, cam, de, ate, 0.3f * anel + 0.06f, 0xFFC94A, 0.7f * anel * some);
                Corte.faixa(vc, m, cam, de, ate, 0.1f * anel + 0.03f, 0xFFFFFF, 0.9f * anel * some);
            }
        }

        private static Vec3 aro(Vec3 centro, Vec3 lado, Vec3 cima, double raio, double i) {
            double ang = i * Math.PI / 12;
            return centro.add(lado.scale(Math.cos(ang) * raio)).add(cima.scale(Math.sin(ang) * raio));
        }
    }

    /** The player hit, drawn by the same layer as the mestre: he faces the blow, folds on his stomach and leaves the ground. */
    private static final class Vitima extends Corte.Golpe {
        private static final Pose DOBRADO = new Pose(0, -0.55f, 0, 0.9f, -0.9f, -0.4f, 0.2f, 1.1f, -0.9f, 0.4f, -0.2f, 1.1f,
                -0.4f, 0, 0.1f, 0.7f, -0.2f, 0, -0.1f, 0.4f);

        Vitima(AbstractClientPlayer p, Entity mestre, Vec3 a, Vec3 t, double h) {
            super(p, mestre, a, t, h);
        }

        @Override
        String chave() {
            return "solar_golpeado";
        }

        @Override
        String titulo() {
            return "Solar Punch (golpeado)";
        }

        @Override
        double fim() {
            return T_FIM_VITIMA;
        }

        @Override
        boolean acabou() {
            return tempo() > T_FIM_VITIMA;
        }

        @Override
        void montarPoses() {
            tempos = new double[] {0, 1};
            poses = new Pose[] {DOBRADO, DOBRADO};
        }

        @Override
        double peso(double t) {
            return Corte.suave(0, 1, t) * (1 - Corte.suave(T_FIM_VITIMA - 8, T_FIM_VITIMA, t));
        }

        @Override
        Vec3 frente(double t) {
            return d;
        }

        /** He stays free to move: the lift and the shove ride on wherever he really is. */
        @Override
        Vec3 posicao(double t) {
            float pt = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true);
            double u = t < 3 ? Corte.suave(0, 3, t) : t < T_PRESO ? 1 : Math.max(0, 1 - (t - T_PRESO) * (t - T_PRESO) / 64);
            return p.getPosition(pt).subtract(d.scale(0.3 * u)).add(0, 0.5 * u, 0);
        }
    }
}
