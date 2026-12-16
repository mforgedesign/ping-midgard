package efeitosmidgard;

import cpmhotkeys.autoridade.*;
import cpmhotkeys.autoridade.api.Ganchos;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;

/**
 * Dev only (-Dautoridade.posar=a.json,b.json): plays each emote and screenshots it from behind and from the front,
 * to check how the poses read on the model.
 */
public final class Posar {
    private static final String[] LISTA = System.getProperty("autoridade.posar", "").isEmpty() ? new String[0]
            : System.getProperty("autoridade.posar").split(",");
    private static int t, i;

    private Posar() {}

    /** Dev only (-Dautoridade.golpes=espada_1,lanca_2): plays each attack and shoots it every other tick. */
    private static final String[] GOLPES = System.getProperty("autoridade.golpes", "").isEmpty() ? new String[0]
            : System.getProperty("autoridade.golpes").split(",");
    private static final float GOLPE_ANG = Float.parseFloat(System.getProperty("autoridade.golpeang", "135"));
    private static int duracao;

    static void init() {
        if (LISTA.length > 0 || GOLPES.length > 0 || PAINEL || CLIQUES.length > 0) {
            cpmhotkeys.autoridade.Plataforma.fimTick(Posar::tick);
        }
    }

    /** Camera angles around the body (0 = behind) for the close-up shots; NaN = normal camera. */
    private static final float[] ANGULOS = {180f, 90f, 135f, 45f, 270f};
    private static final String[] NOMES = {"frente", "lado", "tresquartos", "costas34", "outrolado"};
    private static float camYaw = Float.NaN;
    private static final int TICK = Integer.getInteger("autoridade.posartick", 40);

    /** Dev camera for the shots: yaw relative to the body, or NaN when not shooting. */
    public static float camYaw() {
        return camYaw;
    }

    private static void golpes(Minecraft mc) {
        if (mc.player == null || i >= GOLPES.length) {
            camYaw = Float.NaN;
            return;
        }
        t++;
        int fase = t - 100;
        if (fase < 0) {
            return;
        }
        String nome = GOLPES[i];
        if (mc.screen != null) {
            mc.setScreen(null);
        }
        if (fase == 0) {
            mc.options.hideGui = true;
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            camYaw = GOLPE_ANG;
            String arma = nome.substring(0, nome.indexOf('_'));
            String item = switch (arma) {
                case "espada" -> "iron_sword";
                case "machado" -> "iron_axe";
                case "lanca" -> "trident";
                case "katana" -> "netherite_sword";
                default -> "air";
            };
            mc.player.connection.sendCommand("item replace entity @s weapon.mainhand with minecraft:" + item);
            // -Dautoridade.alvo=mob: something to hit in front; =chao: looking down at the ground
            String alvo = System.getProperty("autoridade.alvo", "");
            if (alvo.equals("mob")) {
                mc.player.setXRot(0);
                mc.player.connection.sendCommand("kill @e[type=armor_stand]");
                mc.player.connection.sendCommand("execute at @s rotated ~ 0 positioned ^ ^ ^1.8 run summon minecraft:armor_stand");
            } else if (alvo.equals("chao")) {
                mc.player.setXRot(60);
            }
        } else if (fase == 20) {
            duracao = CombateAnim.tocar(mc.player, nome, false) ? CombateAnim.duracao(nome) : 0;
        } else if (fase > 20 && (fase - 20) % 2 == 1) {
            Screenshot.grab(mc.gameDirectory, String.format("golpe_%s_%02d.png", nome, fase - 21),
                    mc.getMainRenderTarget(), c -> {});
            if (fase - 21 >= duracao) {
                i++;
                t = 90;
            }
        }
    }

    /** Dev only (-Dautoridade.painel=true): opens the mestre panel with made-up servos and shoots it. */
    private static final boolean PAINEL = Boolean.getBoolean("autoridade.painel");

    private static void painel(Minecraft mc) {
        if (mc.player == null) {
            return;
        }
        t++;
        if (t == 60) {
            String[][] falsos = {{"COTOVELODEFERRO_2009", "2.7.2", "2.9.0"}, {"DesconhecidoDoMar", "2.8.0", "2.7.5"},
                    {"Ana", "2.10.0", null}, {"OGuardiaoDasMarésProfundas", null, null}};
            for (int k = 0; k < falsos.length; k++) {
                // the list only shows servos in the tab list: the first is this player under a long name, the
                // rest go by this player's name
                java.util.UUID u = k == 0 ? mc.player.getUUID() : new java.util.UUID(7, k);
                Mestre.SERVOS.put(u, k == 0 ? falsos[k][0] : mc.player.getGameProfile().getName());
                if (falsos[k][1] != null) {
                    Mestre.VERSOES.put(u, new Mestre.Versao(falsos[k][1], falsos[k][2]));
                }
                if (k == 2) {
                    Mestre.SERVOS_RP.add(u);
                }
            }
            mc.setScreen(new MestreScreen());
        } else if (t == 90) {
            Screenshot.grab(mc.gameDirectory, "painel_mestre.png", mc.getMainRenderTarget(), c -> {});
        } else if (t == 100) {
            Ganchos.combate.abrirTela(mc);
        } else if (t == 130) {
            Screenshot.grab(mc.gameDirectory, "painel_combate.png", mc.getMainRenderTarget(), c -> {});
        }
    }

