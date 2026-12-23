package de.ro.testat.runner;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Hand-written recursive-descent parser for a subset of C (int, arrays, functions, if/else, loops,
 * printf/putchar). Statements without main are allowed. Stops at the first syntax error.
 *
 * <p>Sources: [Nystrom21, ch. 6], [Norvell], [Becker19]. See SOURCES.md.
 */
public final class CParser {

    // --- AST

    record Pos(int zeile, int spalte) {
    }

    sealed interface Expr permits Num, Str, Var, Index, Assign, Unary, IncDec, Binary, Ternary, Call {
        Pos pos();
    }

    record Num(int wert, Pos pos) implements Expr {
    }

    record Str(String text, Pos pos) implements Expr {
    }

    record Var(String name, Pos pos) implements Expr {
    }

    record Index(String name, Expr index, Pos pos) implements Expr {
    }

    record Assign(Expr ziel, String op, Expr wert, Pos pos) implements Expr {
    }

    record Unary(String op, Expr e, Pos pos) implements Expr {
    }

    record IncDec(Expr ziel, boolean prefix, boolean plus, Pos pos) implements Expr {
    }

    record Binary(String op, Expr l, Expr r, Pos pos) implements Expr {
    }

    record Ternary(Expr bed, Expr ja, Expr nein, Pos pos) implements Expr {
    }

    record Call(String name, List<Expr> args, Pos pos) implements Expr {
    }

    sealed interface Stmt permits Decl, ExprStmt, If, While, DoWhile, For, Block, Return, Break, Continue, Empty {
        Pos pos();
    }

    /** A variable in a declaration; groesse != null for arrays. */
    record DeclItem(String name, Expr groesse, Expr init, List<Expr> arrayInit, Pos pos) {
    }

    record Decl(List<DeclItem> items, Pos pos) implements Stmt {
    }

    record ExprStmt(Expr e, Pos pos) implements Stmt {
    }

    record If(Expr bed, Stmt dann, Stmt sonst, Pos pos) implements Stmt {
    }

    record While(Expr bed, Stmt rumpf, Pos pos) implements Stmt {
    }

    record DoWhile(Stmt rumpf, Expr bed, Pos pos) implements Stmt {
    }

    record For(Stmt init, Expr bed, Expr schritt, Stmt rumpf, Pos pos) implements Stmt {
    }

    record Block(List<Stmt> stmts, Pos pos) implements Stmt {
    }

    record Return(Expr wert, Pos pos) implements Stmt {
    }

    record Break(Pos pos) implements Stmt {
    }

    record Continue(Pos pos) implements Stmt {
    }

    record Empty(Pos pos) implements Stmt {
    }

    record Param(String name, boolean array) {
    }

    record Func(String name, boolean istVoid, List<Param> params, Block rumpf, Pos pos) {
    }

    /**
     * Program: functions and top-level statements; hinweise = warnings like gcc -Wall (if (x = 0), ...).
     *
     * <p>Sources: [GCC-Warn]. See SOURCES.md.
     */
    public record Program(List<Func> funktionen, List<Stmt> oben, List<Message> hinweise) {
    }

    /** Syntax error with position. */
    public static final class SyntaxError extends RuntimeException {
        final int zeile;
        final int spalte;

        SyntaxError(int zeile, int spalte, String text) {
            super(text);
            this.zeile = zeile;
            this.spalte = spalte;
        }

        public Message meldung() {
            return Message.fehler(zeile, spalte, getMessage());
        }
    }

    // --- lexer

    enum T { NUM, ID, STR, OP, EOF }

    record Tok(T typ, String text, int wert, int zeile, int spalte, int endSpalte) {
    }

    private static final String[] OPS = {"<<=", ">>=", "++", "--", "+=", "-=", "*=", "/=", "%=", "&=", "|=", "^=",
            "<<", ">>", "<=", ">=", "==", "!=", "&&", "||", "+", "-", "*", "/", "%", "<", ">", "=", "!", "~",
            "&", "|", "^", "?", ":", "(", ")", "{", "}", "[", "]", ";", ",", "."};

    /** Characters that look like spaces (copied from PDF/Word): non-breaking, thin, invisible. */
    private static boolean unsichtbaresLeerzeichen(char c) {
        return c == '\u00A0' || c == '\u2007' || c == '\u202F' || c == '\u2009' || c == '\u200A' || c == '\u2002'
                || c == '\u2003' || c == '\u200B' || c == '\u2060' || c == '\uFEFF' || c == '\u3000';
    }

    /** Explanation for typographic characters from PDF/Word/slides; null otherwise. */
    private static String typografisch(char c) {
        if ("\u201C\u201D\u201E\u201F\u00AB\u00BB\u2033".indexOf(c) >= 0) {
            return "Typografisches Anführungszeichen '" + c + "' (aus PDF/Word kopiert?) - in C für Zeichenketten nur \"";
        }
        if ("\u2018\u2019\u201A\u201B\u2032\u00B4\u0060".indexOf(c) >= 0) {
            return "Typografisches Hochkomma '" + c + "' (aus PDF/Word kopiert?) - in C für Zeichen nur '";
        }
        if ("\u2013\u2014\u2212".indexOf(c) >= 0) {
            return "Strich '" + c + "' ist kein Minus (aus PDF/Word kopiert?) - bitte '-' verwenden";
        }
        if (c == '\u00D7') {
            return "'\u00D7' ist kein Mal-Zeichen in C - bitte '*' verwenden";
        }
        return null;
    }

