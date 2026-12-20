package de.ro.testat.probelauf;

import de.ro.testat.probelauf.CParser.Assign;
import de.ro.testat.probelauf.CParser.Binary;
import de.ro.testat.probelauf.CParser.Block;
import de.ro.testat.probelauf.CParser.Break;
import de.ro.testat.probelauf.CParser.Call;
import de.ro.testat.probelauf.CParser.Continue;
import de.ro.testat.probelauf.CParser.Decl;
import de.ro.testat.probelauf.CParser.DeclItem;
import de.ro.testat.probelauf.CParser.DoWhile;
import de.ro.testat.probelauf.CParser.Empty;
import de.ro.testat.probelauf.CParser.Expr;
import de.ro.testat.probelauf.CParser.ExprStmt;
import de.ro.testat.probelauf.CParser.For;
import de.ro.testat.probelauf.CParser.Func;
import de.ro.testat.probelauf.CParser.If;
import de.ro.testat.probelauf.CParser.IncDec;
import de.ro.testat.probelauf.CParser.Index;
import de.ro.testat.probelauf.CParser.Num;
import de.ro.testat.probelauf.CParser.Pos;
import de.ro.testat.probelauf.CParser.Programm;
import de.ro.testat.probelauf.CParser.Return;
import de.ro.testat.probelauf.CParser.Stmt;
import de.ro.testat.probelauf.CParser.Str;
import de.ro.testat.probelauf.CParser.Ternary;
import de.ro.testat.probelauf.CParser.Unary;
import de.ro.testat.probelauf.CParser.Var;
import de.ro.testat.probelauf.CParser.While;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Runs a {@link CParser.Programm} (32-bit int as on RISC-V) and reports runtime errors with line/column.
 *
 * <p>Sources: [Nystrom21, ch. 7-10], [ISO-C, sec. 6.5.5, 7.21.6.1], [RV-M] (INT_MIN / -1). See QUELLEN.md.
 */
public final class CInterpreter {

    /** Result: variables at the end (top level or main), output, return value of main. */
    public record Ergebnis(Map<String, String> variablen, String ausgabe, Integer rueckgabe, int schritte,
                           String endeGrund, boolean abgebrochen, List<Meldung> meldungen) {
    }

    /** Storage of a variable; arr != null for arrays (null elements = no value yet). */
    static final class Slot {
        Integer wert;
        Integer[] arr;

        /** index = -1: the variable itself, otherwise an array element. */
        void schreiben(int index, int v) {
            if (index < 0) {
                wert = v;
            } else {
                arr[index] = v;
            }
        }
    }

    static final class Laufzeitfehler extends RuntimeException {
        final Pos pos;

        Laufzeitfehler(Pos pos, String text) {
            super(text);
            this.pos = pos;
        }
    }

    private static final class ReturnSignal extends RuntimeException {
        final Integer wert;

        ReturnSignal(Integer wert) {
            super(null, null, false, false);
            this.wert = wert;
        }
    }

    private static final class BreakSignal extends RuntimeException {
        BreakSignal() {
            super(null, null, false, false);
        }
    }

    private static final class ContinueSignal extends RuntimeException {
        ContinueSignal() {
            super(null, null, false, false);
        }
    }

    /** Call frame: blocks from inner to outer; the outermost takes undeclared variables. */
    private static final class Rahmen {
        final Deque<Map<String, Slot>> bloecke = new ArrayDeque<>();
        final String funktion;

        Rahmen(String funktion) {
            this.funktion = funktion;
            bloecke.push(new LinkedHashMap<>());
        }
    }

    private final Map<String, Func> funktionen = new HashMap<>();
    private final Map<String, Slot> global = new LinkedHashMap<>();
    private final Deque<Rahmen> stapel = new ArrayDeque<>();
    private final StringBuilder ausgabe = new StringBuilder();
    private final List<Meldung> meldungen = new ArrayList<>();
    private final Set<String> automatisch = new LinkedHashSet<>();
    /** Hints already given (line + text), so a loop gives only one. */
    private final Set<String> hinweise = new HashSet<>();
    private final int maxSchritte;
    private final int maxTiefe;
    private int schritte;
    /** Elements of all arrays created so far (see {@link #MAX_ARRAY_ELEMENTE}). */
    private int arrayElemente;
    /** Number of all calls (to tell "infinite loop" from "very many calls" at the step limit). */
    private long aufrufe;
    /** Maximum call depth reached (recursion if &gt; 2). */
    private int tiefsterStapel;
    /** Last statement and last call started, for the message when the stack is full. */
    private Pos letzteAnweisung = new Pos(0, 0);
    private Pos letzterAufruf = letzteAnweisung;

