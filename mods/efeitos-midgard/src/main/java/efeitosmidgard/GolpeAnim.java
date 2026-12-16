package efeitosmidgard;

import cpmhotkeys.autoridade.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.joml.Quaternionf;
import org.joml.Vector3f;

import dev.kosmx.playerAnim.api.PartKey;
import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.layered.KeyframeAnimationPlayer;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation;
import dev.kosmx.playerAnim.core.util.Vec3f;
import net.minecraft.client.Minecraft;

/**
 * Plays a blow with each part's turn going from tick to tick as one rotation.
 *
 * <p>The player interpolates pitch, yaw and roll each on its own. A body spinning about the vertical crosses yaw 90,
 * where those three angles jump, and halfway through such a jump the angles mean a body tumbling head over heels: a
 * move that never leans past 42 degrees on its keys reached 171 between them. Here the keys stay as they are, and
 * only what lies between two of them is worked out on the rotation itself.
 *
 * <p>A player walking under a blow keeps walking in it: a move with its feet on the ground gives the legs and the hips
 * back to the walk, and a kick, which has no foot to walk on, is thrown from a little hop. Both are only drawn.
 */
final class GolpeAnim extends KeyframeAnimationPlayer {
    private static final float PI = (float) Math.PI;
    /** Parts whose three angles turn in the order Z, Y, X, as both the model parts and the body do. */
    private static final List<PartKey> PARTES = List.of(PartKey.BODY, PartKey.HEAD, PartKey.RIGHT_ARM, PartKey.LEFT_ARM,
            PartKey.RIGHT_LEG, PartKey.LEFT_LEG);

    private final Map<PartKey, Quaternionf[]> giros = new HashMap<>();
    /** The move's ticks the kicks' hop lasts; empty for a move on its feet. */
    private final int chuteDe, chuteAte;
    /** How much the player walks under the blow (0 to 1), a tick ago and now, and how high a walker's hop goes. */
    private float pesoAntes, peso, altura;
    /**
     * This frame's place between two ticks of the move. Kept here: getTickDelta() is missing from older Player Animators,
     * and the one inside Emotecraft 2.5.7 (2.0.3.1) crashes everyone watching a blow with NoSuchMethodError.
     */
    private float entreTicks;

    GolpeAnim(KeyframeAnimation a, int chuteDe, int chuteAte) {
        super(a);
        this.chuteDe = chuteDe;
        this.chuteAte = chuteAte;
        for (PartKey k : PARTES) {
            a.getPartOptional(k).filter(KeyframeAnimation.StateCollection::isEnabled)
                    .ifPresent(s -> giros.put(k, tabela(s, a.stopTick)));
        }
    }

    /** This tick's walk under the blow. */
    void passada(float novo, float alturaPulo) {
        pesoAntes = peso;
        peso = novo;
        altura = alturaPulo;
    }

    private static Quaternionf[] tabela(KeyframeAnimation.StateCollection s, int fim) {
        Quaternionf[] q = new Quaternionf[fim + 1];
        for (int t = 0; t <= fim; t++) {
            q[t] = new Quaternionf().rotationZYX(valor(s.roll, t), valor(s.yaw, t), valor(s.pitch, t));
        }
        return q;
    }

    /** The axis at tick t: on its key, or on the straight line between the keys around it. */
    private static float valor(KeyframeAnimation.StateCollection.State s, int t) {
        KeyframeAnimation.KeyFrame antes = null;
        for (KeyframeAnimation.KeyFrame k : s.getKeyFrames()) {
            if (k.tick >= t) {
                if (k.tick == t || antes == null) {
                    return k.value;
                }
                return antes.value + (k.value - antes.value) * (t - antes.tick) / (k.tick - antes.tick);
            }
            antes = k;
        }
        return antes == null ? s.defaultValue : antes.value;
    }

    @Override
    public void setupAnim(float delta) {
        super.setupAnim(delta);
        entreTicks = delta;
    }

    @Override
    public Vec3f get3DTransform(PartKey parte, TransformType tipo, float delta, Vec3f valor) {
        Vec3f v = pose(parte, tipo, delta, valor);
        // the delta here is the blow's own, which runs at its speed; the walk goes at the game's
        float p = pesoAntes
                + (peso - pesoAntes) * Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true);
        if (p <= 0) {
            return v;
        }
        boolean corpo = parte == PartKey.BODY && tipo == TransformType.POSITION;
        if (chuteAte > chuteDe) {
            return corpo ? new Vec3f(v.getX(), v.getY() + p * altura * pulo(), v.getZ()) : v;
        }
        if (parte == PartKey.RIGHT_LEG || parte == PartKey.LEFT_LEG) {
            return mistura(v, tipo == TransformType.ROTATION ? pernaAndando(delta, valor) : valor, p);
        }
        return corpo ? mistura(v, valor, p) : v;
    }

    /** The hop at this moment of the move: 0 on the ground, 1 at its top. */
    private float pulo() {
        float t = (getCurrentTick() + entreTicks - chuteDe) / (chuteAte - chuteDe);
        return t <= 0 || t >= 1 ? 0 : (float) Math.sin(PI * t);
    }

    /**
     * The turn that keeps a leg walking the way the player goes under a body the blow turns around. The body turns
     * outside the model's flip, where pitch and yaw go the other way round.
     */
    private Vec3f pernaAndando(float delta, Vec3f andar) {
        Vec3f c = pose(PartKey.BODY, TransformType.ROTATION, delta, Vec3f.ZERO);
        return euler(new Quaternionf().rotationZYX(c.getZ(), -c.getY(), -c.getX()).conjugate()
                .mul(new Quaternionf().rotationZYX(andar.getZ(), andar.getY(), andar.getX())));
    }

    private static Vec3f mistura(Vec3f de, Vec3f para, float p) {
        return new Vec3f(de.getX() + (para.getX() - de.getX()) * p, de.getY() + (para.getY() - de.getY()) * p,
                de.getZ() + (para.getZ() - de.getZ()) * p);
    }

    private Vec3f pose(PartKey parte, TransformType tipo, float delta, Vec3f valor) {
        Quaternionf[] q = tipo == TransformType.ROTATION ? giros.get(parte) : null;
        if (q == null) {
            return super.get3DTransform(parte, tipo, delta, valor);
        }
        int t = Math.min(getCurrentTick(), q.length - 1);
        return euler(q[t].slerp(q[Math.min(t + 1, q.length - 1)], entreTicks, new Quaternionf()));
    }

    /**
     * Pitch, yaw and roll of a turn. Every turn has two such triples; this takes the one with the smaller pitch and
     * roll, since fading in and out runs on these angles and a body facing back should come round, not flip over.
     */
    private static Vec3f euler(Quaternionf q) {
        Vector3f e = q.getEulerAnglesZYX(new Vector3f());
        float x = volta(e.x + PI);
        float y = volta(PI - e.y);
        float z = volta(e.z + PI);
        if (Math.abs(x) + Math.abs(z) < Math.abs(e.x) + Math.abs(e.z)) {
            return new Vec3f(x, y, z);
        }
        return new Vec3f(e.x, e.y, e.z);
    }

    private static float volta(float a) {
        return a > PI ? a - 2 * PI : a < -PI ? a + 2 * PI : a;
    }
}
