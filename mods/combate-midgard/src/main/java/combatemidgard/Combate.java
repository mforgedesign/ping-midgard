package combatemidgard;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import cpmhotkeys.autoridade.Hotkey;
import cpmhotkeys.autoridade.Lancador;
import cpmhotkeys.autoridade.Mestre;
import cpmhotkeys.autoridade.Plataforma;
import cpmhotkeys.autoridade.Rede;
import cpmhotkeys.autoridade.api.Ganchos;

/**
 * Ataques épicos: a plain swing plays a weapon's attack combo, only as a look. Nothing about the hit changes.
 *
 * <p>Every fighter (the mestre, a student or a professor with a card, Cartas) fights on his own client: each of his
 * blows goes to the room as an "evento" with the weapon and the empty-hand style, and the others play the combo on
 * him from it. A student or professor fights only while his card's conditions hold (Condicoes).
 *
 * <p>Empty hands have no combo: each blow is drawn at random from the style's moves (Estilo), never the one before
 * it, in short runs that chain hand to hand or foot to foot. The draw is each client's own, so two clients may see
 * different blows; it is only a look.
 *
 * <p>Credits: the sword, axe and katana combos, the spear's thrusts and the fist moves are Epic Fight animations by
 * the Epic Fight team (Yesman, Antikythera Studios); the spear's spins, the kicks and the other empty-hand moves
 * ({@code punhos_*}, {@code pes_*}, {@code misto_*}, {@code maos_forte}) are Weapons of Miracles animations by
 * reascer and the Weapons of Miracles team. Both are used with their authors' written permission, on the condition
 * of this credit; only animations are used, never their textures. See
 * {@code assets/cpmhotkeys/ataques/CREDITS.md}.
 */
public final class Combate {
    public enum Arma {
        AUTO, ESPADA, MACHADO, LANCA, KATANA, MAOS;

        Arma proxima() {
            return values()[(ordinal() + 1) % values().length];
        }

        String chave() {
            return name().toLowerCase(Locale.ROOT);
        }

        public static Arma de(String s) {
            try {
                return valueOf(s);
            } catch (RuntimeException e) {
                return AUTO;
            }
        }
    }

    /** What empty hands fight with; the moves are the ones in the pools named here. */
    public enum Estilo {
        PUNHOS("punhos"), PES("pes"), HIBRIDO("punhos", "pes", "misto");

        final String[] pools;

        Estilo(String... pools) {
            this.pools = pools;
        }

        Estilo proximo() {
            return values()[(ordinal() + 1) % values().length];
        }

        String chave() {
            return name().toLowerCase(Locale.ROOT);
        }

        public static Estilo de(String s) {
            try {
                return valueOf(s);
            } catch (RuntimeException e) {
                return HIBRIDO;
            }
        }
    }

    private static final boolean ANIMADOR = Lancador.carregado("playeranimator");
    /** After a blow ends, how long the next swing still continues the combo instead of starting over. */
    private static final long JANELA = 450;
    /** A "evento" older or newer than this (Worker clock) is dropped; an id seen again within it plays once. */
    private static final long JANELA_EVENTO = 30_000;
    /** How far along the aim a block under the feet counts. */
    private static final double ALCANCE_BAIXO = 4;

    /** The local player's own switch and weapon (saved in combate.json). */
    public static boolean ligado;
    public static Arma arma = Arma.AUTO;
    public static Estilo estilo = Estilo.HIBRIDO;
    /** Não animar ao errar: a swing that hits nobody is no blow, so nothing goes to the others. */
    public static boolean naoAnimarErro = true;
    /** Soco Poderoso: the local punch as an Epic fist blow, even with a weapon in hand (the "soco" order). */
    public static boolean socoPoderoso;
    /** Sort ALL (the owner's own, not shown to anyone else): every blow drawn from all the moves, whatever is in hand. */
    public static boolean sortAll;
    /** The account Sort ALL is for. */
    private static final String DONO = "MetroidVant";
    /** How often a weapon's next blow is one of its extras instead of the combo's next one. */
    private static final float EXTRA = 0.35f;
    /** Every move's prefix, for Sort ALL. */
    private static final String[] TODOS = {"espada", "katana", "lanca", "machado", "punhos", "pes", "misto"};

