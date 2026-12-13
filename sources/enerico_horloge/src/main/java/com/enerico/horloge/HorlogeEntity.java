package com.enerico.horloge;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.PushReaction;

/**
 * Horloge geante (60 blocs de diametre) qui descend du ciel puis remonte et disparait.
 * Etape 2 : descente lente, attente provisoire, remontee.
 */
public class HorlogeEntity extends Entity {
    public static final double SPAWN_HEIGHT = 80.0D;
    /** Reste haute dans le ciel (80 blocs au-dessus de l'origine, face vers le sol). */
    public static final double CENTER_HEIGHT_ABOVE_ORIGIN = 80.0D;
    /** Plafond sous les nuages de l'Overworld (nuages vanilla a y = 192..196). */
    public static final double MAX_Y_BELOW_CLOUDS = 184.0D;
    public static final double DESCENT_SPEED = 0.10D;
    public static final int HOLD_TICKS = 100;
    public static final int ASCEND_TICKS = 90;

    private enum Phase { DESCEND, HOLD, ASCEND }

    private Phase phase = Phase.DESCEND;
    private int phaseTicks;
    private double targetY;

    // Lissage du mouvement cote client
    private int lerpSteps;
    private double lerpX;
    private double lerpY;
    private double lerpZ;

    public HorlogeEntity(EntityType<? extends HorlogeEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setNoGravity(true);
    }

    /** Initialise la hauteur cible cote serveur. */
    public void configure(double targetY) {
        this.targetY = targetY;
    }

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel)) {
            smoothMovement();
            return;
        }

        phaseTicks++;
        switch (phase) {
            case DESCEND -> {
                double nextY = Math.max(targetY, getY() - DESCENT_SPEED);
                setPos(getX(), nextY, getZ());
                if (nextY <= targetY) {
                    nextPhase(Phase.HOLD);
                }
            }
            case HOLD -> {
                if (phaseTicks >= HOLD_TICKS) {
                    nextPhase(Phase.ASCEND);
                }
            }
            case ASCEND -> {
                double speed = Math.min(2.0D, 0.15D + phaseTicks * 0.06D);
                setPos(getX(), getY() + speed, getZ());
                if (phaseTicks >= ASCEND_TICKS) {
                    discard();
                }
            }
        }
    }

    private void nextPhase(Phase next) {
        this.phase = next;
        this.phaseTicks = 0;
    }

    /** Angle de la grande aiguille en radians (prepare pour l'etape 3). */
    public float bigHandAngle(float partialTick) {
        return 0.0F;
    }

    /** Angle de la petite aiguille en radians. */
    public float smallHandAngle(float partialTick) {
        return (float) (Math.PI * 1.85D);
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 512.0D * 512.0D;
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
    protected void defineSynchedData(SynchedEntityData.Builder builder) {}

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}
}
