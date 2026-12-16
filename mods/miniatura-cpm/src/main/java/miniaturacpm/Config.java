package miniaturacpm;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.util.Mth;

/** Client configuration persisted in config/miniaturacpm.properties. */
public final class Config {
    public static final int MIN_SCALE = 14;
    public static final int MAX_SCALE = 56;
    public static final int MIN_WIDTH = 44;
    public static final int MAX_WIDTH = 160;
    public static final int MIN_HEIGHT = 60;
    public static final int MAX_HEIGHT = 200;
    public static final int MIN_MARGIN = 0;
    public static final int MAX_MARGIN = 350;
    public static final int MIN_YAW = -60;
    public static final int MAX_YAW = 60;

    public static boolean enabled = true;
    public static int scale = 28;
    public static int width = 72;
    public static int height = 94;
    public static int marginX = 8;
    public static int marginY = 8;
    public static int yawOffset = 22;
    public static boolean followHead = false;
    public static int bgOpacity = 0;
    public static boolean showBorder = false;
    public static boolean showInChat = true;
    public static boolean showStatusDot = false;

    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("miniaturacpm.properties");

    private Config() {}

    public static void resetDefaults() {
        enabled = true;
        scale = 28;
        width = 72;
        height = 94;
        marginX = 8;
        marginY = 8;
        yawOffset = 22;
        followHead = false;
        bgOpacity = 0;
        showBorder = false;
        showInChat = true;
        showStatusDot = false;
        save();
    }

    public static void load() {
        if (!Files.isRegularFile(FILE)) {
            return;
        }
        Properties p = new Properties();
        try (Reader r = Files.newBufferedReader(FILE)) {
            p.load(r);
        } catch (IOException e) {
            MiniaturaCpmClient.LOG.warn("Could not read {}: {}", FILE, e.toString());
            return;
        }
        enabled = parseBool(p.getProperty("enabled"), true);
        scale = Mth.clamp(parseInt(p.getProperty("scale"), 28), MIN_SCALE, MAX_SCALE);
        width = Mth.clamp(parseInt(p.getProperty("width"), 72), MIN_WIDTH, MAX_WIDTH);
        height = Mth.clamp(parseInt(p.getProperty("height"), 94), MIN_HEIGHT, MAX_HEIGHT);
        marginX = Mth.clamp(parseInt(p.getProperty("marginX"), 8), MIN_MARGIN, MAX_MARGIN);
        marginY = Mth.clamp(parseInt(p.getProperty("marginY"), 8), MIN_MARGIN, MAX_MARGIN);
        yawOffset = Mth.clamp(parseInt(p.getProperty("yawOffset"), 22), MIN_YAW, MAX_YAW);
        followHead = parseBool(p.getProperty("followHead"), false);
        bgOpacity = Mth.clamp(parseInt(p.getProperty("bgOpacity"), 0), 0, 100);
        showBorder = parseBool(p.getProperty("showBorder"), false);
        showInChat = parseBool(p.getProperty("showInChat"), true);
        showStatusDot = parseBool(p.getProperty("showStatusDot"), false);
    }

    public static void save() {
        Properties p = new Properties();
        p.setProperty("enabled", Boolean.toString(enabled));
        p.setProperty("scale", Integer.toString(scale));
        p.setProperty("width", Integer.toString(width));
        p.setProperty("height", Integer.toString(height));
        p.setProperty("marginX", Integer.toString(marginX));
        p.setProperty("marginY", Integer.toString(marginY));
        p.setProperty("yawOffset", Integer.toString(yawOffset));
        p.setProperty("followHead", Boolean.toString(followHead));
        p.setProperty("bgOpacity", Integer.toString(bgOpacity));
        p.setProperty("showBorder", Boolean.toString(showBorder));
        p.setProperty("showInChat", Boolean.toString(showInChat));
        p.setProperty("showStatusDot", Boolean.toString(showStatusDot));
        try {
            Files.createDirectories(FILE.getParent());
            try (Writer w = Files.newBufferedWriter(FILE)) {
                p.store(w, "Miniatura CPM");
            }
        } catch (IOException e) {
            MiniaturaCpmClient.LOG.warn("Could not write {}: {}", FILE, e.toString());
        }
    }

    private static int parseInt(String raw, int fallback) {
        if (raw == null) return fallback;
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static boolean parseBool(String raw, boolean fallback) {
        if (raw == null) return fallback;
        return Boolean.parseBoolean(raw.trim());
    }
}
