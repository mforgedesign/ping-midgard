package efeitosmidgard;

import cpmhotkeys.autoridade.*;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.Vec3;

/**
 * Dev only (-Dautoridade.corte=1:lado,5:lado,10:lado,5:primeira): for each take, an armor stand that many blocks
 * ahead, the Corte on it, a lightning bolt summoned on it at the consequence (it must not be seen or heard), and a
 * frame saved every half tick of the cut's clock to run/screenshots/corte_<take>_NNN.png.
 */
public final class CorteTeste {
    private static final String[] TAKES = System.getProperty("autoridade.corte", "").isEmpty() ? new String[0]
            : System.getProperty("autoridade.corte").split(",");
    /** Half a tick per frame (40 fps is real time); the emote runs on real ticks, so a whole one there (20 fps). */
    private static final double PASSO = Corte.SO_EMOTE ? 1 : 0.5;
    /** -Dautoridade.teste.tentaculos=true: the takes run Tentaculos instead. */
    private static final boolean TENT = Boolean.getBoolean("autoridade.teste.tentaculos");
    /** -Dautoridade.teste.solar=true: the takes run the Solar Punch instead. */
    private static final boolean SOLAR = Boolean.getBoolean("autoridade.teste.solar");
    private static int i, t = -200, quadro;
    private static Entity alvo;
    private static boolean raio, raioDepois;
    private static double[] cam;

    private CorteTeste() {}

    /** The fixed side camera of the take running now, or null. */
    public static double[] camera(float pt) {
        return cam;
    }

    static void tick(Minecraft mc) {
        if (TAKES.length == 0 || mc.player == null || i >= TAKES.length) {
            return;
        }
        if (mc.screen != null) {
            mc.setScreen(null);
        }
        t++;
        if (t < 0) {
            return;
        }
        String[] take = TAKES[i].split(":");
        double d = Double.parseDouble(take[0]);
        String modo = take.length < 2 ? "lado" : take[1];
        boolean lado = !modo.equals("primeira");
        String nome = (TENT ? "tent_" : SOLAR ? "solar_" : "") + take[0] + (modo.equals("lado") ? "" : "_" + modo);
        Vec3 p = mc.player.position();
        if (t == 0) {
            mc.options.hideGui = true;
            mc.options.setCameraType(lado ? CameraType.THIRD_PERSON_BACK : CameraType.FIRST_PERSON);
            var c = mc.player.connection;
            c.sendCommand("time set 6000");
            c.sendCommand("weather clear");
            c.sendCommand("gamerule doDaylightCycle false");
            c.sendCommand("kill @e[type=armor_stand]");
            c.sendCommand("item replace entity @s weapon.mainhand with "
                    + System.getProperty("autoridade.corteitem", "minecraft:netherite_sword"));
            c.sendCommand("gamerule doFireTick false");
            for (String slot : new String[] {"head", "chest", "legs", "feet"}) {
                c.sendCommand("item replace entity @s armor." + slot + " with air");
            }
            c.sendCommand("tp @s ~40 ~ ~ 0 0");
            c.sendCommand(String.format(java.util.Locale.ROOT,
                    "summon armor_stand ~ ~ ~%.2f {Rotation:[180f,0f],ShowArms:1b,Invulnerable:1b,NoGravity:0b}", d));
            alvo = null;
            cam = null;
        } else if (t == 30) {
            for (Entity e : mc.level.entitiesForRendering()) {
                if (e instanceof ArmorStand && e.distanceTo(mc.player) < d + 2) {
                    alvo = e;
                }
            }
            if (alvo == null) {
                Rede.LOG.warn("CorteTeste: sem alvo");
                proximo();
                return;
            }
            if (lado) {
                // to the side of the path, far enough to see both ends
                Vec3 meio = p.add(alvo.position()).scale(0.5);
                double longe = Math.max(4.0, d * 0.6 + 2.5);
                Vec3 olho = meio.add(longe, 1.6, 0), foco = meio.add(0, 0.9, 0);
                if (modo.equals("perto")) {
                    olho = p.add(3.2, 0.9, 0.3);
                    foco = p.add(0, 0.6, 0);
                } else if (modo.equals("longe")) {
                    olho = p.add(17, 6, 11);
                    foco = p.add(0, 4, 1);
                } else if (modo.equals("costas")) {
                    olho = p.add(0, 2.4, -4);
                    foco = p.add(0, 1.4, 2);
                } else if (modo.equals("alvo")) {
                    olho = alvo.position().add(2.8, 1.0, -0.9);
                    foco = alvo.position().add(0, 0.8, -0.9);
                } else if (modo.equals("alvo2")) {
                    olho = alvo.position().add(-2.0, 1.2, -3.0);
                    foco = alvo.position().add(0, 0.8, -0.9);
                } else if (modo.equals("medio")) {
                    // wide shot, a little above: the whole move from caster to target in frame
                    olho = meio.add(d * 0.9 + 6, 4.5, d * 0.5 + 3);
                    foco = meio.add(0, 1.2, 0);
                } else if (modo.equals("alto")) {
                    olho = meio.add(-(d * 0.6 + 5), d * 0.5 + 6, -(d * 0.3 + 2));
                    foco = meio.add(0, 0.8, 0);
                } else if (modo.equals("quina")) {
                    // corner shot, about 5 blocks off the middle of the move, a little above
                    olho = meio.add(3.5, 1.8, -3.5);
                    foco = meio.add(0, 0.9, 0);
                } else if (modo.equals("frente")) {
                    olho = p.add(0.8, 1.0, 3.2);
                    foco = p.add(0, 0.6, 0);
                }
                Vec3 para = foco.subtract(olho);
                double yaw = Math.toDegrees(Math.atan2(para.z, para.x)) - 90;
                double pitch = -Math.toDegrees(Math.atan2(para.y, Math.hypot(para.x, para.z)));
                cam = new double[] {olho.x, olho.y, olho.z, yaw, pitch};
            }
        } else if (t == 40) {
            Corte.relogio = 0;
            quadro = 0;
            raio = raioDepois = false;
            if (TENT) {
                Tentaculos.testar(alvo);
            } else if (SOLAR) {
                Solar.testar(alvo);
            } else {
                Corte.testar(alvo);
            }
        } else if (t > 40) {
            Object g = TENT ? Tentaculos.atual() : Corte.atual();
            double tempo = Corte.relogio;
            if (!TENT && !SOLAR && !raio && tempo >= Corte.T_CONSEQ) {
                raio = true;
                Vec3 a = alvo.position();
                mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "summon lightning_bolt %.2f %.2f %.2f",
                        a.x, a.y, a.z));
                Rede.LOG.info("CorteTeste: raio em t={}", tempo);
            }
            Screenshot.grab(mc.gameDirectory, String.format("corte_%s_%03d.png", nome, quadro++),
                    mc.getMainRenderTarget(), c -> {});
            Corte.relogio += PASSO;
            if (g == null && tempo > (TENT ? 8 : Corte.T_FIM + 4)) {
                if (!raioDepois) {
                    raioDepois = true;
                    Rede.LOG.info("CorteTeste: semRaios={} no fim", Corte.semRaios());
                }
                proximo();
            }
        }
    }

    private static void proximo() {
        Corte.relogio = Double.NaN;
        cam = null;
        i++;
        t = -40;
        if (i >= TAKES.length) {
            Rede.LOG.info("CorteTeste: fim");
        }
    }
}