    /** Default recursion limit (command line, thread with large stack). */
    public static final int MAX_TIEFE = 2000;

    /**
     * Limit for the elements of all arrays created in one run, also those no longer in use: bounds both
     * memory and time (a large array in an endless loop).
     */
    static final int MAX_ARRAY_ELEMENTE = 50_000_000;

    private CInterpreter(int maxSchritte, int maxTiefe) {
        this.maxSchritte = maxSchritte;
        this.maxTiefe = maxTiefe;
    }

    /** Where a run is executed, e.g. directly or in a thread with a large stack. */
    public interface Ausfuehrung {
        Ergebnis ausfuehren(java.util.function.Supplier<Ergebnis> lauf);
    }

    /**
     * Default: directly in the calling thread (enough for the generator and works in TeaVM). The command line
     * switches to a large-stack thread with {@link GrosserStack#aktivieren()} for deep recursion.
     */
    private static volatile Ausfuehrung ausfuehrung = java.util.function.Supplier::get;

    public static void setAusfuehrung(Ausfuehrung a) {
        ausfuehrung = java.util.Objects.requireNonNull(a);
    }

    public static Ergebnis run(Programm p, int maxSchritte) {
        return run(p, maxSchritte, MAX_TIEFE);
    }

    /** Like {@link #run(Programm, int)} with an own recursion limit (smaller on the website, JS stack). */
    public static Ergebnis run(Programm p, int maxSchritte, int maxTiefe) {
        return ausfuehrung.ausfuehren(() -> new CInterpreter(maxSchritte, maxTiefe).lauf(p));
    }

    private Ergebnis lauf(Programm p) {
        p.funktionen().forEach(f -> funktionen.put(f.name(), f));
        Func main = funktionen.get("main");
        boolean nurDeklarationen = p.oben().stream().allMatch(s -> s instanceof Decl || s instanceof Empty);
        Integer rueck = null;
        String grund;
        boolean abbruch = false;
        Map<String, Slot> sicht;
        try {
            if (main != null && !nurDeklarationen) {
                Stmt s = p.oben().stream().filter(x -> !(x instanceof Decl) && !(x instanceof Empty)).findFirst().orElseThrow();
                throw new Laufzeitfehler(s.pos(), "Anweisung außerhalb einer Funktion (es gibt eine main-Funktion; "
                        + "Anweisungen gehören dort hinein)");
            }
            if (main != null) {
                for (Stmt s : p.oben()) {
                    if (s instanceof Decl d) {
                        deklariere(d, global, true);
                    }
                }
                if (!main.params().isEmpty()) {
                    hinweis(main.pos().zeile(), "Parameter von main werden ignoriert");
                }
                Rahmen r = new Rahmen("main");
                stapel.push(r);
                try {
                    ausfuehren(main.rumpf().stmts(), r);
                    grund = "Programmende erreicht (Ende von main)";
                } catch (ReturnSignal ret) {
                    rueck = ret.wert;
                    grund = "Programmende erreicht (return in main)";
                }
                sicht = r.bloecke.peekLast();
            } else {
                // top-level variables are global: functions see them too (as in C)
                Rahmen r = new Rahmen("(Hauptebene)");
                r.bloecke.clear();
                r.bloecke.push(global);
                stapel.push(r);
                try {
                    ausfuehren(p.oben(), r);
                    grund = "Programmende erreicht (letzte Anweisung)";
                } catch (ReturnSignal ret) {
                    rueck = ret.wert;
                    grund = "Programmende durch return";
                }
                sicht = r.bloecke.peekLast();
            }
        } catch (Laufzeitfehler f) {
            meldungen.add(Meldung.fehler(f.pos.zeile(), f.pos.spalte(), f.getMessage()));
            // the reason is also shown at the top, otherwise it is far down after long output
            grund = "Laufzeitfehler in Zeile " + f.pos.zeile() + " (" + kurz(f.getMessage()) + ")";
            abbruch = true;
            sicht = stapel.isEmpty() ? global : stapel.peekLast().bloecke.peekLast();
        } catch (BreakSignal | ContinueSignal s) {
            grund = "break/continue außerhalb einer Schleife";
            abbruch = true;
            meldungen.add(Meldung.fehler(0, grund));
            sicht = stapel.peekLast().bloecke.peekLast();
        } catch (Throwable e) {
            if (!stackVoll(e)) {
                throw e;
            }
            // the stack can be full before maxTiefe: nested blocks need more of it, phones have less
            Laufzeitfehler f = tiefsterStapel > 2 ? rekursionZuTief(letzterAufruf, tiefsterStapel - 1)
                    : new Laufzeitfehler(letzteAnweisung, "Ausdruck oder Blöcke zu tief verschachtelt - in mehrere "
                    + "Anweisungen aufteilen");
            meldungen.add(Meldung.fehler(f.pos.zeile(), f.pos.spalte(), f.getMessage()));
            grund = "Laufzeitfehler in Zeile " + f.pos.zeile() + " (" + kurz(f.getMessage()) + ")";
            abbruch = true;
            sicht = stapel.isEmpty() ? global : stapel.peekLast().bloecke.peekLast();
        }
        if (!automatisch.isEmpty()) {
            meldungen.add(0, Meldung.hinweis(0, "Ohne Deklaration verwendet und als int angenommen: "
                    + String.join(", ", automatisch)));
        }
        Map<String, String> vars = new LinkedHashMap<>();
        global.forEach((k, v) -> vars.put(k, text(v)));
        if (sicht != null && sicht != global) {
            sicht.forEach((k, v) -> vars.put(k, text(v)));
        }
        return new Ergebnis(vars, ausgabe.toString(), rueck, schritte, grund, abbruch, meldungen);
    }

