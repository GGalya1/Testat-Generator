package de.ro.testat.runner;

import de.ro.testat.exercise.control.CRenderer;
import de.ro.testat.exercise.control.ProgramGenerator;
import de.ro.testat.exercise.control.Shape;
import de.ro.testat.sheet.Exercises;
import de.ro.testat.util.JdkRandom;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Errors are found before the run, also in code that is never executed, and correct programs stay without errors. */
class CCheckerTest {

    private static List<Message> check(String code) {
        return CChecker.check(CParser.parse(code)).errors();
    }

    /** Exactly these errors, each as "line: part of the text". */
    private static void errors(String code, String... expected) {
        List<Message> m = check(code);
        assertEquals(expected.length, m.size(), code + "\n" + m);
        for (int i = 0; i < expected.length; i++) {
            int colon = expected[i].indexOf(": ");
            assertEquals(Integer.parseInt(expected[i].substring(0, colon)), m.get(i).zeile(), code + "\n" + m);
            assertTrue(m.get(i).text().contains(expected[i].substring(colon + 2)), expected[i] + " expected in: " + m.get(i).text());
        }
    }

    /** No error, and the program also runs to its end. */
    private static Report ok(String code) {
        assertEquals(List.of(), check(code), code);
        Report r = CodeRunner.c(code, CodeRunner.MAX_SCHRITTE_C, 500);
        assertFalse(r.fehler(), code + "\n" + r.text());
        return r;
    }

    @Test
    void errorsInABranchThatIsNotExecuted() {
        String x = "int x = 1;\nif (x > 5) {\n";
        errors(x + "berechne(x);\n}", "3: Funktion 'berechne' ist nicht definiert");
        errors(x + "y = z + 1;\n}", "3: Variable 'z' ist nicht deklariert");
        errors("int f(int a, int b) { return a + b; }\n" + x + "x = f(1);\n}", "4: 'f' erwartet 2 Argument(e), übergeben: 1");
        errors(x + "int a = 1;\nint a = 2;\n}", "4: 'a' ist in diesem Block schon deklariert");
        errors("int a[3] = {1, 2, 3};\nif (a[0] > 5) {\na = 7;\n}", "3: Einem ganzen Array kann nichts zugewiesen werden");
        errors(x + "x = len(x);\nprint(x);\n}", "3: Funktion 'len' ist nicht definiert - die Länge", "4: Ausgabe mit printf");
        errors(x + "int b[2] = {1, 2, 3};\n}", "3: Zu viele Werte für b[2]");
        errors("while (0) { y += 1; }\nfor (; 0; z++) { }", "1: 'y' ist nicht deklariert", "2: 'z' ist nicht deklariert");
    }

    @Test
    void errorsInAFunctionThatIsNotCalled() {
        errors("int f() { return g(1, 2); }\nint x = 3;", "1: Funktion 'g' ist nicht definiert");
        errors("int f(int n) {\nint n2 = true;\nreturn \"abc\";\n}", "2: hier 1 schreiben", "3: Zeichenketten sind nur in printf erlaubt");
        errors("int f(int a, int a) { return a; }", "1: 'a' ist in diesem Block schon deklariert");
    }

    /** By position; an unknown name once per function, an unknown function once, one error per place. */
    @Test
    void allErrorsInOrder() {
        errors("int f() {\nreturn k + k;\n}\nint main() {\nint y = h(k);\ny = h(2) + k;\nreturn z;\n}",
                "2: 'k'", "5: 'h'", "5: 'k'", "7: 'z'");
        errors("int x = 5;\nprintf(\"a\" + x + \"b\");", "2: nicht mit +");
        errors("int x = 5;\nprintf(\"%s\", name);", "2: %s braucht eine Zeichenkette");
        String t = CodeRunner.c("int x = y;\nint z = f(x);\n", 1000).text();
        assertTrue(t.startsWith("Syntax: 2 Fehler, das Programm wurde nicht ausgeführt."), t);
        assertFalse(t.contains("Ablauf"), t);
    }

