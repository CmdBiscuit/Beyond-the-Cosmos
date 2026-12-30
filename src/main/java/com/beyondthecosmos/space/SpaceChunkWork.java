package com.beyondthecosmos.space;

import com.beyondthecosmos.BeyondTheCosmos;
import java.util.Comparator;
import java.util.PriorityQueue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.util.thread.BlockableEventLoop;

/** Space's chunk work that must run on the server's own thread. */
public final class SpaceChunkWork {
    private static final long MS_PER_LEVEL = 50;
    private static final long GO_NANOS = 4_000_000;

    private record Piece(Runnable work, long key, long order) {}

    private final BlockableEventLoop<Runnable> thread;
    private final ConcurrentLinkedQueue<Piece> told = new ConcurrentLinkedQueue<>();
    private final PriorityQueue<Piece> waiting = new PriorityQueue<>(Comparator.comparingLong(Piece::key).thenComparingLong(Piece::order));
    private final AtomicBoolean asked = new AtomicBoolean();
    private final AtomicLong count = new AtomicLong();
    public static volatile SpaceChunkWork space;

    public SpaceChunkWork(BlockableEventLoop<Runnable> thread) {
        this.thread = thread;
    }

    public void tell(Runnable work, int level) {
        long now = System.nanoTime() / 1_000_000;
        told.add(new Piece(work, now + Math.max(0, level) * MS_PER_LEVEL, count.incrementAndGet()));
        if (asked.compareAndSet(false, true)) thread.tell(this::go);
    }

    private void go() {
        asked.set(false);
        for (Piece piece; (piece = told.poll()) != null; ) waiting.add(piece);
        long until = System.nanoTime() + GO_NANOS;
        while (!waiting.isEmpty()) {
            try {
                waiting.poll().work().run();
            } catch (Exception e) {
                BeyondTheCosmos.LOGGER.error("Space chunk work failed", e);
            }
            if (System.nanoTime() >= until) break;
        }
        if ((!waiting.isEmpty() || !told.isEmpty()) && asked.compareAndSet(false, true)) thread.tell(this::go);
    }

    public int waiting() {
        return waiting.size() + told.size();
    }
}
