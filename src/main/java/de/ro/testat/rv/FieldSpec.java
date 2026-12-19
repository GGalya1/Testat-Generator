package de.ro.testat.rv;

/**
 * A field in the 32-bit instruction word.
 *
 * @param name  opcode, funct3, funct7, rd, rs1, rs2, shamt or imm
 * @param hi    highest bit in the instruction word
 * @param lo    lowest bit in the instruction word
 * @param immHi for imm fields: highest immediate bit stored here (otherwise -1)
 * @param immLo for imm fields: lowest immediate bit stored here (otherwise -1)
 */
public record FieldSpec(String name, int hi, int lo, int immHi, int immLo) {

    public static FieldSpec of(String name, int hi, int lo) {
        return new FieldSpec(name, hi, lo, -1, -1);
    }

    public static FieldSpec imm(int hi, int lo, int immHi, int immLo) {
        return new FieldSpec("imm", hi, lo, immHi, immLo);
    }

    public boolean isImm() {
        return "imm".equals(name);
    }

    public int width() {
        return hi - lo + 1;
    }

    /** Label, e.g. "rs1" or "imm[10:5]". */
    public String label() {
        if (!isImm()) {
            return name;
        }
        return immHi == immLo ? "imm[" + immHi + "]" : "imm[" + immHi + ":" + immLo + "]";
    }
}
