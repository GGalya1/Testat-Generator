package de.ro.testat.runner;

import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Explanations for Java and Python habits that do not exist in C (arr.length, for-each, elif, print ...).
 * Only the texts: {@link ForeignSyntax}, {@link CParser} and {@link CChecker} find the place. Methods return null if
 * there is nothing special to say about a word.
 *
 * <p>Sources: [Becker19]. See SOURCES.md.
 */
final class JavaPythonHints {

    /** What stands before the '.' in "x.name"; a positive number is an array with that many elements. */
    static final int ARRAY = 0;
    static final int ARRAY_PARAMETER = -1;
    static final int INT = -2;
    static final int STRING = -3;
    static final int UNKNOWN = -4;

    private static final String NO_MEMBERS = "ein Array hat dort keine Attribute oder Methoden. ";

    private static final Set<String> LENGTH = Set.of("length", "len", "size", "count");
    private static final Set<String> RESIZE = Set.of("append", "add", "push", "insert", "remove", "pop", "extend", "clear");
    private static final Set<String> COLLECTIONS = Set.of("List", "ArrayList", "LinkedList", "Map", "HashMap", "TreeMap",
            "Set", "HashSet", "TreeSet", "Queue", "Deque", "ArrayDeque", "Stack", "Vector", "Optional");

    /** Types that are keywords in C, so never names of variables (unlike byte, String, var ...). */
    private static final Set<String> C_TYPES = Set.of("long", "short", "char", "float", "double", "unsigned", "signed",
            "_Bool", "struct", "const", "static", "auto");

    private JavaPythonHints() {
    }

    static boolean isLength(String name) {
        return LENGTH.contains(name.toLowerCase(Locale.ROOT));
    }

    static boolean isCType(String name) {
        return C_TYPES.contains(name);
    }

    /**
     * Text for "object.name" or "object.name(...)".
     *
     * @param kind     array length or one of the constants above
     * @param advice how to get the length of an {@link #ARRAY_PARAMETER}, see {@link #lengthParameter}
     */
    static String member(String object, int kind, String name, boolean call, String advice) {
        String text = "'" + object + "." + name + (call ? "()" : "") + "' gibt es in C nicht - ";
        switch (object) {
            case "System" -> {
                return name.equals("in") ? text + input() : name.equals("out") || name.equals("err") ? text + output()
                        : text + "das ist Java";
            }
            case "Math", "math" -> {
                return text + "mathematische Funktionen hier selbst schreiben (z. B. mit if oder einer Schleife)";
            }
            case "Integer" -> {
                return name.equals("MAX_VALUE") || name.equals("MIN_VALUE") ? text + variable(name) : text + "das ist Java";
            }
            case "Arrays" -> {
                return text + "Arrays mit einer eigenen Schleife bearbeiten";
            }
            case "this", "self", "super" -> {
                return text + "in C gibt es keine Klassen und Objekte, nur Variablen und Funktionen";
            }
            default -> {
            }
        }
        if (name.startsWith("next") && call) { // Scanner
            return text + input();
        }
        if (kind == STRING) {
            return text + "Zeichenketten gibt es hier nur direkt in printf(\"...\")";
        }
        boolean array = kind >= ARRAY_PARAMETER;
        if (isLength(name)) {
            if (kind == ARRAY_PARAMETER) {
                return text + NO_MEMBERS + advice;
            }
            if (kind == INT) {
                return text + object + " ist eine einzelne int-Zahl, kein Array";
            }
            return text + NO_MEMBERS + (kind > 0 ? "Die Länge (hier " + kind + ") selbst angeben, z. B. int n = " + kind + ";"
                    : "Die Länge aus der Deklaration selbst angeben oder in einer Variablen merken");
        }
        if (RESIZE.contains(name) && call && (array || kind == UNKNOWN)) {
            return text + "ein Array hat dort eine feste Größe und keine Methoden. Es gleich groß genug deklarieren "
                    + "und die Elemente einzeln setzen: " + object + "[i] = ...;";
        }
        if (name.equals("equals")) {
            return text + (array ? "Arrays Element für Element in einer Schleife vergleichen" : "Zahlen mit == vergleichen");
        }
        if (name.equals("toString")) {
            return text + output();
        }
        if (array) {
            return text + NO_MEMBERS + "Mit einer Schleife selbst schreiben";
        }
        return text + "Attribute, Methoden und Klassen gibt es dort nicht, nur Variablen und Funktionen";
    }

