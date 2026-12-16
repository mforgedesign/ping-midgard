package combatemidgard;

import net.fabricmc.api.ClientModInitializer;

/** The client entrypoint: the combat keys and state, and the hooks that Autoridade do Mar calls (Ganchos). */
public final class CombateFabric implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        Combate.iniciar();
        CombateTeste.iniciar(); // so com -Dcombate.teste=1
    }
}
