package cpmhotkeys;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import com.mojang.blaze3d.platform.InputConstants;
import com.tom.cpm.shared.MinecraftClientAccess;
import com.tom.cpm.shared.config.ModConfig;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Hotkeys for Customizable Player Models: 10 model slots set up in {@link HotkeysScreen}, cycling through the models
 * in player_models and resending the current model to everyone.
 */
public class CpmHotkeys {
    public static final String CATEGORY = "key.cpmhotkeys.category";
    /** Our bindings; KeyBindingMixin keeps them from taking a key away from another binding. */
    public static final List<KeyMapping> BINDINGS = new ArrayList<>();
    private static final String OLD_KEY_PREFIX = "key_Modelo ";

    private static Hotkey next, previous, reload, toggleAuto, panel, vestir, tirar;
    private static final Hotkey[] SLOT_KEYS = new Hotkey[Config.SLOTS];
    /** System.nanoTime() of the last time the model was sent; 0 restarts the auto-reload countdown. */
    private static long lastSend;
    /** Keys of the 1.x "Modelo X" bindings for each slot, applied on the first tick (options load after init). */
    private static String[] pendingKeys;

    private static final Logger LOG = LoggerFactory.getLogger("cpmhotkeys");
    /** At most one resend by detection in this time, however many players arrive. */
    private static final long DETECT_COOLDOWN = TimeUnit.SECONDS.toNanos(10);
    /**
     * A player who caused a resend doesn't cause another for this long, even after leaving the radius and coming back.
     * Logging off the server clears the mark.
     */
    private static final long DETECT_MARK = TimeUnit.MINUTES.toNanos(30);
    /** Players within the radius at the last check. */
    private static final Set<UUID> inside = new HashSet<>();
    /** Players who came within the radius and still wait for the cooldown. */
    private static final Set<UUID> arrived = new LinkedHashSet<>();
    /** System.nanoTime() of the resend each player caused. */
    private static final Map<UUID, Long> marked = new HashMap<>();
    private static long lastDetect;
    /** Set on joining a world; the shortcuts screen opens on the first tick with no other screen. */
    private static boolean shortcutsPending;
    /** Ticks in a row with no screen open; other mods (Ping 40, Armor Glass 60) wait longer, so panels never stack. */
    private static int freeTicks;
    private static final int LOGIN_WAIT = 20;

    /** Shared start, called by the Fabric and NeoForge entrypoints. */
    public static void iniciar() {
        next = new Hotkey("key.cpmhotkeys.next");
        previous = new Hotkey("key.cpmhotkeys.previous");
        reload = new Hotkey("key.cpmhotkeys.reload");
        toggleAuto = new Hotkey("key.cpmhotkeys.toggle_auto");
        panel = new Hotkey("key.cpmhotkeys.panel");
        vestir = new Hotkey("key.cpmhotkeys.vestir");
        tirar = new Hotkey("key.cpmhotkeys.tirar");
        for (int i = 0; i < Config.SLOTS; i++) {
            SLOT_KEYS[i] = new Hotkey("key.cpmhotkeys.slot" + (i + 1));
        }
        Config.load();
        Gestos.load();
        if (!Config.migrated) {
            readOldKeys();
        }
        Plataforma.fimTick(CpmHotkeys::tick);
        Plataforma.aoEntrar(() -> {
            shortcutsPending = Config.showShortcuts;
            freeTicks = 0;
        });
        // Leaving the server unloads this player's model for everyone there, so marks from that visit no longer hold.
        Plataforma.aoSair(() -> {
            marked.clear();
            inside.clear();
            arrived.clear();
            lastDetect = 0;
        });
    }

    public static KeyMapping slotBinding(int slot) {
        return SLOT_KEYS[slot].binding;
    }

    /** Panel, next, previous, reload, Auto-Pisca, put on and take off keys, in the order HotkeysScreen shows them. */
    public static KeyMapping[] extraBindings() {
        return new KeyMapping[]{panel.binding, next.binding, previous.binding, reload.binding, toggleAuto.binding,
                vestir.binding, tirar.binding};
    }

