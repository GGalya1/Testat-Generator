package de.ro.testat.runner;

import de.ro.testat.runner.CParser.SyntaxError;
import de.ro.testat.runner.CParser.T;
import de.ro.testat.runner.CParser.Tok;

import java.util.List;
import java.util.regex.Pattern;

/**
 * Finds Java and Python syntax in the tokens of a C program; the texts are in {@link JavaPythonHints}.
 *
 * <p>{@link CParser} asks at the places where such code would lead to a confusing error. k is always the index of the
 * current token. All methods return null if there is nothing special, then the parser goes on as usual. A word may
 * only be special where it would be an error in C (test noFalseAlarm).
 *
 * <p>Sources: [Becker19]. See SOURCES.md.
 */
final class ForeignSyntax {

    /** Rest of a line like "// 2;" after a number or variable: probably a division, not a comment. */
    private static final Pattern FLOOR_DIVISION = Pattern.compile("\\s*//=?\\s*[\\w()]+(\\[\\w+])?\\s*([-+*/%]\\s*[\\w()]+\\s*)*;\\s*");

    private final List<Tok> toks;
    private final String[] lines;

    ForeignSyntax(List<Tok> toks, String[] lines) {
        this.toks = toks;
        this.lines = lines;
    }

    /** Token at index i, the last one (EOF) if there are not so many. */
    private Tok tok(int i) {
        return toks.get(Math.min(toks.size() - 1, i));
    }

    /** Compares only the text, so it is also true for a string "(". */
    private boolean is(int i, String text) {
        return tok(i).text().equals(text);
    }

    private static boolean isWordOrNumber(Tok t) {
        return t.typ() == T.ID || t.typ() == T.NUM;
    }

    /** Error at the token t; null if there is no text. */
    private static SyntaxError at(Tok t, String text) {
        return text == null ? null : new SyntaxError(t.zeile(), t.spalte(), text);
    }

    // --- statements

    /** Start of a statement: String s, public static, elif (...), ArrayList&lt;Integer&gt;, x //= 2. */
    SyntaxError statement(int k) {
        Tok t = tok(k);
        Tok next = tok(k + 1);
        if (next.zeile() > t.zeile() && next.typ() == T.ID && !CParser.SCHLUESSELWOERTER.contains(t.text())) {
            SyntaxError division = floorDivision(t);
            if (division != null) {
                return division;
            }
        }
        boolean operator = next.typ() == T.OP;
        String text = null;
        if (next.typ() == T.ID || operator && is(k + 1, "*") || is(k + 1, "[") && is(k + 2, "]")) {
            text = JavaPythonHints.type(t.text());
        }
        if (text == null && (!operator || is(k + 1, "{") || is(k + 1, ":"))) {
            text = JavaPythonHints.statement(t.text());
        }
        if (text == null && is(k + 1, "<")) {
            text = JavaPythonHints.collection(t.text());
        }
        if (text == null && (!operator || is(k + 1, "(") || is(k + 1, "!"))) {
            text = JavaPythonHints.elseIf(t.text());
        }
        return at(t, text);
    }

    /** "for (int x : a)", "for x in a:", "for i in range(5):"; the current token is the one after "for". */
    SyntaxError forEach(int k) {
        int i = k + (tok(k).typ() == T.OP && is(k, "(") ? 1 : 0);
        while (tok(i).typ() == T.ID && tok(i + 1).typ() == T.ID && !is(i + 1, "in")) {
            i++; // type, e.g. final int
        }
        Tok name = tok(i);
        Tok collection = tok(i + 2);
        if (name.typ() != T.ID || !is(i + 1, "in") && !is(i + 1, ":") || is(i + 2, "=")) { // "int in = 0" is a normal variable
            return null;
        }
        Tok limit = tok(i + 4);
        boolean simple = limit.typ() != T.OP && is(i + 5, ")");
        return at(tok(k), JavaPythonHints.forEach(name.text(), collection.typ() == T.ID ? collection.text() : "",
                simple ? limit.text() : null));
    }

    // --- declarations

    /** Word instead of "int" before a parameter: another type, or no type as in Python. */
    SyntaxError parameterType(int k) {
        Tok t = tok(k);
        if (t.typ() != T.ID) {
            return null;
        }
        String type = is(k + 1, ",") || is(k + 1, ")") ? null : JavaPythonHints.type(t.text());
        return at(t, type != null ? type : JavaPythonHints.parameterWithoutType(t.text()));
    }