    /**
     * Splits the source into tokens (added to out, so they are known up to an error). makros: names from #define
     * without parameters ("#define N 10"), replaced by the tokens of their value.
     */
    private static List<Tok> lex(String q, Map<String, List<Tok>> makros, List<Tok> out) {
        int i = 0, zeile = 1, sp = 1;
        int n = q.length();
        while (i < n) {
            char c = q.charAt(i);
            if (c == '\n') {
                i++;
                zeile++;
                sp = 1;
                continue;
            }
            if (Character.isWhitespace(c) || unsichtbaresLeerzeichen(c)) {
                i++;
                sp++;
                continue;
            }
            if (c == '#' && (out.isEmpty() || out.get(out.size() - 1).zeile() < zeile)) { // #include, #define ...
                int ende = i;
                while (ende < n && q.charAt(ende) != '\n') {
                    ende++;
                }
                direktive(q.substring(i + 1, ende), zeile, sp, makros);
                sp += ende - i;
                i = ende;
                continue;
            }
            if (c == '/' && i + 1 < n && q.charAt(i + 1) == '/') {
                while (i < n && q.charAt(i) != '\n') {
                    i++;
                }
                continue;
            }
            if (c == '/' && i + 1 < n && q.charAt(i + 1) == '*') {
                int z0 = zeile, s0 = sp;
                i += 2;
                sp += 2;
                while (i + 1 < n && !(q.charAt(i) == '*' && q.charAt(i + 1) == '/')) {
                    if (q.charAt(i) == '\n') {
                        zeile++;
                        sp = 1;
                    } else {
                        sp++;
                    }
                    i++;
                }
                if (i + 1 >= n) {
                    throw new SyntaxError(z0, s0, "Kommentar /* wird nicht mit */ geschlossen");
                }
                i += 2;
                sp += 2;
                continue;
            }
            int s0 = sp;
            if (Character.isDigit(c)) {
                int j = i;
                if (c == '0' && j + 1 < n && (q.charAt(j + 1) == 'x' || q.charAt(j + 1) == 'X')) {
                    j += 2;
                    while (j < n && Character.digit(q.charAt(j), 16) >= 0) {
                        j++;
                    }
                } else if (c == '0' && j + 1 < n && (q.charAt(j + 1) == 'b' || q.charAt(j + 1) == 'B')) {
                    j += 2;
                    while (j < n && (q.charAt(j) == '0' || q.charAt(j) == '1')) {
                        j++;
                    }
                } else {
                    while (j < n && Character.isDigit(q.charAt(j))) {
                        j++;
                    }
                }
                if (j < n && q.charAt(j) == '.') {
                    int e = j + 1;
                    while (e < n && (Character.isLetterOrDigit(q.charAt(e)))) {
                        e++;
                    }
                    throw new SyntaxError(zeile, s0, "Kommazahl '" + q.substring(i, e) + "' wird nicht unterstützt"
                            + " (nur ganze Zahlen vom Typ int)");
                }
                if (j < n && q.charAt(j) == '_') {
                    throw new SyntaxError(zeile, s0, "Unterstriche in Zahlen gibt es in C nicht - die Zahl ohne '_' schreiben");
                }
                if (j < n && Character.isLetter(q.charAt(j))) {
                    throw new SyntaxError(zeile, s0, "Ungültige Zahl '" + q.substring(i, Math.min(n, j + 1))
                            + "' (nur ganze Zahlen vom Typ int)");
                }
                String t = q.substring(i, j);
                long v;
                try {
                    v = t.startsWith("0x") || t.startsWith("0X") ? Long.parseLong(t.substring(2), 16)
                            : t.startsWith("0b") || t.startsWith("0B") ? Long.parseLong(t.substring(2), 2)
                            : t.length() > 1 && t.charAt(0) == '0' ? Long.parseLong(t.substring(1), 8) // as in C: 010 == 8
                            : Long.parseLong(t);
                } catch (NumberFormatException e) {
                    boolean oktal = t.length() > 1 && t.charAt(0) == '0' && Character.isDigit(t.charAt(1));
                    throw new SyntaxError(zeile, s0, "Ungültige Zahl '" + t + "'"
                            + (oktal ? " (eine führende 0 bedeutet in C eine Oktalzahl, nur Ziffern 0-7)" : ""));
                }
                if (v > 0xFFFF_FFFFL) {
                    throw new SyntaxError(zeile, s0, "Zahl " + t + " passt nicht in 32 Bit");
                }
                out.add(new Tok(T.NUM, t, (int) v, zeile, s0, s0 + (j - i)));
                sp += j - i;
                i = j;
                continue;
            }
            if (Character.isLetter(c) || c == '_') {
                int j = i;
                while (j < n && (Character.isLetterOrDigit(q.charAt(j)) || q.charAt(j) == '_')) {
                    j++;
                }
                String name = q.substring(i, j);
                List<Tok> makro = makros.get(name);
                if (makro == null) {
                    out.add(new Tok(T.ID, name, 0, zeile, s0, s0 + (j - i)));
                } else {
                    for (Tok m : makro) { // value of the #define at the position of the name
                        out.add(new Tok(m.typ(), m.text(), m.wert(), zeile, s0, s0 + (j - i)));
                    }
                }
                sp += j - i;
                i = j;
                continue;
            }
            if (q.startsWith("\"\"\"", i) || q.startsWith("'''", i)) {
                throw new SyntaxError(zeile, s0, "Drei Anführungszeichen (Python) gibt es in C nicht - Kommentare mit // oder /* */");
            }
            if (c == '"') {
                StringBuilder sb = new StringBuilder();
                int j = i + 1;
                while (j < n && q.charAt(j) != '"' && q.charAt(j) != '\n') {
                    char d = q.charAt(j);
                    if (d == '\\' && j + 1 < n) {
                        char e = q.charAt(++j);
                        sb.append(switch (e) {
                            case 'n' -> '\n';
                            case 't' -> '\t';
                            case '0' -> '\0';
                            default -> e;
                        });
                    } else {
                        sb.append(d);
                    }
                    j++;
                }
                if (j >= n || q.charAt(j) != '"') {
                    throw new SyntaxError(zeile, s0, "Zeichenkette wird nicht mit \" geschlossen");
                }
                out.add(new Tok(T.STR, sb.toString(), 0, zeile, s0, s0 + (j + 1 - i)));
                sp += j + 1 - i;
                i = j + 1;
                continue;
            }
            if (c == '\'') {
                int j = i + 1;
                int v;
                if (j < n && q.charAt(j) == '\\' && j + 1 < n) {
                    char e = q.charAt(j + 1);
                    v = switch (e) {
                        case 'n' -> '\n';
                        case 't' -> '\t';
                        case '0' -> 0;
                        default -> e;
                    };
                    j += 2;
                } else if (j < n) {
                    v = q.charAt(j);
                    j++;
                } else {
                    v = 0;
                }
                if (j < n && q.charAt(j) != '\'' && vorZeilenende(q, j, '\'')) {
                    throw new SyntaxError(zeile, s0, "In ' ' steht in C genau ein Zeichen - Zeichenketten schreibt man mit \"...\"");
                }
                if (j >= n || q.charAt(j) != '\'') {
                    throw new SyntaxError(zeile, s0, "Zeichenkonstante wird nicht mit ' geschlossen");
                }
                out.add(new Tok(T.NUM, q.substring(i, j + 1), v, zeile, s0, s0 + (j + 1 - i)));
                sp += j + 1 - i;
                i = j + 1;
                continue;
            }
            String op = null;
            for (String o : OPS) {
                if (q.startsWith(o, i)) {
                    op = o;
                    break;
                }
            }
            if (op == null) {
                String t = c == '#' ? "'#' beginnt in C keinen Kommentar - Kommentare schreibt man mit // oder /* */"
                        : c == '@' ? "'@' (Annotationen wie @Override) gibt es in C nicht - die Zeile weglassen" : typografisch(c);
                throw new SyntaxError(zeile, s0, t != null ? t : "Unerwartetes Zeichen '" + c + "'");
            }
            out.add(new Tok(T.OP, op, 0, zeile, s0, s0 + op.length()));
            sp += op.length();
            i += op.length();
        }
        out.add(new Tok(T.EOF, "Dateiende", 0, zeile, sp, sp));
        return out;
    }

    /** Does c appear in q from position i on, before the end of the line? */
    private static boolean vorZeilenende(String q, int i, char c) {
        int ende = q.indexOf('\n', i);
        int j = q.indexOf(c, i);
        return j >= 0 && (ende < 0 || j < ende);
    }

    private static final Set<String> NICHT_UNTERSTUETZTE_DIREKTIVEN = Set.of("if", "ifdef", "ifndef", "elif", "else",
            "endif", "error", "line", "elifdef", "elifndef", "warning");