    /**
     * Is the stack full? On the JVM a StackOverflowError. In the browser TeaVM passes on the JavaScript error
     * as another Throwable: "Maximum call stack size exceeded" (Chrome, Safari), "too much recursion" (Firefox).
     */
    static boolean stackVoll(Throwable e) {
        String text = String.valueOf(e);
        return e instanceof StackOverflowError || text.contains("call stack") || text.contains("too much recursion");
    }

    private static Laufzeitfehler rekursionZuTief(Pos p, int aufrufe) {
        return new Laufzeitfehler(p, "Rekursion zu tief (mehr als " + aufrufe + " Aufrufe ineinander) - "
                + "fehlt der Abbruchfall oder wird er nie erreicht? Ist er richtig, ist die Eingabe für den "
                + "Probelauf zu groß - kleinere Werte probieren");
    }

    /** First part of a message, for the "Ablauf:" line at the top of the report. */
    private static String kurz(String text) {
        int i = text.indexOf(" - ");
        String t = i > 0 ? text.substring(0, i) : text;
        int k = t.indexOf(" (");
        return k > 0 && t.endsWith(")") ? t.substring(0, k) : t; // explanation in parentheses only at the ERROR below
    }

    private void hinweis(int zeile, String text) {
        if (hinweise.add(zeile + ":" + text)) {
            meldungen.add(Meldung.hinweis(zeile, text));
        }
    }

    private static String text(Slot s) {
        if (s.arr != null) {
            StringBuilder sb = new StringBuilder("{");
            for (int i = 0; i < s.arr.length; i++) {
                sb.append(i == 0 ? "" : ", ").append(s.arr[i] == null ? "?" : s.arr[i]);
                if (i == 19 && s.arr.length > 20) {
                    sb.append(", ... (").append(s.arr.length).append(" Elemente)");
                    break;
                }
            }
            return sb.append("}").toString();
        }
        return s.wert == null ? "(kein Wert)" : Integer.toString(s.wert);
    }

    // --- statements

    private void zaehle(Pos p) {
        letzteAnweisung = p;
        if (++schritte > maxSchritte) {
            throw new Laufzeitfehler(p, aufrufe > maxSchritte / 10 && tiefsterStapel > 2
                    ? "Schrittlimit (" + maxSchritte + ") erreicht - sehr viele Funktionsaufrufe (" + aufrufe + "): "
                    + "endet die Rekursion? Wenn ja, ist die Eingabe für den Probelauf zu groß (z. B. fib(30) "
                    + "braucht Millionen Aufrufe) - kleinere Werte probieren. Zuletzt hier"
                    : "Schrittlimit (" + maxSchritte + ") erreicht - Endlosschleife? (Aendert sich die Bedingung "
                    + "in der Schleife? Sonst sind es für den Probelauf zu viele Durchläufe.) Zuletzt hier");
        }
    }

