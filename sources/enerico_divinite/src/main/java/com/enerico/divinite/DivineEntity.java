package com.enerico.divinite;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.PushReaction;

import org.joml.Vector3f;

/**
 * La divinité : une entité sans IA, intouchable, qui suit une séquence fixe
 * (descente -> parole -> remontée). Le serveur la déplace, le client lisse le mouvement.
 */
public class DivineEntity extends Entity {
    /** Durée réelle de parole.ogg (39,42 s, mesurée avec ffmpeg). */
    private static final int SPEAK_TICKS = 789;
    /** Durée réelle de cri.ogg (6,21 s) : elle disparaît à la fin du cri. */
    private static final int ASCEND_TICKS = 125;

    // Données synchronisées serveur -> clients, utilisées par le rendu
    private static final EntityDataAccessor<Boolean> LANDED =
            SynchedEntityData.defineId(DivineEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> INVOKER =
            SynchedEntityData.defineId(DivineEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> LEAVING =
            SynchedEntityData.defineId(DivineEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Float> GROUND =
            SynchedEntityData.defineId(DivineEntity.class, EntityDataSerializers.FLOAT);

    /** Portées en blocs : mêmes valeurs que "attenuation_distance" dans sounds.json. */
    private static final float SPEECH_RANGE = 48.0F;
    private static final float SCREAM_RANGE = 160.0F;

    private static final ParticleOptions GOLD =
            new DustParticleOptions(new Vector3f(1.0F, 0.8F, 0.2F), 1.5F);

    /** Les bras s'écartent en une demi-seconde. */
    private static final float ARM_STEP = 0.1F;

    private float arms, previousArms; // 0 = le long du corps, 1 = écartés (client)

    private enum Phase { DESCEND, SPEAK, ASCEND }

    private Phase phase = Phase.DESCEND;
    private int phaseTicks;
    private double landingY;
    private List<Totem.Part> totemParts = List.of();

    // Lissage du mouvement côté client
    private int lerpSteps;
    private double lerpX, lerpY, lerpZ;

    public DivineEntity(EntityType<? extends DivineEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setNoGravity(true);
    }

    /** Appelé par le serveur à l'invocation. */
    public void start(double groundY, double landingY, List<Totem.Part> parts, Entity invoker) {
        this.entityData.set(INVOKER, invoker.getId());
        this.entityData.set(GROUND, (float) groundY);
        this.landingY = landingY;
        this.totemParts = parts;
    }

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel server)) {
            smoothMovement();
            previousArms = arms;
            if (entityData.get(LANDED)) arms = Math.min(1.0F, arms + ARM_STEP);
            spawnParticles();
            return;
        }
        phaseTicks++;
        switch (phase) {
            case DESCEND -> {
                double left = getY() - landingY;
                // Lente, et encore plus douce à l'approche du sol.
                double speed = Math.max(0.03, Math.min(0.15, left * 0.05));
                setPos(getX(), Math.max(landingY, getY() - speed), getZ());
                if (getY() <= landingY) {
                    entityData.set(LANDED, true);
                    nextPhase(Phase.SPEAK);
                    // La parole reste à l'endroit où elle s'est posée.
                    server.playSound(null, getX(), getY(), getZ(), sound("parole", SPEECH_RANGE),
                            SoundSource.NEUTRAL, 1.0F, 1.0F);
                }
            }
            case SPEAK -> {
                if (phaseTicks >= SPEAK_TICKS) {
                    consumeTotem(server);
                    nextPhase(Phase.ASCEND);
                    entityData.set(LEAVING, true);
                    // Le cri est attaché à l'entité : chaque client le déplace avec elle.
                    server.playSound(null, this, sound("cri", SCREAM_RANGE), SoundSource.NEUTRAL, 1.0F, 1.0F);
                }
            }
            case ASCEND -> {
                // Départ fulgurant : jusqu'à 2,5 blocs par tick (50 blocs par seconde).
                double speed = Math.min(2.5, 0.3 + phaseTicks * 0.2);
                setPos(getX(), getY() + speed, getZ());
                if (phaseTicks >= ASCEND_TICKS) discard();
            }
        }
    }

