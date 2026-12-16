package efeitosmidgard;

import cpmhotkeys.autoridade.*;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;

/**
 * Assustar: the screen goes dark like blindness while the kraken clip plays in the middle of it, both fading in and
 * out, while the view trembles with fear, hardest during the kraken's roar. As the dark lifts, ordinary blindness
 * takes over and a light tremble lingers for a few seconds. Drawn under the HUD, so hotbar, hearts and chat stay
 * visible. Frames and sound come from tools/gerar_susto.py
 * (sheets of 8 x 8 frames, 320 x 180 each); the constants below must match its susto.json.
 */
final class Susto {
    private static final int QUADROS = 120, FPS = 12, W = 320, H = 180, COLS = 8, POR_FOLHA = 64;
    private static final ResourceLocation[] FOLHAS = new ResourceLocation[(QUADROS + POR_FOLHA - 1) / POR_FOLHA];
    private static final SoundEvent SOM = SoundEvent.createVariableRangeEvent(
            ResourceLocation.fromNamespaceAndPath("efeitosmidgard", "susto"));
    /**
     * Darkness fades in, then the clip fades in over it. At the end the clip fades out completely, the screen stays
     * fully dark for a moment, and only then does the darkness fade out.
     */
    private static final long ESCURECER = 800, VIDEO_INICIO = 700, VIDEO_FADE = 600, PAUSA = 400;
    private static final long VIDEO_DURACAO = QUADROS * 1000L / FPS;
    private static final long VIDEO_FIM = VIDEO_INICIO + VIDEO_DURACAO, CLAREAR = VIDEO_FIM + PAUSA,
            FIM = CLAREAR + ESCURECER;
    /** How dark it gets: almost black, like the blindness effect. */
    private static final int ESCURO_MAX = 240;
    /** After the dark: blindness and a light tremble for this long. */
    private static final long POS = 5000, ACABA = FIM + POS;
    /** The roar in the sound (it starts at VIDEO_INICIO): rises, holds, fades. Times from the scare's start. */
    private static final long URRO_INICIO = VIDEO_INICIO + 3250, URRO_PICO = VIDEO_INICIO + 4250,
            URRO_SOLTA = VIDEO_INICIO + 5500, URRO_FIM = VIDEO_INICIO + 6100;
    /** Tremble in degrees: fear while dark, the roar's peak, and what lingers after. */
    private static final float MEDO = 0.6f, URRO = 2.5f, RESTO = 0.35f;

    /** When the current scare started, 0 if none; the sound is played once the clip starts. */
    private static long inicio;
    private static boolean somTocado;
    /** Whether the blindness on the player is ours to take off. */
    private static boolean cegou;

    static {
        for (int i = 0; i < FOLHAS.length; i++) {
            FOLHAS[i] = ResourceLocation.fromNamespaceAndPath("efeitosmidgard", "textures/gui/susto/folha" + i + ".png");
        }
    }

    private Susto() {}

    static void iniciar() {
        inicio = System.currentTimeMillis();
        somTocado = false;
        tirarCegueira();
        Rede.LOG.info("Assustado");
    }

    static void parar() {
        inicio = 0;
        tirarCegueira();
        Minecraft.getInstance().getSoundManager().stop(SOM.location(), null);
    }

    /** Tremble in degrees right now, for {@link Tremor}. */
    static float tremor() {
        if (inicio == 0) {
            return 0;
        }
        long t = System.currentTimeMillis() - inicio;
        if (t >= FIM) {
            return t >= ACABA ? 0 : RESTO * Math.min(1, (ACABA - t) / 1500f);
        }
        float medo = MEDO * Math.min(1, t / 1500f);
        if (t > CLAREAR) {
            medo = RESTO + (medo - RESTO) * (FIM - t) / (float) ESCURECER;
        }
        float urro = 0;
        if (t >= URRO_INICIO && t < URRO_FIM) {
            urro = t < URRO_PICO ? suave((t - URRO_INICIO) / (float) (URRO_PICO - URRO_INICIO))
                    : t < URRO_SOLTA ? 1 : suave((URRO_FIM - t) / (float) (URRO_FIM - URRO_SOLTA));
        }
        return Math.max(medo, URRO * urro);
    }

    static void tick(Minecraft mc) {
        if (inicio == 0) {
            return;
        }
        long t = System.currentTimeMillis() - inicio;
        if (t >= ACABA) {
            inicio = 0;
            tirarCegueira();
        } else if (t >= CLAREAR && !cegou && mc.player != null && !mc.player.hasEffect(MobEffects.BLINDNESS)) {
            // client-side only; its last second is the game's own fade back to sight
            cegou = mc.player.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, (int) ((ACABA - t) / 50), 0,
                    false, false, false));
        } else if (!somTocado && t >= VIDEO_INICIO) {
            somTocado = true;
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SOM, 1, 1));
        }
    }

    static void render(GuiGraphics g, DeltaTracker delta) {
        if (inicio == 0) {
            return;
        }
        long t = System.currentTimeMillis() - inicio;
        if (t >= FIM) {
            return;
        }
        int w = g.guiWidth(), h = g.guiHeight();
        float escuro = t < ESCURECER ? t / (float) ESCURECER : t > CLAREAR ? (FIM - t) / (float) ESCURECER : 1;
        g.fill(0, 0, w, h, ARGB.color(Math.round(suave(escuro) * ESCURO_MAX), 0, 0, 0));
        long v = t - VIDEO_INICIO;
        if (v < 0 || v >= VIDEO_DURACAO) {
            return;
        }
        float fade = Mth.clamp(Math.min(v, VIDEO_DURACAO - v) / (float) VIDEO_FADE, 0, 1);
        int q = (int) Math.min(QUADROS - 1, v * FPS / 1000);
        int folha = q / POR_FOLHA, i = q % POR_FOLHA;
        int quadrosNaFolha = Math.min(POR_FOLHA, QUADROS - folha * POR_FOLHA);
        int texH = (quadrosNaFolha + COLS - 1) / COLS * H;
        // fit the 16:9 clip inside the screen, centred
        int dw = Math.min(w, h * W / H), dh = dw * H / W;
        g.blit(RenderType::guiTextured, FOLHAS[folha], (w - dw) / 2, (h - dh) / 2, i % COLS * W, i / COLS * H,
                dw, dh, W, H, W * COLS, texH, ARGB.white(suave(fade)));
    }

    private static void tirarCegueira() {
        var p = Minecraft.getInstance().player;
        if (cegou && p != null) {
            p.removeEffectNoUpdate(MobEffects.BLINDNESS);
        }
        cegou = false;
    }

    private static float suave(float x) {
        return x * x * (3 - 2 * x);
    }
}
