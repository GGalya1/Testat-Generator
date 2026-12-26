package de.ro.testat.runner;

import de.ro.testat.runner.CParser.Assign;
import de.ro.testat.runner.CParser.Binary;
import de.ro.testat.runner.CParser.Block;
import de.ro.testat.runner.CParser.Call;
import de.ro.testat.runner.CParser.Comma;
import de.ro.testat.runner.CParser.Decl;
import de.ro.testat.runner.CParser.DeclItem;
import de.ro.testat.runner.CParser.DoWhile;
import de.ro.testat.runner.CParser.Empty;
import de.ro.testat.runner.CParser.Expr;
import de.ro.testat.runner.CParser.ExprStmt;
import de.ro.testat.runner.CParser.For;
import de.ro.testat.runner.CParser.Func;
import de.ro.testat.runner.CParser.If;
import de.ro.testat.runner.CParser.IncDec;
import de.ro.testat.runner.CParser.Index;
import de.ro.testat.runner.CParser.Num;
import de.ro.testat.runner.CParser.Param;
import de.ro.testat.runner.CParser.Pos;
import de.ro.testat.runner.CParser.Program;
import de.ro.testat.runner.CParser.Return;
import de.ro.testat.runner.CParser.Stmt;
import de.ro.testat.runner.CParser.Str;
import de.ro.testat.runner.CParser.Ternary;
import de.ro.testat.runner.CParser.Unary;
import de.ro.testat.runner.CParser.Var;
import de.ro.testat.runner.CParser.While;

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
 * Checks a {@link CParser.Program} before it runs: names, number of arguments, int or array. So an error is also
 * found in a branch or function that is never executed. {@link CInterpreter} relies on these checks.
 *
 * <p>An assignment to an unknown name creates an int variable (exercises have code without declarations). Such a
 * name counts as known in the whole function, see {@link #errors}.
 *
 * <p>Sources: [Nystrom21, ch. 11], [ISO-C, sec. 6.2.1, 6.5.2.2]. See SOURCES.md.
 */
final class CChecker {

    /**
     * Declared name. maybe = perhaps it does not exist when the program runs: created by an assignment, or declared
     * in a branch without { }.
     */
    private record Name(boolean array, boolean maybe) {
    }

    /**
     * Error found; once = key of errors shown only once (null: always).
     *
     * @param variable name not found so far: no error if it is assigned somewhere else (null: other errors)
     */
    private record Finding(Message message, String once, String variable) {
    }

    private final Map<String, Func> functions = new LinkedHashMap<>();
    private final List<Finding> findings = new ArrayList<>();
    private final Map<String, Name> global = new HashMap<>();
    /** Names from inner to outer block, last the global ones. */
    private final Deque<Map<String, Name>> blocks = new ArrayDeque<>();
    /** Outermost block of the current function, takes variables without a declaration (top level: global). */
    private Map<String, Name> outermost = global;
    /** Current function, "" = top level. */
    private String function = "";
    /** Variables created by an assignment, as {@link #key}. */
    private final Set<String> assigned = new HashSet<>();
    /** The same names without the function, in the order of the text. */
    private final Set<String> undeclared = new LinkedHashSet<>();
    private Pos lastStatement = new Pos(0, 0);

    private CChecker() {
        blocks.push(global);
    }

    /**
     * @param errors     all errors in the order of the text; empty = the program can run
     * @param undeclared variables created by an assignment: allowed here, but an error in real C
     */
    record Result(List<Message> errors, Set<String> undeclared) {
    }

    static Result check(Program p) {
        CChecker c = new CChecker();
        try {
            c.program(p);
        } catch (Throwable e) {
            if (!CInterpreter.stackVoll(e)) {
                throw e;
            }
            return new Result(List.of(Message.fehler(c.lastStatement.zeile(), c.lastStatement.spalte(), CInterpreter.ZU_TIEF)),
                    c.undeclared);
        }
        return new Result(c.errors(), c.undeclared);
    }

    private void program(Program p) {
        p.funktionen().forEach(f -> functions.put(f.name(), f));
        if (functions.containsKey("main")) {
            for (Stmt s : p.oben()) {
                if (!(s instanceof Decl) && !(s instanceof Empty)) {
                    error(s.pos(), "Anweisung außerhalb einer Funktion (es gibt eine main-Funktion; "
                            + "Anweisungen gehören dort hinein)");
                    break;
                }
            }
        }
        // top level first: functions see its variables, also those declared further down
        p.oben().forEach(this::statement);
        for (Func f : p.funktionen()) {
            function = f.name();
            outermost = new HashMap<>();
            blocks.push(outermost);
            for (Param q : f.params()) {
                declare(q.name(), new Name(q.array(), false), f.pos());
            }
            f.rumpf().stmts().forEach(this::statement);
            blocks.pop();
        }
    }

    // --- errors

    private void error(Pos p, String text) {
        findings.add(new Finding(message(p, text), null, null));
    }

    private static Message message(Pos p, String text) {
        return Message.fehler(p.zeile(), p.spalte(), text);
    }

    private static String key(String function, String variable) {
        return function + " " + variable;
    }

    /**
     * Errors by position, one per place; an unknown name once per function (like gcc). No error for a name that is
     * assigned somewhere in this function or at top level: whether that happens in time is known only at run time.
     */
    private List<Message> errors() {
        findings.sort((x, y) -> x.message().zeile() != y.message().zeile()
                ? Integer.compare(x.message().zeile(), y.message().zeile())
                : Integer.compare(x.message().spalte(), y.message().spalte()));
        List<Message> errors = new ArrayList<>();
        Set<String> shown = new HashSet<>();
        Message last = null;
        for (Finding f : findings) {
            Message m = f.message();
            if (f.variable() != null && (assigned.contains(f.once()) || assigned.contains(key("", f.variable())))) {
                continue;
            }
            if (f.once() != null && !shown.add(f.once())
                    || last != null && last.zeile() == m.zeile() && last.spalte() == m.spalte()) {
                continue;
            }
            errors.add(m);
            last = m;
        }
        return errors;
    }

    // --- names

    private Name find(String name) {
        for (Map<String, Name> block : blocks) {
            Name n = block.get(name);
            if (n != null) {
                return n;
            }
        }
        return null;
    }

    /** Is there a parameter or a variable in a block with this name? */
    private boolean isLocal(String name) {
        for (Map<String, Name> block : blocks) {
            if (block != global && block.containsKey(name)) {
                return true;
            }
        }
        return false;
    }

    /** A name that must exist; null (and an error) if it does not. */
    private Name read(String name, Pos p) {
        Name n = find(name);
        if (n == null && functions.containsKey(name)) {
            error(p, "'" + name + "' ist eine Funktion; Aufruf mit " + name + "(...)");
        } else if (n == null) {
            findings.add(new Finding(message(p, notDeclared(name)), key(function, name), name));
        }
        return n;
    }

    static String notDeclared(String name) {
        String h = JavaPythonHints.variable(name);
        return "Variable '" + name + "' ist nicht deklariert" + (h == null ? "" : " - " + h);
    }

    static String declaredTwice(String name) {
        return "Variable '" + name + "' ist in diesem Block schon deklariert";
    }

    /** Only for a size written as a number; -1 = size from the values, other sizes are known only at run time. */
    static boolean tooManyValues(Expr size, List<Expr> values) {
        return size instanceof Num n && n.wert() > 0 && values.size() > n.wert();
    }

    static String tooManyValues(String name, int size) {
        return "Zu viele Werte für " + name + "[" + size + "]";
    }

    private void declare(String name, Name n, Pos p) {
        Name old = blocks.peek().get(name);
        if (old != null && !(old.maybe() && old.array() == n.array())) {
            error(p, declaredTwice(name));
        }
        blocks.peek().put(name, n);
    }

    private boolean isArray(Expr e) {
        Name n = e instanceof Var v ? find(v.name()) : null;
        return n != null && n.array();
    }

    // --- statements

    private void statement(Stmt s) {
        lastStatement = s.pos();
        if (s instanceof Decl d) {
            declaration(d, false);
        } else if (s instanceof ExprStmt e) {
            command(e.e());
        } else if (s instanceof If i) {
            value(i.bed());
            branch(i.dann());
            if (i.sonst() != null) {
                branch(i.sonst());
            }
        } else if (s instanceof While w) {
            value(w.bed());
            branch(w.rumpf());
        } else if (s instanceof DoWhile d) {
            branch(d.rumpf());
            value(d.bed());
        } else if (s instanceof For f) {
            blocks.push(new HashMap<>());
            statement(f.init());
            if (f.bed() != null) {
                value(f.bed());
            }
            branch(f.rumpf());
            if (f.schritt() != null) {
                command(f.schritt());
            }
            blocks.pop();
        } else if (s instanceof Block b) {
            branch(b);
        } else if (s instanceof Return r && r.wert() != null) {
            value(r.wert());
        }
    }

    /** Body of if/else/loops or a block: with { } its variables are not visible afterwards. */
    private void branch(Stmt s) {
        if (s instanceof Block b) {
            blocks.push(new HashMap<>());
            for (Stmt x : b.stmts()) { // no lambda: saves stack for nested blocks
                statement(x);
            }
            blocks.pop();
        } else if (s instanceof Decl d) {
            declaration(d, true);
        } else {
            statement(s);
        }
    }

    private void declaration(Decl d, boolean maybe) {
        for (DeclItem it : d.items()) {
            boolean array = it.groesse() != null;
            if (functions.containsKey(it.name())) {
                if (blocks.peek() == global) {
                    error(it.pos(), "'" + it.name() + "' ist schon der Name einer Funktion");
                } else { // allowed, but hides the function, also in its own value: int max = max(a, b);
                    declare(it.name(), new Name(array, true), it.pos());
                }
            }
            if (array) {
                value(it.groesse());
            }
            if (it.arrayInit() != null) {
                it.arrayInit().forEach(this::value);
                if (tooManyValues(it.groesse(), it.arrayInit())) {
                    error(it.pos(), tooManyValues(it.name(), ((Num) it.groesse()).wert()));
                }
            }
            if (it.init() != null) {
                value(it.init());
            }
            declare(it.name(), new Name(array, maybe), it.pos());
        }
    }

    // --- expressions

    /** Expression as a statement: a void function is allowed here. */
    private void command(Expr e) {
        if (e instanceof Call c) {
            call(c, false);
        } else if (e instanceof Comma c) {
            command(c.l());
            command(c.r());
        } else {
            value(e);
        }
    }

    /** Expression that must be an int. */
    private void value(Expr e) {
        if (e instanceof Str s) {
            error(s.pos(), "Zeichenketten sind nur in printf erlaubt");
        } else if (e instanceof Var v) {
            intVariable(v);
        } else if (e instanceof Index i) {
            element(i);
        } else if (e instanceof Assign a) {
            assign(a);
        } else if (e instanceof IncDec d) {
            value(d.ziel());
        } else if (e instanceof Unary u) {
            value(u.e());
        } else if (e instanceof Comma c) {
            command(c.l());
            value(c.r());
        } else if (e instanceof Ternary t) {
            value(t.bed());
            value(t.ja());
            value(t.nein());
        } else if (e instanceof Binary b) {
            binary(b);
        } else if (e instanceof Call c) {
            call(c, true);
        }
    }

    private void intVariable(Var v) {
        Name n = read(v.name(), v.pos());
        if (n != null && n.array()) {
            error(v.pos(), "'" + v.name() + "' ist ein Array; Element mit " + v.name() + "[i] lesen");
        }
    }

    private void element(Index i) {
        Name n = read(i.name(), i.pos());
        if (n != null && !n.array()) {
            error(i.pos(), "'" + i.name() + "' ist kein Array");
        }
        value(i.index());
    }

    /**
     * Only the names in an expression, where string or array is not a mistake of its own: arguments of a call that
     * is wrong anyway, or left over in printf.
     */
    private void names(Expr e) {
        if (e instanceof Var v) {
            read(v.name(), v.pos());
        } else if (!(e instanceof Str)) {
            value(e);
        }
    }

    private void assign(Assign a) {
        if (!(a.ziel() instanceof Var v)) {
            value(a.wert());
            element((Index) a.ziel());
            return;
        }
        if (isArray(v)) {
            error(v.pos(), "Einem ganzen Array kann nichts zugewiesen werden (b = a kopiert "
                    + "in C kein Array) - Element für Element mit einer Schleife: " + v.name() + "[i] = ...");
            names(a.wert());
            return;
        }
        value(a.wert());
        if (!a.op().equals("=")) {
            read(v.name(), v.pos()); // += needs the old value
        } else if (find(v.name()) == null) {
            if (functions.containsKey(v.name())) {
                error(v.pos(), "'" + v.name() + "' ist eine Funktion, keine Variable");
            } else {
                outermost.put(v.name(), new Name(false, true));
                assigned.add(key(function, v.name()));
                undeclared.add(v.name());
            }
        }
    }

    /** A loop for the left side: a sum of many terms is deep there and would fill the stack. */
    private void binary(Binary b) {
        Expr e = b;
        boolean joined = false; // "a" + x + "b" is one mistake, not two
        while (e instanceof Binary x) {
            boolean logic = x.op().equals("&&") || x.op().equals("||");
            boolean text = !logic && (x.l() instanceof Str || x.r() instanceof Str);
            if (text && !joined) {
                error(x.pos(), JavaPythonHints.stringOperator(x.op()));
            }
            joined = !logic && (joined || text);
            if ((x.op().equals("==") || x.op().equals("!=")) && isArray(x.l()) && isArray(x.r())) {
                error(x.pos(), "Ganze Arrays kann man in C nicht mit " + x.op() + " vergleichen - "
                        + "Element für Element in einer Schleife vergleichen");
                return;
            }
            if (!(text && x.r() instanceof Str)) {
                value(x.r());
            }
            if (text && x.l() instanceof Str) {
                return;
            }
            e = x.l();
        }
        value(e);
    }

    // --- calls

    /** @param valueUsed false for f(...); as a statement - then f may be void */
    private void call(Call c, boolean valueUsed) {
        List<Expr> args = c.args();
        switch (c.name()) {
            case "printf" -> {
                printf(c);
                return;
            }
            case "puts" -> {
                if (args.size() != 1 || !(args.get(0) instanceof Str)) {
                    error(c.pos(), "puts erwartet genau eine Zeichenkette \"...\"");
                    args.forEach(this::names);
                }
                return;
            }
            case "putchar" -> {
                if (args.size() == 1) {
                    value(args.get(0));
                } else {
                    error(c.pos(), "putchar erwartet genau ein Argument");
                    args.forEach(this::names);
                }
                return;
            }
            default -> {
            }
        }
        Func f = functions.get(c.name());
        if (f == null) {
            findings.add(new Finding(message(c.pos(), "Funktion '" + c.name() + "' ist nicht definiert"
                    + whyNotDefined(c.name())), c.name() + "()", null));
            args.forEach(this::names);
            return;
        }
        if (isLocal(c.name())) {
            error(c.pos(), "'" + c.name() + "' ist hier eine Variable und verdeckt die Funktion mit diesem Namen"
                    + " - die Variable anders nennen");
            args.forEach(this::names);
            return;
        }
        if (valueUsed && f.istVoid()) {
            error(c.pos(), "'" + f.name() + "' ist eine void-Funktion und liefert keinen Wert"
                    + " - als eigene Anweisung aufrufen oder int zurückgeben");
        }
        if (f.params().size() != args.size()) {
            error(c.pos(), "'" + f.name() + "' erwartet " + f.params().size() + " Argument(e), übergeben: " + args.size());
            args.forEach(this::names);
            return;
        }
        for (int i = 0; i < args.size(); i++) {
            argument(f, f.params().get(i), args.get(i));
        }
    }

    private void argument(Func f, Param p, Expr arg) {
        if (!p.array()) {
            value(arg);
            return;
        }
        if (!(arg instanceof Var v) || find(v.name()) != null && !isArray(v)) {
            error(arg.pos(), "Parameter '" + p.name() + "' von " + f.name() + " erwartet ein Array");
        }
        names(arg);
    }

    private static final Set<String> MATH = Set.of("abs", "pow", "sqrt", "max", "min", "rand", "srand", "exit");
    private static final Set<String> MEMORY = Set.of("malloc", "calloc", "realloc", "free");
    private static final Set<String> TEXT = Set.of("strlen", "strcpy", "strcmp", "strcat", "gets", "fgets", "getchar", "atoi");

    /** Extra text for "Funktion ... ist nicht definiert": typo, variable, library function. */
    private String whyNotDefined(String name) {
        if (find(name) != null) {
            return " ('" + name + "' ist eine Variable, keine Funktion)";
        }
        if (MEMORY.contains(name)) {
            return " (dynamischer Speicher wird nicht unterstützt - ein Array fester Größe verwenden)";
        }
        if (TEXT.contains(name)) {
            return " (Zeichenketten und Eingaben gibt es im Probelauf nicht)";
        }
        if (MATH.contains(name)) {
            return " (Bibliotheksfunktionen außer printf/putchar/puts gibt es hier nicht - selbst schreiben)";
        }
        String h = JavaPythonHints.function(name);
        if (h != null) {
            return " - " + h;
        }
        List<String> candidates = new ArrayList<>(functions.keySet());
        candidates.addAll(List.of("printf", "putchar", "puts"));
        String similar = CParser.aehnlich(name, candidates);
        return similar != null ? " - meinten Sie '" + similar + "'?" : "";
    }

    private void printf(Call c) {
        List<Expr> args = c.args();
        if (args.isEmpty() || !(args.get(0) instanceof Str format)) {
            Expr first = args.isEmpty() ? null : args.get(0);
            if (!(first instanceof Binary b && joinsText(b))) { // "x = " + x is explained at the +
                error(c.pos(), "printf erwartet als erstes Argument eine Zeichenkette \"...\""
                        + (first == null ? "" : " - eine Zahl so ausgeben: printf(\"%d\\n\", x);"));
            }
            args.forEach(this::names);
            return;
        }
        int next = 1;
        for (PrintfFormat.Part p : PrintfFormat.parse(format.text())) {
            if (p.type() == PrintfFormat.TEXT) {
                continue;
            }
            if (p.type() == PrintfFormat.INCOMPLETE) {
                error(c.pos(), "Unvollständiges Format am Ende der printf-Zeichenkette");
            } else if (next >= args.size()) {
                error(c.pos(), "printf: zu wenige Argumente für " + p.text());
            } else {
                printfArgument(c, p, args.get(next++));
            }
        }
        args.subList(next, args.size()).forEach(this::names);
    }

    private void printfArgument(Call c, PrintfFormat.Part p, Expr arg) {
        if (p.type() == 's') {
            if (!(arg instanceof Str)) {
                error(arg.pos(), "printf: %s braucht eine Zeichenkette \"...\" (Zeichenketten-Variablen gibt es nicht)");
            }
            names(arg);
        } else if (arg instanceof Str) {
            error(arg.pos(), "printf: zu " + p.text() + " passt keine Zeichenkette (dafür %s)");
        } else if (isArray(arg)) {
            error(arg.pos(), "printf kann kein ganzes Array ausgeben - die Elemente einzeln in einer Schleife "
                    + "ausgeben: " + ((Var) arg).name() + "[i]");
        } else if ("diuxXc".indexOf(p.type()) < 0) {
            error(c.pos(), "printf: Format " + p.text() + " wird nicht unterstützt (%d %i %u %x %X %c %s, mit Breite wie %5d)");
            names(arg);
        } else {
            value(arg);
        }
    }

    /** Is there a string in "x = " + x + "!"? */
    private static boolean joinsText(Binary b) {
        Expr e = b;
        while (e instanceof Binary x) {
            if (x.l() instanceof Str || x.r() instanceof Str) {
                return true;
            }
            e = x.l();
        }
        return false;
    }
}
