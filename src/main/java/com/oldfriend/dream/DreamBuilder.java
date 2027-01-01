package com.oldfriend.dream;

import com.oldfriend.registry.ModBlocks;
import com.oldfriend.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.*;

public final class DreamBuilder {
    public static final int Y0 = 64;
    public static final int N = 19;        // mine = N x N cells (bigger = harder to find the portal)
    public static final int PITCH = 4;     // 3 blocks of tunnel + 1 wall
    public static final int SHELL = 3;     // thick solid rock around everything, so no void is visible
    public static final int LEN = 120;     // corridor length
    public static final int CHEST_Z = LEN - 18;
    public static final double TRIGGER_Z = LEN - 17.0;
    public static final double FRIEND_Z = LEN - 4.5;
    private static final int F = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    public record Mine(BlockPos start, float yaw, BlockPos friend, BlockPos portal) {}

    private static BlockState wall(Random r) {
        int v = r.nextInt(1000);
        if (v < 25) return Blocks.COAL_ORE.defaultBlockState();
        if (v < 38) return Blocks.IRON_ORE.defaultBlockState();
        if (v < 46) return Blocks.REDSTONE_ORE.defaultBlockState();
        if (v < 50) return Blocks.GOLD_ORE.defaultBlockState();
        if (v < 55) return Blocks.GRAVEL.defaultBlockState();
        v = r.nextInt(100);
        if (v < 60) return Blocks.STONE.defaultBlockState();
        if (v < 80) return Blocks.COBBLESTONE.defaultBlockState();
        if (v < 90) return Blocks.ANDESITE.defaultBlockState();
        return Blocks.DEEPSLATE.defaultBlockState();
    }

    private static void set(ServerLevel l, BlockPos.MutableBlockPos mp, int x, int y, int z, BlockState s) {
        l.setBlock(mp.set(x, y, z), s, F);
    }

    private static void carve(ServerLevel l, BlockPos.MutableBlockPos mp, int x0, int z0, int w, int d) {
        for (int dx = 0; dx < w; dx++) for (int dz = 0; dz < d; dz++) for (int dy = 0; dy < 3; dy++)
            set(l, mp, x0 + dx, Y0 + dy, z0 + dz, Blocks.AIR.defaultBlockState());
    }

