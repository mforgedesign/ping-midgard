package cpmhotkeys;

import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import com.tom.cpm.shared.MinecraftClientAccess;
import com.tom.cpm.shared.animation.AnimationEngine;
import com.tom.cpm.shared.animation.AnimationTrigger;
import com.tom.cpm.shared.animation.IAnimation;
import com.tom.cpm.shared.config.ModConfig;
import com.tom.cpm.shared.config.Player;
import com.tom.cpm.shared.definition.ModelDefinition;
import com.tom.cpm.shared.parts.anim.ParameterDetails;
import com.tom.cpm.shared.parts.anim.menu.AbstractDropdownButtonData;
import com.tom.cpm.shared.parts.anim.menu.AbstractGestureButtonData;
import com.tom.cpm.shared.parts.anim.menu.CustomPoseGestureButtonData;
import net.minecraft.client.Minecraft;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Keeps the gesture menu of the current model as the player left it, and plays the transition of a model that has one.
 *
 * <p>CPM resets every layer, dropdown and slider when the model is loaded again (which a resend does). The values are
 * saved each tick and written back when the same model comes back. The pose and the playing gesture (values 0 and 1)
 * CPM keeps by itself.
 *
 * <p>Transition convention, for any model: a dropdown named G plus one-shot gestures "Vestir g" and "Tirar g". When the
 * player moves the dropdown between "off" (blank, or "Sem g") and any other option, the gesture
 * plays and the new option is applied halfway through it. Pressing the gesture button does the same from the other
 * side: "Vestir g" selects the last option used (or the last one listed) and "Tirar g" selects "off". Pressing the
 * button of the state already shown only stops the gesture, which also cancels a transition not yet applied.
 * A restore is not a change, so a resend never plays it: a dropdown or button only counts as used by the player
 * while a CPM menu is open, and a transition gesture with no transition running is stopped, so no resend can replay
 * it. Limit: a CPM key bound straight to the dropdown or button, with no menu open, plays no transition; the mod's
 * own "put on"/"take off" keys do (see {@link #tecla}).
 */
public final class Guarda {
    private static final Logger LOG = LoggerFactory.getLogger("cpmhotkeys");
    /** Values 0 (pose) and 1 (gesture) are CPM's to keep. */
    private static final int PRIMEIRO = 2;
    /** Ticks to wait after the model loads again, so CPM has already reset the values. */
    private static final int ESPERA = 2;
    /** Ticks after loading during which the saved values are written back. */
    private static final int JANELA = 10;
    /** Ticks after loading during which a value changed without the menu is still taken as a late reset. */
    private static final int TARDE = 100;
    /** Ticks after the CPM menu closes during which a change still counts as made in it. */
    private static final int FOLGA = 3;

    /** Parameters of the loaded model; a new object means the model was loaded again. */
    private static ParameterDetails visto;
    private static String modelo, assinatura;
    private static byte[] salvo;
    private static int idade;
    private static boolean restaurar;
    /** Last option seen in each dropdown that has a transition. */
    private static final Map<String, String> ultima = new HashMap<>();
    private static Transicao atual;
    /** Last "on" option of each dropdown with a transition, for the "Vestir" button. */
    private static final Map<String, String> ligada = new HashMap<>();
    /** Gesture value seen on the last tick; a new one is a button press. */
    private static int gestoAntes;
    private static long ticks, menuVistoEm = -1000;
    private static boolean quebrado;
    /** System.nanoTime() of the last change the player made to the model; 0 when none. */
    private static long mudouEm;

    private static final class Transicao {
        String grupo, alvo;
        int id;
        long trocaEm, fimEm;
        boolean trocado;
    }

    private Guarda() {
    }

    /** True while a transition plays or a CPM menu is open; automatic resends wait. */
    static boolean ocupado() {
        return atual != null || ticks - menuVistoEm <= FOLGA;
    }

    /** Auto-Pisca counts its interval from here too, so it does not resend right after a change. */
    static long mudouEm() {
        return mudouEm;
    }

    /**
     * The "put on" ({@code veste}) or "take off" hotkey: does what the gesture button of the first dropdown with a
     * transition does. False if the model has none or is still loading.
     */
    static boolean tecla(boolean veste) {
        return tecla(veste, null);
    }

    /** {@link #tecla(boolean)} for the dropdown named {@code alvoGrupo}, any case; null for the first one. */
    static boolean tecla(boolean veste, String alvoGrupo) {
        if (quebrado || idade < JANELA) {
            return false;
        }
        try {
            Player<?> eu = MinecraftClientAccess.get().getCurrentClientPlayer();
            ModelDefinition def = eu == null ? null : eu.getModelDefinition();
            if (def == null || def.getAnimations() == null || def.getAnimations().getParams() != visto
                    || !ModConfig.getCommonConfig().getString("selectedModel", "").equals(modelo)) {
                return false;
            }
            List<AbstractGestureButtonData> botoes = def.getAnimations().getNamedActions();
            for (AbstractGestureButtonData b : botoes) {
                if (!(b instanceof AbstractDropdownButtonData menu)) {
                    continue;
                }
                String grupo = menu.getName();
                if (alvoGrupo != null && !alvoGrupo.equalsIgnoreCase(grupo)) {
                    continue;
                }
                CustomPoseGestureButtonData vestir = gesto(botoes, "Vestir " + grupo);
                CustomPoseGestureButtonData tirar = gesto(botoes, "Tirar " + grupo);
                if (vestir == null || tirar == null) {
                    continue;
                }
                boolean pendente = atual != null && !atual.trocado && atual.grupo.equals(grupo);
                if (desligado(grupo, pendente ? atual.alvo : menu.get()) != veste) {
                    return true; // already shown, or on its way
                }
                AnimationEngine motor = MinecraftClientAccess.get().getPlayerRenderManager().getAnimationEngine();
                if (desligado(grupo, menu.get()) != veste) {
                    // the opposite transition had not applied yet: cancel it
                    motor.clearGesture(def);
                    atual = null;
                    mudouEm = System.nanoTime();
                    return true;
                }
                String alvo = opcao(menu, !veste, veste ? ligada.get(grupo) : null);
                if (alvo == null) {
                    return true;
                }
                if (atual != null && !atual.trocado && !atual.grupo.equals(grupo)) {
                    trocar(botoes);
                }
                CustomPoseGestureButtonData g = veste ? vestir : tirar;
                if ((motor.getGestureValue(1) & 0xff) == g.id) {
                    motor.clearGesture(def);
                }
                g.activate();
                iniciar(def, grupo, alvo, g, System.nanoTime(), "atalho");
                return true;
            }
            return false;
        } catch (RuntimeException | LinkageError e) {
            quebrado = true;
            atual = null;
            LOG.error("Guarda de gestos desligada: o CPM mudou", e);
            return false;
        }
    }

    /** True once {@code def} is the selected model and its menu values are settled. */
    static boolean carregado(ModelDefinition def) {
        return quebrado || idade >= JANELA && def.getAnimations().getParams() == visto
                && ModConfig.getCommonConfig().getString("selectedModel", "").equals(modelo);
    }

    /** The option a dropdown shows, or is about to show while its transition plays. */
    static String mostrando(AbstractDropdownButtonData menu) {
        return atual != null && !atual.trocado && atual.grupo.equals(menu.getName()) ? atual.alvo : menu.get();
    }

    /** Finishes a running transition and drops a leftover transition gesture; called before every resend. */
    static void encerrar() {
        if (quebrado) {
            return;
        }
        try {
            Player<?> eu = MinecraftClientAccess.get().getCurrentClientPlayer();
            ModelDefinition def = eu == null ? null : eu.getModelDefinition();
            if (def == null || def.getAnimations() == null) {
                atual = null;
                return;
            }
            AnimationEngine motor = MinecraftClientAccess.get().getPlayerRenderManager().getAnimationEngine();
            List<AbstractGestureButtonData> botoes = def.getAnimations().getNamedActions();
            if (atual != null) {
                terminar(motor, def, botoes);
            } else {
                pararSobra(motor, def, botoes);
            }
        } catch (RuntimeException | LinkageError e) {
            quebrado = true;
            atual = null;
            LOG.error("Guarda de gestos desligada: o CPM mudou", e);
        }
    }

    static void tick(Minecraft client) {
        if (quebrado || client.player == null) {
            return;
        }
        ticks++;
        if (client.screen != null && client.screen.getClass().getName().startsWith("com.tom.cpm.")) {
            menuVistoEm = ticks;
        }
        try {
            atualizar();
        } catch (RuntimeException | LinkageError e) {
            // another CPM version: keep the hotkeys working without this
            quebrado = true;
            atual = null;
            LOG.error("Guarda de gestos desligada: o CPM mudou", e);
        }
    }

    private static void atualizar() {
        Player<?> eu = MinecraftClientAccess.get().getCurrentClientPlayer();
        ModelDefinition def = eu == null ? null : eu.getModelDefinition();
        if (def == null || def.getAnimations() == null) {
            return;
        }
        ParameterDetails params = def.getAnimations().getParams();
        int n = params == null ? 0 : params.createSyncParams().length;
        if (n <= PRIMEIRO) {
            return;
        }
        AnimationEngine motor = MinecraftClientAccess.get().getPlayerRenderManager().getAnimationEngine();
        String selecionado = ModConfig.getCommonConfig().getString("selectedModel", "");
        List<AbstractGestureButtonData> botoes = def.getAnimations().getNamedActions();

        if (params != visto) {
            if (modelo != null && !selecionado.equals(modelo)) {
                mudouEm = System.nanoTime();
            }
            StringBuilder nomes = new StringBuilder();
            botoes.forEach(b -> nomes.append(b.getName()).append('\n'));
            restaurar = salvo != null && salvo.length == n && selecionado.equals(modelo)
                    && nomes.toString().equals(assinatura);
            if (!restaurar) {
                salvo = null;
                ligada.clear();
            }
            visto = params;
            modelo = selecionado;
            assinatura = nomes.toString();
            idade = 0;
            ultima.clear();
            return;
        }
        if (idade < JANELA) {
            idade++;
            if (idade > ESPERA) {
                if (restaurar) {
                    for (int i = PRIMEIRO; i < n; i++) {
                        motor.setGestureValue(i, salvo[i] & 0xff);
                    }
                }
                if (atual != null) {
                    // loaded again in the middle of a transition: finish it without replaying
                    if (restaurar) {
                        terminar(motor, def, botoes);
                    } else {
                        motor.clearGesture(def);
                        atual = null;
                    }
                }
            }
            if (atual == null) {
                pararSobra(motor, def, botoes);
            }
            gestoAntes = motor.getGestureValue(1) & 0xff;
            return;
        }
        // another model was picked and has not arrived yet: these values still belong to the old one
        if (!selecionado.equals(modelo)) {
            return;
        }
        boolean manual = ticks - menuVistoEm <= FOLGA;
        if (idade < TARDE) {
            idade++;
            if (restaurar && !manual && atual == null && reporTardio(motor, n)) {
                return;
            }
        }
        transicao(motor, def, botoes, manual);
        byte[] valores = new byte[n];
        for (int i = 0; i < n; i++) {
            valores[i] = motor.getGestureValue(i);
        }
        // pose, gesture, layer, dropdown or slider changed
        if (salvo != null && !Arrays.equals(salvo, valores)) {
            mudouEm = System.nanoTime();
        }
        salvo = valores;
    }

    /** Writes the saved values again if CPM reset them after the restore; true if anything was written. */
    private static boolean reporTardio(AnimationEngine motor, int n) {
        boolean mudou = false;
        for (int i = PRIMEIRO; i < n; i++) {
            if (motor.getGestureValue(i) != salvo[i]) {
                motor.setGestureValue(i, salvo[i] & 0xff);
                mudou = true;
            }
        }
        if (mudou) {
            LOG.info("Valores do menu mudaram sozinhos depois de recarregar o model: repostos sem transicao");
        }
        return mudou;
    }

    /** Stops a "Vestir"/"Tirar" gesture that has no transition running, so a resend cannot replay it. */
    private static void pararSobra(AnimationEngine motor, ModelDefinition def, List<AbstractGestureButtonData> botoes) {
        int ativo = motor.getGestureValue(1) & 0xff;
        if (ativo == 0) {
            return;
        }
        for (AbstractGestureButtonData b : botoes) {
            if (!(b instanceof AbstractDropdownButtonData menu)) {
                continue;
            }
            for (String prefixo : new String[] {"Vestir ", "Tirar "}) {
                CustomPoseGestureButtonData g = gesto(botoes, prefixo + menu.getName());
                if (g != null && g.id == ativo) {
                    LOG.info("Gesto de transicao sobrando ({}{}): parado", prefixo, menu.getName());
                    motor.clearGesture(def);
                    return;
                }
            }
        }
    }

    /**
     * The player's pick in a dropdown of the CPM menu, before CPM applies it. True when a transition takes it over:
     * the new option must not be applied now, or it shows for a moment before the animation starts.
     */
    public static boolean escolher(AbstractDropdownButtonData menu, String novo) {
        if (quebrado || idade < JANELA) {
            return false;
        }
        try {
            Player<?> eu = MinecraftClientAccess.get().getCurrentClientPlayer();
            ModelDefinition def = eu == null ? null : eu.getModelDefinition();
            if (def == null || def.getAnimations() == null || def.getAnimations().getParams() != visto
                    || !ModConfig.getCommonConfig().getString("selectedModel", "").equals(modelo)) {
                return false;
            }
            List<AbstractGestureButtonData> botoes = def.getAnimations().getNamedActions();
            String grupo = menu.getName();
            CustomPoseGestureButtonData vestir = gesto(botoes, "Vestir " + grupo);
            CustomPoseGestureButtonData tirar = gesto(botoes, "Tirar " + grupo);
            if (vestir == null || tirar == null) {
                return false;
            }
            if (atual != null && !atual.trocado) {
                if (atual.grupo.equals(grupo)) {
                    atual.alvo = novo;
                    return true;
                }
                trocar(botoes);
            }
            if (desligado(grupo, menu.get()) == desligado(grupo, novo)) {
                return false;
            }
            AnimationEngine motor = MinecraftClientAccess.get().getPlayerRenderManager().getAnimationEngine();
            CustomPoseGestureButtonData g = desligado(grupo, novo) ? tirar : vestir;
            if ((motor.getGestureValue(1) & 0xff) == g.id) {
                motor.clearGesture(def);
            }
            g.activate();
            iniciar(def, grupo, novo, g, System.nanoTime(), "seletor (antes de aplicar)");
            return true;
        } catch (RuntimeException | LinkageError e) {
            quebrado = true;
            atual = null;
            LOG.error("Guarda de gestos desligada: o CPM mudou", e);
            return false;
        }
    }

    private static void transicao(AnimationEngine motor,ModelDefinition def, List<AbstractGestureButtonData> botoes,
            boolean manual) {
        long agora = System.nanoTime();
        int gesto = motor.getGestureValue(1) & 0xff;
        boolean clique = manual && gesto != 0 && gesto != gestoAntes && (atual == null || gesto != atual.id);
        if (gesto != gestoAntes) {
            LOG.info("Gesto ativo: {} -> {} (menu do CPM {})", gestoAntes, gesto, manual ? "aberto" : "fechado");
        }
        for (AbstractGestureButtonData b : botoes) {
            if (!(b instanceof AbstractDropdownButtonData menu)) {
                continue;
            }
            CustomPoseGestureButtonData vestir = gesto(botoes, "Vestir " + menu.getName());
            CustomPoseGestureButtonData tirar = gesto(botoes, "Tirar " + menu.getName());
            if (vestir == null || tirar == null) {
                continue;
            }
            String agoraMostra = menu.get();
            if (atual == null && !desligado(menu.getName(), agoraMostra)) {
                ligada.put(menu.getName(), agoraMostra);
            }
            String antes = ultima.putIfAbsent(menu.getName(), agoraMostra);
            if (antes != null && !antes.equals(agoraMostra) && !manual) {
                LOG.info("Transicao {}: {} -> {} sem o menu do CPM aberto, aplicado sem animacao", menu.getName(),
                        antes, agoraMostra);
                ultima.put(menu.getName(), agoraMostra);
            } else if (antes != null && !antes.equals(agoraMostra)) {
                if (atual != null && !atual.trocado && atual.grupo.equals(menu.getName())) {
                    atual.alvo = agoraMostra;
                    menu.set(antes);
                } else if (desligado(menu.getName(), antes) != desligado(menu.getName(), agoraMostra)) {
                    CustomPoseGestureButtonData g = desligado(menu.getName(), agoraMostra) ? tirar : vestir;
                    menu.set(antes);
                    if ((motor.getGestureValue(1) & 0xff) == g.id) {
                        motor.clearGesture(def);
                    }
                    g.activate();
                    iniciar(def, menu.getName(), agoraMostra, g, agora, "seletor");
                } else {
                    ultima.put(menu.getName(), agoraMostra);
                }
            } else if (clique && (gesto == vestir.id || gesto == tirar.id)) {
                boolean veste = gesto == vestir.id;
                if (desligado(menu.getName(), agoraMostra) != veste) {
                    LOG.info("Transicao {}: botao de um estado ja mostrado ({}), gesto parado", menu.getName(),
                            agoraMostra);
                    motor.clearGesture(def);
                    if (atual != null && atual.grupo.equals(menu.getName())) {
                        atual = null;
                    }
                } else {
                    String alvo = opcao(menu, !veste, veste ? ligada.get(menu.getName()) : null);
                    if (alvo != null) {
                        if (atual != null && !atual.trocado && !atual.grupo.equals(menu.getName())) {
                            trocar(botoes);
                        }
                        iniciar(def, menu.getName(), alvo, veste ? vestir : tirar, agora, "botao");
                    }
                }
            }
        }
        if (atual != null) {
            if (!atual.trocado && agora >= atual.trocaEm) {
                trocar(botoes);
            }
            if (agora >= atual.fimEm) {
                terminar(motor, def, botoes);
            }
        }
        if (atual == null) {
            pararSobra(motor, def, botoes);
        }
        gestoAntes = motor.getGestureValue(1) & 0xff;
    }

    private static void iniciar(ModelDefinition def, String grupo, String alvo, CustomPoseGestureButtonData g,
            long agora, String origem) {
        long duracao = duracaoNanos(def, g);
        Transicao t = new Transicao();
        t.grupo = grupo;
        t.alvo = alvo;
        t.id = g.id;
        t.trocaEm = agora + duracao / 2;
        t.fimEm = agora + duracao;
        atual = t;
        mudouEm = agora;
        LOG.info("Transicao {} pelo {}: vai para {} em {} ms", grupo, origem, alvo, duracao / 2_000_000L);
    }

    /** The preferred option if it still exists in the wanted state, else the "off" one or the last "on" one. */
    private static String opcao(AbstractDropdownButtonData menu, boolean desligada, String preferida) {
        String achada = null;
        for (String o : menu.getActiveOptions()) {
            if (desligado(menu.getName(), o) != desligada) {
                continue;
            }
            if (o.equals(preferida) || desligada && o.equalsIgnoreCase("Sem " + menu.getName())) {
                return o;
            }
            if (!desligada || achada == null) {
                achada = o;
            }
        }
        return achada;
    }

    private static void trocar(List<AbstractGestureButtonData> botoes) {
        AbstractDropdownButtonData menu = menu(botoes, atual.grupo);
        if (menu != null) {
            menu.set(atual.alvo);
            ultima.put(atual.grupo, atual.alvo);
            LOG.info("Transicao {}: aplicado {} (menu mostra {})", atual.grupo, atual.alvo, menu.get());
        }
        atual.trocado = true;
        mudouEm = System.nanoTime();
    }

    /** Applies the chosen option if still missing and stops the gesture, so a later resend does not replay it. */
    private static void terminar(AnimationEngine motor, ModelDefinition def, List<AbstractGestureButtonData> botoes) {
        if (!atual.trocado) {
            trocar(botoes);
        }
        if ((motor.getGestureValue(1) & 0xff) == atual.id) {
            motor.clearGesture(def);
        }
        atual = null;
        mudouEm = System.nanoTime();
    }

    /** Blank, or the option "Sem g" of the dropdown g. Other options starting with "Sem" count as on. */
    static boolean desligado(String grupo, String opcao) {
        return opcao == null || opcao.isBlank() || opcao.equalsIgnoreCase("Sem " + grupo);
    }

    /**
     * Length of the gesture's own animations. The button's gestureTimeout is not it: CPM may send there the length of
     * the longest animation of the model.
     */
    private static long duracaoNanos(ModelDefinition def, CustomPoseGestureButtonData gesto) {
        int ms = 0;
        try {
            for (AnimationTrigger t : def.getAnimations().getAnimations()) {
                if (!t.getClass().getSimpleName().equals("GestureTrigger")) {
                    continue;
                }
                Field valor = t.getClass().getDeclaredField("value");
                valor.setAccessible(true);
                if (valor.getInt(t) != gesto.id) {
                    continue;
                }
                for (IAnimation a : t.animations) {
                    ms = Math.max(ms, a.getDuration(AnimationEngine.AnimationMode.PLAYER));
                }
            }
        } catch (ReflectiveOperationException e) {
            LOG.warn("Duracao do gesto indisponivel nesta versao do CPM", e);
        }
        return (ms > 0 ? ms : 3600) * 1_000_000L;
    }

    private static AbstractDropdownButtonData menu(List<AbstractGestureButtonData> botoes, String nome) {
        for (AbstractGestureButtonData b : botoes) {
            if (b instanceof AbstractDropdownButtonData m && Objects.equals(m.getName(), nome)) {
                return m;
            }
        }
        return null;
    }

    private static CustomPoseGestureButtonData gesto(List<AbstractGestureButtonData> botoes, String nome) {
        for (AbstractGestureButtonData b : botoes) {
            if (b instanceof CustomPoseGestureButtonData g && !g.isPose() && nome.equalsIgnoreCase(g.getName())) {
                return g;
            }
        }
        return null;
    }
}
