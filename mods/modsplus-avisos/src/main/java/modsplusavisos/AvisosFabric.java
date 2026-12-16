package modsplusavisos;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;

/** Entrada Fabric: liga os eventos do Fabric à lógica comum (Avisos, Janela). */
public final class AvisosFabric implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ClientLifecycleEvents.CLIENT_STOPPING.register(Janela::salvar);
        ClientLifecycleEvents.CLIENT_STARTED.register(Janela::restaurar);
        Avisos.iniciar();
        ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
            Avisos.telaIniciada(screen, Screens.getButtons(screen)::add);
            ScreenEvents.afterTick(screen).register(Avisos::telaTick);
        });
    }
}
