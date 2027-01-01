package com.oldfriend.dream;

import com.oldfriend.OldFriendMod;
import com.oldfriend.entity.FriendEntity;
import com.oldfriend.net.EffectPacket;
import com.oldfriend.net.ModNetwork;
import com.oldfriend.registry.ModItems;
import com.oldfriend.registry.ModSounds;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.UserBanListEntry;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.util.*;

/** Dreams 3-5, both endings, and the real-world story events (abduction at night, the haunting, the ban). */
public final class StoryManager {
    private static final Random RNG = new Random();
    private static final int Y0 = ExtraBuilders.Y0;

    private static final class House {
        int nextAppear = 160, collected = 0;
        FriendEntity friend; long despawnAt;
        boolean portalOn; BlockPos portal;
        final List<ItemEntity> frags = new ArrayList<>();
    }
    private static final class Lobby { FriendEntity friend; int phase = 0, ticks = 0; }
    private static final class Fin { FriendEntity friend; int phase = 0, ticks = 0; boolean over, bookRead; }
    private static final class Hunter { final FriendEntity f; int far = 0; Hunter(FriendEntity f) { this.f = f; } }

    private static final Map<UUID, House> HOUSES = new HashMap<>();
    private static final Map<UUID, Lobby> LOBBIES = new HashMap<>();
    private static final Map<UUID, Fin> FINALS = new HashMap<>();
    private static final Map<UUID, Hunter> HUNTERS = new HashMap<>();
    private static final Map<UUID, FriendEntity> HWATCH = new HashMap<>();
    private static final Map<UUID, Long> VIOLIN = new HashMap<>();

    public static void clear(UUID id) {
        HOUSES.remove(id); LOBBIES.remove(id); FINALS.remove(id); HUNTERS.remove(id); VIOLIN.remove(id);
        FriendEntity w = HWATCH.remove(id);
        if (w != null) w.discard();
    }

    // ---------------------------------------------------------------- helpers
    /** A free standing spot (air or water above solid ground) around a point, min..max blocks away. */
    public static Vec3 spot(ServerLevel l, Vec3 c, double min, double max) { return spot(l, c, min, max, null); }

    public static Vec3 spot(ServerLevel l, Vec3 c, double min, double max, java.util.function.Predicate<Vec3> ok) {
        for (int i = 0; i < 80; i++) {
            double a = RNG.nextDouble() * Math.PI * 2, dist = min + RNG.nextDouble() * (max - min);
            BlockPos bp = BlockPos.containing(c.x + Math.cos(a) * dist, c.y, c.z + Math.sin(a) * dist);
            for (int dy = -2; dy <= 2; dy++) {
                BlockPos q = bp.offset(0, dy, 0);
                var a0 = l.getBlockState(q); var a1 = l.getBlockState(q.above());
                if ((a0.isAir() || a0.is(Blocks.WATER)) && (a1.isAir() || a1.is(Blocks.WATER)) && l.getBlockState(q.below()).canOcclude())
                {
                    Vec3 v = new Vec3(q.getX() + 0.5, q.getY(), q.getZ() + 0.5);
                    if (ok == null || ok.test(v)) return v;
                }
            }
        }
        return null;
    }

