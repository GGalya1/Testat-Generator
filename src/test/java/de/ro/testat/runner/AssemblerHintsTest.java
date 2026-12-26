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
        error("cmp t0, t1", 1, "keine Flags", "beq t0, t1, label");
        error("bl f\nf:", 1, "jal ra, label");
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
        error(".data\nx: .word 1\n.text\nlw t0, x", 4, "z. B. 0(t1)", "für Labels zuerst la verwenden");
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

    /** Copied from a PDF: spaces are accepted, other characters are explained, because they look right on the screen. */
    @Test
    void pastedCharacters() {
        assertEquals(List.of(), ok("main:\n\u00A0 li\u00A0t0,\u20095\naddi t1, t0,\u200B 1"));
        error("li t0, 5\naddi t0, t0, \u20131", 2, "Strich '\u2013' ist kein Minus", "aus PDF/Word kopiert?");
        assertEquals(14, run("li t0, 5\naddi t0, t0, \u20131").meldungen().get(0).spalte());
        error("lw t0, \u22124(sp)", 1, "ist kein Minus");
        error(".data\ns: .string \u201EHallo\u201C\n.text\nla a0, s", 2, "Typografisches Anführungszeichen");
        // one error for each line, no second one that follows from it
        assertEquals(1, run("f: addi t0, t0, \u20131\nj f").meldungen().size());
        // the rest of the line is checked as usual
        assertEquals(2, run("addi t9, t0, \u20131").meldungen().size());
        // allowed in comments and strings
        assertEquals(List.of(), ok(".data\ns: .string \"a \u2013 \u201Eb\u201C\"  # \u2013 \u201Cc\u201D\n.text\nla a0, s\nli a7, 4\necall"));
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
        check(m.get(0), wrong, 8, "an der Zeile 6 es gesichert hat, sondern 4 Byte darüber", "Rücksprung in Zeile 10", "Adresse 0",
                "Aufruf von f in Zeile 1");
        // strict mode has its own message for this, only one of them is shown
        Report strict = CodeRunner.assembler(wrong, 1000, 0, true);
        assertEquals(1, strict.meldungen().size(), strict.text());
        assertTrue(strict.meldungen().get(0).text().startsWith("Aufrufkonvention"), strict.text());
    }

    /** power(b, e), body = base case without the label. */
    private static String power(String base) {
        return """
                li a0, 3
                li a1, 4
                jal ra, potenz
                j ende
                potenz:
                addi sp, sp, -8
                sw ra, 4(sp)
                sw a0, 0(sp)
                beqz a1, basis
                addi a1, a1, -1
                jal ra, potenz
                lw t0, 0(sp)
                mul a0, a0, t0
                lw ra, 4(sp)
                addi sp, sp, 8
                ret
                basis:
                li a0, 1
                """ + base + "ret\nende:\n";
    }

    /** ra is loaded from the wrong place because a function gave sp back changed: the place is its ret, not ra. */
    @Test
    void stackPointerNotRestored() {
        String[] part = {"potenz in Zeile 19", "sp 8 Byte tiefer", "Zeile 12 nicht den Wert, den Zeile 8 gesichert hat"};
        List<Message> m = ok(power(""));
        assertEquals(1, m.size(), m.toString());
        check(m.get(0), power(""), 19, part);
        m = ok(power("lw ra, 4(sp)\n")); // loading ra as well does not help
        part[0] = "potenz in Zeile 20";
        check(m.get(0), power("lw ra, 4(sp)\n"), 20, part);
        assertEquals(List.of(), ok(power("addi sp, sp, 8\n")));
        // the fault of another function; the rets above it are not to blame, in strict mode either
        String helper = """
                li a0, 4
                call f
                li a7, 10
                ecall
                f:
                addi sp, sp, -4
                sw ra, 0(sp)
                call g
                lw ra, 0(sp)
                addi sp, sp, 4
                ret
                g:
                addi sp, sp, -4
                ret
                """;
        check(ok(helper).get(0), helper, 14, "Rücksprung aus g in Zeile 14", "sp 4 Byte tiefer", "Rücksprung in Zeile 11");
        List<Message> strict = CodeRunner.assembler(power(""), 20_000, 0, true).meldungen();
        assertEquals(2, strict.size(), strict.toString());
        check(strict.get(0), power(""), 19, "sp ist beim Rücksprung aus potenz");
        check(strict.get(1), power(""), 16, "Rücksprung nach", part[1], "Beim Rücksprung aus potenz in Zeile 19");
    }

    /** sum(n) = n + sum(n-1) that saves two words in a frame of the given size. */
    private static String sum(int frame, int ra, int n) {
        return """
                li a0, 5
                jal ra, summe
                j ende
                summe:
                addi sp, sp, -%1$d
                sw ra, %2$d(sp)
                sw a0, %3$d(sp)
                beqz a0, raus
                addi a0, a0, -1
                jal ra, summe
                lw t0, %3$d(sp)
                add a0, a0, t0
                raus:
                lw ra, %2$d(sp)
                addi sp, sp, %1$d
                ret
                ende:
                """.formatted(frame, ra, n);
    }

    /** A call writes to the stack space of its caller: the place is that sw, for ra as for every other value. */
    @Test
    void stackSpaceOfAnotherCall() {
        List<Message> m = ok(sum(4, 0, 4));
        assertEquals(1, m.size(), m.toString());
        check(m.get(0), "sum(4, 0, 4)", 7, "Diese Zeile überschreibt", "die Rücksprungadresse, die Zeile 6", "nur 4 Byte reserviert", "zur Adresse 0");
        m = ok(sum(4, 4, 0)); // returns correctly, only the result is wrong
        assertEquals(1, m.size(), m.toString());
        check(m.get(0), "sum(4, 4, 0)", 6, "Diese Zeile überschreibt", "den Wert, den Zeile 7", "nur 4 Byte reserviert", "Zeile 11 liest danach");
        assertEquals(List.of(), ok(sum(8, 0, 4)));
        // no stack space at all
        String none = "addi sp, sp, -4\nsw a1, 0(sp)\ncall f\nlw a1, 0(sp)\nli a7, 10\necall\nf:\nsw s1, 0(sp)\nli s1, 3\nlw s1, 0(sp)\nret";
        none = "li a1, 7\nli s1, 2\n" + none;
        check(ok(none).get(0), none, 10, "keinen eigenen Platz reserviert", "den Zeile 4 davor", "Zeile 6 liest danach");
        // the caller saved it below sp, so the function is not to blame
        String below = "li a1, 7\nsw a1, -4(sp)\ncall f\nlw a1, -4(sp)\nli a7, 10\necall\nf:\naddi sp, sp, -4\nsw s0, 0(sp)\nlw s0, 0(sp)\naddi sp, sp, 4\nret";
        check(ok(below).get(0), below, 2, "unterhalb von sp", "nicht reserviert", "Zeile 9 überschreibt ihn beim Aufruf von f in Zeile 3");
        // in strict mode it is a violation
        Report strict = CodeRunner.assembler(sum(4, 4, 0), 20_000, 0, true);
        assertTrue(strict.fehler(), strict.text());
        assertEquals(1, strict.meldungen().size(), strict.text());
        check(strict.meldungen().get(0), "strict", 6, "Aufrufkonvention: Diese Zeile überschreibt");
    }

    private static String fibonacci(String keep, String use) {
        return "li a0, 7\ncall fib\nmv s0, a0\nj ende\nfib:\nli t1, 2\nblt a0, t1, raus\naddi sp, sp, -12\nsw ra, 8(sp)\nsw a0, 4(sp)\n"
                + "addi a0, a0, -1\ncall fib\n" + keep + "\nlw a0, 4(sp)\naddi a0, a0, -2\ncall fib\n" + use + "\nlw ra, 8(sp)\n"
                + "addi sp, sp, 12\nraus:\nret\nende:\n";
    }

    /** A function uses a register in which the caller still has a value. */
    @Test
    void registerLostInAFunction() {
        String t = fibonacci("mv t0, a0", "add a0, a0, t0");
        List<Message> m = ok(t);
        assertEquals(1, m.size(), m.toString());
        check(m.get(0), t, 17, "Diese Zeile liest t0", "Aufruf von fib in Zeile 16", "Zeile 13 einen anderen Wert");
        String s = fibonacci("mv s1, a0", "add a0, a0, s1"); // the function has to keep s1
        check(ok(s).get(0), s, 13, "Diese Zeile ändert s1", "Zeile 17 liest danach den falschen Wert");
        assertEquals(List.of(), ok(fibonacci("sw a0, 0(sp)", "lw t0, 0(sp)\nadd a0, a0, t0")));
        String restored = "li s1, 1\ncall f\nmv a0, s1\nli a7, 10\necall\nf:\naddi sp, sp, -8\nsw s1, 4(sp)\nsw a0, 0(sp)\nli s1, 5\nmv a0, s1\n"
                + "lw s1, 0(sp)\naddi sp, sp, 8\nret"; // saved, but loaded from the wrong place
        check(ok(restored).get(0), restored, 12, "Diese Zeile ändert s1", "steht der alte Wert nicht wieder darin");
        String argument = "li a1, 4\nli a0, 2\ncall f\nadd a0, a0, a1\nli a7, 10\necall\nf:\nli a1, 3\nmul a0, a0, a1\nret";
        check(ok(argument).get(0), argument, 4, "liest a1", "Zeile 8 einen anderen Wert");
        // values passed in any register on purpose, and values nobody reads again
        String end = "li a7, 10\necall\n";
        for (String c : List.of(
                "li t0, 1\ncall f\nmv a0, t0\n" + end + "f:\nli t0, 5\nret",                          // result in t0
                "li t0, 1\ncall f\nmv a0, t0\n" + end + "f:\naddi t0, t0, 5\nret",                    // argument and result
                "li s1, 0\ncall f\nbnez s1, x\nx:\n" + end + "f:\nli t0, 3\nbeqz t0, g\nli s1, 1\ng:\nret", // flag
                "li t0, 1\ncall f\nli t0, 2\nmv a0, t0\n" + end + "f:\nli t0, 5\nmv a0, t0\nret",
                "li s1, 1\ncall f\nmv a0, s1\n" + end
                        + "f:\naddi sp, sp, -4\nsw s1, 0(sp)\nli s1, 5\nmv a0, s1\nlw s1, 0(sp)\naddi sp, sp, 4\nret")) {
            assertEquals(List.of(), ok(c), c);
        }
    }

    /** Functions may write to the stack space of the caller if that is meant. */
    @Test
    void sharedStackSpaceIsAllowed() {
        String end = "li a7, 10\necall\n";
        for (String c : List.of(
                // array on the stack, passed as a pointer
                "addi sp, sp, -8\nli t0, 1\nsw t0, 0(sp)\nsw t0, 4(sp)\nmv a0, sp\ncall f\nlw a1, 0(sp)\nlw a2, 4(sp)\n" + end
                        + "f:\nli t0, 5\nsw t0, 0(a0)\nsb t0, 4(a0)\nret",
                // argument on the stack, result in the same place
                "addi sp, sp, -4\nli t0, 3\nsw t0, 0(sp)\ncall f\nlw a0, 0(sp)\n" + end + "f:\nlw t1, 0(sp)\naddi t1, t1, 1\nsw t1, 0(sp)\nret",
                // place for the result reserved by the caller
                "addi sp, sp, -4\ncall f\nlw a0, 0(sp)\n" + end + "f:\nli t1, 9\nsw t1, 0(sp)\nret",
                // place freed and used again by the next call
                "addi sp, sp, -4\nsw s0, 0(sp)\naddi sp, sp, 4\ncall f\ncall f\n" + end
                        + "f:\naddi sp, sp, -4\nsw a0, 0(sp)\nlw a0, 0(sp)\naddi sp, sp, 4\nret",
                // the function removes its argument from the stack
                "addi sp, sp, -8\nli t0, 3\nsw t0, 0(sp)\nsw t0, 4(sp)\ncall f\nlw a1, 0(sp)\n" + end + "f:\nlw a0, 0(sp)\naddi sp, sp, 4\nret",
                // frame pointer
                "li a0, 2\ncall f\n" + end + "f:\naddi sp, sp, -16\nsw ra, 12(sp)\nsw s0, 8(sp)\naddi s0, sp, 16\nsw a0, -16(s0)\ncall g\n"
                        + "lw a1, -16(s0)\nlw ra, 12(sp)\nlw s0, 8(sp)\naddi sp, sp, 16\nret\ng:\nret")) {
            assertEquals(List.of(), ok(c).stream().filter(m -> !m.text().startsWith("Lesen von")).toList(), c);
        }
    }

    /** Each other reason for a wrong ra has its own text and line. */
    @Test
    void reasonsForAWrongReturnAddress() {
        String main = "call f\nli a7, 10\necall\n";
        String save = "f:\naddi sp, sp, -8\nsw ra, 4(sp)\n";
        error(main + save + "call g\naddi sp, sp, 8\nret\ng:\nret", 9, "in Zeile 6 gesichert", "nicht wieder geladen");
        error(main + "f:\ncall g\naddi sp, sp, -4\nsw ra, 0(sp)\nlw ra, 0(sp)\naddi sp, sp, 4\nret\ng:\nret", 7, "sichert ra zu spät");
        // the value 6 in ra: no instruction there; one error with the reason, not a second message
        String slot = main + save + "li t0, 6\nsw t0, 4(sp)\nlw ra, 4(sp)\naddi sp, sp, 8\nret";
        error(slot, 8, "ungültige Adresse 0x00000006", "Diese Zeile überschreibt die Rücksprungadresse, die Zeile 6 gesichert hat");
        assertEquals(1, run(slot).meldungen().size());
        error(main + "f:\nli ra, 6\nret", 5, "Diese Zeile schreibt einen anderen Wert");
        error("addi sp, sp, -4\nsw zero, 0(sp)\nli t0, 6\nsw t0, 0(sp)\n" + main + "f:\nlw ra, 0(sp)\nret", 9, "hat es dort nicht gesichert");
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
                "call f\ncall g\nj ende\nf:\nli t0, 1\ng:\nret\nende:\n",               // f continues in g on purpose
                "call f\nj ende\nf: mv t1, sp\naddi sp, sp, -8\nmv sp, t1\nret\nende:\n", // sp restored from a register
                "call f\nli a7, 10\necall\nf: la ra, g\nret\ng: li a7, 10\necall",       // jump with ret on purpose
                "call f\nj ende\nf: addi sp, sp, -4\nsw ra, 0(sp)\nsw ra, 0(sp)\ncall g\nlw ra, 0(sp)\naddi sp, sp, 4\nret\n"
                        + "g: addi sp, sp, -4\nsw ra, 0(sp)\nlw ra, 0(sp)\naddi sp, sp, 4\nret\nende:\n")) { // same place used again
            assertEquals(List.of(), ok(c), c);
        }
    }
}