    /**
     * 1.x made one "Modelo X" binding per model, saved in options.txt as {@code key_Modelo X:<key>}. Vanilla drops
     * those lines the next time it saves, so read the bound ones now and give them to the slots in 1.x's order.
     */
    private static void readOldKeys() {
        Path options = cpmhotkeys.Lancador.jogo().resolve("options.txt");
        List<String[]> old = new ArrayList<>();
        if (Files.isRegularFile(options)) {
            try {
                for (String line : Files.readAllLines(options)) {
                    int colon = line.lastIndexOf(':');
                    if (!line.startsWith(OLD_KEY_PREFIX) || colon < OLD_KEY_PREFIX.length()) {
                        continue;
                    }
                    String key = line.substring(colon + 1).trim();
                    if (!key.equals(InputConstants.UNKNOWN.getName())) {
                        old.add(new String[] {line.substring(OLD_KEY_PREFIX.length(), colon), key});
                    }
                }
            } catch (IOException e) {
                System.err.println("[CPM Hotkeys] Could not read " + options + ": " + e);
            }
        }
        old.sort(Comparator.comparing(o -> o[0], String.CASE_INSENSITIVE_ORDER));
        pendingKeys = new String[Config.SLOTS];
        for (int i = 0; i < old.size() && i < Config.SLOTS; i++) {
            Config.slots[i] = old.get(i)[0] + ".cpmmodel";
            pendingKeys[i] = old.get(i)[1];
        }
    }

    private static void migrate(Minecraft client) {
        for (int i = 0; i < Config.SLOTS; i++) {
            if (pendingKeys[i] != null) {
                SLOT_KEYS[i].binding.setKey(InputConstants.getKey(pendingKeys[i]));
            }
        }
        pendingKeys = null;
        KeyMapping.resetMapping();
        client.options.save();
        Config.migrated = true;
        Config.save();
    }

    private static void tick(Minecraft client) {
        if (pendingKeys != null && client.options != null) {
            migrate(client);
        }
        // keys are read straight from GLFW so a hotkey can share a key with another binding (e.g. sneak)
        boolean inGame = client.player != null && client.screen == null;
        if (next.pressed(client) && inGame) cycle(client, 1);
        if (previous.pressed(client) && inGame) cycle(client, -1);
        if (reload.pressed(client) && inGame) reload(client);
        if (toggleAuto.pressed(client) && inGame) toggleAutoReload(client);
        if (panel.pressed(client) && inGame) client.setScreen(new HotkeysScreen(null));
        for (int i = 0; i < Config.SLOTS; i++) {
            if (SLOT_KEYS[i].pressed(client) && inGame) selectSlot(client, i);
        }
        boolean veste = vestir.pressed(client) && inGame;
        boolean tira = tirar.pressed(client) && inGame;
        if ((veste || tira) && !Guarda.tecla(veste)) {
            message(client, Component.translatable("message.cpmhotkeys.no_transition"));
        }
        Guarda.tick(client);
        Gestos.tick(client);
        autoReloadTick(client);
        detectTick(client);
        if (shortcutsPending && client.player != null) {
            freeTicks = client.screen == null && client.getOverlay() == null ? freeTicks + 1 : 0;
            if (freeTicks >= LOGIN_WAIT) {
                shortcutsPending = false;
                client.setScreen(new HotkeysScreen(null));
            }
        }
    }