    /** A line starting with # (without the #). */
    private static void direktive(String zeile, int nr, int spalte, Map<String, List<Tok>> makros) {
        String t = zeile.trim();
        int j = 0;
        while (j < t.length() && Character.isLetter(t.charAt(j))) {
            j++;
        }
        String wort = t.substring(0, j);
        String rest = t.substring(j);
        switch (wort) {
            case "", "include", "pragma" -> {
                // #include <stdio.h> etc.: nothing to do
            }
            case "define" -> {
                String r = rest.trim();
                int e = 0;
                while (e < r.length() && (Character.isLetterOrDigit(r.charAt(e)) || r.charAt(e) == '_')) {
                    e++;
                }
                if (e == 0 || Character.isDigit(r.charAt(0))) {
                    throw new SyntaxError(nr, spalte, "#define: Name erwartet (z. B. #define N 10)");
                }
                if (e < r.length() && r.charAt(e) == '(') {
                    throw new SyntaxError(nr, spalte, "Makros mit Parametern (#define " + r.substring(0, e)
                            + "(...)) werden nicht unterstützt - bitte eine Funktion schreiben");
                }
                List<Tok> wert;
                try {
                    wert = new ArrayList<>(lex(r.substring(e), makros, new ArrayList<>()));
                } catch (SyntaxError f) {
                    throw new SyntaxError(nr, spalte, "#define " + r.substring(0, e) + ": " + f.getMessage());
                }
                wert.remove(wert.size() - 1); // EOF
                makros.put(r.substring(0, e), wert);
            }
            case "undef" -> makros.remove(rest.trim());
            default -> throw new SyntaxError(nr, spalte, NICHT_UNTERSTUETZTE_DIREKTIVEN.contains(wort)
                    ? "#" + wort + " wird nicht unterstützt (nur #include und #define NAME Wert)"
                    : "'#" + wort + "' ist keine Präprozessor-Anweisung - Kommentare schreibt man in C mit // oder /* */");
        }
    }

    // --- parser

    private final List<Tok> toks;
    private final String[] zeilen;
    private int k;
    private final List<Message> hinweise = new ArrayList<>();
    /** Depth of nested loops at the current position (for break/continue). */
    private int schleifen;
    /**
     * First array with more values than its size. {@link CChecker} reports it, but does not run after a syntax
     * error further down; then this one is shown, because it comes first in the text.
     */
    private SyntaxError zuVieleWerte;
    /** Function whose body is being read (null: top level). */
    private String funktion;
    private boolean funktionVoid;
    /** Functions defined or declared so far; calls of other ones by name, only the first call each. */
    private final Set<String> bekannteFunktionen = new HashSet<>();
    private final Map<String, Pos> fruehereAufrufe = new LinkedHashMap<>();
    /** What to do about "a.length" for an array parameter of this function. */
    private String laengenRat = "";
    /**
     * Declared names from inner to outer block, value = array length or a constant of {@link JavaPythonHints}.
     * Only for the explanation of "arr.length".
     */
    private final Deque<Map<String, Integer>> namen = new ArrayDeque<>();

    static final Set<String> SCHLUESSELWOERTER = Set.of("int", "void", "if", "else", "while", "do", "for", "return",
            "break", "continue");

    /** Words beginners often mistype (for "meinten Sie ...?"). */
    private static final List<String> BEKANNTE_WOERTER = List.of("int", "void", "if", "else", "while", "do", "for",
            "return", "break", "continue", "printf", "putchar", "puts", "main");

    /** Similar known word (case or 1-2 typos), otherwise null. */
    static String aehnlich(String wort, List<String> kandidaten) {
        String w = wort.toLowerCase(Locale.ROOT);
        String best = null;
        int bestAbstand = Integer.MAX_VALUE;
        for (String k : kandidaten) {
            if (k.equals(wort)) {
                return null;
            }
            int d = w.equals(k.toLowerCase(Locale.ROOT)) ? 0 : abstand(w, k.toLowerCase(Locale.ROOT));
            int erlaubt = k.length() <= 3 ? 1 : 2;
            if (d <= erlaubt && d < bestAbstand) {
                best = k;
                bestAbstand = d;
            }
        }
        return best;
    }

    /**
     * Edit distance with adjacent swaps (optimal string alignment, Wagner-Fischer DP).
     *
     * <p>Sources: [WF74], [Levenshtein66], [Damerau64]. See SOURCES.md.
     */
    private static int abstand(String a, String b) {
        int[][] d = new int[a.length() + 1][b.length() + 1];
        for (int i = 0; i <= a.length(); i++) {
            d[i][0] = i;
        }
        for (int j = 0; j <= b.length(); j++) {
            d[0][j] = j;
        }
        for (int i = 1; i <= a.length(); i++) {
            for (int j = 1; j <= b.length(); j++) {
                int kosten = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                d[i][j] = Math.min(Math.min(d[i - 1][j] + 1, d[i][j - 1] + 1), d[i - 1][j - 1] + kosten);
                if (i > 1 && j > 1 && a.charAt(i - 1) == b.charAt(j - 2) && a.charAt(i - 2) == b.charAt(j - 1)) {
                    d[i][j] = Math.min(d[i][j], d[i - 2][j - 2] + 1);
                }
            }
        }
        return d[a.length()][b.length()];
    }

    private void hinweis(Pos p, String text) {
        hinweise.add(Message.hinweis(p.zeile(), p.spalte(), text));
    }

    private CParser(List<Tok> toks, String[] zeilen) {
        this.toks = toks;
        this.zeilen = zeilen;
        namen.push(new HashMap<>());
    }

    public static Program parse(String quelltext) {
        String q = quelltext.replace("\r", "");
        List<Tok> toks = new ArrayList<>();
        SyntaxError zeichenfehler = null;
        try {
            lex(q, new HashMap<>(), toks);
        } catch (SyntaxError f) { // an error before this place is more important, so parse up to here
            zeichenfehler = f;
            toks.add(new Tok(T.EOF, "Dateiende", 0, f.zeile, f.spalte, f.spalte));
        }
        CParser p = new CParser(toks, q.split("\n", -1));
        try {
            Program programm = p.programm();
            if (zeichenfehler != null) {
                throw zeichenfehler;
            }
            return programm;
        } catch (SyntaxError f) {
            if (p.zuVieleWerte != null) {
                throw p.zuVieleWerte;
            }
            throw zeichenfehler != null && p.cur().typ() == T.EOF ? zeichenfehler : f;
        } catch (Throwable e) {
            if (!CInterpreter.stackVoll(e)) {
                throw e;
            }
            Tok t = p.cur();
            throw new SyntaxError(t.zeile(), t.spalte(), "Zu tief verschachtelt (sehr viele Klammern oder Blöcke ineinander)");
        }
    }

    private Tok cur() {
        return toks.get(k);
    }

    private Tok prev() {
        return toks.get(Math.max(0, k - 1));
    }

    private Tok peek(int d) {
        return toks.get(Math.min(toks.size() - 1, k + d));
    }

    private boolean is(String s) {
        Tok t = cur();
        return (t.typ() == T.OP || t.typ() == T.ID) && t.text().equals(s);
    }

    private boolean accept(String s) {
        if (is(s)) {
            k++;
            return true;
        }
        return false;
    }

    private Tok expect(String s, String wofuer) {
        if (is(s)) {
            return toks.get(k++);
        }
        SyntaxError h = pythonImAusdruck(s);
        if (h != null) {
            throw h;
        }
        if (s.equals(";") || s.equals(")") || s.equals("]")) {
            Tok p = prev();
            throw new SyntaxError(p.zeile(), p.endSpalte(), "'" + s + "' fehlt" + (wofuer.isEmpty() ? "" : " " + wofuer)
                    + (cur().typ() == T.EOF ? "" : " (danach steht '" + cur().text() + "')"));
        }
        throw fehler("'" + s + "' erwartet" + (wofuer.isEmpty() ? "" : " " + wofuer));
    }

