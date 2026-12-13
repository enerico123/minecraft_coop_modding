package com.enerico.horloge;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.PushReaction;

/**
 * Horloge geante (~140 blocs de diametre, face au sol) :
 * descend en faisant 5 TAC puis un TAHHH final plus lourd, reste quelques secondes,
 * puis remonte et disparait.
 */
public class HorlogeEntity extends Entity {
    public static final double SPAWN_HEIGHT = 80.0D;
    /** Reste haute dans le ciel (80 blocs au-dessus de l'origine, face vers le sol). */
    public static final double CENTER_HEIGHT_ABOVE_ORIGIN = 80.0D;
    /** Plafond sous les nuages de l'Overworld (nuages vanilla a y = 192..196). */
    public static final double MAX_Y_BELOW_CLOUDS = 184.0D;

    /** Timings des coups (en ticks, 20 ticks = 1 s). */
    public static final int TOTAL_BEATS = 6; // 5 TAC + 1 TAHHH final
    public static final int FIRST_BEAT_DELAY_TICKS = 20;
    public static final int BEAT_INTERVAL_TICKS = 50;
    public static final int TICKS_TO_TAHHH = FIRST_BEAT_DELAY_TICKS + (TOTAL_BEATS - 1) * BEAT_INTERVAL_TICKS;
    public static final int HOLD_AFTER_TAHHH_TICKS = 100;
    public static final int ASCEND_TICKS = 90;

    /** Portee sonore (en blocs). */
    public static final float SOUND_RANGE = 256.0F;

    /** Angles de la grande aiguille : part a 6h (-180 deg) et arrive a 12h (0 deg). */
    private static final float START_ANGLE_DEG = -180.0F;
    private static final float STEP_DEG = 30.0F;
    private static final float TAC_OVERSHOOT_DEG = 5.0F;
    private static final float TAHHH_OVERSHOOT_DEG = 10.5F;
    private static final int TAC_MOVE_TICKS = 10;
    private static final int TAHHH_MOVE_TICKS = 22;

    private static final EntityDataAccessor<Integer> BEAT_INDEX =
            SynchedEntityData.defineId(HorlogeEntity.class, EntityDataSerializers.INT);

    private enum Phase { TICKING_DESCENT, HOLD, ASCEND }

    private Phase phase = Phase.TICKING_DESCENT;
    private int phaseTicks;
    private int nextBeatTicks = FIRST_BEAT_DELAY_TICKS;
    private double targetY;
    private double descentSpeed = 0.15D;

    // Lissage du mouvement cote client
    private int lerpSteps;
    private double lerpX;
    private double lerpY;
    private double lerpZ;

    // Animation de l'aiguille cote client
    private int lastSeenBeat;
    private float animFromDeg = START_ANGLE_DEG;
    private float animToDeg = START_ANGLE_DEG;
    private float animOvershootDeg;
    private int animDuration = TAC_MOVE_TICKS;
    private int animTick = TAC_MOVE_TICKS;
    private int prevAnimTick = TAC_MOVE_TICKS;

    public HorlogeEntity(EntityType<? extends HorlogeEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setNoGravity(true);
    }

