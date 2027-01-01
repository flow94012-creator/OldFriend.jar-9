package com.oldfriend.dream;

import com.oldfriend.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.RailShape;

import java.util.HashSet;
import java.util.Random;
import java.util.Set;

import static com.oldfriend.dream.ExtraBuilders.*;

/** Dream 5: the old spawn. A big mansion with a garden, a pen, a pool and a dark mine behind it. */
public final class FinalBuilder {
    public static final int HALF = 56;
    public static final double SPAWN_X = 0.5, SPAWN_Z = 27.5;
    public static final double FRIEND_X = 10.5, FRIEND_Z = 18.5;
    public static final int PORTAL_Z = -52;
    // mine
    public static final int MX = -25;
    public static final int FLAT_Y = Y0 - 11;                 // floor of the flat part of the tunnel
    public static final BlockPos MINE_BOOK = new BlockPos(-24, FLAT_Y + 1, -31);
    public static final double HALLU_X = -24.5, HALLU_Z = -11.5;
    public static final double SHADOW_X = -24.5, SHADOW_Y = Y0 - 21, SHADOW_Z = -49.5;

    private static void box(ServerLevel l, int x1, int y1, int z1, int x2, int y2, int z2, BlockState s) { fill(l, x1, y1, z1, x2, y2, z2, s); }
    /** Fence blocks with correct connections for a set of cells. */
    private static void fences(ServerLevel l, Set<Long> cells, Block fence) {
        for (long c : cells) {
            int x = (int) (c >> 32), z = (int) c;
            BlockState s = st(fence)
                    .setValue(FenceBlock.NORTH, cells.contains(pack(x, z - 1))).setValue(FenceBlock.SOUTH, cells.contains(pack(x, z + 1)))
                    .setValue(FenceBlock.EAST, cells.contains(pack(x + 1, z))).setValue(FenceBlock.WEST, cells.contains(pack(x - 1, z)));
            set(l, x, Y0, z, s);
        }
    }
    private static long pack(int x, int z) { return ((long) x << 32) | (z & 0xFFFFFFFFL); }
    private static void ring(Set<Long> cells, int x1, int z1, int x2, int z2) {
        for (int x = x1; x <= x2; x++) { cells.add(pack(x, z1)); cells.add(pack(x, z2)); }
        for (int z = z1; z <= z2; z++) { cells.add(pack(x1, z)); cells.add(pack(x2, z)); }
    }

    private static void mob(ServerLevel l, EntityType<? extends Mob> t, double x, double y, double z) {
        BuildQueue.run(() -> {
            Mob m = t.create(l);
            if (m == null) return;
            m.moveTo(x, y, z, 0, 0);
            m.setPersistenceRequired();
            l.addFreshEntity(m);
        });
    }

    public static void build(ServerLevel l, Random rnd, Runnable done) {
        // ---------------- ground (6 layers, so no void is ever visible)
        for (int x = -HALF; x <= HALF; x++) for (int z = -HALF; z <= HALF; z++) {
            set(l, x, Y0 - 1, z, st(Blocks.GRASS_BLOCK));
            set(l, x, Y0 - 2, z, st(Blocks.DIRT)); set(l, x, Y0 - 3, z, st(Blocks.DIRT));
            for (int y = Y0 - 6; y <= Y0 - 4; y++) set(l, x, y, z, st(Blocks.STONE));
        }
        box(l, -14, Y0, -12, 14, Y0 + 20, 16, AIR);                               // clear old buildings
        for (int i = -45; i <= 45; i++) for (int y = Y0; y <= Y0 + 6; y++) {        // remove the old invisible walls of the earlier version
            set(l, i, y, -41, AIR); set(l, i, y, 41, AIR); set(l, -41, y, i, AIR); set(l, 41, y, i, AIR);
        }
        mansion(l);
        yard(l, rnd);
        mine(l);
        // the "run away" portal at the far north
        for (int x = -1; x <= 1; x++) for (int y = Y0; y <= Y0 + 2; y++) for (int z = PORTAL_Z; z <= PORTAL_Z + 1; z++)
            set(l, x, y, z, ModBlocks.WHITE_PORTAL.get().defaultBlockState());
        for (int y = 0; y < 5; y++) { set(l, -3, Y0 + y, PORTAL_Z, st(Blocks.STONE_BRICKS)); set(l, 3, Y0 + y, PORTAL_Z, st(Blocks.STONE_BRICKS)); }
        for (int x = -3; x <= 3; x++) set(l, x, Y0 + 5, PORTAL_Z, st(Blocks.STONE_BRICKS));
        sign(l, 0, Y0, PORTAL_Z + 4, 0, "Run away.", "", "Убежать.", "");
        sign(l, -3, Y0, 24, 0, "Our first", "spawn.", "Наш первый", "спавн.");
        sign(l, 3, Y0, 24, 0, "Say \"sorry\"", "in the chat.", "Напиши «прости»", "в чат.");
        // invisible walls at the very edge
        for (int i = -HALF - 1; i <= HALF + 1; i++) for (int y = Y0; y <= Y0 + 8; y++) {
            set(l, i, y, -HALF - 1, st(Blocks.BARRIER)); set(l, i, y, HALF + 1, st(Blocks.BARRIER));
            set(l, -HALF - 1, y, i, st(Blocks.BARRIER)); set(l, HALF + 1, y, i, st(Blocks.BARRIER));
        }
        BuildQueue.run(done);
    }

