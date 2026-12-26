package dev.robotpig;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EntityData;
import net.minecraft.entity.SpawnReason;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.world.LocalDifficulty;
import net.minecraft.world.ServerWorldAccess;
import net.minecraft.entity.MovementType;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.passive.PassiveEntity;
import net.minecraft.entity.passive.PigEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

public class RobotPigEntity extends PigEntity {
    private static final TrackedData<Float> PITCH = DataTracker.registerData(RobotPigEntity.class, TrackedDataHandlerRegistry.FLOAT);
    private static final TrackedData<Float> ROLL = DataTracker.registerData(RobotPigEntity.class, TrackedDataHandlerRegistry.FLOAT);
    private static final TrackedData<Float> THRUST = DataTracker.registerData(RobotPigEntity.class, TrackedDataHandlerRegistry.FLOAT);

    private static final TrackedData<Float> BOOST = DataTracker.registerData(RobotPigEntity.class, TrackedDataHandlerRegistry.FLOAT);
    private static final TrackedData<Integer> VARIANT = DataTracker.registerData(RobotPigEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Boolean> TURBO = DataTracker.registerData(RobotPigEntity.class, TrackedDataHandlerRegistry.BOOLEAN);

    // Flight tuning (blocks per tick).
    private static final double CRUISE = 0.75, REVERSE = 0.3, VERTICAL = 0.4, SMOOTH = 0.09;
    private static final double MAX_SPEED = 9.5; // the server rejects vehicle moves of 10+ blocks per tick
    private static final float TURN = 3.5f;
    private static final int LOOP_TICKS = 40;

    // Input, set by the rider's client.
    private boolean forward, back, left, right, up, down, flipPressed;

    // Flight state on the rider's client.
    private boolean loopArmed = true;
    private int loopTick, loopLength;
    private float loopFrom, loopYaw, lastRiderYaw, aimYaw, aimPitch;

    // Visual pose (all sides), with previous values for smooth interpolation.
    public float pose, prevPose, roll, prevRoll, thrust, prevThrust, wings, prevWings, boost, prevBoost;
    // First-person camera offset for loops (rider's client only).
    public float camPitch, prevCamPitch;

    public RobotPigEntity(EntityType<? extends PigEntity> type, World world) {
        super(type, world);
    }

    @Override
    protected void initDataTracker() {
        super.initDataTracker();
        dataTracker.startTracking(PITCH, 0f);
        dataTracker.startTracking(ROLL, 0f);
        dataTracker.startTracking(THRUST, 0f);
        dataTracker.startTracking(BOOST, 0f);
        dataTracker.startTracking(VARIANT, 0);
        dataTracker.startTracking(TURBO, false);
    }

    public void setSyncedPose(float p, float r, float t, float b) {
        dataTracker.set(PITCH, p);
        dataTracker.set(ROLL, r);
        dataTracker.set(THRUST, t);
        dataTracker.set(BOOST, b);
    }

    public int getVariant() { return Math.floorMod(dataTracker.get(VARIANT), 4); }
    public boolean hasTurbo() { return dataTracker.get(TURBO); }
    /** Used by the server to decide whether Shift may dismount. */
    public boolean isMovingFast() { return dataTracker.get(THRUST) > 0.2f || dataTracker.get(BOOST) > 0.1f; }

    @Override
    public EntityData initialize(ServerWorldAccess access, LocalDifficulty difficulty, SpawnReason reason,
                                 EntityData data, NbtCompound nbt) {
        dataTracker.set(VARIANT, random.nextInt(4));
        return super.initialize(access, difficulty, reason, data, nbt);
    }

    @Override
    public void writeCustomDataToNbt(NbtCompound nbt) {
        super.writeCustomDataToNbt(nbt);
        nbt.putInt("Variant", getVariant());
        nbt.putBoolean("Turbo", hasTurbo());
    }

    @Override
    public void readCustomDataFromNbt(NbtCompound nbt) {
        super.readCustomDataFromNbt(nbt);
        if (nbt.contains("Variant")) dataTracker.set(VARIANT, nbt.getInt("Variant"));
        dataTracker.set(TURBO, nbt.getBoolean("Turbo"));
    }

    @Override
    protected void dropInventory() {
        super.dropInventory();
        if (hasTurbo()) dropItem(RobotAngelPig.TURBO_HELMET);
    }

    public void setInput(boolean f, boolean b, boolean l, boolean r, boolean u, boolean d, boolean flip) {
        forward = f; back = b; left = l; right = r; up = u; down = d;
        flipPressed |= flip;
    }

    /** True when there is no block within 0.6 below the pig. */
    public boolean isHighAboveGround() {
        return world.isSpaceEmpty(this, getBoundingBox().offset(0, -0.6, 0));
    }

    @Override
    public ActionResult interactMob(PlayerEntity player, Hand hand) {
        ItemStack held = player.getStackInHand(hand);
        if (held.isOf(RobotAngelPig.TURBO_HELMET) && !hasTurbo()) {
            if (!world.isClient) {
                dataTracker.set(TURBO, true);
                if (!player.getAbilities().creativeMode) held.decrement(1);
            }
            return ActionResult.success(world.isClient);
        }
        if (hasTurbo() && held.isEmpty() && player.shouldCancelInteraction()) {
            if (!world.isClient) {
                dataTracker.set(TURBO, false);
                dropItem(RobotAngelPig.TURBO_HELMET);
            }
            return ActionResult.success(world.isClient);
        }
        if (!hasPassengers() && !player.shouldCancelInteraction()) {
            if (!world.isClient) player.startRiding(this);
            return ActionResult.success(world.isClient);
        }
        return ActionResult.PASS;
    }

    @Override public boolean isBreedingItem(ItemStack stack) { return false; }
    @Override public PigEntity createChild(ServerWorld world, PassiveEntity other) { return null; }
    @Override public boolean handleFallDamage(float distance, float multiplier, DamageSource source) { return false; }

    @Override
    public void travel(Vec3d movementInput) {
        Entity passenger = getPrimaryPassenger();
        if (isAlive() && passenger instanceof PlayerEntity rider) {
            fallDistance = 0;
            rider.fallDistance = 0;
            if (isLogicalSideForUpdatingMovement()) fly(rider);
            else setVelocity(Vec3d.ZERO);
            return;
        }
        Vec3d v = getVelocity();
        if (v.y < -0.3) setVelocity(v.x, -0.3, v.z); // soft landing
        super.travel(movementInput);
    }

    private void fly(PlayerEntity rider) {
        boolean powered = canBeControlledByRider(); // carrot on a stick in either hand
        boolean airborne = isHighAboveGround();
        boolean flip = flipPressed;
        flipPressed = false;
        stepHeight = 1.0f;

        if (loopLength > 0) {
            if (powered) { tickLoop(rider); return; }
            loopLength = 0;
            camPitch = prevCamPitch = 0;
        }

        float pitch = rider.getPitch();
        if (pitch > -45) loopArmed = true;
        boolean boosting = powered && airborne && down; // Shift = rockets
        boolean lookedUp = forward && loopArmed && pitch <= -80;
        if (powered && airborne && !boosting && (lookedUp || flip)) {
            loopArmed = false;
            startLoop(rider);
            return;
        }

        boost += ((boosting ? 1f : 0f) - boost) * (boosting ? 0.07f : 0.1f);
        if (powered) {
            float turnSpeed = MathHelper.lerp(boost, TURN, 1f);
            if (left) rider.setYaw(rider.getYaw() - turnSpeed);
            if (right) rider.setYaw(rider.getYaw() + turnSpeed);
        }

        // Heavy steering: with rockets on, the pig only slowly follows the view.
        float limit = MathHelper.lerp(boost * boost, 180f, 1.6f);
        aimYaw += MathHelper.clamp(MathHelper.wrapDegrees(rider.getYaw() - aimYaw), -limit, limit);
        aimPitch += MathHelper.clamp(rider.getPitch() - aimPitch, -limit, limit);
        float turn = MathHelper.clamp(MathHelper.wrapDegrees(aimYaw - lastRiderYaw), -12, 12);
        lastRiderYaw = aimYaw;
        face(aimYaw);

        double cruise = hasTurbo() ? CRUISE * 1.35 : CRUISE;
        double boostSpeed = Math.min(cruise * (hasTurbo() ? 10 : 4), MAX_SPEED);
        Vec3d target = Vec3d.ZERO;
        if (powered) {
            if (boosting) target = Vec3d.fromPolar(aimPitch, aimYaw).multiply(boostSpeed);
            else {
                if (forward) target = target.add(Vec3d.fromPolar(aimPitch, aimYaw).multiply(cruise));
                if (back) target = target.add(Vec3d.fromPolar(0, aimYaw).multiply(-REVERSE));
                if (up) target = target.add(0, VERTICAL, 0);
            }
        } else if (airborne) {
            target = new Vec3d(0, -0.18, 0); // lost the rod: glide down
        }

        Vec3d velocity = getVelocity().add(target.subtract(getVelocity()).multiply(boosting ? 0.04 : SMOOTH));
        if (!airborne && target.y == 0) velocity = new Vec3d(velocity.x, -0.08, velocity.z);
        setVelocity(velocity);
        move(MovementType.SELF, velocity);

        boolean moving = airborne && powered && (forward || boosting);
        pose = MathHelper.lerpAngleDegrees(0.2f, pose, moving ? -aimPitch : 0);
        roll = MathHelper.lerpAngleDegrees(0.15f, roll, airborne ? -turn * 4 : 0);
        thrust += ((moving ? 1f : 0f) - thrust) * 0.12f;
        camPitch *= 0.7f;
    }

    private void startLoop(PlayerEntity rider) {
        loopYaw = rider.getYaw();
        loopFrom = -rider.getPitch();
        loopLength = LOOP_TICKS;
        loopTick = 0;
        // Move the view angle from the player into the camera offset: no visible jump.
        pose = prevPose = loopFrom;
        camPitch = prevCamPitch = -loopFrom;
        rider.setPitch(0);
        rider.prevPitch = 0;
        tickLoop(rider);
    }

    /** A full 360 degree loop: the pig and the view turn together and end upright. */
    private void tickLoop(PlayerEntity rider) {
        loopTick++;
        float t = (float) loopTick / loopLength;
        pose = MathHelper.lerp(t * t * (3 - 2 * t), loopFrom, 360);
        camPitch = -pose;
        roll *= 0.8f;
        boost *= 0.85f;
        thrust += (1 - thrust) * 0.2f;
        rider.setYaw(loopYaw);
        rider.setPitch(0);
        face(loopYaw);

        double rad = Math.toRadians(pose);
        double speed = hasTurbo() ? CRUISE * 1.35 : CRUISE;
        Vec3d velocity = Vec3d.fromPolar(0, loopYaw).multiply(Math.cos(rad) * speed)
            .add(0, Math.sin(rad) * speed, 0);
        setVelocity(velocity);
        move(MovementType.SELF, velocity);

        if (loopTick >= loopLength) {
            loopLength = 0;
            camPitch = prevCamPitch = 0;
            pose = prevPose = 0;
            aimYaw = lastRiderYaw = loopYaw;
            aimPitch = 0;
        }
    }

    private void face(float yaw) {
        setYaw(yaw);
        bodyYaw = yaw;
        headYaw = yaw;
    }

    @Override
    public void tick() {
        prevPose = pose;
        prevRoll = roll;
        prevThrust = thrust;
        prevWings = wings;
        prevBoost = boost;
        prevCamPitch = camPitch;
        float oldBoost = boost;
        super.tick();

        Entity passenger = getPrimaryPassenger();
        boolean localRider = passenger instanceof PlayerEntity && isLogicalSideForUpdatingMovement();
        if (localRider) {
            bodyYaw = getYaw();
            headYaw = getYaw();
        } else {
            if (!hasPassengers()) {
                loopLength = 0;
                camPitch = 0;
                if (!world.isClient) setSyncedPose(0, 0, 0, 0);
            } else {
                bodyYaw = getYaw();
            }
            pose = MathHelper.lerpAngleDegrees(0.5f, pose, dataTracker.get(PITCH));
            roll = MathHelper.lerpAngleDegrees(0.5f, roll, dataTracker.get(ROLL));
            thrust += (dataTracker.get(THRUST) - thrust) * 0.5f;
            boost += (dataTracker.get(BOOST) - boost) * 0.5f;
        }
        wings += ((isHighAboveGround() ? 1f : 0f) - wings) * 0.12f;

        if (world.isClient) effects(oldBoost);
    }

    private void effects(float oldBoost) {
        if (oldBoost <= 0.1f && boost > 0.1f) {
            world.playSound(getX(), getY(), getZ(), SoundEvents.ENTITY_FIREWORK_ROCKET_LAUNCH,
                SoundCategory.NEUTRAL, 2f, 0.6f, false);
        }
        if (thrust < 0.3f) return;
        Vec3d moved = new Vec3d(getX() - prevX, getY() - prevY, getZ() - prevZ);
        for (int side = -1; side <= 1; side += 2) {
            // Two white trails, one from each wing.
            Vec3d wing = point(side * 0.6, 0.35, 0.45);
            for (int i = 0; i < 4; i++) {
                Vec3d p = wing.subtract(moved.multiply(i / 4.0));
                world.addParticle(ParticleTypes.CLOUD, p.x, p.y, p.z, 0, 0, 0);
            }
            if (boost > 0.15f) {
                Vec3d rocket = point(side * 0.45, 0.6, 0.05);
                for (int i = 0; i < (hasTurbo() ? 10 : 5); i++) {
                    Vec3d p = rocket.subtract(moved.multiply(random.nextDouble()));
                    world.addParticle(i % 4 == 3 ? ParticleTypes.LARGE_SMOKE : ParticleTypes.FLAME,
                        p.x + random.nextGaussian() * 0.05, p.y + random.nextGaussian() * 0.05,
                        p.z + random.nextGaussian() * 0.05, 0, 0, 0);
                }
            }
        }
        if (boost > 0.4f) { // air streaks around the pig
            for (int i = 0; i < 4; i++) {
                world.addParticle(ParticleTypes.END_ROD,
                    getX() + moved.x * 2 + random.nextGaussian() * 1.5,
                    getY() + 1 + moved.y * 2 + random.nextGaussian() * 1.2,
                    getZ() + moved.z * 2 + random.nextGaussian() * 1.5,
                    -moved.x * 0.3, -moved.y * 0.3, -moved.z * 0.3);
            }
        }
    }

    /** A point on the pig: sideways, behind the middle and above the middle, following its pitch. */
    private Vec3d point(double side, double behind, double above) {
        double rad = Math.toRadians(pose);
        double ahead = -behind * Math.cos(rad) - above * Math.sin(rad);
        double height = -behind * Math.sin(rad) + above * Math.cos(rad);
        return getPos().add(0, 0.6 + height, 0)
            .add(Vec3d.fromPolar(0, getYaw()).multiply(ahead))
            .add(Vec3d.fromPolar(0, getYaw() + 90).multiply(side));
    }
}