    /** The keys: the switch, the weapon, and the screen (no default key for the screen). */
    public static Hotkey combate, combateArma, tela;

    /** Ids of the "evento"s played lately (id to when), so a repeat plays once. */
    private static final Map<String, Long> VISTOS = new ConcurrentHashMap<>();

    /** The combo of the one player animated at a time. */
    private static int passo = -1;
    private static long janelaAte;
    private static Arma ultimaArma;
    /** A click during a blow: it rushes that blow's end and is thrown as soon as it is over (Combate.tick). */
    private static AbstractClientPlayer pendenteP;
    private static Arma pendenteA;
    private static Estilo pendenteE;
    private static boolean pendenteForte;
    /** Soco Poderoso: the "soco" order's punch, an Epic fist blow even with a weapon in hand. */
    private static boolean forcarMaos;
    /** Inside the left click (MinecraftMixin): only its swing can be a miss, not one from using an item. */
    private static boolean atacando;
    /** The empty hands' draw: the last blow, what is left of the run, and whether the run stays on the same limb. */
    private static final Random SORTE = new Random();
    private static String ultimoGolpe;
    private static int sequencia;
    private static boolean mesmoMembro;

    private Combate() {}

    // ---------- ligação com a Autoridade ----------

    /** Called once by CombateFabric: the keys, the saved state, the hooks, the cards and the tick. */
    public static void iniciar() {
        combate = new Hotkey("key.cpmhotkeys.mestre.combate");
        combateArma = new Hotkey("key.cpmhotkeys.mestre.combate_arma");
        tela = new Hotkey("key.combatemidgard.tela");
        carregar();
        Cartas.iniciar();
        Rede.aoReceber("evento", Combate::receberEvento);
        Ganchos.combate = new Gancho();
        Plataforma.fimTick(mc -> {
            boolean inGame = mc.player != null && mc.screen == null;
            if (combate.pressed(mc) && inGame) alternar();
            if (combateArma.pressed(mc) && inGame) proximaArma();
            if (tela.pressed(mc) && inGame) mc.setScreen(new CombateScreen());
            Socos.tick();
            tick(mc);
        });
    }

    /** What B calls back into: the attack clicks, the pose check and the development test (Posar). */
    private static final class Gancho implements Ganchos.Combate {
        @Override
        public void cliqueAtaque(Minecraft mc) {
            Socos.ataqueComum(mc);
            atacando(true);
        }

        @Override
        public void fimCliqueAtaque() {
            atacando(false);
        }

        @Override
        public boolean animando(Object jogador) {
            return Combate.animando(jogador);
        }

        @Override
        public void abrirTela(Minecraft mc) {
            mc.setScreen(new CombateScreen());
        }

        @Override
        public void testar(String a, String e) {
            ligado = true;
            naoAnimarErro = false; // the test swings at the air
            emTeste = true;
            Combate.arma = Arma.valueOf(a.toUpperCase(Locale.ROOT));
            if (e != null) {
                Combate.estilo = Estilo.de(e);
            }
        }
    }

    // ---------- estado salvo (config/combatemidgard/combate.json) ----------

    private static Path arquivo() {
        return Lancador.config().resolve("combatemidgard").resolve("combate.json");
    }

    /** Loads the switch and weapon; the first run takes them from the mestre.json that B used to keep them in. */
    private static void carregar() {
        Path f = arquivo();
        Path velho = Lancador.config().resolve("autoridade").resolve("mestre.json");
        Path de = Files.exists(f) ? f : Files.exists(velho) ? velho : null;
        if (de == null) {
            return;
        }
        try {
            JsonObject o = JsonParser.parseString(Files.readString(de)).getAsJsonObject();
            if (o.has("socoPoderoso")) socoPoderoso = o.get("socoPoderoso").getAsBoolean();
            if (o.has("combate")) ligado = o.get("combate").getAsBoolean();
            if (o.has("combateSortAll")) sortAll = o.get("combateSortAll").getAsBoolean();
            if (o.has("combateNaoErro")) naoAnimarErro = o.get("combateNaoErro").getAsBoolean();
            if (o.has("combateEstilo")) estilo = Estilo.de(o.get("combateEstilo").getAsString());
            if (o.has("combateArma")) arma = Arma.de(o.get("combateArma").getAsString());
        } catch (RuntimeException | IOException e) {
            Rede.LOG.warn("Combate: não li {}: {}", de, e.toString());
        }
        if (de != f) {
            salvar();
        }
    }