    /** Advice for an array parameter: function = header without ')', parameters = names of all int parameters. */
    static String lengthParameter(String function, List<String> parameters) {
        for (String p : parameters) {
            if (isLength(p) || p.equals("n") || p.equalsIgnoreCase("laenge") || p.equalsIgnoreCase("anzahl")) {
                return "Die Länge steht hier wohl schon im Parameter " + p;
            }
        }
        return "In der Funktion ist die Länge nicht bekannt, sie muss als eigener Parameter übergeben werden: "
                + function + ", int n)";
    }

    /** A type that is not int, or a word before the type. */
    static String type(String word) {
        String no = "'" + word + "' wird nicht unterstützt (nur int)";
        return switch (word) {
            case "bool", "_Bool", "boolean", "Boolean" -> "Typ " + no + " - int verwenden: 0 ist falsch, 1 ist wahr";
            case "String", "string", "str" -> "Typ " + no + " - Zeichenketten gibt es hier nur direkt in printf(\"...\")";
            case "float", "double", "Float", "Double" -> "Typ " + no + " - Kommazahlen gibt es im Probelauf nicht";
            case "char", "Character" -> "Typ " + no + " - ein einzelnes Zeichen passt auch in int: int c = 'a';";
            case "Scanner" -> "'Scanner' gibt es in C nicht - " + input();
            case "long", "short", "unsigned", "signed", "byte", "Integer", "Long", "Short", "Byte", "auto", "var", "let",
                    "Object" -> "Typ " + no;
            case "struct" -> "'struct' wird nicht unterstützt (nur int-Variablen und int-Arrays)";
            case "const", "final" -> "'" + word + "' " + (word.equals("final") ? "gibt es in C nicht" : "wird nicht unterstützt")
                    + " - einfach weglassen oder eine Konstante mit #define N 5 festlegen";
            case "static" -> "'static' wird nicht unterstützt - einfach weglassen, z. B. int f(int x) { ... }";
            default -> null;
        };
    }

    /** First word of a statement if another word, a number, '{' or ':' follows (never valid in C). */
    static String statement(String word) {
        return switch (word) {
            case "public", "private", "protected", "abstract" -> "'" + word + "' gibt es in C nicht - Funktionen beginnen "
                    + "direkt mit dem Rückgabetyp: int f(int x) { ... }, das Hauptprogramm mit int main() { ... }";
            case "class", "interface", "extends" -> "Klassen gibt es in C nicht - Funktionen und Variablen stehen "
                    + "direkt in der Datei, das Programm beginnt in int main() { ... }";
            case "import", "from", "package", "using" -> "'" + word + "' gibt es in C nicht - Bibliotheken bindet man mit "
                    + "#include <stdio.h> ein (im Probelauf nicht nötig)";
            case "def", "function" -> "'" + word + "' gibt es in C nicht - Funktionen beginnen mit dem Rückgabetyp, vor jedem "
                    + "Parameter steht sein Typ: int f(int x) { ... }";
            case "try", "catch", "except", "finally", "throw", "raise" -> "'" + word + "' gibt es in C nicht - dort gibt es "
                    + "keine Exceptions. Fehlerfälle vorher mit if prüfen";
            case "global", "nonlocal" -> "'" + word + "' gibt es in C nicht - Funktionen sehen globale Variablen auch so";
            case "print" -> "'print' gibt es in C nicht - " + output();
            default -> null;
        };
    }

    /** First word before '<', e.g. ArrayList&lt;Integer&gt;. */
    static String collection(String word) {
        return COLLECTIONS.contains(word)
                ? "'" + word + "<...>' gibt es in C nicht - nur Arrays mit fester Größe, z. B. int a[10];" : null;
    }

    static String elseIf(String word) {
        return switch (word) {
            case "elif", "elseif", "elsif" -> "'" + word + "' gibt es in C nicht - man schreibt else if (...)";
            default -> null;
        };
    }

    /** if x > 3: (word = if or while). */
    static String conditionWithoutParentheses(String word) {
        return "'(' erwartet nach " + word + " - in C steht die Bedingung in runden Klammern: " + word + " (x > 3) { ... }";
    }

    /** ':' instead of '{'; after = what stands before it, e.g. "else". */
    static String colon(String after) {
        return "Nach " + after + " steht in C kein ':' - was dazugehört, steht in geschweiften Klammern: { ... }";
    }

    /** Hint: a line looks like part of the body of "statement" in the given line, but is not. */
    static String indentation(String statement, int line) {
        return "Diese Zeile gehört nicht mehr zu " + statement + " in Zeile " + line
                + " - die Einrückung zählt in C nicht, mehrere Anweisungen brauchen { }";
    }

    /** a, b = b, a */
    static String multipleAssignment() {
        return "Mehrere Zuweisungen auf einmal (a, b = b, a) gibt es in C nicht - einzeln schreiben, "
                + "zum Tauschen mit einer Hilfsvariablen: int h = a; a = b; b = h;";
    }

