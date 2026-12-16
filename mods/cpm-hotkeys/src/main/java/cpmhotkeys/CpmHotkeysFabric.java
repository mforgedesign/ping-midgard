package cpmhotkeys;

import net.fabricmc.api.ClientModInitializer;

/** Fabric client entrypoint; the shared start is {@link CpmHotkeys#iniciar()}. */
public final class CpmHotkeysFabric implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        CpmHotkeys.iniciar();
    }
}