    /** Initialise la descente pour arriver a `targetY` au moment du TAHHH final. */
    public void configure(double spawnY, double targetY) {
        this.targetY = targetY;
        this.descentSpeed = Math.max(0.08D, (spawnY - targetY) / TICKS_TO_TAHHH);
    }

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel server)) {
            smoothMovement();
            tickClientHand();
            return;
        }

        phaseTicks++;
        switch (phase) {
            case TICKING_DESCENT -> {
                if (getY() > targetY) {
                    setPos(getX(), Math.max(targetY, getY() - descentSpeed), getZ());
                }
                if (--nextBeatTicks <= 0) {
                    triggerNextBeat(server);
                }
            }
            case HOLD -> {
                if (phaseTicks >= HOLD_AFTER_TAHHH_TICKS) {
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

    /** Saute au prochain coup (/horloge skip). */
    public void skipToNext(ServerLevel server) {
        switch (phase) {
            case TICKING_DESCENT -> triggerNextBeat(server);
            case HOLD -> nextPhase(Phase.ASCEND);
            case ASCEND -> {}
        }
    }

    private void triggerNextBeat(ServerLevel server) {
        int next = entityData.get(BEAT_INDEX) + 1;
        if (next > TOTAL_BEATS) {
            setPos(getX(), targetY, getZ());
            nextPhase(Phase.HOLD);
            return;
        }

        entityData.set(BEAT_INDEX, next);
        boolean isFinal = (next == TOTAL_BEATS);
        if (isFinal) {
            setPos(getX(), targetY, getZ());
            playGlobalSound(server, SoundEvents.ANVIL_LAND.getLocation(), 1.0F, 0.40F);
            playGlobalSound(server, SoundEvents.BELL_RESONATE.getLocation(), 1.0F, 0.45F);
            playGlobalSound(server, SoundEvents.TRIDENT_THUNDER.value().getLocation(), 1.0F, 0.42F);
            nextPhase(Phase.HOLD);
        } else {
            playGlobalSound(server, SoundEvents.ANVIL_LAND.getLocation(), 0.9F, 0.78F);
            nextBeatTicks = BEAT_INTERVAL_TICKS;
        }
    }

    private void playGlobalSound(ServerLevel server, ResourceLocation id, float volume, float pitch) {
        SoundEvent sound = SoundEvent.createFixedRangeEvent(id, SOUND_RANGE);
        server.playSound(null, getX(), getY(), getZ(), sound, SoundSource.MASTER, volume, pitch);
    }

    private void nextPhase(Phase next) {
        this.phase = next;
        this.phaseTicks = 0;
    }

    // ---- Animation aiguille cote client ----

    private void tickClientHand() {
        prevAnimTick = animTick;
        if (animTick < animDuration) {
            animTick++;
        }

        int beat = entityData.get(BEAT_INDEX);
        if (beat != lastSeenBeat) {
            animFromDeg = currentHandDeg(1.0F);
            lastSeenBeat = beat;
            animToDeg = START_ANGLE_DEG + beat * STEP_DEG;
            boolean isFinal = (beat >= TOTAL_BEATS);
            animOvershootDeg = isFinal ? TAHHH_OVERSHOOT_DEG : TAC_OVERSHOOT_DEG;
            animDuration = isFinal ? TAHHH_MOVE_TICKS : TAC_MOVE_TICKS;
            animTick = 0;
            prevAnimTick = 0;
        }
    }

    private float currentHandDeg(float partialTick) {
        if (animTick >= animDuration) return animToDeg;
        float t = Mth.clamp(Mth.lerp(partialTick, (float) prevAnimTick, (float) animTick) / animDuration, 0.0F, 1.0F);

        float peak = animToDeg + animOvershootDeg;
        float split = 0.35F;
        if (t < split) {
            float u = t / split;
            float ease = 1.0F - (1.0F - u) * (1.0F - u) * (1.0F - u);
            return Mth.lerp(ease, animFromDeg, peak);
        }
        float u = (t - split) / (1.0F - split);
        float ease = u * u * (3.0F - 2.0F * u);
        return Mth.lerp(ease, peak, animToDeg);
    }

    /** Index du dernier coup declenche (0 avant le premier TAC, TOTAL_BEATS au TAHHH final). */
    public int beatIndex() {
        return entityData.get(BEAT_INDEX);
    }

    /** Angle de la grande aiguille en radians. */
    public float bigHandAngle(float partialTick) {
        return currentHandDeg(partialTick) * Mth.DEG_TO_RAD;
    }

    /** Angle de la petite aiguille en radians (proche de 12h). */
    public float smallHandAngle(float partialTick) {
        return -15.0F * Mth.DEG_TO_RAD;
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
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(BEAT_INDEX, 0);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}
}
