package de.ro.testat.runner;

import de.ro.testat.runner.RiscvParser.Instruction;

/**
 * What one call did with each register, to notice a value that got lost in another call: the caller set t0, the function
 * used t0 for itself, the caller reads t0 again.
 *
 * <p>Passing a value in any register on purpose is not a loss: the function reads it first (argument), or writes it
 * and does not use it again (result). See {@link CallTracker}.
 *
 * <p>Sources: [RV-psABI]. See SOURCES.md.
 */
final class RegisterUse {

    /** A function called in line callLine wrote its own value in this line. */
    record Lost(String function, int callLine, int line) {
    }

    private static final int[] NONE = {};

    private static final byte UNTOUCHED = 0;
    /** Read before the first write: the value came from outside. */
    private static final byte INPUT = 1;
    private static final byte WRITTEN = 2;
    /** Written and then read again by the same call. */
    private static final byte USED = 3;

    /** Registers at the call. */
    private final int[] before;
    private final byte[] state = new byte[32];
    private final int[] writtenInLine = new int[32];
    private final Lost[] lost = new Lost[32];

    RegisterUse(int[] registers) {
        before = registers.clone();
    }

    /** t0-t6, s0-s11 and a1-a7; a0 is the return value. */
    static boolean watched(int r) {
        return r >= 5 && r != 10;
    }

    /** Registers read by the instruction (ecall: only a7). */
    static int[] read(Instruction i) {
        return switch (i.op()) {
            case LUI, AUIPC, JAL, LI, LA -> NONE;
            case ECALL -> new int[]{17};
            case ADDI, ANDI, ORI, XORI, SLTI, SLTIU, SLLI, SRLI, SRAI, LB, LH, LW, LBU, LHU, JALR -> new int[]{i.rs1()};
            default -> new int[]{i.rs1(), i.rs2()};
        };
    }

    /** sw t0, 0(sp) only saves the register r on the stack, that is not a use of its value. */
    static boolean saves(Instruction i, int r) {
        return i.op() == RiscvParser.Op.SW && r == i.rs2() && i.rs1() == 2;
    }

    /** Register written by the instruction, 0 = none. */
    static int written(Instruction i) {
        return switch (i.op()) {
            case SB, SH, SW, BEQ, BNE, BLT, BGE, BLTU, BGEU, ECALL -> 0;
            default -> i.rd();
        };
    }

    /** The register is read. Returns who overwrote its value since this call last set it, null = nobody. */
    Lost read(int r) {
        state[r] = state[r] == UNTOUCHED ? INPUT : state[r] == WRITTEN ? USED : state[r];
        return lost[r];
    }

    /** The register is saved on the stack ({@link #saves}). */
    Lost save(int r) {
        return lost[r];
    }

    /** restore = loaded from the stack at the end: no result, even if it is the wrong value. */
    void write(int r, int line, boolean restore) {
        state[r] = state[r] == INPUT || state[r] == USED && restore ? state[r] : WRITTEN;
        writtenInLine[r] = line;
        lost[r] = null;
    }

    /** A function called by this call in callLine has returned; now = registers after it. */
    void returned(RegisterUse inner, String function, int callLine, int[] now) {
        for (int r = 5; r < 32; r++) {
            if (!watched(r) || inner.before[r] == now[r]) {
                continue; // not changed or restored
            }
            if (inner.state[r] == USED && state[r] != UNTOUCHED) {
                lost[r] = new Lost(function, callLine, inner.writtenInLine[r]);
            } else if (inner.state[r] != UNTOUCHED) {
                lost[r] = null;
            }
            if (state[r] == UNTOUCHED || state[r] == WRITTEN) {
                state[r] = inner.state[r] == INPUT && state[r] == WRITTEN ? USED : inner.state[r];
            }
            writtenInLine[r] = inner.writtenInLine[r];
        }
    }
}