    private static void title(ServerPlayer p, String main, String sub) {
        p.connection.send(new ClientboundSetTitlesAnimationPacket(20, 120, 40));
        p.connection.send(new ClientboundSetSubtitleTextPacket(Component.literal(sub).withStyle(ChatFormatting.GRAY)));
        p.connection.send(new ClientboundSetTitleTextPacket(Component.literal(main).withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD)));
    }

    private static void quickFail(ServerPlayer p, String what) {
        OldFriendMod.LOGGER.error("dimension missing: {}", what);
        DreamManager.wakeUp(p, false);
    }

    private static void noMoreFood(ServerPlayer p) {
        p.getFoodData().setFoodLevel(20);
        p.getFoodData().setSaturation(10f);
    }

    // ================================================================= DREAM 3: the flooded cavern-house
    static void startHouse(ServerPlayer p, CompoundTag d) {
        ExtraBuilders.playerName = p.getGameProfile().getName();
        ServerLevel dest = p.server.getLevel(DreamManager.HOUSE);
        if (dest == null) { quickFail(p, "dream_house"); return; }
        DreamManager.forceLoad(dest);
        ServerLevel src = p.server.overworld();
        BlockPos bed = p.blockPosition();
        if (d.contains("bed") && d.contains("bedDim")) {
            ServerLevel s = p.server.getLevel(ResourceKey.create(Registries.DIMENSION, new ResourceLocation(d.getString("bedDim"))));
            if (s != null) { src = s; bed = BlockPos.of(d.getLong("bed")); }
        }
        ExtraBuilders.buildHouse(src, bed, dest, new Random(), hd -> {
            if (p.hasDisconnected()) return;
            House h = new House();
            h.portal = hd.portal();
            for (BlockPos fp : hd.fragments()) {
                ItemEntity ie = new ItemEntity(dest, fp.getX() + 0.5, fp.getY() + 0.4, fp.getZ() + 0.5, new ItemStack(ModItems.MEMORY_FRAGMENT.get()));
                ie.setNoGravity(true);
                ie.setDeltaMovement(Vec3.ZERO);
                ie.setUnlimitedLifetime();
                ie.setPickUpDelay(0);
                dest.addFreshEntity(ie);
                h.frags.add(ie);
            }
            HOUSES.put(p.getUUID(), h);
            d.putInt("dream", 3);
            noMoreFood(p);
            p.teleportTo(dest, hd.spawn().getX() + 0.5, hd.spawn().getY() + 0.6, hd.spawn().getZ() + 0.5, p.getYRot(), 0f);
            DreamManager.snd(p, "ambient_mine", 0.8f);
            DreamManager.arrived(p);
            DreamManager.later(p, 80, () -> p.displayClientMessage(Component.literal(
                    "Find 3 memory fragments... / Найди 3 обрывка воспоминаний...").withStyle(ChatFormatting.GRAY), true));
        });
    }

    static void tickHouse(ServerPlayer p) {
        House h = HOUSES.get(p.getUUID());
        if (h == null) return;
        ServerLevel l = (ServerLevel) p.level();

        if (p.tickCount % 10 == 0) {
            int n = 0;
            for (ItemStack st : p.getInventory().items) if (st.is(ModItems.MEMORY_FRAGMENT.get())) n += st.getCount();
            if (n > h.collected) {
                h.collected = n;
                DreamManager.snd(p, "chime", 1f);
                p.displayClientMessage(Component.literal("Memory fragment " + Math.min(n, 3) + "/3").withStyle(ChatFormatting.AQUA), true);
                if (n >= 3 && !h.portalOn) {
                    h.portalOn = true;
                    ExtraBuilders.placeColumnPortal(l, h.portal);
                    DreamManager.friendSay(p, "You remember...", "Ты вспоминаешь...");
                    p.displayClientMessage(Component.literal("A faint hum somewhere far away... / Где-то далеко слышен гул...").withStyle(ChatFormatting.GRAY), true);
                }
            }
        }
        if (p.tickCount % 20 == 0)
            for (ItemEntity ie : h.frags)
                if (!ie.isRemoved()) l.sendParticles(ParticleTypes.END_ROD, ie.getX(), ie.getY() + 0.3, ie.getZ(), 2, 0.1, 0.3, 0.1, 0.01);
        if (h.portalOn && p.tickCount % 100 == 0)   // quiet hum: you have to search for the portal
            l.playSound(null, h.portal.getX() + 0.5, h.portal.getY() + 1.0, h.portal.getZ() + 0.5, ModSounds.PORTAL_HUM.get(), SoundSource.AMBIENT, 3.0F, 1.0F);

        // the friend glitches in and out: appears nearby, walks toward you, disappears
        if (h.friend != null && h.friend.isRemoved()) h.friend = null;
        if (h.friend == null) {
            if (--h.nextAppear <= 0) {
                Vec3 pos = spot(l, p.position(), 8, 15, v -> ExtraBuilders.insideDome(v.x, v.y, v.z));   // never outside the cavern
                if (pos == null) { h.nextAppear = 40; return; }
                FriendEntity f = DreamManager.spawnFriend(l, pos.x, pos.y, pos.z, FriendEntity.Mode.STATIC, 3.6);
                h.friend = f;
                h.despawnAt = p.tickCount + 120 + RNG.nextInt(80);
                DreamManager.glitch(p, 14); DreamManager.snd(p, "friend_appear", 0.8f);
                DreamManager.later(p, 25, () -> { if (!f.isRemoved() && f.getMode() == FriendEntity.Mode.STATIC) f.startChaseQuiet(); });
            }
        } else if (p.tickCount >= h.despawnAt) {
            DreamManager.glitch(p, 14); DreamManager.snd(p, "friend_vanish", 0.8f);
            h.friend.discard();
            h.friend = null;
            h.nextAppear = 100 + RNG.nextInt(180);
        }
    }

    static void onHousePortal(ServerPlayer p) {
        House h = HOUSES.get(p.getUUID());
        UUID id = p.getUUID();
        if (h == null || !h.portalOn || !DreamManager.LOCK.add(id)) return;
        DreamManager.fade(p, 70); DreamManager.snd(p, "portal_hum", 1f);
        DreamManager.later(p, 35, () -> {
            CompoundTag d = DreamManager.data(p);
            d.putInt("stage", 4);
            d.putLong("abductDay", DreamManager.overworldDay(p.server) + 1);   // the friend comes for you on the next night
            DreamManager.wakeUp(p, false);
            DreamManager.LOCK.remove(id);
        });
    }

    // ================================================================= HUG (used in the lobby and in the old spawn)
    /** The friend steps up to the player, stretches out his arms, sad music plays, he speaks, then the screen fades out. */
    static void hugScene(ServerPlayer p, FriendEntity f, String[][] lines, Runnable after) {
        Vec3 look = p.getLookAngle();
        Vec3 dir = new Vec3(look.x, 0, look.z);
        dir = dir.lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : dir.normalize();
        f.moveTo(p.getX() + dir.x * 1.2, p.getY(), p.getZ() + dir.z * 1.2, 0, 0);
        f.setMode(FriendEntity.Mode.STATIC);
        f.setHugging(true);
        DreamManager.freeze(p, 20 * 120);
        ModNetwork.send(p, EffectPacket.stopSounds());
        DreamManager.snd(p, "music_hug", 1f);
        int t = 50;
        for (String[] ln : lines) { DreamManager.later(p, t, () -> DreamManager.friendSay(p, ln[0], ln[1])); t += 110; }
        DreamManager.later(p, t + 30, () -> DreamManager.hold(p, true));
        DreamManager.later(p, t + 90, after);
    }

    // ================================================================= DREAM 4: the lobby
    static void startLobby(ServerPlayer p, CompoundTag d) {
        ExtraBuilders.playerName = p.getGameProfile().getName();
        ServerLevel l = p.server.getLevel(DreamManager.LOBBY);
        if (l == null) { quickFail(p, "dream_lobby"); return; }
        DreamManager.forceLoad(l);
        ExtraBuilders.buildLobby(l, () -> {
            if (p.hasDisconnected()) return;
            d.putInt("dream", 4);
            noMoreFood(p);
            p.teleportTo(l, 0.5, Y0, -6.5, 0f, 0f);   // facing south = the road to the friend
            Lobby lb = new Lobby();
            lb.friend = DreamManager.spawnFriend(l, 0.5, Y0, ExtraBuilders.LOBBY_FRIEND_Z + 0.5, FriendEntity.Mode.STATIC, 0);
            LOBBIES.put(p.getUUID(), lb);
            DreamManager.snd(p, "music_lobby", 0.9f);   // calm music from the first second
            DreamManager.arrived(p);
        });
    }

    static void tickLobby(ServerPlayer p) {
        UUID id = p.getUUID();
        Lobby lb = LOBBIES.get(id);
        if (lb == null) return;
        if (++lb.ticks % 1280 == 0 && lb.phase < 3) DreamManager.snd(p, "music_lobby", 0.9f);
        if (lb.phase == 0 && lb.friend != null && !lb.friend.isRemoved() && p.distanceToSqr(lb.friend) < 64) {
            lb.phase = 1;
            DreamManager.later(p, 10, () -> DreamManager.friendSay(p, "Why did you leave then?", "Почему ты тогда вышел?"));
            DreamManager.later(p, 90, () -> DreamManager.friendSay(p, "You abandoned me?", "Ты бросил меня?"));
            DreamManager.later(p, 170, () -> DreamManager.friendSay(p, "I was so lonely...", "Мне было одиноко..."));
            DreamManager.later(p, 250, () -> {
                lb.phase = 2;
                p.displayClientMessage(Component.literal("Right-click with the photo to show it to him / ПКМ с фотографией: покажи её ему")
                        .withStyle(ChatFormatting.GOLD), true);
            });
        }
    }

    /** Right click with the photo in the lobby. */
    static boolean showPhoto(ServerPlayer p) {
        UUID id = p.getUUID();
        Lobby lb = LOBBIES.get(id);
        if (lb == null || lb.friend == null || lb.friend.isRemoved()) return false;
        if (lb.phase < 2) {
            p.displayClientMessage(Component.literal("Not yet... / Ещё рано...").withStyle(ChatFormatting.GRAY), true);
            return false;
        }
        if (p.distanceToSqr(lb.friend) > 100) {
            p.displayClientMessage(Component.literal("Get closer to him / Подойди к нему ближе").withStyle(ChatFormatting.GRAY), true);
            return false;
        }
        if (lb.phase == 3 || !DreamManager.LOCK.add(id)) return false;
        lb.phase = 3;
        DreamManager.friendSay(p, "...I remember.", "...Я помню.");
        DreamManager.later(p, 50, () -> hugScene(p, lb.friend, new String[][]{
                {"You came back.", "Ты вернулся."},
                {"I'm sorry I was so angry.", "Прости, что я так злился."}}, () -> {
            DreamManager.clearFriends(p.server);
            LOBBIES.remove(id);
            DreamManager.unfreeze(p);
            DreamManager.LOCK.remove(id);
            CompoundTag d = DreamManager.data(p);
            startFinal(p, d);
        }));
        return true;
    }

    // ================================================================= DREAM 5: the old spawn
    static void startFinal(ServerPlayer p, CompoundTag d) {
        ExtraBuilders.playerName = p.getGameProfile().getName();
        ServerLevel l = p.server.getLevel(DreamManager.FINAL);
        if (l == null) { quickFail(p, "dream_final"); return; }
        DreamManager.forceLoad(l);
        FinalBuilder.build(l, new Random(), () -> {
            if (p.hasDisconnected()) return;
            d.putInt("dream", 5);
            noMoreFood(p);
            ModNetwork.send(p, EffectPacket.stopSounds());
            p.teleportTo(l, FinalBuilder.SPAWN_X, Y0, FinalBuilder.SPAWN_Z, 180f, 0f);   // facing the mansion
            Fin fn = new Fin();
            fn.friend = DreamManager.spawnFriend(l, FinalBuilder.FRIEND_X, Y0, FinalBuilder.FRIEND_Z, FriendEntity.Mode.STATIC, 0);
            FriendEntity shadow = DreamManager.spawnFriend(l, FinalBuilder.SHADOW_X, FinalBuilder.SHADOW_Y, FinalBuilder.SHADOW_Z, FriendEntity.Mode.STATIC, 0);
            shadow.setVariant(1);
            FINALS.put(p.getUUID(), fn);
            DreamManager.snd(p, "music_final", 0.9f);
            DreamManager.arrived(p);
        });
    }

    static void tickFinal(ServerPlayer p) {
        Fin fn = FINALS.get(p.getUUID());
        if (fn == null || fn.over) return;
        if (++fn.ticks % 1280 == 0) DreamManager.snd(p, "music_final", 0.9f);
        if (fn.phase == 0 && fn.friend != null && !fn.friend.isRemoved() && p.distanceToSqr(fn.friend) < 225) {
            fn.phase = 1;
            DreamManager.later(p, 10, () -> DreamManager.friendSay(p, "You left me here when the world broke.", "Ты оставил меня здесь, когда мир сломался."));
            DreamManager.later(p, 120, () -> DreamManager.friendSay(p, "Say something.", "Скажи хоть что-нибудь."));
            DreamManager.later(p, 190, () -> p.displayClientMessage(Component.literal("Type \"sorry\" in the chat / Напиши «прости» в чат").withStyle(ChatFormatting.GOLD), true));
        }
    }

    /** Called when the player right-clicks the diary on the lectern in the mine. */
    public static void onBookRead(ServerPlayer p) {
        Fin fn = FINALS.get(p.getUUID());
        if (fn == null || fn.bookRead) return;
        fn.bookRead = true;
        DreamManager.later(p, 320, () -> {   // after the player has had time to read it: a hallucination
            if (p.level().dimension() != DreamManager.FINAL || p.getY() > Y0 - 6) return;
            ServerLevel l = (ServerLevel) p.level();
            FriendEntity h = DreamManager.spawnFriend(l, FinalBuilder.HALLU_X, Y0, FinalBuilder.HALLU_Z, FriendEntity.Mode.STATIC, 8.5);
            h.setHallucination(true);
            h.startChaseQuiet();
            DreamManager.glitch(p, 10);
            DreamManager.snd(p, "heartbeat", 1f);
            DreamManager.snd(p, "growl", 0.5f);
            DreamManager.later(p, 500, h::discard);
        });
    }

    /** Called for every chat message. In the final dream, an apology ends the story well. */
    public static void onChat(ServerPlayer p, String text) {
        UUID id = p.getUUID();
        if (p.level().dimension() != DreamManager.FINAL) return;
        Fin fn = FINALS.get(id);
        if (fn == null || fn.phase < 1 || fn.over || fn.friend == null || fn.friend.isRemoved()) return;
        String t = text.toLowerCase(Locale.ROOT);
        if (!(t.contains("sorry") || t.contains("прости") || t.contains("извини") || t.contains("прощени"))) return;
        fn.over = true;
        DreamManager.LOCK.add(id);
        DreamManager.later(p, 20, () -> { DreamManager.snd(p, "chime", 1f); DreamManager.friendSay(p, "I forgive you.", "Я прощаю тебя."); });
        DreamManager.later(p, 100, () -> hugScene(p, fn.friend, new String[][]{
                {"I knew you would come back.", "Я знал, что ты вернёшься."},
                {"I was so angry... and so alone.", "Я так злился... и был так одинок."},
                {"But I never stopped waiting.", "Но я не переставал ждать."},
                {"Let's play again.", "Давай снова играть."},
                {"Together. Like before.", "Вместе. Как раньше."}}, () -> {
            CompoundTag d = DreamManager.data(p);
            d.putInt("stage", 6);
            DreamManager.unfreeze(p);
            DreamManager.wakeUp(p, false);
            DreamManager.LOCK.remove(id);
            DreamManager.later(p, 100, () -> title(p, "THE END", "Good ending / Хорошая концовка"));
        }));
    }

    // ================================================================= the bad path
    /** The player ran into an exit portal (lobby or old spawn): he wakes up, and the friend starts to haunt him. */
    static void badRun(ServerPlayer p) {
        UUID id = p.getUUID();
        if (!DreamManager.LOCK.add(id)) return;
        DreamManager.fade(p, 70); DreamManager.snd(p, "portal_hum", 1f);
        DreamManager.later(p, 35, () -> {
            CompoundTag d = DreamManager.data(p);
            d.putInt("stage", 5);
            d.putInt("hauntLevel", 0);
            d.putLong("hauntStart", p.server.overworld().getGameTime());
            DreamManager.wakeUp(p, false);
            DreamManager.LOCK.remove(id);
        });
    }

    /** For tests: /oldfriend haunt <level> */
    public static void debugHaunt(ServerPlayer p, int level) {
        CompoundTag d = DreamManager.data(p);
        d.putInt("stage", 5);
        d.putInt("hauntLevel", level);
        d.putLong("hauntStart", p.server.overworld().getGameTime() - 1300);
    }

    // ================================================================= the real world at night
    static void tickReal(ServerPlayer p) {
        if (p.tickCount % 20 != 0) return;
        UUID id = p.getUUID();
        CompoundTag d = DreamManager.data(p);
        int stage = d.getInt("stage");
        if (stage != 4 && stage != 5) return;
        long time = p.level().getDayTime();
        long day = time / 24000L, tod = time % 24000L;
        boolean night = tod >= 13000 && tod <= 22500;
        boolean busy = DreamManager.BUSY.contains(id) || DreamManager.LOCK.contains(id);

        if (stage == 4) {
            if (night && !busy && day >= d.getLong("abductDay")) startAbduction(p);
            return;
        }
        haunt(p, d, night, busy);
    }

    /** Stage 4: at night the friend appears next to you and takes you to the lobby. */
    static void startAbduction(ServerPlayer p) {
        UUID id = p.getUUID();
        if (!DreamManager.BUSY.add(id)) return;
        if (p.isSleeping()) p.stopSleepInBed(true, true);
        DreamManager.glitch(p, 60); DreamManager.snd(p, "friend_appear", 1f); DreamManager.snd(p, "glitch", 1f);
        FriendEntity[] holder = new FriendEntity[1];
        DreamManager.later(p, 40, () -> holder[0] = DreamManager.spawnBeside((ServerLevel) p.level(), p));
        DreamManager.later(p, 80, () -> DreamManager.friendSay(p, "It's time to go.", "Пора идти."));
        DreamManager.later(p, 150, () -> DreamManager.friendSay(p, "Come with me.", "Пойдём со мной."));
        DreamManager.later(p, 175, () -> {
            if (holder[0] != null) holder[0].discard();
            DreamManager.BUSY.remove(id);
            DreamManager.enterDream(p, 4);
        });
    }

    /**
     * Stage 5 (bad path). He appears far away and watches. Violin plays from the moment you ran.
     * Every night he hunts you, each time harder; scares get more frequent. After 5 "levels" he bans you from the world.
     */
    private static void haunt(ServerPlayer p, CompoundTag d, boolean night, boolean busy) {
        UUID id = p.getUUID();
        long gt = p.level().getGameTime();
        int level = d.getInt("hauntLevel");
        if (!d.contains("hauntStart")) d.putLong("hauntStart", gt);
        long elapsed = gt - d.getLong("hauntStart");

        Long nv = VIOLIN.get(id);
        if (nv == null || gt >= nv) { DreamManager.snd(p, "music_violin", 0.85f); VIOLIN.put(id, gt + 2400); }   // the track is 120 s long

        if (level >= 5) { if (!busy) banSequence(p); return; }

        Hunter hu = HUNTERS.get(id);
        if (hu != null) {
            if (hu.f.isRemoved() || p.isDeadOrDying()) { HUNTERS.remove(id); return; }
            hu.far = hu.f.distanceToSqr(p) > 64.0 * 64.0 ? hu.far + 20 : 0;
            if (hu.far >= 400 || !night) {   // dawn or you got away: he retreats, but next time he is worse
                hu.f.discard();
                HUNTERS.remove(id);
                d.putInt("hauntLevel", level + 1);
                p.sendSystemMessage(Component.literal("...he is gone. For now. / ...он ушёл. Пока.").withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
            }
            return;
        }
        if (elapsed < 1200 || busy) return;            // the first minute: nothing... then he appears
        if (night) { startHunt(p, level); return; }

        // daytime: a figure stands at a distance and watches; when you come close it vanishes and appears elsewhere
        ServerLevel l = (ServerLevel) p.level();
        FriendEntity w = HWATCH.get(id);
        if (w != null && (w.isRemoved() || w.distanceToSqr(p) < 12 * 12 || w.distanceToSqr(p) > 70 * 70)) {
            if (!w.isRemoved()) { DreamManager.glitch(p, 8); w.discard(); }
            HWATCH.remove(id);
            w = null;
        }
        if (w == null) {
            double a = RNG.nextDouble() * Math.PI * 2, dist = 26 + RNG.nextDouble() * 8;
            BlockPos bp = l.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, BlockPos.containing(p.getX() + Math.cos(a) * dist, 0, p.getZ() + Math.sin(a) * dist));
            if (l.getBlockState(bp.below()).canOcclude())
                HWATCH.put(id, DreamManager.spawnFriend(l, bp.getX() + 0.5, bp.getY(), bp.getZ() + 0.5, FriendEntity.Mode.STATIC, 0));
        }
    }

    private static void startHunt(ServerPlayer p, int level) {
        UUID id = p.getUUID();
        FriendEntity w = HWATCH.remove(id);
        if (w != null) w.discard();
        ServerLevel l = (ServerLevel) p.level();
        double dist = Math.max(22, 40 - 4 * level), a = RNG.nextDouble() * Math.PI * 2;
        BlockPos bp = l.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                BlockPos.containing(p.getX() + Math.cos(a) * dist, 0, p.getZ() + Math.sin(a) * dist));
        double speed = Math.min(5.45, 4.6 + 0.2 * level);   // gets faster every night; the player sprints at 5.61
        FriendEntity f = DreamManager.spawnFriend(l, bp.getX() + 0.5, bp.getY(), bp.getZ() + 0.5, FriendEntity.Mode.STATIC, speed);
        f.setMode(FriendEntity.Mode.CHASE);
        HUNTERS.put(id, new Hunter(f));
        DreamManager.glitch(p, 30 + level * 10);
        String[][] say = {{"I FOUND YOU.", "Я НАШЁЛ ТЕБЯ."}, {"DID YOU MISS ME?", "ТЫ СКУЧАЛ?"}, {"YOU CAN'T HIDE.", "ТЫ НЕ СПРЯЧЕШЬСЯ."},
                {"THIS IS MY WORLD.", "ЭТО МОЙ МИР."}, {"LEAVE. NOW.", "УХОДИ. СЕЙЧАС."}};
        String[] s = say[Math.min(level, say.length - 1)];
        DreamManager.friendSay(p, s[0], s[1]);
    }

    /** The friend caught the player in the real world. */
    static void badEnding(ServerPlayer p, FriendEntity f) {
        UUID id = p.getUUID();
        if (!DreamManager.LOCK.add(id)) return;
        f.setMode(FriendEntity.Mode.STATIC);
        DreamManager.freeze(p, 90);
        ModNetwork.send(p, EffectPacket.jumpscare(1 + RNG.nextInt(2)));
        DreamManager.later(p, 60, () -> {
            f.discard();
            HUNTERS.remove(id);
            DreamManager.unfreeze(p);
            CompoundTag d = DreamManager.data(p);
            int level = d.getInt("hauntLevel") + 1;
            d.putInt("hauntLevel", level);
            DreamManager.LOCK.remove(id);
            if (level < 5) DreamManager.friendSay(p, "You can't hide from me.", "Ты не спрячешься от меня.");
        });
    }

    /** The end: he drives you out of the world and bans you. */
    private static void banSequence(ServerPlayer p) {
        UUID id = p.getUUID();
        if (!DreamManager.BUSY.add(id)) return;
        DreamManager.glitch(p, 400);
        DreamManager.freeze(p, 400);
        ModNetwork.send(p, EffectPacket.stopSounds());
        DreamManager.snd(p, "music_violin", 1f);
        DreamManager.later(p, 20, () -> DreamManager.friendSay(p, "GET OUT OF MY WORLD.", "УБИРАЙСЯ ИЗ МОЕГО МИРА."));
        DreamManager.later(p, 90, () -> ModNetwork.send(p, EffectPacket.jumpscare(1 + RNG.nextInt(2))));
        DreamManager.later(p, 200, () -> DreamManager.friendSay(p, "You will never come back.", "Ты больше никогда не вернёшься."));
        DreamManager.later(p, 260, () -> title(p, "BAD ENDING", "He banned you / Он забанил тебя"));
        DreamManager.later(p, 360, () -> {
            CompoundTag d = DreamManager.data(p);
            d.putBoolean("banned", true);
            d.putInt("stage", 7);
            if (p.server.isDedicatedServer())
                p.server.getPlayerList().getBans().add(new UserBanListEntry(p.getGameProfile(), null, "Old Friend", null, "Banned by Old Friend"));
            p.connection.disconnect(Component.literal("Old Friend banned you from this world.\nСтарый Друг забанил тебя в этом мире."));
        });
    }
}
