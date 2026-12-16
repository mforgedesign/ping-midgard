package efeitosmidgard.mixin;

import cpmhotkeys.autoridade.*;
import efeitosmidgard.*;

import efeitosmidgard.Orbita;
import efeitosmidgard.Tremor;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.BlockGetter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Moves the view (not the player's rotation): orbits the third-person camera with the mouse under an effect, and
 * shakes it while suspended, scared or backing off.
 */
@Mixin(Camera.class)
public abstract class CameraMixin {
    @Shadow private float eyeHeight;
    @Shadow private float eyeHeightOld;

    @Shadow
    public abstract float getYRot();

    @Shadow
    public abstract float getXRot();

    @Shadow
    protected abstract void setRotation(float yRot, float xRot);

    @Shadow
    protected abstract void setPosition(double x, double y, double z);

    @Shadow
    protected abstract void move(float zoom, float dy, float dx);

    @Shadow
    protected abstract float getMaxZoom(float maxZoom);

    @Inject(method = "setup", at = @At("TAIL"))
    private void cpmhotkeys$mover(BlockGetter level, Entity entity, boolean detached, boolean mirrored, float partialTick,
            CallbackInfo ci) {
        double[] teste = efeitosmidgard.CorteTeste.camera(partialTick);
        if (teste != null) {
            setPosition(teste[0], teste[1], teste[2]);
            setRotation((float) teste[3], (float) teste[4]);
            return;
        }
        double[] cena = efeitosmidgard.Corte.cinema(partialTick);
        if (cena != null && detached) {
            setPosition(cena[0], cena[1], cena[2]);
            setRotation((float) cena[3], (float) cena[4]);
            return;
        }
        if (!detached) {
            net.minecraft.world.phys.Vec3 o = efeitosmidgard.Corte.olhos(partialTick);
            if (o != null) {
                net.minecraft.world.phys.Vec3 c = ((Camera) (Object) this).getPosition();
                setPosition(c.x + o.x, c.y + o.y, c.z + o.z);
            }
        }
        float posar = efeitosmidgard.Posar.camYaw();
        if (detached && !Float.isNaN(posar) && entity instanceof LivingEntity corpo) {
            // dev shots (-Dautoridade.posar): a close orbit around the body, looking slightly down
            setRotation(Mth.rotLerp(partialTick, corpo.yBodyRotO, corpo.yBodyRot) + posar, 12f);
            setPosition(Mth.lerp(partialTick, entity.xo, entity.getX()), Mth.lerp(partialTick, entity.yo, entity.getY()) + 0.8,
                    Mth.lerp(partialTick, entity.zo, entity.getZ()));
            move(-2.6f, 0, 0);
            return;
        }
        if (detached && Orbita.livre(Minecraft.getInstance())) {
            // redo vanilla's third-person placement from the turned angles: back from the eyes, stopped by walls
            setRotation(getYRot() + Orbita.yaw(), getXRot() + Orbita.pitch(getXRot()));
            setPosition(Mth.lerp(partialTick, entity.xo, entity.getX()),
                    Mth.lerp(partialTick, entity.yo, entity.getY()) + Mth.lerp(partialTick, eyeHeightOld, eyeHeight),
                    Mth.lerp(partialTick, entity.zo, entity.getZ()));
            float escala = entity instanceof LivingEntity vivo ? vivo.getScale() : 1;
            move(-getMaxZoom(4 * escala), 0, 0);
        } else if (!Orbita.livre(Minecraft.getInstance())) {
            Orbita.zerar();
        }
        float a = Tremor.amplitude();
        if (a > 0) {
            double s = System.nanoTime() / 1e9;
            setRotation(getYRot() + a * Tremor.yaw(s), getXRot() + a * Tremor.pitch(s));
        }
        float chute = efeitosmidgard.Corte.chute();
        if (chute != 0) {
            setRotation(getYRot(), getXRot() + chute);
        }
    }
}