    private SyntaxError fehler(String text) {
        Tok t = cur();
        return new SyntaxError(t.zeile(), t.spalte(), text + (t.typ() == T.EOF ? ", aber die Datei ist zu Ende"
                : ", gefunden '" + t.text() + "'"));
    }

    /** Error at the current position, without ", gefunden ..." (if the text already names the word). */
    private SyntaxError fehlerHier(String text) {
        return new SyntaxError(cur().zeile(), cur().spalte(), text);
    }

    /** Is the current token s, directly after the previous one (no space)? */
    private boolean direktDanach(String s) {
        Tok p = prev();
        return is(s) && cur().zeile() == p.zeile() && cur().spalte() == p.endSpalte();
    }

    /** "7 // 2" instead of "7 / 2": the comment swallows a number or variable and the ';'. */
    private static final Pattern GANZZAHLDIVISION = Pattern.compile("\\s*//=?\\s*[\\w()]+(\\[\\w+])?\\s*([-+*/%]\\s*[\\w()]+\\s*)*;\\s*");

    /** Error if the rest of the line after p looks like "// 2;", otherwise null. */
    private SyntaxError ganzzahldivision(Tok p) {
        String z = zeilen[p.zeile() - 1];
        return !GANZZAHLDIVISION.matcher(z.substring(Math.min(z.length(), p.endSpalte() - 1))).matches() ? null
                : new SyntaxError(p.zeile(), p.endSpalte(), "';' fehlt: '//' beginnt in C einen Kommentar, auch das ';' dahinter "
                + "gehört dazu - die ganzzahlige Division schreibt man mit /");
    }

    /** Python operators where C expects the token "erwartet": x and y, not x, x if c else y, 7 // 2, f"...". */
    private SyntaxError pythonImAusdruck(String erwartet) {
        Tok c = cur();
        Tok p = prev();
        if (c.zeile() != p.zeile()) {
            return erwartet.equals(";") ? ganzzahldivision(p) : null;
        }
        if (c.typ() == T.STR && p.typ() == T.ID && p.text().equals("f")) {
            return fehlerHier("f\"...\" gibt es in C nicht - " + JavaPythonHints.output());
        }
        if (erwartet.equals(";") && c.text().equals("if") && c.typ() == T.ID) {
            for (int i = k + 1; i < toks.size() && toks.get(i).zeile() == c.zeile() && !toks.get(i).text().equals(";"); i++) {
                if (toks.get(i).text().equals("else")) {
                    return fehlerHier("'a if x else b' gibt es in C nicht - man schreibt x ? a : b");
                }
            }
        }
        String t = c.typ() == T.ID || c.typ() == T.NUM ? JavaPythonHints.operator(p.text(), c.text()) : null;
        return t == null ? null : fehlerHier(t);
    }

    private Pos pos() {
        return new Pos(cur().zeile(), cur().spalte());
    }

    private String ident(String wofuer) {
        Tok t = cur();
        if (t.typ() != T.ID) {
            throw fehler("Name erwartet " + wofuer);
        }
        if (SCHLUESSELWOERTER.contains(t.text())) {
            throw fehler("Name erwartet" + (wofuer.isEmpty() ? "" : " " + wofuer) + " ('" + t.text() + "' ist ein Schlüsselwort)");
        }
        k++;
        return t.text();
    }

    private Program programm() {
        List<Func> funcs = new ArrayList<>();
        List<Stmt> oben = new ArrayList<>();
        while (cur().typ() != T.EOF) {
            if ((is("int") || is("void")) && peek(1).typ() == T.ID && peek(2).text().equals("(")) {
                Func f = funktion();
                if (f != null) {
                    if (funcs.stream().anyMatch(g -> g.name().equals(f.name()))) {
                        throw new SyntaxError(f.pos().zeile(), f.pos().spalte(), "Funktion '" + f.name() + "' ist doppelt definiert");
                    }
                    funcs.add(f);
                }
            } else {
                oben.add(stmt());
            }
        }
        aufrufVorDeklaration(funcs);
        return new Program(funcs, oben, List.copyOf(hinweise));
    }

    /** Hint for calls above the function (fine in Java, gcc: -Wimplicit-function-declaration). The program runs anyway. */
    private void aufrufVorDeklaration(List<Func> funcs) {
        for (Func f : funcs) {
            Pos aufruf = fruehereAufrufe.get(f.name());
            if (aufruf != null) {
                hinweis(aufruf, JavaPythonHints.callBeforeDeclaration(f.name(), f.pos().zeile(),
                        kopf(f.istVoid(), f.name(), f.params()) + (f.params().isEmpty() ? "void);" : ");")));
            }
        }
        hinweise.sort(Comparator.comparingInt(Message::zeile));
    }

    /** Function header without ')', e.g. "int f(int a[], int n". */
    private static String kopf(boolean istVoid, String name, List<Param> params) {
        return (istVoid ? "void " : "int ") + name + "("
                + String.join(", ", params.stream().map(q -> "int " + q.name() + (q.array() ? "[]" : "")).toList());
    }

    /** Function definition; null for a declaration only (prototype). */
    private Func funktion() {
        Pos p = pos();
        boolean istVoid = cur().text().equals("void");
        k++;
        String name = ident("für die Funktion");
        expect("(", "");
        List<Param> params = new ArrayList<>();
        if (name.equals("main") && !is(")") && !(is("void") && peek(1).text().equals(")"))) {
            // int main(int argc, char *argv[]) etc.: parameters are not used anyway
            Pos pp = pos();
            for (int tiefe = 0; tiefe > 0 || !is(")"); k++) {
                if (cur().typ() == T.EOF) {
                    throw new SyntaxError(pp.zeile(), pp.spalte(), "')' fehlt nach den Parametern von main");
                }
                tiefe += is("(") ? 1 : is(")") ? -1 : 0;
            }
            hinweis(pp, "Parameter von main werden ignoriert");
        } else if (!(is("void") && peek(1).text().equals(")")) && !is(")")) {
            do {
                typ("für den Parameter");
                if (is("[")) {
                    throw javaArray(true);
                }
                boolean arr = accept("*"); // int *a as parameter: like int a[]
                String pn = ident("für den Parameter");
                if (accept("[")) {
                    if (!is("]")) {
                        expr(); // int a[10]: size is ignored for parameters (as in C)
                    }
                    expect("]", "beim Array-Parameter");
                    keineZweiteDimension();
                    arr = true;
                }
                params.add(new Param(pn, arr));
            } while (accept(","));
        } else {
            accept("void");
        }
        expect(")", "nach den Parametern");
        bekannteFunktionen.add(name);
        if (accept(";")) {
            return null;
        }
        if (!is("{")) {
            throw fehler("'{' für den Funktionsrumpf erwartet");
        }
        String alteFunktion = funktion;
        boolean altVoid = funktionVoid;
        int alteSchleifen = schleifen;
        funktion = name;
        funktionVoid = istVoid;
        schleifen = 0;
        laengenRat = JavaPythonHints.lengthParameter(kopf(istVoid, name, params),
                params.stream().filter(q -> !q.array()).map(Param::name).toList());
        namen.push(new HashMap<>());
        params.forEach(q -> namen.peek().put(q.name(), q.array() ? JavaPythonHints.ARRAY_PARAMETER : JavaPythonHints.INT));
        Block rumpf = block();
        namen.pop();
        funktion = alteFunktion;
        funktionVoid = altVoid;
        schleifen = alteSchleifen;
        return new Func(name, istVoid, params, rumpf, p);
    }