    // ------------------------------------------------------------------ dream 1: the mine
    public static Mine buildMine(ServerLevel l, Random rnd) {
        int size = N * PITCH + 1;
        BlockPos.MutableBlockPos mp = new BlockPos.MutableBlockPos();
        // solid block of rock, SHELL+ layers thick on every side (also above and below)
        for (int x = -SHELL; x < size + SHELL; x++) for (int z = -SHELL; z < size + SHELL; z++)
            for (int y = Y0 - SHELL - 1; y <= Y0 + 2 + SHELL + 1; y++)
                set(l, mp, x, y, z, wall(rnd));

        boolean[][] vis = new boolean[N][N], east = new boolean[N][N], south = new boolean[N][N];
        int[] DX = {1, -1, 0, 0}, DZ = {0, 0, 1, -1};
        Deque<int[]> st = new ArrayDeque<>();
        vis[0][0] = true; st.push(new int[]{0, 0});
        while (!st.isEmpty()) {
            int[] c = st.peek();
            List<Integer> dirs = new ArrayList<>(List.of(0, 1, 2, 3));
            Collections.shuffle(dirs, rnd);
            boolean moved = false;
            for (int d : dirs) {
                int nx = c[0] + DX[d], nz = c[1] + DZ[d];
                if (nx < 0 || nz < 0 || nx >= N || nz >= N || vis[nx][nz]) continue;
                if (nx > c[0]) east[c[0]][c[1]] = true;
                if (nx < c[0]) east[nx][nz] = true;
                if (nz > c[1]) south[c[0]][c[1]] = true;
                if (nz < c[1]) south[nx][nz] = true;
                vis[nx][nz] = true; st.push(new int[]{nx, nz}); moved = true; break;
            }
            if (!moved) st.pop();
        }
        // extra openings = loops, so the player can circle around the monster
        for (int cx = 0; cx < N; cx++) for (int cz = 0; cz < N; cz++) {
            if (cx + 1 < N && !east[cx][cz] && rnd.nextDouble() < 0.16) east[cx][cz] = true;
            if (cz + 1 < N && !south[cx][cz] && rnd.nextDouble() < 0.16) south[cx][cz] = true;
        }
        BlockState air = Blocks.AIR.defaultBlockState();
        for (int cx = 0; cx < N; cx++) for (int cz = 0; cz < N; cz++) {
            int x0 = 1 + cx * PITCH, z0 = 1 + cz * PITCH;
            carve(l, mp, x0, z0, 3, 3);
            if (east[cx][cz]) carve(l, mp, x0 + 3, z0, 1, 3);
            if (south[cx][cz]) carve(l, mp, x0, z0 + 3, 3, 1);
            // mine decor: wooden support beams, cobwebs, a few torches
            if (rnd.nextDouble() < 0.28) {
                set(l, mp, x0, Y0, z0, Blocks.OAK_FENCE.defaultBlockState());
                set(l, mp, x0, Y0 + 1, z0, Blocks.OAK_FENCE.defaultBlockState());
                set(l, mp, x0 + 2, Y0, z0, Blocks.OAK_FENCE.defaultBlockState());
                set(l, mp, x0 + 2, Y0 + 1, z0, Blocks.OAK_FENCE.defaultBlockState());
                for (int dx = 0; dx < 3; dx++) set(l, mp, x0 + dx, Y0 + 2, z0, Blocks.OAK_PLANKS.defaultBlockState());
            }
            if (rnd.nextDouble() < 0.10) set(l, mp, x0 + 1, Y0 + 2, z0 + 2, Blocks.COBWEB.defaultBlockState());
            if ((cx == 0 && cz == 0) || ((cx + cz) % 6 == 3 && rnd.nextBoolean()))
                set(l, mp, x0 + 2, Y0, z0 + 2, Blocks.TORCH.defaultBlockState());
        }

        // BFS from the start: the portal goes to the farthest cell, the friend sits halfway along the route
        int[][] dist = new int[N][N]; int[][][] par = new int[N][N][];
        for (int[] row : dist) Arrays.fill(row, -1);
        Deque<int[]> q = new ArrayDeque<>(); q.add(new int[]{0, 0}); dist[0][0] = 0;
        int[] far = {0, 0};
        while (!q.isEmpty()) {
            int[] c = q.poll(); int cx = c[0], cz = c[1];
            if (dist[cx][cz] > dist[far[0]][far[1]]) far = c;
            List<int[]> nb = new ArrayList<>();
            if (east[cx][cz]) nb.add(new int[]{cx + 1, cz});
            if (cx > 0 && east[cx - 1][cz]) nb.add(new int[]{cx - 1, cz});
            if (south[cx][cz]) nb.add(new int[]{cx, cz + 1});
            if (cz > 0 && south[cx][cz - 1]) nb.add(new int[]{cx, cz - 1});
            for (int[] n : nb) if (dist[n[0]][n[1]] < 0) { dist[n[0]][n[1]] = dist[cx][cz] + 1; par[n[0]][n[1]] = c; q.add(n); }
        }
        List<int[]> path = new ArrayList<>();
        for (int[] c = far; c != null; c = par[c[0]][c[1]]) path.add(c);
        Collections.reverse(path);
        int[] fc = path.get(Math.max(1, path.size() / 2));

        int px = 1 + far[0] * PITCH, pz = 1 + far[1] * PITCH;
        for (int dx = 0; dx < 3; dx++) for (int dz = 0; dz < 3; dz++) for (int dy = 0; dy < 3; dy++)
            set(l, mp, px + dx, Y0 + dy, pz + dz, ModBlocks.WHITE_PORTAL.get().defaultBlockState());

        return new Mine(new BlockPos(2, Y0, 2), east[0][0] ? -90f : 0f,
                new BlockPos(1 + fc[0] * PITCH + 1, Y0, 1 + fc[1] * PITCH + 1),
                new BlockPos(px + 1, Y0, pz + 1));
    }