    public static void salvar() {
        JsonObject o = new JsonObject();
        o.addProperty("socoPoderoso", socoPoderoso);
        o.addProperty("combate", ligado);
        o.addProperty("combateArma", arma.name());
        o.addProperty("combateEstilo", estilo.name());
        o.addProperty("combateNaoErro", naoAnimarErro);
        o.addProperty("combateSortAll", sortAll);
        try {
            Path f = arquivo();
            Files.createDirectories(f.getParent());
            Files.writeString(f, new GsonBuilder().setPrettyPrinting().create().toJson(o));
        } catch (IOException e) {
            Rede.LOG.warn("Combate: não salvei: {}", e.toString());
        }
    }

    // ---------- controles (mestre, professor ou aluno com carta) ----------

    /** Without a card (and not the mestre) the switches stay locked and say so. */
    private static boolean bloqueado() {
        if (Cartas.podeLutar()) {
            return false;
        }
        Mestre.mensagem(Component.translatable("message.combatemidgard.sem_carta"));
        return true;
    }

    public static void alternar() {
        if (bloqueado()) return;
        ligado = !ligado;
        mudou();
        Mestre.mensagem(Component.translatable(ligado ? "message.cpmhotkeys.combate.ligado"
                : "message.cpmhotkeys.combate.desligado", nomeArma(arma)));
    }

    public static void proximaArma() {
        if (bloqueado()) return;
        arma = arma.proxima();
        mudou();
        Mestre.mensagem(Component.translatable("message.cpmhotkeys.combate.arma", nomeArma(arma)));
    }

    public static void proximoEstilo() {
        if (bloqueado()) return;
        estilo = estilo.proximo();
        mudou();
        Mestre.mensagem(Component.translatable("message.cpmhotkeys.combate.estilo", nomeEstilo(estilo)));
    }

    /** Whether this is the owner's game, the only one that shows Sort ALL. */
    public static boolean dono() {
        return DONO.equalsIgnoreCase(Minecraft.getInstance().getUser().getName());
    }

    public static void alternarSortAll() {
        sortAll = !sortAll;
        salvar();
    }

    public static void alternarErro() {
        if (bloqueado()) return;
        naoAnimarErro = !naoAnimarErro;
        mudou();
    }

    public static Component nomeEstilo(Estilo e) {
        return Component.translatable("screen.cpmhotkeys.combate.estilo." + e.chave());
    }

    public static Component nomeArma(Arma a) {
        return Component.translatable("screen.cpmhotkeys.combate.arma." + a.chave());
    }

    /** Ataques épicos on, or Soco Poderoso: the empty-hand swings are Epic fist blows then. */
    public static boolean ativo() {
        return ligado || socoPoderoso;
    }

    public static void mudou() {
        salvar();
        passo = -1;
    }

    /**
     * Whether this client's own swings fight now: the mestre always, a student or professor while his card's
     * conditions hold. Conditions are read from what the player is doing right now (the aim, the item in hand).
     */
    /** Dev test (Posar's cliques): the offline test client fights without a card. */
    private static boolean emTeste;

    public static boolean lutaLocal() {
        if (emTeste) {
            return true;
        }
        if (!Cartas.podeLutar()) {
            return false;
        }
        if (Rede.MESTRE) {
            return true;
        }
        Minecraft mc = Minecraft.getInstance();
        Cartas.Carta c = Cartas.minha();
        if (c == null || mc.player == null) {
            return false;
        }
        Entity alvo = mc.hitResult instanceof EntityHitResult eh ? eh.getEntity() : null;
        return Condicoes.valem(c.condicoes(), new Condicoes.Contexto(mc.player, alvo));
    }

    // ---------- golpes ----------