    private void typ(String wofuer) {
        if (accept("int")) {
            return;
        }
        if (cur().typ() == T.ID) {
            String t = JavaPythonHints.type(cur().text());
            if (t != null && !peek(1).text().equals(",") && !peek(1).text().equals(")")) {
                throw fehlerHier(t);
            }
            throw fehlerHier("Vor dem Parameter '" + cur().text() + "' fehlt der Typ - in C steht er vor jedem Parameter: int " + cur().text());
        }
        throw fehler("Typ int erwartet " + wofuer);
    }

    private Block block() {
        Pos p = pos();
        expect("{", "");
        List<Stmt> l = new ArrayList<>();
        namen.push(new HashMap<>());
        while (!is("}")) {
            if (cur().typ() == T.EOF) {
                throw new SyntaxError(p.zeile(), p.spalte(), "Dieser Block '{' wird nicht mit '}' geschlossen");
            }
            l.add(stmt());
        }
        namen.pop();
        k++;
        return new Block(l, p);
    }

    private Stmt stmt() {
        Pos p = pos();
        Tok t = cur();
        if (t.typ() == T.ID) {
            javaOderPython(t);
            switch (t.text()) {
                case "switch", "case", "default" -> throw fehlerHier("'" + t.text() + "': switch/case wird nicht unterstützt - bitte if / else if verwenden");
                case "goto" -> throw fehlerHier("goto wird nicht unterstützt - bitte eine Schleife verwenden");
                case "void" -> {
                    if (peek(1).typ() == T.ID && peek(2).text().equals("(")) {
                        throw verschachtelteFunktion(peek(1));
                    }
                    throw fehlerHier("void gibt es nur als Rückgabetyp einer Funktion");
                }
                default -> {
                }
            }
            if (peek(1).typ() == T.OP && peek(1).text().equals(":")) {
                throw fehlerHier("Sprungmarken ('" + t.text() + ":') und goto werden nicht unterstützt");
            }
            if (!SCHLUESSELWOERTER.contains(t.text()) && (peek(1).typ() == T.ID || peek(1).typ() == T.NUM)) {
                // "Int x = 5;", "retrun x;", "x y = 3;"
                String v = aehnlich(t.text(), BEKANNTE_WOERTER);
                throw new SyntaxError(t.zeile(), t.spalte(), "Unbekanntes Wort '" + t.text() + "' vor '" + peek(1).text() + "'"
                        + (v == null ? " - Tippfehler? (Typen: nur int)" : " - meinten Sie '" + v + "'?"
                        + (v.equalsIgnoreCase(t.text()) ? " (C unterscheidet Groß- und Kleinschreibung)" : "")));
            }
        }
        if (is("{")) {
            return block();
        }
        if (is("int")) {
            Decl d = decl();
            expect(";", "nach der Deklaration");
            return d;
        }
        if (accept(";")) {
            return new Empty(p);
        }
        if (accept("if")) {
            klammerNach("if");
            Expr c = bedingung();
            expect(")", "nach der Bedingung");
            leererRumpf("if (...) - die if-Anweisung endet hier, der Block danach wird immer ausgeführt");
            Stmt dann = rumpf("if (...)", t);
            Stmt sonst = null;
            Tok e = cur();
            if (accept("else")) {
                sonst = rumpf("else", e);
            }
            return new If(c, dann, sonst, p);
        }
        if (accept("while")) {
            klammerNach("while");
            Expr c = bedingung();
            expect(")", "nach der Bedingung");
            leererRumpf("while (...) - die Schleife hat keinen Rumpf (Endlosschleife?), der Block danach gehört nicht dazu");
            return new While(c, schleifenRumpf("while (...)", t), p);
        }
        if (accept("do")) {
            Stmt r = schleifenRumpf("do", t);
            if (!is("while")) {
                throw fehler("'while' nach dem do-Rumpf erwartet");
            }
            k++;
            expect("(", "nach while");
            Expr c = bedingung();
            expect(")", "nach der Bedingung");
            expect(";", "nach do-while");
            return new DoWhile(r, c, p);
        }
        if (accept("for")) {
            forEach();
            expect("(", "nach for");
            int start = k;
            try {
                namen.push(new HashMap<>());
                Stmt f = forRest(p, t);
                namen.pop();
                return f;
            } catch (SyntaxError f) {
                if (kommaImForKopf(start) && !f.getMessage().contains("'for'")) {
                    throw new SyntaxError(f.zeile, f.spalte, f.getMessage()
                            + " - im for-Kopf trennt man die drei Teile mit ';', nicht mit ','");
                }
                throw f;
            }
        }
        if (accept("return")) {
            Expr e = is(";") ? null : expr();
            expect(";", "nach return");
            if (funktion != null && !funktion.equals("main")) {
                if (funktionVoid && e != null) {
                    throw new SyntaxError(p.zeile(), p.spalte(), "void-Funktion '" + funktion
                            + "' kann keinen Wert zurückgeben (nur return;) - oder soll sie int sein?");
                }
                if (!funktionVoid && e == null) {
                    throw new SyntaxError(p.zeile(), p.spalte(), "Funktion '" + funktion
                            + "' ist int und muss einen Wert zurückgeben: return <Ausdruck>;");
                }
            }
            return new Return(e, p);
        }
        if (accept("break")) {
            if (schleifen == 0) {
                throw new SyntaxError(p.zeile(), p.spalte(), "break steht in keiner Schleife (break beendet nur "
                        + "while/do/for, nicht if)");
            }
            expect(";", "nach break");
            return new Break(p);
        }
        if (accept("continue")) {
            if (schleifen == 0) {
                throw new SyntaxError(p.zeile(), p.spalte(), "continue steht in keiner Schleife (nur in while/do/for)");
            }
            expect(";", "nach continue");
            return new Continue(p);
        }
        if (is("else")) {
            throw fehler("'else' ohne passendes if (fehlt eine Klammer oder steht ein ';' hinter der if-Bedingung?)");
        }
        if (is("}")) {
            throw fehler("'}' ohne passende '{'");
        }
        Expr e = expr();
        if (is(",") && (e instanceof Var || e instanceof Index)) {
            throw fehlerHier("Mehrere Zuweisungen auf einmal (a, b = b, a) gibt es in C nicht - einzeln schreiben, "
                    + "zum Tauschen mit einer Hilfsvariablen: int h = a; a = b; b = h;");
        }
        if (is("{") && e instanceof Call c) {
            throw ohneRueckgabetyp(c.name(), p);
        }
        expect(";", "am Ende der Anweisung");
        return new ExprStmt(e, p);
    }

    /** After "for (": init; condition; step) body. */
    private Stmt forRest(Pos p, Tok wort) {
        Stmt init;
        if (is(";")) {
            init = new Empty(pos());
        } else if (is("int")) {
            init = decl();
        } else {
            Pos ip = pos();
            init = new ExprStmt(expr(), ip);
        }
        expect(";", "nach der Initialisierung der for-Schleife");
        Expr c = is(";") ? null : bedingung();
        expect(";", "nach der Bedingung der for-Schleife");
        Expr s = is(")") ? null : expr();
        expect(")", "am Ende des for-Kopfes");
        leererRumpf("for (...) - die Schleife hat keinen Rumpf, der Block danach gehört nicht dazu");
        return new For(init, c, s, schleifenRumpf("for (...)", wort), p);
    }

