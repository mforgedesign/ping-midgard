package cpmhotkeys.mixin;

import java.util.Map;

import com.mojang.blaze3d.platform.InputConstants;
import cpmhotkeys.CpmHotkeys;
import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Vanilla maps each key to a single binding, so of two bindings on the same key (e.g. sneak and voice chat's
 * whisper) only one ever works. Hand keys taken by our hotkeys back to another binding (the hotkeys read their key
 * from GLFW and don't need the map), and pass each key event on to every other binding on that key.
 */
@Mixin(KeyMapping.class)
public abstract class KeyBindingMixin {
    @Shadow @Final private static Map<String, KeyMapping> ALL;
    @Shadow @Final private static Map<InputConstants.Key, KeyMapping> MAP;
    @Shadow private InputConstants.Key key;
    @Shadow private int clickCount;

    @Inject(method = "resetMapping", at = @At("TAIL"))
    private static void cpmhotkeys$keepOtherBindings(CallbackInfo ci) {
        for (KeyMapping binding : ALL.values()) {
            if (CpmHotkeys.BINDINGS.contains(binding)) {
                continue;
            }
            InputConstants.Key key = ((KeyBindingMixin) (Object) binding).key;
            if (CpmHotkeys.BINDINGS.contains(MAP.get(key))) {
                MAP.put(key, binding);
            }
        }
    }

    /** set: vanilla only updates the binding the map points to. */
    @Inject(method = "set", at = @At("TAIL"))
    private static void cpmhotkeys$pressSharedBindings(InputConstants.Key key, boolean pressed, CallbackInfo ci) {
        for (KeyMapping binding : ALL.values()) {
            if (sharesKey(binding, key)) {
                binding.setDown(pressed);
            }
        }
    }

    /** click: vanilla only counts the press for the binding the map points to. */
    @Inject(method = "click", at = @At("TAIL"))
    private static void cpmhotkeys$countSharedBindings(InputConstants.Key key, CallbackInfo ci) {
        for (KeyMapping binding : ALL.values()) {
            if (sharesKey(binding, key)) {
                ((KeyBindingMixin) (Object) binding).clickCount++;
            }
        }
    }

    /** True for a binding on {@code key} other than the one vanilla already handled (and other than our hotkeys). */
    private static boolean sharesKey(KeyMapping binding, InputConstants.Key key) {
        // unknown keys (unmapped keyboard keys) would otherwise press every unbound binding
        return !key.equals(InputConstants.UNKNOWN) && binding != MAP.get(key)
                && !CpmHotkeys.BINDINGS.contains(binding) && key.equals(((KeyBindingMixin) (Object) binding).key);
    }
}
