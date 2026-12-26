package de.ro.testat.runner;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Explanations for typical mistakes in RISC-V assembly: ARM and MIPS instructions, registers and notation, typos.
 * Only the texts, {@link RiscvParser} finds the place. Methods return null if there is nothing special to say.
 *
 * <p>Sources: [RV-ASM], [Becker19]. See SOURCES.md.
 */
final class AssemblerHints {

    /** All instructions of {@link RiscvParser}, for "meinten Sie ...?". */
    static final List<String> INSTRUCTIONS = List.of("add", "sub", "and", "or", "xor", "sll", "srl", "sra", "slt", "sltu",
            "mul", "mulh", "mulhu", "mulhsu", "div", "divu", "rem", "remu", "addi", "andi", "ori", "xori", "slti", "sltiu",
            "slli", "srli", "srai", "lui", "auipc", "lb", "lh", "lw", "lbu", "lhu", "sb", "sh", "sw", "beq", "bne", "blt",
            "bge", "bltu", "bgeu", "bgt", "ble", "bgtu", "bleu", "beqz", "bnez", "bltz", "bgez", "bgtz", "blez", "jal", "j",
            "call", "tail", "jalr", "jr", "ret", "li", "la", "mv", "not", "neg", "seqz", "snez", "sltz", "sgtz", "nop", "ecall");

    private AssemblerHints() {
    }

    /** Why the instruction does not exist. next = word after it, null if there is none. */
    static String instruction(String name, String next) {
        String known = otherArchitecture(name);
        if (known != null) {
            return known;
        }
        String similar = similar(name, next == null ? List.of("ret", "nop", "ecall") : INSTRUCTIONS);
        if (similar != null) {
            return "meinten Sie '" + similar + "'?";
        }
        boolean label = name.matches("[a-z_]\\w*") && (next == null || INSTRUCTIONS.contains(next.toLowerCase(Locale.ROOT)));
        return label ? "soll das eine Marke sein? Dann fehlt der Doppelpunkt: " + name + ":" : null;
    }

    /** Instruction with one typo: rather swapped letters (bqe) or a missing one (adi) than a wrong one. */
    private static String similar(String name, List<String> candidates) {
        String best = null;
        int bestRank = 3;
        for (String s : candidates) {
            if (name.length() < 3 || CParser.abstand(name, s) != 1) {
                continue;
            }
            int rank = sameLetters(name, s) ? 0 : s.length() > name.length() ? 1 : 2;
            if (rank < bestRank) {
                best = s;
                bestRank = rank;
            }
        }
        return best;
    }

    private static boolean sameLetters(String a, String b) {
        char[] x = a.toCharArray();
        char[] y = b.toCharArray();
        Arrays.sort(x);
        Arrays.sort(y);
        return Arrays.equals(x, y);
    }

    /** RISC-V way for an ARM or MIPS instruction. */
    private static String otherArchitecture(String name) {
        return switch (name) {
            case "mov", "movs", "movw", "movt" -> "eine Zahl lädt man mit li t0, 5, ein Register kopiert man mit mv t0, t1";
            case "move" -> "ein Register kopiert man mit mv t0, t1";
            case "mvn" -> "das bitweise Nicht heißt not";
            case "ldr" -> "aus dem Speicher lädt man mit lw t0, 4(sp), eine Adresse mit la t0, marke";
            case "ldrb" -> "ein Byte lädt man mit lbu t0, 0(t1)";
            case "ldrsb" -> "ein Byte mit Vorzeichen lädt man mit lb t0, 0(t1)";
            case "ldrh" -> "ein Halbwort lädt man mit lhu t0, 0(t1)";
            case "ldrsh" -> "ein Halbwort mit Vorzeichen lädt man mit lh t0, 0(t1)";
            case "str" -> "in den Speicher schreibt man mit sw t0, 4(sp)";
            case "strb" -> "ein Byte speichert man mit sb t0, 0(t1)";
            case "strh" -> "ein Halbwort speichert man mit sh t0, 0(t1)";
            case "push", "pop", "ldm", "ldmia", "ldmfd", "stm", "stmia", "stmdb", "stmfd" ->
                    "den Stack verwaltet man selbst: addi sp, sp, -4 und jedes Register einzeln mit sw oder lw";
            case "cmp", "cmn", "tst", "teq" ->
                    "es gibt keine Flags. Vergleich und Sprung sind ein Befehl, z. B. beq t0, t1, marke oder blt t0, t1, marke";
            case "adds", "subs" -> "es gibt keine Flags. Ohne s schreiben, die Bedingung prüft der Sprungbefehl";
            case "b", "jmp" -> "ein Sprung ohne Bedingung heißt j marke";
            case "bl" -> "eine Funktion ruft man mit jal ra, marke oder call marke auf";
            case "blx" -> "eine Funktion mit der Adresse im Register ruft man mit jalr ra, 0(t0) auf";
            case "bx" -> "zurück aus einer Funktion geht es mit ret oder jalr zero, 0(ra)";
            case "bhi" -> "größer ohne Vorzeichen heißt bgtu";
            case "bhs", "bcs" -> "größer oder gleich ohne Vorzeichen heißt bgeu";
            case "blo", "bcc" -> "kleiner ohne Vorzeichen heißt bltu";
            case "bls" -> "kleiner oder gleich ohne Vorzeichen heißt bleu";
            case "bmi" -> "kleiner als 0 prüft man mit bltz t0, marke";
            case "bpl" -> "größer oder gleich 0 prüft man mit bgez t0, marke";
            case "lsl" -> shift("nach links", "slli t0, t1, 2", "sll");
            case "lsr" -> shift("nach rechts ohne Vorzeichen", "srli t0, t1, 2", "srl");
            case "asr" -> shift("nach rechts mit Vorzeichen", "srai t0, t1, 2", "sra");
            case "ror", "rol" -> "Rotieren setzt man aus slli, srli und or zusammen";
            case "eor" -> "das bitweise exklusive Oder heißt xor";
            case "orr" -> "das bitweise Oder heißt or";
            case "bic" -> "Bits löscht man mit not und and";
            case "rsb" -> "sub mit vertauschten Operanden verwenden";
            case "mla", "madd" -> "Multiplizieren und Addieren sind zwei Befehle: mul und add";
            case "sdiv" -> "die Division mit Vorzeichen heißt div";
            case "udiv" -> "die Division ohne Vorzeichen heißt divu";
            case "svc", "swi", "syscall" -> "der Systemaufruf heißt ecall";
            case "subi", "subiu" -> "eine Zahl zieht man mit addi und negativem Wert ab: addi t0, t0, -1";
            case "muli", "divi", "remi" -> "die Zahl zuerst mit li in ein Register laden, dann " + name.substring(0, 3) + " verwenden";
            case "addu", "subu" -> "ohne u schreiben, das Ergebnis ist dasselbe";
            case "addiu" -> "der Befehl heißt addi";
            case "mflo", "mfhi" -> "mul, div und rem schreiben das Ergebnis direkt in ein Register";
            default -> null;
        };
    }

