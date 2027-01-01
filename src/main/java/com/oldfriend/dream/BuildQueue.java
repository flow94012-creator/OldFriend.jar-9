package com.oldfriend.dream;

import com.oldfriend.OldFriendMod;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayDeque;

/**
 * Big locations are built over several ticks (a few thousand blocks per tick), so the game does not freeze.
 * Everything is applied in the order it was queued; a Runnable can be queued too (it runs after all earlier blocks are placed).
 */
public final class BuildQueue {
    private static final class Op {
        final ServerLevel l; final long pos; final BlockState s; final Runnable r;
        Op(ServerLevel l, long pos, BlockState s, Runnable r) { this.l = l; this.pos = pos; this.s = s; this.r = r; }
    }
    private static final ArrayDeque<Op> Q = new ArrayDeque<>();
    private static final int BUDGET = 3500;

    public static void put(ServerLevel l, int x, int y, int z, BlockState s) { Q.add(new Op(l, BlockPos.asLong(x, y, z), s, null)); }

    public static void fill(ServerLevel l, int x1, int y1, int z1, int x2, int y2, int z2, BlockState s) {
        for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++)
            for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++)
                for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++) put(l, x, y, z, s);
    }

    public static void run(Runnable r) { Q.add(new Op(null, 0L, null, r)); }

    public static boolean busy() { return !Q.isEmpty(); }

    public static void tick() {
        int n = 0;
        while (!Q.isEmpty() && n < BUDGET) {
            Op o = Q.poll();
            n++;
            if (o.r != null) {
                try { o.r.run(); } catch (Throwable ex) { OldFriendMod.LOGGER.error("build step failed", ex); }
            } else {
                o.l.setBlock(BlockPos.of(o.pos), o.s, 18);
            }
        }
    }
}