    /** f(int x) { ... } */
    static String functionWithoutType(String name) {
        return "Vor der Funktion '" + name + "' fehlt der Rückgabetyp: "
                + (name.equals("main") ? "int main() { ... }" : "int " + name + "(...) { ... } oder void " + name + "(...) { ... }");
    }

    /** int f(x) { ... } */
    static String parameterWithoutType(String name) {
        return "Vor dem Parameter '" + name + "' fehlt der Typ - in C steht er vor jedem Parameter: int " + name;
    }

    /** A word inside an expression where an operator is expected (previous = word before it). */
    static String operator(String previous, String word) {
        return switch (word) {
            case "and" -> "'and' gibt es in C nicht - das logische Und schreibt man &&";
            case "or" -> "'or' gibt es in C nicht - das logische Oder schreibt man ||";
            case "is" -> "'is' gibt es in C nicht - Vergleiche schreibt man mit == oder !=";
            case "in" -> "'in' gibt es in C nicht - ein Array mit einer Schleife durchsuchen";
            default -> previous.equals("not") ? not() : null;
        };
    }

    private static String not() {
        return "'not' gibt es in C nicht - die Verneinung schreibt man mit !, z. B. !(x > 3)";
    }

    /** Two C operators without a space between them that are one operator in Java, Python or JavaScript. */
    static String symbol(String operator) {
        return switch (operator) {
            case ">>>", ">>>=" -> "'>>>' gibt es nur in Java - in C gibt es nur >>, das bei int mit dem Vorzeichenbit auffüllt (wie srai)";
            case "**" -> "'**' gibt es in C nicht - Potenzen mit einer Schleife berechnen, Zweierpotenzen mit 1 << n";
            case "===", "!==" -> "'" + operator + "' gibt es in C nicht - man schreibt " + operator.substring(0, 2);
            case "<>" -> "'<>' gibt es in C nicht - ungleich schreibt man !=";
            case "=>", "=<" -> "'" + operator + "' gibt es in C nicht - man schreibt " + operator.charAt(1) + "=";
            default -> null;
        };
    }

    /** 7 // 2 */
    static String floorDivision() {
        return "';' fehlt: '//' beginnt in C einen Kommentar, auch das ';' dahinter gehört dazu - die ganzzahlige Division "
                + "schreibt man mit /";
    }

    /** a if x else b */
    static String conditionalExpression() {
        return "'a if x else b' gibt es in C nicht - man schreibt x ? a : b";
    }

    /** Word before a name at the start of a value: new Foo(), lambda x. */
    static String wordBeforeName(String word) {
        return switch (word) {
            case "new" -> "'new' gibt es in C nicht - keine Objekte, und Arrays legt schon die Deklaration an: int a[10];";
            case "lambda" -> "'lambda' gibt es in C nicht - eine normale Funktion schreiben: int f(int x) { return x + 1; }";
            default -> null;
        };
    }

    /** int(x) */
    static String intFunction() {
        return "int(...) gibt es in C nicht - hier sind alle Werte schon ganze Zahlen vom Typ int";
    }

    /** a[0:2] */
    static String slice(String array) {
        return "Teilbereiche wie " + array + "[0:2] gibt es in C nicht - die Elemente einzeln in einer Schleife kopieren";
    }

    /** Name that is read but not declared. */
    static String variable(String name) {
        return switch (name) {
            case "true", "True" -> "in C ist 1 wahr und 0 falsch, hier 1 schreiben";
            case "false", "False" -> "in C ist 1 wahr und 0 falsch, hier 0 schreiben";
            case "null", "None", "NULL" -> "eine int-Variable hat in C immer eine Zahl als Wert (z. B. 0 oder -1)";
            case "pass" -> "in C genügt ein leerer Block { }";
            case "INT_MAX", "MAX_VALUE" -> "der größte int-Wert ist 0x7FFFFFFF (2147483647)";
            case "INT_MIN", "MIN_VALUE" -> "der kleinste int-Wert ist 0x80000000 (-2147483648)";
            default -> null;
        };
    }

    /** Name that is called but not defined. */
    static String function(String name) {
        return switch (name) {
            case "len", "length", "size", "sizeOf" -> "die Länge eines Arrays in C selbst angeben, "
                    + "in einer Funktion als eigenen Parameter übergeben: int f(int a[], int n)";
            case "print", "println", "echo" -> output();
            case "input" -> input();
            case "str" -> "Zeichenketten gibt es hier nur direkt in printf(\"...\")";
            case "range" -> "Zählschleifen schreibt man in C so: for (int i = 0; i < n; i++)";
            case "sum", "sorted", "reversed", "list" -> "mit einer Schleife selbst schreiben";
            case "not" -> "die Verneinung schreibt man mit !, z. B. !(x > 3)";
            default -> null;
        };
    }

