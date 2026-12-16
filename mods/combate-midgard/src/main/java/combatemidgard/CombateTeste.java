package combatemidgard;

import com.mojang.blaze3d.platform.NativeImage;
import cpmhotkeys.autoridade.Plataforma;
import java.io.File;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;

/**
 * Teste escondido, so ligado com -Dcombate.teste=1 (padrao: desligado). Dez segundos depois de entrar no mundo abre a tela de
 * Combate e tira um print; depois tenta a tela Ensinar (so se o botao dela aparece, ou seja, se podeEnsinar) e tira outro.
 * Os prints vao para run/screenshots como teste-combate.png e teste-ensinar.png. Nao mexe na logica do mod.
 */
final class CombateTeste {
    private static final int ESPERA_MUNDO = 200; // ticks (10 s) depois de entrar no mundo
    private static final int ESPERA_TELA = 20;   // ticks para a tela desenhar antes do print

    private static int espera;
    private static int fase; // 0 esperando mundo, 1 Combate aberta, 2 Ensinar aberta, 3 fim

    private CombateTeste() {}

    static void iniciar() {
        String ligado = System.getProperty("combate.teste");
        if (ligado == null || !(ligado.equals("1") || ligado.equalsIgnoreCase("true"))) {
            return;
        }
        Plataforma.fimTick(CombateTeste::tick);
    }

    private static void tick(Minecraft mc) {
        if (fase == 3 || mc.level == null || mc.player == null) {
            return;
        }
        espera++;
        switch (fase) {
            case 0 -> {
                if (espera < ESPERA_MUNDO) {
                    return;
                }
                System.out.println("[CombateTeste] abrindo a tela de Combate");
                mc.setScreen(new CombateScreen());
                fase = 1;
                espera = 0;
            }
            case 1 -> {
                if (espera < ESPERA_TELA) {
                    return;
                }
                tirar(mc, "teste-combate.png");
                if (!Cartas.podeEnsinar()) {
                    System.out.println("[CombateTeste] botao Ensinar oculto (podeEnsinar=false): tela Ensinar nao aberta");
                    fase = 3;
                    return;
                }
                System.out.println("[CombateTeste] abrindo a tela Ensinar");
                mc.setScreen(new EnsinarScreen(mc.screen));
                fase = 2;
                espera = 0;
            }
            case 2 -> {
                if (espera < ESPERA_TELA) {
                    return;
                }
                tirar(mc, "teste-ensinar.png");
                fase = 3;
            }
            default -> { }
        }
    }

    private static void tirar(Minecraft mc, String nome) {
        try {
            File pasta = new File(mc.gameDirectory, "screenshots");
            pasta.mkdirs();
            try (NativeImage img = Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
                img.writeToFile(new File(pasta, nome));
            }
            System.out.println("[CombateTeste] print salvo: " + new File(pasta, nome).getAbsolutePath());
        } catch (Exception e) {
            System.out.println("[CombateTeste] falha ao tirar print " + nome + ": " + e);
        }
    }
}
