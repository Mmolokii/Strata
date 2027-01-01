package io.github.mmolokii.strata.world.jobs;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.mmolokii.strata.core.chunk.Chunk;
import io.github.mmolokii.strata.core.coord.ChunkPos;
import io.github.mmolokii.strata.core.noise.FractalNoise;
import io.github.mmolokii.strata.core.noise.Noise;
import io.github.mmolokii.strata.core.random.Rng;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * The time limit turns a deadlock into a failure. It needs its own thread, because join() ignores
 * the interrupt that JUnit would otherwise send.
 */
@Timeout(value = 60, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
class ChunkSchedulerTest {

    private static final ChunkPos ORIGIN = new ChunkPos(0, 0, 0);

    /** A small world: noise for shape, and a stream per chunk, as real generation uses them. */
    private static final Noise HEIGHT = new FractalNoise(21, "test.height", 40, 3);

    private static Chunk bake(ChunkPos pos) {
        Rng rng = Rng.of(21, "test.ore", pos.x(), pos.y(), pos.z());
        Chunk chunk = new Chunk(0);
        for (int i = 0; i < ChunkPos.VOLUME; i++) {
            var block = pos.block(i);
            if (block.y() < 20 * HEIGHT.at(block.x(), block.z())) {
                chunk.set(i, 1 + rng.nextInt(20));
            }
        }
        chunk.compact();
        return chunk;
    }

    private static List<ChunkPos> region() {
        List<ChunkPos> positions = new ArrayList<>();
        for (int x = -3; x < 3; x++) {
            for (int y = -1; y < 1; y++) {
                for (int z = -3; z < 3; z++) {
                    positions.add(new ChunkPos(x, y, z));
                }
            }
        }
        return positions;
    }

    private static long hash(Chunk chunk) {
        long hash = 0;
        for (int i = 0; i < ChunkPos.VOLUME; i++) {
            hash = hash * 31 + chunk.get(i);
        }
        return hash;
    }

    @Test
    void threadCountAndOrderNeverChangeAResult() {
        List<ChunkPos> region = region();
        List<Long> expected = region.stream().map(pos -> hash(bake(pos))).toList();
        assertTrue(expected.stream().distinct().count() > region.size() / 2);

        for (int threads : new int[] {1, 2, Runtime.getRuntime().availableProcessors()}) {
            for (int order = 0; order < 3; order++) {
                List<ChunkPos> shuffled = new ArrayList<>(region);
                Collections.shuffle(shuffled, new Random(order));
                try (ChunkScheduler scheduler =
                        new ChunkScheduler(threads, ChunkSchedulerTest::bake)) {
                    scheduler.moveTo(shuffled.getFirst());
                    Map<ChunkPos, CompletableFuture<Chunk>> requests = new HashMap<>();
                    shuffled.forEach(pos -> requests.put(pos, scheduler.request(pos)));
                    scheduler.moveTo(shuffled.getLast());
                    List<Long> actual =
                            region.stream()
                                    .map(pos ->
                                            hash(Objects.requireNonNull(requests.get(pos)).join()))
                                    .toList();
                    assertEquals(expected, actual, threads + " threads, order " + order);
                }
            }
        }
    }

    /** One worker, held on its first chunk so that the test can fill the queue behind it. */
    private static final class Held implements AutoCloseable {
        final List<ChunkPos> baked = Collections.synchronizedList(new ArrayList<>());
        final CountDownLatch started = new CountDownLatch(1);
        final CountDownLatch release = new CountDownLatch(1);
        final ChunkScheduler scheduler;
        final CompletableFuture<Chunk> first;

        Held() throws InterruptedException {
            scheduler =
                    new ChunkScheduler(
                            1,
                            pos -> {
                                baked.add(pos);
                                started.countDown();
                                awaitRelease();
                                return new Chunk(1);
                            });
            first = scheduler.request(ORIGIN);
            started.await();
        }

        private void awaitRelease() {
            try {
                release.await();
            } catch (InterruptedException e) {
                throw new IllegalStateException(e);
            }
        }

        /**
         * Lets the worker go, waits for {@code requests}, and returns what was baked after the
         * first.
         */
        List<ChunkPos> finish(List<CompletableFuture<Chunk>> requests) {
            release.countDown();
            requests.forEach(CompletableFuture::join);
            return List.copyOf(baked).subList(1, baked.size());
        }

        @Override
        public void close() {
            release.countDown();
            scheduler.close();
        }
    }

    private static ChunkPos at(int x) {
        return new ChunkPos(x, 0, 0);
    }

    @Test
    void bakesTheNearestFirstAndTiesInOrder() throws InterruptedException {
        try (Held held = new Held()) {
            List<ChunkPos> asked = List.of(at(5), at(-2), at(9), at(2), new ChunkPos(0, 1, 1));
            var requests = asked.stream().map(held.scheduler::request).toList();
            assertEquals(
                    List.of(new ChunkPos(0, 1, 1), at(-2), at(2), at(5), at(9)),
                    held.finish(requests));
        }
    }

    @Test
    void movingTheCentreReordersWhatIsQueued() throws InterruptedException {
        try (Held held = new Held()) {
            var requests =
                    List.of(at(1), at(5), at(9)).stream().map(held.scheduler::request).toList();
            held.scheduler.moveTo(at(8));
            held.scheduler.moveTo(at(8));
            assertEquals(List.of(at(9), at(5), at(1)), held.finish(requests));
        }
    }

    @Test
    void cancelledRequestsAreNeverBaked() throws InterruptedException {
        try (Held held = new Held()) {
            CompletableFuture<Chunk> early = held.scheduler.request(at(1));
            CompletableFuture<Chunk> late = held.scheduler.request(at(2));
            CompletableFuture<Chunk> kept = held.scheduler.request(at(3));
            early.cancel(false);
            held.scheduler.moveTo(at(1));
            late.cancel(false);
            assertEquals(List.of(at(3)), held.finish(List.of(kept)));
        }
    }

    @Test
    void aCancelledChunkCanBeAskedForAgain() throws InterruptedException {
        try (Held held = new Held()) {
            CompletableFuture<Chunk> cancelled = held.scheduler.request(at(1));
            cancelled.cancel(false);
            CompletableFuture<Chunk> again = held.scheduler.request(at(1));
            assertNotSame(cancelled, again);
            assertEquals(List.of(at(1)), held.finish(List.of(again)));
        }
    }

    @Test
    void cancellingWhileBakingDropsTheResult() throws InterruptedException {
        try (Held held = new Held()) {
            held.first.cancel(false);
            CompletableFuture<Chunk> next = held.scheduler.request(at(1));
            held.finish(List.of(next));
            assertTrue(held.first.isCancelled());
        }
    }

    @Test
    void askingTwiceBakesOnceButAskingLaterBakesAgain() throws InterruptedException {
        try (Held held = new Held()) {
            assertSame(held.first, held.scheduler.request(ORIGIN));
            CompletableFuture<Chunk> queued = held.scheduler.request(at(1));
            assertSame(queued, held.scheduler.request(at(1)));
            assertEquals(List.of(at(1)), held.finish(List.of(held.first, queued)));
            assertNotSame(queued, held.scheduler.request(at(1)));
        }
    }

    @Test
    void aFailedBakeReachesTheCallerAndTheWorkerCarriesOn() {
        AtomicInteger bakes = new AtomicInteger();
        try (ChunkScheduler scheduler =
                new ChunkScheduler(
                        1,
                        pos -> {
                            Thread.currentThread().interrupt();
                            if (bakes.getAndIncrement() == 0) {
                                throw new AssertionError("broken");
                            }
                            return new Chunk(7);
                        })) {
            CompletionException e =
                    assertThrows(CompletionException.class, () -> scheduler.request(ORIGIN).join());
            assertTrue(String.valueOf(e.getCause()).contains("broken"), e::toString);
            assertEquals(7, scheduler.request(ORIGIN).join().get(0));
        }
    }

    @Test
    void closingCancelsTheQueueAndFinishesWhatIsBaking() throws InterruptedException {
        try (Held held = new Held()) {
            CompletableFuture<Chunk> queued = held.scheduler.request(at(1));
            Thread closer = Thread.ofPlatform().start(held.scheduler::close);
            assertThrows(Exception.class, () -> queued.get(30, TimeUnit.SECONDS));
            assertTrue(queued.isCancelled());
            assertFalse(held.first.isDone());

            held.release.countDown();
            closer.join();
            assertTrue(held.first.isDone());
            assertEquals(List.of(ORIGIN), held.baked);
            assertThrows(IllegalStateException.class, () -> held.scheduler.request(at(2)));
        }
    }

    @Test
    void anInterruptedCloseStopsWaiting() throws InterruptedException {
        try (Held held = new Held()) {
            Thread.currentThread().interrupt();
            held.scheduler.close();
            assertTrue(Thread.interrupted());
            assertFalse(held.first.isDone());
        }
    }

    @Test
    void needsAtLeastOneThread() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new ChunkScheduler(0, ChunkSchedulerTest::bake));
    }
}