    /**
     * A blow of this client's own fighter (the mestre, a student or a professor), sent to the room as an "evento": only
     * the blow, with the weapon and the empty-hand style; the others play the combo on him from it.
     */
    /**
     * Sends the blow that just played. "anim" names the very animation drawn here (an extra, a jump slam, a Sort ALL
     * pick), so everyone sees the same one; older mods ignore it and draw their own from "arma" and "maos".
     */
    private static void enviarGolpe(Arma a, Estilo e, boolean forte, String anim) {
        if (!Cartas.podeLutar()) {
            return;
        }
        JsonObject o = new JsonObject();
        o.addProperty("id", UUID.randomUUID().toString());
        o.addProperty("ts", Rede.agora());
        o.addProperty("ator", Minecraft.getInstance().getUser().getProfileId().toString());
        o.addProperty("acao", "golpe");
        o.addProperty("arma", a.name());
        o.addProperty("maos", e.name());
        if (forte) {
            o.addProperty("forte", true);
        }
        o.addProperty("anim", anim);
        JsonObject m = new JsonObject();
        m.addProperty("t", "evento");
        m.addProperty("o", o.toString());
        Rede.enviar(m);
    }

    /**
     * A "evento" from another fighter. The Worker says whether it came from the mestre; otherwise its author must hold
     * a card as student or professor here. Then his blow plays here. Only "golpe" events play, once per id.
     */
    private static void receberEvento(JsonObject m) {
        if (!ANIMADOR || !m.has("o")) {
            return;
        }
        boolean doMestre = m.has("mestre") && m.get("mestre").getAsBoolean();
        JsonObject o;
        UUID ator;
        try {
            o = JsonParser.parseString(m.get("o").getAsString()).getAsJsonObject();
            ator = UUID.fromString(o.get("ator").getAsString());
        } catch (RuntimeException e) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (ator.equals(mc.getUser().getProfileId()) || mc.level == null) {
            return;
        }
        if (!doMestre) {
            Cartas.Carta c = Cartas.de(ator);
            if (c == null || (c.papel() != Cartas.Papel.ALUNO && c.papel() != Cartas.Papel.PROFESSOR)) {
                return;
            }
        }
        if (!o.has("id") || !o.has("acao") || !"golpe".equals(o.get("acao").getAsString()) || !o.has("ts")
                || !o.has("arma") || Math.abs(Rede.agora() - o.get("ts").getAsLong()) > JANELA_EVENTO) {
            return;
        }
        if (!novoEvento(o.get("id").getAsString())) {
            return;
        }
        Arma a = Arma.de(o.get("arma").getAsString());
        Estilo e = Estilo.de(o.has("maos") ? o.get("maos").getAsString() : "HIBRIDO");
        if (a == Arma.AUTO || !(mc.level.getPlayerByUUID(ator) instanceof AbstractClientPlayer p)) {
            return;
        }
        // the blow the fighter drew, played as it is: no draw here, and this player's own combo is left alone
        String anim = o.has("anim") ? o.get("anim").getAsString() : null;
        if (anim != null && Ganchos.visuais.animExiste(anim)) {
            Ganchos.visuais.animTocar(p, anim, Ganchos.visuais.animTocando(p));
            return;
        }
        forcarMaos = o.has("forte") && o.get("forte").getAsBoolean();
        try {
            golpe(p, a, e);
        } finally {
            forcarMaos = false;
        }
    }

    /** True the first time an "evento" id is seen within JANELA_EVENTO; older ids are forgotten. */
    private static boolean novoEvento(String id) {
        long agora = System.currentTimeMillis();
        VISTOS.values().removeIf(t -> agora - t > JANELA_EVENTO);
        return VISTOS.putIfAbsent(id, agora) == null;
    }

    // ---------- swings ----------

    /**
     * Any living entity's swing on this client (SwingMixin). Only the local player's swing fights here, when
     * lutaLocal(); it is also sent to the room as an "evento". The others' blows come as "evento" (receberEvento).
     */
    public static void swing(LivingEntity e, InteractionHand hand) {
        if (!ANIMADOR || hand != InteractionHand.MAIN_HAND || !(e instanceof AbstractClientPlayer p)
                || !e.level().isClientSide()) {
            return;
        }
        // only the attack click is a blow: dropping (Q), placing or using an item swings the arm too
        if (p != Minecraft.getInstance().player || !lutaLocal() || !(atacando || forcarMaos)) {
            return;
        }
        Arma a = armaDoGolpe(p, ligado, socoPoderoso, arma);
        if (a != null && (forcarMaos || !errou())) {
            golpe(p, a, estilo);
        }
    }