    /** Throws if a statement starts like in Java or Python; t = current word. */
    private void javaOderPython(Tok t) {
        Tok n = peek(1);
        SyntaxError division = n.zeile() > t.zeile() && n.typ() == T.ID && !SCHLUESSELWOERTER.contains(t.text())
                ? ganzzahldivision(t) : null; // x //= 2;
        if (division != null) {
            throw division;
        }
        if (n.typ() == T.ID || n.text().equals("*") && n.typ() == T.OP || n.text().equals("[") && peek(2).text().equals("]")) {
            String text = JavaPythonHints.type(t.text());
            if (text != null) {
                throw fehlerHier(text);
            }
        }
        if (n.typ() != T.OP || n.text().equals("{") || n.text().equals(":")) {
            String text = JavaPythonHints.statement(t.text());
            if (text != null) {
                throw fehlerHier(text);
            }
        }
        if (n.text().equals("<") && JavaPythonHints.isCollection(t.text())) {
            throw fehlerHier("'" + t.text() + "<...>' gibt es in C nicht - nur Arrays mit fester Größe, z. B. int a[10];");
        }
        if ((n.typ() != T.OP || n.text().equals("(") || n.text().equals("!"))
                && Set.of("elif", "elseif", "elsif").contains(t.text())) {
            throw fehlerHier("'" + t.text() + "' gibt es in C nicht - man schreibt else if (...)");
        }
        if (SCHLUESSELWOERTER.contains(t.text()) || !n.text().equals("(") || t.text().length() < 2) {
            return;
        }
        // "whlie (x > 3) {": a call cannot be followed by '{'
        String v = aehnlich(t.text(), List.of("if", "while", "for"));
        int zu = klammerZu(k + 1);
        if (v != null && zu > 0 && toks.get(zu + 1).text().equals("{") && !toks.get(k + 2).text().equals("int")) {
            throw fehlerHier("Unbekanntes Wort '" + t.text() + "' - meinten Sie '" + v + "'?"
                    + (v.equalsIgnoreCase(t.text()) ? " (C unterscheidet Groß- und Kleinschreibung)" : ""));
        }
    }

    /** Index of the ')' for the '(' at index auf, -1 if there is none. */
    private int klammerZu(int auf) {
        int tiefe = 0;
        for (int i = auf; i < toks.size(); i++) {
            Tok t = toks.get(i);
            if (t.typ() == T.OP && t.text().equals("(")) {
                tiefe++;
            } else if (t.typ() == T.OP && t.text().equals(")") && --tiefe == 0) {
                return i;
            }
        }
        return -1;
    }

    /** The '(' after if/while. */
    private void klammerNach(String wort) {
        if (!is("(") && cur().typ() != T.EOF) {
            throw fehlerHier("'(' erwartet nach " + wort + " - in C steht die Bedingung in runden Klammern: " + wort + " (x > 3) { ... }");
        }
        expect("(", "nach " + wort);
    }

    /** "for (int x : a)", "for x in a:", "for i in range(5):"; the current token is the one after "for". */
    private void forEach() {
        int i = k + (is("(") ? 1 : 0);
        while (toks.get(i).typ() == T.ID && toks.get(i + 1).typ() == T.ID && !toks.get(i + 1).text().equals("in")) {
            i++; // type, e.g. final int
        }
        Tok name = toks.get(i);
        Tok menge = toks.get(Math.min(toks.size() - 1, i + 2));
        if (name.typ() != T.ID || !toks.get(i + 1).text().equals("in") && !toks.get(i + 1).text().equals(":")
                || menge.text().equals("=")) { // "int in = 0" is a normal variable
            return;
        }
        Tok grenze = toks.get(Math.min(toks.size() - 1, i + 4));
        boolean einfach = grenze.typ() != T.OP && toks.get(Math.min(toks.size() - 1, i + 5)).text().equals(")");
        throw fehlerHier(JavaPythonHints.forEach(name.text(), menge.typ() == T.ID ? menge.text() : "",
                einfach ? grenze.text() : null));
    }

    /** "f(int x) {" or "main() {" without a type. */
    private static SyntaxError ohneRueckgabetyp(String name, Pos p) {
        return new SyntaxError(p.zeile(), p.spalte(), "Vor der Funktion '" + name + "' fehlt der Rückgabetyp: "
                + (name.equals("main") ? "int main() { ... }" : "int " + name + "(...) { ... } oder void " + name + "(...) { ... }"));
    }

    /** Is there a ',' instead of one of the two ';' in the for header? "int i = 0, n = 5; i < n; i++" is fine. */
    private boolean kommaImForKopf(int kopf) {
        int tiefe = 0;
        int semikolons = 0;
        boolean komma = false;
        for (int i = kopf; i < toks.size(); i++) {
            Tok t = toks.get(i);
            if (t.typ() != T.OP) {
                continue;
            }
            if (t.text().equals("(")) {
                tiefe++;
            } else if (t.text().equals(")") && tiefe-- == 0) {
                return komma && semikolons < 2;
            } else if (tiefe == 0 && t.text().equals(",")) {
                komma = true;
            } else if (tiefe == 0 && t.text().equals(";")) {
                semikolons++;
            }
        }
        return false;
    }

    /** Loop body: break/continue allowed inside. */
    private Stmt schleifenRumpf(String nach, Tok wort) {
        schleifen++;
        Stmt s = rumpf(nach, wort);
        schleifen--;
        return s;
    }

    /**
     * Body of if/else/while/for/do (nach = text, wort = token of the keyword): no ':' as in Python, and a hint if
     * the next line is indented like the body although it does not belong to it (gcc -Wmisleading-indentation).
     */
    private Stmt rumpf(String nach, Tok wort) {
        if (is(":")) {
            throw fehlerHier("Nach " + nach + " steht in C kein ':' - was dazugehört, steht in geschweiften Klammern: { ... }");
        }
        Tok erstes = cur();
        Stmt s = stmt();
        Tok n = cur();
        if (!(s instanceof Block) && !(s instanceof Empty) && n.typ() != T.EOF && !is("else") && !is("}") && !nach.equals("do")
                && erstes.zeile() > wort.zeile() && n.zeile() > prev().zeile()
                && n.spalte() == erstes.spalte() && erstes.spalte() > einzug(wort.zeile())
                && einzug(erstes.zeile()) == erstes.spalte()) {
            hinweis(new Pos(n.zeile(), n.spalte()), "Diese Zeile gehört nicht mehr zu " + nach + " in Zeile " + wort.zeile()
                    + " - die Einrückung zählt in C nicht, mehrere Anweisungen brauchen { }");
        }
        return s;
    }

    /** Column of the first character in a line that is not a space. */
    private int einzug(int zeile) {
        String z = zeilen[zeile - 1];
        int i = 0;
        while (i < z.length() && Character.isWhitespace(z.charAt(i))) {
            i++;
        }
        return i + 1;
    }

    /** Condition of if/while/for; hint for "=" instead of "==". */
    private Expr bedingung() {
        Expr c = expr();
        if (c instanceof Assign a && a.op().equals("=")) {
            hinweis(a.pos(), "Zuweisung '=' in der Bedingung - ein Vergleich wird mit '==' geschrieben");
        }
        return c;
    }

    /** Hint if ';' follows directly after if(...)/while(...)/for(...). */
    private void leererRumpf(String text) {
        if (is(";")) {
            hinweis(pos(), "';' direkt nach " + text);
        }
    }

