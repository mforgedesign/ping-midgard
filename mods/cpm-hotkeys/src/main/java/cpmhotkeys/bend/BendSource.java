package cpmhotkeys.bend;

import dev.kosmx.playerAnim.core.util.Pair;
import dev.kosmx.playerAnim.impl.IPlayerAnimationState;
import dev.kosmx.playerAnim.impl.animation.AnimationApplier;
import dev.kosmx.playerAnim.api.PartKey;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.renderer.entity.state.PlayerRenderState;

/** The playerAnimator side: only loaded when playerAnimator is installed. */
public final class BendSource {
    private BendSource() {}

    public static void read(PlayerModel model, boolean slim, PlayerRenderState state) {
        Bend.begin();
        if (!(state instanceof IPlayerAnimationState s)) return;
        AnimationApplier anim = s.playerAnimator$getAnimationApplier();
        if (anim == null || !anim.isActive()) return;

        // Torso first: head and arms need to know whether they ride along.
        Pair<Float, Float> t = anim.getBend(PartKey.TORSO);
        Bend.torso(model.body, t.getLeft(), t.getRight());

        float armW = slim ? 3f : 4f;
        Pair<Float, Float> b = anim.getBend(PartKey.RIGHT_ARM);
        Bend.limb(model.rightArm, b.getLeft(), b.getRight(), -armW + 1f, -2, -2, 1f, 10, 2, true);
        b = anim.getBend(PartKey.LEFT_ARM);
        Bend.limb(model.leftArm, b.getLeft(), b.getRight(), -1f, -2, -2, armW - 1f, 10, 2, true);
        b = anim.getBend(PartKey.RIGHT_LEG);
        Bend.limb(model.rightLeg, b.getLeft(), b.getRight(), -2, 0, -2, 2, 12, 2, false);
        b = anim.getBend(PartKey.LEFT_LEG);
        Bend.limb(model.leftLeg, b.getLeft(), b.getRight(), -2, 0, -2, 2, 12, 2, false);
        Bend.upper(model.head);
        Bend.upper(model.rightArm);
        Bend.upper(model.leftArm);
        Bend.lembrar(model.head, model.body, model.rightArm, model.leftArm, model.rightLeg, model.leftLeg);
        // Outer layers are children in vanilla (drawn inside their parent, already bent) but CPM may draw them
        // on their own: give them the parent's bend without a second torso turn.
        Bend.child(model.rightArm, model.rightSleeve);
        Bend.child(model.leftArm, model.leftSleeve);
        Bend.child(model.rightLeg, model.rightPants);
        Bend.child(model.leftLeg, model.leftPants);
        Bend.child(model.body, model.jacket);
    }
}