    private static String shift(String direction, String immediate, String register) {
        return "Schieben " + direction + " um eine feste Zahl: " + immediate + ", um den Wert eines Registers: " + register;
    }

    /** Why the register does not exist. */
    static String register(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        if (n.startsWith("$") || n.startsWith("%")) {
            return "Registernamen stehen ohne '" + n.charAt(0) + "'";
        }
        if (n.equals("lr")) {
            return "das Register für die Rücksprungadresse heißt ra";
        }
        if (n.equals("pc")) {
            return "den pc ändern nur Sprungbefehle, z. B. j marke oder ret";
        }
        if (n.length() < 2 || !n.substring(1).matches("\\d+")) {
            return null;
        }
        return switch (n.charAt(0)) {
            case 'r' -> "die Register heißen hier x0-x31 oder zero, ra, sp, t0-t6, s0-s11, a0-a7";
            case 'x' -> "es gibt x0-x31";
            case 't' -> "es gibt t0-t6";
            case 's' -> "es gibt s0-s11";
            case 'a' -> "es gibt a0-a7";
            case 'v' -> "Rückgabewerte stehen in a0 und a1";
            default -> null;
        };
    }

    /** sw 0(sp), t0 */
    static String swappedOperands(String instruction, String register, String memory) {
        return "Die Operanden sind vertauscht - bei " + instruction + " steht zuerst das Register, dann der Speicher: "
                + instruction + " " + register + ", " + memory;
    }

    /** 4[t1] or [t1, 4] */
    static String squareBrackets() {
        return "Eckige Klammern gibt es hier nicht - eine Speicheradresse schreibt man als offset(register), z. B. 4(t1)";
    }

    /** t1(4) or t0(t1); offset is a register. */
    static String registerAsOffset(String offset, String inParentheses) {
        return inParentheses.matches("\\d+")
                ? "Offset und Register sind vertauscht - die Zahl steht vor der Klammer: " + inParentheses + "(" + offset + ")"
                : "Der Offset vor der Klammer muss eine Zahl sein, kein Register - die Adresse vorher mit add berechnen";
    }

    /** addi t0, t0, #1 */
    static String numberAfterHash() {
        return "'#' beginnt einen Kommentar, Zahlen stehen ohne '#'";
    }

    /** addi s2, s2, 0x987: bits = 0x800 to 0xFFF, negative as a 12-bit immediate. */
    static String signBit(String number, int bits) {
        int negative = bits - 0x1000;
        return number + " wäre als 12-Bit-Immediate negativ, denn das oberste Bit ist das Vorzeichen (erlaubt: -2048 .. 2047). "
                + "Sind diese 12 Bit gemeint, z. B. nach lui, " + negative + " schreiben; den Wert " + bits
                + " dagegen mit li in ein Register laden";
    }

    /** Character that is not part of an instruction. */
    static String character(char c) {
        return switch (c) {
            case ';' -> "';' gibt es in Assembler nicht - in jeder Zeile steht ein Befehl, Kommentare beginnen mit #";
            case '@' -> "Kommentare beginnen mit #, nicht mit '@'";
            default -> null;
        };
    }
}
