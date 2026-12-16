package miniaturacpm;

import java.util.concurrent.CompletableFuture;

import com.mojang.authlib.GameProfile;
import com.tom.cpm.client.CustomPlayerModelsClient;
import com.tom.cpm.client.PlayerProfile;
import com.tom.cpm.shared.config.Player;
import com.tom.cpm.shared.definition.ModelDefinition;
import com.tom.cpm.shared.definition.ModelDefinition.ModelLoadingState;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.player.AbstractClientPlayer;

/**
 * Reads the actual loaded CPM model state directly from CPM's live ModelDefinitionLoader
 * (never from ModConfig's selectedModel string), avoiding any desync with model selection.
 */
public final class CpmStateReader {
    private static final boolean CPM_LOADED = FabricLoader.getInstance().isModLoaded("cpm");

    public enum Status {
        NO_CPM("status.miniaturacpm.no_cpm", 0xFF8C9BA5),
        DISABLED("status.miniaturacpm.disabled", 0xFF8C9BA5),
        VANILLA("status.miniaturacpm.vanilla", 0xFF9AA7B0),
        LOADING("status.miniaturacpm.loading", 0xFFFFC845),
        CPM_MODEL("status.miniaturacpm.cpm_model", 0xFF47D1A6),
        FORCED("status.miniaturacpm.forced", 0xFF56B4E9),
        BLOCKED("status.miniaturacpm.blocked", 0xFFE5534B),
        ERROR("status.miniaturacpm.error", 0xFFE5534B);

        public final String translationKey;
        public final int dotColor;

        Status(String translationKey, int dotColor) {
            this.translationKey = translationKey;
            this.dotColor = dotColor;
        }
    }

    private CpmStateReader() {}

    public static Status read(AbstractClientPlayer mcPlayer) {
        if (!CPM_LOADED || mcPlayer == null) {
            return CPM_LOADED ? Status.VANILLA : Status.NO_CPM;
        }
        return Impl.read(mcPlayer);
    }

    /** Isolated inner class so CPM types are only resolved when the cpm mod is present. */
    private static final class Impl {
        static Status read(AbstractClientPlayer mcPlayer) {
            if (CustomPlayerModelsClient.mc == null) {
                return Status.VANILLA;
            }
            if (!Player.isEnableRendering()) {
                return Status.DISABLED;
            }
            GameProfile profile = PlayerProfile.getPlayerProfile(mcPlayer);
            if (profile == null) {
                return Status.VANILLA;
            }
            Player<?> cpmPlayer = CustomPlayerModelsClient.mc.getDefinitionLoader().getLoadedPlayer(profile);
            if (cpmPlayer == null) {
                return Status.LOADING;
            }
            CompletableFuture<ModelDefinition> future = cpmPlayer.getDefinitionFuture();
            if (future != null && !future.isDone()) {
                return Status.LOADING;
            }
            ModelDefinition def = cpmPlayer.getModelDefinition0();
            if (def == null) {
                return Status.VANILLA;
            }
            ModelLoadingState state = def.getResolveState();
            if (state == ModelLoadingState.NEW || state == ModelLoadingState.RESOLVING) {
                return Status.LOADING;
            }
            if (state == ModelLoadingState.SAFETY_BLOCKED) {
                return Status.BLOCKED;
            }
            if (state == ModelLoadingState.ERRORRED) {
                return Status.ERROR;
            }
            if (state == ModelLoadingState.LOADED && def.doRender()) {
                return cpmPlayer.forcedSkin ? Status.FORCED : Status.CPM_MODEL;
            }
            return Status.VANILLA;
        }
    }
}
