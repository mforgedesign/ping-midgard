package pingmidgard;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Imagens de ping (png pelo sha256): cache em disco + textura carregada na GPU. */
final class Imagens {
    /** Textura pronta: local e proporcao (largura / altura). */
    record Pronta(ResourceLocation loc, float proporcao) {}

    private static final Map<String, Pronta> PRONTAS = new ConcurrentHashMap<>();
    /** hash -> instante em que pode tentar de novo (carregando ou falhou). */
    private static final Map<String, Long> ESPERA = new ConcurrentHashMap<>();
    private static final ExecutorService BAIXAR = Executors.newFixedThreadPool(2, r -> {
        Thread t = new Thread(r, "PingMidgard-Imagens");
        t.setDaemon(true);
        return t;
    });

    private Imagens() {}

    static boolean hashValido(String h) {
        return h != null && h.matches("[0-9a-f]{64}");
    }

    private static Path arquivo(String hash) {
        return Perfil.pasta().resolve("cache").resolve(hash + ".png");
    }

    /** Textura da imagem, ou null enquanto nao esta pronta (ja dispara o carregamento). Thread do jogo. */
    static Pronta textura(String hash) {
        if (!hashValido(hash)) return null;
        Pronta p = PRONTAS.get(hash);
        if (p != null) return p;
        long agora = System.currentTimeMillis();
        Long ate = ESPERA.get(hash);
        if (ate != null && agora < ate) return null;
        ESPERA.put(hash, agora + 60_000);
        BAIXAR.execute(() -> carregar(hash));
        return null;
    }

    /** Guarda no cache um png que acabou de ser enviado (evita baixar de volta). */
    static void guardar(String hash, byte[] png) {
        try {
            Path f = arquivo(hash);
            Files.createDirectories(f.getParent());
            Files.write(f, png);
        } catch (Exception e) {
            PingMod.LOG.warn("[ping] cache de imagem: {}", e.toString());
        }
    }

    private static void carregar(String hash) {
        try {
            byte[] png = null;
            Path f = arquivo(hash);
            if (Files.exists(f)) {
                byte[] b = Files.readAllBytes(f);
                if (Perfil.ehPng(b) && hash.equals(Perfil.sha256(b))) png = b;
            }
            if (png == null) {
                png = Perfil.baixar(hash);
                guardar(hash, png);
            }
            byte[] pronto = png;
            Minecraft.getInstance().execute(() -> subir(hash, pronto));
        } catch (Exception e) {
            PingMod.LOG.warn("[ping] imagem {} indisponivel: {}", hash.substring(0, 8), e.toString());
        }
    }

    private static void subir(String hash, byte[] png) {
        try {
            NativeImage img = NativeImage.read(png);
            float prop = img.getWidth() / (float) img.getHeight();
            DynamicTexture tex = new DynamicTexture(img);
            tex.setFilter(true, false);
            ResourceLocation loc = ResourceLocation.fromNamespaceAndPath("pingmidgard", "ping/" + hash);
            Minecraft.getInstance().getTextureManager().register(loc, tex);
            PRONTAS.put(hash, new Pronta(loc, prop));
            ESPERA.remove(hash);
        } catch (Exception e) {
            PingMod.LOG.warn("[ping] imagem {} invalida: {}", hash.substring(0, 8), e.toString());
        }
    }
}
