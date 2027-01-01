package com.oldfriend.dream;

import com.oldfriend.entity.FriendEntity;
import com.oldfriend.net.EffectPacket;
import com.oldfriend.net.ModNetwork;
import com.oldfriend.registry.ModSounds;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.*;

/**
 * Scares in the NORMAL world (after the friend's first visit): quiet sounds, steps behind you, knocking,
 * somebody mining through the rock in caves, fake "Old Friend joined the game", signs, a figure watching from far away,
 * and rare short jumpscares. All events are rare and random, so the player is never sure whether it was real.
 */
public final class AmbientHorror {
    private static final Random R = new Random();
    private static final Map<UUID, Long> NEXT = new HashMap<>();
    private static final Map<UUID, Long> LAST_JUMP = new HashMap<>();
    private static final Map<UUID, Watch> WATCH = new HashMap<>();
    private static final class Watch { final FriendEntity f; final long until; Watch(FriendEntity f, long u) { this.f = f; this.until = u; } }

    private enum Ev { WHISPER, STEPS, KNOCK, DOOR, MUSICBOX, WATCHER, FAKEJOIN, SIGN, SCREAM, HEART, FLASH, MINING, BREATH, JUMP }

    // ------------------------------------------------------------------ main tick (called every tick in the overworld)
    public static void tick(ServerPlayer p) {
        if (p.tickCount % 5 != 0) return;
        UUID id = p.getUUID();
        checkWatcher(p);
        if (p.tickCount % 20 != 0) return;

        int stage = DreamManager.data(p).getInt("stage");
        if (stage < 1 || stage > 5) return;                                   // nothing before the first visit
        if (DreamManager.BUSY.contains(id) || DreamManager.LOCK.contains(id) || p.isSleeping() || p.isDeadOrDying()) return;

        long now = p.level().getGameTime();
        Long next = NEXT.get(id);
        if (next == null) { NEXT.put(id, now + 1200 + R.nextInt(1200)); return; }
        if (now < next) return;

        boolean cave = isCave(p);
        trigger(p, cave, stage);
        double base = cave ? 3600 + R.nextInt(3600) : 6000 + R.nextInt(6000);   // caves: every 3-6 min, surface: 5-10 min
        if (stage >= 2) base *= 0.7;
        if (stage == 5) base *= Math.max(0.12, 1.0 - 0.2 * DreamManager.data(p).getInt("hauntLevel"));   // the more he hunts, the more often
        NEXT.put(id, now + (long) base);
    }

    /** For the /oldfriend scare command. */
    public static void forceNow(ServerPlayer p) { trigger(p, isCave(p), Math.max(2, DreamManager.data(p).getInt("stage"))); }

    private static boolean isCave(ServerPlayer p) {
        return p.getY() < 52 && !p.level().canSeeSky(p.blockPosition());
    }

    private static void trigger(ServerPlayer p, boolean cave, int stage) {
        long tod = p.level().getDayTime() % 24000L;
        boolean dusk = tod >= 11500 && tod <= 23000;
        boolean s2 = stage >= 2;
        Ev[] evs; int[] w;
        if (cave) {
            evs = new Ev[]{Ev.MINING, Ev.STEPS, Ev.BREATH, Ev.KNOCK, Ev.WATCHER, Ev.JUMP, Ev.MUSICBOX, Ev.SCREAM, Ev.HEART, Ev.WHISPER};
            w = new int[]{22, 14, 12, 12, 14, s2 ? 7 : 0, 5, 6, 8, 8};
        } else {
            evs = new Ev[]{Ev.WHISPER, Ev.STEPS, Ev.KNOCK, Ev.DOOR, Ev.MUSICBOX, Ev.WATCHER, Ev.FAKEJOIN, Ev.SIGN, Ev.SCREAM, Ev.HEART, Ev.FLASH, Ev.JUMP};
            w = new int[]{14, 14, 12, 8, dusk ? 8 : 0, 14, 6, 8, dusk ? 6 : 0, 8, s2 ? 3 : 0, stage == 5 ? 10 : 0};
        }
        int sum = 0; for (int x : w) sum += x;
        int roll = R.nextInt(sum), i = 0;
        while (roll >= w[i]) { roll -= w[i]; i++; }
        run(p, evs[i], cave);
    }

    // ------------------------------------------------------------------ helpers
    private static Vec3 horizLook(ServerPlayer p) {
        Vec3 l = p.getLookAngle();
        Vec3 d = new Vec3(l.x, 0, l.z);
        return d.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : d.normalize();
    }

