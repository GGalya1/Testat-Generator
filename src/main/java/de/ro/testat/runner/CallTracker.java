package de.ro.testat.runner;

import de.ro.testat.runner.RiscvParser.Instruction;
import de.ro.testat.runner.RiscvParser.Op;
import de.ro.testat.runner.RiscvParser.Program;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Set;

/**
 * Follows calls and returns during a run and explains the first return to a wrong place: the program runs into a
 * function without a call, or a call has overwritten ra. Without this the student only sees an endless loop.
 *
 * <p>Changes nothing. The other rules of the calling convention are checked by {@link CallingConvention}.
 *
 * <p>Sources: [RV-psABI], [Becker19]. See SOURCES.md.
 */
final class CallTracker {

    /** So many open calls at the step limit mean endless recursion, or jal ra where j is meant. */
    private static final int MANY_CALLS = 1000;

    private record Call(int returnAddress, int line, String name) {
    }

    private final Program program;
    /** false in strict mode: {@link CallingConvention} already reports an overwritten ra inside a function. */
    private final boolean insideFunctions;
    private final ArrayDeque<Call> open = new ArrayDeque<>();
    /** Index of the first instruction of each function called with jal ra. */
    private final Set<Integer> functions = new HashSet<>();
    /** Last place where the main program ran into a function: line before it and name of the function (null: never). */
    private int enteredAfterLine;
    private String entered;
    private int problemLine;
    private String problem;

    CallTracker(Program program, boolean insideFunctions) {
        this.program = program;
        this.insideFunctions = insideFunctions;
        for (Instruction i : program.befehle()) {
            if (i.op() == Op.JAL && i.rd() == 1) {
                functions.add(i.imm());
            }
        }
    }

    /** After the instruction at index: the program continues at index next. */
    void after(Instruction i, int index, int next) {
        if (problem != null) {
            return; // only the first problem, the others follow from it
        }
        if (i.op() == Op.JAL || i.op() == Op.JALR) {
            if (i.rd() == 1) {
                open.push(new Call(program.adresse(index + 1), i.zeile(), i.marke() != null ? i.marke() : "einer Funktion"));
            }
        } else if (next == index + 1 && open.isEmpty() && functions.contains(next)) {
            enteredAfterLine = i.zeile();
            entered = label(next);
        }
    }

    /** jalr zero, ... to this address (0 ends the program). */
    void jumpBack(Instruction i, int target) {
        if (problem != null) {
            return;
        }
        if (close(target)) {
            int index = program.index(target);
            if (open.isEmpty() && functions.contains(index)) { // the function stands directly after its call
                enteredAfterLine = program.befehle().get(index - 1).zeile();
                entered = label(index);
            }
            return;
        }
        if (i.rs1() != 1) {
            return; // jump to an address in another register
        }
        if (open.isEmpty()) {
            if (target != 0) {
                fromMainProgram(i, target);
            }
        } else if (insideFunctions) {
            Call call = open.peek();
            Instruction last = callBefore(target);
            if (target == 0) {
                report(i.zeile(), "Der Rücksprung geht hier zur Adresse 0 und beendet das Programm, obwohl der Aufruf von "
                        + call.name() + " in Zeile " + call.line() + " noch offen ist. "
                        + "Wird ra von derselben Stelle geladen, an der es gesichert wurde?");
            } else if (last != null) {
                report(i.zeile(), "Der Rücksprung geht hier hinter den Aufruf in Zeile " + last.zeile() + " statt hinter den Aufruf von "
                        + call.name() + " in Zeile " + call.line() + ". Jeder Aufruf überschreibt ra: Eine Funktion, die selbst eine "
                        + "Funktion aufruft, muss ra vorher auf dem Stack sichern und vor dem Rücksprung wieder laden.");
            }
        }
    }

    /** Return without an open call: the main program ran into a function or ends with ret after a call. */
    private void fromMainProgram(Instruction i, int target) {
        Instruction last = callBefore(target);
        if (last == null) {
            return;
        }
        if (entered != null) {
            report(enteredAfterLine, "Nach dieser Zeile läuft das Programm ohne Aufruf in die Funktion " + entered
                    + " hinein. Ihr Rücksprung "
                    + "geht dann wieder hinter den Aufruf in Zeile " + last.zeile() + ". Das Hauptprogramm muss vor der Funktion enden, "
                    + "z. B. mit ecall (a7 = 10) oder einem Sprung ans Ende.");
        } else {
            report(i.zeile(), "Der Rücksprung geht hier hinter den Aufruf in Zeile " + last.zeile() + ", statt das Programm zu beenden, "
                    + "denn dieser Aufruf hat ra überschrieben. Das Hauptprogramm z. B. mit ecall (a7 = 10) beenden.");
        }
    }

    /** Closes the call that returns to this address and all calls inside it (e.g. left with a jump). */
    private boolean close(int target) {
        int inside = 0;
        for (Iterator<Call> it = open.iterator(); it.hasNext(); inside++) {
            if (it.next().returnAddress() == target) {
                for (int k = 0; k <= inside; k++) {
                    open.pop();
                }
                return true;
            }
        }
        return false;
    }

    /** The call right before this address, null if there is none. */
    private Instruction callBefore(int address) {
        int index = program.index(address);
        if (index < 1) {
            return null;
        }
        Instruction i = program.befehle().get(index - 1);
        return (i.op() == Op.JAL || i.op() == Op.JALR) && i.rd() == 1 ? i : null;
    }

    private String label(int index) {
        for (Instruction i : program.befehle()) {
            if (i.op() == Op.JAL && i.rd() == 1 && i.imm() == index) {
                return i.marke();
            }
        }
        return "";
    }

    private void report(int line, String text) {
        problemLine = line;
        problem = text;
    }

    /** Hint about the first wrong return, null if there was none. */
    Message hint() {
        return problem == null ? null : Message.hinweis(problemLine, problem);
    }

    /** Error for the step limit with the probable reason, null if there is none. */
    Message stepLimit() {
        if (problem != null) {
            return Message.fehler(problemLine, "Schrittlimit erreicht. Vermutlicher Grund: " + problem);
        }
        if (open.size() >= MANY_CALLS) {
            Call call = open.peek();
            return Message.fehler(call.line(), "Schrittlimit erreicht, dabei sind " + open.size() + " Funktionsaufrufe noch offen (zuletzt "
                    + call.name() + "). Fehlt der Abbruchfall der Rekursion, oder sollte das ein Sprung mit j sein?");
        }
        return null;
    }
}