    private static SoundEvent sound(String name, float range) {
        return SoundEvent.createFixedRangeEvent(
                ResourceLocation.fromNamespaceAndPath(EnericoDivinite.MOD_ID, name), range);
    }

    /** Pluie d'or autour d'elle. Créée par chaque client : rien à envoyer sur le réseau. */
    private void spawnParticles() {
        if (entityData.get(LEAVING)) {
            for (int i = 0; i < 12; i++) { // traînée derrière elle
                particle(i % 2 == 0 ? GOLD : ParticleTypes.END_ROD, 0.4, -random.nextDouble() * 2.5, -0.05);
            }
        } else if (!entityData.get(LANDED)) {
            for (int i = 0; i < 6; i++) particle(GOLD, 1.2, random.nextDouble() * 2.2 - 0.2, 0.0);
            for (int i = 0; i < 3; i++) particle(ParticleTypes.END_ROD, 1.0, random.nextDouble() * 2.0, -0.04);
            particle(ParticleTypes.WAX_ON, 1.5, random.nextDouble() * 2.0, 0.0);
        } else { // posée : plus calme
            for (int i = 0; i < 2; i++) particle(GOLD, 1.3, random.nextDouble() * 2.2 - 0.5, 0.0);
            if (tickCount % 3 == 0) particle(ParticleTypes.END_ROD, 1.2, random.nextDouble() * 1.5, 0.02);
        }
    }

    private void particle(ParticleOptions type, double spread, double height, double speedY) {
        level().addParticle(type, true, // visible de loin
                getX() + (random.nextDouble() - 0.5) * 2 * spread,
                getY() + height,
                getZ() + (random.nextDouble() - 0.5) * 2 * spread,
                0.0, speedY, 0.0);
    }

    public boolean isLeaving() {
        return entityData.get(LEAVING);
    }

    public double groundHeight() {
        return entityData.get(GROUND);
    }

    /** Elle reste dessinée même loin, pendant la remontée. */
    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 256.0 * 256.0;
    }

    public float armSpread(float partialTick) {
        return previousArms + (arms - previousArms) * partialTick;
    }

    public boolean isLanded() {
        return entityData.get(LANDED);
    }

    /** Le joueur qui l'a invoquée, s'il est visible par ce client. */
    public Entity invoker() {
        return level().getEntity(entityData.get(INVOKER));
    }

    /** Vrai pour un bloc du totem tant qu'il n'a pas été consommé. */
    public boolean protects(BlockPos pos) {
        return phase != Phase.ASCEND && totemParts.stream().anyMatch(part -> part.pos().equals(pos));
    }

    private void nextPhase(Phase next) {
        phase = next;
        phaseTicks = 0;
    }

    /** Retire le totem, seulement les blocs qui sont encore les bonnes terracottas. */
    private void consumeTotem(ServerLevel server) {
        for (Totem.Part part : totemParts) {
            BlockPos pos = part.pos();
            BlockState state = server.getBlockState(pos);
            if (!state.is(part.block())) continue;
            server.levelEvent(2001, pos, Block.getId(state)); // éclats + bruit de casse
            server.removeBlock(pos, false);                   // sans rien laisser tomber
            server.sendParticles(ParticleTypes.END_ROD,
                    pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 12, 0.3, 0.3, 0.3, 0.05);
        }
    }

    private void smoothMovement() {
        if (lerpSteps > 0) {
            lerpPositionAndRotationStep(lerpSteps, lerpX, lerpY, lerpZ, getYRot(), getXRot());
            lerpSteps--;
        }
    }

    @Override
    public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps) {
        this.lerpX = x;
        this.lerpY = y;
        this.lerpZ = z;
        this.lerpSteps = steps;
        this.setRot(yRot, xRot);
    }

    // ---- Intouchable ----
    @Override
    public boolean hurt(DamageSource source, float amount) { return false; }

    @Override
    public boolean isAttackable() { return false; }

    @Override
    public void push(double x, double y, double z) {}

    @Override
    public boolean isPushedByFluid() { return false; }

    @Override
    public PushReaction getPistonPushReaction() { return PushReaction.IGNORE; }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(LANDED, false);
        builder.define(INVOKER, -1);
        builder.define(LEAVING, false);
        builder.define(GROUND, 0.0F);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}
}