    // ------------------------------------------------------------------ dream 2: the corridor
    public static void buildCorridor(ServerLevel l) {
        BlockPos.MutableBlockPos mp = new BlockPos.MutableBlockPos();
        Random rnd = new Random(1234);
        BlockState air = Blocks.AIR.defaultBlockState();
        BlockState bricks = Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState();
        BlockState cracked = Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS.defaultBlockState();
        BlockState rock = Blocks.BLACKSTONE.defaultBlockState();

        for (int x = 1 - SHELL - 1; x <= 3 + SHELL + 1; x++)
            for (int z = -SHELL - 1; z <= LEN + SHELL + 1; z++)
                for (int y = Y0 - SHELL - 1; y <= Y0 + 3 + SHELL + 1; y++) {
                    boolean inX = x >= 1 && x <= 3, inY = y >= Y0 && y <= Y0 + 3, inZ = z >= 0 && z <= LEN;
                    BlockState s;
                    if (inX && inY && inZ) s = air;
                    else if (inX && inZ && y == Y0 - 1) s = Blocks.DEEPSLATE_TILES.defaultBlockState();
                    else if ((inX && inY && (z == -1 || z == LEN + 1)) || (inZ && inY && (x == 0 || x == 4))
                            || (inX && inZ && y == Y0 + 4)) s = rnd.nextInt(5) == 0 ? cracked : bricks;
                    else s = rock;
                    set(l, mp, x, y, z, s);
                }

        // creepy decor
        for (int z = 2; z < LEN - 1; z++) {
            if (z % 7 == 3) for (int dz = 0; dz < 2; dz++) for (int y = Y0 + 1; y <= Y0 + 2; y++)
                set(l, mp, 0, y, z + dz, Blocks.IRON_BARS.defaultBlockState());          // barred "windows"
            if (z % 9 == 4) {
                set(l, mp, 2, Y0 + 3, z, Blocks.CHAIN.defaultBlockState());
                set(l, mp, 2, Y0 + 2, z, Blocks.CHAIN.defaultBlockState());
            }
            for (int x = 1; x <= 3; x++) {
                if (rnd.nextInt(100) < 5) set(l, mp, x, Y0 - 1, z, Blocks.RED_NETHER_BRICKS.defaultBlockState());   // blood
                if (x != 2 && rnd.nextInt(100) < 3) set(l, mp, x, Y0, z, Blocks.SKELETON_SKULL.defaultBlockState());
                if (x != 2 && rnd.nextInt(100) < 6) set(l, mp, x, Y0 + 3, z, Blocks.COBWEB.defaultBlockState());
            }
            for (int y = Y0; y <= Y0 + 3; y++) {
                if (rnd.nextInt(100) < 3 && z % 7 != 3 && z % 7 != 4) set(l, mp, 0, y, z, Blocks.NETHER_WART_BLOCK.defaultBlockState());
                if (rnd.nextInt(100) < 3) set(l, mp, 4, y, z, Blocks.RED_NETHER_BRICKS.defaultBlockState());
            }
            if (z % 16 == 8 && rnd.nextInt(10) < 6)
                set(l, mp, 2, Y0 + 3, z, Blocks.SOUL_LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
        }
        set(l, mp, 2, Y0 + 3, 3, Blocks.SOUL_LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));

        // the chest with the "memory" near the end of the corridor, with a lantern above it
        set(l, mp, 1, Y0 + 3, CHEST_Z, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
        BlockPos cp = new BlockPos(0, Y0, CHEST_Z);
        l.setBlock(cp, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.EAST), F);
        BlockEntity be = l.getBlockEntity(cp);
        if (be instanceof ChestBlockEntity chest) {
            chest.clearContent();
            chest.setItem(13, new ItemStack(ModItems.OLD_PHOTO.get()));
        }
    }

    /** White portal that appears at the start of the corridor when the chase begins. */
    public static void placeCorridorPortal(ServerLevel l) {
        BlockPos.MutableBlockPos mp = new BlockPos.MutableBlockPos();
        for (int x = 1; x <= 3; x++) for (int y = Y0; y <= Y0 + 3; y++) for (int z = 0; z <= 1; z++)
            set(l, mp, x, y, z, ModBlocks.WHITE_PORTAL.get().defaultBlockState());
    }
}
