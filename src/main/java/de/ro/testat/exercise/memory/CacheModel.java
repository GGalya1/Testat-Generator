package de.ro.testat.exercise.memory;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Cache model after Harris &amp; Harris: 32-bit byte addresses, 4-byte words, N-way set associative, LRU.
 * A new block goes into the first free way, otherwise it replaces the LRU block.
 *
 * <p>Sources: [HH21, ch. 8], [PH20, ch. 5]. See SOURCES.md.
 */
final class CacheModel {

    enum Policy {
        /** Write only to the cache (dirty bit); on a write miss load the block. */
        WRITE_BACK,
        /** Every write goes to memory; on a write miss the block is not loaded. */
        WRITE_THROUGH
    }

    /** Result of an access; verdraengt = tag of the replaced block or null. */
    record Access(int adresse, boolean schreiben, int satz, int tag, int weg, boolean hit, Integer verdraengt,
                   boolean verdraengtDirty, int bloeckeGelesen, int worteGeschrieben, int bloeckeGeschrieben) {
    }

    private static final class Line {
        boolean gueltig;
        int tag;
        boolean dirty;
        long zuletzt;
    }

    final int kapazitaet;
    final int blockBytes;
    final int wege;
    final int saetze;
    final Policy strategie;
    private final Line[][] zeilen;
    private long uhr;

    CacheModel(int kapazitaetBytes, int blockBytes, int wege, Policy strategie) {
        if (Integer.bitCount(kapazitaetBytes) != 1 || Integer.bitCount(blockBytes) != 1 || Integer.bitCount(wege) != 1
                || blockBytes < 4 || kapazitaetBytes < blockBytes * wege) {
            throw new IllegalArgumentException("Ungültige Cache-Parameter");
        }
        this.kapazitaet = kapazitaetBytes;
        this.blockBytes = blockBytes;
        this.wege = wege;
        this.saetze = kapazitaetBytes / blockBytes / wege;
        this.strategie = strategie;
        this.zeilen = new Line[saetze][wege];
        for (Line[] s : zeilen) {
            for (int w = 0; w < wege; w++) {
                s[w] = new Line();
            }
        }
    }

    CacheModel(int kapazitaetBytes, int blockBytes, int wege) {
        this(kapazitaetBytes, blockBytes, wege, Policy.WRITE_BACK);
    }

    /** New empty cache with the same parameters. */
    CacheModel leer() {
        return new CacheModel(kapazitaet, blockBytes, wege, strategie);
    }

    /** Misses of a read sequence on an empty cache with these parameters (this cache stays unchanged). */
    int misses(List<Integer> folge) {
        CacheModel c = leer();
        int m = 0;
        for (int a : folge) {
            m += c.lesen(a).hit() ? 0 : 1;
        }
        return m;
    }

    /** Same size and block, but fully associative (for classifying misses). */
    CacheModel vollAssoziativ() {
        return new CacheModel(kapazitaet, blockBytes, kapazitaet / blockBytes, strategie);
    }

    int bloecke() {
        return kapazitaet / blockBytes;
    }

    int worteProBlock() {
        return blockBytes / 4;
    }

    // --- address decomposition

    static final int BYTE_OFFSET_BITS = 2;

    int blockOffsetBits() {
        return log2(blockBytes / 4);
    }

    int satzBits() {
        return log2(saetze);
    }

    int tagBits() {
        return 32 - satzBits() - blockOffsetBits() - BYTE_OFFSET_BITS;
    }

    int blocknummer(int adr) {
        return Integer.divideUnsigned(adr, blockBytes);
    }

    int satz(int adr) {
        return Integer.remainderUnsigned(blocknummer(adr), saetze);
    }

    int tag(int adr) {
        return Integer.divideUnsigned(blocknummer(adr), saetze);
    }

    int blockOffset(int adr) {
        return (adr >>> 2) & (worteProBlock() - 1);
    }

    static int byteOffset(int adr) {
        return adr & 3;
    }

    /** First byte address of the block with tag tag in set satz. */
    int blockAdresse(int tag, int satz) {
        return (tag * saetze + satz) * blockBytes;
    }

    // --- accesses

    Access lesen(int adr) {
        return zugriff(adr, false);
    }

