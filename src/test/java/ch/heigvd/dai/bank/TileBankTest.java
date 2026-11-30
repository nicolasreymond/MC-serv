package ch.heigvd.dai.bank;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class TileBankTest {

    private static Tile tile(String name, byte marker) {
        return new Tile(name, 10, 20, new byte[] {'B', 'M', marker}, new int[] {100, 150, 200});
    }

    @Test
    void emptyBankListsNothing() {
        TileBank bank = new TileBank();
        assertTrue(bank.isEmpty());
        assertEquals(0, bank.size());
        assertTrue(bank.list().isEmpty());
        assertTrue(bank.get("ghost").isEmpty());
    }

    @Test
    void addGetListAndRemoveWork() {
        TileBank bank = new TileBank();
        assertTrue(bank.add(tile("zebra", (byte) 1)));
        assertTrue(bank.add(tile("alpha", (byte) 2)));

        assertEquals(2, bank.size());
        assertEquals("alpha", bank.get("alpha").orElseThrow().name());

        // list() renvoie un instantane trie par nom et non modifiable
        List<Tile> snapshot = bank.list();
        assertEquals(List.of("alpha", "zebra"), snapshot.stream().map(Tile::name).toList());
        assertThrows(UnsupportedOperationException.class, () -> snapshot.add(tile("beta", (byte) 3)));

        assertTrue(bank.remove("alpha"));
        assertFalse(bank.remove("alpha"));
        assertEquals(1, bank.size());
        // L'instantane deja recupere n'a pas change
        assertEquals(2, snapshot.size());
    }

    @Test
    void duplicateNameIsRejectedAndKeepsOriginalTile() {
        TileBank bank = new TileBank();
        assertTrue(bank.add(tile("forest", (byte) 1)));
        assertFalse(bank.add(tile("forest", (byte) 2)));

        assertArrayEquals(new byte[] {'B', 'M', 1}, bank.get("forest").orElseThrow().data());
    }

    @Test
    void defensiveCopiesProtectStoredTile() {
        byte[] raw = {'B', 'M', 1};
        int[] avg = {10, 20, 30};
        Tile stored = new Tile("safe", 4, 4, raw, avg);

        // Modifier les tableaux originaux ou ceux retournes ne doit pas alterer la tuile
        raw[2] = 99;
        avg[0] = 255;
        stored.data()[2] = 77;
        stored.averageColor()[0] = 0;

        assertArrayEquals(new byte[] {'B', 'M', 1}, stored.data());
        assertArrayEquals(new int[] {10, 20, 30}, stored.averageColor());
    }

    @Test
    void concurrentAddWithSameNameSucceedsExactlyOnce() throws Exception {
        TileBank bank = new TileBank();
        int threads = 16;
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger successes = new AtomicInteger();

        try (ExecutorService pool = Executors.newFixedThreadPool(threads)) {
            List<Future<?>> futures = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                byte marker = (byte) i;
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    try {
                        start.await();
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        return;
                    }
                    if (bank.add(tile("shared", marker))) {
                        successes.incrementAndGet();
                    }
                }));
            }

            ready.await();
            start.countDown();
            for (Future<?> f : futures) {
                f.get();
            }
        }

        assertEquals(1, successes.get());
        assertEquals(1, bank.size());
    }

    @Test
    void concurrentRemoveOfSameTileSucceedsExactlyOnce() throws Exception {
        TileBank bank = new TileBank();
        bank.add(tile("target", (byte) 1));

        int threads = 16;
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger successes = new AtomicInteger();

        try (ExecutorService pool = Executors.newFixedThreadPool(threads)) {
            List<Future<?>> futures = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    try {
                        start.await();
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        return;
                    }
                    if (bank.remove("target")) {
                        successes.incrementAndGet();
                    }
                }));
            }

            ready.await();
            start.countDown();
            for (Future<?> f : futures) {
                f.get();
            }
        }

        assertEquals(1, successes.get());
        assertTrue(bank.isEmpty());
    }

    @Test
    void concurrentMixedOperationsStayConsistent() throws Exception {
        TileBank bank = new TileBank();
        int threads = 8;
        int tilesPerThread = 25;

        try (ExecutorService pool = Executors.newFixedThreadPool(threads)) {
            List<Future<?>> futures = new ArrayList<>();
            for (int t = 0; t < threads; t++) {
                int id = t;
                futures.add(pool.submit(() -> {
                    for (int i = 0; i < tilesPerThread; i++) {
                        String name = "t" + id + "_" + i;
                        assertTrue(bank.add(tile(name, (byte) i)));
                        assertTrue(bank.get(name).isPresent());
                        bank.list();
                        if (i % 2 == 0) {
                            assertTrue(bank.remove(name));
                        }
                    }
                }));
            }
            for (Future<?> f : futures) {
                f.get();
            }
        }

        // Sur 25 tuiles par thread, les indices impairs (12 par thread) restent dans la banque
        assertEquals(threads * (tilesPerThread / 2), bank.size());
    }
}