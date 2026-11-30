package de.ro.testat.probelauf;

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

class ProbelaufTest {

    static {
        // wie auf der Kommandozeile: ohne grossen Stack kommt die Java-StackOverflowError vor der
        // eigenen Grenze (2000 Aufrufe), und die Fehlermeldung hat keine Zeilennummer
        GrosserStack.aktivieren();
    }

    // ------------------------------------------------------------------ Abgleich mit dem Generator

    /** Jedes vom Generator erzeugte Assemblerprogramm laeuft im Probelauf und liefert die Werte des C-Interpreters. */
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
                    RiscvParser.Programm prog = RiscvParser.parse(asm);
                    assertTrue(prog.fehlerfrei(), prog.meldungen() + "\n" + asm);
                    RiscvMaschine.Ergebnis e = RiscvMaschine.run(prog, 100_000, 0);
                    assertTrue(!e.abgebrochen(), e.meldungen() + "\n" + asm);
                    for (int i = 0; i < 3; i++) {
                        assertEquals(r.value(p.vars().get(i)), e.ende()[RiscvParser.register(pool.get(i))], s + " " + seed + "\n" + asm);
                    }
                    assertEquals(RiscvMaschine.SP_START, e.ende()[2], "sp wiederhergestellt");
                    n++;
                }
            }
        }
        assertTrue(n >= 4000);
    }

    /** Jedes vom Generator erzeugte C-Programm (ohne Deklarationen, wie in der Aufgabe) laeuft im Probelauf. */
    @Test
    void generatedCRunsWithCorrectValues() {
        for (Shape s : Shape.values()) {
            for (long seed = 0; seed < 400; seed++) {
                Ast.Program p = ProgramGenerator.generate(s, new Random(seed * 13 + s.ordinal()));
                Interpreter.Result r = Interpreter.run(p);
                String c = CRenderer.program(p);
                CInterpreter.Ergebnis e = CInterpreter.run(CParser.parse(c), 1_000_000);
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

    // ------------------------------------------------------------------ Assembler

    private static RiscvMaschine.Ergebnis asm(String code) {
        RiscvParser.Programm p = RiscvParser.parse(code);
        assertTrue(p.fehlerfrei(), p.meldungen().toString());
        return RiscvMaschine.run(p, 100_000, 0);
    }

    private static List<Meldung> asmFehler(String code) {
        return RiscvParser.parse(code).meldungen();
    }

    @Test
    void assemblerInstructionsAndPseudos() {
        RiscvMaschine.Ergebnis e = asm("""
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

    @Test
    void assemblerFunctionsStackDataAndEcall() {
        RiscvMaschine.Ergebnis e = asm("""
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
                    li s1, -1           # wird nicht mehr ausgefuehrt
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
        assertEquals(RiscvMaschine.SP_START, e.ende()[2]);
        assertTrue(e.endeGrund().contains("ecall"));
    }

    @Test
    void assemblerReportsSyntaxErrorsWithLines() {
        List<Meldung> m = asmFehler("""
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
        assertEquals(List.of(2, 3, 4, 5, 6, 7, 9), m.stream().map(Meldung::zeile).toList(), m.toString());
        assertTrue(m.get(0).text().contains("-2048 .. 2047"));
        assertTrue(m.get(4).text().contains("nicht definiert"), m.get(4).text());
        assertTrue(m.get(5).text().contains("Unbekanntes Register"));
        assertTrue(m.get(6).text().contains("doppelt"));
    }

    @Test
    void assemblerRuntimeErrorsAndEndlessLoop() {
        RiscvMaschine.Ergebnis e = asm("""
                li t0, 1
                sw t0, 2(sp)
                """);
        assertTrue(e.abgebrochen());
        assertEquals(2, e.meldungen().get(0).zeile());
        RiscvMaschine.Ergebnis loop = RiscvMaschine.run(RiscvParser.parse("l: j l"), 1000, 0);
        assertTrue(loop.abgebrochen() && loop.endeGrund().contains("Endlosschleife"));
    }

    // ------------------------------------------------------------------ C

    private static CInterpreter.Ergebnis c(String code) {
        return CInterpreter.run(CParser.parse(code), 1_000_000);
    }

    @Test
    void cFeatures() {
        CInterpreter.Ergebnis e = c("""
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
        } catch (CParser.SyntaxFehler f) {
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
        assertLaufzeit("int f[3];\nf[3] = 1;", 2, "ausserhalb");
        assertLaufzeit("i = 0;\nwhile (i < 3) { i = i * 1; }", 2, "Endlosschleife");
        assertLaufzeit("int f(int n) { return f(n + 1); }\nint main() { return f(0); }", 1, "Rekursion");
    }

    private static void assertLaufzeit(String code, int zeile, String teil) {
        CInterpreter.Ergebnis e = c(code);
        assertTrue(e.abgebrochen(), code);
        Meldung m = e.meldungen().stream().filter(x -> x.art() == Meldung.Art.FEHLER).findFirst().orElseThrow();
        assertEquals(zeile, m.zeile(), m.text());
        assertTrue(m.text().contains(teil), m.text());
    }

    @Test
    void languageDetection() {
        assertEquals(Probelauf.Sprache.C, Probelauf.erkenne("x.txt", "a = 3;\nb = a * 2;"));
        assertEquals(Probelauf.Sprache.ASM, Probelauf.erkenne("x.txt", "li t0, 3   # Kommentar\naddi t0, t0, 1"));
        assertEquals(Probelauf.Sprache.ASM, Probelauf.erkenne("x.s", "a = 3;"));
        assertEquals(Probelauf.Sprache.C, Probelauf.erkenne("x.c", "li t0, 3"));
    }

    /** Adressen wie in RARS: la, call, tail sind zwei Befehle, li zwei bei mehr als 12 Bit. */
    @Test
    void pseudobefehleBelegenAdressenWieInRars() {
        RiscvParser.Programm p = RiscvParser.parse("""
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
        RiscvMaschine.Ergebnis e = RiscvMaschine.run(p, 1000, 0);
        assertEquals(0x0040000C, e.ende()[11]);
        assertEquals(0x00400018, e.ende()[1]);
        assertEquals(0x00400024, e.ende()[12]);
        assertEquals(0x00400028, p.adresse(p.befehle().size()));
        // jalr mitten in einen Pseudobefehl: dort beginnt kein Befehl
        RiscvMaschine.Ergebnis mitten = RiscvMaschine.run(
                RiscvParser.parse("la t0, x\naddi t0, t0, -12\njalr zero, 0(t0)\nx:"), 100, 0); // x = 0x00400010
        assertTrue(mitten.meldungen().toString().contains("ungueltige Adresse 0x00400004"), mitten.meldungen().toString());
    }

    @Test
    void oktalzahlenWieInC() {
        CInterpreter.Ergebnis e = CInterpreter.run(CParser.parse("int a = 010;\nint b = 0;\nint c = 0x10;\n"), 1000);
        assertEquals("8", e.variablen().get("a"));
        assertEquals("0", e.variablen().get("b"));
        assertEquals("16", e.variablen().get("c"));
        CParser.SyntaxFehler f = org.junit.jupiter.api.Assertions.assertThrows(CParser.SyntaxFehler.class,
                () -> CParser.parse("int a = 09;"));
        assertTrue(f.getMessage().contains("Oktalzahl"), f.getMessage());
    }

    // ------------------------------------------------------------------ strenger Modus (Aufrufkonvention)

    private static Probelauf.Bericht streng(String asm) {
        return Probelauf.assembler(asm, Probelauf.MAX_SCHRITTE_ASM, 0, true);
    }

    /** Rekursion nach Konvention, t-Register vor dem Aufruf gesichert, tail-Aufruf: kein Verstoss. */
    @Test
    void strengOhneVerstoss() {
        String asm = """
                main:
                    addi a0, zero, 5
                    addi t0, zero, 1
                    addi sp, sp, -4
                    sw   t0, 0(sp)          # t0 ueber den Aufruf retten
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
        Probelauf.Bericht b = streng(asm);
        assertFalse(b.fehler(), b.text());
        assertTrue(b.text().contains("6 Aufrufe geprueft, keine Verstoesse."), b.text());
        assertTrue(b.text().contains("s1   x9  =         121"), b.text());
    }

    @Test
    void strengMeldetSRegisterSpUndTRegister() throws Exception {
        String asm = new String(ProbelaufTest.class.getResourceAsStream("/probelauf/asm-konvention.s").readAllBytes(),
                java.nio.charset.StandardCharsets.UTF_8);
        Probelauf.Bericht b = streng(asm);
        String t = b.text();
        assertTrue(b.fehler(), t);
        assertTrue(t.contains("1 Aufruf geprueft, 4 Verstoesse"), t);
        assertTrue(t.contains("FEHLER in Zeile 12: Aufrufkonvention: t0 wird gelesen, bevor die Funktion f"), t);
        assertTrue(t.contains("FEHLER in Zeile 16: Aufrufkonvention: s0 hat beim Ruecksprung aus f den Wert 4, "
                + "beim Aufruf in Zeile 6 war es 7"), t);
        assertTrue(t.contains("FEHLER in Zeile 16: Aufrufkonvention: sp ist beim Ruecksprung"), t);
        assertTrue(t.contains("FEHLER in Zeile 7: Aufrufkonvention: t0 wird gelesen, wurde aber seit dem Aufruf von f"), t);

        // ohne --streng: keine Meldung, und die Werte sind in beiden Faellen dieselben
        Probelauf.Bericht normal = Probelauf.assembler(asm, Probelauf.MAX_SCHRITTE_ASM, 0);
        assertFalse(normal.fehler(), normal.text());
        assertFalse(normal.text().contains("Aufrufkonvention"), normal.text());
        RiscvParser.Programm p = RiscvParser.parse(asm);
        assertArrayEquals(RiscvMaschine.run(p, 1000, 0).ende(), RiscvMaschine.runMitKonvention(p, 1000, 0).ende());
    }

    /** Nicht gesichertes ra: der Ruecksprung landet nicht hinter dem Aufruf. */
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
        assertTrue(t.contains("FEHLER in Zeile 9: Aufrufkonvention: Ruecksprung nach 0x00400014 (Zeile 8) statt hinter den "
                + "Aufruf von aussen in Zeile 3 (0x00400008)"), t);
        assertEquals(1, t.split("Aufrufkonvention: ", -1).length - 1, "Schleife meldet dieselbe Stelle nur einmal\n" + t);
    }

    /** Alle Musterloesungen mit Funktionsaufrufen halten die Aufrufkonvention auch im strengen Probelauf ein. */
    @Test
    void strengMusterloesungenOhneMeldung() {
        java.util.regex.Pattern listing = java.util.regex.Pattern.compile(
                "\\\\begin\\{lstlisting\\}(\\[[^\\]]*\\])?\\n(.*?)\\\\end\\{lstlisting\\}", java.util.regex.Pattern.DOTALL);
        int aufrufe = 0;
        for (String id : List.of("rekursion", "aufruf", "stack")) {
            for (long seed = 0; seed < 40; seed++) {
                de.ro.testat.exercise.Exercise.Part teil = de.ro.testat.exercise.Exercises.create(id, "")
                        .generate(new de.ro.testat.testat.JdkRandom(seed * 0x9E3779B97F4A7C15L));
                java.util.regex.Matcher m = listing.matcher(teil.aufgabe() + teil.loesung()); // stack: Programm steht in der Aufgabe
                while (m.find()) {
                    // stack: Adressspalte vor jeder Zeile entfernen; %% ist ein maskiertes % (escapechar)
                    if (m.group(2).contains("{")) {
                        continue; // C-Code der Aufgabe
                    }
                    String asm = m.group(2).replace("%%", "%").replaceAll("(?m)^[0-9A-F]{8}  ", "          ");
                    Probelauf.Bericht b = streng(asm);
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
        assertTrue(t.contains("kein Funktionsaufruf (jal/jalr/call mit ra) - nichts zu pruefen."), t);
    }
    // ------------------------------------------------------------------ Fehler aus dem Code-Review 30.11.2026

    /** Marke vor .word hinter einem .asciz: rueckt wie in RARS mit auf die ausgerichtete Adresse. */
    @Test
    void datenmarkeRuecktBeimAusrichtenMit() {
        RiscvMaschine.Ergebnis e = asm("""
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

    /** Zeile nur aus Kommas: frueher ArrayIndexOutOfBoundsException ("Interner Fehler"), jetzt eine Meldung mit Zeile. */
    @Test
    void zeileNurAusKommasIstSyntaxfehler() {
        for (String z : List.of(",", "x: ,", ",,\n")) {
            List<Meldung> m = asmFehler("nop\n" + z + "\nnop\n");
            assertEquals(1, m.size(), z + " " + m);
            assertEquals(2, m.get(0).zeile());
            assertTrue(m.get(0).text().contains("Befehl erwartet"), m.toString());
        }
    }

    /** Escapes in Zeichenketten Zeichen fuer Zeichen; '#' als Zeichenkonstante ist kein Kommentar. */
    @Test
    void zeichenkettenUndZeichenkonstanten() {
        assertEquals("a\\n", RiscvParser.zeichenkette("\"a\\\\n\""));      // Backslash + n, kein Zeilenumbruch
        assertEquals("x\ty\n\"\\", RiscvParser.zeichenkette("\"x\\ty\\n\\\"\\\\\""));
        RiscvMaschine.Ergebnis e = asm("li t0, '#'   # Kommentar\n");
        assertEquals('#', e.ende()[5]);
    }

    /** Division durch 0 in einer Schleife: ein Hinweis, nicht einer je Durchlauf. */
    @Test
    void hinweisNullDivisionNurEinmal() {
        RiscvMaschine.Ergebnis e = RiscvMaschine.run(RiscvParser.parse("""
                addi t0, zero, 5
                addi t3, zero, 100
                loop: div t2, t0, zero
                addi t3, t3, -1
                bne t3, zero, loop
                """), 100_000, 0);
        assertEquals(1, e.meldungen().size(), e.meldungen().toString());
    }

    /** Endlosschleife mit printf bzw. viele geschriebene Woerter: Bericht bleibt klein (Webseite). */
    @Test
    void berichtWirdGekuerzt() {
        Probelauf.Bericht c = Probelauf.c("int i = 0;\nwhile (1) { printf(\"i = %d\\n\", i); i++; }\n", Probelauf.MAX_SCHRITTE_C);
        assertTrue(c.text().length() < 30_000, "Laenge " + c.text().length());
        assertTrue(c.text().contains("Ausgabe gekuerzt"), c.text());
        Probelauf.Bericht a = Probelauf.assembler("""
                lui t1, 0x10010
                loop: sw zero, 0(t1)
                addi t1, t1, 4
                jal zero, loop
                """, Probelauf.MAX_SCHRITTE_ASM, 0);
        assertTrue(a.text().length() < 30_000, "Laenge " + a.text().length());
        assertTrue(a.text().contains("weitere Woerter nicht gezeigt"), a.text());
        assertEquals("  a\n  b", Probelauf.einruecken("a\nb\n"));
    }

    /** a[i++]++ und a[i++] += x werten den Index nur einmal aus (wie in C). */
    @Test
    void cZielWirdNurEinmalAusgewertet() {
        CInterpreter.Ergebnis e = c("""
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

    /** Ohne main: Variablen der Hauptebene sind global, auch Funktionen sehen sie. */
    @Test
    void cHauptebeneIstGlobal() {
        CInterpreter.Ergebnis e = c("""
                int n = 5;
                int a[2] = {1, 2};
                int f(int x) { a[1] = 7; return x + n; }
                int y = f(1);
                """);
        assertFalse(e.abgebrochen(), e.meldungen().toString());
        assertEquals("6", e.variablen().get("y"));
        assertEquals("{1, 7}", e.variablen().get("a"));
    }

    /** Hinweise in Schleifen nur einmal je Zeile. */
    @Test
    void cHinweiseNurEinmal() {
        CInterpreter.Ergebnis e = c("int s = 0;\nfor (int k = 0; k < 50; k++) {\n    s;\n    printf(\"x\", k);\n}\n");
        assertEquals(2, e.meldungen().size(), e.meldungen().toString());
    }

    /** Pfeil unter der Fehlerstelle auch bei Einrueckung mit Tabulator. */
    @Test
    void pfeilBeiTabulator() {
        String quelle = "int main() {\n\tint x = 1\n\treturn x;\n}\n";
        String t = Probelauf.c(quelle, 1000).text();
        String[] z = t.split("\n");
        for (int i = 0; i < z.length - 1; i++) {
            if (z[i].endsWith("int x = 1")) {
                assertEquals(z[i].length(), z[i + 1].indexOf('^'), t);
                return;
            }
        }
        throw new AssertionError(t);
    }
    // ------------------------------------------------------------------ C aus Sicht von Anfaengern (30.11.2026)

    /** Bericht wie auf der Webseite (C, Rekursionsgrenze des Browsers). */
    private static String cBericht(String code) {
        return Probelauf.c(code, Probelauf.MAX_SCHRITTE_C, 500).text();
    }

    private static void enthaelt(String code, String... teile) {
        String t = cBericht(code);
        for (String teil : teile) {
            assertTrue(t.contains(teil), "erwartet '" + teil + "' in:\n" + t);
        }
    }

    /** Typische Syntaxfehler: verstaendliche Meldung an der richtigen Stelle (frueher oft nur "';' fehlt"). */
    @Test
    void cAnfaengerSyntaxfehler() {
        // fehlende } vor der naechsten Funktion
        assertSyntax("int f(int x) {\n    if (x > 0) {\n        return 1;\n}\nint main() {\n    return f(3);\n}\n",
                5, "fehlt davor eine schliessende '}'");
        assertSyntax("Int x = 5;", 1, "meinten Sie 'int'? (C unterscheidet Gross- und Kleinschreibung)");
        assertSyntax("int x = 5;\nretrun x;", 2, "meinten Sie 'return'?");
        assertSyntax("int x = 5;\nint *p = x;", 2, "Zeiger werden nicht unterstuetzt");
        assertSyntax("int x = 1;\nswitch (x) { case 1: x = 2; }", 2, "bitte if / else if");
        assertSyntax("int x = 0;\noben:\nx++;", 2, "Sprungmarken");
        assertSyntax("int x;\nscanf(\"%d\", &x);", 2, "scanf");
        assertSyntax("int a[4];\nint n = sizeof(a);", 2, "sizeof");
        assertSyntax("float f = 1.5;", 1, "Kommazahl '1.5'");
        assertSyntax("int s = 0;\nfor (int i = 0, i < 5, i++) s += i;", 2, "mit ';', nicht mit ','");
        assertSyntax("int x = 1;\nif (x) {\n    break;\n}", 3, "break steht in keiner Schleife");
        assertSyntax("continue;", 1, "continue steht in keiner Schleife");
        assertSyntax("void f() {\n    return 5;\n}\nf();", 2, "void-Funktion 'f' kann keinen Wert");
        assertSyntax("int f() {\n    return;\n}\nint x = f();", 2, "muss einen Wert zurueckgeben");
        assertSyntax("#ifdef DEBUG\nint x;\n#endif", 1, "#ifdef wird nicht unterstuetzt");
        assertSyntax("# Kommentar wie in Assembler\nint x;", 1, "Kommentare schreibt man in C mit //");
        assertSyntax("#define SQ(x) ((x) * (x))\nint y = SQ(2);", 1, "Makros mit Parametern");
        // break in einer Schleife innerhalb einer Funktion bleibt erlaubt, auch nach einer anderen Funktion
        enthaelt("int f() { while (1) { break; } return 1; }\nint x = f();\n", "x          = 1");
    }

    /** Aus PDF/Word kopiert: unsichtbare Leerzeichen gehen, typografische Zeichen werden erklaert. */
    @Test
    void cKopiertAusPdf() {
        enthaelt("int\u00a0x = 5;\u200b\n", "x          = 5");
        assertSyntax("printf(\u201ehallo\u201c);", 1, "Typografisches Anfuehrungszeichen");
        assertSyntax("int x = 5 \u2013 3;", 1, "ist kein Minus");
    }

    /** #define NAME Wert wird ersetzt, auch verschachtelt; #include wird ignoriert. */
    @Test
    void cDefine() {
        enthaelt("#include <stdio.h>\n#define N 3\n#define M (N * 2)\nint a[N];\nfor (int i = 0; i < N; i++) a[i] = M + i;\n",
                "a          = {6, 7, 8}");
    }

    /** main(int argc, char *argv[]) und int *a als Array-Parameter. */
    @Test
    void cParameterWieImLehrbuch() {
        enthaelt("int summe(int *a, int n) {\n    int s = 0;\n    for (int i = 0; i < n; i++) s += a[i];\n    return s;\n}\n"
                + "int main(int argc, char *argv[]) {\n    int b[3] = {1, 2, 3};\n    return summe(b, 3);\n}\n",
                "Rueckgabewert: 6", "Hinweis in Zeile 6: Parameter von main werden ignoriert");
    }

    /** Warnungen wie gcc -Wall: das Programm laeuft, aber der Hinweis erklaert das unerwartete Ergebnis. */
    @Test
    void cWarnungen() {
        enthaelt("int x = 5;\nint y = 0;\nif (x = 0) {\n    y = 1;\n}\n", "Hinweis in Zeile 3: Zuweisung '=' in der Bedingung");
        enthaelt("int x = 5;\nint y = 0;\nif (x > 10); {\n    y = 1;\n}\n", "';' direkt nach if (...)");
        enthaelt("int s = 0;\nint i;\nfor (i = 0; i < 5; i++); {\n    s += i;\n}\n", "';' direkt nach for (...)");
        enthaelt("int x = 5;\nint y = 1 < x < 3;\n", "vergleicht nicht wie in der Mathematik");
        enthaelt("int x = 1;\nx == 5;\n", "'==' vergleicht nur");
        enthaelt("// nur ein Kommentar\n/* noch einer */\n", "keinen Code zum Ausfuehren");
    }

    /** Laufzeit: void-Wert, Variable statt Funktion, Tippfehler im Funktionsnamen, Array zuweisen. */
    @Test
    void cAnfaengerLaufzeitfehler() {
        assertLaufzeit("void f() { }\nint x = f() + 1;\n", 2, "void-Funktion und liefert keinen Wert");
        assertLaufzeit("int f = 3;\nint x = f(2);\n", 2, "ist eine Variable, keine Funktion");
        assertLaufzeit("int x = 5;\nprintff(\"%d\", x);\n", 2, "meinten Sie 'printf'?");
        assertLaufzeit("int a[3] = {1, 2, 3};\nint b[3];\nb = a;\n", 3, "Einem ganzen Array kann nichts zugewiesen werden");
        // void-Funktion als eigene Anweisung bleibt erlaubt
        enthaelt("int z = 0;\nvoid f() { z = 7; }\nf();\n", "z          = 7");
    }

    /** Endlosschleife und zu grosse Eingabe: der Grund steht oben in "Ablauf" und unterscheidet beide Faelle. */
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

    /** printf mit Breite/Flags/%s und puts. */
    @Test
    void cPrintfBreiteUndPuts() {
        enthaelt("printf(\"%5d|%-4d|%04d|%05d|%x|%3c|%s|%ld|%i\\n\", 42, 7, 9, -42, 255, 65, \"ok\", 3, 8);\nputs(\"Ende\");\n",
                "     42|7   |0009|-0042|ff|  A|ok|3|8\n  Ende");
        assertLaufzeit("int x = 1;\nprintf(\"%s\", x);\n", 2, "%s braucht eine Zeichenkette");
    }

    /** C-Code mit fehlendem ';' wird trotzdem als C erkannt (sonst Assembler-Fehler "Unbekannter Befehl 'int'"). */
    @Test
    void spracheErkenntKaputtesC() {
        for (String c : List.of("int x = 5\nint y = x + 1\n", "x = 5\n", "printf(\"hallo\")\n", "return 5\n",
                "while (x < 3) x++\n", "// Aufgabe\n/* TODO */\n", "a[i] += 2\n")) {
            assertEquals(Probelauf.Sprache.C, Probelauf.erkenneAmInhalt(c), c);
        }
        for (String asm : List.of("addi t0, zero, 5\nadd a0, t0, t0\n", "lw t0, 0(sp)\n", "loop: beq t0, t1, ende\nj loop\nende:\n",
                ".data\nx: .word 5\n.text\nla t0, x\n", "for:\n  j for\n", "addi t0, zero, 5 // Kommentar\n")) {
            assertEquals(Probelauf.Sprache.ASM, Probelauf.erkenneAmInhalt(asm), asm);
        }
        assertTrue(cBericht("addi t0, zero, 5\n").contains("sieht nach RISC-V-Assembler aus"));
    }
}
