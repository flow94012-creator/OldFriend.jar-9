package com.oldfriend.dream;

import com.oldfriend.OldFriendMod;
import com.oldfriend.entity.FriendEntity;
import com.oldfriend.net.EffectPacket;
import com.oldfriend.net.ModNetwork;
import com.oldfriend.registry.ModEntities;
import com.oldfriend.registry.ModItems;
import com.oldfriend.registry.ModSounds;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.phys.Vec3;

import java.util.*;

/**
 * Story stages (player's persistent data, key "stage"):
 *  0 nothing yet; the first long sleep (from day FIRST_EVENT_DAY) = the friend's visit
 *  1 next sleep -> dream 1 (mine)       2 next sleep -> dream 2 (corridor)     3 next sleep -> dream 3 (flooded house)
 *  4 next night the friend takes you to dream 4 (lobby) -> hug -> dream 5 (old spawn) -> apologise = good ending (6)
 *  5 bad path: the friend hunts you in the real world at night  7 bad ending (finished)
 */
public final class DreamManager {
    public static final int FIRST_EVENT_DAY = 2;   // 0-based: 2 = the third night

    public static final ResourceKey<Level> MINE = dimKey("dream_mine");
    public static final ResourceKey<Level> CORRIDOR = dimKey("dream_corridor");
    public static final ResourceKey<Level> HOUSE = dimKey("dream_house");
    public static final ResourceKey<Level> LOBBY = dimKey("dream_lobby");
    public static final ResourceKey<Level> FINAL = dimKey("dream_final");

    static final Set<UUID> BUSY = new HashSet<>();
    static final Set<UUID> LOCK = new HashSet<>();
    static final Map<UUID, Corridor> CORRIDORS = new HashMap<>();
    static final Random RNG = new Random();
    private static BlockPos minePortal = BlockPos.ZERO;

    /** Friend speeds in blocks per second. Player: walking 4.32, sprinting 5.61. */
    public static final double MINE_FRIEND_BPS = 5.0;       // between walking and sprinting: you must sprint and not make mistakes
    public static final double CORRIDOR_FRIEND_BPS = 4.6;   // a bit faster than walking: he slowly closes the gap, near the portal he catches up

    static final class Corridor { int phase = 0; FriendEntity friend; }

    static ResourceKey<Level> dimKey(String n) {
        return ResourceKey.create(Registries.DIMENSION, new ResourceLocation(OldFriendMod.MODID, n));
    }

    public static boolean inDream(Level l) {
        ResourceKey<Level> k = l.dimension();
        return k == MINE || k == CORRIDOR || k == HOUSE || k == LOBBY || k == FINAL;
    }

    public static CompoundTag data(ServerPlayer p) {
        CompoundTag root = p.getPersistentData();
        if (!root.contains("PlayerPersisted", Tag.TAG_COMPOUND)) root.put("PlayerPersisted", new CompoundTag());
        return root.getCompound("PlayerPersisted");
    }

    public static void reset(UUID id) { BUSY.remove(id); LOCK.remove(id); CORRIDORS.remove(id); StoryManager.clear(id); }

    public static boolean sleepBlocked(ServerPlayer p) {
        if (BUSY.contains(p.getUUID())) return true;
        CompoundTag d = data(p);
        if (d.contains("noSleepDay")) return p.level().getDayTime() / 24000L <= d.getLong("noSleepDay");
        return false;
    }

    // ---------- helpers ----------
    static void later(ServerPlayer p, int ticks, Runnable r) {
        Scheduler.later(ticks, () -> { if (!p.hasDisconnected() && !p.isRemoved()) r.run(); });
    }
    private static void laterC(ServerPlayer p, Corridor c, int ticks, Runnable r) {
        later(p, ticks, () -> { if (CORRIDORS.get(p.getUUID()) == c) r.run(); });
    }
    /** After the friend scares the player, the player says in the chat: "What was that?" (EN + RU). */
    public static void askWhat(ServerPlayer p) {
        later(p, 35, () -> p.sendSystemMessage(Component.translatable("chat.type.text", p.getDisplayName(),
                Component.literal("What was that?\nЧто это было?"))));
    }
    static void snd(ServerPlayer p, String name, float vol) { ModNetwork.send(p, EffectPacket.sound(name, vol)); }
    static void glitch(ServerPlayer p, int t) { ModNetwork.send(p, EffectPacket.glitch(t)); }
    static void fade(ServerPlayer p, int t) { ModNetwork.send(p, EffectPacket.fade(t)); }

