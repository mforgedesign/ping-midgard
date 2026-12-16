package cpmhotkeys;

import java.util.List;
import java.util.Set;

import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/**
 * Limb bends are drawn only where playerAnimator computes them and bendy-lib (which would draw them too) is absent.
 * The CPM-side mixins also need CPM.
 */
public final class BendMixinPlugin implements IMixinConfigPlugin {
    private static final boolean BEND = Lancador.carregado("playeranimator") && !Lancador.carregado("bendy-lib")
            && !Boolean.getBoolean("cpmhotkeys.semdobra");   // off switch, for comparing
    private static final boolean CPM = Lancador.carregado("cpm");

    @Override
    public void onLoad(String mixinPackage) {}

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        return BEND && (!mixinClassName.contains(".bendcpm.") || CPM);
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {}

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {}

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {}
}