    /** "int[] a" (Java); the current token is the '['. */
    SyntaxError javaArray(int k, boolean parameter) {
        int i = k;
        while (is(i, "[") || is(i, "]") || tok(i).typ() == T.NUM) {
            i++;
        }
        Tok name = tok(i);
        if (name.typ() != T.ID) {
            return at(tok(k), JavaPythonHints.bracketsBeforeName());
        }
        if (is(i + 1, "(")) {
            return at(tok(k), JavaPythonHints.arrayReturn());
        }
        boolean values = is(i + 1, "=") && !is(i + 2, "new");
        return at(tok(k), JavaPythonHints.javaArray(name.text(), parameter ? null : values ? "" : newSize(i + 2), parameter));
    }

    /**
     * "int a[3] = new int[3]" or "int a[3] = [1, 2, 3]"; the current token is the one after '='.
     *
     * @param size size in the declaration: "" for "int a[]", null if it is not a number
     */
    SyntaxError arrayValues(int k, String name, String size) {
        if (tok(k).typ() == T.STR) {
            return null; // the text "new"
        }
        if (is(k, "[")) {
            return at(tok(k), JavaPythonHints.valuesInBrackets(name));
        }
        if (!is(k, "new")) {
            return null;
        }
        String n = size != null && size.isEmpty() ? newSize(k) : size;
        return at(tok(k), JavaPythonHints.newArray("int " + name + "[" + (n == null ? "10" : n) + "]"));
    }

    /** n of "new int[n]" at token i, null if it is something else. */
    private String newSize(int i) {
        return i + 4 < toks.size() && is(i, "new") && is(i + 2, "[") && tok(i + 3).typ() != T.OP && is(i + 4, "]")
                ? tok(i + 3).text() : null;
    }

    // --- expressions

    /** Start of a value: new Foo(), lambda x: x, int(x), [1, 2]. */
    SyntaxError value(int k) {
        Tok t = tok(k);
        if (t.typ() == T.OP) {
            return is(k, "[") ? at(t, JavaPythonHints.valuesInBrackets("a")) : null;
        }
        if (t.typ() != T.ID) {
            return null;
        }
        return at(t, tok(k + 1).typ() == T.ID ? JavaPythonHints.wordBeforeName(t.text())
                : is(k, "int") && is(k + 1, "(") ? JavaPythonHints.intFunction() : null);
    }

    /**
     * Operators that C does not have: &gt;&gt;&gt;, **, ===, !==, &lt;&gt;, =&gt;, =&lt;. The current token follows the
     * C operator that was read.
     */
    SyntaxError operator(int k) {
        Tok t = tok(k - 1);
        Tok next = tok(k);
        boolean together = next.typ() == T.OP && next.zeile() == t.zeile() && next.spalte() == t.endSpalte();
        return together ? at(t, JavaPythonHints.symbol(t.text() + next.text())) : null;
    }

    /** Python where C expects the token "expected": x and y, not x, x if c else y, 7 // 2, f"...". */
    SyntaxError insteadOf(String expected, int k) {
        Tok t = tok(k);
        Tok previous = tok(Math.max(0, k - 1));
        boolean end = expected.equals(";");
        if (t.zeile() != previous.zeile()) {
            return end ? floorDivision(previous) : null;
        }
        if (t.typ() == T.STR && previous.typ() == T.ID && previous.text().equals("f")) {
            return at(t, JavaPythonHints.formatString());
        }
        if (end && t.typ() == T.ID && is(k, "if") && elseInLine(k + 1)) {
            return at(t, JavaPythonHints.conditionalExpression());
        }
        return isWordOrNumber(t) ? at(t, JavaPythonHints.operator(previous.text(), t.text())) : null;
    }

    /** Is there an "else" in the same line, before the next ';'? */
    private boolean elseInLine(int i) {
        for (int j = i; j < toks.size() && tok(j).zeile() == tok(i - 1).zeile() && !is(j, ";"); j++) {
            if (is(j, "else")) {
                return true;
            }
        }
        return false;
    }

    /** "7 // 2" instead of "7 / 2": the comment swallows a number or variable and the ';'. t = token before it. */
    private SyntaxError floorDivision(Tok t) {
        String line = lines[t.zeile() - 1];
        String rest = line.substring(Math.min(line.length(), t.endSpalte() - 1));
        return FLOOR_DIVISION.matcher(rest).matches()
                ? new SyntaxError(t.zeile(), t.endSpalte(), JavaPythonHints.floorDivision()) : null;
    }

    /** Is the '(' before k the start of a type cast? (byte) x is one, (byte) * 2 may be a variable named byte. */
    boolean isCast(int k) {
        Tok t = tok(k);
        if (t.typ() != T.ID) {
            return false;
        }
        return is(k, "int") || JavaPythonHints.isCType(t.text())
                || JavaPythonHints.type(t.text()) != null && is(k + 1, ")") && (isWordOrNumber(tok(k + 2)) || is(k + 2, "("));
    }
}
