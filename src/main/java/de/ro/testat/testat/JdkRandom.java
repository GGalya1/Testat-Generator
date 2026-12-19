package de.ro.testat.testat;

import java.util.List;
import java.util.Random;

/**
 * Same algorithms and sequence as {@code java.util.Random}, implemented here because TeaVM's Random gives
 * a different sequence. Only the methods used by the generator are implemented (checked in JdkRandomTest).
 *
 * <p>Sources: [JavaRandom], [Knuth97, sec. 3.2.1]. See QUELLEN.md.
 */
public final class JdkRandom extends Random {

    private static final long MULTIPLIER = 0x5DEECE66DL;
    private static final long ADDEND = 0xBL;
    private static final long MASK = (1L << 48) - 1;

    /** No initializer: Random's constructor calls setSeed before ours runs. */
    private long zustand;

    public JdkRandom(long seed) {
        super(seed);
        zustand = (seed ^ MULTIPLIER) & MASK;
    }

    @Override
    public void setSeed(long seed) {
        zustand = (seed ^ MULTIPLIER) & MASK;
    }

    @Override
    protected int next(int bits) {
        zustand = (zustand * MULTIPLIER + ADDEND) & MASK;
        return (int) (zustand >>> (48 - bits));
    }

    @Override
    public int nextInt() {
        return next(32);
    }

    @Override
    public int nextInt(int bound) {
        if (bound <= 0) {
            throw new IllegalArgumentException("bound must be positive");
        }
        int r = next(31);
        int m = bound - 1;
        if ((bound & m) == 0) { // power of two
            r = (int) ((bound * (long) r) >> 31);
        } else {
            for (int u = r; u - (r = u % bound) + m < 0; u = next(31)) {
                // reject so that all values are equally likely (as in the JDK)
            }
        }
        return r;
    }

    @Override
    public long nextLong() {
        return ((long) next(32) << 32) + next(32);
    }

    @Override
    public boolean nextBoolean() {
        return next(1) != 0;
    }

    /**
     * Like {@code Collections.shuffle(liste, rnd)} (same swaps): Fisher-Yates, Durstenfeld's version.
     *
     * <p>Sources: [Durstenfeld64], [Knuth97, sec. 3.4.2]. See QUELLEN.md.
     */
    public static <T> void mischen(List<T> liste, Random rnd) {
        for (int i = liste.size(); i > 1; i--) {
            int j = rnd.nextInt(i);
            T t = liste.get(i - 1);
            liste.set(i - 1, liste.get(j));
            liste.set(j, t);
        }
    }
}
