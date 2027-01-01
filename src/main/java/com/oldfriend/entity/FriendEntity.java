package com.oldfriend.entity;

import com.oldfriend.dream.DreamBuilder;
import com.oldfriend.dream.DreamManager;
import com.oldfriend.net.EffectPacket;
import com.oldfriend.net.ModNetwork;
import com.oldfriend.registry.ModSounds;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.level.pathfinder.BlockPathTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;

public class FriendEntity extends PathfinderMob {
    public enum Mode { STATIC, IDLE, PATROL, SCREAM, CHASE }

    private static final EntityDataAccessor<Boolean> HUGGING = SynchedEntityData.defineId(FriendEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> VARIANT = SynchedEntityData.defineId(FriendEntity.class, EntityDataSerializers.INT);
    /** A hallucination: runs at the player, and just before reaching him disappears with a scare. Never catches. */
    private boolean halluc;

    private Mode mode = Mode.STATIC;
    private int modeTicks = 0;
    private int stun = 0;
    /** Chase speed in BLOCKS PER SECOND (exact). Player: walking 4.32, sprinting 5.61. */
    private double speedBps = 5.0;
    private double patrolBps = 3.2;
    private boolean hasPatrol;
    private double patrolY;
    private boolean nearSounds;
    private int nearCd = 60, heartCd = 0, lostTicks = 0;
    /** Dream 2: when the player is closer to the portal than this z, the friend catches up (but never quite gets him). */
    private double rubberZ = -1;

    public FriendEntity(EntityType<? extends FriendEntity> type, Level level) {
        super(type, level);
        this.setPersistenceRequired();
        this.xpReward = 0;
        if (getNavigation() instanceof GroundPathNavigation g) g.setCanFloat(true);   // he can swim
        this.setPathfindingMalus(BlockPathTypes.WATER, 0.0F);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 20.0)
                .add(Attributes.MOVEMENT_SPEED, 0.02)
                .add(Attributes.FOLLOW_RANGE, 150.0);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        this.entityData.define(HUGGING, false);
        this.entityData.define(VARIANT, 0);
    }

    public boolean isHugging() { return this.entityData.get(HUGGING); }
    public void setHugging(boolean b) { this.entityData.set(HUGGING, b); }
    /** 0 = the friend, 1 = a black shadow with white eyes. */
    public int getVariant() { return this.entityData.get(VARIANT); }
    public void setVariant(int v) { this.entityData.set(VARIANT, v); }
    public void setHallucination(boolean b) { this.halluc = b; }

    public Mode getMode() { return mode; }
    public void setChaseSpeed(double bps) { this.speedBps = bps; }
    public void setPatrol(double y) { this.hasPatrol = true; this.patrolY = y; }
    public void setNearSounds(boolean b) { this.nearSounds = b; }
    public void setRubberZ(double z) { this.rubberZ = z; }

    public void setMode(Mode m) {
        this.mode = m;
        this.modeTicks = 0;
        if (m != Mode.CHASE) this.getNavigation().stop();
        if (m == Mode.CHASE) this.playLoud(ModSounds.SCREAM.get(), 4.0F);
    }

    /** Start chasing without the scream. */
    public void startChaseQuiet() { this.mode = Mode.CHASE; this.modeTicks = 0; }

    /** Memory item: the friend disappears, then reappears at pos after 'ticks' and chases again. */
    public void vanishTo(Vec3 pos, int ticks) {
        this.stun = ticks;
        this.setInvisible(true);
        this.getNavigation().stop();
        this.moveTo(pos.x, pos.y, pos.z, getYRot(), 0F);
        this.setDeltaMovement(Vec3.ZERO);
    }

    private void playLoud(SoundEvent s, float vol) {
        level().playSound(null, getX(), getY(), getZ(), s, SoundSource.HOSTILE, vol, 1.0F);
    }

    private void faceTarget(Player p) {
        this.lookAt(EntityAnchorArgument.Anchor.EYES, p.getEyePosition());
        this.setYHeadRot(this.getYRot());
        this.setYBodyRot(this.getYRot());
    }

    /** Move toward target with an exact horizontal speed (blocks per second). */
    private void moveAlong(Vec3 target, double bps) {
        double dx = target.x - getX(), dz = target.z - getZ();
        double len = Math.sqrt(dx * dx + dz * dz);
        Vec3 d = getDeltaMovement();
        double vy = d.y;
        if (isInWater()) {   // swimming: stay at the surface, dive when the target is deeper
            double dy = target.y - getY();
            vy = Mth.clamp(dy * 0.3, -0.12, 0.12);
            if (isEyeInFluid(FluidTags.WATER) && dy > -0.5) vy = Math.max(vy, 0.05);
        }
        if (len > 1.0E-4) {
            double step = bps / 20.0;
            setDeltaMovement(dx / len * step, vy, dz / len * step);
            float yaw = (float) (Math.atan2(dz, dx) * 57.29578F) - 90.0F;
            setYRot(yaw); setYHeadRot(yaw); setYBodyRot(yaw);
        } else {
            setDeltaMovement(0, vy, 0);
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) return;
        modeTicks++;
        Player pl = level().getNearestPlayer(this, 200.0);
        if (!(pl instanceof ServerPlayer sp) || sp.isSpectator()) return;

        if (stun > 0) {
            stun--;
            faceTarget(sp);
            if (stun == 0) {
                this.setInvisible(false);
                level().playSound(null, getX(), getY(), getZ(), ModSounds.FRIEND_APPEAR.get(), SoundSource.HOSTILE, 1.5F, 1.0F);
                ModNetwork.send(sp, EffectPacket.glitch(12));
                startChaseQuiet();
            }
            return;
        }

        switch (mode) {
            case STATIC -> faceTarget(sp);
            case IDLE -> {
                faceTarget(sp);
                if (distanceToSqr(sp) < 100.0 && hasLineOfSight(sp)) beginScream(sp);
            }
            case PATROL -> patrol(sp);
            case SCREAM -> {
                faceTarget(sp);
                if (modeTicks >= 35) { mode = Mode.CHASE; modeTicks = 0; }
            }
            case CHASE -> chase(sp);
        }
    }