    Access zugriff(int adr, boolean schreiben) {
        uhr++;
        int s = satz(adr);
        int t = tag(adr);
        Line[] satz = zeilen[s];
        for (int w = 0; w < wege; w++) {
            if (satz[w].gueltig && satz[w].tag == t) {
                satz[w].zuletzt = uhr;
                int worte = 0;
                if (schreiben) {
                    if (strategie == Policy.WRITE_BACK) {
                        satz[w].dirty = true;
                    } else {
                        worte = 1;
                    }
                }
                return new Access(adr, schreiben, s, t, w, true, null, false, 0, worte, 0);
            }
        }
        // miss
        if (schreiben && strategie == Policy.WRITE_THROUGH) {
            return new Access(adr, true, s, t, -1, false, null, false, 0, 1, 0);
        }
        int ziel = -1;
        for (int w = 0; w < wege && ziel < 0; w++) {
            if (!satz[w].gueltig) {
                ziel = w;
            }
        }
        if (ziel < 0) {
            ziel = 0;
            for (int w = 1; w < wege; w++) {
                if (satz[w].zuletzt < satz[ziel].zuletzt) {
                    ziel = w;
                }
            }
        }
        Line z = satz[ziel];
        Integer alt = z.gueltig ? z.tag : null;
        boolean altDirty = z.gueltig && z.dirty;
        z.gueltig = true;
        z.tag = t;
        z.dirty = schreiben && strategie == Policy.WRITE_BACK;
        z.zuletzt = uhr;
        return new Access(adr, schreiben, s, t, ziel, false, alt, altDirty, 1, 0, altDirty ? 1 : 0);
    }

    /** Tag in set s, way w, or null (invalid). */
    Integer inhalt(int s, int w) {
        return zeilen[s][w].gueltig ? zeilen[s][w].tag : null;
    }

    boolean dirty(int s, int w) {
        return zeilen[s][w].gueltig && zeilen[s][w].dirty;
    }

    // --- 3C classification

    enum MissKind {
        HIT, COMPULSORY, CAPACITY, CONFLICT;

        String text() {
            return switch (this) {
                case HIT -> "--";
                case COMPULSORY -> "Compulsory";
                case CAPACITY -> "Capacity";
                case CONFLICT -> "Conflict";
            };
        }
    }

    /**
     * Classifies misses: first access = compulsory; capacity if a fully associative LRU cache of the same
     * size also misses; otherwise conflict.
     *
     * <p>Sources: [Hill87], [HS89]. See SOURCES.md.
     */
    static List<MissKind> klassifiziere(CacheModel leer, List<Integer> adressen) {
        CacheModel c = leer.leer();
        CacheModel voll = c.vollAssoziativ();
        Set<Integer> gesehen = new HashSet<>();
        List<MissKind> out = new ArrayList<>();
        for (int a : adressen) {
            boolean hit = c.lesen(a).hit();
            boolean vollHit = voll.lesen(a).hit();
            boolean neu = gesehen.add(c.blocknummer(a));
            out.add(hit ? MissKind.HIT : neu ? MissKind.COMPULSORY : !vollHit ? MissKind.CAPACITY : MissKind.CONFLICT);
        }
        return out;
    }

    // --- helpers

    static int log2(int x) {
        if (Integer.bitCount(x) != 1) {
            throw new IllegalArgumentException("keine Zweierpotenz: " + x);
        }
        return Integer.numberOfTrailingZeros(x);
    }

    /** "16 KiB", "64 Byte", "1 MiB" */
    static String groesse(long bytes) {
        if (bytes >= 1L << 30 && bytes % (1L << 30) == 0) {
            return (bytes >> 30) + "~GiB";
        }
        if (bytes >= 1L << 20 && bytes % (1L << 20) == 0) {
            return (bytes >> 20) + "~MiB";
        }
        if (bytes >= 1024 && bytes % 1024 == 0) {
            return (bytes >> 10) + "~KiB";
        }
        return bytes + "~Byte";
    }

    /** "direct-mapped", "2-way set associative", "vollassoziativ" (terms of the lecture) */
    String organisation() {
        if (wege == 1) {
            return "direct-mapped";
        }
        if (saetze == 1) {
            return "vollassoziativ";
        }
        return wege + "-way set associative";
    }

    /** "direct-mapped Cache", "vollassoziativer Cache" (after "Ein") */
    String name() {
        return organisation() + (organisation().equals("vollassoziativ") ? "er" : "") + " Cache";
    }

    /** Short description for exercise texts. */
    String beschreibung() {
        return groesse(kapazitaet) + " (" + (kapazitaet / 4) + "~Wörter), " + organisation() + ", Blockgröße "
                + (blockBytes / 4) + (blockBytes == 4 ? "~Wort" : "~Wörter") + " (" + blockBytes + "~Byte)";
    }
}
