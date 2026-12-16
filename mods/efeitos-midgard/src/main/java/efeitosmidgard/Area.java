package efeitosmidgard;

import cpmhotkeys.autoridade.*;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * An area shortcut's ring: a wave of coloured dust spreading over the ground from the mestre out to the radius,
 * seen by the mestre and by every player with the mod (the mestre sends it to all servos as an "area" order;
 * the servo draws it only in the same dimension). Purely visual.
 */
final class Area {
    private static final int EXPANDE = 18, FICA = 14, RAIO_MAX = 64;

    private record Anel(Vec3 centro, double raio, int cor) {}

    private static final List<Anel> ANEIS = new ArrayList<>();
    private static final List<int[]> IDADES = new ArrayList<>();

    private Area() {}

    /** Mestre: draws the ring here and sends it to every servo online. */
    static void enviar(LocalPlayer eu, int raio, int cor) {
        Vec3 c = eu.position();
        String dim = eu.level().dimension().location().toString();
        animar(c, raio, cor);
        List<UUID> todos = Mestre.visiveis();
        if (!Mestre.conectado || todos.isEmpty()) {
            return;
        }
        Mestre.ordem("area", todos, o -> {
            o.addProperty("x", c.x);
            o.addProperty("y", c.y);
            o.addProperty("z", c.z);
            o.addProperty("raio", raio);
            o.addProperty("cor", cor & 0xFFFFFF);
            o.addProperty("dim", dim);
        }, false);
    }

    /** Servo: the mestre's "area" order. */
    static void receber(JsonObject o) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !o.has("x") || !o.has("raio")) {
            return;
        }
        if (o.has("dim") && !o.get("dim").getAsString().equals(mc.level.dimension().location().toString())) {
            return;
        }
        animar(new Vec3(o.get("x").getAsDouble(), o.get("y").getAsDouble(), o.get("z").getAsDouble()),
                Mth.clamp(o.get("raio").getAsInt(), 1, RAIO_MAX), o.has("cor") ? o.get("cor").getAsInt() : 0x5AA9FF);
    }

    private static void animar(Vec3 c, double raio, int cor) {
        ANEIS.add(new Anel(c, raio, cor));
        IDADES.add(new int[] {0});
    }

    static void tick(Minecraft mc) {
        ClientLevel level = mc.level;
        if (level == null || mc.isPaused()) {
            if (level == null) {
                ANEIS.clear();
                IDADES.clear();
            }
            return;
        }
        Iterator<Anel> it = ANEIS.iterator();
        Iterator<int[]> idades = IDADES.iterator();
        while (it.hasNext()) {
            Anel a = it.next();
            int[] idade = idades.next();
            int i = idade[0]++;
            if (i > EXPANDE + FICA) {
                it.remove();
                idades.remove();
                continue;
            }
            if (i == 0) {
                for (int k = 0; k < 12; k++) {
                    level.addAlwaysVisibleParticle(ParticleTypes.END_ROD, true, a.centro.x, a.centro.y + 0.2, a.centro.z,
                            Math.cos(k * Math.PI / 6) * 0.15, 0.25, Math.sin(k * Math.PI / 6) * 0.15);
                }
            }
            if (i % 2 != 0) {
                continue;
            }
            double t = Math.min(1, i / (double) EXPANDE);
            double r = a.raio * (1 - (1 - t) * (1 - t));
            int n = Mth.clamp((int) (2 * Math.PI * r * 1.6), 16, 200);
            float tamanho = i > EXPANDE ? 1.2f : 1.8f;
            DustParticleOptions po = new DustParticleOptions(a.cor, tamanho);
            for (int k = 0; k < n; k++) {
                double ang = 2 * Math.PI * k / n;
                double x = a.centro.x + Math.cos(ang) * r, z = a.centro.z + Math.sin(ang) * r;
                level.addAlwaysVisibleParticle(po, true, x, chao(level, x, a.centro.y, z), z, 0, 0.02, 0);
            }
        }
    }

    /** The top of the ground near {@code y} at x, z, so the ring follows slopes and steps. */
    private static double chao(ClientLevel level, double x, double y, double z) {
        BlockPos.MutableBlockPos b = new BlockPos.MutableBlockPos();
        int bx = Mth.floor(x), bz = Mth.floor(z), by = Mth.floor(y);
        for (int dy = 3; dy >= -4; dy--) {
            b.set(bx, by + dy - 1, bz);
            boolean solido = !level.getBlockState(b).getCollisionShape(level, b).isEmpty();
            b.set(bx, by + dy, bz);
            if (solido && level.getBlockState(b).getCollisionShape(level, b).isEmpty()) {
                return by + dy + 0.15;
            }
        }
        return y + 0.15;
    }
}