    private SyntaxError verschachtelteFunktion(Tok name) {
        return new SyntaxError(name.zeile(), name.spalte(), funktion != null
                ? "Funktion '" + name.text() + "' steht innerhalb der Funktion '" + funktion
                + "' - fehlt davor eine schließende '}'?"
                : "Funktionen können nur außerhalb von Blöcken { } definiert werden");
    }

    private Decl decl() {
        Pos p = pos();
        expect("int", "");
        List<DeclItem> items = new ArrayList<>();
        do {
            Pos ip = pos();
            if (is("[")) {
                throw javaArray(false);
            }
            if (is("*")) {
                throw fehlerHier("Zeiger werden nicht unterstützt (nur int-Variablen und int-Arrays)");
            }
            Tok nameTok = cur();
            String name = ident("für die Variable");
            if (is("(")) {
                throw verschachtelteFunktion(nameTok);
            }
            Expr groesse = null;
            Expr init = null;
            List<Expr> arrInit = null;
            if (accept("[")) {
                groesse = is("]") ? null : expr();
                expect("]", "bei der Array-Größe");
                keineZweiteDimension();
                if (groesse == null && !is("=")) {
                    throw fehler("Array ohne Größe braucht eine Initialisierung {...}");
                }
                if (groesse == null) {
                    groesse = new Num(-1, ip); // size from the initializer
                }
            }
            if (accept("=")) {
                if (groesse != null) {
                    if (is("new") || is("[")) {
                        String n = groesse instanceof Num z ? z.wert() == -1 ? neueGroesse(k) : String.valueOf(z.wert()) : null;
                        throw fehlerHier(is("[") ? LISTE + "int " + name + "[] = {1, 2, 3};"
                                : JavaPythonHints.newArray("int " + name + "[" + (n == null ? "10" : n) + "]"));
                    }
                    expect("{", "für die Array-Initialisierung");
                    arrInit = new ArrayList<>();
                    if (!is("}")) {
                        do {
                            if (is("}")) {
                                break;
                            }
                            arrInit.add(assign());
                        } while (accept(","));
                    }
                    expect("}", "am Ende der Array-Initialisierung");
                    if (zuVieleWerte == null && CChecker.tooManyValues(groesse, arrInit)) {
                        zuVieleWerte = new SyntaxError(ip.zeile(), ip.spalte(), CChecker.tooManyValues(name, ((Num) groesse).wert()));
                    }
                } else {
                    init = assign();
                }
            }
            items.add(new DeclItem(name, groesse, init, arrInit, ip));
            namen.peek().put(name, groesse == null ? JavaPythonHints.INT : !(groesse instanceof Num n) ? JavaPythonHints.ARRAY
                    : n.wert() == -1 ? arrInit.size() : Math.max(n.wert(), 0));
        } while (accept(","));
        return new Decl(items, p);
    }

    private static final String LISTE = "Werte in eckigen Klammern gibt es in C nicht - ein Array mit Werten schreibt man so: ";

    private void keineZweiteDimension() {
        if (is("[")) {
            throw fehlerHier("Mehrdimensionale Arrays werden nicht unterstützt");
        }
    }

    /** "int[] a" (Java); the current token is the '['. */
    private SyntaxError javaArray(boolean parameter) {
        int i = k;
        while (toks.get(i).text().equals("[") || toks.get(i).text().equals("]") || toks.get(i).typ() == T.NUM) {
            i++;
        }
        Tok name = toks.get(i);
        if (name.typ() != T.ID) {
            return fehlerHier("In C stehen die eckigen Klammern hinter dem Namen: int a[10];");
        }
        if (toks.get(i + 1).text().equals("(")) {
            return fehlerHier(JavaPythonHints.arrayReturn());
        }
        boolean werte = toks.get(i + 1).text().equals("=") && !toks.get(i + 2).text().equals("new");
        return fehlerHier(JavaPythonHints.javaArray(name.text(), parameter ? null : werte ? "" : neueGroesse(i + 2), parameter));
    }

    /** n of "new int[n]" at token i, null if it is something else. */
    private String neueGroesse(int i) {
        return i + 4 < toks.size() && toks.get(i).text().equals("new") && toks.get(i + 2).text().equals("[")
                && toks.get(i + 3).typ() != T.OP && toks.get(i + 4).text().equals("]") ? toks.get(i + 3).text() : null;
    }

    // expressions by C precedence

    private Expr expr() {
        return assign();
    }

    private static final Set<String> ZUWEISUNG = Set.of("=", "+=", "-=", "*=", "/=", "%=", "<<=", ">>=", "&=", "|=", "^=");

    private Expr assign() {
        Expr l = ternary();
        if (cur().typ() == T.OP && ZUWEISUNG.contains(cur().text())) {
            Tok op = toks.get(k++);
            if (op.text().equals("=") && (direktDanach(">") || direktDanach("<"))) {
                throw new SyntaxError(op.zeile(), op.spalte(), "'=" + cur().text() + "' gibt es in C nicht - man schreibt " + cur().text() + "=");
            }
            if (!(l instanceof Var) && !(l instanceof Index)) {
                throw new SyntaxError(op.zeile(), op.spalte(), "Links von '" + op.text() + "' muss eine Variable stehen"
                        + (op.text().equals("=") ? " (Vergleich wird mit == geschrieben)" : ""));
            }
            return new Assign(l, op.text(), assign(), new Pos(op.zeile(), op.spalte()));
        }
        return l;
    }

    private Expr ternary() {
        Expr c = binary(0);
        if (is("?")) {
            Pos p = pos();
            k++;
            Expr a = assign();
            expect(":", "im Ausdruck ? :");
            Expr b = ternary();
            return new Ternary(c, a, b, p);
        }
        return c;
    }

    private static final String[][] STUFEN = {{"||"}, {"&&"}, {"|"}, {"^"}, {"&"}, {"==", "!="},
            {"<", "<=", ">", ">="}, {"<<", ">>"}, {"+", "-"}, {"*", "/", "%"}};

    private static final Set<String> VERGLEICH = Set.of("<", "<=", ">", ">=", "==", "!=");

    private Expr binary(int stufe) {
        if (stufe == STUFEN.length) {
            return unary();
        }
        Expr l = binary(stufe + 1);
        while (true) {
            String op = null;
            for (String o : STUFEN[stufe]) {
                if (cur().typ() == T.OP && cur().text().equals(o)) {
                    op = o;
                }
            }
            if (op == null) {
                return l;
            }
            Tok t = toks.get(k++);
            keinCOperator(t, l);
            if (VERGLEICH.contains(op) && l instanceof Binary b && VERGLEICH.contains(b.op())) {
                hinweis(new Pos(t.zeile(), t.spalte()), "'a " + b.op() + " b " + op + " c' vergleicht nicht wie in der "
                        + "Mathematik (a " + b.op() + " b ergibt 0 oder 1) - gemeint ist wohl (a " + b.op() + " b && b " + op + " c)");
            }
            l = new Binary(op, l, binary(stufe + 1), new Pos(t.zeile(), t.spalte()));
        }
    }

