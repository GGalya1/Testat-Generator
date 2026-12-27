package de.ro.testat.exercise.memory;

import de.ro.testat.exercise.Exercise;
import de.ro.testat.sheet.Templates;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MemoryTest {

    /** Every exercise and variant: deterministic, self-checks run, no solution in the exercise text. */
    @Test
    void allExercisesGenerateDeterministically() {
        List<Exercise> alle = List.of(
                new CacheParameters("vorwaerts"), new CacheParameters("rueckwaerts"),
                new CacheSimulation("direkt"), new CacheSimulation("assoziativ"), new CacheSimulation("voll"),
                new CacheProgram("schleife"), new CacheProgram("array"),
                new AccessTime(), new WritePolicy(), new VirtualMemory());
        for (Exercise e : alle) {
            for (long seed = 0; seed < 150; seed++) {
                long gemischt = seed * 0x9E3779B97F4A7C15L + 12345; // consecutive seeds give almost the same first random numbers
                Exercise.Part a = e.generate(new Random(gemischt));
                assertEquals(a, e.generate(new Random(gemischt)), e.describe() + " seed " + seed);
                assertTrue(!a.aufgabe().contains("Miss-Rate $"), e.describe());
            }
        }
    }

    /** This seed used to find no sequence for the fully associative cache with 8 blocks. */
    @Test
    void everySeedGivesASequence() {
        assertEquals(5, Templates.get("speicherhierarchie").orElseThrow().generate(0x90d9592d7d42f72dL).size());
        for (long seed = 0; seed < 3000; seed++) {
            for (CacheSimulation.Config k : CacheSimulation.VOLL) {
                CacheSimulation.folge(k, new Random(seed * 0x9E3779B97F4A7C15L));
            }
        }
    }

    /** "Not fully associative, so conflict" must not work as a rule, and capacity misses occur in both programs. */
    @Test
    void missKindsCannotBeGuessed() {
        int both = 0;
        int loop = 0;
        int array = 0;
        int allMiss = 0;
        for (long seed = 0; seed < 400; seed++) {
            long s = seed * 0x9E3779B97F4A7C15L;
            String kinds = new CacheSimulation(seed % 2 == 0 ? "direkt" : "assoziativ").generate(new Random(s)).antwort().split(" ")[0];
            both += kinds.contains("A") && kinds.contains("K") ? 1 : 0;
            loop += new CacheProgram("schleife").generate(new Random(s)).antwort().matches(".*=\\d+/0/\\d+") ? 0 : 1;
            String answer = new CacheProgram("array").generate(new Random(s)).antwort();
            array += answer.matches(".*=\\d+/0/\\d+") ? 0 : 1;
            allMiss += answer.matches("A (\\d+)/\\1, .*") ? 1 : 0;
        }
        assertTrue(both > 120 && both < 280, "Capacity und Conflict: " + both + " von 400");
        assertTrue(loop > 120 && array > 80, "Capacity: Schleife " + loop + ", Array " + array + " von 400");
        assertTrue(allMiss < 140, "Array, Cache A mit 100 % Misses: " + allMiss + " von 400");
    }

    /** Harris &amp; Harris example: direct mapped, 8 words, b = 1, loop 5x lw 0x4, 0xC, 0x8 -&gt; 3/15. */
    @Test
    void textbookLoopDirectMapped() {
        assertEquals(3L, (long) new CacheModel(32, 4, 1).misses(schleife(5, 0x4, 0xC, 0x8)));
    }

    /** Harris &amp; Harris: lw 0x4, 0x24 alternating, 5x: direct mapped 10/10, 2-way 2/10. */
    @Test
    void textbookConflictAndTwoWay() {
        List<Integer> f = schleife(5, 0x4, 0x24);
        assertEquals(10L, (long) new CacheModel(32, 4, 1).misses(f));
        assertEquals(2L, (long) new CacheModel(32, 4, 2).misses(f));
        List<CacheModel.MissKind> arten = CacheModel.klassifiziere(new CacheModel(32, 4, 1), f);
        assertEquals(8L, arten.stream().filter(x -> x == CacheModel.MissKind.CONFLICT).count());
    }

    /** Harris &amp; Harris: 8-word cache, direct mapped, b = 1: set 3 bits, tag 27 bits. */
    @Test
    void textbookBitWidths() {
        CacheModel c = new CacheModel(32, 4, 1);
        assertEquals(3L, (long) c.satzBits());
        assertEquals(27L, (long) c.tagBits());
        assertEquals(0L, (long) c.blockOffsetBits());
        CacheModel v = new CacheModel(32, 4, 8);
        assertEquals(0L, (long) v.satzBits());
        assertEquals(30L, (long) v.tagBits());
    }

    /** Cache model vs. the second LRU simulation for many random configurations and sequences. */
    @Test
    void modelMatchesIndependentLru() {
        Random r = new Random(1);
        for (int i = 0; i < 3000; i++) {
            int blockWorte = 1 << r.nextInt(3);
            int kapWorte = blockWorte << (2 + r.nextInt(3));
            int bloecke = kapWorte / blockWorte;
            int wege = 1 << r.nextInt(Integer.numberOfTrailingZeros(bloecke) + 1);
            CacheSimulation.Config k = new CacheSimulation.Config(kapWorte, blockWorte, wege);
            List<Integer> f = new ArrayList<>();
            for (int j = 0; j < 40; j++) {
                f.add(4 * r.nextInt(64));
            }
            CacheModel c = k.cache();
            boolean[] ref = CacheSimulation.lruUnabhaengig(k, f);
            for (int j = 0; j < f.size(); j++) {
                assertEquals(ref[j], c.lesen(f.get(j)).hit(), k + " Zugriff " + j);
            }
            // fully associative has no conflict misses
            assertTrue(CacheModel.klassifiziere(c.vollAssoziativ(), f).stream().noneMatch(x -> x == CacheModel.MissKind.CONFLICT));
        }
    }

    /** Address decomposition for many parameters and addresses (throws on mismatch). */
    @Test
    void addressSplitConsistent() {
        Random r = new Random(2);
        for (int i = 0; i < 2000; i++) {
            int kap = 1024 << r.nextInt(9);
            int block = 4 << r.nextInt(5);
            int wege = 1 << r.nextInt(4);
            CacheParameters.pruefe(new CacheModel(kap, block, wege), r.nextInt());
        }
    }

    private static List<Integer> schleife(int n, int... adr) {
        List<Integer> f = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            for (int a : adr) {
                f.add(a);
            }
        }
        return f;
    }

    /** Reference: a record without its own hashCode, i.e. the JDK's automatic one. */
    private record WithoutOwnHash(int kapWorte, int blockWorte, int wege) {
    }

    @Test
    void konfigHashWieJdkRecord() {
        List<CacheSimulation.Config> alle = new ArrayList<>(CacheSimulation.DIREKT);
        alle.addAll(CacheSimulation.ASSOZIATIV);
        alle.addAll(CacheSimulation.VOLL);
        Random r = new Random(7);
        for (int i = 0; i < 1000; i++) {
            alle.add(new CacheSimulation.Config(r.nextInt(), r.nextInt(), r.nextInt()));
        }
        for (CacheSimulation.Config k : alle) {
            assertEquals(new WithoutOwnHash(k.kapWorte(), k.blockWorte(), k.wege()).hashCode(), k.hashCode(), k.toString());
        }
    }
}