    /** What a swing of p's plays as; null for a plain vanilla swing. */
    private static Arma armaDoGolpe(AbstractClientPlayer p, boolean on, boolean socos, Arma a) {
        if (forcarMaos) {
            return Arma.MAOS;
        }
        if (!on) {
            // Soco Poderoso alone: only the empty hand's swings are fist blows
            return socos && p.getMainHandItem().isEmpty() ? Arma.MAOS : null;
        }
        return a == Arma.AUTO ? pelaMao(p.getMainHandItem()) : a;
    }

    /** Não animar ao errar: whether this swing of the local player missed, from the crosshair. */
    private static boolean errou() {
        return naoAnimarErro && !(Minecraft.getInstance().hitResult instanceof EntityHitResult);
    }

    /** The left click starts or ends (MinecraftMixin). */
    public static void atacando(boolean sim) {
        atacando = sim;
    }

    /**
     * Whether the local swing stays out of the server (LocalPlayerMixin): a click at the air, with Não animar ao
     * errar on, that would have been a blow. The player still sees the hand swing.
     */
    public static boolean engolirSwing(InteractionHand hand) {
        Minecraft mc = Minecraft.getInstance();
        return atacando && ANIMADOR && lutaLocal() && naoAnimarErro && hand == InteractionHand.MAIN_HAND
                && mc.player != null && mc.hitResult != null && mc.hitResult.getType() == HitResult.Type.MISS
                && armaDoGolpe(mc.player, ligado, socoPoderoso, arma) != null;
    }

    /**
     * Whether p aims at the block layer under the feet, at the block p stands on or one next to it: a target that
     * low is kicked. Entities don't count, the aim goes through them: what stands there is what is being aimed at.
     */
    private static boolean mirandoBaixo(AbstractClientPlayer p) {
        if (!(p.pick(ALCANCE_BAIXO, 1f, false) instanceof BlockHitResult b) || b.getType() != HitResult.Type.BLOCK) {
            return false;
        }
        BlockPos alvo = b.getBlockPos(), pe = p.getOnPos();
        return alvo.getY() == pe.getY() && Math.abs(alvo.getX() - pe.getX()) <= 1
                && Math.abs(alvo.getZ() - pe.getZ()) <= 1;
    }

    /** True while the local swings are animated here (Soco Poderoso then stays out of the way). */
    public static boolean ativoLocal() {
        return ANIMADOR && lutaLocal() && ativo();
    }

    /** The "soco" order's gesture as an Epic fist blow; false without playerAnimator (then Socos does it). */
    public static boolean socoEpico() {
        Minecraft mc = Minecraft.getInstance();
        if (!ANIMADOR || mc.player == null) {
            return false;
        }
        forcarMaos = true;
        try {
            mc.player.swing(InteractionHand.MAIN_HAND);
        } finally {
            forcarMaos = false;
        }
        return true;
    }

    /** True while an Ataque épico plays on this player (AtaqueSemSwingMixin, CpmPoseMixin). */
    public static boolean animando(Object jogador) {
        return ANIMADOR && jogador instanceof Entity && Ganchos.visuais.animTocando(jogador);
    }

    /** True while a mirrored blow plays on this player: the items are drawn in each other's hand. */
    public static boolean maoTrocada(Object jogador) {
        return ANIMADOR && jogador instanceof Entity && Ganchos.visuais.animMaoTrocada(jogador);
    }

    /** Every tick: the blow's speed and steps, and a click that came during it, thrown once it is over. */
    public static void tick(Minecraft mc) {
        if (!ANIMADOR) {
            return;
        }
        Ganchos.visuais.animTick(mc);
        if (janelaAte == Long.MAX_VALUE && !Ganchos.visuais.animTocandoAlguem()) {
            janelaAte = System.currentTimeMillis() + JANELA;
        }
        if (pendenteP == null) {
            return;
        }
        if (pendenteP.isRemoved()) {
            pendenteP = null;
        } else if (Ganchos.visuais.animLivre()) {
            AbstractClientPlayer p = pendenteP;
            pendenteP = null;
            forcarMaos = pendenteForte;
            try {
                golpe(p, pendenteA, pendenteE);
            } finally {
                forcarMaos = false;
            }
        }
    }