    private static void at(ServerPlayer p, Vec3 pos, SoundEvent s, float vol, float pitch) {
        ((ServerLevel) p.level()).playSound(null, pos.x, pos.y, pos.z, s, SoundSource.AMBIENT, vol, pitch);
    }

    private static boolean lineClear(ServerPlayer p, Vec3 to) {
        return p.level().clip(new ClipContext(p.getEyePosition(), to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p)).getType() == HitResult.Type.MISS;
    }

    // ------------------------------------------------------------------ events
    private static void run(ServerPlayer p, Ev e, boolean cave) {
        ServerLevel l = (ServerLevel) p.level();
        UUID id = p.getUUID();
        Vec3 dir = horizLook(p);
        switch (e) {
            case WHISPER -> at(p, p.position().add(0, 1.5, 0).subtract(dir.scale(2.5)), ModSounds.NEAR_WHISPER.get(), 0.6F, 1.0F);
            case BREATH -> at(p, p.position().add(0, 1.5, 0).subtract(dir.scale(1.8)), ModSounds.NEAR_BREATH.get(), 0.5F, 0.9F);
            case HEART -> { for (int i = 0; i < 7; i++) DreamManager.later(p, i * 16, () -> DreamManager.snd(p, "heartbeat", 0.6f)); }
            case KNOCK -> {
                double a = R.nextDouble() * Math.PI * 2;
                at(p, p.position().add(Math.cos(a) * 5, 1.5, Math.sin(a) * 5), ModSounds.KNOCK.get(), 1.2F, 1.0F);
            }
            case DOOR -> {
                double a = R.nextDouble() * Math.PI * 2;
                Vec3 pos = p.position().add(Math.cos(a) * 7, 1, Math.sin(a) * 7);
                at(p, pos, SoundEvents.WOODEN_DOOR_OPEN, 1.0F, 0.8F);
                DreamManager.later(p, 50 + R.nextInt(50), () -> at(p, pos, SoundEvents.WOODEN_DOOR_CLOSE, 1.0F, 0.8F));
            }
            case MUSICBOX -> DreamManager.snd(p, "music_box", 0.35f);
            case SCREAM -> DreamManager.snd(p, "distant_scream", 0.4f);
            case FAKEJOIN -> {
                p.sendSystemMessage(Component.translatable("multiplayer.player.joined", "Old Friend").withStyle(ChatFormatting.YELLOW));
                DreamManager.later(p, 300 + R.nextInt(700), () ->
                        p.sendSystemMessage(Component.translatable("multiplayer.player.left", "Old Friend").withStyle(ChatFormatting.YELLOW)));
            }
            case STEPS -> {      // someone follows you: steps behind, getting closer, then silence and a breath right behind you
                SoundEvent step = cave ? SoundEvents.STONE_STEP : SoundEvents.GRASS_STEP;
                for (int i = 0; i < 8; i++) {
                    double dist = 12 - i * 1.4;
                    DreamManager.later(p, 10 + i * 9, () -> at(p, p.position().subtract(dir.scale(dist)), step, 0.8F, 0.9F));
                }
                DreamManager.later(p, 10 + 8 * 9 + 25, () -> at(p, p.position().add(0, 1.5, 0).subtract(dir.scale(1.5)), ModSounds.NEAR_BREATH.get(), 0.45F, 0.9F));
            }
            case MINING -> {     // someone is mining through the rock toward you
                double a = R.nextDouble() * Math.PI * 2;
                Vec3 pos = p.position().add(Math.cos(a) * 9, 1, Math.sin(a) * 9);
                int n = 5 + R.nextInt(3);
                for (int i = 0; i < n; i++) {
                    boolean last = i == n - 1;
                    DreamManager.later(p, 10 + i * (14 + R.nextInt(8)), () -> at(p, pos, last ? SoundEvents.STONE_BREAK : SoundEvents.STONE_HIT, 1.0F, 0.8F));
                }
            }
            case SIGN -> sign(p, dir);
            case WATCHER -> watcher(p, cave);
            case FLASH -> {      // "did I see something?": a 0.25 s flash of his face + a sting
                DreamManager.snd(p, "stinger", 0.7f);
                ModNetwork.send(p, EffectPacket.flash(5));
                DreamManager.glitch(p, 8);
                DreamManager.askWhat(p);
            }
            case JUMP -> jumpBehind(p, dir);
        }
    }

