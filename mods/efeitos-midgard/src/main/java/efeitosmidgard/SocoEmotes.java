package efeitosmidgard;


import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

import cpmhotkeys.autoridade.Lancador;
import net.fabricmc.loader.api.entrypoint.PreLaunchEntrypoint;
import org.slf4j.LoggerFactory;

/**
 * preLaunch: copia os socos para a pasta de emotes do jogo, antes de o Emotecraft ler a pasta, como o copiar()
 * da Autoridade fazia quando estavam no mesmo jar. Os demais socos são lidos pelo gancho emoteArquivo.
 */
public final class SocoEmotes implements PreLaunchEntrypoint {
    private static final String[] ARQUIVOS = {"soco_voo.json", "soco_parede.json", "soco_chao.json"};

    @Override
    public void onPreLaunch() {
        Path pasta = Lancador.jogo().resolve("emotes");
        for (String arquivo : ARQUIVOS) {
            Path destino = pasta.resolve(arquivo);
            if (Files.exists(destino)) {
                continue;
            }
            try (InputStream in = SocoEmotes.class.getResourceAsStream("/assets/efeitosmidgard/emotes/" + arquivo)) {
                if (in == null) {
                    continue;
                }
                Files.createDirectories(pasta);
                Files.copy(in, destino);
            } catch (IOException e) {
                LoggerFactory.getLogger("efeitosmidgard").warn("Nao deu para copiar o emote {}", arquivo, e);
            }
        }
    }
}
