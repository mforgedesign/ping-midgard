package cpmhotkeys;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.TreeMap;

import com.mojang.blaze3d.platform.InputConstants;
import com.tom.cpm.shared.MinecraftClientAccess;
import com.tom.cpm.shared.config.ModConfig;
import com.tom.cpm.shared.config.Player;
import com.tom.cpm.shared.definition.ModelDefinition;
import com.tom.cpm.shared.parts.anim.menu.AbstractDropdownButtonData;
import com.tom.cpm.shared.parts.anim.menu.AbstractGestureButtonData;
import com.tom.cpm.shared.parts.anim.menu.BoolParameterToggleButtonData;
import com.tom.cpm.shared.parts.anim.menu.CustomPoseGestureButtonData;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Keys for any button of any model's CPM gesture menu (gestures, poses, layers and dropdown options; not sliders),
 * kept in config/cpmhotkeys-gestos.properties as "model|button|option" = key. A bind only acts while its model is the
 * selected one. These are not Controls entries: the buttons differ from model to model.
 */
public final class Gestos {
    /** Option of a dropdown bind that goes to the next option; "" is a real option (the blank one). */
    static final String PROXIMA = "*";
    private static final Logger LOG = LoggerFactory.getLogger("cpmhotkeys");
    private static final Path FILE = Lancador.config().resolve("cpmhotkeys-gestos.properties");
    private static final Map<String, String> binds = new TreeMap<>();
    private static final Set<String> apertadas = new HashSet<>();

    /** One bindable thing of the loaded model; opcao is null for buttons that are not dropdowns. */
    record Acao(String botao, String opcao) {
        String id(String modelo) {
            return modelo + "|" + botao + "|" + (opcao == null ? "" : "=" + opcao);
        }
    }

    private Gestos() {
    }

    static void load() {
        if (!Files.isRegularFile(FILE)) {
            return;
        }
        Properties p = new Properties();
        try (Reader r = Files.newBufferedReader(FILE)) {
            p.load(r);
        } catch (IOException e) {
            LOG.error("Could not read {}", FILE, e);
        }
        p.stringPropertyNames().forEach(k -> binds.put(k, p.getProperty(k)));
    }

    private static void save() {
        Properties p = new Properties();
        p.putAll(binds);
        try (Writer w = Files.newBufferedWriter(FILE)) {
            p.store(w, "CPM Hotkeys: gesture keys");
        } catch (IOException e) {
            LOG.error("Could not write {}", FILE, e);
        }
    }

    static String modelo() {
        return ModConfig.getCommonConfig().getString("selectedModel", "");
    }

    static InputConstants.Key tecla(String modelo, Acao a) {
        String nome = binds.get(a.id(modelo));
        if (nome != null) {
            try {
                return InputConstants.getKey(nome);
            } catch (IllegalArgumentException e) {
                LOG.warn("Unknown key {}", nome);
            }
        }
        return InputConstants.UNKNOWN;
    }

    static void definir(String modelo, Acao a, InputConstants.Key key) {
        String id = a.id(modelo);
        if (key.equals(InputConstants.UNKNOWN)) {
            binds.remove(id);
        } else {
            binds.put(id, key.getName());
            // recorded with the key still down: wait for it to be released
            apertadas.add(id);
        }
        save();
    }

    private static ModelDefinition definicao() {
        Player<?> eu = MinecraftClientAccess.get().getCurrentClientPlayer();
        ModelDefinition def = eu == null ? null : eu.getModelDefinition();
        return def == null || def.getAnimations() == null ? null : def;
    }

    /** Everything of the current model that can take a key. */
    static List<Acao> acoes() {
        List<Acao> lista = new ArrayList<>();
        try {
            ModelDefinition def = definicao();
            if (def == null) {
                return lista;
            }
            for (AbstractGestureButtonData b : def.getAnimations().getNamedActions()) {
                if (b.getName() == null || b.getName().isBlank()) {
                    continue;
                }
                if (b instanceof AbstractDropdownButtonData menu) {
                    lista.add(new Acao(b.getName(), PROXIMA));
                    for (String o : menu.getActiveOptions()) {
                        lista.add(new Acao(b.getName(), o));
                    }
                } else if (b instanceof CustomPoseGestureButtonData || b instanceof BoolParameterToggleButtonData) {
                    lista.add(new Acao(b.getName(), null));
                }
            }
        } catch (RuntimeException | LinkageError e) {
            LOG.error("Gesture list unavailable with this CPM version", e);
        }
        return lista;
    }