    /** Rare real scare: for 0.6 s he stands right behind you. */
    private static void jumpBehind(ServerPlayer p, Vec3 dir) {
        UUID id = p.getUUID();
        long now = p.level().getGameTime();
        long cd = DreamManager.data(p).getInt("stage") == 5 ? 1800 : 9600;
        if (LAST_JUMP.containsKey(id) && now - LAST_JUMP.get(id) < cd) return;   // at most once per 8 minutes
        ServerLevel l = (ServerLevel) p.level();
        Vec3 pos = p.position().subtract(dir.scale(2.5));
        FriendEntity f = DreamManager.spawnFriend(l, pos.x, pos.y, pos.z, FriendEntity.Mode.STATIC, 0);
        if (!l.noCollision(f)) { f.discard(); return; }
        LAST_JUMP.put(id, now);
        DreamManager.snd(p, "stinger", 1f);
        ModNetwork.send(p, EffectPacket.flash(5));
        DreamManager.glitch(p, 10);
        DreamManager.askWhat(p);
        DreamManager.later(p, 12, f::discard);
    }

    /** A sign appears near the player with a message from the friend (max one per in-game day). */
    private static void sign(ServerPlayer p, Vec3 dir) {
        CompoundTag d = DreamManager.data(p);
        ServerLevel l = (ServerLevel) p.level();
        long day = l.getDayTime() / 24000L;
        if (d.getLong("signDay") == day + 1) return;
        String[][] msgs = {
                {"I'm still", "here.", "Я всё ещё", "здесь."},
                {"Don't", "forget me.", "Не забывай", "меня."},
                {"Behind you.", "", "Позади тебя.", ""},
                {"PLAY WITH", "ME", "ПОИГРАЙ", "СО МНОЙ"},
                {"Why did you", "leave?", "Зачем ты", "ушёл?"}};
        for (double dist = 4; dist <= 7; dist += 1) {
            BlockPos bp = BlockPos.containing(p.getX() + dir.x * dist, p.getY(), p.getZ() + dir.z * dist);
            for (int dy = -2; dy <= 2; dy++) {
                BlockPos q = bp.offset(0, dy, 0);
                if (l.getBlockState(q).isAir() && l.getBlockState(q.above()).isAir() && l.getBlockState(q.below()).canOcclude()) {
                    double dx = p.getX() - (q.getX() + 0.5), dz = p.getZ() - (q.getZ() + 0.5);
                    int rot = Math.floorMod((int) Math.round(Math.toDegrees(Math.atan2(-dx, dz)) / 22.5), 16);
                    ExtraBuilders.sign(l, q.getX(), q.getY(), q.getZ(), rot, msgs[R.nextInt(msgs.length)]);
                    d.putLong("signDay", day + 1);
                    DreamManager.snd(p, "glitch", 0.25f);
                    return;
                }
            }
        }
    }

    /** A figure stands far away and watches. It vanishes when you look at it, come closer, or after a while. */
    private static void watcher(ServerPlayer p, boolean cave) {
        UUID id = p.getUUID();
        if (WATCH.containsKey(id)) return;
        ServerLevel l = (ServerLevel) p.level();
        Vec3 pos;
        if (cave) {
            pos = StoryManager.spot(l, p.position(), 12, 20);
            if (pos == null || !lineClear(p, pos.add(0, 1.6, 0))) return;
        } else {
            double a = R.nextDouble() * Math.PI * 2, dist = 38 + R.nextDouble() * 14;
            BlockPos bp = l.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                    BlockPos.containing(p.getX() + Math.cos(a) * dist, 0, p.getZ() + Math.sin(a) * dist));
            if (!l.getBlockState(bp.below()).canOcclude()) return;
            pos = new Vec3(bp.getX() + 0.5, bp.getY(), bp.getZ() + 0.5);
        }
        FriendEntity f = DreamManager.spawnFriend(l, pos.x, pos.y, pos.z, FriendEntity.Mode.STATIC, 0);
        WATCH.put(id, new Watch(f, l.getGameTime() + (cave ? 100 : 700)));
    }

    private static void checkWatcher(ServerPlayer p) {
        UUID id = p.getUUID();
        Watch w = WATCH.get(id);
        if (w == null) return;
        if (w.f.isRemoved()) { WATCH.remove(id); return; }
        Vec3 to = w.f.getEyePosition().subtract(p.getEyePosition());
        double dist = to.length();
        boolean looking = to.normalize().dot(p.getLookAngle()) > 0.985 && lineClear(p, w.f.getEyePosition());
        boolean timeUp = p.level().getGameTime() >= w.until;
        if (looking || dist < 14 || timeUp) {
            if (!timeUp) { DreamManager.glitch(p, 8); DreamManager.snd(p, "static", 0.25f); }   // vanishes in a glitch
            w.f.discard();
            WATCH.remove(id);
        }
    }
}