    /**
     * Resends the model when another player comes within Config.detectRadius blocks. The client only knows the
     * players the server sends it, so a radius beyond the server's tracking range works as that range. Players
     * missing from the tab list (NPCs) don't count.
     */
    private static void detectTick(Minecraft client) {
        if (!Config.detectReload || client.level == null || client.player == null || client.getConnection() == null) {
            inside.clear();
            arrived.clear();
            return;
        }
        if (client.level.getGameTime() % 5 != 0) {
            return;
        }
        long now = System.nanoTime();
        // A player who logged off dropped the models they had loaded and need a resend when they come back.
        marked.entrySet().removeIf(e -> now - e.getValue() >= DETECT_MARK
                || client.getConnection().getPlayerInfo(e.getKey()) == null);
        double r2 = (double) Config.detectRadius * Config.detectRadius;
        Set<UUID> near = new HashSet<>();
        for (AbstractClientPlayer p : client.level.players()) {
            if (p != client.player && client.getConnection().getPlayerInfo(p.getUUID()) != null
                    && p.distanceToSqr(client.player) <= r2) {
                near.add(p.getUUID());
            }
        }
        for (UUID u : near) {
            if (!inside.contains(u) && !marked.containsKey(u)) {
                arrived.add(u);
            }
        }
        arrived.retainAll(near);
        inside.clear();
        inside.addAll(near);
        if (!arrived.isEmpty() && !Guarda.ocupado() && (lastDetect == 0 || now - lastDetect >= DETECT_COOLDOWN) && serverHasCpm()) {
            MinecraftClientAccess.get().sendSkinUpdate();
            lastSend = now;
            lastDetect = now;
            for (UUID u : arrived) {
                marked.put(u, now);
                AbstractClientPlayer p = (AbstractClientPlayer) client.level.getPlayerByUUID(u);
                LOG.info("Modelo reenviado: {} chegou a {} blocos", p == null ? u : p.getName().getString(),
                        p == null ? "?" : String.format("%.1f", p.distanceTo(client.player)));
            }
            arrived.clear();
        }
    }

    /**
     * Resends the model every Config.autoReloadSeconds while connected; the countdown starts on joining and again after
     * every change the player makes to the model.
     */
    private static void autoReloadTick(Minecraft client) {
        if (!Config.autoReload || client.player == null) {
            lastSend = 0;
            return;
        }
        long now = System.nanoTime();
        if (lastSend == 0) {
            lastSend = now;
            return;
        }
        long mudou = Guarda.mudouEm();
        long desde = mudou != 0 && mudou - lastSend > 0 ? mudou : lastSend;
        if (now - desde >= Config.autoReloadSeconds * 1_000_000_000L && !Guarda.ocupado()) {
            lastSend = now;
            if (serverHasCpm()) {
                MinecraftClientAccess.get().sendSkinUpdate();
                LOG.info("Auto-Pisca: modelo reenviado ({} s sem mudancas)", (now - desde) / 1_000_000_000L);
            }
        }
    }

    /** Restarts the auto-reload countdown, e.g. after its settings changed. */
    public static void resetAutoReload() {
        lastSend = 0;
    }

    private static void toggleAutoReload(Minecraft client) {
        Config.autoReload = !Config.autoReload;
        Config.save();
        resetAutoReload();
        message(client, Config.autoReload
                ? Component.translatable("message.cpmhotkeys.auto_on", Config.formatInterval(Config.autoReloadSeconds))
                : Component.translatable("message.cpmhotkeys.auto_off"));
    }

    private static boolean serverHasCpm() {
        return MinecraftClientAccess.get().getServerSideStatus() == MinecraftClientAccess.ServerStatus.INSTALLED;
    }

    /** Resends the selected model so every player tracking us gets it again (what re-applying it in the GUI does). */
    public static void reload(Minecraft client) {
        if (!serverHasCpm()) {
            message(client, Component.translatable("message.cpmhotkeys.no_server"));
            return;
        }
        Guarda.encerrar();
        MinecraftClientAccess.get().sendSkinUpdate();
        lastSend = System.nanoTime();
    }