    private void ausfuehren(List<Stmt> stmts, Rahmen r) {
        for (Stmt s : stmts) {
            stmt(s, r);
        }
    }

    private void stmt(Stmt s, Rahmen r) {
        zaehle(s.pos());
        if (s instanceof Decl d) {
            deklariere(d, r.bloecke.peek(), false);
        } else if (s instanceof ExprStmt e) {
            Expr x = e.e();
            if (x instanceof Binary b && b.op().equals("==")) {
                hinweis(e.pos().zeile(), "'==' vergleicht nur und ändert nichts - für eine Zuweisung '=' schreiben");
            } else if (!(x instanceof Assign) && !(x instanceof IncDec) && !(x instanceof Call)) {
                hinweis(e.pos().zeile(), "Ausdruck ohne Wirkung (fehlt eine Zuweisung?)");
            }
            if (x instanceof Call c) {
                aufruf(c, r, false); // return value not needed: void functions are allowed
            } else {
                wert(x, r);
            }
        } else if (s instanceof If i) {
            if (wahr(i.bed(), r)) {
                unterblock(i.dann(), r);
            } else if (i.sonst() != null) {
                unterblock(i.sonst(), r);
            }
        } else if (s instanceof While w) {
            while (wahr(w.bed(), r)) {
                zaehle(w.pos());
                try {
                    unterblock(w.rumpf(), r);
                } catch (BreakSignal b) {
                    break;
                } catch (ContinueSignal c) {
                    // next iteration
                }
            }
        } else if (s instanceof DoWhile d) {
            do {
                zaehle(d.pos());
                try {
                    unterblock(d.rumpf(), r);
                } catch (BreakSignal b) {
                    break;
                } catch (ContinueSignal c) {
                    // next iteration
                }
            } while (wahr(d.bed(), r));
        } else if (s instanceof For f) {
            r.bloecke.push(new LinkedHashMap<>());
            try {
                if (!(f.init() instanceof Empty)) {
                    stmt(f.init(), r);
                }
                while (f.bed() == null || wahr(f.bed(), r)) {
                    zaehle(f.pos());
                    try {
                        unterblock(f.rumpf(), r);
                    } catch (BreakSignal b) {
                        break;
                    } catch (ContinueSignal c) {
                        // continue with the step
                    }
                    if (f.schritt() != null) {
                        wert(f.schritt(), r);
                    }
                }
            } finally {
                r.bloecke.pop();
            }
        } else if (s instanceof Block b) {
            unterblock(b, r);
        } else if (s instanceof Return ret) {
            throw new ReturnSignal(ret.wert() == null ? null : wert(ret.wert(), r));
        } else if (s instanceof Break) {
            throw new BreakSignal();
        } else if (s instanceof Continue) {
            throw new ContinueSignal();
        }
    }

    /** Runs a statement in its own block (its variables are not visible afterwards). */
    private void unterblock(Stmt s, Rahmen r) {
        if (s instanceof Block b) {
            r.bloecke.push(new LinkedHashMap<>());
            try {
                ausfuehren(b.stmts(), r);
            } finally {
                r.bloecke.pop();
            }
        } else {
            stmt(s, r);
        }
    }

    private void deklariere(Decl d, Map<String, Slot> ziel, boolean globalNull) {
        for (DeclItem it : d.items()) {
            if (ziel.containsKey(it.name())) {
                throw new Laufzeitfehler(it.pos(), "Variable '" + it.name() + "' ist in diesem Block schon deklariert");
            }
            if (funktionen.containsKey(it.name())) {
                throw new Laufzeitfehler(it.pos(), "'" + it.name() + "' ist schon der Name einer Funktion");
            }
            Slot s = new Slot();
            Rahmen r = stapel.peek();
            if (it.groesse() != null) {
                int n;
                if (it.groesse() instanceof Num num && num.wert() == -1) {
                    n = it.arrayInit().size();
                } else {
                    n = r == null ? konstante(it.groesse()) : wert(it.groesse(), r);
                }
                if (n <= 0 || n > 100_000) {
                    throw new Laufzeitfehler(it.pos(), "Array-Größe " + n + " ist nicht erlaubt (1 .. 100000)");
                }
                if (n > MAX_ARRAY_ELEMENTE - arrayElemente) {
                    throw new Laufzeitfehler(it.pos(), "Zu viele Array-Elemente (insgesamt über 50 Millionen) - "
                            + "wird ein großes Array in einer Schleife oder Rekursion immer wieder angelegt? "
                            + "Ein kleineres Array verwenden oder es vor der Schleife deklarieren");
                }
                arrayElemente += n;
                s.arr = new Integer[n];
                if (it.arrayInit() != null) {
                    if (it.arrayInit().size() > n) {
                        throw new Laufzeitfehler(it.pos(), "Zu viele Werte für " + it.name() + "[" + n + "]");
                    }
                    for (int i = 0; i < n; i++) {
                        s.arr[i] = i < it.arrayInit().size() ? (r == null ? konstante(it.arrayInit().get(i))
                                : wert(it.arrayInit().get(i), r)) : 0;
                    }
                } else if (globalNull) {
                    java.util.Arrays.fill(s.arr, 0);
                }
            } else if (it.init() != null) {
                s.wert = r == null ? konstante(it.init()) : wert(it.init(), r);
            } else if (globalNull) {
                s.wert = 0;
            }
            ziel.put(it.name(), s);
        }
    }