    private void beginScream(ServerPlayer sp) {
        mode = Mode.SCREAM;
        modeTicks = 0;
        getNavigation().stop();
        setDeltaMovement(0, getDeltaMovement().y, 0);
        playLoud(ModSounds.SCREAM.get(), 4.0F);
        ModNetwork.send(sp, EffectPacket.glitch(15));
    }

    /** Dream 1: he walks around the mine. While he does not see the player, he only gives himself away by sounds. */
    private void patrol(ServerPlayer sp) {
        double d2 = distanceToSqr(sp);
        if (d2 < 196.0 && hasLineOfSight(sp)) { beginScream(sp); return; }   // sees the player within 14 blocks

        PathNavigation nav = getNavigation();
        Path path = nav.getPath();
        if (hasPatrol && (path == null || path.isDone() || modeTicks % 500 == 0)) {
            int cx = random.nextInt(DreamBuilder.N), cz = random.nextInt(DreamBuilder.N);
            nav.moveTo(2.5 + cx * DreamBuilder.PITCH, patrolY, 2.5 + cz * DreamBuilder.PITCH, 1.0);
        }
        path = nav.getPath();
        if (path != null && !path.isDone()) moveAlong(path.getNextEntityPos(this), patrolBps);
        else moveAlong(position(), 0);

        nearSound(sp, d2);
    }

    /** Short scary sounds at irregular times when he is within 6 blocks (and not chasing). Plus a heartbeat when he is closer than ~22. */
    private void nearSound(ServerPlayer sp, double d2) {
        if (!nearSounds) return;
        if (d2 < 6.5 * 6.5) {
            if (nearCd > 0) nearCd--;
            else {
                SoundEvent[] arr = {ModSounds.NEAR_BREATH.get(), ModSounds.NEAR_WHISPER.get(), ModSounds.NEAR_SCRAPE.get(), ModSounds.NEAR_CLICK.get()};
                playLoud(arr[random.nextInt(arr.length)], 2.2F);
                nearCd = 40 + random.nextInt(160);
            }
        }
        heartbeat(sp, d2);
    }

    private void heartbeat(ServerPlayer sp, double d2) {
        if (!nearSounds || d2 > 22.0 * 22.0) return;
        if (heartCd > 0) { heartCd--; return; }
        double dist = Math.sqrt(d2);
        ModNetwork.send(sp, EffectPacket.sound("heartbeat", (float) Math.max(0.15, 1.0 - dist / 24.0)));
        heartCd = (int) (10 + dist * 1.6);
    }

    private void chase(ServerPlayer sp) {
        PathNavigation nav = getNavigation();
        if (modeTicks % 8 == 1) nav.moveTo(sp, 1.0);

        Vec3 target = sp.position();
        Path path = nav.getPath();
        if (path != null && !path.isDone()) target = path.getNextEntityPos(this);

        double d2 = distanceToSqr(sp);
        double bps = speedBps;
        if (rubberZ > 0 && sp.getZ() < rubberZ) bps = d2 > 5.76 ? 5.5 : 4.2;   // catches up to ~2.4 blocks, then keeps the player's pace
        moveAlong(target, bps);

        // a patrolling friend gives up if the player gets far away for ~12 s
        if (hasPatrol) {
            if (d2 > 45.0 * 45.0) lostTicks++; else lostTicks = 0;
            if (lostTicks > 240) { mode = Mode.PATROL; modeTicks = 0; lostTicks = 0; nav.stop(); return; }
        }
        heartbeat(sp, d2);
        if (modeTicks % 70 == 1) playLoud(ModSounds.SCREAM.get(), 3.0F);
        if (modeTicks % 70 == 36) playLoud(ModSounds.GROWL.get(), 3.0F);
        if (halluc) {
            if (d2 < 9.0) {   // vanish right in front of the player
                ModNetwork.send(sp, EffectPacket.sound("stinger", 1.0F));
                ModNetwork.send(sp, EffectPacket.flash(5));
                ModNetwork.send(sp, EffectPacket.glitch(10));
                discard();
                DreamManager.askWhat(sp);
            }
            return;
        }
        if (d2 < 2.25) DreamManager.onCaught(sp, this);
    }

    @Override public boolean isInvulnerableTo(DamageSource s) { return !s.is(DamageTypeTags.BYPASSES_INVULNERABILITY); }
    @Override public boolean isPushable() { return false; }
    @Override public boolean removeWhenFarAway(double d) { return false; }
    @Override public boolean shouldBeSaved() { return false; }
}
