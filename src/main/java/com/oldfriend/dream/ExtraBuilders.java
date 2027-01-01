package com.oldfriend.dream;

import com.oldfriend.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.LecternBlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.SlabType;

import java.util.*;
import java.util.function.Consumer;

/** Dream 3 (flooded copy of the player's base) and dream 4 (the server lobby). Dream 5 is in FinalBuilder. */
public final class ExtraBuilders {
    public static final int Y0 = 64;
    /** Nickname of the player who is in the dream: used in books and on signs. */
    public static String playerName = "Player";
    static final BlockState AIR = Blocks.AIR.defaultBlockState();

    // ================================================================== shared helpers
    static void set(ServerLevel l, int x, int y, int z, BlockState s) { BuildQueue.put(l, x, y, z, s); }
    static void fill(ServerLevel l, int x1, int y1, int z1, int x2, int y2, int z2, BlockState s) { BuildQueue.fill(l, x1, y1, z1, x2, y2, z2, s); }
    static BlockState st(Block b) { return b.defaultBlockState(); }
    static BlockState face(Block b, Direction d) { return b.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, d); }
    static BlockState slab(Block b, boolean top) { return top ? b.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP) : b.defaultBlockState(); }

    /** Standing sign with text (4 lines). rot: 0 = text faces south, 4 = west, 8 = north, 12 = east. */
    static void sign(ServerLevel l, int x, int y, int z, int rot, String... lines) {
        BuildQueue.run(() -> {
            BlockPos p = new BlockPos(x, y, z);
            l.setBlock(p, Blocks.OAK_SIGN.defaultBlockState().setValue(StandingSignBlock.ROTATION, rot), 18);
            BlockEntity be = l.getBlockEntity(p);
            if (be instanceof SignBlockEntity sb) {
                SignText t = sb.getFrontText();
                for (int i = 0; i < 4 && i < lines.length; i++) t = t.setMessage(i, Component.literal(lines[i]));
                sb.setText(t, true);
                sb.setChanged();
            }
        });
    }

    static ItemStack makeBook(String title, String author, String... pages) {
        ItemStack st = new ItemStack(Items.WRITTEN_BOOK);
        CompoundTag tag = st.getOrCreateTag();
        tag.putString("title", title);
        tag.putString("author", author);
        tag.putBoolean("resolved", true);
        ListTag list = new ListTag();
        for (String p : pages) list.add(StringTag.valueOf(Component.Serializer.toJson(Component.literal(p))));
        tag.put("pages", list);
        return st;
    }

    static void lectern(ServerLevel l, int x, int y, int z, Direction dir, ItemStack book) {
        BuildQueue.run(() -> {
            BlockPos p = new BlockPos(x, y, z);
            l.setBlock(p, face(Blocks.LECTERN, dir).setValue(LecternBlock.HAS_BOOK, true), 18);
            if (l.getBlockEntity(p) instanceof LecternBlockEntity lb) lb.setBook(book);
        });
    }

    static void tree(ServerLevel l, int x, int z, int type, int h) {
        Block log = type == 0 ? Blocks.OAK_LOG : type == 1 ? Blocks.BIRCH_LOG : Blocks.SPRUCE_LOG;
        Block leaf = type == 0 ? Blocks.OAK_LEAVES : type == 1 ? Blocks.BIRCH_LEAVES : Blocks.SPRUCE_LEAVES;
        BlockState lf = leaf.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
        for (int y = 0; y < h; y++) set(l, x, Y0 + y, z, st(log));
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) for (int dy = h - 2; dy <= h + 1; dy++) {
            int d = dx * dx + dz * dz + (dy >= h ? (dy - h + 1) * (dy - h + 1) * 2 : 0);
            if (d <= 5 && !(dx == 0 && dz == 0 && dy < h)) set(l, x + dx, Y0 + dy, z + dz, lf);
        }
    }

    // ================================================================== DREAM 3: the flooded house
    public static final int R = 52;       // radius of the cavern
    public static final int UP = 28, DOWN = 8;
    public record HouseData(BlockPos spawn, List<BlockPos> fragments, BlockPos portal) {}

    private static double domeTop(double r) {
        double q = r / R;
        return DOWN + UP * Math.sqrt(Math.max(0.0, 1.0 - q * q));
    }

    /** Is this point really inside the cavern (and not in the rock rim or outside)? */
    public static boolean insideDome(double x, double y, double z) {
        double c = 6 + R, r = Math.sqrt((x - c) * (x - c) + (z - c) * (z - c));
        if (r > R - 3) return false;
        double base = Y0 - DOWN;
        return y >= base + 1 && y <= base + domeTop(r) - 2;
    }

    /**
     * Copies the area around the player's bed into a big round cavern (no box!), floods it up to the bed level, removes all lights.
     * Fragments and the portal are placed ONLY on cells that the player can really reach (flood-fill from the spawn).
     */
    public static void buildHouse(ServerLevel src, BlockPos bed, ServerLevel dst, Random rnd, Consumer<HouseData> done) {
        int W = 2 * R + 1, H = DOWN + UP + 1;
        int ox = bed.getX() - R, oz = bed.getZ() - R, oy = bed.getY() - DOWN;
        int dx0 = 6, dz0 = 6, dy0 = Y0 - DOWN;
        int cx = dx0 + R, cz = dz0 + R;
        BlockState water = st(Blocks.WATER);
        BlockPos.MutableBlockPos sp = new BlockPos.MutableBlockPos();

        // 1) rock shell around the cavern (only where needed: 4 blocks around the dome)
        for (int x = 0; x < W + 12; x++) for (int z = 0; z < W + 12; z++) {
            double r = Math.sqrt((x - cx) * (x - cx) + (z - cz) * (z - cz));
            if (r > R + 4.5) continue;
            double inTop = domeTop(r), outTop = domeTop(Math.max(0, r - 4)) + 4;
            for (int y = -4; y <= (int) outTop; y++) {
                boolean inside = r <= R && y >= 0 && y <= inTop;
                if (inside) continue;
                int v = rnd.nextInt(100);
                BlockState s = v < 40 ? st(Blocks.DEEPSLATE) : v < 60 ? st(Blocks.COBBLED_DEEPSLATE) : v < 78 ? st(Blocks.TUFF)
                        : v < 90 ? st(Blocks.STONE) : v < 96 ? st(Blocks.MOSS_BLOCK) : st(Blocks.BLACKSTONE);
                set(dst, x, dy0 + y, z, s);
            }
        }
        // 2) copy of the base: flooded up to the bed level, no light sources
        for (int x = 0; x < W; x++) for (int z = 0; z < W; z++) {
            double r = Math.sqrt((x - R) * (x - R) + (z - R) * (z - R));
            if (r > R) continue;
            int top = (int) domeTop(r);
            for (int y = 0; y <= Math.min(H - 1, top); y++) {
                sp.set(ox + x, oy + y, oz + z);
                BlockState s = src.getBlockState(sp);
                boolean flooded = oy + y <= bed.getY() - 2;      // the land around the bed stays dry and walkable
                BlockState out;
                if (s.isAir()) out = flooded ? water : s;
                else if (s.getFluidState().is(FluidTags.LAVA)) out = st(Blocks.OBSIDIAN);
                else if (s.getLightEmission() > 0 && s.getFluidState().isEmpty()) out = flooded ? water : AIR;
                else out = s;
                set(dst, dx0 + x, dy0 + y, dz0 + z, out);
            }
        }
        // 3) after everything is placed: find reachable spots
        BuildQueue.run(() -> {
            BlockPos spawn = new BlockPos(cx, Y0, cz);
            List<int[]> cells = reachable(dst, spawn, dx0, dz0, dy0, W, H);
            List<BlockPos> frags = new ArrayList<>();
            BlockPos portal = null;
            Collections.shuffle(cells, rnd);
            for (int[] c : cells) {
                BlockPos p = new BlockPos(c[0], c[1], c[2]);
                double dh = Math.sqrt((c[0] - cx) * (c[0] - cx) + (c[2] - cz) * (c[2] - cz));
                if (frags.size() < 3 && dh >= 14) {
                    boolean ok = true;
                    for (BlockPos o : frags) if (o.distSqr(p) < 18 * 18) ok = false;
                    if (ok) frags.add(p);
                }
                if (portal == null && dh >= 0.6 * R && c[3] > 40) portal = p;      // far away, hard to find
                if (frags.size() >= 3 && portal != null) break;
            }
            int i = 0;
            while (frags.size() < 3) frags.add(spawn.offset(4 + 3 * i++, 0, 4));
            if (portal == null) portal = spawn.offset(10, 0, 10);
            done.accept(new HouseData(spawn, frags, portal));
        });
    }

    /** Flood-fill over everything the player can walk or swim to. Returns {x,y,z,distance}. */
    private static List<int[]> reachable(ServerLevel l, BlockPos spawn, int dx0, int dz0, int dy0, int W, int H) {
        int SX = W + 12, SY = H + 12;
        boolean[] seen = new boolean[SX * SY * SX];
        List<int[]> out = new ArrayList<>();
        BlockPos.MutableBlockPos mp = new BlockPos.MutableBlockPos();
        int[] start = null;
        for (int dy = 0; dy >= -4 && start == null; dy--) for (int s = 0; s < 2 && start == null; s++) {
            int y = spawn.getY() + (s == 0 ? dy : -dy);
            if (stand(l, mp, spawn.getX(), y, spawn.getZ())) start = new int[]{spawn.getX(), y, spawn.getZ(), 0};
        }
        if (start == null) return out;
        ArrayDeque<int[]> q = new ArrayDeque<>();
        q.add(start);
        seen[idx(start[0], start[1] - dy0 + 4, start[2], SX, SY)] = true;
        int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        while (!q.isEmpty()) {
            int[] c = q.poll();
            out.add(c);
            for (int[] d : dirs) for (int dy = 1; dy >= -3; dy--) {
                int nx = c[0] + d[0], ny = c[1] + dy, nz = c[2] + d[1];
                if (nx < 1 || nz < 1 || nx >= SX - 1 || nz >= SX - 1) continue;
                int yi = ny - dy0 + 4;
                if (yi < 0 || yi >= SY) continue;
                int id = idx(nx, yi, nz, SX, SY);
                if (seen[id] || !stand(l, mp, nx, ny, nz)) continue;
                if (dy == 1 && !isPassable(l, mp, c[0], c[1] + 2, c[2])) continue;   // room to step up
                seen[id] = true;
                q.add(new int[]{nx, ny, nz, c[3] + 1});
                break;
            }
            // swimming up/down
            for (int dy = -1; dy <= 1; dy += 2) {
                int ny = c[1] + dy, yi = ny - dy0 + 4;
                if (yi < 0 || yi >= SY) continue;
                int id = idx(c[0], yi, c[2], SX, SY);
                if (seen[id] || !l.getBlockState(mp.set(c[0], c[1], c[2])).is(Blocks.WATER) || !stand(l, mp, c[0], ny, c[2])) continue;
                seen[id] = true;
                q.add(new int[]{c[0], ny, c[2], c[3] + 1});
            }
        }
        return out;
    }

    private static int idx(int x, int y, int z, int SX, int SY) { return (y * SX + z) * SX + x; }

    private static boolean isPassable(ServerLevel l, BlockPos.MutableBlockPos mp, int x, int y, int z) {
        mp.set(x, y, z);
        BlockState s = l.getBlockState(mp);
        return s.getCollisionShape(l, mp).isEmpty() && s.getFluidState().getType() != net.minecraft.world.level.material.Fluids.LAVA;
    }

    /** A spot where the player can stand or swim: body and head free, and floor below (or water). */
    private static boolean stand(ServerLevel l, BlockPos.MutableBlockPos mp, int x, int y, int z) {
        if (!isPassable(l, mp, x, y, z) || !isPassable(l, mp, x, y + 1, z)) return false;
        if (l.getBlockState(mp.set(x, y, z)).is(Blocks.WATER)) return true;
        return !isPassable(l, mp, x, y - 1, z) && !l.getBlockState(mp.set(x, y - 1, z)).is(net.minecraft.tags.BlockTags.LEAVES);
    }


    public static void placeColumnPortal(ServerLevel l, BlockPos p) {
        BuildQueue.run(() -> {
            l.setBlock(p, ModBlocks.WHITE_PORTAL.get().defaultBlockState(), 18);
            l.setBlock(p.above(), ModBlocks.WHITE_PORTAL.get().defaultBlockState(), 18);
        });
    }

    // ================================================================== DREAM 4: the lobby
    public static final int LOBBY_HALF = 60, LOBBY_FRIEND_Z = 52, LOBBY_EXIT_Z = -52;

    /** Local coordinates of a building: u = across the roof, v = along the ridge. rot 0: u=x, v=z; rot 1: u=z, v=x. */
    private static final class Loc {
        final ServerLevel l; final int cx, cz, rot;
        Loc(ServerLevel l, int cx, int cz, int rot) { this.l = l; this.cx = cx; this.cz = cz; this.rot = rot; }
        int X(int u, int v) { return rot == 0 ? cx + u : cx + v; }
        int Z(int u, int v) { return rot == 0 ? cz + v : cz + u; }
        void put(int u, int v, int y, BlockState s) { set(l, X(u, v), y, Z(u, v), s); }
        Direction dir(int du, int dv) {
            if (rot == 0) return du > 0 ? Direction.EAST : du < 0 ? Direction.WEST : dv > 0 ? Direction.SOUTH : Direction.NORTH;
            return du > 0 ? Direction.SOUTH : du < 0 ? Direction.NORTH : dv > 0 ? Direction.EAST : Direction.WEST;
        }
    }

    /** A pitched-roof house. kind: 0 notice hall, 1 cafe, 2 library, 3 dormitory, 4 empty home. */
    private static void cottage(ServerLevel l, int cx, int cz, int rot, int hu, int hv, int hw, Block wall, Block corner,
                                Block stairs, Block roofB, Block floorB, boolean doorPos, int kind) {
        Loc a = new Loc(l, cx, cz, rot);
        BlockState W = st(wall), C = st(corner), FL = st(floorB), RB = st(roofB);
        for (int u = -hu + 1; u <= hu - 1; u++) for (int v = -hv + 1; v <= hv - 1; v++) {
            for (int y = Y0; y <= Y0 + hw + hu; y++) a.put(u, v, y, AIR);
            a.put(u, v, Y0 - 1, FL);
        }
        for (int u = -hu; u <= hu; u++) for (int v = -hv; v <= hv; v++) {
            boolean eu = Math.abs(u) == hu, ev = Math.abs(v) == hv;
            if (!(eu || ev)) continue;
            for (int y = Y0; y < Y0 + hw; y++) a.put(u, v, y, eu && ev ? C : W);
            a.put(u, v, Y0 - 1, st(Blocks.STONE_BRICKS));
        }
        for (int v = -hv + 2; v <= hv - 2; v += 4) for (int s = -1; s <= 1; s += 2) for (int y = Y0 + 1; y <= Y0 + 2; y++) a.put(s * hu, v, y, st(Blocks.GLASS));
        for (int s = -1; s <= 1; s += 2) for (int t = -1; t <= 1; t += 2) for (int y = Y0 + 1; y <= Y0 + 2; y++) a.put(t * 2, s * hv, y, st(Blocks.GLASS));
        int dv = doorPos ? hv : -hv;
        Direction inward = a.dir(0, doorPos ? -1 : 1);
        a.put(0, dv, Y0, st(Blocks.SPRUCE_DOOR).setValue(DoorBlock.FACING, inward).setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER));
        a.put(0, dv, Y0 + 1, st(Blocks.SPRUCE_DOOR).setValue(DoorBlock.FACING, inward).setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
        a.put(0, dv, Y0 + 2, W);
        // gable triangles on both ends and the first row under the roof
        for (int s = -1; s <= 1; s += 2) for (int k = 0; k < hu; k++)
            for (int u = -hu + k; u <= hu - k; u++) a.put(u, s * hv, Y0 + hw + k, W);
        for (int v = -hv; v <= hv; v++) { a.put(-hu, v, Y0 + hw, W); a.put(hu, v, Y0 + hw, W); }
        // roof: stairs rising toward the ridge
        for (int k = 0; k <= hu; k++) {
            int uL = -hu - 1 + k, uR = hu + 1 - k, y = Y0 + hw + k;
            for (int v = -hv - 1; v <= hv + 1; v++) {
                a.put(uL, v, y, face(stairs, a.dir(1, 0)));
                a.put(uR, v, y, face(stairs, a.dir(-1, 0)));
            }
        }
        for (int v = -hv - 1; v <= hv + 1; v++) a.put(0, v, Y0 + hw + hu, RB);
        // lantern on a beam
        for (int u = -hu + 1; u <= hu - 1; u++) a.put(u, 0, Y0 + hw, st(Blocks.SPRUCE_PLANKS));
        a.put(0, 0, Y0 + hw - 1, st(Blocks.LANTERN).setValue(LanternBlock.HANGING, true));
        furnish(a, hu, hv, kind, doorPos);
    }

    private static void furnish(Loc a, int hu, int hv, int kind, boolean doorPos) {
        ServerLevel l = a.l;
        int back = doorPos ? -1 : 1;            // direction of the back wall along v
        int bv = back * (hv - 1);
        switch (kind) {
            case 0 -> {   // notice hall: bookshelves, notice signs (the server's last announcements), a lectern with a log
                for (int v = -hv + 2; v <= hv - 2; v++) { a.put(-hu + 1, v, Y0, st(Blocks.BOOKSHELF)); a.put(-hu + 1, v, Y0 + 1, st(Blocks.BOOKSHELF)); }
                a.put(0, bv, Y0, st(Blocks.SPRUCE_PLANKS));
                lectern(l, a.X(0, bv), Y0 + 1, a.Z(0, bv), a.dir(0, -back), makeBook("Server log", "Server",
                        "SERVER LOG\n\nWorld #4 reported corrupted. Chunks are disappearing.",
                        "ЖУРНАЛ СЕРВЕРА\n\nМир №4 повреждён. Чанки пропадают.",
                        "All players were moved to the lobby.\n\nTwo players are missing: " + playerName + " and Friend.",
                        "Всех игроков перенесли в лобби.\n\nПропали двое: " + playerName + " и Друг.",
                        "Last message from Friend:\n\n\"Wait for me. I will not leave.\"",
                        "Последнее сообщение Друга:\n\n«Подожди меня. Я не уйду.»",
                        "The lobby will be closed soon.\n\nPlease leave.",
                        "Лобби скоро закроют.\n\nПожалуйста, уходите."));
                sign(l, a.X(0, 0), Y0, a.Z(0, 0), 0, "NOTICE", "World 4 is", "ВНИМАНИЕ", "Мир 4 закрыт");
                sign(l, a.X(2, 0), Y0, a.Z(2, 0), 0, "Please do not", "enter the", "Не входите", "в мир 4");
            }
            case 1 -> {   // cafe: tables and chairs, last order still on the table
                for (int i = -1; i <= 1; i += 2) {
                    int v = i * 2;
                    a.put(-2, v, Y0, st(Blocks.SPRUCE_FENCE)); a.put(-2, v, Y0 + 1, slab(Blocks.SPRUCE_SLAB, false));
                    a.put(-2, v, Y0 + 2, st(Blocks.CANDLE));
                    a.put(-3, v, Y0, face(Blocks.SPRUCE_STAIRS, a.dir(1, 0))); a.put(-1, v, Y0, face(Blocks.SPRUCE_STAIRS, a.dir(-1, 0)));
                    a.put(2, v, Y0, st(Blocks.SPRUCE_FENCE)); a.put(2, v, Y0 + 1, slab(Blocks.SPRUCE_SLAB, false));
                    a.put(1, v, Y0, face(Blocks.SPRUCE_STAIRS, a.dir(1, 0))); a.put(3, v, Y0, face(Blocks.SPRUCE_STAIRS, a.dir(-1, 0)));
                }
                for (int u = -hu + 1; u <= hu - 1; u++) a.put(u, bv, Y0, st(Blocks.SPRUCE_PLANKS));       // counter
                a.put(-2, bv, Y0 + 1, st(Blocks.CAULDRON)); a.put(0, bv, Y0 + 1, st(Blocks.BARREL)); a.put(2, bv, Y0 + 1, st(Blocks.CAULDRON));
                sign(l, a.X(0, back * (hv - 3)), Y0, a.Z(0, back * (hv - 3)), 0, "CAFE", "Closed.", "КАФЕ", "Закрыто.");
            }
            case 2 -> {   // library: rows of shelves, reading nook
                for (int s = -1; s <= 1; s += 2) for (int v = -hv + 2; v <= hv - 2; v++) if (v != 0) {
                    a.put(s * (hu - 1), v, Y0, st(Blocks.BOOKSHELF)); a.put(s * (hu - 1), v, Y0 + 1, st(Blocks.BOOKSHELF)); a.put(s * (hu - 1), v, Y0 + 2, st(Blocks.BOOKSHELF));
                }
                for (int v = -hv + 2; v <= hv - 2; v += 3) { a.put(0, v, Y0, st(Blocks.BOOKSHELF)); a.put(0, v, Y0 + 1, st(Blocks.BOOKSHELF)); }
                a.put(-1, 0, Y0, face(Blocks.SPRUCE_STAIRS, a.dir(1, 0)));
                a.put(-2, 0, Y0, st(Blocks.RED_CARPET)); a.put(2, 0, Y0, st(Blocks.RED_CARPET));
            }
            case 3 -> {   // dormitory: a shared hall and two separate rooms (a wall between them), a bed in each
                for (int v = bv; v != bv - back * 5; v -= back) for (int y = Y0; y < Y0 + 4; y++) a.put(0, v, y, st(Blocks.SPRUCE_PLANKS));
                for (int sd = -1; sd <= 1; sd += 2) {
                    Block bed = sd < 0 ? Blocks.BLUE_BED : Blocks.RED_BED;
                    Direction toHead = a.dir(0, back);
                    a.put(sd * 2, bv - back, Y0, face(bed, toHead).setValue(BedBlock.PART, BedPart.FOOT));
                    a.put(sd * 2, bv, Y0, face(bed, toHead).setValue(BedBlock.PART, BedPart.HEAD));
                    a.put(sd * 3, bv, Y0, st(Blocks.BARREL));
                    a.put(sd * 3, bv - back * 3, Y0, face(Blocks.CHEST, a.dir(-sd, 0)));
                    a.put(sd * 1, bv - back * 4, Y0 + 2, st(Blocks.LANTERN).setValue(LanternBlock.HANGING, true));
                }
                sign(l, a.X(0, bv - back * 6), Y0, a.Z(0, bv - back * 6), 0, "Rooms", "1 | 2", "Комнаты", "1 | 2");
            }
            default -> {  // empty home: a table and a bed, nobody inside
                a.put(0, 0, Y0, st(Blocks.OAK_FENCE)); a.put(0, 0, Y0 + 1, slab(Blocks.OAK_SLAB, false));
                a.put(-1, 0, Y0, face(Blocks.OAK_STAIRS, a.dir(1, 0))); a.put(1, 0, Y0, face(Blocks.OAK_STAIRS, a.dir(-1, 0)));
                a.put(hu - 1, bv, Y0, st(Blocks.CHEST));
            }
        }
    }

    private static void lampPost(ServerLevel l, int x, int z, boolean soul) {
        for (int y = 0; y < 3; y++) set(l, x, Y0 + y, z, st(Blocks.COBBLESTONE_WALL));
        set(l, x, Y0 + 3, z, st(soul ? Blocks.SOUL_LANTERN : Blocks.LANTERN));
    }

    private static void bench(ServerLevel l, int x, int z, Direction facing) {
        set(l, x, Y0, z, face(Blocks.OAK_STAIRS, facing));
        Direction side = facing.getClockWise();
        set(l, x + side.getStepX(), Y0, z + side.getStepZ(), face(Blocks.OAK_STAIRS, facing));
    }

    private static boolean freeLobby(int x, int z) {
        if (Math.abs(x) <= 6 && Math.abs(z) <= 62) return false;                    // the paths
        if (Math.abs(x) >= 17 && Math.abs(x) <= 36 && Math.abs(z) <= 50) return false; // house rows
        if (x * x + z * z < 15 * 15) return false;                                  // plaza
        if (Math.abs(x) < 12 && Math.abs(z) > 38) return false;                      // pavilion and the gate
        return Math.abs(x) <= 54 && Math.abs(z) <= 54;
    }

    public static void buildLobby(ServerLevel l, Runnable done) {
        BlockState white = st(Blocks.WHITE_CONCRETE), grid = st(Blocks.LIGHT_GRAY_CONCRETE), quartz = st(Blocks.SMOOTH_QUARTZ);
        int H = LOBBY_HALF;
        for (int x = -H; x <= H; x++) for (int z = -H; z <= H; z++) {
            set(l, x, Y0 - 3, z, quartz); set(l, x, Y0 - 2, z, quartz);
            set(l, x, Y0 - 1, z, (x % 8 == 0 || z % 8 == 0) ? grid : white);
        }
        fill(l, -12, Y0, -12, 12, Y0 + 3, 12, AIR);
        for (int x = -1; x <= 1; x++) {
            for (int z = 8; z <= LOBBY_FRIEND_Z; z++) set(l, x, Y0 - 1, z, st(Blocks.LIGHT_BLUE_CONCRETE));
            for (int z = LOBBY_EXIT_Z; z <= -8; z++) set(l, x, Y0 - 1, z, st(Blocks.ORANGE_CONCRETE));
        }
        // plaza with a fountain
        for (int x = -9; x <= 9; x++) for (int z = -9; z <= 9; z++) {
            int d2 = x * x + z * z;
            if (d2 <= 81) set(l, x, Y0 - 1, z, d2 >= 64 ? st(Blocks.BLACK_CONCRETE) : quartz);
        }
        for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) {
            int d2 = x * x + z * z;
            if (d2 <= 9) set(l, x, Y0 - 1, z, d2 >= 5 ? st(Blocks.QUARTZ_BLOCK) : st(Blocks.WATER));
            if (d2 >= 5 && d2 <= 9) set(l, x, Y0, z, slab(Blocks.QUARTZ_SLAB, false));
        }
        for (int y = 0; y < 4; y++) set(l, 0, Y0 + y, 0, st(Blocks.QUARTZ_PILLAR));
        set(l, 0, Y0 + 4, 0, st(Blocks.SEA_LANTERN));
        for (int i = 0; i < 8; i++) {                                    // flower pots around the plaza
            double a = i * Math.PI / 4;
            Block[] pots = {Blocks.POTTED_POPPY, Blocks.POTTED_AZURE_BLUET, Blocks.POTTED_CORNFLOWER};
            set(l, (int) Math.round(Math.cos(a) * 7.5), Y0, (int) Math.round(Math.sin(a) * 7.5), st(pots[i % 3]));
        }
        for (int i = 0; i < 8; i++) {                                    // benches on the plaza
            double a = i * Math.PI / 4 + Math.PI / 8;
            int bx = (int) Math.round(Math.cos(a) * 6), bz = (int) Math.round(Math.sin(a) * 6);
            bench(l, bx, bz, Math.abs(bx) > Math.abs(bz) ? (bx > 0 ? Direction.WEST : Direction.EAST) : (bz > 0 ? Direction.NORTH : Direction.SOUTH));
        }
        // exit gate (an archway around the portal) - warm
        for (int s = -1; s <= 1; s += 2) for (int y = 0; y < 9; y++) {
            set(l, s * 4, Y0 + y, LOBBY_EXIT_Z - 2, st(y % 4 == 3 ? Blocks.CHISELED_QUARTZ_BLOCK : Blocks.QUARTZ_PILLAR));
            set(l, s * 4, Y0 + y, LOBBY_EXIT_Z - 3, st(Blocks.QUARTZ_PILLAR));
        }
        for (int x = -5; x <= 5; x++) { set(l, x, Y0 + 9, LOBBY_EXIT_Z - 2, st(Blocks.QUARTZ_BLOCK)); set(l, x, Y0 + 9, LOBBY_EXIT_Z - 3, st(Blocks.QUARTZ_BLOCK)); set(l, x, Y0 + 10, LOBBY_EXIT_Z - 2, slab(Blocks.QUARTZ_SLAB, false)); }
        for (int x = -3; x <= 3; x++) { set(l, x, Y0 + 8, LOBBY_EXIT_Z - 2, st(Blocks.SEA_LANTERN)); }
        for (int x = -1; x <= 1; x++) for (int y = Y0; y <= Y0 + 2; y++) for (int z = LOBBY_EXIT_Z - 3; z <= LOBBY_EXIT_Z - 2; z++)
            set(l, x, y, z, ModBlocks.WHITE_PORTAL.get().defaultBlockState());
        for (int x = -2; x <= 2; x++) { set(l, x, Y0, LOBBY_EXIT_Z + 1, face(Blocks.QUARTZ_STAIRS, Direction.NORTH)); }
        // pavilion around the friend
        int pz = LOBBY_FRIEND_Z;
        for (int x = -6; x <= 6; x++) for (int z = pz - 6; z <= pz + 6; z++) if (x * x + (z - pz) * (z - pz) <= 49) set(l, x, Y0 - 1, z, quartz);
        for (int sx = -1; sx <= 1; sx += 2) for (int sz = -1; sz <= 1; sz += 2) for (int y = 0; y < 6; y++)
            set(l, sx * 5, Y0 + y, pz + sz * 5, st(y == 0 || y == 5 ? Blocks.CHISELED_QUARTZ_BLOCK : Blocks.QUARTZ_PILLAR));
        for (int x = -6; x <= 6; x++) for (int z = -6; z <= 6; z++) {
            int ring = Math.max(Math.abs(x), Math.abs(z));
            if (ring > 6) continue;
            int y = ring >= 5 ? Y0 + 6 : ring >= 3 ? Y0 + 7 : Y0 + 8;
            set(l, x, y, pz + z, ring >= 5 ? slab(Blocks.QUARTZ_SLAB, false) : st(Blocks.QUARTZ_BLOCK));
        }
        set(l, 0, Y0 + 5, pz, st(Blocks.LANTERN).setValue(LanternBlock.HANGING, true));
        for (int x = -3; x <= 3; x += 2) { set(l, x, Y0 + 5, pz - 4, st(Blocks.SOUL_LANTERN).setValue(LanternBlock.HANGING, true)); }
        bench(l, 3, pz, Direction.WEST);
        bench(l, -4, pz + 2, Direction.EAST);
        set(l, -2, Y0, pz - 4, st(Blocks.POTTED_CORNFLOWER)); set(l, 2, Y0, pz - 4, st(Blocks.POTTED_AZURE_BLUET));

        // town: houses along both roads (all empty: everybody has left)
        cottage(l, -26, -14, 1, 5, 7, 4, Blocks.QUARTZ_BRICKS, Blocks.STRIPPED_BIRCH_LOG, Blocks.DEEPSLATE_TILE_STAIRS, Blocks.DEEPSLATE_TILES, Blocks.SPRUCE_PLANKS, true, 0);
        cottage(l, 26, -14, 1, 5, 7, 4, Blocks.SMOOTH_SANDSTONE, Blocks.STRIPPED_SPRUCE_LOG, Blocks.SPRUCE_STAIRS, Blocks.SPRUCE_PLANKS, Blocks.SPRUCE_PLANKS, false, 1);
        cottage(l, -26, 12, 1, 5, 7, 4, Blocks.WHITE_TERRACOTTA, Blocks.DARK_OAK_LOG, Blocks.DARK_OAK_STAIRS, Blocks.DARK_OAK_PLANKS, Blocks.DARK_OAK_PLANKS, true, 2);
        cottage(l, 26, 12, 1, 5, 7, 4, Blocks.QUARTZ_BRICKS, Blocks.STRIPPED_BIRCH_LOG, Blocks.STONE_BRICK_STAIRS, Blocks.STONE_BRICKS, Blocks.BIRCH_PLANKS, false, 3);
        cottage(l, -26, 34, 1, 4, 6, 4, Blocks.LIGHT_GRAY_CONCRETE, Blocks.POLISHED_ANDESITE, Blocks.BRICK_STAIRS, Blocks.BRICKS, Blocks.SPRUCE_PLANKS, true, 4);
        cottage(l, 26, 34, 1, 4, 6, 4, Blocks.SMOOTH_SANDSTONE, Blocks.STRIPPED_OAK_LOG, Blocks.DEEPSLATE_TILE_STAIRS, Blocks.DEEPSLATE_TILES, Blocks.OAK_PLANKS, false, 4);
        cottage(l, -26, -40, 1, 4, 6, 4, Blocks.WHITE_TERRACOTTA, Blocks.STRIPPED_SPRUCE_LOG, Blocks.SPRUCE_STAIRS, Blocks.SPRUCE_PLANKS, Blocks.SPRUCE_PLANKS, true, 4);
        cottage(l, 26, -40, 1, 4, 6, 4, Blocks.QUARTZ_BRICKS, Blocks.STRIPPED_DARK_OAK_LOG, Blocks.STONE_BRICK_STAIRS, Blocks.STONE_BRICKS, Blocks.DARK_OAK_PLANKS, false, 4);

        // lamp posts: cold blue along the road to him, warm along the road out
        for (int z = 18; z <= 48; z += 8) { lampPost(l, 3, z, true); lampPost(l, -3, z, true); }
        for (int z = -18; z >= -48; z -= 8) { lampPost(l, 3, z, false); lampPost(l, -3, z, false); }
        // trees in grass planters
        Random r = new Random(77);
        for (int x = -54; x <= 54; x += 9) for (int z = -54; z <= 54; z += 9) {
            int tx = x + r.nextInt(5) - 2, tz = z + r.nextInt(5) - 2;
            if (!freeLobby(tx, tz) || r.nextInt(100) < 25) continue;
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) set(l, tx + dx, Y0 - 1, tz + dz, st(Blocks.GRASS_BLOCK));
            tree(l, tx, tz, r.nextInt(3), 4 + r.nextInt(3));
            if (r.nextBoolean()) set(l, tx + 1, Y0, tz + 1, st(r.nextBoolean() ? Blocks.POPPY : Blocks.DANDELION));
        }
        // perimeter wall with pillars, lanterns and corner towers
        for (int i = -H + 1; i <= H - 1; i++) for (int y = 0; y < 7; y++) for (int t = 0; t < 2; t++) {
            BlockState w = st(y == 0 ? Blocks.STONE_BRICKS : (i + y) % 5 == 0 ? Blocks.CRACKED_STONE_BRICKS : Blocks.STONE_BRICKS);
            set(l, i, Y0 + y, -H + 1 + t, w); set(l, i, Y0 + y, H - 1 - t, w);
            set(l, -H + 1 + t, Y0 + y, i, w); set(l, H - 1 - t, Y0 + y, i, w);
        }
        for (int i = -H + 1; i <= H - 1; i += 2) {
            set(l, i, Y0 + 7, -H + 1, st(Blocks.STONE_BRICK_WALL)); set(l, i, Y0 + 7, H - 1, st(Blocks.STONE_BRICK_WALL));
            set(l, -H + 1, Y0 + 7, i, st(Blocks.STONE_BRICK_WALL)); set(l, H - 1, Y0 + 7, i, st(Blocks.STONE_BRICK_WALL));
        }
        for (int i = -H + 7; i <= H - 7; i += 8) for (int y = 0; y < 8; y++) {
            BlockState p = st(Blocks.QUARTZ_PILLAR);
            set(l, i, Y0 + y, -H + 2, p); set(l, i, Y0 + y, H - 2, p); set(l, -H + 2, Y0 + y, i, p); set(l, H - 2, Y0 + y, i, p);
            if (y == 7) {
                set(l, i, Y0 + 8, -H + 2, st(Blocks.LANTERN)); set(l, i, Y0 + 8, H - 2, st(Blocks.LANTERN));
                set(l, -H + 2, Y0 + 8, i, st(Blocks.LANTERN)); set(l, H - 2, Y0 + 8, i, st(Blocks.LANTERN));
            }
        }
        for (int sx = -1; sx <= 1; sx += 2) for (int sz = -1; sz <= 1; sz += 2) {
            int tx = sx * (H - 5), tz = sz * (H - 5);
            for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) for (int y = 0; y < 14; y++) {
                boolean edge = Math.abs(x) == 3 || Math.abs(z) == 3;
                set(l, tx + x, Y0 + y, tz + z, edge ? st(y % 5 == 4 ? Blocks.CHISELED_STONE_BRICKS : Blocks.STONE_BRICKS) : AIR);
            }
            for (int k = 0; k < 4; k++) for (int x = -3 + k; x <= 3 - k; x++) for (int z = -3 + k; z <= 3 - k; z++)
                if (Math.abs(x) == 3 - k || Math.abs(z) == 3 - k || k == 3) set(l, tx + x, Y0 + 14 + k, tz + z, st(Blocks.DEEPSLATE_TILES));
            set(l, tx, Y0 + 18, tz, st(Blocks.END_ROD));
            for (int y = 3; y < 12; y += 4) { set(l, tx + 3, Y0 + y, tz, st(Blocks.GLASS)); set(l, tx - 3, Y0 + y, tz, st(Blocks.GLASS)); }
        }
        // signs (the friend's messages and the way out)
        sign(l, -4, Y0, 5, 8, "Welcome to", "the LOBBY", "Добро пожаловать", "в ЛОББИ");
        sign(l, 4, Y0, 5, 8, "North: exit", "South: him", "Север: выход", "Юг: он");
        String[][] him = {
            {"Hey.", "You came back?", "Эй.", "Ты вернулся?"},
            {"I waited here", "for so long.", "Я ждал здесь", "так долго."},
            {"It got dark", "when you left.", "Стало темно,", "когда ты ушёл."},
            {"Please don't", "run away again.", "Не убегай", "снова, прошу."},
            {"Come closer.", "I'm right here.", "Подойди ближе.", "Я здесь."}};
        for (int i = 0; i < him.length; i++) sign(l, -2, Y0, 14 + i * 8, 8, him[i]);
        String[][] way = {
            {"EXIT", "this way", "ВЫХОД", "сюда"},
            {"You don't have", "to face him.", "Тебе не нужно", "с ним говорить."},
            {"Just leave.", "It's easy.", "Просто уйди.", "Это легко."},
            {"He will", "forget you.", "Он забудет", "тебя."},
            {"Or will he?", "", "Или нет?", ""}};
        for (int i = 0; i < way.length; i++) sign(l, 2, Y0, -14 - i * 8, 0, way[i]);
        BuildQueue.run(done);
    }
}
