package efeitosmidgard;

import cpmhotkeys.autoridade.*;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import com.google.common.collect.MapMaker;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.api.layered.ModifierLayer;
import dev.kosmx.playerAnim.api.layered.modifier.AbstractFadeModifier;
import dev.kosmx.playerAnim.api.layered.modifier.SpeedModifier;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation;
import dev.kosmx.playerAnim.core.data.gson.AnimationSerializing;
import dev.kosmx.playerAnim.core.util.Ease;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;

/**
 * The playerAnimator side of Combate: only loaded when playerAnimator is installed. Attack animations are emote
 * JSONs under assets/cpmhotkeys/ataques/, played straight on the player's animation stack: no Emotecraft, nothing
 * sent to the server.
 *
 * <p>Each blow plays at a changing speed, so it lands with the click: its windup is rushed to reach the impact
 * (golpes.json) within a few ticks, the recovery after it plays at its own pace, and a click during the recovery
 * squeezes what is left into a couple of ticks so the next blow starts at once. The faster the clicks, the faster
 * the blows. The steps the move's hips take (golpes.json) move the local player for real, the way Epic Fight does,
 * instead of being drawn: everyone else sees the move through the player's ordinary position. That is for a player
 * standing still: one who walks or runs already moves, nothing is added to it (the server pulled them back for it),
 * and the blow only plays, over the walk (GolpeAnim).
 *
 * <p>Credits: the sword, axe and katana combos, the spear's thrusts and the fist moves are Epic Fight's, by the Epic
 * Fight team (Yesman / Antikythera Studios); the spear's spins, the kicks and the other empty-hand moves are Weapons
 * of Miracles', by reascer and the Weapons of Miracles team. They were retargeted to the vanilla player by tools/converter_epicfight.py and are used with their authors' written
 * permission, given on the condition that they are credited (animations only, no textures). See
 * assets/cpmhotkeys/ataques/CREDITS.md.
 */
final class CombateAnim {
    /** Under Emotecraft's emotes: a real emote wins over an attack. */
    private static final int PRIORIDADE = 900;
    /** Ticks from the click to the impact: a fresh blow, and one chained onto the last. */
    private static final float IMPACTO = 3, IMPACTO_SEGUIDO = 2;
    /** The fastest a blow turns the whole body (degrees per tick), and how far a spin may slow the move down for it. */
    private static final float GIRO_MAX = 40, GIRO_LENTO = 0.6f;
    /** The light variations of each move, besides the move itself ({@code <move>_v1...}). */
    private static final int VARIACOES = 3;
    private static final Random SORTE = new Random();
    /** The variation each move last played as: never the same twice in a row. */
    private static final Map<String, Integer> ULTIMA = new HashMap<>();
    /** Ticks left to a recovery that a new click cuts short. */
    private static final int APRESSAR = 2;
    /** Ticks of the move before a punch lands that its aura lights up. */
    private static final int AURA_ANTES = 2;
    /**
     * A step is never longer than the player could walk: per tick, at most his own sprinting speed (his movement
     * speed attribute times this, so Speed and Slowness count), less what he is already moving. What a move's
     * hips go past that is dropped, not made up later; in the air there are no steps.
     */
    private static final double CORRIDA = 2.8;
    /** How fast a blow takes the walk in and gives it back, per tick. */
    private static final float ANDAR_POR_TICK = 0.34f;
    /** What another client's player moves in a tick, past the blow's own step, to count as walking. */
    private static final double ANDANDO = 0.06;
    /** Blocks the hop of a kick lifts a walker and a runner, and its ticks around the kick. */
    private static final float PULO_ANDANDO = 0.22f, PULO_CORRENDO = 0.42f;
    private static final int PULO_MARGEM = 5;

    /** Dev (Posar): plays every blow as if the player walked. */
    private static final boolean TESTE_ANDANDO = Boolean.getBoolean("autoridade.andando");

