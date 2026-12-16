package efeitosmidgard;

import cpmhotkeys.autoridade.*;

import java.util.Map;
import java.util.WeakHashMap;

import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.api.layered.ModifierLayer;
import dev.kosmx.playerAnim.core.util.Vec3f;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import net.minecraft.client.player.AbstractClientPlayer;

/**
 * The playerAnimator side of Tentaculos: the mestre takes the pose the cut ends in, sliding to a stop with a hand on the
 * ground (Corte.Golpe.DESLIZE), applied as CorteAnim applies it, facing where the player faces. Only loaded with
 * playerAnimator installed.
 */
final class TentaculoAnim implements IAnimation {
    private static final int PRIORIDADE = 1100;
    private static final Map<AbstractClientPlayer, ModifierLayer<IAnimation>> CAMADAS = new WeakHashMap<>();

    private final Tentaculos.Golpe g;

    private TentaculoAnim(Tentaculos.Golpe g) {
        this.g = g;
    }

    static void tocar(AbstractClientPlayer p, Tentaculos.Golpe g) {
        ModifierLayer<IAnimation> camada = CAMADAS.computeIfAbsent(p, k -> {
            ModifierLayer<IAnimation> c = new ModifierLayer<>();
            PlayerAnimationAccess.getPlayerAnimLayer(k).addAnimLayer(PRIORIDADE, c);
            return c;
        });
        camada.setAnimation(new TentaculoAnim(g));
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
        float w = (float) g.peso(g.tempo());
        if (w <= 0) {
            return v;
        }
        Corte.Golpe.Pose ps = Corte.Golpe.DESLIZE;
        switch (parte) {
            case "body" -> {
                if (tipo == TransformType.ROTATION) {
                    return mix(v, new Vec3f(ps.inclina * CorteAnim.SP, v.getY(), ps.rola), w);
                }
                if (tipo == TransformType.POSITION) {
                    return mix(v, new Vec3f(v.getX(), v.getY() + ps.agacha, v.getZ()), w);
                }
                if (tipo == TransformType.BEND) {
                    return mix(v, new Vec3f(0, ps.dobraTronco, 0), w);
                }
            }
            case "torso" -> {
                if (tipo == TransformType.BEND) {
                    return mix(v, new Vec3f(0, ps.dobraTronco, 0), w);
                }
            }
            case "head" -> {
                if (tipo == TransformType.ROTATION) {
                    return mix(v, new Vec3f(v.getX() + ps.inclina * 0.8f, v.getY(), -ps.rola * 0.8f), w);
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

    private static Vec3f mix(Vec3f a, Vec3f b, float w) {
        if (w >= 1) {
            return b;
        }
        return new Vec3f(a.getX() + (b.getX() - a.getX()) * w, a.getY() + (b.getY() - a.getY()) * w,
                a.getZ() + (b.getZ() - a.getZ()) * w);
    }
}