    // ============================================================== the mansion
    private static void mansion(ServerLevel l) {
        final int MXh = 12, MZh = 8;
        BlockState stone = st(Blocks.STONE_BRICKS), birch = st(Blocks.BIRCH_PLANKS), spruce = st(Blocks.SPRUCE_PLANKS), beam = st(Blocks.DARK_OAK_LOG);
        // basement
        box(l, -11, Y0 - 5, -7, 11, Y0 - 2, 7, AIR);
        box(l, -12, Y0 - 6, -8, 12, Y0 - 6, 8, stone);
        box(l, -12, Y0 - 5, -8, 12, Y0 - 2, -8, stone); box(l, -12, Y0 - 5, 8, 12, Y0 - 2, 8, stone);
        box(l, -12, Y0 - 5, -8, -12, Y0 - 2, 8, stone); box(l, 12, Y0 - 5, -8, 12, Y0 - 2, 8, stone);
        // floors
        box(l, -12, Y0 - 1, -8, 12, Y0 - 1, 8, spruce);
        box(l, -12, Y0 + 4, -8, 12, Y0 + 4, 8, spruce);
        box(l, -12, Y0 + 9, -8, 12, Y0 + 9, 8, spruce);
        // walls: ground floor stone, upper floor timber-and-plaster
        for (int x = -MXh; x <= MXh; x++) for (int z = -MZh; z <= MZh; z++) {
            boolean edge = Math.abs(x) == MXh || Math.abs(z) == MZh;
            boolean corner = Math.abs(x) == MXh && Math.abs(z) == MZh;
            for (int y = Y0; y <= Y0 + 3; y++) set(l, x, y, z, edge ? (corner ? beam : stone) : AIR);
            for (int y = Y0 + 5; y <= Y0 + 8; y++) set(l, x, y, z, edge ? (corner || (y == Y0 + 8) || x % 6 == 0 && Math.abs(z) == MZh ? beam : birch) : AIR);
        }
        // windows
        for (int x : new int[]{-9, -5, 5, 9}) for (int y = Y0 + 1; y <= Y0 + 2; y++) { set(l, x, y, -MZh, st(Blocks.GLASS)); set(l, x, y, MZh, st(Blocks.GLASS)); }
        for (int z : new int[]{-4, 4}) for (int y = Y0 + 1; y <= Y0 + 2; y++) { set(l, -MXh, y, z, st(Blocks.GLASS)); set(l, MXh, y, z, st(Blocks.GLASS)); }
        for (int x : new int[]{-9, -5, -1, 1, 5, 9}) for (int y = Y0 + 6; y <= Y0 + 7; y++) { set(l, x, y, -MZh, st(Blocks.GLASS)); set(l, x, y, MZh, st(Blocks.GLASS)); }
        for (int z : new int[]{-4, 0, 4}) for (int y = Y0 + 6; y <= Y0 + 7; y++) { set(l, -MXh, y, z, st(Blocks.GLASS)); set(l, MXh, y, z, st(Blocks.GLASS)); }
        // front door (open archway) and porch
        box(l, -1, Y0, MZh, 1, Y0 + 2, MZh, AIR);
        box(l, -4, Y0 - 1, MZh + 1, 4, Y0 - 1, MZh + 4, spruce);
        for (int s = -1; s <= 1; s += 2) for (int y = Y0; y <= Y0 + 2; y++) set(l, s * 4, y, MZh + 4, st(Blocks.DARK_OAK_FENCE));
        for (int x = -5; x <= 5; x++) for (int z = MZh + 1; z <= MZh + 5; z++) set(l, x, Y0 + 3, z, slab(Blocks.DARK_OAK_SLAB, false));
        set(l, -2, Y0 + 2, MZh + 3, st(Blocks.LANTERN).setValue(LanternBlock.HANGING, true));
        set(l, 2, Y0 + 2, MZh + 3, st(Blocks.LANTERN).setValue(LanternBlock.HANGING, true));
        for (int x = -2; x <= 2; x++) set(l, x, Y0 - 1, MZh + 5, face(Blocks.STONE_BRICK_STAIRS, Direction.SOUTH));
        // partitions (ground + upper floor)
        for (int fl = 0; fl < 2; fl++) {
            int b = Y0 + fl * 5;
            for (int s = -1; s <= 1; s += 2) {
                for (int z = -7; z <= 7; z++) for (int y = b; y <= b + 3; y++) set(l, s * 4, y, z, (z == 0 || z == 1) && y <= b + 2 ? AIR : birch);
                for (int x = 5; x <= 11; x++) for (int y = b; y <= b + 3; y++) set(l, s * x, y, 0, (x == 7 || x == 8) && y <= b + 2 ? AIR : birch);
            }
        }
        // stairs up (x=2..3, going north) and ladders
        for (int x = 2; x <= 3; x++) { for (int z = -4; z <= -1; z++) set(l, x, Y0 + 4, z, AIR); for (int i = 0; i <= 4; i++) set(l, x, Y0 + i, -1 - i, face(Blocks.OAK_STAIRS, Direction.NORTH)); }
        set(l, -10, Y0 - 1, -7, AIR);
        for (int y = Y0 - 5; y <= Y0 - 1; y++) set(l, -10, y, -7, face(Blocks.LADDER, Direction.SOUTH));
        set(l, -10, Y0 + 9, -7, AIR);
        for (int y = Y0 + 5; y <= Y0 + 9; y++) set(l, -10, y, -7, face(Blocks.LADDER, Direction.SOUTH));
        // roof: ridge along x, slopes across z, attic inside
        for (int k = 0; k <= 8; k++) {
            int y = Y0 + 9 + k, zN = -9 + k, zS = 9 - k;
            for (int x = -13; x <= 13; x++) {
                set(l, x, y, zN, face(Blocks.DARK_OAK_STAIRS, Direction.SOUTH));
                set(l, x, y, zS, face(Blocks.DARK_OAK_STAIRS, Direction.NORTH));
            }
            for (int z = zN + 1; z <= zS - 1; z++) {
                for (int x = -11; x <= 11; x++) set(l, x, y, z, k == 0 ? spruce : AIR);
                set(l, -12, y, z, birch); set(l, 12, y, z, birch);
            }
        }
        for (int x = -13; x <= 13; x++) set(l, x, Y0 + 17, 0, st(Blocks.DARK_OAK_PLANKS));
        for (int x = -11; x <= 11; x += 2) set(l, x, Y0 + 17, 0, st(Blocks.DARK_OAK_PLANKS));
        for (int y = Y0 + 9; y <= Y0 + 18; y++) set(l, 8, y, -5, y <= Y0 + 20 ? st(Blocks.BRICKS) : AIR);   // chimney
        set(l, 8, Y0 + 19, -5, st(Blocks.CAMPFIRE).setValue(CampfireBlock.LIT, false));

        // ---------------- ground floor furniture
        // hall
        box(l, -1, Y0, -7, 1, Y0, 7, AIR);
        for (int z = -6; z <= 7; z++) for (int x = -1; x <= 1; x++) set(l, x, Y0, z, st(Blocks.RED_CARPET));
        for (int[] p : new int[][]{{-1, 0}, {1, 0}, {0, -2}, {0, 2}}) set(l, p[0], Y0 + 3, p[1], st(Blocks.LANTERN).setValue(LanternBlock.HANGING, true));
        set(l, -3, Y0, 6, st(Blocks.POTTED_POPPY)); set(l, 3, Y0, 6, st(Blocks.POTTED_CORNFLOWER));
        // kitchen (x -11..-5, z -7..-1)
        Block[] line = {Blocks.FURNACE, Blocks.SMOKER, Blocks.BLAST_FURNACE, Blocks.CRAFTING_TABLE, Blocks.BARREL, Blocks.CHEST, Blocks.CAULDRON};
        for (int i = 0; i < 7; i++) set(l, -11 + i, Y0, -7, line[i] == Blocks.BARREL || line[i] == Blocks.CAULDRON || line[i] == Blocks.CRAFTING_TABLE ? st(line[i]) : face(line[i], Direction.SOUTH));
        for (int x = -10; x <= -7; x++) set(l, x, Y0, -4, spruce);
        set(l, -9, Y0 + 1, -4, st(Blocks.CANDLE)); set(l, -8, Y0 + 1, -4, st(Blocks.POTTED_AZURE_BLUET));
        set(l, -11, Y0, -4, st(Blocks.COMPOSTER)); set(l, -11, Y0, -3, st(Blocks.BARREL)); set(l, -11, Y0, -2, st(Blocks.HAY_BLOCK));
        for (int[] p : new int[][]{{-9, -4}, {-7, -2}, {-5, -5}}) set(l, p[0], Y0 + 3, p[1], st(Blocks.LANTERN).setValue(LanternBlock.HANGING, true));
        // dining room (x -11..-5, z 1..7)
        for (int x = -10; x <= -6; x++) for (int z = 3; z <= 5; z++) set(l, x, Y0, z, slab(Blocks.SPRUCE_SLAB, false));
        set(l, -9, Y0 + 1, 4, st(Blocks.CANDLE)); set(l, -7, Y0 + 1, 4, st(Blocks.CANDLE));
        for (int x = -10; x <= -6; x += 2) { set(l, x, Y0, 2, face(Blocks.SPRUCE_STAIRS, Direction.NORTH)); set(l, x, Y0, 6, face(Blocks.SPRUCE_STAIRS, Direction.SOUTH)); }
        set(l, -8, Y0 + 3, 4, st(Blocks.LANTERN).setValue(LanternBlock.HANGING, true));
        for (int z = 2; z <= 6; z += 2) set(l, -11, Y0, z, st(Blocks.POTTED_POPPY));
        // living room (x 5..11, z 1..7)
        for (int z = 3; z <= 5; z++) { set(l, 7, Y0, z, face(Blocks.DARK_OAK_STAIRS, Direction.WEST)); set(l, 9, Y0, z, slab(Blocks.DARK_OAK_SLAB, false)); }
        for (int z = 3; z <= 5; z++) for (int y = Y0; y <= Y0 + 2; y++) set(l, 11, y, z, st(Blocks.STONE_BRICKS));
        set(l, 10, Y0, 4, st(Blocks.CAMPFIRE));
        for (int x = 6; x <= 10; x++) { set(l, x, Y0, 7, st(Blocks.BOOKSHELF)); set(l, x, Y0 + 1, 7, st(Blocks.BOOKSHELF)); set(l, x, Y0 + 2, 7, st(Blocks.BOOKSHELF)); }
        for (int x = 8; x <= 8; x++) for (int z = 3; z <= 5; z++) set(l, x, Y0, z, st(Blocks.RED_CARPET));
        set(l, 8, Y0 + 3, 4, st(Blocks.LANTERN).setValue(LanternBlock.HANGING, true));
        // storage (x 5..11, z -7..-1)
        for (int z = -7; z <= -1; z++) set(l, 11, Y0, z, face(Blocks.CHEST, Direction.WEST));
        for (int x = 5; x <= 10; x++) set(l, x, Y0, -7, st(x % 2 == 0 ? Blocks.BARREL : Blocks.CHEST));
        for (int z = -5; z <= -3; z++) { set(l, 8, Y0, z, st(Blocks.BARREL)); set(l, 8, Y0 + 1, z, st(Blocks.BARREL)); }
        set(l, 6, Y0, -2, st(Blocks.HAY_BLOCK)); set(l, 6, Y0, -3, st(Blocks.HAY_BLOCK)); set(l, 10, Y0, -2, st(Blocks.COMPOSTER));
        set(l, 9, Y0 + 3, -4, st(Blocks.LANTERN).setValue(LanternBlock.HANGING, true));
        sign(l, 6, Y0, -1, 8, "STORAGE", "", "СКЛАД", "");

        // ---------------- upper floor
        int u = Y0 + 5;
        // landing
        for (int z = -6; z <= 7; z++) for (int x = -1; x <= 1; x++) set(l, x, u, z, st(Blocks.RED_CARPET));
        set(l, 0, u + 3, 0, st(Blocks.LANTERN).setValue(LanternBlock.HANGING, true));
        // the player's room (x -11..-5, z -7..-1): blue bed, desk, shelves
        set(l, -10, u, -5, face(Blocks.BLUE_BED, Direction.NORTH).setValue(BedBlock.PART, BedPart.FOOT));
        set(l, -10, u, -6, face(Blocks.BLUE_BED, Direction.NORTH).setValue(BedBlock.PART, BedPart.HEAD));
        set(l, -9, u, -6, st(Blocks.BARREL)); set(l, -8, u, -7, face(Blocks.CHEST, Direction.SOUTH)); set(l, -6, u, -7, st(Blocks.CRAFTING_TABLE));
        for (int z = -4; z <= -2; z++) { set(l, -11, u, z, st(Blocks.BOOKSHELF)); set(l, -11, u + 1, z, st(Blocks.BOOKSHELF)); }
        for (int x = -9; x <= -6; x++) for (int z = -4; z <= -2; z++) set(l, x, u, z, st(Blocks.BLUE_CARPET));
        set(l, -8, u + 3, -4, st(Blocks.LANTERN).setValue(LanternBlock.HANGING, true));
        sign(l, -5, u, -1, 8, playerName + "'s", "room", "Комната", playerName);
        // the friend's room (x 5..11, z -7..-1): red bed, jukebox, a note
        set(l, 10, u, -5, face(Blocks.RED_BED, Direction.NORTH).setValue(BedBlock.PART, BedPart.FOOT));
        set(l, 10, u, -6, face(Blocks.RED_BED, Direction.NORTH).setValue(BedBlock.PART, BedPart.HEAD));
        set(l, 9, u, -6, st(Blocks.BARREL)); set(l, 7, u, -7, st(Blocks.JUKEBOX)); set(l, 8, u, -7, face(Blocks.CHEST, Direction.SOUTH));
        for (int z = -4; z <= -2; z++) { set(l, 11, u, z, st(Blocks.BOOKSHELF)); set(l, 11, u + 1, z, st(Blocks.BOOKSHELF)); }
        for (int x = 6; x <= 9; x++) for (int z = -4; z <= -2; z++) set(l, x, u, z, st(Blocks.RED_CARPET));
        set(l, 8, u + 3, -4, st(Blocks.LANTERN).setValue(LanternBlock.HANGING, true));
        sign(l, 6, u, -2, 8, "Wait for me.", "I'll be here.", "Подожди меня.", "Я буду здесь.");
        sign(l, 5, u, -1, 8, "Friend's", "room", "Комната", "Друга");
        // bathroom (x -11..-5, z 1..7)
        for (int x = -10; x <= -8; x++) set(l, x, u, 6, st(Blocks.QUARTZ_BLOCK));
        set(l, -10, u + 1, 6, st(Blocks.CAULDRON)); set(l, -6, u, 6, st(Blocks.CAULDRON)); set(l, -6, u, 4, st(Blocks.BARREL));
        for (int x = -10; x <= -6; x++) for (int z = 2; z <= 4; z++) set(l, x, u, z, st(Blocks.LIGHT_BLUE_CARPET));
        set(l, -8, u + 3, 4, st(Blocks.LANTERN).setValue(LanternBlock.HANGING, true));
        // study (x 5..11, z 1..7): shelves, enchanting table, a lectern with plans
        for (int x = 6; x <= 10; x++) { set(l, x, u, 7, st(Blocks.BOOKSHELF)); set(l, x, u + 1, 7, st(Blocks.BOOKSHELF)); set(l, x, u + 2, 7, st(Blocks.BOOKSHELF)); }
        set(l, 8, u, 4, st(Blocks.ENCHANTING_TABLE));
        lectern(l, 10, u, 2, Direction.WEST, makeBook("Our plans", "Friend",
                "OUR PLANS\n\n1. Build a big house.\n2. A pool!\n3. Explore the mine together.",
                "НАШИ ПЛАНЫ\n\n1. Построить большой дом.\n2. Бассейн!\n3. Исследовать шахту вместе.",
                "4. Never leave this world.\n\n(Friend)", "4. Никогда не уходить из этого мира.\n\n(Друг)"));
        set(l, 8, u + 3, 3, st(Blocks.LANTERN).setValue(LanternBlock.HANGING, true));
        // ---------------- attic: dusty junk
        int a = Y0 + 10;
        for (int x = -10; x <= -4; x += 2) set(l, x, a, 6, st(Blocks.CHEST));
        for (int x = 4; x <= 10; x += 2) set(l, x, a, 6, st(Blocks.BARREL));
        for (int x = -9; x <= 9; x += 3) { set(l, x, a, -6, st(Blocks.HAY_BLOCK)); set(l, x, a + 5, 0, st(Blocks.COBWEB)); }
        set(l, 0, a, 0, st(Blocks.SPRUCE_FENCE)); set(l, 0, a + 1, 0, slab(Blocks.SPRUCE_SLAB, false)); set(l, 0, a + 2, 0, st(Blocks.CANDLE));
        set(l, -3, a, -3, st(Blocks.CAULDRON)); set(l, 3, a, 3, st(Blocks.COBWEB)); set(l, -11, a + 1, 0, st(Blocks.COBWEB));
        sign(l, 4, a, 1, 0, "His toys.", "He never threw", "Игрушки его.", "Он не выбросил.");
        // ---------------- basement: cellar and workshop
        int b = Y0 - 5;
        for (int x = -10; x <= 10; x += 2) { set(l, x, b, -7, st(Blocks.BARREL)); set(l, x, b + 1, -7, st(Blocks.BARREL)); }
        for (int x = -10; x <= -4; x += 2) set(l, x, b, 7, st(Blocks.CHEST));
        set(l, 4, b, 7, st(Blocks.BREWING_STAND)); set(l, 6, b, 7, st(Blocks.CAULDRON)); set(l, 8, b, 7, st(Blocks.ENCHANTING_TABLE));
        for (int[] p : new int[][]{{-4, -3}, {4, -3}, {-4, 3}, {4, 3}}) {
            for (int y = b; y <= b + 3; y++) set(l, p[0], y, p[1], st(Blocks.STONE_BRICKS));
            set(l, p[0] + 1, b + 3, p[1], st(Blocks.LANTERN).setValue(LanternBlock.HANGING, true));
        }
        sign(l, -9, b, -5, 8, "Cellar", "", "Подвал", "");
    }