    /** One chat message: English line, and the Russian translation right under it. */
    public static void friendSay(ServerPlayer p, String en, String ru) {
        MutableComponent c = Component.literal("<Old Friend> ").withStyle(ChatFormatting.DARK_RED)
                .append(Component.literal(en).withStyle(ChatFormatting.RED))
                .append(Component.literal("\n" + ru).withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        p.sendSystemMessage(c);
    }

    static void freeze(ServerPlayer p, int ticks) {
        p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, ticks, 10, false, false, false));
        p.addEffect(new MobEffectInstance(MobEffects.JUMP, ticks, 128, false, false, false));
    }
    static void unfreeze(ServerPlayer p) {
        p.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
        p.removeEffect(MobEffects.JUMP);
    }

    static FriendEntity spawnFriend(ServerLevel l, double x, double y, double z, FriendEntity.Mode m, double speed) {
        FriendEntity f = ModEntities.FRIEND.get().create(l);
        f.moveTo(x, y, z, 0, 0);
        f.setChaseSpeed(speed);
        f.setMode(m);
        l.addFreshEntity(f);
        return f;
    }

    static void forceLoad(ServerLevel l) {
        for (int x = -5; x <= 8; x++) for (int z = -5; z <= 8; z++) l.setChunkForced(x, z, true);
    }

    static void clearFriends(MinecraftServer s) {
        for (ResourceKey<Level> k : List.of(MINE, CORRIDOR, HOUSE, LOBBY, FINAL, Level.OVERWORLD)) {
            ServerLevel l = s.getLevel(k);
            if (l == null) continue;
            List<Entity> list = new ArrayList<>();
            for (Entity e : l.getAllEntities()) if (e instanceof FriendEntity) list.add(e);
            for (Entity e : list) e.discard();
        }
    }

    static long overworldDay(MinecraftServer s) { return s.overworld().getDayTime() / 24000L; }

    // ---------- called when the player has been asleep for a while ----------
    public static void onSleepLong(ServerPlayer p) {
        if (p.level().dimension() != Level.OVERWORLD) return;
        CompoundTag d = data(p);
        int stage = d.getInt("stage");
        long day = p.level().getDayTime() / 24000L;
        if (stage == 0) { if (day >= FIRST_EVENT_DAY) startVisit(p); }
        else if (stage >= 1 && stage <= 3) enterDream(p, stage);
        else if (stage == 4 && day >= d.getLong("abductDay")) StoryManager.startAbduction(p);
    }

    // ---------- scene 1: the friend appears next to the bed ----------
    public static void startVisit(ServerPlayer p) {
        UUID id = p.getUUID();
        BUSY.add(id);
        glitch(p, 90); snd(p, "glitch", 1f); snd(p, "static", 0.7f);
        FriendEntity[] holder = new FriendEntity[1];
        later(p, 35, () -> p.stopSleepInBed(true, true));
        later(p, 55, () -> snd(p, "friend_appear", 1f));
        later(p, 80, () -> holder[0] = spawnBeside((ServerLevel) p.level(), p));
        later(p, 100, () -> friendSay(p, "Did you forget about me?", "Ты забыл про меня?"));
        later(p, 170, () -> friendSay(p, "How we used to play together...", "Как мы с тобой играли..."));
        later(p, 250, () -> { glitch(p, 25); snd(p, "friend_vanish", 1f); });
        later(p, 265, () -> { if (holder[0] != null) holder[0].discard(); });
        later(p, 275, () -> { data(p).putInt("stage", 1); BUSY.remove(id); });
    }

    static FriendEntity spawnBeside(ServerLevel l, ServerPlayer p) {
        FriendEntity f = ModEntities.FRIEND.get().create(l);
        Vec3 look = p.getLookAngle();
        Vec3 dir = new Vec3(look.x, 0, look.z);
        dir = dir.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : dir.normalize();
        for (double dist : new double[]{3.0, 2.5, 2.0, 1.5}) {
            f.moveTo(p.getX() + dir.x * dist, p.getY(), p.getZ() + dir.z * dist, 0, 0);
            if (l.noCollision(f)) break;
        }
        f.setMode(FriendEntity.Mode.STATIC);
        l.addFreshEntity(f);
        return f;
    }

    // ---------- entering a dream (dreamId 1..5) ----------
    public static void enterDream(ServerPlayer p, int dreamId) {
        UUID id = p.getUUID();
        BUSY.add(id);
        CompoundTag d = data(p);
        if (!d.contains("stash")) {
            BlockPos bed = p.getSleepingPos().orElse(p.blockPosition());
            d.putLong("bed", bed.asLong());
            d.putString("bedDim", p.level().dimension().location().toString());
            d.putInt("food", p.getFoodData().getFoodLevel());
        }
        hold(p, true); snd(p, "static", 0.6f);
        later(p, 25, () -> {
            p.stopSleepInBed(true, true);
            if (!d.contains("stash")) {
                ListTag st = new ListTag();
                p.getInventory().save(st);
                d.put("stash", st);
                p.getInventory().clearContent();
            }
            switch (dreamId) {
                case 1 -> { giveKit(p); startDream1(p, d); arrived(p); }
                case 2 -> { startDream2(p, d); arrived(p); }
                case 3 -> { if (d.getBoolean("memory")) givePhoto(p); StoryManager.startHouse(p, d); }
                case 4 -> { givePhoto(p); StoryManager.startLobby(p, d); }
                default -> { givePhoto(p); StoryManager.startFinal(p, d); }
            }
        });
    }

    static void hold(ServerPlayer p, boolean on) { ModNetwork.send(p, EffectPacket.hold(on)); }

    /** The new dream is built and the player is in it: end of the black screen. */
    static void arrived(ServerPlayer p) {
        BUSY.remove(p.getUUID());
        later(p, 25, () -> hold(p, false));
    }

    private static void giveKit(ServerPlayer p) {
        p.getInventory().add(new ItemStack(Items.IRON_PICKAXE));
        p.getInventory().add(new ItemStack(Items.COOKED_BEEF, 16));
        p.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
        p.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
        p.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.IRON_LEGGINGS));
        p.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.IRON_BOOTS));
    }

    static void givePhoto(ServerPlayer p) { p.getInventory().add(new ItemStack(ModItems.OLD_PHOTO.get())); }

    private static void startDream1(ServerPlayer p, CompoundTag d) {
        ServerLevel lvl = p.server.getLevel(MINE);
        if (lvl == null) { OldFriendMod.LOGGER.error("dimension oldfriend:dream_mine missing"); wakeUp(p, false); return; }
        forceLoad(lvl);
        DreamBuilder.Mine m = DreamBuilder.buildMine(lvl, new Random());
        d.putInt("dream", 1);
        p.getFoodData().setFoodLevel(20);
        p.getFoodData().setSaturation(10f);
        p.teleportTo(lvl, m.start().getX() + 0.5, m.start().getY(), m.start().getZ() + 0.5, m.yaw(), 0f);
        // the friend walks around the mine; he gives himself away with short sounds when he is near
        FriendEntity f = spawnFriend(lvl, m.friend().getX() + 0.5, m.friend().getY(), m.friend().getZ() + 0.5,
                FriendEntity.Mode.PATROL, MINE_FRIEND_BPS);
        f.setPatrol(DreamBuilder.Y0);
        f.setNearSounds(true);
        minePortal = m.portal();
        snd(p, "ambient_mine", 0.9f);
    }

    private static void startDream2(ServerPlayer p, CompoundTag d) {
        ServerLevel lvl = p.server.getLevel(CORRIDOR);
        if (lvl == null) { OldFriendMod.LOGGER.error("dimension oldfriend:dream_corridor missing"); wakeUp(p, false); return; }
        forceLoad(lvl);
        DreamBuilder.buildCorridor(lvl);
        d.putInt("dream", 2);
        p.getFoodData().setFoodLevel(6);   // food <= 6 => the game does not allow sprinting
        CORRIDORS.put(p.getUUID(), new Corridor());
        p.teleportTo(lvl, 2.5, DreamBuilder.Y0, 3.5, 0f, 0f);
        snd(p, "music_corridor", 0.9f);    // eerie music from the very beginning of the walk
    }

    // ---------- per-tick logic ----------
    public static void tickPlayer(ServerPlayer p) {
        Level lv = p.level();
        ResourceKey<Level> k = lv.dimension();
        if (k == MINE) {
            if (p.tickCount % 420 == 200) snd(p, "ambient_mine", 0.8f);
            // the portal hums: louder when you get closer, so it can be found by ear
            if (p.tickCount % 100 == 0 && !minePortal.equals(BlockPos.ZERO))
                ((ServerLevel) lv).playSound(null, minePortal.getX() + 0.5, minePortal.getY() + 1.0, minePortal.getZ() + 0.5,
                        ModSounds.PORTAL_HUM.get(), SoundSource.AMBIENT, 6.0F, 1.0F);
        } else if (k == CORRIDOR) {
            Corridor c = CORRIDORS.get(p.getUUID());
            if (c == null) return;
            if (p.tickCount % 10 == 0 && p.getFoodData().getFoodLevel() != 6) p.getFoodData().setFoodLevel(6);
            if (c.phase == 0 && p.getZ() >= DreamBuilder.TRIGGER_Z) beginTalk(p, c);
        } else if (k == HOUSE) StoryManager.tickHouse(p);
        else if (k == LOBBY) StoryManager.tickLobby(p);
        else if (k == FINAL) StoryManager.tickFinal(p);
        else if (k == Level.OVERWORLD) {
            StoryManager.tickReal(p);
            AmbientHorror.tick(p);
        }
    }

    private static void beginTalk(ServerPlayer p, Corridor c) {
        c.phase = 1;
        ServerLevel lvl = (ServerLevel) p.level();
        FriendEntity f = spawnFriend(lvl, 2.5, DreamBuilder.Y0, DreamBuilder.FRIEND_Z, FriendEntity.Mode.STATIC, CORRIDOR_FRIEND_BPS);
        f.setRubberZ(30.0);
        c.friend = f;
        freeze(p, 360);
        glitch(p, 25); snd(p, "friend_appear", 1f);
        laterC(p, c, 40, () -> friendSay(p, "Why did you leave?", "Зачем ты вышел?"));
        laterC(p, c, 100, () -> friendSay(p, "We played together.", "Мы играли вдвоём."));
        laterC(p, c, 130, () -> p.displayClientMessage(Component.literal("Something glimmers in the chest next to you... / Что-то мерцает в сундуке рядом...")
                .withStyle(ChatFormatting.GOLD), true));
        laterC(p, c, 160, () -> friendSay(p, "Everything was GOOD.", "Всё было ХОРОШО."));
        laterC(p, c, 220, () -> { glitch(p, 10); friendSay(p, "AND YOU ABANDONED ME!", "А ТЫ МЕНЯ БРОСИЛ!"); });
        laterC(p, c, 280, () -> { glitch(p, 20); friendSay(p, "I HATE YOU!", "Я НЕНАВИЖУ ТЕБЯ!"); });
        laterC(p, c, 320, () -> startCorridorChase(p, c, f));
        laterC(p, c, 360, () -> friendSay(p, "I WILL KILL YOU!", "Я УБЬЮ ТЕБЯ!"));
        laterC(p, c, 500, () -> friendSay(p, "I WILL KILL YOU!", "Я УБЬЮ ТЕБЯ!"));
    }

    private static void startCorridorChase(ServerPlayer p, Corridor c, FriendEntity f) {
        unfreeze(p);
        c.phase = 2;
        ModNetwork.send(p, EffectPacket.stopSounds());   // the quiet music ends, the chase music starts
        snd(p, "music_chase", 1f);
        snd(p, "portal_hum", 0.6f);
        DreamBuilder.placeCorridorPortal((ServerLevel) p.level());
        f.setChaseSpeed(CORRIDOR_FRIEND_BPS);
        f.setMode(FriendEntity.Mode.CHASE);
    }

    // ---------- white portals ----------
    public static void onPortal(ServerPlayer p) {
        UUID id = p.getUUID();
        ResourceKey<Level> k = p.level().dimension();
        if (k == MINE) {
            if (!LOCK.add(id)) return;
            fade(p, 60); snd(p, "portal_hum", 1f);
            later(p, 30, () -> {
                clearFriends(p.server);
                data(p).putInt("stage", 2);
                startDream2(p, data(p));
                LOCK.remove(id);
            });
        } else if (k == CORRIDOR) {
            Corridor c = CORRIDORS.get(id);
            if (c == null || c.phase != 2 || !LOCK.add(id)) return;
            fade(p, 70); snd(p, "portal_hum", 1f);
            later(p, 35, () -> {
                data(p).putInt("stage", 3);
                wakeUp(p, false);          // you wake up in your world, next to the place where you fell asleep
                LOCK.remove(id);
            });
        } else if (k == HOUSE) StoryManager.onHousePortal(p);
        else if (k == LOBBY || k == FINAL) StoryManager.badRun(p);
    }

    // ---------- the monster caught the player ----------
    public static void onCaught(ServerPlayer p, FriendEntity f) {
        if (p.level().dimension() == Level.OVERWORLD) { StoryManager.badEnding(p, f); return; }
        UUID id = p.getUUID();
        if (!LOCK.add(id)) return;
        f.setMode(FriendEntity.Mode.STATIC);
        freeze(p, 80);
        ModNetwork.send(p, EffectPacket.jumpscare(1 + RNG.nextInt(2)));
        later(p, 60, () -> { wakeUp(p, true); LOCK.remove(id); });
    }

    // ---------- back to the real world ----------
    public static void wakeUp(ServerPlayer p, boolean caught) {
        UUID id = p.getUUID();
        BUSY.add(id);
        clearFriends(p.server);
        CORRIDORS.remove(id);
        StoryManager.clear(id);
        unfreeze(p);
        CompoundTag d = data(p);
        boolean gotMemory = d.getBoolean("memory") || hasPhoto(p);
        if (d.contains("stash", Tag.TAG_LIST)) {
            p.getInventory().clearContent();
            p.getInventory().load(d.getList("stash", Tag.TAG_COMPOUND));
            d.remove("stash");
        }
        if (gotMemory) {   // the memory found in the dream stays with the player
            d.putBoolean("memory", true);
            if (!hasPhoto(p)) p.getInventory().add(new ItemStack(ModItems.OLD_PHOTO.get()));
        }
        p.getFoodData().setFoodLevel(d.contains("food") ? d.getInt("food") : 20);
        d.putInt("dream", 0);
        p.setHealth(p.getMaxHealth());
        ModNetwork.send(p, EffectPacket.stopSounds());
        hold(p, false);
        fade(p, 50);

        ServerLevel target = null; BlockPos bed = null;
        if (d.contains("bed") && d.contains("bedDim")) {
            ResourceKey<Level> k = ResourceKey.create(Registries.DIMENSION, new ResourceLocation(d.getString("bedDim")));
            target = p.server.getLevel(k);
            bed = BlockPos.of(d.getLong("bed"));
        }
        if (target == null) { target = p.server.overworld(); bed = target.getSharedSpawnPos(); }
        p.teleportTo(target, bed.getX() + 0.5, bed.getY() + 0.6, bed.getZ() + 0.5, p.getYRot(), 0f);
        if (target.getBlockState(bed).getBlock() instanceof BedBlock) p.startSleeping(bed);
        if (caught) d.putLong("noSleepDay", target.getDayTime() / 24000L + 1L);   // caught => no sleeping the next night
        later(p, 45, () -> { if (p.isSleeping()) p.stopSleepInBed(true, true); BUSY.remove(id); });
    }

    // ---------- the "memory" item ----------
    static boolean hasPhoto(ServerPlayer p) {
        for (ItemStack st : p.getInventory().items) if (st.is(ModItems.OLD_PHOTO.get())) return true;
        return false;
    }

    /** Right click with the Old Photo. Dream 3: repels the friend. Dream 4: show it to the friend. Elsewhere: too faint. */
    public static boolean useMemory(ServerPlayer p) {
        int dream = data(p).getInt("dream");
        if (dream == 4) return StoryManager.showPhoto(p);
        if (dream != 3) {
            p.displayClientMessage(Component.literal("The memory is too faint here... / Воспоминание здесь слишком тусклое...")
                    .withStyle(ChatFormatting.GRAY), true);
            return false;
        }
        ServerLevel l = (ServerLevel) p.level();
        List<FriendEntity> list = l.getEntitiesOfClass(FriendEntity.class, p.getBoundingBox().inflate(80.0));
        if (list.isEmpty()) return false;
        glitch(p, 20); snd(p, "friend_vanish", 1f);
        for (FriendEntity f : list) {
            Vec3 s = StoryManager.spot(l, p.position(), 10, 18, v -> ExtraBuilders.insideDome(v.x, v.y, v.z));
            f.vanishTo(s != null ? s : f.position(), 100);   // gone for 5 s, then appears nearby and chases again
        }
        return true;
    }
}
