package efeitosmidgard;

import cpmhotkeys.autoridade.*;

import java.util.Map;
import java.util.WeakHashMap;

import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.api.layered.ModifierLayer;
import dev.kosmx.playerAnim.core.data.AnimationFormat;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation;
import dev.kosmx.playerAnim.core.util.Ease;
import dev.kosmx.playerAnim.core.util.Vec3f;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * The playerAnimator side of Corte: a procedural animation, all of it computed from {@link Corte}'s timeline. The
 * body's offset carries the player along the dash (the real entity never moves), its yaw turns him around, and the
 * limbs go through a short list of poses. Only loaded when playerAnimator is installed.
 */
final class CorteAnim implements IAnimation {
    /** Over Emotecraft's emotes and the attack combos: nothing else may move him during the cut. */
    private static final int PRIORIDADE = 1100;
    private static final Map<AbstractClientPlayer, ModifierLayer<IAnimation>> CAMADAS = new WeakHashMap<>();
    /** Sign of the body's pitch and of its sideways offset, in case playerAnimator's frame differs. */
    static final float SP = Float.parseFloat(System.getProperty("autoridade.corte.sp", "1"));

    private final AbstractClientPlayer p;
    private final Corte.Golpe g;

    private CorteAnim(AbstractClientPlayer p, Corte.Golpe g) {
        this.p = p;
        this.g = g;
    }

    static void tocar(AbstractClientPlayer p, Corte.Golpe g) {
        ModifierLayer<IAnimation> camada = CAMADAS.computeIfAbsent(p, k -> {
            ModifierLayer<IAnimation> c = new ModifierLayer<>();
            PlayerAnimationAccess.getPlayerAnimLayer(k).addAnimLayer(PRIORIDADE, c);
            return c;
        });
        camada.setAnimation(new CorteAnim(p, g));
    }

    static void parar(AbstractClientPlayer p) {
        ModifierLayer<IAnimation> c = CAMADAS.get(p);
        if (c != null) {
            c.setAnimation(null);
        }
    }

    @Override
    public boolean isActive() {
        return !g.acabou();
    }

    @Override
    public void setupAnim(float tickDelta) {}

    @Override
    public Vec3f get3DTransform(String parte, TransformType tipo, float pt, Vec3f v) {
        return valor(g, g.tempo() - Corte.atraso, parte, tipo, Mth.rotLerp(pt, p.yBodyRotO, p.yBodyRot),
                p.getPosition(pt), v);
    }

    /** The transform of {@code parte} at time {@code t}, for a body turned to {@code b} and standing at {@code pos}. */
    static Vec3f valor(Corte.Golpe g, double t, String parte, TransformType tipo, float b, Vec3 pos, Vec3f v) {
        float w = (float) g.peso(t);
        if (w <= 0) {
            return v;
        }
        Corte.Golpe.Pose ps = g.pose(t);
        switch (parte) {
            case "body" -> {
                if (tipo == TransformType.POSITION) {
                    Vec3 rel = g.posicao(t).subtract(pos);
                    double th = Math.toRadians(180 - b);
                    double lx = rel.x * Math.cos(th) - rel.z * Math.sin(th);
                    double lz = rel.x * Math.sin(th) + rel.z * Math.cos(th);
                    return mix(v, new Vec3f((float) lx * SP, (float) rel.y + ps.agacha, (float) lz), w);
                }
                if (tipo == TransformType.ROTATION) {
                    Vec3 f = g.frente(t);
                    double th = Math.toRadians(180 - b);
                    double lx = f.x * Math.cos(th) - f.z * Math.sin(th);
                    double lz = f.x * Math.sin(th) + f.z * Math.cos(th);
                    float yaw = (float) Math.atan2(-lx, -lz);
                    // the full yaw, not blended: a half-turned body would spin through the wrong way
                    return new Vec3f(ps.inclina * SP * w, w > 0.02f ? yaw : v.getY(), ps.rola * w);
                }
                if (tipo == TransformType.BEND) {
                    return mix(v, new Vec3f(0, ps.dobraTronco, 0), w);
                }
            }
            case "torso" -> {
                // playerAnimator asks for the torso's bend under this name, not "body"
                if (tipo == TransformType.BEND) {
                    return mix(v, new Vec3f(0, ps.dobraTronco, 0), w);
                }
            }
            case "head" -> {
                if (tipo == TransformType.ROTATION) {
                    Vec3 f = g.frente(t);
                    float corpo = (float) (Math.toDegrees(Math.atan2(f.z, f.x)) - 90);
                    Vec3 olho = g.posicao(t).add(0, 1.5 + ps.agacha, 0);
                    Vec3 para = g.alvoPeito().subtract(olho);
                    float alvoYaw = (float) (Math.toDegrees(Math.atan2(para.z, para.x)) - 90);
                    float pitch = (float) Math.atan2(-para.y, Math.max(0.1, Math.hypot(para.x, para.z)));
                    float y = Mth.clamp(Mth.wrapDegrees(alvoYaw - corpo), -75, 75);
                    return mix(v, new Vec3f(pitch + ps.inclina * 0.8f, (float) Math.toRadians(y), -ps.rola * 0.8f), w);
                }
            }
            case "rightArm" -> {
                if (tipo == TransformType.ROTATION) {
                    return mix(v, ps.bracoD, w);
                }
                if (tipo == TransformType.BEND) {
                    return mix(v, new Vec3f(0, -ps.cotoveloD, 0), w);
                }
            }
            case "leftArm" -> {
                if (tipo == TransformType.ROTATION) {
                    return mix(v, ps.bracoE, w);
                }
                if (tipo == TransformType.BEND) {
                    return mix(v, new Vec3f(0, -ps.cotoveloE, 0), w);
                }
            }
            case "rightLeg" -> {
                if (tipo == TransformType.ROTATION) {
                    return mix(v, ps.pernaD, w);
                }
                if (tipo == TransformType.BEND) {
                    return mix(v, new Vec3f(0, ps.joelhoD, 0), w);
                }
            }
            case "leftLeg" -> {
                if (tipo == TransformType.ROTATION) {
                    return mix(v, ps.pernaE, w);
                }
                if (tipo == TransformType.BEND) {
                    return mix(v, new Vec3f(0, ps.joelhoE, 0), w);
                }
            }
            default -> {}
        }
        return v;
    }

