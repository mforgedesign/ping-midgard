package efeitosmidgard;

import cpmhotkeys.autoridade.*;

import java.util.SplittableRandom;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.ARGB;

/**
 * Pixel-art overlay while the effect holds this player: a breathing aura on the screen edges, bubbles rising
 * along the sides and sparkles in the aura, plus Minecraft's cave sounds now and then. Textures come from
 * tools/gerar_aura.py.
 */
final class Aura {
    private static final ResourceLocation AURA = textura("aura");
    private static final ResourceLocation BOLHAS = textura("bolhas");
    private static final ResourceLocation BRILHOS = textura("brilhos");
    private static final int AURA_W = 160, AURA_H = 90, AURA_QUADROS = 4;
    private static final int N_BOLHAS = 14, N_BRILHOS = 10;
    /** Sparkle frames per cycle: dot, plus, star, plus, cross, dot. */
    private static final int[] BRILHO_SEQ = {0, 1, 2, 1, 3, 0};
    /** A cave sound on the start of the effect, then one every 10 to 22 s. */
    private static final int SOM_MIN = 20 * 10, SOM_VAR = 20 * 12;
    private static int proximoSom;

    /** 0..1, eased toward 1 while the effect holds and back to 0 after, so the overlay fades in and out. */
    private static float nivel;
    private static long ultimo;
    /** Time base for the animation; epoch seconds as a float are too coarse to animate. */
    private static final long ORIGEM = System.currentTimeMillis();

    private Aura() {}

    private static ResourceLocation textura(String nome) {
        return ResourceLocation.fromNamespaceAndPath("efeitosmidgard", "textures/gui/efeito/" + nome + ".png");
    }

    static void tick(Minecraft mc) {
        if (!Efeito.mostraAura() || mc.player == null) {
            proximoSom = 0;
            return;
        }
        if (--proximoSom > 0) {
            return;
        }
        mc.getSoundManager().play(SimpleSoundInstance.forAmbientAddition(SoundEvents.AMBIENT_CAVE.value()));
        proximoSom = SOM_MIN + mc.player.getRandom().nextInt(SOM_VAR);
    }

    static void render(GuiGraphics g) {
        long t = System.currentTimeMillis();
        float dt = ultimo == 0 ? 0 : Math.min(t - ultimo, 100);
        ultimo = t;
        nivel += ((Efeito.mostraAura() ? 1 : 0) - nivel) * Math.min(1, dt / 350f);
        if (nivel < 0.01f) {
            nivel = 0;
            return;
        }
        int w = g.guiWidth(), h = g.guiHeight();
        float s = (t - ORIGEM) / 1000f;

        float pulso = 0.82f + 0.18f * (float) Math.sin(s * 2.1);
        int quadro = (int) (t / 220 % AURA_QUADROS);
        g.blit(RenderType::guiTextured, AURA, 0, 0, 0, quadro * AURA_H, w, h, AURA_W, AURA_H,
                AURA_W, AURA_H * AURA_QUADROS, ARGB.white(nivel * pulso));

        for (int i = 0; i < N_BOLHAS; i++) {
            bolha(g, i, s, w, h);
        }
        for (int i = 0; i < N_BRILHOS; i++) {
            brilho(g, i, s, w, h);
        }
    }

    /** Each bubble loops on its own period; every loop picks a new side, column, size and pop height. */
    private static void bolha(GuiGraphics g, int i, float s, int w, int h) {
        float periodo = 5.5f + (i * 0.37f % 1) * 4f;
        float pos = s / periodo + i * 0.618f;
        long volta = (long) Math.floor(pos);
        float frac = pos - volta;
        SplittableRandom r = new SplittableRandom(i * 0x9E3779B97F4A7C15L ^ volta * 0xC2B2AE3D27D4EB4FL);
        // the sides only, so the middle of the screen stays clear
        float coluna = r.nextBoolean() ? 0.03f + r.nextFloat() * 0.24f : 0.73f + r.nextFloat() * 0.24f;
        int tamanho = r.nextInt(10) < 4 ? 0 : r.nextInt(10) < 6 ? 1 : r.nextInt(10) < 7 ? 2 : 3;
        float estoura = h * (0.12f + r.nextFloat() * 0.35f);

        float subida = Math.min(frac / 0.94f, 1);
        float y = h + 8 - subida * (h + 8 - estoura);
        float x = coluna * w + (float) Math.sin(s * 2.3f + i * 1.7f) * 3;
        int u = tamanho * 16;
        if (frac > 0.94f) {
            u = frac > 0.97f ? 80 : 64;
        }
        g.blit(RenderType::guiTextured, BOLHAS, Math.round(x) - 8, Math.round(y) - 8, u, 0, 16, 16, 16, 16, 96, 16,
                ARGB.white(nivel * 0.9f));
    }

    /** Sparkles twinkle once per loop somewhere inside the aura band, then move. */
    private static void brilho(GuiGraphics g, int i, float s, int w, int h) {
        float periodo = 1.6f + (i * 0.53f % 1);
        float pos = s / periodo + i * 0.41f;
        long volta = (long) Math.floor(pos);
        float frac = pos - volta;
        SplittableRandom r = new SplittableRandom(i * 0xD6E8FEB86659FD93L ^ volta * 0x9E3779B97F4A7C15L);
        int faixa = 4 + r.nextInt(14);
        int x, y;
        switch (r.nextInt(4)) {
            case 0 -> { x = r.nextInt(Math.max(1, w)); y = faixa; }
            case 1 -> { x = r.nextInt(Math.max(1, w)); y = h - faixa - 26; }
            case 2 -> { x = faixa; y = r.nextInt(Math.max(1, h)); }
            default -> { x = w - faixa; y = r.nextInt(Math.max(1, h)); }
        }
        int f = BRILHO_SEQ[Math.min((int) (frac * BRILHO_SEQ.length), BRILHO_SEQ.length - 1)];
        g.blit(RenderType::guiTextured, BRILHOS, x - 3, y - 3, f * 7, 0, 7, 7, 7, 7, 28, 7, ARGB.white(nivel));
    }
}