    @Test
    void functionsAndArguments() {
        errors("void f() { }\nint x = f() + 1;", "2: void-Funktion und liefert keinen Wert");
        errors("int f = 3;\nint x = f(2);", "2: ist eine Variable, keine Funktion");
        errors("int x = 5;\nprintff(\"%d\", x);", "2: meinten Sie 'printf'?");
        errors("int f() { return 1; }\nint x = f;\nf = 2;\nint f = 3;", "2: Aufruf mit f(...)", "3: ist eine Funktion, keine Variable",
                "4: ist schon der Name einer Funktion");
        String f = "int f(int a[]) { return a[0]; }\nint b[2] = {1, 2};\n";
        errors(f + "int x = f(b[0]);\nx = f(x);\nx = f(c);", "3: erwartet ein Array", "4: erwartet ein Array", "5: 'c' ist nicht deklariert");
        errors("x = 1;\nint main() { return 0; }", "1: Anweisung außerhalb einer Funktion");
    }

    @Test
    void arrays() {
        String a = "int a[3] = {1, 2, 3};\nint b[3];\nint x = 1;\n";
        errors(a + "b = a;", "4: Einem ganzen Array kann nichts zugewiesen werden");
        errors(a + "x = a + 1;\na++;", "4: Element mit a[i] lesen", "5: Element mit a[i] lesen");
        errors(a + "x[0] = 1;", "4: 'x' ist kein Array");
        errors(a + "if (a == b) { }", "4: nicht mit == vergleichen");
    }

    @Test
    void printfAndPuts() {
        String x = "int a[2] = {1, 2};\nint x = 1;\n";
        errors(x + "printf(\"%s\", x);", "3: %s braucht eine Zeichenkette");
        errors(x + "printf(\"%d %3d\", x);", "3: zu wenige Argumente für %3d");
        errors(x + "printf(\"%d\", \"abc\");", "3: passt keine Zeichenkette");
        errors(x + "printf(\"%d\", a);", "3: kein ganzes Array");
        errors(x + "printf(\"%f\", x);", "3: Format %f wird nicht unterstützt");
        errors(x + "printf(\"100%\");", "3: Unvollständiges Format");
        errors(x + "printf(x);", "3: als erstes Argument eine Zeichenkette");
        errors(x + "puts(x);\nputchar();", "3: puts erwartet", "4: putchar erwartet");
        errors(x + "printf(\"x\", y);", "3: 'y' ist nicht deklariert"); // too many arguments are only a hint
    }

    /** These programs ran before there was a check. */
    @Test
    void noFalseAlarm() {
        for (String c : List.of(
                // an assignment creates the variable, also for code outside of its block
                "summe = 0;\nfor (i = 0; i < 3; i++) { summe += i; }",
                "int x = 1;\nif (x > 0) { y = 7; }\nint z = y;",
                "int x = 2;\nwhile (x > 0) { if (x == 1) { x = x + k; }\nk = -1;\nx--; }",
                // without main the top level is global, also below the function
                "int f() { return g; }\nint g = 5;\nint x = f();",
                "int f() { return s; }\ns = 5;\nint x = f();",
                "int x = 1;\n{ int x = 2; x = 3; }",
                "int x = 1;\n{ int x = x; }",
                "int x = 1;\nif (x > 0) int y = 1; else int y = 2;",
                "for (int i = 0; i < 2; i++) { int a = i; }\nfor (int i = 0; i < 2; i++) { int a[1]; }",
                "void f() { }\nf();\nfor (int i = 0; i < 2; i++) f();",
                "int z = 0;\nvoid f() { z++; }\nfor (int i = 0; i < 2; f()) { i++; }",
                "printf(\"%s %d%%\\n\", \"abc\", 3);\nprintf(\"%5d|%-4d|%05d|%lx|%c\", 1, 2, 3, 4, 5);",
                "int main(int argc, char *argv[]) { return 0; }",
                "int byte = 3;\nint in = 1;\nint len = 2;",
                "int n = 2;\nint a[n];\na[0] = 1;",
                "int main() { return f(2); }\nint f(int n) { return n; }")) {
            ok(c);
        }
        assertTrue(ok("int x = 1;\nif (x > 0) { y = 7; }\nint z = y;").text().contains("z          = 7"));
    }

