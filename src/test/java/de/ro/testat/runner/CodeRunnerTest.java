package de.ro.testat.runner;

import de.ro.testat.exercise.control.Ast;
import de.ro.testat.exercise.control.CRenderer;
import de.ro.testat.exercise.control.Interpreter;
import de.ro.testat.exercise.control.ProgramGenerator;
import de.ro.testat.exercise.control.RiscvRenderer;
import de.ro.testat.exercise.control.Shape;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CodeRunnerTest {

    static {
        // as on the command line: without a large stack Java's StackOverflowError comes before our limit
        LargeStack.aktivieren();
    }

    // --- comparison with the generator

    /** Every assembly program from the generator runs in the code runner and gives the C-interpreter values. */
    @Test
    void generatedAssemblerRunsWithCorrectValues() {
        List<String> pool = List.of("t0", "a1", "a3");
        int n = 0;
        for (Shape s : Shape.values()) {
            for (long seed = 0; seed < 400; seed++) {
                Ast.Program p = ProgramGenerator.generate(s, new Random(seed * 7 + s.ordinal()));
                Interpreter.Result r = Interpreter.run(p);
                Map<String, String> regs = new LinkedHashMap<>();
                for (int i = 0; i < 3; i++) {
                    regs.put(p.vars().get(i).name(), pool.get(i));
                }
                for (boolean preserve : new boolean[]{true, false}) {
                    String asm = RiscvRenderer.render(p, regs, "t5", preserve, new Random(seed)).text();
                    RiscvParser.Program prog = RiscvParser.parse(asm);
                    assertTrue(prog.fehlerfrei(), prog.meldungen() + "\n" + asm);
                    RiscvMachine.Result e = RiscvMachine.run(prog, 100_000, 0);
                    assertTrue(!e.abgebrochen(), e.meldungen() + "\n" + asm);
                    for (int i = 0; i < 3; i++) {
                        assertEquals(r.value(p.vars().get(i)), e.ende()[RiscvParser.register(pool.get(i))], s + " " + seed + "\n" + asm);
                    }
                    assertEquals(RiscvMachine.SP_START, e.ende()[2], "sp wiederhergestellt");
                    n++;
                }
            }
        }
        assertTrue(n >= 4000);
    }

    /** Every C program from the generator (without declarations, as in the exercise) runs in the code runner. */
    @Test
    void generatedCRunsWithCorrectValues() {
        for (Shape s : Shape.values()) {
            for (long seed = 0; seed < 400; seed++) {
                Ast.Program p = ProgramGenerator.generate(s, new Random(seed * 13 + s.ordinal()));
                Interpreter.Result r = Interpreter.run(p);
                String c = CRenderer.program(p);
                CInterpreter.Result e = CInterpreter.run(CParser.parse(c), 1_000_000);
                assertTrue(!e.abgebrochen(), e.meldungen() + "\n" + c);
                for (Ast.Var v : p.vars()) {
                    if (e.variablen().containsKey(v.name())) {
                        assertEquals(Integer.toString(r.value(v)), e.variablen().get(v.name()), s + " " + seed + "\n" + c);
                    }
                }
                assertEquals(Integer.toString(r.value(p.vars().get(2))), e.variablen().get(p.vars().get(2).name()));
            }
        }
    }

    // --- assembly

    private static RiscvMachine.Result asm(String code) {
        RiscvParser.Program p = RiscvParser.parse(code);
        assertTrue(p.fehlerfrei(), p.meldungen().toString());
        return RiscvMachine.run(p, 100_000, 0);
    }

    private static List<Message> asmFehler(String code) {
        return RiscvParser.parse(code).meldungen();
    }

    @Test
    void assemblerInstructionsAndPseudos() {
        RiscvMachine.Result e = asm("""
                li t0, -7
                li t1, 3
                div t2, t0, t1      # -2
                rem t3, t0, t1      # -1
                srai t4, t0, 1      # -4
                srli t5, t0, 28     # 15
                li s0, 0x12345678
                lui s1, 0x12345
                addi s1, s1, 0x678
                bgt t1, t0, gross
                li a0, 99
                gross: neg a1, t1
                seqz a2, zero
                not a3, zero
                """);
        int[] x = e.ende();
        assertEquals(-2, x[RiscvParser.register("t2")]);
        assertEquals(-1, x[RiscvParser.register("t3")]);
        assertEquals(-4, x[RiscvParser.register("t4")]);
        assertEquals(15, x[RiscvParser.register("t5")]);
        assertEquals(0x12345678, x[RiscvParser.register("s0")]);
        assertEquals(0x12345678, x[RiscvParser.register("s1")]);
        assertEquals(0, x[RiscvParser.register("a0")], "bgt springt");
        assertEquals(-3, x[RiscvParser.register("a1")]);
        assertEquals(1, x[RiscvParser.register("a2")]);
        assertEquals(-1, x[RiscvParser.register("a3")]);
    }

    /** Constants as in the lecture (T1, "Handhabung von Konstanten"), limits as in LLVM. */
    @Test
    void assemblerTwelveBitImmediate() {
        assertEquals(0xFEEDA987, s0("lui s0, 0xFEEDB\naddi s0, s0, -1657"));
        assertEquals(0xFEEDA987, s0("lui s0, 0xFEEDB\naddi s0, s0, 0xFFFFF987"));
        assertEquals(0x0DCBFED0, s0("li s1, 0xF234012F\nxori s0, s1, 0xFFFFFFFF"));
        assertEquals(-2048, s0("addi s0, zero, 0xFFFFF800"));
        assertEquals(7, s0("li t0, 7\nli t1, 0x10010001\nsw t0, 0xFFFFFFFF(t1)\nlw s0, -1(t1)"));
        // the bits 0x987 are -1657: li would load another value
        for (String z : List.of("addi s2, s2, 0x987", "lw s2, 0x987(s2)", "sltiu s2, s2, 0b100110000111", "jalr ra, s2, 0x987")) {
            String text = asmFehler(z).get(0).text();
            assertTrue(text.contains("-1657 schreiben") && text.contains("den Wert 2439 dagegen mit li"), text);
        }
        assertTrue(asmFehler("addi t0, t0, 0x800").get(0).text().contains("-2048 schreiben"));
        assertTrue(asmFehler("addi t0, t0, 0xFFF").get(0).text().contains("-1 schreiben"));
        for (String z : List.of("2048", "2439", "-2049", "0x1000", "0xFFFFF7FF", "0x100000000", "5000")) {
            String text = asmFehler("addi t0, t0, " + z).get(0).text();
            assertTrue(text.startsWith("Wert " + z + " liegt außerhalb des erlaubten Bereichs -2048 .. 2047"), text);
        }
    }

    /** Functions above main as in the lecture (T1, "Beispielprogramm: RISC-V Assemblersprache"). */
    @Test
    void assemblerStartsAtMainBelowFunctions() {
        String quadrat = "quadrat:\n  mul a0, a0, a0\n  ret\n";
        String main = "main:\n  li a0, 5\n  jal quadrat\n  mv s0, a0\n  li a7, 10\n  ecall\n";
        assertEquals(25, s0(quadrat + main));
        assertEquals(25, s0(main + quadrat));
        assertTrue(CodeRunner.assembler(quadrat + main, 1000, 0).ablauf().startsWith("Start bei main, Programmende durch ecall"));
        assertFalse(CodeRunner.assembler(main + quadrat, 1000, 0).ablauf().contains("Start bei"));
        // with frame and ret, recursion and a second function above
        assertEquals(9, s0("""
                func:
                    addi sp, sp, -16
                    sw ra, 12(sp)
                    sw s0, 8(sp)
                    mv s0, a0
                    add a0, a1, a0
                    bge a1, zero, .L5
                .L1:
                    lw ra, 12(sp)
                    lw s0, 8(sp)
                    addi sp, sp, 16
                    jr ra
                .L5:
                    addi a1, a1, -1
                    mv a0, s0
                    call func
                    add a0, a0, s0
                    j .L1
                    .globl main
                main:
                    addi sp, sp, -16
                    sw ra, 12(sp)
                    li a1, 3
                    li a0, 2
                    call func
                    mv s0, a0
                    lw ra, 12(sp)
                    addi sp, sp, 16
                    ret
                """));
    }

    /** Code above main that leads to main belongs to the main program and must run. */
    @Test
    void assemblerStartsInTheFirstLineIfItLeadsToMain() {
        String quadrat = "quadrat:\n  mul a0, a0, a0\n  ret\n";
        String end = "  mv s0, a0\n  li a7, 10\n  ecall\n";
        assertEquals(9, s0("  li a0, 3\nmain:\n  jal quadrat\n" + end + quadrat));
        assertEquals(9, s0("  li a0, 3\n  j main\n" + quadrat + "main:\n  jal quadrat\n" + end));
        assertEquals(9, s0("  li a0, 3\n  la t0, main\n  jr t0\n" + quadrat + "main:\n  jal quadrat\n" + end));
        // a loop called main
        assertEquals(4, s0("  li a0, 0\nmain:\n  addi a0, a0, 1\n  li t0, 4\n  blt a0, t0, main\n" + end));
        // main in .data is not a jump target
        assertEquals(7, s0(".data\nmain: .word 7\n.text\n  la t0, main\n  lw a0, 0(t0)\n" + end));
    }

    /** Without main the first line is all we know: say so if it is a function. */
    @Test
    void assemblerHintIfTheProgramStartsInAFunction() {
        String quadrat = "quadrat:\n  mul a0, a0, a0\n  ret\n";
        List<Message> m = RiscvParser.parse(quadrat + "start:\n  li a0, 5\n  jal quadrat\n").meldungen();
        assertEquals(1, m.size());
        assertEquals(2, m.get(0).zeile());
        assertTrue(m.get(0).text().contains("in der Funktion quadrat"), m.get(0).text());
        assertEquals(List.of(), RiscvParser.parse("  li a0, 5\n  jal quadrat\n  li a7, 10\n  ecall\n" + quadrat).meldungen());
        assertEquals(List.of(), RiscvParser.parse(quadrat + "main:\n  jal quadrat\n").meldungen());
    }

    private static int s0(String code) {
        return asm(code).ende()[8];
    }

    @Test
    void assemblerFunctionsStackDataAndEcall() {
        RiscvMachine.Result e = asm("""
                .data
                feld: .word 5, 6, 7
                text: .asciz "ok"
                .text
                main:
                    la a0, feld
                    li a1, 3
                    call summe
                    mv s1, a0
                    li a7, 1
                    ecall
                    la a0, text
                    li a7, 4
                    ecall
                    li a7, 10
                    ecall
                    li s1, -1           # wird nicht mehr ausgeführt
                summe:
                    addi sp, sp, -4
                    sw ra, 0(sp)
                    li t1, 0
                l:  beqz a1, ende
                    lw t0, 0(a0)
                    add t1, t1, t0
                    addi a0, a0, 4
                    addi a1, a1, -1
                    j l
                ende:
                    mv a0, t1
                    lw ra, 0(sp)
                    addi sp, sp, 4
                    ret
                """);
        assertEquals(18, e.ende()[RiscvParser.register("s1")]);
        assertEquals("18ok", e.ausgabe());
        assertEquals(RiscvMachine.SP_START, e.ende()[2]);
        assertTrue(e.endeGrund().contains("ecall"));
    }

    @Test
    void assemblerReportsSyntaxErrorsWithLines() {
        List<Message> m = asmFehler("""
                li t0, 1
                addi t1, t0, 4096
                add t2, t0
                foo t0, t1, t2
                lw t3, t0
                beq t0, t1, nirgends
                add t7, t0, t1
                L1: nop
                L1: nop
                """);
        assertEquals(List.of(2, 3, 4, 5, 6, 7, 9), m.stream().map(Message::zeile).toList(), m.toString());
        assertTrue(m.get(0).text().contains("-2048 .. 2047"));
        assertTrue(m.get(4).text().contains("nicht definiert"), m.get(4).text());
        assertTrue(m.get(5).text().contains("Unbekanntes Register"));
        assertTrue(m.get(6).text().contains("doppelt"));
    }

    @Test
    void assemblerRuntimeErrorsAndEndlessLoop() {
        RiscvMachine.Result e = asm("""
                li t0, 1
                sw t0, 2(sp)
                """);
        assertTrue(e.abgebrochen());
        assertEquals(2, e.meldungen().get(0).zeile());
        RiscvMachine.Result loop = RiscvMachine.run(RiscvParser.parse("l: j l"), 1000, 0);
        assertTrue(loop.abgebrochen() && loop.endeGrund().contains("Endlosschleife"));
    }

    // --- C

    private static CInterpreter.Result c(String code) {
        return CInterpreter.run(CParser.parse(code), 1_000_000);
    }

    @Test
    void cFeatures() {
        CInterpreter.Result e = c("""
                #include <stdio.h>
                int g = 2;
                int fib(int n) { return n < 2 ? n : fib(n - 1) + fib(n - 2); }
                void fuelle(int a[], int n) { for (int i = 0; i < n; i++) a[i] = i * i; }
                int main(void) {
                    int a[4];
                    fuelle(a, 4);
                    int s = 0, k = 0;
                    do { s += a[k]; k++; } while (k < 4);
                    int m = -7 / 2, r = -7 % 2, sh = -8 >> 1;
                    int x = 0;
                    while (1) { x++; if (x == 3) continue; if (x > 5) break; }
                    printf("%d %d %x\\n", fib(10), s, 255);
                    g <<= 3;
                    return s;
                }
                """);
        assertTrue(!e.abgebrochen(), e.meldungen().toString());
        assertEquals("55 14 ff\n", e.ausgabe());
        assertEquals(14, e.rueckgabe());
        assertEquals("{0, 1, 4, 9}", e.variablen().get("a"));
        assertEquals("-3", e.variablen().get("m"));
        assertEquals("-1", e.variablen().get("r"));
        assertEquals("-4", e.variablen().get("sh"));
        assertEquals("6", e.variablen().get("x"));
        assertEquals("16", e.variablen().get("g"));
    }

    @Test
    void cSyntaxErrorsPointToTheRightPlace() {
        assertSyntax("int a = 3\nint b = 4;", 1, "';' fehlt");
        assertSyntax("if (a > 3 {\n a = 1;\n}", 1, "')' fehlt");
        assertSyntax("while (x < 3) {\n x++;\n", 1, "nicht mit '}' geschlossen");
        assertSyntax("float f = 1;", 1, "nur int");
        assertSyntax("a = 3;\nb = a +;", 2, "Ausdruck erwartet");
        assertSyntax("if (a = 3) {}\n3 = a;", 2, "Variable");
        assertSyntax("x = 1;\n} ", 2, "ohne passende");
    }

    private static void assertSyntax(String code, int zeile, String teil) {
        try {
            CParser.parse(code);
        } catch (CParser.SyntaxError f) {
            assertEquals(zeile, f.meldung().zeile(), f.getMessage());
            assertTrue(f.getMessage().contains(teil), f.getMessage());
            return;
        }
        throw new AssertionError("Syntaxfehler erwartet: " + code);
    }

    @Test
    void cRuntimeErrors() {
        assertLaufzeit("int a; int b = a + 1;", 1, "bevor sie einen Wert hat");
        assertLaufzeit("a = 1;\nb = c + 1;", 2, "nicht deklariert");
        assertLaufzeit("int a = 5;\nint b = a / (a - 5);", 2, "Division durch 0");
        assertLaufzeit("int f[3];\nf[3] = 1;", 2, "außerhalb");
        assertLaufzeit("i = 0;\nwhile (i < 3) { i = i * 1; }", 2, "Endlosschleife");
        assertLaufzeit("int f(int n) { return f(n + 1); }\nint main() { return f(0); }", 1, "Rekursion");
    }

    private static void assertLaufzeit(String code, int zeile, String teil) {
        CInterpreter.Result e = c(code);
        assertTrue(e.abgebrochen(), code);
        Message m = e.meldungen().stream().filter(x -> x.art() == Message.Kind.FEHLER).findFirst().orElseThrow();
        assertEquals(zeile, m.zeile(), m.text());
        assertTrue(m.text().contains(teil), m.text());
    }

    @Test
    void languageDetection() {
        assertEquals(CodeRunner.Language.C, CodeRunner.erkenne("x.txt", "a = 3;\nb = a * 2;"));
        assertEquals(CodeRunner.Language.ASM, CodeRunner.erkenne("x.txt", "li t0, 3   # Kommentar\naddi t0, t0, 1"));
        assertEquals(CodeRunner.Language.ASM, CodeRunner.erkenne("x.s", "a = 3;"));
        assertEquals(CodeRunner.Language.C, CodeRunner.erkenne("x.c", "li t0, 3"));
    }

    /** Addresses as in RARS: la, call, tail are two instructions, li two for more than 12 bits. */
    @Test
    void pseudobefehleBelegenAdressenWieInRars() {
        RiscvParser.Program p = RiscvParser.parse("""
                    li    a0, 5000      # 0x00400000, lui + addi
                    li    a3, -7        # 0x00400008, nur addi
                    auipc a1, 0         # 0x0040000C
                    call  f             # 0x00400010, auipc + jalr -> ra = 0x00400018
                    la    a2, f         # 0x00400018, auipc + addi
                    j     ende          # 0x00400020
                f:  ret                 # 0x00400024
                ende:
                """);
        assertTrue(p.fehlerfrei(), p.meldungen().toString());
        RiscvMachine.Result e = RiscvMachine.run(p, 1000, 0);
        assertEquals(0x0040000C, e.ende()[11]);
        assertEquals(0x00400018, e.ende()[1]);
        assertEquals(0x00400024, e.ende()[12]);
        assertEquals(0x00400028, p.adresse(p.befehle().size()));
        // jalr into the middle of a pseudo-instruction: no instruction starts there
        RiscvMachine.Result mitten = RiscvMachine.run(
                RiscvParser.parse("la t0, x\naddi t0, t0, -12\njalr zero, 0(t0)\nx:"), 100, 0); // x = 0x00400010
        assertTrue(mitten.meldungen().toString().contains("ungültige Adresse 0x00400004"), mitten.meldungen().toString());
    }

    @Test
    void oktalzahlenWieInC() {
        CInterpreter.Result e = CInterpreter.run(CParser.parse("int a = 010;\nint b = 0;\nint c = 0x10;\n"), 1000);
        assertEquals("8", e.variablen().get("a"));
        assertEquals("0", e.variablen().get("b"));
        assertEquals("16", e.variablen().get("c"));
        CParser.SyntaxError f = org.junit.jupiter.api.Assertions.assertThrows(CParser.SyntaxError.class,
                () -> CParser.parse("int a = 09;"));
        assertTrue(f.getMessage().contains("Oktalzahl"), f.getMessage());
    }

    // --- strict mode (calling convention)

    private static Report streng(String asm) {
        return CodeRunner.assembler(asm, CodeRunner.MAX_SCHRITTE_ASM, 0, true);
    }

    /** Recursion following the convention, t registers saved before the call, tail call: no violation. */
    @Test
    void strengOhneVerstoss() {
        String asm = """
                main:
                    addi a0, zero, 5
                    addi t0, zero, 1
                    addi sp, sp, -4
                    sw   t0, 0(sp)          # t0 über den Aufruf retten
                    jal  ra, fak
                    lw   t0, 0(sp)
                    addi sp, sp, 4
                    add  s1, a0, t0
                    call weiter
                    li   a7, 10
                    ecall
                fak:
                    addi t0, zero, 2
                    blt  a0, t0, basis
                    addi sp, sp, -8
                    sw   ra, 4(sp)
                    sw   s0, 0(sp)
                    addi s0, a0, 0
                    addi a0, a0, -1
                    jal  ra, fak
                    mul  a0, a0, s0
                    lw   s0, 0(sp)
                    lw   ra, 4(sp)
                    addi sp, sp, 8
                    jalr zero, 0(ra)
                basis:
                    addi a0, zero, 1
                    jalr zero, 0(ra)
                weiter:
                    tail zurueck            # Endaufruf: zurueck springt direkt zum Aufrufer von weiter
                zurueck:
                    addi a0, zero, 0
                    ret
                """;
        Report b = streng(asm);
        assertFalse(b.fehler(), b.text());
        assertTrue(b.text().contains("6 Aufrufe geprüft, keine Verstöße."), b.text());
        assertTrue(b.text().contains("s1   x9  =         121"), b.text());
    }

    @Test
    void strengMeldetSRegisterSpUndTRegister() throws Exception {
        String asm = new String(CodeRunnerTest.class.getResourceAsStream("/runner/asm-calling-convention.s").readAllBytes(),
                java.nio.charset.StandardCharsets.UTF_8);
        Report b = streng(asm);
        String t = b.text();
        assertTrue(b.fehler(), t);
        assertTrue(t.contains("1 Aufruf geprüft, 4 Verstöße"), t);
        assertTrue(t.contains("FEHLER in Zeile 12: Aufrufkonvention: t0 wird gelesen, bevor die Funktion f"), t);
        assertTrue(t.contains("FEHLER in Zeile 16: Aufrufkonvention: s0 hat beim Rücksprung aus f den Wert 4, "
                + "beim Aufruf in Zeile 6 war es 7"), t);
        assertTrue(t.contains("FEHLER in Zeile 16: Aufrufkonvention: sp ist beim Rücksprung"), t);
        assertTrue(t.contains("FEHLER in Zeile 7: Aufrufkonvention: t0 wird gelesen, wurde aber seit dem Aufruf von f"), t);

        // without --streng: no message, and the values are the same in both cases
        Report normal = CodeRunner.assembler(asm, CodeRunner.MAX_SCHRITTE_ASM, 0);
        assertFalse(normal.fehler(), normal.text());
        assertFalse(normal.text().contains("Aufrufkonvention"), normal.text());
        RiscvParser.Program p = RiscvParser.parse(asm);
        assertArrayEquals(RiscvMachine.run(p, 1000, 0).ende(), RiscvMachine.runMitKonvention(p, 1000, 0).ende());
    }

    /** The lecture (T1, "Register auf Stack zwischenspeichern") also saves t0 and t1: not necessary, but correct. */
    @Test
    void strengErlaubtSichernVonTRegistern() {
        String anfang = """
                main:
                    li a0, 2
                    li a1, 3
                    jal diffofsums
                    li a7, 10
                    ecall
                diffofsums:
                    addi sp, sp, -8
                    sw t0, 4(sp)
                    sw t1, 0(sp)
                """;
        String ende = """
                    add a0, t0, t1
                    lw t1, 0(sp)
                    lw t0, 4(sp)
                    addi sp, sp, 8
                    ret
                """;
        String gut = streng(anfang + "    mv t0, a0\n    mv t1, a1\n" + ende).text();
        assertTrue(gut.contains("1 Aufruf geprüft, keine Verstöße"), gut);
        // saved, but then the value of the caller is used anyway (t1 not set)
        String benutzt = streng(anfang + "    mv t0, a0\n" + ende).text();
        assertTrue(benutzt.contains("FEHLER in Zeile 12: Aufrufkonvention: t1 wird gelesen, bevor die Funktion"), benutzt);
        assertTrue(benutzt.contains("1 Verstoß."), benutzt);
    }

    /** After a call it is too late to save t0: the function may already have changed it. */
    @Test
    void strengMeldetZuSpaetesSichern() {
        String t = streng("""
                main:
                    li t0, 7
                    addi sp, sp, -4
                    jal f
                    sw t0, 0(sp)
                    lw t0, 0(sp)
                    add s0, t0, a0
                    addi sp, sp, 4
                    li a7, 10
                    ecall
                f:
                    li a0, 1
                    ret
                """).text();
        assertTrue(t.contains("FEHLER in Zeile 5: Aufrufkonvention: t0 wird gelesen, wurde aber seit dem Aufruf von f"), t);
    }

    /** ra not saved: the return does not land after the call. */
    @Test
    void strengMeldetNichtGesichertesRa() {
        String asm = """
                main:
                    addi a0, zero, 3
                    jal  ra, aussen
                    li   a7, 10
                    ecall
                aussen:
                    jal  ra, innen
                    addi a0, a0, 1
                    jalr zero, 0(ra)
                innen:
                    addi a0, a0, 1
                    jalr zero, 0(ra)
                """;
        String t = streng(asm).text();
        assertTrue(t.contains("FEHLER in Zeile 9: Aufrufkonvention: Rücksprung nach 0x00400014 (Zeile 8) statt hinter den "
                + "Aufruf von aussen in Zeile 3 (0x00400008)"), t);
        assertEquals(1, t.split("Aufrufkonvention: ", -1).length - 1, "Schleife meldet dieselbe Stelle nur einmal\n" + t);
    }

    /** All model solutions with calls follow the convention in the strict code runner. */
    @Test
    void strengMusterloesungenOhneMeldung() {
        java.util.regex.Pattern listing = java.util.regex.Pattern.compile(
                "\\\\begin\\{lstlisting\\}(\\[[^\\]]*\\])?\\n(.*?)\\\\end\\{lstlisting\\}", java.util.regex.Pattern.DOTALL);
        int aufrufe = 0;
        for (String id : List.of("rekursion", "aufruf", "stack")) {
            for (long seed = 0; seed < 40; seed++) {
                de.ro.testat.exercise.Exercise.Part teil = de.ro.testat.sheet.Exercises.create(id, "")
                        .generate(new de.ro.testat.util.JdkRandom(seed * 0x9E3779B97F4A7C15L));
                java.util.regex.Matcher m = listing.matcher(teil.aufgabe() + teil.loesung()); // stack: program is in the exercise text
                while (m.find()) {
                    // stack: remove the address column; %% is an escaped % (escapechar)
                    if (m.group(2).contains("{")) {
                        continue; // C code of the exercise
                    }
                    String asm = m.group(2).replace("%%", "%").replaceAll("(?m)^[0-9A-F]{8}  ", "          ");
                    Report b = streng(asm);
                    assertTrue(b.text().contains("Syntax: keine Fehler"), id + " " + seed + "\n" + asm + "\n" + b.text());
                    assertFalse(b.fehler(), id + " " + seed + "\n" + asm + "\n" + b.text());
                    if (!b.text().contains("kein Funktionsaufruf")) {
                        aufrufe++;
                    }
                }
            }
        }
        assertTrue(aufrufe >= 120, "Listings mit Aufrufen: " + aufrufe);
    }

    @Test
    void strengOhneAufruf() {
        String t = streng("addi t0, zero, 1\nadd t1, t0, t0\n").text();
        assertTrue(t.contains("kein Funktionsaufruf (jal/jalr/call mit ra), nichts zu prüfen"), t);
    }
    // --- regressions

    /** Label before .word after .asciz moves to the aligned address, as in RARS. */
    @Test
    void datenmarkeRuecktBeimAusrichtenMit() {
        RiscvMachine.Result e = asm("""
                .data
                msg: .asciz "hi"
                arr: .word 7, -3
                h:
                .byte 1
                .half 5
                .text
                la t0, arr
                lw a0, 0(t0)
                lw a1, 4(t0)
                la t1, h
                lb a2, 0(t1)
                lh a3, 2(t1)
                """);
        assertFalse(e.abgebrochen(), e.meldungen().toString());
        assertEquals(RiscvParser.DATA_BASE + 4, e.ende()[5]);
        assertEquals(7, e.ende()[10]);
        assertEquals(-3, e.ende()[11]);
        assertEquals(1, e.ende()[12]);
        assertEquals(5, e.ende()[13]);
    }

    /** A line of only commas gives a message with line, not an internal error. */
    @Test
    void zeileNurAusKommasIstSyntaxfehler() {
        for (String z : List.of(",", "x: ,", ",,\n")) {
            List<Message> m = asmFehler("nop\n" + z + "\nnop\n");
            assertEquals(1, m.size(), z + " " + m);
            assertEquals(2, m.get(0).zeile());
            assertTrue(m.get(0).text().contains("Befehl erwartet"), m.toString());
        }
    }

    /** String escapes character by character; '#' as a character constant is not a comment. */
    @Test
    void zeichenkettenUndZeichenkonstanten() {
        assertEquals("a\\n", RiscvParser.zeichenkette("\"a\\\\n\""));      // backslash + n, not a line break
        assertEquals("x\ty\n\"\\", RiscvParser.zeichenkette("\"x\\ty\\n\\\"\\\\\""));
        RiscvMachine.Result e = asm("li t0, '#'   # Kommentar\n");
        assertEquals('#', e.ende()[5]);
    }

    /** Division by zero in a loop: one hint, not one per iteration. */
    @Test
    void hinweisNullDivisionNurEinmal() {
        RiscvMachine.Result e = RiscvMachine.run(RiscvParser.parse("""
                addi t0, zero, 5
                addi t3, zero, 100
                loop: div t2, t0, zero
                addi t3, t3, -1
                bne t3, zero, loop
                """), 100_000, 0);
        assertEquals(1, e.meldungen().size(), e.meldungen().toString());
    }

    /** Infinite loop with printf or many written words: the report stays small (website). */
    @Test
    void berichtWirdGekuerzt() {
        Report c = CodeRunner.c("int i = 0;\nwhile (1) { printf(\"i = %d\\n\", i); i++; }\n", CodeRunner.MAX_SCHRITTE_C);
        assertTrue(c.text().length() < 30_000, "Länge " + c.text().length());
        assertTrue(c.text().contains("Ausgabe gekürzt"), c.text());
        Report a = CodeRunner.assembler("""
                lui t1, 0x10010
                loop: sw zero, 0(t1)
                addi t1, t1, 4
                jal zero, loop
                """, CodeRunner.MAX_SCHRITTE_ASM, 0);
        assertTrue(a.text().length() < 30_000, "Länge " + a.text().length());
        assertTrue(a.text().contains("weitere Wörter nicht gezeigt"), a.text());
        assertEquals("  a\n  b", Report.einruecken(CodeRunner.kuerzen("a\nb\n")));
    }

    /** a[i++]++ and a[i++] += x evaluate the index once (as in C). */
    @Test
    void cZielWirdNurEinmalAusgewertet() {
        CInterpreter.Result e = c("""
                int a[3] = {0, 0, 0};
                int i = 0;
                a[i++]++;
                a[i++] += 5;
                ++a[i++];
                """);
        assertFalse(e.abgebrochen(), e.meldungen().toString());
        assertEquals("{1, 5, 1}", e.variablen().get("a"));
        assertEquals("3", e.variablen().get("i"));
        assertLaufzeit("int a[2];\na[0] += 1;\n", 2, "a[0] wird gelesen, bevor es einen Wert hat");
        assertLaufzeit("int x;\nx++;\n", 2, "'x' wird gelesen, bevor sie einen Wert hat");
        assertLaufzeit("y += 1;\n", 1, "'y' ist nicht deklariert");
    }

    /** Without main: top-level variables are global, functions see them. */
    @Test
    void cHauptebeneIstGlobal() {
        CInterpreter.Result e = c("""
                int n = 5;
                int a[2] = {1, 2};
                int f(int x) { a[1] = 7; return x + n; }
                int y = f(1);
                """);
        assertFalse(e.abgebrochen(), e.meldungen().toString());
        assertEquals("6", e.variablen().get("y"));
        assertEquals("{1, 7}", e.variablen().get("a"));
    }

    /** Hints in loops only once per line. */
    @Test
    void cHinweiseNurEinmal() {
        CInterpreter.Result e = c("int s = 0;\nfor (int k = 0; k < 50; k++) {\n    s;\n    printf(\"x\", k);\n}\n");
        assertEquals(2, e.meldungen().size(), e.meldungen().toString());
    }

    /** Arrow under the error position also with tab indentation. */
    @Test
    void pfeilBeiTabulator() {
        String quelle = "int main() {\n\tint x = 1\n\treturn x;\n}\n";
        String t = CodeRunner.c(quelle, 1000).text();
        String[] z = t.split("\n");
        for (int i = 0; i < z.length - 1; i++) {
            if (z[i].endsWith("int x = 1")) {
                assertEquals(z[i].length(), z[i + 1].indexOf('^'), t);
                return;
            }
        }
        throw new AssertionError(t);
    }
    // --- C from a beginner's view

    /** Report as on the website (C, browser recursion limit). */
    private static String cBericht(String code) {
        return CodeRunner.c(code, CodeRunner.MAX_SCHRITTE_C, 500).text();
    }

    private static void enthaelt(String code, String... teile) {
        String t = cBericht(code);
        for (String teil : teile) {
            assertTrue(t.contains(teil), "erwartet '" + teil + "' in:\n" + t);
        }
    }

    /** Typical syntax errors: understandable message at the right place. */
    @Test
    void cAnfaengerSyntaxfehler() {
        // missing } before the next function
        assertSyntax("int f(int x) {\n    if (x > 0) {\n        return 1;\n}\nint main() {\n    return f(3);\n}\n",
                5, "fehlt davor eine schließende '}'");
        assertSyntax("Int x = 5;", 1, "meinten Sie 'int'? (C unterscheidet Groß- und Kleinschreibung)");
        assertSyntax("int x = 5;\nretrun x;", 2, "meinten Sie 'return'?");
        assertSyntax("int x = 5;\nint *p = x;", 2, "Zeiger werden nicht unterstützt");
        assertSyntax("int x = 1;\nswitch (x) { case 1: x = 2; }", 2, "bitte if / else if");
        assertSyntax("int x = 0;\noben:\nx++;", 2, "Sprungmarken");
        assertSyntax("int x;\nscanf(\"%d\", &x);", 2, "scanf");
        assertSyntax("int a[4];\nint n = sizeof(a);", 2, "sizeof");
        assertSyntax("float f = 1.5;", 1, "Typ 'float' wird nicht unterstützt"); // first error in the line
        assertSyntax("int x = 1.5;", 1, "Kommazahl '1.5'");
        assertSyntax("int s = 0;\nfor (int i = 0, i < 5, i++) s += i;", 2, "mit ';', nicht mit ','");
        assertSyntax("int x = 1;\nif (x) {\n    break;\n}", 3, "break steht in keiner Schleife");
        assertSyntax("continue;", 1, "continue steht in keiner Schleife");
        assertSyntax("void f() {\n    return 5;\n}\nf();", 2, "void-Funktion 'f' kann keinen Wert");
        assertSyntax("int f() {\n    return;\n}\nint x = f();", 2, "muss einen Wert zurückgeben");
        assertSyntax("#ifdef DEBUG\nint x;\n#endif", 1, "#ifdef wird nicht unterstützt");
        assertSyntax("# Kommentar wie in Assembler\nint x;", 1, "Kommentare schreibt man in C mit //");
        assertSyntax("#define SQ(x) ((x) * (x))\nint y = SQ(2);", 1, "Makros mit Parametern");
        // break in a loop inside a function stays allowed, also after another function
        enthaelt("int f() { while (1) { break; } return 1; }\nint x = f();\n", "x          = 1");
    }

    /** Copied from PDF/Word: invisible spaces work, typographic characters are explained. */
    @Test
    void cKopiertAusPdf() {
        enthaelt("int\u00a0x = 5;\u200b\n", "x          = 5");
        assertSyntax("printf(\u201ehallo\u201c);", 1, "Typografisches Anführungszeichen");
        assertSyntax("int x = 5 \u2013 3;", 1, "ist kein Minus");
    }

    /** #define NAME value is replaced, also nested; #include is ignored. */
    @Test
    void cDefine() {
        enthaelt("#include <stdio.h>\n#define N 3\n#define M (N * 2)\nint a[N];\nfor (int i = 0; i < N; i++) a[i] = M + i;\n",
                "a          = {6, 7, 8}");
    }

    /** main(int argc, char *argv[]) and int *a as array parameter. */
    @Test
    void cParameterWieImLehrbuch() {
        enthaelt("int summe(int *a, int n) {\n    int s = 0;\n    for (int i = 0; i < n; i++) s += a[i];\n    return s;\n}\n"
                + "int main(int argc, char *argv[]) {\n    int b[3] = {1, 2, 3};\n    return summe(b, 3);\n}\n",
                "Rückgabewert: 6", "Hinweis in Zeile 6: Parameter von main werden ignoriert");
    }

    /** Warnings like gcc -Wall: the program runs, the hint explains the unexpected result. */
    @Test
    void cWarnungen() {
        enthaelt("int x = 5;\nint y = 0;\nif (x = 0) {\n    y = 1;\n}\n", "Hinweis in Zeile 3: Zuweisung '=' in der Bedingung");
        enthaelt("int x = 5;\nint y = 0;\nif (x > 10); {\n    y = 1;\n}\n", "';' direkt nach if (...)");
        enthaelt("int s = 0;\nint i;\nfor (i = 0; i < 5; i++); {\n    s += i;\n}\n", "';' direkt nach for (...)");
        enthaelt("int x = 5;\nint y = 1 < x < 3;\n", "vergleicht nicht wie in der Mathematik");
        enthaelt("int x = 1;\nx == 5;\n", "'==' vergleicht nur");
        enthaelt("// nur ein Kommentar\n/* noch einer */\n", "keinen Code zum Ausführen");
    }

    /** A void function as a statement (as a value: {@link CCheckerTest}). */
    @Test
    void cVoidFunktionAlsAnweisung() {
        enthaelt("int z = 0;\nvoid f() { z = 7; }\nf();\n", "z          = 7");
    }

    /** Infinite loop vs. too large input: the reason at the top ("Ablauf") tells them apart. */
    @Test
    void cSchrittlimitErklaertDenGrund() {
        String schleife = cBericht("int i = 0;\nwhile (i < 10) {\n    printf(\"%d\\n\", i);\n}\n");
        assertTrue(schleife.contains("Ablauf: Laufzeitfehler in Zeile 2 (Schrittlimit (1000000) erreicht)"), schleife);
        assertTrue(schleife.contains("Endlosschleife?"), schleife);
        String fib = cBericht("int fib(int n) {\n    if (n < 2) return n;\n    return fib(n - 1) + fib(n - 2);\n}\nint x = fib(30);\n");
        assertTrue(fib.contains("sehr viele Funktionsaufrufe") && !fib.contains("Endlosschleife?"), fib);
        String rek = cBericht("int f(int n) {\n    return f(n - 1);\n}\nint x = f(5);\n");
        assertTrue(rek.contains("(Rekursion zu tief)") && rek.contains("fehlt der Abbruchfall"), rek);
    }

    /** Stack full before the recursion limit (phones): same message with the line, no internal error. */
    @Test
    void cStackVollVorDemLimit() throws Exception {
        String rek = mitKleinemStack("""
                int fak(int n) {
                    if (n == 0) {
                        return 1;
                    } else {
                        return n * fak(n - 1);
                    }
                }
                int x = fak(-1);
                """);
        assertTrue(rek.contains("Ablauf: Laufzeitfehler in Zeile 5 (Rekursion zu tief)"), rek);
        assertTrue(rek.contains("fehlt der Abbruchfall") && !rek.contains("mehr als 100000"), rek);
        String klammern = mitKleinemStack("int y = 1;\nint x = " + "(".repeat(20_000) + "1" + ")".repeat(20_000) + ";\n");
        assertTrue(klammern.contains("FEHLER in Zeile 2") && klammern.contains("Zu tief verschachtelt"), klammern);
        String summe = mitKleinemStack("int y = 1;\nint x = 1" + " + 1".repeat(20_000) + ";\n");
        assertTrue(summe.contains("Laufzeitfehler in Zeile 2 (Ausdruck oder Blöcke zu tief verschachtelt)"), summe);
    }

    /** Report of a run in a thread with a small stack (the recursion limit is never reached). */
    private static String mitKleinemStack(String code) throws Exception {
        String[] text = new String[1];
        CInterpreter.setAusfuehrung(java.util.function.Supplier::get);
        try {
            Thread t = new Thread(null, () -> text[0] = CodeRunner.c(code, CodeRunner.MAX_SCHRITTE_C, 100_000).text(),
                    "kleiner-stack", 256 << 10);
            t.start();
            t.join();
        } finally {
            LargeStack.aktivieren();
        }
        return String.valueOf(text[0]);
    }

    /** How the browsers report a full stack (TeaVM wraps the JavaScript error). */
    @Test
    void stackVollImBrowser() {
        assertTrue(CInterpreter.stackVoll(new StackOverflowError()));
        assertTrue(CInterpreter.stackVoll(new RuntimeException("(JavaScript) RangeError: Maximum call stack size exceeded")));
        assertTrue(CInterpreter.stackVoll(new RuntimeException("(JavaScript) InternalError: too much recursion")));
        assertFalse(CInterpreter.stackVoll(new IllegalStateException("other error")));
        assertFalse(CInterpreter.stackVoll(new RuntimeException((String) null)));
    }

    /** Limit for all array elements: stops large arrays in loops/recursion, normal programs still run. */
    @Test
    void cArrayLimit() {
        String fehler = "Zu viele Array-Elemente";
        assertLaufzeit("while (1) {\n    int a[100000];\n}\n", 2, fehler);
        assertLaufzeit("int f(int n) {\n    int a[100000];\n    return f(n + 1);\n}\nint x = f(0);\n", 2, fehler);
        // exactly at the limit (500 * 100000) and one element more
        String genau = "int i;\nfor (i = 0; i < 500; i++) {\n    int a[100000];\n}\n";
        enthaelt(genau, "i          = 500");
        assertLaufzeit(genau + "int b[1];\n", 5, fehler);
        // small local array in a function that is called often
        enthaelt("int f(int x) {\n    int tmp[1000];\n    tmp[0] = x;\n    return tmp[0];\n}\n"
                + "int s = 0;\nfor (int i = 0; i < 2000; i++) s += f(i);\n", "s          = 1999000");
    }

    /** printf with width/flags/%s and puts. */
    @Test
    void cPrintfBreiteUndPuts() {
        enthaelt("printf(\"%5d|%-4d|%04d|%05d|%x|%3c|%s|%ld|%i\\n\", 42, 7, 9, -42, 255, 65, \"ok\", 3, 8);\nputs(\"Ende\");\n",
                "     42|7   |0009|-0042|ff|  A|ok|3|8\n  Ende");
    }

    /** C with a missing ';' is still recognised as C. */
    @Test
    void spracheErkenntKaputtesC() {
        for (String c : List.of("int x = 5\nint y = x + 1\n", "x = 5\n", "printf(\"hallo\")\n", "return 5\n",
                "while (x < 3) x++\n", "// Aufgabe\n/* TODO */\n", "a[i] += 2\n")) {
            assertEquals(CodeRunner.Language.C, CodeRunner.erkenneAmInhalt(c), c);
        }
        for (String asm : List.of("addi t0, zero, 5\nadd a0, t0, t0\n", "lw t0, 0(sp)\n", "loop: beq t0, t1, ende\nj loop\nende:\n",
                ".data\nx: .word 5\n.text\nla t0, x\n", "for:\n  j for\n", "addi t0, zero, 5 // Kommentar\n")) {
            assertEquals(CodeRunner.Language.ASM, CodeRunner.erkenneAmInhalt(asm), asm);
        }
        assertTrue(cBericht("addi t0, zero, 5\n").contains("sieht nach RISC-V-Assembler aus"));
    }
}