    private int konstante(Expr e) {
        Rahmen tmp = new Rahmen("(global)");
        stapel.push(tmp);
        try {
            return wert(e, tmp);
        } finally {
            stapel.pop();
        }
    }

    // --- expressions

    private boolean wahr(Expr e, Rahmen r) {
        return wert(e, r) != 0;
    }

    private Slot suche(String name, Rahmen r) {
        for (Map<String, Slot> b : r.bloecke) {
            Slot s = b.get(name);
            if (s != null) {
                return s;
            }
        }
        return global.get(name);
    }

    private Slot slotFuerZuweisung(String name, Pos p, Rahmen r) {
        Slot s = suche(name, r);
        if (s == null) {
            if (funktionen.containsKey(name)) {
                throw new Laufzeitfehler(p, "'" + name + "' ist eine Funktion, keine Variable");
            }
            s = new Slot();
            r.bloecke.peekLast().put(name, s);
            automatisch.add(name);
        }
        return s;
    }

    private Slot slotZumLesen(String name, Pos p, Rahmen r) {
        Slot s = suche(name, r);
        if (s == null) {
            throw new Laufzeitfehler(p, funktionen.containsKey(name) ? "'" + name + "' ist eine Funktion; Aufruf mit " + name + "(...)"
                    : "Variable '" + name + "' ist nicht deklariert");
        }
        return s;
    }

    private int wert(Expr e, Rahmen r) {
        if (e instanceof Num n) {
            return n.wert();
        }
        if (e instanceof Str st) {
            throw new Laufzeitfehler(st.pos(), "Zeichenketten sind nur in printf erlaubt");
        }
        if (e instanceof Var v) {
            Slot s = slotZumLesen(v.name(), v.pos(), r);
            if (s.arr != null) {
                throw new Laufzeitfehler(v.pos(), "'" + v.name() + "' ist ein Array; Element mit " + v.name() + "[i] lesen");
            }
            if (s.wert == null) {
                throw new Laufzeitfehler(v.pos(), "Variable '" + v.name() + "' wird gelesen, bevor sie einen Wert hat");
            }
            return s.wert;
        }
        if (e instanceof Index i) {
            Slot s = slotZumLesen(i.name(), i.pos(), r);
            int idx = index(s, i, r);
            if (s.arr[idx] == null) {
                throw new Laufzeitfehler(i.pos(), i.name() + "[" + idx + "] wird gelesen, bevor es einen Wert hat");
            }
            return s.arr[idx];
        }
        if (e instanceof Assign a) {
            return zuweisen(a, r);
        }
        if (e instanceof IncDec d) {
            Ort o = ort(d.ziel(), r, true);
            int alt = lies(o);
            int neu = d.plus() ? alt + 1 : alt - 1;
            o.slot().schreiben(o.index(), neu);
            return d.prefix() ? neu : alt;
        }
        if (e instanceof Unary u) {
            int x = wert(u.e(), r);
            return switch (u.op()) {
                case "-" -> -x;
                case "!" -> x == 0 ? 1 : 0;
                default -> ~x;
            };
        }
        if (e instanceof Ternary t) {
            return wahr(t.bed(), r) ? wert(t.ja(), r) : wert(t.nein(), r);
        }
        if (e instanceof Binary b) {
            return binaer(b, r);
        }
        return aufruf((Call) e, r, true);
    }