    /** A local variable may have the name of a function and hides it, as in C. */
    @Test
    void variableWithTheNameOfAFunction() {
        String f = "int summe(int a[], int n) {\nint summe = 0;\nfor (int i = 0; i < n; i++) { summe += a[i]; }\nreturn summe;\n}\n";
        String main = "int main() {\nint b[2] = {3, 4};\n";
        assertEquals(7, ok(f + main + "return summe(b, 2);\n}").rueckgabe());
        assertEquals(7, ok(f + main + "{ int summe[1]; summe[0] = 1; }\nreturn summe(b, 2);\n}").rueckgabe());
        ok(f + "int b[1] = {2};\nint x = summe(b, 1);\nfor (int summe = 0; summe < 2; summe++) { x++; }");
        // hidden: gcc says "called object is not a function"
        errors(f + main + "int summe = summe(b, 2);\nreturn summe;\n}", "8: 'summe' ist hier eine Variable und verdeckt die Funktion");
        errors(f + main + "int summe = 0;\n{ summe = summe(b, 2); }\n}", "9: verdeckt die Funktion");
        errors("int f(int f) { return f(1); }", "1: verdeckt die Funktion");
        // at top level both would be global
        errors(f + "int b[1] = {2};\nint summe = summe(b, 1);", "7: ist schon der Name einer Funktion");
    }

    /** Allowed because of the exercises, but the hint also comes for code that is not executed. */
    @Test
    void hintForMissingDeclarations() {
        String hint = "Ohne Deklaration verwendet und als int angenommen: ";
        for (String[] c : new String[][]{
                {"int x = 1;\nif (x > 5) { y = 7; }", "y"},
                {"int f() { k = 1; return k; }\ni = 0;", "i, k"},
                {"void f() { g = 5; }\nf();\nint g = 1;", "g"},
                {"y = 1;\nint x = z;", "y"}}) {
            List<Message> m = CodeRunner.c(c[0], 1000).meldungen();
            assertEquals(List.of(hint + c[1]), m.stream().map(Message::text).filter(t -> t.startsWith(hint)).toList(), c[0]);
        }
        assertEquals(List.of(), ok("int x = 1;\nif (x > 5) { x = 7; }").meldungen());
    }

    /** Too many values come before a syntax error further down; without one all errors are shown. */
    @Test
    void tooManyValuesBeforeASyntaxError() {
        String a = "int arr[3] = {1, 2, 3, 4, 4};\n";
        for (String rest : List.of("int n = arr.length;", "int x = 5", "int x = 5; # Kommentar", "int b[1] = {1, 2};\nint x = ;")) {
            List<Message> m = CodeRunner.c(a + rest, 1000).meldungen();
            assertEquals(1, m.size(), m.toString());
            assertEquals(1, m.get(0).zeile(), m.toString());
            assertEquals("Zu viele Werte für arr[3]", m.get(0).text());
        }
        errors(a + "int x = y;", "1: Zu viele Werte für arr[3]", "2: 'y' ist nicht deklariert");
        assertEquals(2, CodeRunner.c("int a[] = {1, 2};\nint n = a.length;", 1000).meldungen().get(0).zeile());
    }

    /** A declaration is not visible outside of its block. */
    @Test
    void blocks() {
        errors("{ int k = 2; }\nint y = k;", "2: 'k' ist nicht deklariert");
        errors("for (int i = 0; i < 3; i++) { }\nint y = i;", "2: 'i' ist nicht deklariert");
        errors("int f() { int k = 1; return k; }\nint y = k;", "2: 'k' ist nicht deklariert");
        errors("int main() { k = 1; return f(); }\nint f() { return k; }", "2: 'k' ist nicht deklariert");
    }

