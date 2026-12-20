package de.ro.testat.sheet;

import de.ro.testat.exercise.Exercise;
import de.ro.testat.util.JdkRandom;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * A test sheet: an ordered chain of exercises. Each exercise gets its own random generator derived from
 * seed and position, so changing exercise 3 keeps exercises 1 and 2.
 *
 * <pre>
 *   Testat t = Testat.builder("kodierung", "Befehlskodierung")
 *           .add(new AsmToMachineCode("B,J"))
 *           .add(new MachineCodeToAsm())
 *           .build();
 * </pre>
 */
public final class Testat {

    private final String id;
    private final String title;
    private final List<Exercise> exercises;

    private Testat(String id, String title, List<Exercise> exercises) {
        this.id = id;
        this.title = title;
        this.exercises = List.copyOf(exercises);
    }

    /**
     * @param id    short name without spaces (part of the seed and file names)
     * @param title heading on the sheet
     */
    public static Builder builder(String id, String title) {
        return new Builder(id, title);
    }

    public String id() {
        return id;
    }

    public String title() {
        return title;
    }

    public List<Exercise> exercises() {
        return exercises;
    }

    /** e.g. "asm2bin(B,J) bin2asm(zufall)" - for the assignment file. */
    public String describe() {
        return exercises.stream().map(Exercise::describe).collect(Collectors.joining(" "));
    }

    /** All preamble lines of the exercises, without duplicates, in order of first appearance. */
    public List<String> preamble() {
        // LinkedHashSet instead of stream().distinct(): distinct() does not remove duplicates in TeaVM
        Set<String> zeilen = new LinkedHashSet<>();
        for (Exercise e : exercises) {
            zeilen.addAll(e.preamble());
        }
        return List.copyOf(zeilen);
    }

    /** Generates all exercises for one seed. */
    public List<Exercise.Part> generate(long seed) {
        List<Exercise.Part> parts = new ArrayList<>();
        for (int i = 0; i < exercises.size(); i++) {
            parts.add(exercises.get(i).generate(new JdkRandom(subSeed(seed, i))));
        }
        return List.copyOf(parts);
    }

    /**
     * SplitMix64: independent seed per position; equals the (index+1)-th SplitMix64 output.
     *
     * <p>Sources: [Vigna], [SLF14]. See SOURCES.md.
     */
    static long subSeed(long seed, int index) {
        long z = seed + (index + 1) * 0x9E3779B97F4A7C15L;
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }

    public static final class Builder {
        private final String id;
        private final String title;
        private final List<Exercise> exercises = new ArrayList<>();

        private Builder(String id, String title) {
            if (id == null || !id.matches("[a-z0-9-]+")) {
                throw new IllegalArgumentException("Testat-ID nur aus a-z, 0-9 und '-': " + id);
            }
            this.id = id;
            this.title = title;
        }

        public Builder add(Exercise exercise) {
            exercises.add(exercise);
            return this;
        }

        public Builder addAll(List<Exercise> list) {
            exercises.addAll(list);
            return this;
        }

        public Testat build() {
            if (exercises.isEmpty()) {
                throw new IllegalStateException("Testat '" + id + "' hat keine Aufgaben.");
            }
            return new Testat(id, title, exercises);
        }
    }
}