    // Resolve a private definition. Do not change selectedModel or global gesture parameters.
    static java.util.concurrent.CompletableFuture<List<Acao>> toggles(String model, Minecraft mc) {
        var access = MinecraftClientAccess.get();
        var loader = access.getDefinitionLoader();
        var player = access.getClientPlayer();
        return java.util.concurrent.CompletableFuture.supplyAsync(() -> {
            ModelDefinition def = null;
            try {
                var file = com.tom.cpm.shared.io.ModelFile.load(new java.io.File(CpmHotkeys.modelsDir(), model));
                file.registerLocalCache(loader);
                def = loader.loadModel(file.getDataBlock(), player);
                if (def == null || def.getResolveState() != ModelDefinition.ModelLoadingState.NEW)
                    throw new IOException("Invalid CPM definition");
                def.resolveAll();
                return def.getAnimations().getNamedActions().stream()
                        .filter(b -> b instanceof BoolParameterToggleButtonData toggle && toggle.canShow())
                        .map(AbstractGestureButtonData::getName)
                        .filter(n -> n != null && !n.isBlank()).distinct()
                        .sorted(String.CASE_INSENSITIVE_ORDER).map(n -> new Acao(n, null)).toList();
            } catch (IOException | RuntimeException | LinkageError e) {
                LOG.error("Cannot load toggles of {}", model, e);
                throw new java.util.concurrent.CompletionException(e);
            } finally {
                if (def != null) mc.execute(def::cleanup);
            }
        });
    }

    static void tick(Minecraft client) {
        if (binds.isEmpty() || client.player == null) {
            return;
        }
        String prefixo = modelo() + "|";
        long janela = client.getWindow().getWindow();
        for (Map.Entry<String, String> bind : binds.entrySet()) {
            String id = bind.getKey();
            if (!id.startsWith(prefixo)) {
                continue;
            }
            InputConstants.Key key;
            try {
                key = InputConstants.getKey(bind.getValue());
            } catch (IllegalArgumentException e) {
                continue;
            }
            boolean agora = key.getType() == InputConstants.Type.MOUSE
                    ? GLFW.glfwGetMouseButton(janela, key.getValue()) == GLFW.GLFW_PRESS
                    : key.getType() == InputConstants.Type.KEYSYM && InputConstants.isKeyDown(janela, key.getValue());
            if (!agora) {
                apertadas.remove(id);
            } else if (apertadas.add(id) && client.screen == null) {
                String resto = id.substring(prefixo.length());
                int barra = resto.lastIndexOf("|=");
                disparar(barra < 0 ? new Acao(resto.substring(0, resto.length() - 1), null)
                        : new Acao(resto.substring(0, barra), resto.substring(barra + 2)));
            }
        }
    }

    private static void disparar(Acao a) {
        try {
            ModelDefinition def = definicao();
            // not while the model is still loading: the buttons would be the previous model's
            if (def == null || !Guarda.carregado(def)) {
                return;
            }
            List<AbstractGestureButtonData> botoes = def.getAnimations().getNamedActions();
            for (AbstractGestureButtonData b : botoes) {
                if (!a.botao().equals(b.getName())) {
                    continue;
                }
                if (a.opcao() != null && b instanceof AbstractDropdownButtonData menu) {
                    escolher(menu, a.opcao());
                    return;
                }
                if (a.opcao() == null && b instanceof BoolParameterToggleButtonData camada) {
                    camada.toggle();
                    return;
                }
                if (a.opcao() == null && b instanceof CustomPoseGestureButtonData gesto) {
                    // "Vestir g"/"Tirar g" go through the transition, or the leftover guard would stop them
                    for (boolean veste : new boolean[] {true, false}) {
                        String prefixo = veste ? "Vestir " : "Tirar ";
                        if (!gesto.isPose() && a.botao().regionMatches(true, 0, prefixo, 0, prefixo.length())
                                && Guarda.tecla(veste, a.botao().substring(prefixo.length()))) {
                            return;
                        }
                    }
                    gesto.activate();
                    return;
                }
            }
        } catch (RuntimeException | LinkageError e) {
            LOG.error("Gesture key failed", e);
        }
    }

    private static void escolher(AbstractDropdownButtonData menu, String opcao) {
        List<String> opcoes = menu.getActiveOptions();
        String atual = Guarda.mostrando(menu);
        String alvo;
        if (opcao.equals(PROXIMA)) {
            if (opcoes.isEmpty()) {
                return;
            }
            alvo = opcoes.get((opcoes.indexOf(atual) + 1) % opcoes.size());
        } else if (!opcoes.contains(opcao)) {
            return;
        } else if (opcao.equals(atual)) {
            // pressing the key of the option already shown turns the dropdown back off
            alvo = opcoes.stream().filter(o -> Guarda.desligado(menu.getName(), o)).findFirst().orElse(opcao);
        } else {
            alvo = opcao;
        }
        if (!Guarda.escolher(menu, alvo)) {
            menu.set(alvo);
        }
    }
}
