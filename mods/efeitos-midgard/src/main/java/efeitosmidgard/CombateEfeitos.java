package efeitosmidgard;

import cpmhotkeys.autoridade.*;

import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * The sound and the look of each strike of an Ataque épico, on the tick the limb lands (golpes.json). Every strike
 * cuts the air; one that reaches a creature in front of the player, or else the block he looks at, also lands there.
 * Only a look, like the blows: each client works it out by itself, and the real hit stays the vanilla one. All the
 * sounds and particles are Minecraft's own, nothing comes from Epic Fight or Weapons of Miracles.
 */
final class CombateEfeitos {
    /** How far a strike reaches a creature (to the near side of its box) and a block. */
    private static final double ALCANCE = 3.5, ALCANCE_BLOCO = 3;
    /** The least cosine between where the player faces and the creature: about 70 degrees to either side. */
    private static final double FRENTE = 0.35;
    private static final boolean LOG = Boolean.getBoolean("autoridade.efeitos");
    private static final RandomSource SORTE = RandomSource.create();

    private CombateEfeitos() {}

    /** Strike of blow {@code nome} by limb {@code membro} (R, L hands, r, l feet; 0 unknown). */
    static void batida(AbstractClientPlayer p, String nome, char membro) {
        Level l = p.level();
        int fim = nome.indexOf('_');
        String arma = fim < 0 ? nome : nome.substring(0, fim);
        boolean forte = nome.equals("maos_forte"), pe = membro == 'r' || membro == 'l';
        ar(l, p, arma, pe);
        Vec3 frente = Vec3.directionFromRotation(0, p.getYRot());
        LivingEntity alvo = alvo(l, p, frente);
        String onde = "ar";
        if (alvo != null) {
            onde = alvo.getType().toShortString();
            carne(l, ponto(p, alvo, pe), arma, forte, pe, frente);
        } else {
            Vec3 olho = p.getEyePosition();
            BlockHitResult r = l.clip(new ClipContext(olho, olho.add(p.getViewVector(1).scale(ALCANCE_BLOCO)),
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
            if (r.getType() == HitResult.Type.BLOCK) {
                onde = "bloco";
                bloco(l, r.getBlockPos(), r.getLocation(), forte);
            }
        }
        if (LOG) {
            Rede.LOG.info("EFEITO {} membro={} em={}", nome, membro == 0 ? '-' : membro, onde);
        }
    }

    /** The swing through the air: a blade's, a spear's, or a fist's and foot's lighter one. */
    private static void ar(Level l, AbstractClientPlayer p, String arma, boolean pe) {
        float v = 0.9f + SORTE.nextFloat() * 0.2f;
        switch (arma) {
            case "espada" -> som(l, p.position(), SoundEvents.PLAYER_ATTACK_SWEEP, 0.6f, 1.15f * v);
            case "katana" -> som(l, p.position(), SoundEvents.PLAYER_ATTACK_SWEEP, 0.6f, 1.4f * v);
            case "machado" -> som(l, p.position(), SoundEvents.PLAYER_ATTACK_SWEEP, 0.7f, 0.75f * v);
            case "lanca" -> som(l, p.position(), SoundEvents.TRIDENT_THROW.value(), 0.45f, 1.3f * v);
            default -> som(l, p.position(), SoundEvents.PLAYER_ATTACK_NODAMAGE, 0.7f, (pe ? 1.0f : 1.3f) * v);
        }
    }

    /** The nearest creature in front of p and within reach, or null. */
    private static LivingEntity alvo(Level l, AbstractClientPlayer p, Vec3 frente) {
        LivingEntity melhor = null;
        double perto = Double.MAX_VALUE;
        for (LivingEntity e : l.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(ALCANCE + 2))) {
            if (e == p || !e.isAlive() || e.isSpectator() || !e.isPickable()) {
                continue;
            }
            Vec3 d = e.position().subtract(p.position()).multiply(1, 0, 1);
            double dist = d.length() - e.getBbWidth() / 2;
            if (dist < ALCANCE && dist < perto && (d.length() < 0.01 || d.normalize().dot(frente) >= FRENTE)) {
                melhor = e;
                perto = dist;
            }
        }
        return melhor;
    }

    /** Where the strike lands on the creature: its side facing p, a kick lower than a punch. */
    private static Vec3 ponto(AbstractClientPlayer p, LivingEntity e, boolean pe) {
        AABB b = e.getBoundingBox();
        Vec3 d = p.position().subtract(e.position()).multiply(1, 0, 1);
        Vec3 lado = d.lengthSqr() < 0.01 ? Vec3.ZERO : d.normalize().scale(e.getBbWidth() / 2);
        return new Vec3(e.getX() + lado.x, b.minY + b.getYsize() * (pe ? 0.35 : 0.65), e.getZ() + lado.z);
    }

    private static void carne(Level l, Vec3 q, String arma, boolean forte, boolean pe, Vec3 frente) {
        float v = 0.9f + SORTE.nextFloat() * 0.2f;
        boolean lamina = arma.equals("espada") || arma.equals("katana") || arma.equals("machado");
        if (forte) {
            som(l, q, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1, 0.8f * v);
            som(l, q, SoundEvents.PLAYER_ATTACK_CRIT, 0.8f, 0.7f * v);
        } else if (arma.equals("lanca")) {
            som(l, q, SoundEvents.TRIDENT_HIT, 0.8f, v);
        } else {
            som(l, q, SoundEvents.PLAYER_ATTACK_STRONG, 0.9f, (pe ? 0.8f : 1) * v);
        }
        if (lamina) {
            l.addParticle(ParticleTypes.SWEEP_ATTACK, q.x, q.y, q.z, 0, 0, 0);
        }
        faiscas(l, ParticleTypes.CRIT, q, frente, forte ? 18 : 8, 0.4);
        if (arma.equals("lanca")) {
            faiscas(l, ParticleTypes.ENCHANTED_HIT, q, frente, 6, 0.3);
        } else if (pe) {
            faiscas(l, ParticleTypes.POOF, q, frente, 3, 0.08);
        }
    }

    private static void bloco(Level l, BlockPos pos, Vec3 q, boolean forte) {
        BlockState s = l.getBlockState(pos);
        som(l, q, s.getSoundType().getHitSound(), 0.6f, 0.8f + SORTE.nextFloat() * 0.3f);
        faiscas(l, new BlockParticleOption(ParticleTypes.BLOCK, s), q, Vec3.ZERO, forte ? 14 : 6, 0.15);
    }

    /** n particles thrown out of q, leaning the way the strike goes. */
    private static void faiscas(Level l, ParticleOptions o, Vec3 q, Vec3 frente, int n, double forca) {
        for (int i = 0; i < n; i++) {
            l.addParticle(o, q.x, q.y, q.z, (SORTE.nextDouble() - 0.5 + frente.x * 0.5) * forca,
                    (SORTE.nextDouble() - 0.3) * forca, (SORTE.nextDouble() - 0.5 + frente.z * 0.5) * forca);
        }
    }

    private static void som(Level l, Vec3 q, SoundEvent s, float volume, float tom) {
        l.playLocalSound(q.x, q.y, q.z, s, SoundSource.PLAYERS, volume, tom, false);
    }
}
