package de.ro.testat.exercise;

import java.util.List;
import java.util.Random;

/**
 * One exercise on the sheet. New types implement this interface and are registered in {@code sheet.Exercises}.
 *
 * The generator writes {@code \begin{task}} and {@code \begin{solution}} itself (class {@code tudaexercise});
 * an exercise only returns title, text and solution.
 *
 * Rule: {@link #generate} may only use randomness from {@code rng}, otherwise seeds are not reproducible.
 */
public interface Exercise {

    /** Short name for the command line and the assignment file, e.g. "asm2bin". */
    String id();

    /** Description with parameters, e.g. "asm2bin(B,J)" (assignment file). */
    default String describe() {
        return id();
    }

    /**
     * Extra preamble lines (packages, colours, commands), e.g. {@code "\\usepackage{tikz}"}.
     * Duplicates across exercises are added once, in {@code zusatz.tex}.
     */
    default List<String> preamble() {
        return List.of();
    }

    /** @param rng random generator for this exercise only */
    Part generate(Random rng);

    /**
     * @param titel   heading; the class adds "Aufgabe N:"
     * @param aufgabe LaTeX of the exercise text (without \begin{task})
     * @param loesung LaTeX of the solution (without \begin{solution})
     * @param frage   short version of the exercise for the assignment file
     * @param antwort short version of the solution for the assignment file
     */
    record Part(String titel, String aufgabe, String loesung, String frage, String antwort) {
    }
}
