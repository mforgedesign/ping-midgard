package pingmidgard;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;

import java.nio.file.Path;

/**
 * O pouco que depende do loader nos arquivos comuns. O port NeoForge (pport/neoforge/ping) tem
 * uma classe com o mesmo nome e os mesmos métodos; os outros .java são os mesmos nos dois.
 */
final class Plataforma {
    private Plataforma() { }

    static Path config() { return FabricLoader.getInstance().getConfigDir(); }

    /** Tecla atribuída agora ao atalho (a que o jogador escolheu nos Controles). */
    static InputConstants.Key tecla(KeyMapping k) { return KeyBindingHelper.getBoundKeyOf(k); }
}
