package de.ro.testat.runner;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Typical mistakes in assembly: the message names the reason and the RISC-V way, at the right line. */
class AssemblerHintsTest {

    private static Report run(String code) {
        return CodeRunner.assembler(code, 20_000, 0);
    }

    /** First message is an error in this line and contains all parts. */
    private static void error(String code, int line, String... parts) {
        Report r = run(code);
        assertTrue(r.fehler(), "error expected: " + code);
        check(r.meldungen().get(0), code, line, parts);
    }

    private static void check(Message m, String code, int line, String... parts) {
        assertEquals(line, m.zeile(), code + "\n" + m);
        for (String part : parts) {
            assertTrue(m.text().contains(part), "'" + part + "' expected for\n" + code + "\nin: " + m.text());
        }
    }

    /** Runs without an error; returns the hints. */
    private static List<Message> ok(String code) {
        Report r = run(code);
        assertFalse(r.fehler(), code + "\n" + r.text());
        return r.meldungen();
    }

    @Test
    void instructionsOfArmAndMips() {
        error("mov t0, t1", 1, "'mov'", "mv t0, t1");
        error("ldr t0, [t1, #4]", 1, "'ldr'", "lw t0, 4(sp)");
        error("push {t0}", 1, "'push'", "addi sp, sp, -4");
        error("cmp t0, t1", 1, "keine Flags", "beq t0, t1, marke");
        error("bl f\nf:", 1, "jal ra, marke");
        error("bx lr", 1, "ret");
        error("lsr t0, t1, 2", 1, "srli t0, t1, 2");
        error("subi t0, t0, 1", 1, "addi t0, t0, -1");
        error("muli t0, t0, 2", 1, "li in ein Register", "dann mul");
        error("move t0, t1", 1, "mv t0, t1");
        error("syscall", 1, "ecall");
    }

    /** Every instruction in the list exists, so "meinten Sie" never names a wrong one. */
    @Test
    void listOfInstructions() {
        for (String s : AssemblerHints.INSTRUCTIONS) {
            for (Message m : RiscvParser.parse(s).meldungen()) {
                assertFalse(m.text().contains("Unbekannter Befehl"), s);
            }
        }
    }

    @Test
    void typosAndLabels() {
        error("adi t0, t0, 1", 1, "meinten Sie 'addi'?");
        error("bqe t0, t1, x\nx:", 1, "meinten Sie 'beq'?");
        error("rett", 1, "meinten Sie 'ret'?");
        error("li t0, 1\nende", 2, "Doppelpunkt: ende:");
        error("schleife addi t0, t0, 1", 1, "Doppelpunkt: schleife:");
        assertTrue(run("foo a0, a1").meldungen().get(0).text().endsWith("'foo'"));
        assertTrue(run("}").meldungen().get(0).text().endsWith("'}'"));
    }

    @Test
    void registers() {
        error("add r0, t0, t1", 1, "'r0'", "x0-x31");
        error("mv t0, lr", 1, "'lr'", "heißt ra");
        error("addi $t0, $t0, 1", 1, "'$t0'", "ohne '$'");
        error("li t7, 1", 1, "es gibt t0-t6");
        error("li a8, 1", 1, "es gibt a0-a7");
        assertTrue(run("li foo, 1").meldungen().get(0).text().endsWith("'foo'"));
    }

    @Test
    void memoryOperands() {
        error("sw 0(sp), t0", 1, "vertauscht", "sw t0, 0(sp)");
        error("lw 4(sp), t0", 1, "vertauscht", "lw t0, 4(sp)");
        for (String s : List.of("4[t1]", "[t1]", "[t1, 4]", "[t1, #4]")) {
            error("lw t0, " + s, 1, "Eckige Klammern", "4(t1)");
        }
        error("lw t0, t1(4)", 1, "vertauscht", "4(t1)");
        error("lw t0, t2(t1)", 1, "muss eine Zahl sein");
        error("lw t0, t1", 1, "z. B. 0(t1)");
        error("lw t0, 4", 1, "z. B. 0(t1)");
        error(".data\nx: .word 1\n.text\nlw t0, x", 4, "z. B. 0(t1)", "für Marken zuerst la verwenden");
    }

    @Test
    void charactersInALine() {
        error("addi t0, t0, #1", 1, "gefunden: 2", "Zahlen stehen ohne '#'");
        error("li t0, # -5", 1, "Zahlen stehen ohne '#'");
        error("addi t0, t0, 1;", 1, "';' gibt es in Assembler nicht");
        error("add t0, t0, t1; li t0, 1", 1, "in jeder Zeile steht ein Befehl");
        error("addi t0, t0, 1 @ Zähler", 1, "nicht mit '@'");
        assertFalse(run("addi t0, t0 # 1 dazu").text().contains("ohne '#'"));
        assertEquals(List.of(), ok("li t0, ';'   # ein ; und ein @ [im] Kommentar\nli t1, '@'\nli t2, '['\nli t3, '#'\nli t4, 1\nsw t0, '['(t4)"));
    }

