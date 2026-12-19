package de.ro.testat.exercise.encoding;

/**
 * "Berechnen Sie den Maschinencode fuer den Befehl ..."
 *
 * <pre>
 *   new AsmToMachineCode()          // any RV32I instruction
 *   new AsmToMachineCode("B,J")     // branches and jumps only
 *   new AsmToMachineCode("sw")      // exactly sw
 * </pre>
 */
public final class AsmToMachineCode extends EncodingExercise {

    public AsmToMachineCode() {
        this("zufall");
    }

    public AsmToMachineCode(String auswahl) {
        super(Direction.ASM2BIN, auswahl);
    }

    @Override
    public String id() {
        return "asm2bin";
    }
}