    /** "pulo" in the air (not swimming, flying, gliding, riding or on a ladder), "corrida" while sprinting. */
    private static String especial(AbstractClientPlayer p) {
        if (forcarMaos) {
            return "forte"; // the Soco order: Weapons of Miracles' strong punch
        }
        // really in the air: jumping up or falling, not just off the ground for a tick (a step, a ledge's lip)
        if (!p.onGround() && (p.getDeltaMovement().y > 0 || p.fallDistance > 0.2f) && !p.isInWater() && !p.onClimbable() && !p.getAbilities().flying && !p.isPassenger()
                && !p.isFallFlying()) {
            return "pulo";
        }
        return p.isSprinting() ? "corrida" : null;
    }

    private static void golpe(AbstractClientPlayer p, Arma a, Estilo est) {
        long agora = System.currentTimeMillis();
        boolean seguido = Ganchos.visuais.animTocando(p);
        if (seguido && !Ganchos.visuais.animLivre()) {
            pendenteP = p; // one click waits for the blow on screen, which hurries; more don't stack
            pendenteA = a;
            pendenteE = est;
            pendenteForte = forcarMaos;
            Ganchos.visuais.animApressar();
            return;
        }
        pendenteP = null;
        String nome;
        String especial = especial(p);
        if (sortAll && !forcarMaos && dono()) {
            nome = sortearTudo(especial);
        } else if (a == Arma.MAOS && !forcarMaos) {
            nome = sortear(p, especial, !seguido && agora >= janelaAte, est);
        } else if (especial != null && Ganchos.visuais.animExiste(a.chave() + "_" + especial)) {
            nome = sorteio(versoes(a.chave(), especial));
            passo = -1; // the next blow on the ground starts the combo
        } else {
            passo = a == ultimaArma && (seguido || agora < janelaAte) ? passo + 1 : 0;
            if (passo > 0 && !Ganchos.visuais.animExiste(a.chave() + "_" + (passo + 1))) {
                passo = 0; // each weapon has its own combo length: past the last blow it starts over
            }
            nome = a.chave() + "_" + (passo + 1);
            // now and then one of the weapon's other blows in its place, the combo going on after it
            List<String> extras = new ArrayList<>();
            for (int k = 1; Ganchos.visuais.animExiste(a.chave() + "_extra" + k); k++) {
                if (!(a.chave() + "_extra" + k).equals(ultimoGolpe)) {
                    extras.add(a.chave() + "_extra" + k);
                }
            }
            if (passo > 0 && !extras.isEmpty() && SORTE.nextFloat() < EXTRA) {
                nome = sorteio(extras);
            }
        }
        ultimaArma = a;
        if (!Ganchos.visuais.animTocar(p, nome, seguido)) {
            janelaAte = 0;
            return;
        }
        janelaAte = Long.MAX_VALUE; // until the blow ends: then JANELA more (Combate.tick)
        ultimoGolpe = nome;
        if (p == Minecraft.getInstance().player) {
            // sent when it plays, a blow that waited for the last one too, with the name drawn
            enviarGolpe(a, est, forcarMaos, nome);
        }
    }

