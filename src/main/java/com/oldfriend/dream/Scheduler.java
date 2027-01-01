package com.oldfriend.dream;

import com.oldfriend.OldFriendMod;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

public final class Scheduler {
    private static final class Task { int left; final Runnable r; Task(int l, Runnable r) { left = l; this.r = r; } }
    private static final List<Task> ACTIVE = new ArrayList<>();
    private static final List<Task> NEW = new ArrayList<>();

    public static void later(int ticks, Runnable r) { NEW.add(new Task(ticks, r)); }

    public static void tick() {
        ACTIVE.addAll(NEW);
        NEW.clear();
        List<Runnable> due = new ArrayList<>();
        Iterator<Task> it = ACTIVE.iterator();
        while (it.hasNext()) {
            Task t = it.next();
            if (--t.left <= 0) { due.add(t.r); it.remove(); }
        }
        for (Runnable r : due) {
            try { r.run(); } catch (Throwable ex) { OldFriendMod.LOGGER.error("OldFriend task failed", ex); }
        }
    }
}