    private static String output() {
        return "Ausgabe mit printf, z. B. printf(\"x = %d\\n\", x);";
    }

    private static String input() {
        return "Eingaben gibt es im Probelauf nicht. Werte direkt zuweisen, z. B. int x = 5;";
    }

    /** f"x = {x}" */
    static String formatString() {
        return "f\"...\" gibt es in C nicht - " + output();
    }

    /** "text" + x or "text" % x. */
    static String stringOperator(String op) {
        return "Zeichenketten kann man in C nicht mit " + op + " zusammensetzen - Werte kommen mit %d in den Text: "
                + "printf(\"x = %d\\n\", x);";
    }

    /** for (int x : a), for x in a, for i in range(n); limit = argument of range or null. */
    static String forEach(String variable, String collection, String limit) {
        if (collection.equals("range")) {
            return "'for ... in range(...)' gibt es in C nicht - eine Zählschleife schreibt man so: for (int " + variable
                    + " = 0; " + variable + " < " + (limit == null ? "n" : limit) + "; " + variable + "++) { ... }";
        }
        return "Eine Schleife direkt über die Elemente gibt es in C nicht - über den Index zählen: "
                + "for (int i = 0; i < n; i++) { ... " + (collection.isEmpty() ? "a" : collection) + "[i] ... } (n = Länge des Arrays)";
    }

    /** Function used above its definition; prototype = its declaration, e.g. "int f(int x);". */
    static String callBeforeDeclaration(String name, int line, String prototype) {
        return "'" + name + "' wird aufgerufen, steht aber erst in Zeile " + line + ". In C muss eine Funktion vor dem Aufruf bekannt "
                + "sein, sonst meldet der Compiler einen Fehler oder eine Warnung - die Funktion nach oben schieben oder ganz oben "
                + "deklarieren: " + prototype;
    }

    /** int[] a (Java); size = text between the brackets of "new int[...]", "" with initial values, null if unknown. */
    static String javaArray(String name, String size, boolean parameter) {
        return "In C stehen die eckigen Klammern hinter dem Namen: int " + name + "[" + (size == null ? parameter ? "" : "10" : size) + "]"
                + (parameter ? "" : size != null && size.isEmpty() ? " = {1, 2, 3};" : ";")
                + (parameter ? "" : size == null ? " (die Größe ist fest)" : size.isEmpty() ? "" : " ('new' entfällt)");
    }

    /** int[] without a name after it. */
    static String bracketsBeforeName() {
        return "In C stehen die eckigen Klammern hinter dem Namen: int a[10];";
    }

    /** a = [1, 2, 3] */
    static String valuesInBrackets(String array) {
        return "Werte in eckigen Klammern gibt es in C nicht - ein Array mit Werten schreibt man so: int " + array + "[] = {1, 2, 3};";
    }

    static String arrayReturn() {
        return "Eine Funktion kann in C kein Array zurückgeben - das Array als Parameter übergeben und in der Funktion füllen, "
                + "z. B. void f(int a[], int n) (es wird nicht kopiert)";
    }

    static String newArray(String declaration) {
        return "'new' gibt es in C nicht - die Deklaration legt das Array schon an: " + declaration
                + "; (die Elemente sind danach nicht automatisch 0)";
    }

    // --- characters and comments, found by the lexer

    /** 1_000 */
    static String numberWithUnderscore() {
        return "Unterstriche in Zahlen gibt es in C nicht - die Zahl ohne '_' schreiben";
    }

    /** """text""" */
    static String tripleQuotes() {
        return "Drei Anführungszeichen (Python) gibt es in C nicht - Kommentare mit // oder /* */";
    }

    /** 'text' */
    static String textInSingleQuotes() {
        return "In ' ' steht in C genau ein Zeichen - Zeichenketten schreibt man mit \"...\"";
    }

    /** Character that does not exist in C. */
    static String character(char c) {
        return switch (c) {
            case '#' -> "'#' beginnt in C keinen Kommentar - Kommentare schreibt man mit // oder /* */";
            case '@' -> "'@' (Annotationen wie @Override) gibt es in C nicht - die Zeile weglassen";
            case '\u00D7' -> "'\u00D7' ist kein Mal-Zeichen in C - bitte '*' verwenden";
            default -> null;
        };
    }

    /** # at the start of a line, but no directive like #include; word = first word after it. */
    static String commentWithHash(String word) {
        return "'#" + word + "' ist keine Präprozessor-Anweisung - Kommentare schreibt man in C mit // oder /* */";
    }
}
