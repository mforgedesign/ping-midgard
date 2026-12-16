package efeitosmidgard;

import cpmhotkeys.autoridade.*;

import net.minecraft.client.Minecraft;

/** Dev only (-Dautoridade.mirateste=true): a hitbox-only, an invisible-stand and a bones-only "custom mob" ahead; logs what the crosshair takes. */
final class MiraTeste {
    private static final boolean LIGADO = Boolean.getBoolean("autoridade.mirateste");
    private static final String[] CASOS = {
        "summon interaction ~ ~ ~5 {width:1.2f,height:2f}",
        "summon armor_stand ~ ~ ~5 {Invisible:1b,NoGravity:1b}",
        "summon item_display ~ ~ ~5 {item:{id:\"minecraft:stone\"},transformation:{translation:[0f,1f,0f],left_rotation:[0f,0f,0f,1f],right_rotation:[0f,0f,0f,1f],scale:[1f,1f,1f]}}",
        "summon text_display ~ ~2 ~5 {text:'\"nome\"'}",
    };
    private static int t = -200;

    private MiraTeste() {}

    static void tick(Minecraft mc) {
        if (!LIGADO || mc.player == null || t > CASOS.length * 40) {
            return;
        }
        if (mc.screen != null) {
            mc.setScreen(null);
        }
        t++;
        if (t < 0) {
            return;
        }
        var c = mc.player.connection;
        int caso = t / 40, f = t % 40;
        if (t == 0) {
            c.sendCommand("tp @s ~ ~ ~ 0 0");
        }
        if (caso >= CASOS.length) {
            Rede.LOG.info("MiraTeste: fim");
            return;
        }
        if (f == 1) {
            c.sendCommand("kill @e[type=!player]");
        } else if (f == 5) {
            c.sendCommand(CASOS[caso]);
        } else if (f == 30) {
            mc.player.setXRot(8);
            Rede.LOG.info("MiraTeste: caso {} -> {}", caso, Mestre.vivoNaMira());
        }
    }
}