    /** Selects the next (dir = 1) or previous (dir = -1) model, like picking it in CPM's models screen. */
    public static void cycle(Minecraft client, int dir) {
        List<String> models = listModels();
        if (models.isEmpty()) {
            message(client, Component.translatable("message.cpmhotkeys.no_models"));
            return;
        }
        int i = models.indexOf(ModConfig.getCommonConfig().getString("selectedModel", null));
        i = i < 0 ? (dir > 0 ? 0 : models.size() - 1) : Math.floorMod(i + dir, models.size());
        String model = models.get(i);
        apply(model);
        message(client, Component.translatable("message.cpmhotkeys.model_index", displayName(model), i + 1, models.size()));
    }

    private static void selectSlot(Minecraft client, int slot) {
        if (Config.slots[slot].isEmpty()) {
            message(client, Component.translatable("message.cpmhotkeys.empty_slot", slot + 1));
        } else {
            select(client, Config.slots[slot]);
        }
    }

    /** Selects {@code model} (path relative to player_models), like picking it in CPM's models screen. */
    public static void select(Minecraft client, String model) {
        if (!modelExists(model)) {
            message(client, Component.translatable("message.cpmhotkeys.missing", displayName(model)));
            return;
        }
        apply(model);
        message(client, Component.translatable("message.cpmhotkeys.model", displayName(model)));
    }

    private static void apply(String model) {
        Guarda.encerrar();
        ModConfig.getCommonConfig().setString("selectedModel", model);
        ModConfig.getCommonConfig().save();
        if (serverHasCpm()) {
            MinecraftClientAccess.get().sendSkinUpdate();
            lastSend = System.nanoTime();
        }
    }

    static File modelsDir() {
        return new File(cpmhotkeys.Lancador.jogo().toFile(), "player_models");
    }

    public static boolean modelExists(String model) {
        return new File(modelsDir(), model).isFile();
    }

    /** "folder/Name.cpmmodel" -> "folder/Name" */
    public static String displayName(String model) {
        return model.endsWith(".cpmmodel") ? model.substring(0, model.length() - ".cpmmodel".length()) : model;
    }

    /** Models in player_models as paths relative to it, sorted by name. */
    public static List<String> listModels() {
        List<String> models = new ArrayList<>();
        collect(modelsDir(), "", models);
        models.sort(String.CASE_INSENSITIVE_ORDER);
        return models;
    }

    /** Same filter as CPM's model list: *.cpmmodel files, skipping .temp.cpmmodel and the autosaves folder. */
    private static void collect(File dir, String prefix, List<String> out) {
        File[] files = dir.listFiles();
        if (files == null) {
            return;
        }
        for (File f : files) {
            String name = f.getName();
            if (name.equals(".temp.cpmmodel") || name.equals("autosaves")) {
                continue;
            }
            if (f.isDirectory()) {
                collect(f, prefix + name + "/", out);
            } else if (name.endsWith(".cpmmodel")) {
                out.add(prefix + name);
            }
        }
    }

    private static void message(Minecraft client, Component text) {
        client.gui.setOverlayMessage(text, false);
    }

    /** A rebindable key that fires once per press: holding it does nothing more until it is released. */
    public static final class Hotkey {
        private final KeyMapping binding;
        private boolean down;

        public Hotkey(String id) {
            binding = new KeyMapping(id, InputConstants.UNKNOWN.getValue(), CATEGORY);
            Plataforma.registrarTecla(binding);
            BINDINGS.add(binding);
        }

        public KeyMapping binding() {
            return binding;
        }

        public boolean pressed(Minecraft client) {
            boolean now = isDown(client);
            boolean fired = now && !down;
            down = now;
            return fired;
        }

        public boolean isDown(Minecraft client) {
            InputConstants.Key key = cpmhotkeys.Plataforma.tecla(binding);
            int code = key.getValue();
            if (code == InputConstants.UNKNOWN.getValue()) {
                return false;
            }
            long window = client.getWindow().getWindow();
            if (key.getType() == InputConstants.Type.KEYSYM) {
                return InputConstants.isKeyDown(window, code);
            }
            if (key.getType() == InputConstants.Type.MOUSE) {
                return GLFW.glfwGetMouseButton(window, code) == GLFW.GLFW_PRESS;
            }
            return false;
        }
    }
}
