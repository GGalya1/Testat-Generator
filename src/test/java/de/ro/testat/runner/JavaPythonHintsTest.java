package de.ro.testat.runner;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Java and Python habits in C code: the message names the reason and the C way, at the right line. */
class JavaPythonHintsTest {

    private static Report run(String code) {
        return CodeRunner.c(code, CodeRunner.MAX_SCHRITTE_C, 500);
    }

    /** First message is an error in this line and contains all parts. */
    private static void error(String code, int line, String... parts) {
        Report r = run(code);
        assertTrue(r.fehler(), "error expected: " + code);
        Message m = r.meldungen().get(0);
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
    void lengthOfAnArray() {
        String a = "int arr[3] = {1, 2, 3};\n";
        error(a + "int n = arr.length;", 2, "'arr.length' gibt es in C nicht", "(hier 3)");
        error(a + "int n = arr.length();", 2, "'arr.length()'", "(hier 3)");
        error(a + "for (int i = 0; i < arr.length; i++) { arr[i] = 0; }", 2, "'arr.length'", "(hier 3)");
        error(a + "int n = arr.Length;", 2, "'arr.Length'", "(hier 3)");
        error(a + "int n = arr.size();", 2, "'arr.size()'", "(hier 3)");
        error(a + "int n = len(arr);", 2, "Funktion 'len' ist nicht definiert", "Länge eines Arrays");
        error("#define N 7\nint arr[N];\nint n = arr.length;", 3, "(hier 7)");
        error("int b[] = {4, 5};\nint n = b.length;", 2, "(hier 2)");
        error("int k = 4;\nint b[k];\nint n = b.length;", 3, "aus der Deklaration");
        error("int x = 5;\nint n = x.length;", 2, "einzelne int-Zahl, kein Array");
        error(a + "int n = arr[0].length;", 2, "einzelne int-Zahl, kein Array");
        error("int n = foo.length;", 1, "keine Attribute oder Methoden");
        error("int n = \"abc\".length();", 1, "Zeichenketten");
    }

    /** The length of a parameter is not known in the function. */
    @Test
    void lengthOfAParameter() {
        error("int f(int arr[]) {\n    return arr.length;\n}", 2, "int f(int arr[], int n)");
        error("void f(int a[], int k) {\n    a[0] = a.length;\n}", 2, "void f(int a[], int k, int n)");
        error("int a[5];\nfor (int i = 0, n = a.length; i < n; i++) { }", 2, "z. B. int n = 5;");
        assertFalse(run("int a[5];\nfor (int i = 0, n = a.length; i < n; i++) { }").text().contains("im for-Kopf"));
        error("for (int i = 0; i < 5, i++) { }", 1, "mit ';', nicht mit ','");
        error("int f(int a[], int n) {\n    return a.length;\n}", 2, "schon im Parameter n");
    }

    /** The innermost declaration counts. */
    @Test
    void lengthKnowsTheBlocks() {
        error("int a[4];\nint main() {\n    { int a[2]; }\n    return a.length;\n}", 4, "(hier 4)");
        error("int a[4];\nint main() {\n    int a[2];\n    return a.length;\n}", 4, "(hier 2)");
        error("int a[4];\nint f(int a) {\n    return a.length;\n}", 3, "kein Array");
    }

    @Test
    void methodsAndClasses() {
        String a = "int a[3] = {1, 2, 3};\n";
        error(a + "a.append(4);", 2, "feste Größe");
        error(a + "a.sort();", 2, "Mit einer Schleife");
        error(a + "if (a.equals(a)) { }", 2, "Element für Element");
        error("System.out.println(\"hallo\");", 1, "'System.out' gibt es in C nicht", "printf");
        error("int x = Math.max(3, 4);", 1, "'Math.max()'");
        error("int x = Integer.MAX_VALUE;", 1, "0x7FFFFFFF");
        error("this.x = 5;", 1, "keine Klassen und Objekte");
        error("Scanner sc = new Scanner(System.in);", 1, "Eingaben gibt es im Probelauf nicht");
        error("public static void main(String[] args) { }", 1, "'public' gibt es in C nicht");
        error("class Main { }", 1, "Klassen gibt es in C nicht");
        error("import java.util.List;", 1, "#include");
        error("ArrayList<Integer> l = new ArrayList<>();", 1, "nur Arrays mit fester Größe");
        error("try { } catch (Exception e) { }", 1, "keine Exceptions");
        error("@Override\nint f() { return 1; }", 1, "Annotationen");
    }

    @Test
    void arraysAsInJavaOrPython() {
        error("int[] arr = {1, 2, 3};", 1, "int arr[] = {1, 2, 3};");
        error("int[] arr = new int[3];", 1, "int arr[3];", "'new' entfällt");
        error("int arr[] = new int[3];", 1, "'new' gibt es in C nicht", "int arr[3];");
        error("int arr[3] = [1, 2, 3];", 1, "int arr[] = {1, 2, 3};");
        error("int f(int[] a) { return a[0]; }", 1, "int a[]");
        error("int[] f(int n) { return n; }", 1, "kein Array zurückgeben");
        error("int a[3];\na = {1, 2, 3};", 2, "nur direkt bei der Deklaration");
        error("int a[2][3];", 1, "Mehrdimensionale Arrays");
        error("int a[3] = {1, 2, 3};\nint x = a[-1];", 2, "Python");
        error("int a[3] = {1, 2, 3};\nint b[2];\nb = a[0:2];", 3, "Teilbereiche");
        error("int a[3];\nint x = a[0];", 2, "wird gelesen, bevor es einen Wert hat", "nicht automatisch 0");
        error("int a[2] = {1, 2};\nint b[2] = {1, 2};\nif (a == b) { }", 3, "nicht mit == vergleichen");
        error("int a[2] = {1, 2};\nprintf(\"%d\", a);", 2, "kein ganzes Array");
    }

    @Test
    void controlFlow() {
        error("for i in range(5):\n    x = i", 1, "for (int i = 0; i < 5; i++)");
        error("int a[2] = {1, 2};\nfor (int x : a) { }", 2, "a[i]");
        error("int x = 5;\nif x > 3:\n    x = 1;", 2, "runden Klammern");
        error("int x = 5;\nif (x > 3):\n    x = 1;", 2, "kein ':'");
        error("int x = 5;\nif (x > 3) { x = 1; }\nelse:\n    x = 2;", 3, "Nach else", "kein ':'");
        error("int x = 5;\nif (x > 3) { x = 1; }\nelif (x > 2) { x = 2; }", 3, "else if");
        error("int x = 5;\nwhlie (x > 3) { x--; }", 2, "meinten Sie 'while'?");
    }

    @Test
    void operators() {
        String x = "int x = 5;\n";
        error(x + "if (x > 3 and x < 7) { }", 2, "&&");
        error(x + "if (x > 3 or x < 7) { }", 2, "||");
        error(x + "if (not x) { }", 2, "!(x > 3)");
        error(x + "if (x => 5) { }", 2, ">=");
        error(x + "if (x =< 5) { }", 2, "<=");
        error(x + "if (x <> 5) { }", 2, "!=");
        error(x + "if (x === 5) { }", 2, "man schreibt ==");
        error(x + "x = x >>> 1;", 2, "'>>>' gibt es nur in Java");
        error(x + "x >>>= 1;", 2, "'>>>' gibt es nur in Java");
        error(x + "x = 2 ** x;", 2, "1 << n");
        error(x + "x = 7 // 2;\nx = 1;", 2, "Division schreibt man mit /");
        error(x + "x //= 2;\nx = 1;", 2, "Division schreibt man mit /");
        error(x + "x = 7   // Kommentar\nx = 1;", 2, "';' fehlt am Ende der Anweisung");
        error(x + "int y = 1 if x else 2;", 2, "x ? a : b");
        error("int a = 1;\nint b = 2;\na, b = b, a;", 3, "Hilfsvariable");
    }

    @Test
    void valuesFunctionsAndOutput() {
        error("int b = true;", 1, "hier 1 schreiben");
        error("boolean b = 1;", 1, "0 ist falsch, 1 ist wahr");
        error("int x = None;", 1, "immer eine Zahl");
        error("final int N = 5;", 1, "#define N 5");
        error("def f(x):\n    return x", 1, "int f(int x)");
        error("int f(x) { return x; }", 1, "fehlt der Typ");
        error("f(int x) { return x; }", 1, "fehlt der Rückgabetyp");
        error("main() { }", 1, "int main()");
        error("int f(int x) { return x; }\nint y = f(int 5);", 2, "f(5)");
        error("int x = 5;\nprint(x);", 2, "printf(\"x = %d\\n\", x);");
        error("int x = 5;\nprintf(\"x = \" + x);", 2, "nicht mit +");
        error("int x = 5;\nprintf(x);", 2, "printf(\"%d\\n\", x);");
        error("int x = 5;\nprintf(f\"x = {x}\");", 2, "f\"...\"");
        error("printf('hallo');", 1, "genau ein Zeichen");
        error("int x = 5; # Kommentar", 1, "// oder /* */");
        error("int x = input();", 1, "Eingaben gibt es im Probelauf nicht");
    }

    /** The first error counts, also if a later one is an invalid character. */
    @Test
    void firstErrorInTheText() {
        error("int a[2] = {1, 2};\nint n = a.length;\nint x = 5; # Kommentar", 2, "'a.length'");
        error("int main() {\n    int x = 5;\n    x = 'ab';\n}", 3, "genau ein Zeichen");
        error("int x = 5 # Kommentar\nint n = x.length;", 1, "'#' beginnt in C keinen Kommentar");
    }

    /** The program runs, but not as the student expects. */
    @Test
    void hints() {
        assertTrue(ok("int x = 2 ^ 3;\n").get(0).text().contains("XOR"));
        List<Message> m = ok("int x = 1;\nif (x == 0)\n    x = 2;\n    x = 3;\n");
        assertEquals(1, m.size(), m.toString());
        assertEquals(4, m.get(0).zeile());
        assertTrue(m.get(0).text().contains("Einrückung zählt in C nicht"), m.toString());
    }

    /** Fine in Java, but C reads the file from top to bottom. */
    @Test
    void callBeforeTheFunction() {
        String f = "int f(int a[], int n) {\n    return a[0] + n;\n}\n";
        String main = "int main() {\n    int a[1] = {1};\n    f(a, 1);\n    return f(a, 2);\n}\n";
        List<Message> m = ok(main + f);
        assertEquals(1, m.size(), m.toString()); // only the first call
        assertEquals(3, m.get(0).zeile());
        assertTrue(m.get(0).text().contains("erst in Zeile 6"), m.toString());
        assertTrue(m.get(0).text().endsWith("int f(int a[], int n);"), m.toString());
        assertEquals("3", run(main + f).rueckgabe().toString()); // it runs anyway

        assertEquals(List.of(), ok(f + main));
        assertEquals(List.of(), ok("int f(int a[], int n);\n" + main + f));
        assertTrue(ok("void g() { h(); }\nvoid h() { }\ng();\n").get(0).text().endsWith("void h(void);"));
        // mutual recursion works only with a declaration
        String g = "int g(int n) { return n == 0 ? 0 : h(n - 1); }\nint h(int n) { return n == 0 ? 1 : g(n - 1); }\nint x = g(3);\n";
        assertEquals(1, ok(g).size());
        assertEquals(List.of(), ok("int h(int n);\n" + g));
        // not defined at all: the usual error, no hint
        error("int x = f(1);", 1, "nicht definiert");
    }

    /** Correct C stays free of messages. */
    /** A comma that is no comma operator: the message names the reason, not a missing ';'. */
    @Test
    void commaByMistake() {
        error("int a = 1;\nint b = 2;\na, b = b, a;", 3, "Mehrere Zuweisungen auf einmal");
        error("int a = 1;\nif (a > 0, a < 5) { }", 2, "nicht mit ','", "&& (und)");
        error("int f(int a) {\nreturn a, 1;\n}", 2, "genau einen Wert");
        error("int i;\nfor (i = 0, i < 3, i++) { }", 2, "trennt man die drei Teile mit ';'");
    }

    @Test
    void noFalseAlarm() {
        for (String c : List.of(
                // names that are only special in Java or Python
                "int in = 1;\nint is = in;\nint and = 2;\nint not = 3;\nint new = not - and;\nint str = 4;\nint len = str + new;\n",
                "int byte = 3;\nint y = (byte) * 2;\nint var = (byte);\n",
                "int len(int a[], int n) { return n; }\nint a[2] = {1, 2};\nint x = len(a, 2);\n",
                "for (int in = 0; in < 2; in++) { }\n",
                // indentation
                "int x = 0;\nif (x == 0)\n    x = 1;\nelse if (x == 1)\n    x = 2;\nelse\n    x = 3;\nx = 4;\n",
                "int x = 0;\nfor (int i = 0; i < 2; i++)\n    for (int j = 0; j < 2; j++)\n        x++;\nx = 1;\n",
                "int x = 0;\nif (x == 1) x = 2;\nx = 3;\n",
                "int x = 0;\ndo // Rumpf;\n    x++;\nwhile (x < 3);\n",
                // operators
                "int x = 6 ^ 3;\nint y = x-->0;\nint z = x >> 1;\nz >>= 1;\nint k = 2 ^ x;\n",
                "int a[2] = {1, 1};\nint x = a[0] == a[1] ? 'a' : '\\'';\n",
                // comma operator
                "int i;\nint j;\nfor (i = 0, j = 3; i < j; i++, j--) { }\n",
                "int n = 5;\nint s = 0;\nn = n & 1 ? 3 * n + 1 : n >> 1, s++;\n",
                "void f(int x) { }\nint a = 0;\nf(a), a++, f(a);\nwhile (a--, a > 0) { }\n",
                "int a = 1;\na > 0 ? a++ : a--;\na == 2 && (a = 3);\n")) {
            assertEquals(List.of(), ok(c), c);
        }
    }
}
