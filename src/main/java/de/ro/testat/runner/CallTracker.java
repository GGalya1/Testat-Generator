package de.ro.testat.runner;

import de.ro.testat.runner.RiscvParser.Instruction;
import de.ro.testat.runner.RiscvParser.Op;
import de.ro.testat.runner.RiscvParser.Program;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Follows calls and returns during a run and explains the first return to a wrong place. Without this the student only
 * sees an endless loop.
 *
 * <p>The reason is not guessed from the wrong return: the tracker knows which call wrote each word on the stack, who
 * overwrote it later, where ra was loaded from and whether a function gave sp back changed ({@link #reason}). Other
 * saved values can get lost in the same way; that is reported when the call reads them again.
 *
 * <p>Changes nothing. The other rules of the calling convention are checked by {@link CallingConvention}.
 *
 * <p>Sources: [RV-psABI], [Becker19]. See SOURCES.md.
 */
final class CallTracker {

    /** So many open calls at the step limit mean endless recursion, or jal ra where j is meant. */
    private static final int MANY_CALLS = 1000;

    private static final int RA = 1;
    private static final int SP = 2;

    /** Open call and what happened to its return address so far. */
    private static final class Call {
        final int returnAddress;
        final int line;
        final String name;
        /** sp at the call. */
        final int sp;
        /** Where the return address was saved, null = not saved. */
        Slot saved;
        /** Line that saved ra after a call had already overwritten it (0 = none). */
        int savedTooLate;
        boolean closed;
        /** Bytes by which finished calls inside this one have moved sp, and the first of them. */
        int moved;
        Unbalanced unbalanced;
        /** Null in strict mode, and in very deep recursion to save memory in the browser. */
        final RegisterUse registers;

        Call(int returnAddress, int line, String name, int[] x, boolean watchRegisters) {
            this.returnAddress = returnAddress;
            this.line = line;
            this.name = name;
            this.sp = x[SP];
            this.registers = watchRegisters ? new RegisterUse(x) : null;
        }
    }

    /** Word on the stack written by a call. */
    private static final class Slot {
        final Call owner;
        final int line;
        final int address;
        final int value;
        /** Value of another call in the same word, still open. */
        final Slot below;
        /** Read by another call: an argument, which that call may also change. */
        boolean argument;
        Overwritten overwritten;

        Slot(Call owner, int line, int address, int value, Slot below) {
            this.owner = owner;
            this.line = line;
            this.address = address;
            this.value = value;
            this.below = below;
        }
    }

    /** A value on the stack was overwritten in this line, during the call writer; reserved = its stack space in bytes. */
    private record Overwritten(int line, Call writer, int reserved) {
    }

    /** Function that returned in this line with sp changed by so many bytes. */
    private record Unbalanced(String name, int line, int bytes) {
    }

    /** Why ra holds a wrong value; line = the place to look at. */
    record Reason(int line, String text) {

        /** Text for a message that stands at this line anyway. */
        String here() {
            return thisLine(line, text);
        }
    }

    /** Where the value in ra comes from. */
    private enum Origin { CALL, LOADED, OTHER }

    private final Program program;
    /** Machine registers (same array, read only). */
    private final int[] x;
    /** false in strict mode: {@link CallingConvention} already reports a wrong return inside a function. */
    private final boolean insideFunctions;
    private final ArrayDeque<Call> open = new ArrayDeque<>();
    /** The main program: like a call with return address 0. */
    private final Call main;
    /** Address of a word on the stack -> last value written there. */
    private final Map<Integer, Slot> stack = new HashMap<>();
    private Origin origin = Origin.CALL;
    /** Line that set ra, and the address if it was loaded. */
    private int originLine;
    private int loadedFrom;
    /** Index of the first instruction of each function called with jal ra. */
    private final Set<Integer> functions = new HashSet<>();
    /** Last place where the main program ran into a function: line before it and name of the function (null: never). */
    private int enteredAfterLine;
    private String entered;
    private int problemLine;
    private String problem;
    /** A call read a value that it had saved on the stack, but another call had overwritten it. */
    private Reason lostValue;

    CallTracker(Program program, int[] x, boolean insideFunctions) {
        this.program = program;
        this.x = x;
        this.insideFunctions = insideFunctions;
        this.main = new Call(0, 0, "", x, insideFunctions);
        for (Instruction i : program.befehle()) {
            if (i.op() == Op.JAL && i.rd() == RA) {
                functions.add(i.imm());
            }
        }
    }

    private Call current() {
        return open.isEmpty() ? main : open.peek();
    }

    /** Before the instruction: where does the value of ra come from, and who writes and reads which word on the stack? */
    void before(Instruction i) {
        if (current().registers != null) {
            registers(i, current().registers);
        }
        switch (i.op()) {
            case SW, SH, SB -> store(i, x[i.rs1()] + i.imm());
            case LW, LH, LHU, LB, LBU -> {
                loadedFrom = i.rd() == RA ? x[i.rs1()] + i.imm() : loadedFrom;
                if (i.rd() == RA) {
                    origin(Origin.LOADED, i.zeile()); // a wrong value is reported at the return
                } else {
                    load(i, x[i.rs1()] + i.imm() & ~3);
                }
            }
            case JAL, JALR, ECALL, BEQ, BNE, BLT, BGE, BLTU, BGEU -> {
            }
            default -> {
                if (i.rd() == RA) {
                    origin(Origin.OTHER, i.zeile());
                }
            }
        }
    }

    /** Does the instruction read a value that the current call has lost in a function? */
    private void registers(Instruction i, RegisterUse use) {
        for (int r : RegisterUse.read(i)) {
            if (!RegisterUse.watched(r)) {
                continue;
            }
            RegisterUse.Lost lost = i.op() == Op.SW && r == i.rs2() && i.rs1() == SP ? use.save(r) : use.read(r);
            if (lost != null) {
                lostRegister(i, RiscvParser.ABI[r], lost);
            }
        }
        int r = RegisterUse.written(i);
        if (RegisterUse.watched(r)) {
            use.write(r, i.zeile(), i.op() == Op.LW && i.rs1() == SP);
        }
    }

    private void lostRegister(Instruction i, String register, RegisterUse.Lost lost) {
        String where = " beim Aufruf von " + lost.function() + " in Zeile " + lost.callLine();
        if (register.startsWith("s")) { // the function had to keep it
            report(lost.line(), "Zeile " + lost.line() + " ändert " + register + where + ", und beim Rücksprung steht der alte Wert "
                    + "nicht wieder darin. Zeile " + i.zeile() + " liest danach den falschen Wert.");
        } else {
            report(i.zeile(), "Zeile " + i.zeile() + " liest " + register + ", aber" + where + " hat Zeile " + lost.line()
                    + " einen anderen Wert hineingeschrieben. t0-t6 und a1-a7 darf jede Funktion verändern.");
        }
    }

    private void origin(Origin from, int line) {
        origin = from;
        originLine = line;
    }

    private void store(Instruction i, int address) {
        boolean viaSp = i.rs1() == SP;
        if (!viaSp && (address < x[SP] || address > main.sp)) {
            return; // not on the stack
        }
        Call call = current();
        int word = address & ~3;
        int value = x[i.rs2()];
        boolean save = i.op() == Op.SW && value == call.returnAddress && (i.rs2() == RA || value != 0);
        Slot old = top(word);
        if (old != null && old.owner == call) {
            if (old == call.saved && !save) {
                old.overwritten = new Overwritten(i.zeile(), call, call.sp - x[SP]);
            }
            old = old.below;
        } else if (old != null) {
            // through another pointer or after reading it: a change the owner expects, but never of its return address
            boolean lost = old == old.owner.saved || viaSp && !old.argument;
            if (!lost) {
                old = old.below;
            } else if (i.op() != Op.SW || value != old.value) {
                old.overwritten = new Overwritten(i.zeile(), call, call.sp - x[SP]);
            }
        }
        Slot slot = new Slot(call, i.zeile(), word, value, old);
        stack.put(word, slot);
        if (save) {
            call.saved = slot;
        } else if (i.op() == Op.SW && i.rs2() == RA && call.saved == null) {
            call.savedTooLate = i.zeile();
        }
    }

    /** Last value written to this word by a call that is still open. */
    private Slot top(int word) {
        Slot slot = stack.get(word);
        while (slot != null && slot.owner.closed) {
            slot = slot.below;
        }
        return slot;
    }

    private void load(Instruction i, int word) {
        Slot slot = top(word);
        Call call = current();
        if (slot != null && slot.owner == call) {
            if (slot.overwritten != null) {
                Reason r = overwritten(slot);
                lostValue = lostValue != null ? lostValue
                        : new Reason(r.line(), r.text() + " Zeile " + i.zeile() + " liest danach den falschen Wert.");
                if (insideFunctions) {
                    report(lostValue.line(), lostValue.text());
                }
            }
        } else if (i.rs1() == SP && call.moved != 0) {
            Slot meant = top(word - call.moved);
            if (meant != null && meant.owner == call && insideFunctions) { // strict mode checks sp at the return
                report(call.unbalanced.line(), unbalanced(call) + " Deshalb liest Zeile " + i.zeile()
                        + " nicht den Wert, den Zeile " + meant.line + " gesichert hat.");
            }
        } else if (slot != null) {
            slot.argument = true;
        }
    }

    /** Null if it did not happen. For the strict mode, otherwise part of {@link #hint}. */
    Reason lostValue() {
        return lostValue;
    }

    /** After the instruction at index: the program continues at index next. */
    void after(Instruction i, int index, int next) {
        if (i.op() == Op.JAL || i.op() == Op.JALR) {
            if (i.rd() == RA) {
                open.push(new Call(program.adresse(index + 1), i.zeile(), i.marke() != null ? i.marke() : "einer Funktion", x,
                        insideFunctions && open.size() < MANY_CALLS));
                origin(Origin.CALL, i.zeile());
            }
        } else if (next == index + 1 && open.isEmpty() && functions.contains(next)) {
            enteredAfterLine = i.zeile();
            entered = label(next);
        }
    }

    /** jalr zero, ... to this address (0 ends the program). */
    void jumpBack(Instruction i, int target) {
        if (close(i, target)) {
            int index = program.index(target);
            if (open.isEmpty() && functions.contains(index)) { // the function stands directly after its call
                enteredAfterLine = program.befehle().get(index - 1).zeile();
                entered = label(index);
            }
            return;
        }
        if (i.rs1() != RA || target == current().returnAddress) {
            return; // jump to an address in another register, or the main program ends
        }
        Instruction last = callBefore(target);
        boolean noInstruction = target != 0 && program.index(target) < 0;
        if (last == null && target != 0 && !noInstruction && origin == Origin.OTHER) {
            return; // ra was set on purpose, e.g. la ra, marke
        }
        if (open.isEmpty()) {
            fromMainProgram(i, target, last);
        } else if (insideFunctions) {
            wrongReturn(i, target, last);
        }
    }

    /** Reports the reason first and then what follows from it, at the line of the reason. */
    private void wrongReturn(Instruction i, int target, Instruction last) {
        Call call = current();
        String to;
        if (target == 0) {
            to = "zur Adresse 0 und beendet das Programm, obwohl der Aufruf von " + call.name + " in Zeile " + call.line
                    + " noch offen ist.";
        } else {
            to = (last != null ? "hinter den Aufruf in Zeile " + last.zeile()
                    : "zur Adresse 0x" + CodeRunner.hex8(target)) + " statt "
                    + (call == main ? "das Programm zu beenden." : "hinter den Aufruf von " + call.name + " in Zeile " + call.line + ".");
        }
        Reason reason = reason(i);
        if (reason.line() == i.zeile()) {
            report(i.zeile(), "Der Rücksprung geht hier " + to + " " + reason.text());
        } else {
            report(reason.line(), reason.text() + " Der Rücksprung in Zeile " + i.zeile() + " geht dann " + to);
        }
    }

    /** sp is wrong by so many bytes at the end of the current call: is it the fault of a function called inside it? */
    boolean movedByOthers(int bytes) {
        return movedByOthers(current(), bytes);
    }

    private static boolean movedByOthers(Call call, int bytes) {
        return call.unbalanced != null && bytes == call.moved;
    }

    /** Why ra does not hold the return address of the current call at this return. */
    Reason reason(Instruction ret) {
        Call call = current();
        if (origin == Origin.OTHER) {
            return new Reason(originLine, "Zeile " + originLine + " schreibt einen anderen Wert als die Rücksprungadresse in ra.");
        }
        if (origin == Origin.CALL) {
            return new Reason(ret.zeile(), call.saved != null
                    ? "ra wurde zwar in Zeile " + call.saved.line + " gesichert, aber vor diesem Rücksprung nicht wieder geladen."
                    : "Jeder Aufruf überschreibt ra: Eine Funktion, die selbst eine Funktion aufruft, muss ra vorher auf dem Stack "
                    + "sichern und vor dem Rücksprung wieder laden.");
        }
        if (call.saved == null) {
            return call.savedTooLate > 0
                    ? new Reason(call.savedTooLate, "Zeile " + call.savedTooLate + " sichert ra zu spät: Ein Aufruf davor hat es schon überschrieben.")
                    : new Reason(originLine, "Zeile " + originLine + " lädt ra aus dem Speicher, aber dieser Aufruf hat es dort nicht gesichert.");
        }
        int distance = loadedFrom - call.saved.address;
        if (distance != 0 && distance == call.moved) {
            return new Reason(call.unbalanced.line(), unbalanced(call) + " Deshalb lädt Zeile " + originLine + " ra von der falschen Stelle.");
        }
        if (distance != 0) {
            return new Reason(originLine, "Zeile " + originLine + " lädt ra nicht von der Stelle, an der Zeile " + call.saved.line
                    + " es gesichert hat, sondern " + bytes(distance, "darunter", "darüber") + ".");
        }
        if (call.saved.overwritten != null) {
            return overwritten(call.saved);
        }
        return new Reason(originLine, "Zeile " + originLine + " lädt einen anderen Wert als die Rücksprungadresse in ra.");
    }

    private static String unbalanced(Call call) {
        Unbalanced u = call.unbalanced;
        return "Beim Rücksprung aus " + u.name() + " in Zeile " + u.line() + " steht sp " + bytes(u.bytes(), "tiefer", "höher")
                + " als beim Aufruf.";
    }

    /** Who overwrote the slot, and whose fault it is: one of both used a place it had not reserved. */
    private static Reason overwritten(Slot slot) {
        Overwritten o = slot.overwritten;
        Call writer = o.writer();
        boolean ra = slot == slot.owner.saved;
        String what = ra ? "die Rücksprungadresse" : "den Wert";
        if (writer == slot.owner) {
            return new Reason(o.line(), "Zeile " + o.line() + " überschreibt die Rücksprungadresse, die Zeile " + slot.line + " gesichert hat.");
        }
        String call = "beim Aufruf von " + writer.name + " in Zeile " + writer.line;
        if (slot.address < writer.sp) {
            return new Reason(slot.line, "Zeile " + slot.line + " sichert " + what + " unterhalb von sp, dieser Platz ist nicht reserviert. "
                    + "Zeile " + o.line() + " überschreibt ihn " + call + ".");
        }
        return new Reason(o.line(), "Zeile " + o.line() + " überschreibt " + call + " " + what + ", " + (ra ? "die" : "den")
                + " Zeile " + slot.line + " davor im Stack gesichert hat. Dieser Aufruf hat mit sp "
                + (o.reserved() > 0 ? "nur " + o.reserved() + " Byte reserviert, die Adresse liegt darüber."
                : "keinen eigenen Platz reserviert."));
    }

    private static String bytes(int n, String below, String above) {
        return Math.abs(n) + " Byte " + (n < 0 ? below : above);
    }

    /** Return without an open call: the main program ran into a function or ends with ret after a call. */
    private void fromMainProgram(Instruction i, int target, Instruction last) {
        if (entered != null && last != null) {
            report(enteredAfterLine, "Nach dieser Zeile läuft das Programm ohne Aufruf in die Funktion " + entered
                    + " hinein. Ihr Rücksprung "
                    + "geht dann wieder hinter den Aufruf in Zeile " + last.zeile() + ". Das Hauptprogramm muss vor der Funktion enden, "
                    + "z. B. mit ecall (a7 = 10) oder einem Sprung ans Ende.");
        } else if (origin == Origin.CALL && main.saved == null && last != null) {
            report(i.zeile(), "Der Rücksprung geht hier hinter den Aufruf in Zeile " + last.zeile() + ", statt das Programm zu beenden, "
                    + "denn dieser Aufruf hat ra überschrieben. Das Hauptprogramm z. B. mit ecall (a7 = 10) beenden.");
        } else {
            wrongReturn(i, target, last);
        }
    }

    /** Closes the call that returns to this address and all calls inside it (e.g. left with a jump). */
    private boolean close(Instruction i, int target) {
        int inside = 0;
        for (Call c : open) {
            if (c.returnAddress != target) {
                inside++;
                continue;
            }
            for (int k = 0; k <= inside; k++) {
                Call closed = open.pop();
                closed.closed = true;
                if (closed.registers != null) {
                    current().registers.returned(closed.registers, closed.name, closed.line, x);
                }
            }
            origin(Origin.CALL, c.line);
            int bytes = x[SP] - c.sp;
            if (bytes != 0) {
                Call caller = current();
                caller.moved += bytes;
                if (caller.unbalanced == null) { // passed on by c, or its own fault
                    caller.unbalanced = movedByOthers(c, bytes) ? c.unbalanced : new Unbalanced(c.name, i.zeile(), bytes);
                }
            }
            return true;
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
        if (problem == null) { // only the first problem, the others follow from it
            problemLine = line;
            problem = thisLine(line, text);
        }
    }

    private static String thisLine(int line, String text) {
        String number = "Zeile " + line + " ";
        return text.startsWith(number) ? "Diese Zeile " + text.substring(number.length()) : text;
    }

    /** Hint about the first wrong return, null if there was none. */
    Message hint() {
        return problem == null ? null : Message.hinweis(problemLine, problem);
    }

    /** Error for a jump to an address without an instruction, null if the reason is not known. */
    Message badJump(String text) {
        return problem == null ? null : Message.fehler(problemLine, text + ". Vermutlicher Grund: " + problem);
    }

    /** Error for the step limit with the probable reason, null if there is none. */
    Message stepLimit() {
        if (problem != null) {
            return Message.fehler(problemLine, "Schrittlimit erreicht. Vermutlicher Grund: " + problem);
        }
        if (open.size() >= MANY_CALLS) {
            Call call = open.peek();
            return Message.fehler(call.line, "Schrittlimit erreicht, dabei sind " + open.size() + " Funktionsaufrufe noch offen (zuletzt "
                    + call.name + "). Fehlt der Abbruchfall der Rekursion, oder sollte das ein Sprung mit j sein?");
        }
        return null;
    }
}
