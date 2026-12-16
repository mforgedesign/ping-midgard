package efeitosmidgard;

import cpmhotkeys.autoridade.*;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.network.chat.Component;

/**
 * Dev: -Dautoridade.hudteste=<spell list, _ for spaces and & for colours> dresses the player, feeds that list as the
 * server would, a second after the cut starts as a slow server does, and uses the cut and the tentacles, saving the
 * screen and logging when each thing happens. Then the crouch and the aura from the front and the side, the tentacle
 * under a target and the wave, from behind.
 */
final class HudTeste {
    private static final String LISTA = System.getProperty("autoridade.hudteste", "").replace('_', ' ').replace('&', '§');
    private static final int VITIMA = 500, PREPARA = 60, CORTE = 120, LISTA_DEPOIS = 140, FOTO = 175, TENTACULOS = 230, FOTO2 = 250;
    private static final int NOVO_ALVO = 270, EMERGIR = 300, FOTO_SOB = 316, ONDA = 380, ONDA2 = 450;
    private static int t, espera;

    private HudTeste() {}

    static void tick(Minecraft mc) {
        if (!LISTA.isEmpty() && ++espera % 100 == 0) {
            Rede.LOG.info("HudTeste: vivo, tela = {}, overlay = {}, jogador = {}, t = {}", mc.screen, mc.getOverlay(), mc.player != null, t);
        }
        if (LISTA.isEmpty() || mc.player == null || mc.level == null || mc.screen != null) {
            return;
        }
        t++;
        var c = mc.player.connection;
        if (t == PREPARA) {
            c.sendCommand("time set 6000");
            c.sendCommand("gamerule doDaylightCycle false");
            c.sendCommand("item replace entity @s armor.head with minecraft:diamond_helmet[damage=300]");
            c.sendCommand("item replace entity @s armor.chest with minecraft:iron_chestplate[damage=200]");
            c.sendCommand("item replace entity @s armor.legs with minecraft:golden_leggings[damage=100]");
            c.sendCommand("item replace entity @s armor.feet with minecraft:netherite_boots");
            c.sendCommand("item replace entity @s weapon.offhand with minecraft:shield");
            c.sendCommand("item replace entity @s weapon.mainhand with minecraft:netherite_sword");
            c.sendCommand("kill @e[type=armor_stand]");
            c.sendCommand("tp @s ~40 ~ ~ 0 0");
            c.sendCommand("summon villager ~ ~ ~12 {NoAI:1b,Invulnerable:1b,Rotation:[180f,0f]}");
        }
        if (t == CORTE - 3) {
            mc.level.entitiesForRendering().forEach(e -> {
                if (e instanceof net.minecraft.world.entity.npc.Villager) {
                    Corte.travar(mc.player, e.position().add(0, 1, 0));
                }
            });
        }
        if (t == CORTE) {
            Mestre.corteGolpear = true;
            Corte.aplicar();
            Rede.LOG.info("HudTeste: corte pedido, tocando agora = {}", Corte.atual() != null);
        }
        // the cut's own slide, to hold the crouch against
        if (t == CORTE + 14) {
            mc.options.hideGui = true;
            mc.options.fov().set(70);
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        }
        if (t == CORTE + 18) {
            foto(mc, "hud_corte_a.png");
            mc.player.setYRot(mc.player.getYRot() + 75);
        }
        if (t == CORTE + 22) {
            foto(mc, "hud_corte_b.png");
        }
        if (t == CORTE + 30) {
            foto(mc, "hud_corte_c.png");
        }
        if (t == CORTE + 36) {
            foto(mc, "hud_corte_d.png");
            mc.player.setYRot(mc.player.getYRot() - 75);
            mc.options.hideGui = false;
            mc.options.setCameraType(CameraType.FIRST_PERSON);
        }
        if (t >= LISTA_DEPOIS && t % 10 == 0) {
            Skills.actionBar(Component.literal(LISTA));
        }
        if (t == FOTO) {
            foto(mc, "hud_recargas.png");
        }
        if (t == TENTACULOS - 5) {
            mc.options.hideGui = true;
            mc.options.fov().set(110);
            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
        }
        if (t == TENTACULOS) {
            Tentaculos.aplicar();
            var g = Tentaculos.atual();
            Rede.LOG.info("HudTeste: tentaculos pedido, tocando agora = {}, mira presa = {}", g != null, Corte.travado());
            if (g != null) {
                Rede.LOG.info("HudTeste: tentaculos ate {} blocos", String.format("%.1f", g.t.distanceTo(g.a)));
            }
        }
        if (t == FOTO2) {
            foto(mc, "hud_tentaculos.png");
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        }
        if (t == FOTO2 + 4) {
            foto(mc, "hud_kraken_costas.png");
        }
        if (t == NOVO_ALVO) {
            mc.options.hideGui = true;
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            c.sendCommand("kill @e[type=villager]");
            c.sendCommand("tp @s ~ ~ ~ 0 0");
            c.sendCommand("summon villager ~ ~ ~9 {NoAI:1b,Invulnerable:1b,Rotation:[180f,0f]}");
            c.sendCommand("item replace entity @s weapon.offhand with air");
            c.sendCommand("item replace entity @s weapon.mainhand with air");
        }
        if (t == EMERGIR - 3) {
            mc.level.entitiesForRendering().forEach(e -> {
                if (e instanceof net.minecraft.world.entity.npc.Villager) {
                    Rede.LOG.info("HudTeste: aldeao a {}", String.format("%.1f", e.distanceTo(mc.player)));
                    Corte.travar(mc.player, e.position().add(0, 1, 0));
                }
            });
        }
        if (t == EMERGIR) {
            Rede.LOG.info("HudTeste: olhar {} {}, na mira = {}", mc.player.getYRot(), mc.player.getXRot(), Mestre.vivoNaMira());
            Tentaculos.aplicarSob();
            var g = Tentaculos.atual();
            Rede.LOG.info("HudTeste: emergir pedido, modo = {}, mira presa = {}", g != null ? g.modo : null,
                    Tentaculos.travado());
        }
        // the Kraken on its own, as in the reference: from the front, by day and at dusk
        if (t == EMERGIR + 6) {
            mc.options.fov().set(100);
            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
        }
        if (t == EMERGIR + 10) {
            foto(mc, "hud_kraken_dia.png");
            c.sendCommand("time set 13000");
        }
        if (t == EMERGIR + 14) {
            foto(mc, "hud_kraken_noite.png");
            c.sendCommand("time set 6000");
            mc.options.fov().set(110);
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        }
        if (t == FOTO_SOB + 2) {
            foto(mc, "hud_emergir.png");
        }
        if (t == ONDA) {
            mc.options.fov().set(70);
            Tentaculos.aplicarOnda();
            var g = Tentaculos.atual();
            Rede.LOG.info("HudTeste: onda pedida, modo = {}, ate {} blocos", g != null ? g.modo : null,
                    g != null ? String.format("%.1f", g.dist) : "-");
        }
        // the crouch on its own: the wave brings no aura
        if (t == ONDA + 10) {
            foto(mc, "hud_pose_costas.png");
        }
        if (t == ONDA + 11) {
            mc.player.setYRot(mc.player.getYRot() + 75);
        }
        if (t == ONDA + 15) {
            foto(mc, "hud_pose_lado.png");
        }
        if (t == ONDA + 16) {
            mc.player.setYRot(mc.player.getYRot() - 150);
        }
        if (t == ONDA + 20) {
            foto(mc, "hud_pose_direita.png");
        }
        if (t == ONDA + 21) {
            mc.player.setYRot(mc.player.getYRot() + 75);
            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
        }
        if (t == ONDA + 25) {
            foto(mc, "hud_pose_frente.png");
        }
        // the wave again, from where it is heading
        if (t == ONDA2) {
            mc.options.fov().set(110);
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            Tentaculos.aplicarOnda();
            c.sendCommand("kill @e[type=villager]");
            c.sendCommand("tp @s ~ ~ ~27 180 0");
        }
        if (t == ONDA2 + 10 || t == ONDA2 + 18 || t == ONDA2 + 26) {
            foto(mc, "hud_onda" + (t - ONDA2) + ".png");
        }
        if (t == ONDA2 + 32) {
            foto(mc, "hud_onda32.png");
            c.sendCommand("summon villager ~ ~ ~5 {NoAI:1b,Invulnerable:1b,Rotation:[180f,0f]}");
        }
        if (t == VITIMA) {
            mc.options.fov().set(70);
            mc.level.entitiesForRendering().forEach(e -> {
                if (e instanceof net.minecraft.world.entity.npc.Villager) {
                    mc.setCameraEntity(e);
                    com.google.gson.JsonObject o = new com.google.gson.JsonObject();
                    o.addProperty("mestre", mc.player.getUUID().toString());
                    o.addProperty("ax", mc.player.getX());
                    o.addProperty("ay", mc.player.getY());
                    o.addProperty("az", mc.player.getZ());
                    o.addProperty("tx", e.getX());
                    o.addProperty("ty", e.getY());
                    o.addProperty("tz", e.getZ());
                    o.addProperty("alvo", e.getUUID().toString());
                    o.addProperty("alvoN", e.getId());
                    Corte.receber(o);
                }
            });
        }
        int conseq = VITIMA + (int) Math.ceil(Corte.T_CONSEQ);
        if (t == conseq + 1) {
            foto(mc, "hud_vitima_a.png");
        }
        if (t == conseq + 4) {
            foto(mc, "hud_vitima_b.png");
        }
        if (t == conseq + 8) {
            foto(mc, "hud_ondafim.png");
            mc.setCameraEntity(mc.player);
        }
    }

    private static void foto(Minecraft mc, String nome) {
        Screenshot.grab(mc.gameDirectory, nome, mc.getMainRenderTarget(), m -> {});
    }
}