    /** What depends on the values is still found when the program runs. */
    @Test
    void runtimeErrorsStay() {
        for (String c : List.of("int x = 0;\nx = 1 / x;", "int a[2] = {1, 2};\nint x = a[2];", "int x;\nint y = x;",
                "int n = 1;\nint a[n] = {1, 2};", "int x = 1;\nif (x > 5) { y = 7; }\nint z = y;", "y = 7;\nint y = 1;")) {
            assertEquals(List.of(), check(c), c);
            assertTrue(CodeRunner.c(c, 1000).text().contains("Ablauf: Laufzeitfehler"), c);
        }
    }

    /** The C code of the exercises has no error. */
    @Test
    void generatedCodeIsCorrect() {
        for (Shape s : Shape.values()) {
            for (long seed = 0; seed < 200; seed++) {
                ok(CRenderer.program(ProgramGenerator.generate(s, new Random(seed * 13 + s.ordinal()))));
            }
        }
        Pattern listing = Pattern.compile("\\\\begin\\{lstlisting\\}\\[language=C\\]\\n(.*?)\\\\end\\{lstlisting\\}", Pattern.DOTALL);
        for (String id : List.of("aufruf", "rekursion", "array")) {
            String start = id.equals("array") ? "int a[8] = {0};\nint b[8] = {0};\n" : ""; // the exercise gives them as a table
            int n = 0;
            for (long seed = 0; seed < 200; seed++) {
                Matcher m = listing.matcher(Exercises.create(id, "").generate(new JdkRandom(seed * 0x9E3779B97F4A7C15L)).aufgabe());
                while (m.find()) {
                    ok(start + m.group(1).replace("%\\%%", "%")); // LaTeX: escapechar
                    n++;
                }
            }
            assertTrue(n >= 200, id + ": " + n);
        }
    }

    /** Full stack (browser, phone): an error with its line, never an internal error. */
    @Test
    void deepNesting() throws Exception {
        for (String c : List.of("int x = 1" + " + 1".repeat(20_000) + ";",
                "int x = 1;\nx = " + "-(".repeat(3_000) + "x" + ")".repeat(3_000) + ";",
                "int x = 1;\n" + "if (x == 2) x = 3; else ".repeat(3_000) + "x = 4;",
                "int x = 1;\nx = " + "x == 2 ? 3 : ".repeat(3_000) + "4;",
                "int x = 1;\n" + "{".repeat(3_000) + "}".repeat(3_000))) {
            for (int kb = 160; kb <= 1600; kb += 160) {
                String[] text = new String[1];
                Thread t = new Thread(null, () -> text[0] = CodeRunner.c(c, 10_000).text(), "small-stack", kb << 10);
                t.start();
                t.join();
                assertTrue(text[0] != null && (text[0].contains("verschachtelt") || text[0].contains("Programmende erreicht")),
                        c.substring(0, 40) + " " + kb + " KB: " + String.valueOf(text[0]).lines().limit(2).toList());
            }
        }
    }

    /** Both sides are checked and evaluated from left to right, the value is the right one. */
    @Test
    void commaOperator() {
        assertEquals(14, ok("""
                int main() {
                    int i, j, n = 0;
                    for (i = 0, j = 9; i < j; i++, j--) n++;
                    int c = (n += 2, n * 2);
                    return c;
                }""").rueckgabe());
        errors("int a = 1;\na++, x++;", "2: Variable 'x' ist nicht deklariert");
        // a step without effect is the reason for many endless loops
        Report r = CodeRunner.c("for (int i = 0; i < 5; i + 1) { }", 1000);
        assertTrue(r.meldungen().stream().anyMatch(m -> m.text().startsWith("Ausdruck ohne Wirkung")), r.text());
        r = CodeRunner.c("int x = 0;\nx = 3,5;", 1000);
        assertTrue(r.meldungen().stream().anyMatch(m -> m.text().startsWith("Ausdruck ohne Wirkung")), r.text());
    }
}