    /**
     * Dev only (-Dautoridade.cliques=maos.PES:0,3,3,3|espada:0,6,6): per group, Ataques épicos on with that
     * weapon (and that style), then a swing after each gap of ticks; every tick until the blows end it logs the attack's tick, its
     * speed and how far the player has moved.
     */
    private static final String[] CLIQUES = System.getProperty("autoridade.cliques", "").isEmpty() ? new String[0]
            : System.getProperty("autoridade.cliques").split("[|]");
    private static int[] gaps;
    private static int gi, desde, quieto;
    private static net.minecraft.world.phys.Vec3 origem;

    private static void cliques(Minecraft mc) {
        if (mc.player == null || i >= CLIQUES.length) {
            return;
        }
        t++;
        if (t < 100) {
            return;
        }
        if (t == 100) {
            String[] g = CLIQUES[i].split(":");
            String[] a = g[0].split("[.]");
            Ganchos.combate.testar(a[0], a.length > 1 ? a[1] : null);
            String item = switch (a[0]) {
                case "espada" -> "iron_sword";
                case "machado" -> "iron_axe";
                case "lanca" -> "trident";
                case "katana" -> "netherite_sword";
                default -> "air";
            };
            mc.player.connection.sendCommand("item replace entity @s weapon.mainhand with minecraft:" + item);
            String[] n = g[1].split(",");
            gaps = new int[n.length];
            for (int k = 0; k < n.length; k++) {
                gaps[k] = Integer.parseInt(n[k].trim());
            }
            gi = 0;
            desde = 0;
            quieto = 0;
            return;
        }
        if (t < 130) {
            return;
        }
        if (t == 130) {
            origem = mc.player.position();
            Rede.LOG.info("CLIQUES grupo {}", CLIQUES[i]);
        }
        String clique = "";
        if (gi < gaps.length && desde >= gaps[gi]) {
            Ganchos.combate.cliqueAtaque(mc); // as the real left click: the swing alone is not taken for a blow
            mc.player.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
            Ganchos.combate.fimCliqueAtaque();
            clique = " CLIQUE";
            gi++;
            desde = 0;
        }
        desde++;
        net.minecraft.world.phys.Vec3 d = mc.player.position().subtract(origem);
        Rede.LOG.info("CLIQUES t={} {} andou={}{}", t - 130, CombateAnim.estado(),
                String.format(java.util.Locale.ROOT, "%.2f", Math.hypot(d.x, d.z)), clique);
        quieto = CombateAnim.tocandoAlguem() ? 0 : quieto + 1;
        if (gi >= gaps.length && quieto > 10) {
            i++;
            t = 90;
        }
    }

    private static void tick(Minecraft mc) {
        if (PAINEL) {
            painel(mc);
            return;
        }
        if (GOLPES.length > 0) {
            golpes(mc);
            return;
        }
        if (CLIQUES.length > 0) {
            cliques(mc);
            return;
        }
        if (mc.player == null || i >= LISTA.length) {
            camYaw = Float.NaN;
            return;
        }
        t++;
        int fase = t - 100;
        if (fase < 0) {
            return;
        }
        String nome = LISTA[i].replace(".json", "");
        if (mc.screen != null) {
            mc.setScreen(null);
        }
        int k = (fase - TICK) / 2;
        if (fase == 0) {
            mc.options.hideGui = true;
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            EmotecraftPonte.tocar(LISTA[i]);
        } else if (fase == TICK - 2) {
            camYaw = ANGULOS[0];
        } else if (fase >= TICK && (fase - TICK) % 2 == 0 && k < ANGULOS.length) {
            Screenshot.grab(mc.gameDirectory, "posar_" + nome + "_" + NOMES[k] + ".png", mc.getMainRenderTarget(), c -> {});
            camYaw = k + 1 < ANGULOS.length ? ANGULOS[k + 1] : Float.NaN;
        } else if (fase == TICK + ANGULOS.length * 2 + 2) {
            EmotecraftPonte.parar();
            i++;
            t = 90;
        }
    }
}