    private static final Map<String, Optional<KeyframeAnimation>> ANIMS = new HashMap<>();
    // A respawn can reuse the entity ID. Each animation layer belongs to exactly one player instance.
    private static final Map<AbstractClientPlayer, ModifierLayer<IAnimation>> CAMADAS = new MapMaker().weakKeys().makeMap();
    private static Map<String, Golpe> golpes;

    /**
     * A move's impact tick, its last keyframe tick, its hips' steps per tick (forward, right), the limb it starts
     * and ends on (R, L hands, r, l feet; 0 unknown), whether it is another move mirrored, and its strikes: the tick
     * each one lands and its limb.
     */
    private record Golpe(int impacto, int fim, float[][] passo, char ini, char ult, boolean espelho, int[][] batidas,
            float giroAntes, float giroDepois, int pouso) {}

    /** The blow on screen (only the mestre is animated on any client, so one at a time). */
    private static AbstractClientPlayer quem;
    private static GolpeAnim anim;
    private static SpeedModifier vel;
    private static Golpe golpe;
    private static String nomeGolpe;
    private static float rapido;
    private static int apressar, ultimoTick, pouso;
    /** How much the player walks under the blow on screen, 0 to 1. */
    private static float andando;

    private CombateAnim() {}

    /** Plays attack {@code nome} on p, fading in from whatever it was doing; false if there is no such attack. */
    static boolean tocar(AbstractClientPlayer p, String nome, boolean seguido) {
        String variacao = variacao(nome);
        KeyframeAnimation a = ANIMS.computeIfAbsent(variacao, CombateAnim::ler).orElse(null);
        if (a == null) {
            return false;
        }
        ModifierLayer<IAnimation> camada = CAMADAS.computeIfAbsent(p, k -> {
            ModifierLayer<IAnimation> c = new ModifierLayer<>();
            PlayerAnimationAccess.getPlayerAnimLayer(k).addAnimLayer(PRIORIDADE, c);
            return c;
        });
        Golpe g = golpe(variacao, a);
        int[] chute = chute(g);
        GolpeAnim k = new GolpeAnim(a, chute[0], chute[1]);
        andando = movendo(p, 0) ? 1 : 0;
        k.passada(andando, altura(p));
        k.passada(andando, altura(p));
        SpeedModifier v = new SpeedModifier(1);
        v.setAnim(k);
        rapido = Math.min(Math.max(1, g.impacto() / (seguido ? IMPACTO_SEGUIDO : IMPACTO)), ritmo(g.giroAntes()));
        // Protect authored jumps and the procedural hop added to moving kicks.
        pouso = Math.max(g.pouso(), chute[1]);
        if (pouso > 0) rapido = Math.min(1, rapido);
        else rapido = Math.min(2, rapido);
        v.speed = rapido;
        camada.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(seguido ? 1 : 2, Ease.INOUTSINE), v);
        quem = p;
        anim = k;
        vel = v;
        golpe = g;
        nomeGolpe = nome;
        apressar = 0;
        ultimoTick = 0;
        auras(-1, 0);
        return true;
    }

    /** The speed that keeps a spin of this many degrees per tick natural; it takes the time the turn needs. */
    private static float ritmo(float giro) {
        return giro <= 0 ? Float.MAX_VALUE : Math.max(GIRO_LENTO, GIRO_MAX / giro);
    }

    /** One of a move's versions, not the last one it played as. A name that is already a variation stays. */
    private static String variacao(String nome) {
        if (nome.contains("_v")) {
            return nome;
        }
        int ultima = ULTIMA.getOrDefault(nome, -1);
        int v = SORTE.nextInt(VARIACOES + 1);
        if (v == ultima) {
            v = (v + 1 + SORTE.nextInt(VARIACOES)) % (VARIACOES + 1);
        }
        ULTIMA.put(nome, v);
        return v > 0 && existe(nome + "_v" + v) ? nome + "_v" + v : nome;
    }

    /** Whether an attack plays on this player now. */
    static boolean tocando(Object jogador) {
        return anim != null && quem == jogador && anim.isActive();
    }

    /** Attack {@code nome}'s length in ticks at its own pace (0: none). */
    static int duracao(String nome) {
        return ANIMS.computeIfAbsent(nome, CombateAnim::ler).map(a -> a.stopTick).orElse(0);
    }

    /** Dev log (Posar): the blow on screen, its tick and its speed. */
    static String estado() {
        return anim == null || !anim.isActive() ? "-" : String.format(java.util.Locale.ROOT, "%s tick=%d/%d imp=%d vel=%.2f",
                nomeGolpe, anim.getCurrentTick(), golpe.fim(), golpe.impacto(), vel.speed);
    }

    /** Whether a mirrored blow plays on this player now. */
    static boolean maoTrocada(Object jogador) {
        return tocando(jogador) && golpe.espelho();
    }

    /** Whether any attack plays on this client now. */
    static boolean tocandoAlguem() {
        return anim != null && anim.isActive();
    }

    /** Whether the blow on screen is over, but for easing back to rest: the next one may start. */
    static boolean livre() {
        return anim == null || !anim.isActive() || anim.getCurrentTick() >= golpe.fim();
    }

    /** A click came during this blow: once it has landed, the rest is cut short for the next one. */
    static void apressar() {
        if (apressar == 0) {
            apressar = APRESSAR;
        }
    }

    /** Every client tick: the blow's speed for its phase, and its steps for the local player. */
    static void tick(Minecraft mc) {
        if (anim == null) {
            return;
        }
        if (!anim.isActive() || quem.isRemoved()) {
            anim = null;
            quem = null;
            return;
        }
        int t = anim.getCurrentTick();
        boolean anda = movendo(quem, passoDe(t));
        andando = Mth.clamp(andando + (anda ? ANDAR_POR_TICK : -ANDAR_POR_TICK), 0, 1);
        anim.passada(andando, altura(quem));
        if (quem == mc.player && !anda) {
            andar(mc.player, t);
        }
        batidas(t);
        auras(ultimoTick, t);
        ultimoTick = t;
        if (t < golpe.impacto()) {
            vel.speed = rapido;
        } else if (t < pouso) {
            vel.speed = Math.min(1, ritmo(golpe.giroDepois()));
        } else if (apressar > 0) {
            vel.speed = Math.min(Math.min(3, ritmo(golpe.giroDepois())),
                    Math.max(1, (golpe.fim() - t) / (float) apressar));
            apressar = Math.max(1, apressar - 1);
        } else {
            vel.speed = Math.min(1, ritmo(golpe.giroDepois()));
        }
    }

    /** The hop's height for how this player goes now. */
    private static float altura(AbstractClientPlayer p) {
        return p.isSprinting() ? PULO_CORRENDO : PULO_ANDANDO;
    }

    /** Whether p walks or runs on the ground: the keys here; elsewhere what p moved, less the blow's step. */
    private static boolean movendo(AbstractClientPlayer p, double passo) {
        if (TESTE_ANDANDO) {
            return true;
        }
        if (!p.onGround() || p.isPassenger() || p.isFallFlying() || p.getAbilities().flying || p.isSpectator()
                || p.isInWater()) {
            return false;
        }
        if (p instanceof LocalPlayer) {
            return p.zza != 0 || p.xxa != 0;
        }
        return Math.hypot(p.getX() - p.xo, p.getZ() - p.zo) - passo > ANDANDO;
    }

    /** How far the blow on screen stepped from the last tick to t. */
    private static double passoDe(int t) {
        float[][] s = golpe.passo();
        if (s.length == 0) {
            return 0;
        }
        float[] a = s[Math.min(ultimoTick, s.length - 1)], b = s[Math.min(t, s.length - 1)];
        return Math.hypot(b[0] - a[0], b[1] - a[1]);
    }

    /** The move's ticks the hop of its kicks lasts; an empty span for a move that keeps its feet on the ground. */
    private static int[] chute(Golpe g) {
        int de = Integer.MAX_VALUE, ate = -1;
        for (int[] b : g.batidas()) {
            if (b[1] == 'r' || b[1] == 'l') {
                de = Math.min(de, b[0]);
                ate = Math.max(ate, b[0]);
            }
        }
        if (ate < 0) {
            if (g.ini() != 'r' && g.ini() != 'l' && g.ult() != 'r' && g.ult() != 'l') {
                return new int[2];
            }
            de = ate = g.impacto();
        }
        return new int[] {Math.max(0, de - PULO_MARGEM), Math.min(g.fim(), ate + PULO_MARGEM)};
    }

    /** The strike that landed since the last tick; a fast windup can pass several, and they make one sound. */
    private static void batidas(int t) {
        int[] ultima = null;
        for (int[] b : golpe.batidas()) {
            if (b[0] > ultimoTick && b[0] <= t) {
                ultima = b;
            }
        }
        if (ultima != null) {
            CombateEfeitos.batida(quem, nomeGolpe, (char) ultima[1]);
        }
    }

    /** Lights the fists about to land between these ticks: the aura leaves with the punch, just before it hits. */
    private static void auras(int de, int ate) {
        if (!nomeGolpe.startsWith("punhos_") && !nomeGolpe.startsWith("misto_") && !nomeGolpe.startsWith("maos_")) {
            return;
        }
        for (int[] b : golpe.batidas()) {
            int em = Math.max(0, b[0] - AURA_ANTES);
            if (em > de && em <= ate && (b[1] == 'R' || b[1] == 'L')) {
                AuraPunhos.acender(quem, (char) b[1], nomeGolpe.equals("maos_forte"));
            }
        }
    }

    /** Moves p by the hips' steps from the last tick to t, along where p looks now. */
    private static void andar(AbstractClientPlayer p, int t) {
        float[][] s = golpe.passo();
        if (s.length == 0 || t <= ultimoTick || !p.onGround() || p.isPassenger() || p.isFallFlying()
                || p.getAbilities().flying || p.isSpectator() || p.isInWater()) {
            return;
        }
        float[] a = s[Math.min(ultimoTick, s.length - 1)], b = s[Math.min(t, s.length - 1)];
        double frente = b[0] - a[0], direita = b[1] - a[1];
        if (frente == 0 && direita == 0) {
            return;
        }
        float yaw = p.getYRot() * Mth.DEG_TO_RAD;
        double sen = Mth.sin(yaw), cos = Mth.cos(yaw);
        // facing yaw: forward is (-sin, cos), the right hand is (-cos, -sin)
        Vec3 d = new Vec3(-sen * frente - cos * direita, 0, cos * frente - sen * direita);
        Vec3 ja = p.getDeltaMovement();
        double max = p.getAttributeValue(Attributes.MOVEMENT_SPEED) * CORRIDA - Math.hypot(ja.x, ja.z);
        if (max <= 0.01) {
            return;
        }
        if (d.length() > max) {
            d = d.normalize().scale(max);
        }
        p.move(MoverType.SELF, d);
    }

    /** Whether attack {@code nome} ships with the mod (the combos differ in length per weapon). */
    static boolean existe(String nome) {
        Optional<KeyframeAnimation> a = ANIMS.get(nome);
        return a != null ? a.isPresent()
                : CombateAnim.class.getResource("/assets/efeitosmidgard/ataques/" + nome + ".json") != null;
    }

    /** Moves never drawn: the leap with a blow from above and the kick that hangs spinning in the air. */
    static final Set<String> FORA = Set.of("misto_2", "misto_2_e");

    /** The moves of these pools to draw from: not their jump and dash blows. */
    static List<String> golpesDe(String... pools) {
        List<String> l = new ArrayList<>();
        for (String n : golpes().keySet()) {
            if (n.contains("_pulo") || n.contains("_corrida") || n.contains("_v") || FORA.contains(n)) {
                continue;
            }
            for (String pool : pools) {
                if (n.startsWith(pool + "_")) {
                    l.add(n);
                }
            }
        }
        return l;
    }

    /** The limb move {@code nome} starts on (0: unknown). */
    static char primeiroMembro(String nome) {
        Golpe g = golpes().get(nome);
        return g == null ? 0 : g.ini();
    }

    /** The limb move {@code nome} ends on (0: unknown). */
    static char ultimoMembro(String nome) {
        Golpe g = golpes().get(nome);
        return g == null ? 0 : g.ult();
    }

    private static Map<String, Golpe> golpes() {
        if (golpes == null) {
            golpes = lerGolpes();
        }
        return golpes;
    }

    private static Golpe golpe(String nome, KeyframeAnimation a) {
        Golpe g = golpes().get(nome);
        return g != null ? g : new Golpe(a.stopTick / 4, a.stopTick, new float[0][], (char) 0, (char) 0, false,
                new int[][] {{a.stopTick / 4, 0}}, 0, 0, 0);
    }

    private static Map<String, Golpe> lerGolpes() {
        Map<String, Golpe> m = new HashMap<>();
        try (InputStream in = CombateAnim.class.getResourceAsStream("/assets/efeitosmidgard/ataques/golpes.json")) {
            if (in == null) {
                Rede.LOG.warn("Ataques sem golpes.json");
                return m;
            }
            JsonObject o = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8))
                    .getAsJsonObject();
            for (Map.Entry<String, JsonElement> e : o.entrySet()) {
                JsonObject g = e.getValue().getAsJsonObject();
                JsonArray p = g.getAsJsonArray("passo");
                float[][] passo = new float[p.size()][];
                for (int i = 0; i < passo.length; i++) {
                    JsonArray q = p.get(i).getAsJsonArray();
                    passo[i] = new float[] {q.get(0).getAsFloat(), q.get(1).getAsFloat()};
                }
                int impacto = g.get("impacto").getAsInt();
                JsonArray giro = g.getAsJsonArray("giro");
                m.put(e.getKey(), new Golpe(impacto, g.get("fim").getAsInt(), passo, membro(g, "ini"), membro(g, "ult"),
                        g.has("espelho"), batidas(g, impacto), giro.get(0).getAsFloat(), giro.get(1).getAsFloat(),
                        g.has("pouso") ? g.get("pouso").getAsInt() : 0));
            }
        } catch (Exception e) {
            Rede.LOG.warn("golpes.json ilegível", e);
        }
        return m;
    }

    /** A move's strikes; one without any lands once, on its impact tick. */
    private static int[][] batidas(JsonObject g, int impacto) {
        JsonArray b = g.getAsJsonArray("batidas");
        if (b == null || b.isEmpty()) {
            return new int[][] {{impacto, membro(g, "ult")}};
        }
        int[][] r = new int[b.size()][];
        for (int i = 0; i < r.length; i++) {
            JsonArray q = b.get(i).getAsJsonArray();
            r[i] = new int[] {q.get(0).getAsInt(), q.get(1).getAsString().charAt(0)};
        }
        return r;
    }

    private static char membro(JsonObject g, String chave) {
        return g.has(chave) ? g.get(chave).getAsString().charAt(0) : 0;
    }

    private static Optional<KeyframeAnimation> ler(String nome) {
        String caminho = "/assets/efeitosmidgard/ataques/" + nome + ".json";
        try (InputStream in = CombateAnim.class.getResourceAsStream(caminho)) {
            if (in == null) {
                Rede.LOG.warn("Ataque sem animação: {}", caminho);
                return Optional.empty();
            }
            List<KeyframeAnimation> l = AnimationSerializing.deserializeAnimation(in);
            return l.isEmpty() ? Optional.empty() : Optional.of(l.get(0));
        } catch (Exception e) {
            Rede.LOG.warn("Ataque ilegível: {}", caminho, e);
            return Optional.empty();
        }
    }
}