    private static final String[] PARTES = {"head", "body", "torso", "rightArm", "leftArm", "rightLeg", "leftLeg"};

    /**
     * The same cut as an Emotecraft emote, sampled every tick, for the players who have Emotecraft but not this mod:
     * the body seen from where the mestre really stands, turned to face the target, as at the start.
     */
    static KeyframeAnimation emote(Corte.Golpe g) {
        Vec3 para = g.alvoPeito().subtract(g.a);
        float b = (float) (Math.toDegrees(Math.atan2(para.z, para.x)) - 90);
        KeyframeAnimation.AnimationBuilder e = new KeyframeAnimation.AnimationBuilder(AnimationFormat.JSON_EMOTECRAFT);
        int fim = (int) Math.ceil(g.fim());
        Vec3f zero = Vec3f.ZERO;
        for (String parte : PARTES) {
            KeyframeAnimation.StateCollection c = e.getPart(parte);
            float yawAntes = Float.NaN;
            for (int i = 0; i <= fim; i++) {
                if (!parte.equals("torso")) {
                    Vec3f r = valor(g, i, parte, TransformType.ROTATION, b, g.a, zero);
                    float yaw = r.getY();
                    if (!Float.isNaN(yawAntes)) {
                        // no jump across +-pi: the linear tween between ticks must turn the short way
                        while (yaw - yawAntes > Math.PI) yaw -= (float) (2 * Math.PI);
                        while (yaw - yawAntes < -Math.PI) yaw += (float) (2 * Math.PI);
                    }
                    yawAntes = yaw;
                    c.pitch.addKeyFrame(i, r.getX(), Ease.LINEAR);
                    c.yaw.addKeyFrame(i, yaw, Ease.LINEAR);
                    c.roll.addKeyFrame(i, r.getZ(), Ease.LINEAR);
                }
                if (parte.equals("body")) {
                    Vec3f o = valor(g, i, parte, TransformType.POSITION, b, g.a, zero);
                    c.x.addKeyFrame(i, o.getX(), Ease.LINEAR);
                    c.y.addKeyFrame(i, o.getY(), Ease.LINEAR);
                    c.z.addKeyFrame(i, o.getZ(), Ease.LINEAR);
                }
                if (!parte.equals("head") && c.isBendable) {
                    Vec3f d = valor(g, i, parte, TransformType.BEND, b, g.a, zero);
                    c.bendDirection.addKeyFrame(i, d.getX(), Ease.LINEAR);
                    c.bend.addKeyFrame(i, d.getY(), Ease.LINEAR);
                }
            }
        }
        e.beginTick = 0;
        e.endTick = fim;
        e.stopTick = fim + 2;
        e.isLooped = false;
        e.setName(g.titulo());
        e.setAuthor("CPM Hotkeys");
        e.uuid = java.util.UUID.nameUUIDFromBytes(("efeitosmidgard:" + g.chave() + ":" + System.nanoTime()).getBytes());
        return e.build();
    }

    private static Vec3f mix(Vec3f a, Vec3f b, float w) {
        if (w >= 1) {
            return b;
        }
        return new Vec3f(a.getX() + (b.getX() - a.getX()) * w, a.getY() + (b.getY() - a.getY()) * w,
                a.getZ() + (b.getZ() - a.getZ()) * w);
    }
}
