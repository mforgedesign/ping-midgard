package efeitosmidgard;

import cpmhotkeys.autoridade.*;

import java.util.List;
import java.util.UUID;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector4f;

import com.google.gson.JsonObject;

import efeitosmidgard.mixin.GameRendererAccessor;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.client.renderer.LevelTargetBundle;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.ARGB;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * Temor: a killing intent from the mestre (or the order's target). Within the order's radius the servo hears a
 * heartbeat and the view trembles, both stronger the closer the presence and when looking straight at it (looking
 * away halves them); the view is blurred and darkened except around the presence, sized to how big it looks from
 * here; a light miasma leaves the presence and drifts around. The servo moves freely. Nothing starts or stops
 * abruptly: every part eases in, and on release the whole effect fades over {@link #ESVAI} ms.
 */
public final class Temor {
    private static final int RAIO_PADRAO = 16, RAIO_MIN = 3, RAIO_MAX = 48;
    /** Fade in on start, fade out on release, in ms. */
    private static final long SURGE = 2000, ESVAI = 5000;
    /** Seconds the fear and blur take to cover 63% of the way to their targets. */
    private static final double SUAVE_MEDO = 0.6, SUAVE_OLHAR = 0.35, SUAVE_FOCO = 0.12;
    /** Blocks over which the edge of the radius fades. */
    private static final double BORDA = 2.5;
    private static final long BATIDA_LENTA = 1500, BATIDA_RAPIDA = 340;
    /** Degrees of shake at full fear. */
    private static final float TREMOR = 0.8f;
    private static final ResourceLocation POS = ResourceLocation.fromNamespaceAndPath("efeitosmidgard", "temor");
    private static final int COR_LEGENDA = 0xD9B3C4;

    private static UUID alvo;
    private static int raio;
    private static long fim, inicio, soltoEm;
    private static boolean teste;
    private static ClientLevel mundo;
    private static String id;
    private static long proximoReport, proximaBatida;

    /** Eased per frame: fear, how straight the servo looks at the presence, blur strength, hole. */
    private static double medo, olhar, foco, cx = 0.5, cy = 0.5, buraco, visivel, pulso;
    private static long ultimo;
    /** Last frame's raw targets, worked out where the camera and partial tick are known. */
    private static double perto, borda;

    private Temor() {}

    /** True from the order until the fade-out ends. */
    public static boolean ativo() {
        return alvo != null;
    }

    private static boolean soltando() {
        return soltoEm != 0;
    }

    static void ordem(String novoId, JsonObject o, UUID novoAlvo, long novoFim, boolean novoTeste) {
        Minecraft mc = Minecraft.getInstance();
        if (novoAlvo == null) {
            Rede.LOG.warn("Temor sem alvo: {}", o);
            return;
        }
        long agora = System.currentTimeMillis();
        int r = Mth.clamp(o.has("distancia") ? o.get("distancia").getAsInt() : RAIO_PADRAO, RAIO_MIN, RAIO_MAX);
        // a new order while fading picks up from where the fade is, without a jump
        double atual = nivel(agora);
        alvo = novoAlvo;
        raio = r;
        fim = novoFim;
        teste = novoTeste;
        mundo = mc.level;
        id = novoId;
        soltoEm = 0;
        inicio = agora - (long) (suave(atual, true) * SURGE);
        Rede.LOG.info("Temor de {} ({} blocos) por {} s{}", alvo, raio, (fim - agora) / 1000, teste ? " [teste]" : "");
        reportar();
    }

    static void renovar(long novoFim) {
        if (ativo() && !soltando()) {
            fim = novoFim;
            reportar();
        }
    }

    /** Starts the fade-out (libertar, time up, lost connection). */
    static void soltar(String motivo) {
        if (!ativo() || soltando()) {
            return;
        }
        long agora = System.currentTimeMillis();
        double atual = nivel(agora);
        // fade from where the fade-in is, keeping the total at ESVAI from full
        soltoEm = agora - (long) (suave(1 - atual, true) * ESVAI);
        Rede.LOG.info("Temor terminou: {}", motivo);
        reportarFim();
    }

    /** Ends at once (left the world). */
    private static void limpar() {
        if (ativo() && !soltando()) {
            reportarFim();
        }
        alvo = null;
        soltoEm = 0;
        medo = olhar = foco = visivel = pulso = 0;
        mundo = null;
    }

    /** 0..1 presence: eased in over SURGE, out over ESVAI after release. */
    private static double nivel(long agora) {
        if (!ativo()) {
            return 0;
        }
        if (soltando()) {
            return 1 - suave(Mth.clamp((agora - soltoEm) / (double) ESVAI, 0, 1), false);
        }
        return suave(Mth.clamp((agora - inicio) / (double) SURGE, 0, 1), false);
    }

    /** Smoothstep, or its inverse when {@code inversa} (to find where a fade is). */
    private static double suave(double t, boolean inversa) {
        if (inversa) {
            // inverse of 3t^2-2t^3 on 0..1
            return 0.5 - Math.sin(Math.asin(1 - 2 * Mth.clamp(t, 0, 1)) / 3);
        }
        return t * t * (3 - 2 * t);
    }

    private static boolean visivelAqui() {
        return ativo() && !teste;
    }

    static void tick(Minecraft mc) {
        if (!ativo()) {
            return;
        }
        LocalPlayer p = mc.player;
        long agora = System.currentTimeMillis();
        if (p == null || mc.level != mundo) {
            limpar();
            return;
        }
        if (soltando()) {
            if (agora - soltoEm >= ESVAI) {
                alvo = null;
                soltoEm = 0;
                medo = olhar = foco = visivel = pulso = 0;
            }
        } else if (!Rede.online()) {
            soltar("conexao");
        } else if (agora >= fim) {
            soltar("tempo");
        } else if (agora >= proximoReport) {
            reportar();
        }
        if (!ativo() || !visivelAqui()) {
            return;
        }
        Player presenca = mc.level.getPlayerByUUID(alvo);
        if (presenca == null || presenca == p) {
            return;
        }
        double n = nivel(agora);
        bater(mc, n, agora);
        miasma(mc, presenca, p, n);
    }

    /** Heartbeat: louder and faster with the fear. */
    private static void bater(Minecraft mc, double n, long agora) {
        float f = (float) (n * medo);
        if (f < 0.04 || agora < proximaBatida) {
            return;
        }
        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.WARDEN_HEARTBEAT, 0.95f + 0.2f * f, 0.12f + 0.88f * f));
        pulso = Math.max(pulso, f);
        proximaBatida = agora + (long) Mth.lerp(f, BATIDA_LENTA, BATIDA_RAPIDA);
    }

    /** A light dark smoke leaving the presence, and ash drifting in the air around the servo. */
    private static void miasma(Minecraft mc, Player presenca, LocalPlayer p, double n) {
        RandomSource r = p.getRandom();
        double c = n * (0.35 + 0.65 * borda);
        if (r.nextDouble() < 0.9 * c) {
            double a = r.nextDouble() * Math.PI * 2, v = 0.025 + 0.03 * r.nextDouble();
            double y = presenca.getY() + 0.2 + r.nextDouble() * presenca.getBbHeight() * 0.9;
            mc.level.addParticle(r.nextInt(5) == 0 ? ParticleTypes.LARGE_SMOKE : ParticleTypes.SMOKE,
                    presenca.getX() + Math.cos(a) * 0.35, y, presenca.getZ() + Math.sin(a) * 0.35,
                    Math.cos(a) * v, 0.004, Math.sin(a) * v);
        }
        if (r.nextDouble() < 0.45 * c) {
            double a = r.nextDouble() * Math.PI * 2, v = 0.012 + 0.018 * r.nextDouble();
            double y = presenca.getY() + 0.3 + r.nextDouble() * presenca.getBbHeight() * 0.8;
            mc.particleEngine.add(new Bolha(mc.level, presenca.getX() + Math.cos(a) * 0.4, y,
                    presenca.getZ() + Math.sin(a) * 0.4, Math.cos(a) * v, 0.006 + 0.01 * r.nextDouble(), Math.sin(a) * v));
        }
        int cinzas = (int) Math.round(6 * n * borda);
        for (int i = 0; i < cinzas; i++) {
            mc.level.addParticle(ParticleTypes.ASH, p.getX() + (r.nextDouble() - 0.5) * 14,
                    p.getEyeY() + (r.nextDouble() - 0.4) * 6, p.getZ() + (r.nextDouble() - 0.5) * 14, 0, 0, 0);
        }
    }

    /**
     * A dark bubble drifting off the presence with the miasma: the vanilla bubble sprite, but living in air (the
     * vanilla one pops outside water) and fading in and out. Added straight to the engine, so no particle type is
     * registered and the server never needs to know about it.
     */
    private static final class Bolha extends TextureSheetParticle {
        private final float alvoAlfa;

        Bolha(ClientLevel level, double x, double y, double z, double dx, double dy, double dz) {
            super(level, x, y, z);
            // the particle atlas belongs to the ParticleEngine and is registered in the TextureManager
            setSprite(((TextureAtlas) Minecraft.getInstance().getTextureManager()
                    .getTexture(TextureAtlas.LOCATION_PARTICLES)).getSprite(ResourceLocation.withDefaultNamespace("bubble")));
            xd = dx;
            yd = dy;
            zd = dz;
            hasPhysics = false;
            gravity = 0;
            friction = 0.985f;
            lifetime = 45 + random.nextInt(40);
            quadSize = 0.05f + random.nextFloat() * 0.07f;
            float t = 0.35f + random.nextFloat() * 0.2f;
            setColor(t * 0.85f, t * 0.6f, t);
            alvoAlfa = 0.55f + random.nextFloat() * 0.3f;
            setAlpha(0);
        }

        @Override
        public void tick() {
            super.tick();
            // a slow wobble, and a smooth fade in over the first quarter and out over the last half
            xd += (random.nextFloat() - 0.5f) * 0.002f;
            zd += (random.nextFloat() - 0.5f) * 0.002f;
            float f = age / (float) lifetime;
            setAlpha(alvoAlfa * Mth.clamp(f / 0.25f, 0, 1) * Mth.clamp((1 - f) / 0.5f, 0, 1));
        }

        @Override
        public ParticleRenderType getRenderType() {
            return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
        }
    }

    /** Degrees of camera shake now (Tremor eases it further). */
    static float tremor() {
        return visivelAqui() ? (float) (TREMOR * nivel(System.currentTimeMillis()) * medo) : 0;
    }

    /**
     * Once per frame after the world is drawn: eases the fear toward this frame's distance and gaze, then blurs the
     * view outside the presence.
     */
    public static void depoisDoMundo(Minecraft mc, float parcial, com.mojang.blaze3d.resource.GraphicsResourceAllocator recursos) {
        long t = System.nanoTime();
        double dt = ultimo == 0 ? 0 : Math.min(0.25, (t - ultimo) / 1e9);
        ultimo = t;
        if (!visivelAqui() || mc.player == null || mc.level == null) {
            return;
        }
        Camera cam = mc.gameRenderer.getMainCamera();
        Player presenca = mc.level.getPlayerByUUID(alvo);
        double alvoMedo = 0, alvoOlhar = 0, alvoFoco = 0, alvoVisivel = 0;
        if (presenca != null && presenca != mc.player) {
            Vec3 pe = presenca.getPosition(parcial);
            double h = presenca.getBbHeight();
            Vec3 peito = pe.add(0, h * 0.55, 0);
            Vec3 olho = cam.getPosition();
            Vec3 para = peito.subtract(olho);
            double d = para.length();
            perto = 1 - Mth.clamp(d / raio, 0, 1);
            perto = perto * perto * (3 - 2 * perto);
            borda = Mth.clamp((raio + BORDA / 2 - d) / BORDA, 0, 1);
            borda = borda * borda * (3 - 2 * borda);
            // straight look: within the presence's apparent size, fading out over ~14 degrees more
            Vec3 frente = new Vec3(cam.getLookVector());
            double ang = Math.toDegrees(Math.acos(Mth.clamp(frente.dot(para.normalize()), -1, 1)));
            double tamanho = Math.toDegrees(Math.atan2(h * 0.5, Math.max(d, 0.1)));
            alvoOlhar = 1 - Mth.clamp((ang - tamanho) / 14, 0, 1);
            alvoFoco = borda * (0.45 + 0.4 * perto);

            // where it is on screen and how big
            float fov = ((GameRendererAccessor) mc.gameRenderer).cpmhotkeys$getFov(cam, parcial, true);
            Matrix4f proj = mc.gameRenderer.getProjectionMatrix(fov);
            Matrix4f vista = new Matrix4f().rotation(cam.rotation().conjugate(new Quaternionf()));
            double[] centro = tela(proj, vista, peito.subtract(olho));
            double[] topo = tela(proj, vista, pe.add(0, h, 0).subtract(olho));
            double[] base = tela(proj, vista, pe.subtract(olho));
            if (centro != null && topo != null && base != null) {
                alvoVisivel = 1;
                double nx = centro[0] * 0.5 + 0.5, ny = centro[1] * 0.5 + 0.5;
                double r = Math.abs(topo[1] - base[1]) * 0.25 * 1.15 + 0.015;
                // follow the presence closely so the clear spot sits on it, without jitter
                double k = visivel < 0.05 ? 1 : 1 - Math.exp(-dt / 0.03);
                cx += (nx - cx) * k;
                cy += (ny - cy) * k;
                buraco += (Math.min(r, 0.6) - buraco) * k;
            }
        } else {
            perto = borda = 0;
        }
        alvoMedo = borda * (perto + (1 - perto) * 0.75 * olhar) * (0.5 + 0.5 * olhar);
        olhar += (alvoOlhar - olhar) * (1 - Math.exp(-dt / SUAVE_OLHAR));
        medo += (alvoMedo - medo) * (1 - Math.exp(-dt / SUAVE_MEDO));
        foco += (alvoFoco - foco) * (1 - Math.exp(-dt / SUAVE_MEDO));
        visivel += (alvoVisivel - visivel) * (1 - Math.exp(-dt / SUAVE_FOCO));
        pulso *= Math.exp(-dt / 0.25);

        double n = nivel(System.currentTimeMillis());
        float forca = (float) (n * foco);
        if (forca < 0.003) {
            return;
        }
        PostChain pos = mc.getShaderManager().getPostChain(POS, LevelTargetBundle.MAIN_TARGETS);
        if (pos == null) {
            return;
        }
        pos.setUniform("Radius", 7);
        pos.setUniform("Forca", forca);
        pos.setUniform("Pulso", (float) (n * pulso));
        pos.setUniform("CentroX", (float) cx);
        pos.setUniform("CentroY", (float) cy);
        pos.setUniform("Buraco", (float) buraco);
        pos.setUniform("Visivel", (float) visivel);
        pos.process(mc.getMainRenderTarget(), recursos);
    }

    /** Screen position (0..1, origin bottom left) of a world point this frame, or null if behind the camera. */
    static double[] naTela(Minecraft mc, float parcial, Vec3 ponto) {
        Camera cam = mc.gameRenderer.getMainCamera();
        float fov = ((GameRendererAccessor) mc.gameRenderer).cpmhotkeys$getFov(cam, parcial, true);
        Matrix4f proj = mc.gameRenderer.getProjectionMatrix(fov);
        Matrix4f vista = new Matrix4f().rotation(cam.rotation().conjugate(new Quaternionf()));
        double[] c = tela(proj, vista, ponto.subtract(cam.getPosition()));
        return c == null ? null : new double[] {c[0] * 0.5 + 0.5, c[1] * 0.5 + 0.5};
    }

    /** Normalized device x, y of a point relative to the camera, or null if behind it. */
    private static double[] tela(Matrix4f proj, Matrix4f vista, Vec3 rel) {
        Vector4f v = new Vector4f((float) rel.x, (float) rel.y, (float) rel.z, 1);
        vista.transform(v);
        proj.transform(v);
        if (v.w <= 0.05f) {
            return null;
        }
        return new double[] {v.x / v.w, v.y / v.w};
    }

    /** The caption: while the presence is felt, then the release line while it fades. */
    public static void legenda(GuiGraphics g) {
        if (!visivelAqui()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        long agora = System.currentTimeMillis();
        double n = nivel(agora);
        Component texto;
        double alfa;
        if (soltando()) {
            double s = (agora - soltoEm) / (double) ESVAI;
            texto = Component.translatable("message.cpmhotkeys.temor_fim");
            // fades in over the first half second, holds, then fades with the rest
            alfa = Mth.clamp(s / 0.1, 0, 1) * Mth.clamp((1 - s) / 0.35, 0, 1);
        } else {
            texto = Component.translatable("message.cpmhotkeys.temor");
            alfa = n * borda;
        }
        int a = (int) (alfa * 255);
        if (a < 8) {
            return;
        }
        Component linha = texto.copy().withStyle(s -> s.withItalic(true));
        // one line hugging the hotbar: just above the hearts/armour and below the action bar, so it covers neither;
        // shrunk a little when the screen is narrow, and only wrapped (upward) when even that does not fit
        float largura = g.guiWidth() - 16;
        float escala = Mth.clamp(largura / mc.font.width(linha), 0.7f, 1f);
        List<FormattedCharSequence> linhas = mc.font.split(linha, (int) (largura / escala));
        float y = g.guiHeight() - 60 - 10 * escala * (linhas.size() - 1);
        g.pose().pushPose();
        g.pose().scale(escala, escala, 1);
        for (FormattedCharSequence l : linhas) {
            g.drawString(mc.font, l, (int) ((g.guiWidth() / escala - mc.font.width(l)) / 2), (int) (y / escala),
                    ARGB.color(a, COR_LEGENDA));
            y += 10 * escala;
        }
        g.pose().popPose();
    }

    private static void reportar() {
        JsonObject r = new JsonObject();
        r.addProperty("tipo", "temor");
        r.addProperty("restante", Math.max(0, (fim - System.currentTimeMillis()) / 1000));
        Rede.reportar(r);
        proximoReport = System.currentTimeMillis() + 5000;
    }

    private static void reportarFim() {
        JsonObject r = new JsonObject();
        r.addProperty("tipo", "temor");
        Rede.reportar(r);
    }
}