    /**
     * Error for operators of Java, Python or JavaScript (>>>, **, ===, &lt;&gt;), hint for 2 ^ 3 (gcc
     * -Wxor-used-as-pow). t = C operator that was read, the current token follows it.
     */
    private void keinCOperator(Tok t, Expr links) {
        String text = switch (t.text()) {
            case ">>" -> direktDanach(">") || direktDanach(">=")
                    ? "'>>>' gibt es nur in Java - in C gibt es nur >>, das bei int mit dem Vorzeichenbit auffüllt (wie srai)" : null;
            case "*" -> direktDanach("*") ? "'**' gibt es in C nicht - Potenzen mit einer Schleife berechnen, "
                    + "Zweierpotenzen mit 1 << n" : null;
            case "==", "!=" -> direktDanach("=") ? "'" + t.text() + "=' gibt es in C nicht - man schreibt " + t.text() : null;
            case "<" -> direktDanach(">") ? "'<>' gibt es in C nicht - ungleich schreibt man !=" : null;
            default -> null;
        };
        if (text != null) {
            throw new SyntaxError(t.zeile(), t.spalte(), text);
        }
        if (t.text().equals("^") && links instanceof Num && cur().typ() == T.NUM
                && Set.of("2", "10").contains(toks.get(k - 2).text())) {
            hinweis(new Pos(t.zeile(), t.spalte()), "'^' ist in C bitweises XOR, keine Potenz"
                    + (toks.get(k - 2).text().equals("2") ? " - 2 hoch n schreibt man 1 << n" : ""));
        }
    }

    private Expr unary() {
        Pos p = pos();
        if (accept("-")) {
            return new Unary("-", unary(), p);
        }
        if (accept("+")) {
            return unary();
        }
        if (accept("!")) {
            return new Unary("!", unary(), p);
        }
        if (accept("~")) {
            return new Unary("~", unary(), p);
        }
        if (is("++") || is("--")) {
            boolean plus = cur().text().equals("++");
            k++;
            Expr z = unary();
            if (!(z instanceof Var) && !(z instanceof Index)) {
                throw new SyntaxError(p.zeile(), p.spalte(), (plus ? "++" : "--") + " braucht eine Variable");
            }
            return new IncDec(z, true, plus, p);
        }
        if (is("&") || is("*")) {
            throw fehler("Zeiger werden nicht unterstützt");
        }
        return postfix();
    }

    private Expr postfix() {
        Expr e = primary();
        while (is("++") || is("--")) {
            Pos p = pos();
            boolean plus = cur().text().equals("++");
            k++;
            if (!(e instanceof Var) && !(e instanceof Index)) {
                throw new SyntaxError(p.zeile(), p.spalte(), (plus ? "++" : "--") + " braucht eine Variable");
            }
            e = new IncDec(e, false, plus, p);
        }
        if (is(".") && peek(1).typ() == T.ID) {
            throw fehlerHier(punkt(e));
        }
        return e;
    }

    /** Array length or another constant of {@link JavaPythonHints} for a name. */
    private int art(String name) {
        for (Map<String, Integer> block : namen) {
            Integer art = block.get(name);
            if (art != null) {
                return art;
            }
        }
        return JavaPythonHints.UNKNOWN;
    }

    /** Explanation for "e.name" (current token: the '.'). */
    private String punkt(Expr e) {
        String name = e instanceof Var v ? v.name() : e instanceof Index i ? i.name() + "[...]"
                : e instanceof Call c ? c.name() + "(...)" : e instanceof Str ? "\"...\"" : "(...)";
        int art = e instanceof Var ? art(name) : e instanceof Str ? JavaPythonHints.STRING : JavaPythonHints.INT;
        return JavaPythonHints.member(name, art, peek(1).text(), peek(2).text().equals("("), laengenRat);
    }

    private Expr primary() {
        Tok t = cur();
        Pos p = new Pos(t.zeile(), t.spalte());
        int auf = k + 1; // the '(' of a call
        if (t.typ() == T.NUM) {
            k++;
            return new Num(t.wert(), p);
        }
        if (t.typ() == T.STR) {
            k++;
            return new Str(t.text(), p);
        }
        if (accept("(")) {
            // (byte) x is a cast, (byte) * 2 may be a variable named byte
            if (is("int") || cur().typ() == T.ID && (JavaPythonHints.isCType(cur().text())
                    || JavaPythonHints.type(cur().text()) != null && peek(1).text().equals(")")
                    && (peek(2).typ() == T.ID || peek(2).typ() == T.NUM || peek(2).text().equals("(")))) {
                throw fehler("Typumwandlungen (Casts) werden nicht unterstützt");
            }
            Expr e = expr();
            expect(")", "");
            return e;
        }
        if (t.typ() == T.ID && t.text().equals("sizeof")) {
            throw fehlerHier("sizeof wird nicht unterstützt - Größe bzw. Länge des Arrays direkt als Zahl angeben");
        }
        if (t.typ() == T.ID && t.text().equals("scanf")) {
            throw fehlerHier("scanf (Eingabe) gibt es im Probelauf nicht - Werte direkt zuweisen, z. B. int x = 5;");
        }
        if (t.typ() == T.ID) {
            if (t.text().equals("new") && peek(1).typ() == T.ID) {
                throw fehlerHier("'new' gibt es in C nicht - keine Objekte, und Arrays legt schon die Deklaration an: int a[10];");
            }
            if (t.text().equals("lambda") && peek(1).typ() == T.ID) {
                throw fehlerHier("'lambda' gibt es in C nicht - eine normale Funktion schreiben: int f(int x) { return x + 1; }");
            }
            if (is("int") && peek(1).text().equals("(")) {
                throw fehlerHier("int(...) gibt es in C nicht - hier sind alle Werte schon ganze Zahlen vom Typ int");
            }
            String name = ident("");
            if (accept("(")) {
                List<Expr> args = new ArrayList<>();
                if (!is(")")) {
                    do {
                        if (is("int") && (peek(1).typ() == T.ID || peek(1).typ() == T.NUM)) {
                            int zu = klammerZu(auf);
                            if (zu > 0 && toks.get(zu + 1).text().equals("{")) {
                                throw ohneRueckgabetyp(name, p);
                            }
                            throw fehlerHier("Beim Aufruf steht vor den Argumenten kein Typ - nur der Wert: " + name + "(" + peek(1).text() + ")");
                        }
                        args.add(assign());
                    } while (accept(","));
                }
                expect(")", "nach den Argumenten von " + name);
                if (!bekannteFunktionen.contains(name)) {
                    fruehereAufrufe.putIfAbsent(name, p);
                }
                return new Call(name, args, p);
            }
            if (accept("[")) {
                if (is("]")) {
                    throw fehlerHier("Zwischen [ ] fehlt der Index, z. B. " + name + "[0]");
                }
                Expr i = is(":") ? null : expr();
                if (is(":")) {
                    throw fehlerHier("Teilbereiche wie " + name + "[0:2] gibt es in C nicht - die Elemente einzeln in einer Schleife kopieren");
                }
                expect("]", "nach dem Index");
                if (is("[")) {
                    throw fehler("Mehrdimensionale Arrays werden nicht unterstützt");
                }
                return new Index(name, i, p);
            }
            return new Var(name, p);
        }
        if (is("[")) {
            throw fehlerHier(LISTE + "int a[] = {1, 2, 3};");
        }
        if (is("{")) {
            throw fehlerHier("Werte in { } gehen in C nur direkt bei der Deklaration eines Arrays: int a[] = {1, 2, 3}; "
                    + "- später jedes Element einzeln setzen: a[0] = 1;");
        }
        throw fehler("Ausdruck erwartet");
    }
}
