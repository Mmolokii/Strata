package io.github.mmolokii.strata.world.jobs;

import io.github.mmolokii.strata.core.chunk.Chunk;
import io.github.mmolokii.strata.core.coord.ChunkPos;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;

/**
 * Bakes chunks on worker threads, nearest to the centre first. Any thread may call it.
 *
 * <p>The scheduler decides only when a chunk is baked, never what is in it. For that to hold, the
 * bake function must depend on nothing but the position and data that never changes, because
 * several threads call it at once and in no fixed order.
 *
 * <p>To cancel a request, cancel its future. A chunk that is already baking runs to the end, and
 * its result is thrown away.
 */
public final class ChunkScheduler implements AutoCloseable {

    /** Nearest first; for the same distance, in the order they were asked for. */
    private static final Comparator<Job> NEAREST_FIRST =
            Comparator.comparingLong(Job::distance).thenComparingLong(Job::order);

    private final Function<ChunkPos, Chunk> bake;
    private final List<Thread> workers = new ArrayList<>();

    /** Guards every field below. Never held while baking or completing a future. */
    private final Object lock = new Object();

    private final PriorityQueue<Job> queue = new PriorityQueue<>(NEAREST_FIRST);

    /** Requests that are queued or baking. */
    private final Map<ChunkPos, CompletableFuture<Chunk>> pending = new HashMap<>();

    private ChunkPos centre = new ChunkPos(0, 0, 0);
    private long requests;
    private boolean closed;

    /**
     * Starts the worker threads.
     *
     * @param bake makes the chunk at a position
     * @throws IllegalArgumentException if {@code threads} isn't positive
     */
    public ChunkScheduler(int threads, Function<ChunkPos, Chunk> bake) {
        if (threads < 1) {
            throw new IllegalArgumentException("Needs at least one thread, not " + threads);
        }
        this.bake = bake;
        for (int i = 0; i < threads; i++) {
            workers.add(Thread.ofPlatform().daemon().name("chunk-worker-" + i).start(this::work));
        }
    }

    /**
     * Asks for a chunk. Asking again before it's done returns the same future, so cancelling that
     * cancels it for everyone who asked.
     *
     * <p>The future completes on a worker thread: keep anything attached to it short. If the bake
     * fails, the future completes with its exception.
     *
     * @throws IllegalStateException if the scheduler is closed
     */
    public CompletableFuture<Chunk> request(ChunkPos position) {
        synchronized (lock) {
            if (closed) {
                throw new IllegalStateException("The chunk scheduler is closed");
            }
            CompletableFuture<Chunk> existing = pending.get(position);
            if (existing != null && !existing.isDone()) {
                return existing;
            }
            CompletableFuture<Chunk> result = new CompletableFuture<>();
            pending.put(position, result);
            queue.add(new Job(position, distanceTo(position), requests++, result));
            lock.notify();
            return result;
        }
    }

    /** Moves the centre, usually to the player's chunk, and puts the queue in its new order. */
    public void moveTo(ChunkPos newCentre) {
        synchronized (lock) {
            if (newCentre.equals(centre)) {
                return;
            }
            centre = newCentre;
            List<Job> jobs = List.copyOf(queue);
            queue.clear();
            for (Job job : jobs) {
                if (job.result.isDone()) {
                    pending.remove(job.position, job.result);
                } else {
                    queue.add(
                            new Job(job.position, distanceTo(job.position), job.order, job.result));
                }
            }
        }
    }

    /**
     * Cancels everything still queued, then waits for the chunks being baked to finish. Don't call
     * it from a worker thread.
     */
    @Override
    public void close() {
        List<Job> dropped;
        synchronized (lock) {
            closed = true;
            dropped = List.copyOf(queue);
            queue.clear();
            lock.notifyAll();
        }
        for (Job job : dropped) {
            job.result.cancel(false);
        }
        try {
            for (Thread worker : workers) {
                worker.join();
            }
        } catch (InterruptedException e) {
            // Stop waiting. The workers are daemons and end after the chunk they're on.
            Thread.currentThread().interrupt();
        }
    }

    private void work() {
        for (Job job = next(); job != null; job = next()) {
            try {
                Chunk chunk = bake.apply(job.position);
                forget(job);
                job.result.complete(chunk);
            } catch (Throwable e) {
                // Even an Error belongs to whoever asked, and must not end this thread.
                forget(job);
                job.result.completeExceptionally(e);
            }
        }
    }

    private void forget(Job job) {
        synchronized (lock) {
            pending.remove(job.position, job.result);
        }
    }

    /** Waits for the nearest job that is still wanted, or returns null once closed. */
    private @Nullable Job next() {
        synchronized (lock) {
            while (true) {
                while (queue.isEmpty()) {
                    if (closed) {
                        return null;
                    }
                    try {
                        lock.wait();
                    } catch (InterruptedException e) {
                        // Only close() ends a worker. A bake may have left this thread interrupted.
                    }
                }
                Job job = queue.remove();
                if (!job.result.isDone()) {
                    return job;
                }
                pending.remove(job.position, job.result);
            }
        }
    }

    /** Squared, which sorts the same. */
    private long distanceTo(ChunkPos position) {
        long dx = (long) position.x() - centre.x();
        long dy = (long) position.y() - centre.y();
        long dz = (long) position.z() - centre.z();
        return dx * dx + dy * dy + dz * dz;
    }

    private record Job(
            ChunkPos position, long distance, long order, CompletableFuture<Chunk> result) {}
}
