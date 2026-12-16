package cpmhotkeys;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;


/** Settings kept in config/cpmhotkeys.properties. */
public final class Config {
    public static final int MIN_INTERVAL = 30;
    public static final int MAX_INTERVAL = 600;
    public static final int DEFAULT_INTERVAL = 600;
    /** Auto-Pisca button cycle: 10 min -> off (0) -> 30 s -> 1 min -> 2 min -> 5 min -> 10 min. */
    public static final int[] CYCLE = {600, 0, 30, 60, 120, 300};
    public static final int SLOTS = 10;

    /** Resend the current model to everyone every {@link #autoReloadSeconds}. */
    public static boolean autoReload = true;
    public static int autoReloadSeconds = DEFAULT_INTERVAL;
    /** Model of each hotkey slot (path relative to player_models), "" when the slot is empty. */
    public static final String[] slots = new String[SLOTS];
    public static final int MIN_RADIUS = 5;
    public static final int MAX_RADIUS = 128;
    public static final int DEFAULT_RADIUS = 30;

    /** Resend the model when a player comes within {@link #detectRadius} blocks (see CpmHotkeys.detectTick). */
    public static boolean detectReload;
    public static int detectRadius = DEFAULT_RADIUS;
    /** Open the hotkeys panel (HotkeysScreen) when joining a server. */
    public static boolean showShortcuts = true;
    /** True once the 1.x "Modelo X" keys were moved into the slots. */
    public static boolean migrated;

    private static final Path FILE = cpmhotkeys.Lancador.config().resolve("cpmhotkeys.properties");

    static {
        java.util.Arrays.fill(slots, "");
    }

    private Config() {
    }

    public static void load() {
        if (!Files.isRegularFile(FILE)) {
            return;
        }
        Properties p = new Properties();
        try (Reader r = Files.newBufferedReader(FILE)) {
            p.load(r);
        } catch (IOException e) {
            System.err.println("[CPM Hotkeys] Could not read " + FILE + ": " + e);
            return;
        }
        autoReload = Boolean.parseBoolean(p.getProperty("autoReload", "false"));
        try {
            autoReloadSeconds = clamp(Integer.parseInt(p.getProperty("autoReloadSeconds", "").trim()));
        } catch (NumberFormatException e) {
            autoReloadSeconds = DEFAULT_INTERVAL;
        }
        detectReload = Boolean.parseBoolean(p.getProperty("detectReload", "false"));
        try {
            detectRadius = clampRadius(Integer.parseInt(p.getProperty("detectRadius", "").trim()));
        } catch (NumberFormatException e) {
            detectRadius = DEFAULT_RADIUS;
        }
        showShortcuts = Boolean.parseBoolean(p.getProperty("showShortcuts", "true"));
        for (int i = 0; i < SLOTS; i++) {
            slots[i] = p.getProperty("slot" + (i + 1), "").trim();
        }
        migrated = Boolean.parseBoolean(p.getProperty("migrated", "false"));
        if (!Boolean.parseBoolean(p.getProperty("autoPisca", "false"))) {
            // 2.8: Auto-Pisca now starts on, every 10 min
            autoReload = true;
            autoReloadSeconds = DEFAULT_INTERVAL;
        }
    }

    /** Current Auto-Pisca step: 0 when off, else the interval in seconds. */
    public static int cycleValue() {
        return autoReload ? autoReloadSeconds : 0;
    }

    /** Moves Auto-Pisca to the next step of {@link #CYCLE}. */
    public static void cycleNext() {
        int now = cycleValue(), next = CYCLE[0];
        for (int i = 0; i < CYCLE.length; i++) {
            if (CYCLE[i] == now) {
                next = CYCLE[(i + 1) % CYCLE.length];
                break;
            }
        }
        autoReload = next != 0;
        if (next != 0) autoReloadSeconds = next;
        save();
    }

    public static void save() {
        Properties p = new Properties();
        p.setProperty("autoReload", Boolean.toString(autoReload));
        p.setProperty("autoReloadSeconds", Integer.toString(autoReloadSeconds));
        p.setProperty("detectReload", Boolean.toString(detectReload));
        p.setProperty("detectRadius", Integer.toString(detectRadius));
        p.setProperty("showShortcuts", Boolean.toString(showShortcuts));
        for (int i = 0; i < SLOTS; i++) {
            p.setProperty("slot" + (i + 1), slots[i]);
        }
        p.setProperty("migrated", Boolean.toString(migrated));
        p.setProperty("autoPisca", "true");
        try (Writer w = Files.newBufferedWriter(FILE)) {
            p.store(w, "CPM Hotkeys (autoReloadSeconds: " + MIN_INTERVAL + " to " + MAX_INTERVAL + ")");
        } catch (IOException e) {
            System.err.println("[CPM Hotkeys] Could not write " + FILE + ": " + e);
        }
    }

    public static int clamp(int seconds) {
        return Math.max(MIN_INTERVAL, Math.min(MAX_INTERVAL, seconds));
    }

    public static int clampRadius(int blocks) {
        return Math.max(MIN_RADIUS, Math.min(MAX_RADIUS, blocks));
    }

    /** 45 -> "45 s", 90 -> "1 min 30 s", 120 -> "2 min" */
    public static String formatInterval(int seconds) {
        int min = seconds / 60, sec = seconds % 60;
        if (min == 0) return sec + " s";
        return sec == 0 ? min + " min" : min + " min " + sec + " s";
    }
}