    private int index(Slot s, Index i, Rahmen r) {
        if (s.arr == null) {
            throw new Laufzeitfehler(i.pos(), "'" + i.name() + "' ist kein Array");
        }
        int idx = wert(i.index(), r);
        if (idx < 0 || idx >= s.arr.length) {
            throw new Laufzeitfehler(i.pos(), "Index " + idx + " liegt außerhalb von " + i.name() + "[0.." + (s.arr.length - 1) + "]");
        }
        return idx;
    }

    private int zuweisen(Assign a, Rahmen r) {
        if (a.ziel() instanceof Var var && suche(var.name(), r) != null && suche(var.name(), r).arr != null) {
            throw new Laufzeitfehler(var.pos(), "Einem ganzen Array kann nichts zugewiesen werden (b = a kopiert "
                    + "in C kein Array) - Element für Element mit einer Schleife: " + var.name() + "[i] = ...");
        }
        int v = wert(a.wert(), r);
        boolean zusammengesetzt = !a.op().equals("=");
        Ort o = ort(a.ziel(), r, zusammengesetzt);
        if (zusammengesetzt) {
            v = rechne(a.op().substring(0, a.op().length() - 1), lies(o), v, a.pos());
        }
        o.slot().schreiben(o.index(), v);
        return v;
    }

    /**
     * Target of an assignment or ++/--, evaluated exactly once (a[i++] += 1 increments i once).
     * index = -1 for a variable.
     */
    private record Ort(Slot slot, int index, Expr ziel) {
    }

    /** @param lesen true if the old value is needed (+=, ++): the variable must already exist */
    private Ort ort(Expr ziel, Rahmen r, boolean lesen) {
        if (ziel instanceof Var var) {
            Slot s = lesen ? slotZumLesen(var.name(), var.pos(), r) : slotFuerZuweisung(var.name(), var.pos(), r);
            if (s.arr != null) {
                throw new Laufzeitfehler(var.pos(), lesen
                        ? "'" + var.name() + "' ist ein Array; Element mit " + var.name() + "[i] lesen"
                        : "Einem ganzen Array kann nichts zugewiesen werden; Element mit " + var.name() + "[i] = ...");
            }
            return new Ort(s, -1, ziel);
        }
        Index i = (Index) ziel;
        Slot s = slotZumLesen(i.name(), i.pos(), r);
        return new Ort(s, index(s, i, r), ziel);
    }

    /** Old value at the location; error if it has no value yet. */
    private static int lies(Ort o) {
        Integer v = o.index() < 0 ? o.slot().wert : o.slot().arr[o.index()];
        if (v == null) {
            if (o.ziel() instanceof Var var) {
                throw new Laufzeitfehler(var.pos(), "Variable '" + var.name() + "' wird gelesen, bevor sie einen Wert hat");
            }
            Index i = (Index) o.ziel();
            throw new Laufzeitfehler(i.pos(), i.name() + "[" + o.index() + "] wird gelesen, bevor es einen Wert hat");
        }
        return v;
    }

    private int binaer(Binary b, Rahmen r) {
        if (b.op().equals("&&")) {
            return wahr(b.l(), r) && wahr(b.r(), r) ? 1 : 0;
        }
        if (b.op().equals("||")) {
            return wahr(b.l(), r) || wahr(b.r(), r) ? 1 : 0;
        }
        return rechne(b.op(), wert(b.l(), r), wert(b.r(), r), b.pos());
    }

    private int rechne(String op, int x, int y, Pos p) {
        return switch (op) {
            case "+" -> x + y;
            case "-" -> x - y;
            case "*" -> x * y;
            case "/" -> {
                if (y == 0) {
                    throw new Laufzeitfehler(p, "Division durch 0");
                }
                yield x == Integer.MIN_VALUE && y == -1 ? x : x / y;
            }
            case "%" -> {
                if (y == 0) {
                    throw new Laufzeitfehler(p, "Rest (%) bei Division durch 0");
                }
                yield x == Integer.MIN_VALUE && y == -1 ? 0 : x % y;
            }
            case "<<" -> x << (y & 31);
            case ">>" -> x >> (y & 31);
            case "&" -> x & y;
            case "|" -> x | y;
            case "^" -> x ^ y;
            case "==" -> x == y ? 1 : 0;
            case "!=" -> x != y ? 1 : 0;
            case "<" -> x < y ? 1 : 0;
            case "<=" -> x <= y ? 1 : 0;
            case ">" -> x > y ? 1 : 0;
            case ">=" -> x >= y ? 1 : 0;
            default -> throw new Laufzeitfehler(p, "Operator " + op + " unbekannt");
        };
    }