    // --- returns to a wrong place, see CallTracker

    private static final String SQUARE = "quadrat:\nmul a0, a0, a0\nret\n";

    @Test
    void mainRunsIntoTheFunction() {
        error("li a0, 3\njal ra, quadrat\nmv s0, a0\n" + SQUARE, 3, "Schrittlimit", "Funktion quadrat hinein", "Aufruf in Zeile 2");
        error("li a0, 3\ncall quadrat\n" + SQUARE, 2, "Schrittlimit", "Aufruf in Zeile 2");
        // the program ends anyway: only a hint
        String twice = "li a0, 2\nli t0, 2\ncall quadrat\naddi t0, t0, -1\nbeqz t0, ende\n" + SQUARE + "ende:\n";
        List<Message> m = ok(twice);
        assertEquals(1, m.size(), m.toString());
        check(m.get(0), twice, 5, "Funktion quadrat hinein", "Aufruf in Zeile 3");
    }

    @Test
    void mainEndsWithRetAfterACall() {
        error("j main\n" + SQUARE + "main:\nli a0, 3\ncall quadrat\nret", 8, "Schrittlimit", "Aufruf in Zeile 7", "statt das Programm zu beenden");
    }

    @Test
    void overwrittenReturnAddress() {
        String main = "call f\nli a7, 10\necall\n";
        error(main + "f:\ncall g\nret\ng:\nret", 6, "Schrittlimit", "Aufruf in Zeile 5", "Aufruf von f in Zeile 1");
        // ra is loaded from the wrong place (0): the program ends too early
        String wrong = main + "f:\naddi sp, sp, -8\nsw ra, 0(sp)\nsw zero, 4(sp)\nlw ra, 4(sp)\naddi sp, sp, 8\nret";
        List<Message> m = ok(wrong);
        assertEquals(1, m.size(), m.toString());
        check(m.get(0), wrong, 10, "Adresse 0", "Aufruf von f in Zeile 1");
        // strict mode has its own message for this, only one of them is shown
        Report strict = CodeRunner.assembler(wrong, 1000, 0, true);
        assertEquals(1, strict.meldungen().size(), strict.text());
        assertTrue(strict.meldungen().get(0).text().startsWith("Aufrufkonvention"), strict.text());
    }

    @Test
    void endlessRecursion() {
        error("li a0, 3\ncall f\nli a7, 10\necall\nf:\naddi sp, sp, -4\nsw ra, 0(sp)\ncall f\nlw ra, 0(sp)\naddi sp, sp, 4\nret",
                8, "Schrittlimit", "Funktionsaufrufe noch offen", "Abbruchfall");
        error("loop:\naddi t0, t0, 1\njal ra, loop", 3, "zuletzt loop", "Sprung mit j");
        error("l: j l", 1, "Schrittlimit erreicht (Endlosschleife?), zuletzt hier");
    }

    /** Correct programs stay free of messages. */
    @Test
    void noFalseAlarm() {
        String recursion = "f:\naddi sp, sp, -8\nsw ra, 4(sp)\nsw a0, 0(sp)\nli t0, 2\nblt a0, t0, eins\naddi a0, a0, -1\njal ra, f\n"
                + "lw t0, 0(sp)\nmul a0, a0, t0\nj raus\neins:\nli a0, 1\nraus:\nlw ra, 4(sp)\naddi sp, sp, 8\nret\n";
        for (String c : List.of(
                "li a0, 3\njal ra, quadrat\nj ende\n" + SQUARE + "ende:\n",
                "li a0, 3\njal ra, quadrat\nli a7, 10\necall\n" + SQUARE,
                "li a0, 5\n" + recursion,                                             // only the function, started from above
                "li a0, 5\njal ra, f\nj ende\n" + recursion + "ende:\n",
                "addi sp, sp, -4\nsw ra, 0(sp)\ncall quadrat\nlw ra, 0(sp)\naddi sp, sp, 4\nret\n" + SQUARE, // main as a function
                "call f\nj ende\nf: mv t0, ra\ncall g\njr t0\ng: ret\nende:\n",        // ra saved in a register
                "call f\nj ende\nf: tail g\ng: ret\nende:\n",
                "la t0, f\njalr ra, 0(t0)\nj ende\nf: ret\nende:\n",
                "call f\ncall g\nj ende\nf:\nli t0, 1\ng:\nret\nende:\n")) {              // f continues in g on purpose
            assertEquals(List.of(), ok(c), c);
        }
    }
}