    /**
     * The next empty-hand blow. The styles are for empty hands: with something in hand (the Mãos weapon chosen)
     * it is the hybrid. A run lasts one to three blows and chains the limb the last blow ended on to another one;
     * only feet have runs that stay on the same foot too. The last blow and its mirror image are never drawn.
     * A fight that starts with a punch ({@code inicio}) starts with a straight one.
     */
    private static String sortear(AbstractClientPlayer p, String especial, boolean inicio, Estilo est) {
        Estilo e = !p.getMainHandItem().isEmpty() ? Estilo.HIBRIDO : est;
        if (e == Estilo.HIBRIDO && mirandoBaixo(p)) {
            e = Estilo.PES;
        }
        if (especial != null) {
            // "misto" has no jump or dash of its own
            List<String> l = versoes(e == Estilo.HIBRIDO ? e.pools[SORTE.nextInt(2)] : e.pools[0], especial);
            if (!l.isEmpty()) {
                return sorteio(l);
            }
        }
        if (inicio && e != Estilo.PES) {
            List<String> diretos = new ArrayList<>();
            for (String n : SOCOS_DIRETOS) {
                if (ultimoGolpe == null || !semEspelho(n).equals(semEspelho(ultimoGolpe))) {
                    diretos.add(n);
                }
            }
            return diretos.get(SORTE.nextInt(diretos.size()));
        }
        if (--sequencia < 0) {
            sequencia = SORTE.nextInt(3);
            mesmoMembro = e == Estilo.PES && SORTE.nextBoolean();
        }
        List<String> todos = Ganchos.visuais.animGolpesDe(e.pools);
        List<String> novos = new ArrayList<>();
        for (String n : todos) {
            if (ultimoGolpe == null || !semEspelho(n).equals(semEspelho(ultimoGolpe))) {
                novos.add(n);
            }
        }
        char fim = ultimoGolpe == null ? 0 : Ganchos.visuais.animUltimoMembro(ultimoGolpe);
        List<String> certos = new ArrayList<>();
        for (String n : novos) {
            if (fim == 0 || (Ganchos.visuais.animPrimeiroMembro(n) == fim) == mesmoMembro) {
                certos.add(n);
            }
        }
        List<String> l = !certos.isEmpty() ? certos : !novos.isEmpty() ? novos : todos;
        return l.isEmpty() ? "maos_forte" : l.get(SORTE.nextInt(l.size()));
    }

    /** A move's air or run blows: {@code <base>_pulo}, {@code _pulo2}... that exist and are drawn. */
    private static List<String> versoes(String base, String especial) {
        List<String> l = new ArrayList<>();
        for (int k = 1; k <= 9; k++) {
            String n = base + "_" + especial + (k == 1 ? "" : k);
            if (Ganchos.visuais.animExiste(n) && !Ganchos.visuais.animFora(n)) {
                l.add(n);
            }
        }
        return l;
    }

    /** One of l, not the last blow if anything else is there. */
    private static String sorteio(List<String> l) {
        if (l.size() > 1) {
            l.remove(ultimoGolpe);
        }
        return l.get(SORTE.nextInt(l.size()));
    }

    /** Sort ALL: any move of any weapon or style; in the air any air blow, sprinting any run blow. */
    private static String sortearTudo(String especial) {
        List<String> l = new ArrayList<>();
        if (especial != null) {
            for (String b : TODOS) {
                l.addAll(versoes(b, especial));
            }
        }
        if (l.isEmpty()) {
            l = new ArrayList<>(Ganchos.visuais.animGolpesDe(TODOS));
        }
        return l.isEmpty() ? "maos_forte" : sorteio(l);
    }

    /** The straight punches, each with its mirror image: what a fight opens with. */
    private static final List<String> SOCOS_DIRETOS = List.of("punhos_1", "punhos_1_e", "punhos_2", "punhos_2_e");

    private static String semEspelho(String nome) {
        return nome.endsWith("_e") ? nome.substring(0, nome.length() - 2) : nome;
    }

    /** Auto: the weapon from the item in hand, or null for something that isn't one (plain vanilla swing). */
    public static Arma pelaMao(ItemStack s) {
        if (s.isEmpty()) {
            return Arma.MAOS;
        }
        String id = BuiltInRegistries.ITEM.getKey(s.getItem()).getPath();
        if (s.is(Items.TRIDENT) || id.matches(".*(spear|lance|lanca|halberd|glaive|pike|naginata).*")) {
            return Arma.LANCA;
        }
        if (id.matches(".*(katana|greatsword|claymore|longsword|odachi|zweihander|tachi|espadao).*")) {
            return Arma.KATANA;
        }
        if (s.is(ItemTags.AXES) || s.is(Items.MACE) || id.matches(".*(axe|hammer|machado|martelo).*")) {
            return Arma.MACHADO;
        }
        if (s.is(ItemTags.SWORDS) || id.matches(".*(sword|dagger|saber|rapier|espada|adaga).*")) {
            return Arma.ESPADA;
        }
        return null;
    }
}