    // --- calls

    /** @param wertGebraucht false for f(...); as a statement - then f may be void */
    private int aufruf(Call c, Rahmen r, boolean wertGebraucht) {
        switch (c.name()) {
            case "printf" -> {
                return printf(c, r);
            }
            case "puts" -> {
                if (c.args().size() != 1 || !(c.args().get(0) instanceof Str s)) {
                    throw new Laufzeitfehler(c.pos(), "puts erwartet genau eine Zeichenkette \"...\"");
                }
                ausgabe.append(s.text()).append('\n');
                return s.text().length() + 1;
            }
            case "putchar" -> {
                if (c.args().size() != 1) {
                    throw new Laufzeitfehler(c.pos(), "putchar erwartet genau ein Argument");
                }
                int ch = wert(c.args().get(0), r);
                ausgabe.append((char) (ch & 0xFF));
                return ch;
            }
            default -> {
            }
        }
        Func f = funktionen.get(c.name());
        if (f == null) {
            throw new Laufzeitfehler(c.pos(), "Funktion '" + c.name() + "' ist nicht definiert" + warumNichtDefiniert(c.name(), r));
        }
        if (wertGebraucht && f.istVoid()) {
            throw new Laufzeitfehler(c.pos(), "'" + f.name() + "' ist eine void-Funktion und liefert keinen Wert"
                    + " - als eigene Anweisung aufrufen oder int zurückgeben");
        }
        aufrufe++;
        if (f.params().size() != c.args().size()) {
            throw new Laufzeitfehler(c.pos(), "'" + f.name() + "' erwartet " + f.params().size() + " Argument(e), übergeben: "
                    + c.args().size());
        }
        if (stapel.size() > maxTiefe) {
            throw rekursionZuTief(c.pos(), maxTiefe);
        }
        letzterAufruf = c.pos();
        Rahmen neu = new Rahmen(f.name());
        for (int i = 0; i < f.params().size(); i++) {
            CParser.Param par = f.params().get(i);
            Expr arg = c.args().get(i);
            Slot s = new Slot();
            if (par.array()) {
                if (!(arg instanceof Var v) || slotZumLesen(v.name(), v.pos(), r).arr == null) {
                    throw new Laufzeitfehler(arg.pos(), "Parameter '" + par.name() + "' von " + f.name() + " erwartet ein Array");
                }
                s = slotZumLesen(v.name(), v.pos(), r); // arrays are passed by reference
            } else {
                s.wert = wert(arg, r);
            }
            neu.bloecke.peek().put(par.name(), s);
        }
        stapel.push(neu);
        tiefsterStapel = Math.max(tiefsterStapel, stapel.size());
        try {
            ausfuehren(f.rumpf().stmts(), neu);
            if (!f.istVoid()) {
                hinweis(f.pos().zeile(), "Funktion '" + f.name() + "' endet ohne return (Wert 0 angenommen)");
            }
            return 0;
        } catch (ReturnSignal ret) {
            if (f.istVoid() && ret.wert != null) {
                throw new Laufzeitfehler(c.pos(), "void-Funktion '" + f.name() + "' gibt einen Wert zurück");
            }
            if (!f.istVoid() && ret.wert == null) {
                throw new Laufzeitfehler(c.pos(), "'" + f.name() + "' muss einen Wert zurückgeben (return ...;)");
            }
            return ret.wert == null ? 0 : ret.wert;
        } catch (BreakSignal | ContinueSignal s) {
            throw new Laufzeitfehler(f.pos(), "break/continue außerhalb einer Schleife in '" + f.name() + "'");
        } finally {
            stapel.pop();
        }
    }

    private static final Set<String> MATHE = Set.of("abs", "pow", "sqrt", "max", "min", "rand", "srand", "exit");
    private static final Set<String> SPEICHER = Set.of("malloc", "calloc", "realloc", "free");
    private static final Set<String> TEXT = Set.of("strlen", "strcpy", "strcmp", "strcat", "gets", "fgets", "getchar", "atoi");