    // ============================================================== yard, garden, pen, pool
    private static boolean freeSpot(int x, int z) {
        if (x > -17 && x < 17 && z > -12 && z < 31) return false;       // house + spawn path
        if (x < -13 && x > -35 && z > -56 && z < 21) return false;      // mine hill + garden
        if (x > 12 && x < 33 && z > -20 && z < 17) return false;        // pool + pen
        return Math.abs(x) < 53 && Math.abs(z) < 53 && !(Math.abs(x) < 4 && z < -26);
    }

    private static void yard(ServerLevel l, Random rnd) {
        // paths
        for (int z = 10; z <= 28; z++) for (int x = -1; x <= 1; x++) set(l, x, Y0 - 1, z, st(Blocks.DIRT_PATH));
        for (int x = -26; x <= 26; x++) for (int z = 21; z <= 22; z++) set(l, x, Y0 - 1, z, st(Blocks.DIRT_PATH));
        for (int z = -50; z <= -4; z++) for (int x = -1; x <= 0; x++) if (z < -12 || z > -9) set(l, x, Y0 - 1, z, st(Blocks.DIRT_PATH));
        for (int z = -12; z <= 20; z++) for (int x = -15; x <= -14; x++) set(l, x, Y0 - 1, z, st(Blocks.DIRT_PATH));
        for (int x = -25; x <= -14; x++) for (int z = -13; z <= -12; z++) set(l, x, Y0 - 1, z, st(Blocks.DIRT_PATH));
        for (int z = 8; z <= 21; z++) for (int x = 14; x <= 15; x++) set(l, x, Y0 - 1, z, st(Blocks.DIRT_PATH));
        // lamp posts along the main path
        for (int z : new int[]{12, 16, 20, 28}) for (int s = -1; s <= 1; s += 2) {    // (not at z=24: the signs stand there)
            for (int y = 0; y < 2; y++) set(l, s * 3, Y0 + y, z, st(Blocks.DARK_OAK_FENCE));
            set(l, s * 3, Y0 + 2, z, st(Blocks.LANTERN));
        }
        // trees and flowers
        Random r = new Random(5);
        for (int i = 0; i < 90; i++) {
            int x = r.nextInt(2 * 52) - 52, z = r.nextInt(2 * 52) - 52;
            if (!freeSpot(x, z)) continue;
            tree(l, x, z, r.nextInt(3), 4 + r.nextInt(3));
        }
        Block[] fl = {Blocks.POPPY, Blocks.DANDELION, Blocks.AZURE_BLUET, Blocks.CORNFLOWER, Blocks.OXEYE_DAISY};
        for (int i = 0; i < 260; i++) {
            int x = r.nextInt(2 * 54) - 54, z = r.nextInt(2 * 54) - 54;
            if (freeSpot(x, z) || (Math.abs(x) < 16 && z > 12 && z < 30 && Math.abs(x) > 2)) set(l, x, Y0, z, st(fl[r.nextInt(fl.length)]));
        }
        // ----- vegetable garden
        for (int z = 8; z <= 16; z += 2) for (int x = -29; x <= -17; x++) {
            set(l, x, Y0 - 1, z, st(Blocks.FARMLAND).setValue(FarmBlock.MOISTURE, 7));
            Block crop = (z / 2) % 3 == 0 ? Blocks.WHEAT : (z / 2) % 3 == 1 ? Blocks.CARROTS : Blocks.POTATOES;
            set(l, x, Y0, z, st(crop).setValue(CropBlock.AGE, 7));
            if (z + 1 <= 17) set(l, x, Y0 - 1, z + 1, st(Blocks.WATER));
        }
        Set<Long> gf = new HashSet<>(); ring(gf, -30, 6, -16, 19);
        gf.remove(pack(-16, 12)); gf.remove(pack(-16, 13));
        fences(l, gf, Blocks.OAK_FENCE);
        set(l, -16, Y0, 12, face(Blocks.OAK_FENCE_GATE, Direction.EAST)); set(l, -16, Y0, 13, face(Blocks.OAK_FENCE_GATE, Direction.EAST));
        set(l, -23, Y0, 4, st(Blocks.OAK_FENCE)); set(l, -23, Y0 + 1, 4, st(Blocks.HAY_BLOCK)); set(l, -23, Y0 + 2, 4, face(Blocks.CARVED_PUMPKIN, Direction.SOUTH));   // scarecrow
        // ----- animal pen
        Set<Long> pen = new HashSet<>(); ring(pen, 17, 2, 31, 15);
        pen.remove(pack(17, 8));
        fences(l, pen, Blocks.OAK_FENCE);
        set(l, 17, Y0, 8, face(Blocks.OAK_FENCE_GATE, Direction.EAST));
        for (int x = 24; x <= 26; x++) set(l, x, Y0, 3, st(Blocks.HAY_BLOCK));
        set(l, 29, Y0, 14, st(Blocks.WATER_CAULDRON).setValue(LayeredCauldronBlock.LEVEL, 3));
        set(l, 28, Y0, 14, st(Blocks.WATER_CAULDRON).setValue(LayeredCauldronBlock.LEVEL, 3));
        for (int i = 0; i < 2; i++) { mob(l, EntityType.COW, 20.5 + i * 3, Y0, 6.5); mob(l, EntityType.SHEEP, 21.5 + i * 3, Y0, 11.5); mob(l, EntityType.CHICKEN, 27.5, Y0, 5.5 + i * 3); }
        mob(l, EntityType.PIG, 26.5, Y0, 9.5);
        // ----- swimming pool
        for (int x = 14; x <= 27; x++) for (int z = -17; z <= -7; z++) {
            boolean edge = x == 14 || x == 27 || z == -17 || z == -7;
            if (edge) { set(l, x, Y0 - 1, z, st(Blocks.QUARTZ_BLOCK)); for (int y = Y0 - 3; y <= Y0 - 2; y++) set(l, x, y, z, st(Blocks.QUARTZ_BLOCK)); }
            else {
                for (int y = Y0 - 3; y <= Y0 - 1; y++) set(l, x, y, z, st(Blocks.WATER));
                set(l, x, Y0 - 4, z, st(Blocks.LIGHT_BLUE_CONCRETE));
            }
        }
        for (int[] p : new int[][]{{15, -16}, {26, -16}, {15, -8}, {26, -8}}) set(l, p[0], Y0 - 4, p[1], st(Blocks.SEA_LANTERN));
        for (int x = 16; x <= 25; x += 3) { set(l, x, Y0, -6, face(Blocks.QUARTZ_STAIRS, Direction.NORTH)); set(l, x, Y0, -5, slab(Blocks.QUARTZ_SLAB, false)); }
        for (int y = 0; y < 4; y++) set(l, 21, Y0 + y, -4, st(Blocks.OAK_FENCE));
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) if (Math.abs(dx) + Math.abs(dz) <= 3) set(l, 21 + dx, Y0 + 4, -4 + dz, st((dx + dz) % 2 == 0 ? Blocks.WHITE_WOOL : Blocks.RED_WOOL));
        for (int z = -16; z <= -8; z++) set(l, 13, Y0, z, st(Blocks.QUARTZ_SLAB));
        for (int x = 15; x <= 26; x += 4) set(l, x, Y0, -18, st(Blocks.POTTED_AZURE_BLUET));
    }

    // ============================================================== the mine behind the house
    private static BlockState brickAt(int z, int y) {
        int k = Math.floorMod(z * 7 + y * 3, 9);
        return st(k == 0 ? Blocks.CRACKED_STONE_BRICKS : k == 1 ? Blocks.MOSSY_STONE_BRICKS : Blocks.STONE_BRICKS);
    }

    /** One slice of the tunnel (3 wide, 4 high), lined with stone bricks; a timber arch every 4 blocks. */
    private static void slice(ServerLevel l, int z, int fy, BlockState floor) {
        for (int x = -26; x <= -24; x++) {
            set(l, x, fy, z, floor);
            box(l, x, fy + 1, z, x, fy + 4, z, AIR);
            set(l, x, fy + 5, z, brickAt(z, 5));
        }
        for (int y = fy; y <= fy + 5; y++) { set(l, -27, y, z, brickAt(z, y)); set(l, -23, y, z, brickAt(z, y)); }
        if (Math.floorMod(z, 4) == 0) {
            for (int y = fy; y <= fy + 4; y++) { set(l, -27, y, z, st(Blocks.STRIPPED_OAK_LOG)); set(l, -23, y, z, st(Blocks.STRIPPED_OAK_LOG)); }
            for (int x = -27; x <= -23; x++) set(l, x, fy + 5, z, st(Blocks.OAK_PLANKS));
        }
    }

    private static void mine(ServerLevel l) {
        BlockState stone = st(Blocks.STONE), deep = st(Blocks.DEEPSLATE), bricks = st(Blocks.STONE_BRICKS);
        // rock body, and a grassy hill behind the entrance porch
        for (int x = -36; x <= -14; x++) for (int z = -54; z <= -12; z++) for (int y = Y0 - 30; y <= Y0 - 7; y++) set(l, x, y, z, y < Y0 - 14 ? deep : stone);
        for (int x = -45; x <= -5; x++) for (int z = -54; z <= -19; z++) {
            double r = Math.sqrt((x + 25) * (x + 25) + (z + 36) * (z + 36));
            if (r > 18) continue;
            int h = (int) (9 * Math.sqrt(1 - (r / 18) * (r / 18)));
            for (int y = 0; y < h; y++) set(l, x, Y0 + y, z, st(y == h - 1 ? Blocks.GRASS_BLOCK : Blocks.DIRT));
        }
        // the entrance porch (clearly visible from the path): stone bricks, timber, lanterns, rails
        for (int x = -29; x <= -21; x++) for (int z = -18; z <= -14; z++) {
            set(l, x, Y0 - 1, z, bricks);
            boolean wall = x == -29 || x == -21 || z == -14 || z == -18;
            for (int y = Y0; y <= Y0 + 5; y++) set(l, x, y, z, wall ? brickAt(x, y) : (y == Y0 + 5 ? bricks : AIR));
        }
        for (int x = -30; x <= -20; x++) for (int z = -19; z <= -13; z++) set(l, x, Y0 + 6, z, slab(Blocks.STONE_BRICK_SLAB, false));
        for (int y = Y0; y <= Y0 + 3; y++) for (int x = -26; x <= -24; x++) set(l, x, y, -14, AIR);
        for (int y = Y0; y <= Y0 + 4; y++) { set(l, -27, y, -14, st(Blocks.STRIPPED_OAK_LOG)); set(l, -23, y, -14, st(Blocks.STRIPPED_OAK_LOG)); }
        for (int x = -27; x <= -23; x++) set(l, x, Y0 + 4, -14, st(Blocks.OAK_PLANKS));
        set(l, -28, Y0, -16, st(Blocks.BARREL)); set(l, -22, Y0, -16, st(Blocks.BARREL)); set(l, -22, Y0, -15, st(Blocks.CHEST));
        set(l, -27, Y0 + 4, -16, st(Blocks.LANTERN).setValue(LanternBlock.HANGING, true));
        set(l, -23, Y0 + 4, -16, st(Blocks.LANTERN).setValue(LanternBlock.HANGING, true));
        for (int z = -13; z <= -8; z++) set(l, -25, Y0, z, st(Blocks.RAIL));
        for (int sx = -1; sx <= 1; sx += 2) { int px = -25 + sx * 3; set(l, px, Y0, -13, st(Blocks.OAK_FENCE)); set(l, px, Y0 + 1, -13, st(Blocks.OAK_FENCE)); set(l, px, Y0 + 2, -13, st(Blocks.LANTERN)); }
        sign(l, -28, Y0, -11, 0, "MINE", "Danger!", "ШАХТА", "Опасно!");

        // stairs down (10 steps), flat tunnel with rails, slope with rails, a dead end
        for (int i = 0; i < 10; i++) slice(l, -18 - i, Y0 - 1 - i, face(Blocks.STONE_BRICK_STAIRS, Direction.SOUTH));
        for (int z = -28; z >= -36; z--) { slice(l, z, FLAT_Y, bricks); set(l, -25, FLAT_Y + 1, z, st(Blocks.RAIL)); }
        for (int j = 0; j < 10; j++) {
            int z = -37 - j, fy = FLAT_Y - 1 - j;
            slice(l, z, fy, bricks);
            set(l, -25, fy + 1, z, st(Blocks.RAIL).setValue(RailBlock.SHAPE, RailShape.ASCENDING_SOUTH));
        }
        for (int z = -47; z >= -50; z--) { slice(l, z, Y0 - 22, bricks); set(l, -25, Y0 - 21, z, st(Blocks.RAIL)); }
        box(l, -27, Y0 - 22, -51, -23, Y0 - 16, -51, bricks);
        // an iron grate, two layers thick, with proper connections: you cannot go deeper
        for (int layer = 0; layer < 2; layer++) {
            int z = -41 - layer, fy = FLAT_Y - 1 - (4 + layer);
            for (int x = -26; x <= -24; x++) for (int y = fy + 1; y <= fy + 4; y++)
                set(l, x, y, z, st(Blocks.IRON_BARS).setValue(IronBarsBlock.EAST, true).setValue(IronBarsBlock.WEST, true));
        }
        // dressing: the diary and a lantern, barrels, cobwebs, gravel
        set(l, -24, FLAT_Y + 4, -31, st(Blocks.LANTERN).setValue(LanternBlock.HANGING, true));
        lectern(l, -24, FLAT_Y + 1, -31, Direction.WEST, makeBook("Our diary", playerName,
                "Day 1.\n\nA new world! I found a great place for our house. Friend wants a tower.",
                "День 1.\n\nНовый мир! Я нашёл отличное место для дома. Друг хочет башню.",
                "Day 12.\n\nWe found a mine. Friend wants to go deeper. I think it is dangerous.",
                "День 12.\n\nМы нашли шахту. Друг хочет спуститься глубже. Я думаю, это опасно.",
                "Day 30.\n\nThe world feels strange. Some chunks are gone. Friend is not afraid.",
                "День 30.\n\nМир какой-то странный. Пропали чанки. Друг не боится.",
                "Day 41.\n\nThe sky turned purple. Friend says it is just a bug.",
                "День 41.\n\nНебо стало фиолетовым. Друг говорит, что это просто баг.",
                "I want to leave.\n\nI don't know how to tell him.",
                "Я хочу уйти.\n\nНе знаю, как ему сказать."));
        set(l, -26, FLAT_Y + 1, -34, st(Blocks.BARREL)); set(l, -26, FLAT_Y + 1, -35, st(Blocks.BARREL));
        set(l, -26, FLAT_Y + 4, -29, st(Blocks.COBWEB)); set(l, -24, FLAT_Y + 4, -33, st(Blocks.COBWEB)); set(l, -26, FLAT_Y + 4, -44, st(Blocks.COBWEB));
        set(l, -26, FLAT_Y + 1, -29, st(Blocks.GRAVEL)); set(l, -24, FLAT_Y + 1, -35, st(Blocks.GRAVEL));
    }
}