    /** Extra text for "Funktion ... ist nicht definiert": typo, variable, library function. */
    private String warumNichtDefiniert(String name, Rahmen r) {
        if (suche(name, r) != null) {
            return " ('" + name + "' ist eine Variable, keine Funktion)";
        }
        if (SPEICHER.contains(name)) {
            return " (dynamischer Speicher wird nicht unterstützt - ein Array fester Größe verwenden)";
        }
        if (TEXT.contains(name)) {
            return " (Zeichenketten und Eingaben gibt es im Probelauf nicht)";
        }
        if (MATHE.contains(name)) {
            return " (Bibliotheksfunktionen außer printf/putchar/puts gibt es hier nicht - selbst schreiben)";
        }
        List<String> kandidaten = new ArrayList<>(funktionen.keySet());
        kandidaten.addAll(List.of("printf", "putchar", "puts"));
        String v = CParser.aehnlich(name, kandidaten);
        return v != null ? " - meinten Sie '" + v + "'?" : "";
    }

    private int printf(Call c, Rahmen r) {
        if (c.args().isEmpty() || !(c.args().get(0) instanceof Str fmt)) {
            throw new Laufzeitfehler(c.pos(), "printf erwartet als erstes Argument eine Zeichenkette \"...\"");
        }
        String f = fmt.text();
        int arg = 1;
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < f.length(); i++) {
            char ch = f.charAt(i);
            if (ch != '%') {
                sb.append(ch);
                continue;
            }
            if (i + 1 >= f.length()) {
                throw new Laufzeitfehler(c.pos(), "Unvollständiges Format am Ende der printf-Zeichenkette");
            }
            // %[-0][width][l]type, e.g. %5d, %-3d, %08x, %ld
            int start = i;
            boolean linksbuendig = false;
            boolean nullen = false;
            while (i + 1 < f.length() && (f.charAt(i + 1) == '-' || f.charAt(i + 1) == '0')) {
                linksbuendig |= f.charAt(++i) == '-';
                nullen |= f.charAt(i) == '0';
            }
            int breite = 0;
            while (i + 1 < f.length() && Character.isDigit(f.charAt(i + 1))) {
                breite = Math.min(breite * 10 + (f.charAt(++i) - '0'), 1000);
            }
            while (i + 1 < f.length() && f.charAt(i + 1) == 'l') {
                i++; // long: everything is int here
            }
            if (i + 1 >= f.length()) {
                throw new Laufzeitfehler(c.pos(), "Unvollständiges Format am Ende der printf-Zeichenkette");
            }
            char spec = f.charAt(++i);
            String format = f.substring(start, i + 1);
            if (spec == '%') {
                sb.append('%');
                continue;
            }
            if (arg >= c.args().size()) {
                throw new Laufzeitfehler(c.pos(), "printf: zu wenige Argumente für " + format);
            }
            Expr a = c.args().get(arg++);
            String text;
            if (spec == 's') {
                if (!(a instanceof Str str)) {
                    throw new Laufzeitfehler(a.pos(), "printf: %s braucht eine Zeichenkette \"...\" (Zeichenketten-Variablen gibt es nicht)");
                }
                text = str.text();
            } else {
                if (a instanceof Str) {
                    throw new Laufzeitfehler(a.pos(), "printf: zu " + format + " passt keine Zeichenkette (dafür %s)");
                }
                int v = wert(a, r);
                text = switch (spec) {
                    case 'd', 'i' -> Integer.toString(v);
                    case 'u' -> Integer.toUnsignedString(v);
                    case 'x' -> Integer.toHexString(v);
                    case 'X' -> Integer.toHexString(v).toUpperCase();
                    case 'c' -> String.valueOf((char) (v & 0xFF));
                    default -> throw new Laufzeitfehler(c.pos(), "printf: Format " + format
                            + " wird nicht unterstützt (%d %i %u %x %X %c %s, mit Breite wie %5d)");
                };
            }
            if (text.length() < breite) {
                String fuell = (nullen && !linksbuendig && spec != 's' && spec != 'c' ? "0" : " ").repeat(breite - text.length());
                if (linksbuendig) {
                    text = text + fuell;
                } else if (fuell.startsWith("0") && text.startsWith("-")) {
                    text = "-" + fuell + text.substring(1); // %05d with -42: -0042
                } else {
                    text = fuell + text;
                }
            }
            sb.append(text);
        }
        if (arg < c.args().size()) {
            hinweis(c.pos().zeile(), "printf: mehr Argumente als Formatangaben");
        }
        ausgabe.append(sb);
        return sb.length();
    }
}
