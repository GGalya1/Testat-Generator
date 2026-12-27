package de.ro.testat.exercise.functions;

import de.ro.testat.exercise.Exercise;
import de.ro.testat.exercise.Selection;
import de.ro.testat.runner.RiscvParser;
import de.ro.testat.util.JdkRandom;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FunctionsTest {

    /** Every exercise: deterministic, self-check runs (throws otherwise), no solution in the exercise text. */
    @Test
    void allExercisesGenerateDeterministically() {
        for (Exercise e : List.of(new RecursionToAssembler(), new CallToAssembler(), new StackTrace(), new ArrayToAssembler(), new ShiftArithmetic())) {
            for (long seed = 0; seed < 300; seed++) {
                long gemischt = seed * 0x9E3779B97F4A7C15L + 12345; // consecutive seeds give almost the same first random numbers
                Exercise.Part a = e.generate(new Random(gemischt));
                assertEquals(a, e.generate(new Random(gemischt)), e.id() + " seed " + seed);
                assertTrue(!a.aufgabe().contains("Kontrollwert"), e.id());
            }
        }
    }

    /** Every recursion shape with many constants: self-check (C interpreter vs. simulator, strict) runs. */
    @Test
    void recursionAllForms() {
        for (RecursionForms.Form form : RecursionForms.Form.values()) {
            RecursionToAssembler ex = new RecursionToAssembler(form.name().toLowerCase());
            for (long seed = 0; seed < 40; seed++) {
                Exercise.Part p = ex.generate(new Random(seed));
                assertTrue(p.loesung().contains("Kontrollwerte"), form.name());
            }
        }
    }

    /** Every caller shape, and each leaf function at least once. */
    @Test
    void callChainAllForms() {
        Set<CallChain.Leaf> blaetter = new HashSet<>();
        for (CallChain.Caller r : CallChain.Caller.values()) {
            CallToAssembler ex = new CallToAssembler(r.name().toLowerCase());
            for (long seed = 0; seed < 40; seed++) {
                ex.generate(new Random(seed));
                blaetter.add(CallChain.zufall(new Random(seed), List.of(r), List.of(CallChain.Leaf.values())).blatt());
            }
        }
        assertEquals(CallChain.Leaf.values().length, blaetter.size());
    }

    /** Strict mode: relying on a t register after a call is detected. */
    @Test
    void strictModeCatchesCallerSavedMisuse() {
        String prog = "main:\n addi t1, zero, 5\n jal ra, g\n add a0, a0, t1\n addi a7, zero, 10\n ecall\n"
                + "g:\n addi a0, zero, 1\n jalr zero, 0(ra)\n";
        RiscvParser.Program p = RiscvParser.parse(prog);
        assertEquals(6L, (long) de.ro.testat.runner.RiscvMachine.run(p, 1000, Map.of()).ende()[10]);
        int falsch = 0;
        for (long seed = 0; seed < 10; seed++) {
            if (de.ro.testat.runner.RiscvMachine.runStreng(p, 1000, Map.of(), seed).ende()[10] != 6) {
                falsch++;
            }
        }
        assertEquals(10L, (long) falsch);
    }

    /** Listing addresses as in RARS: each instruction 4 bytes, jal return addresses match. */
    @Test
    void stackTraceAddressesMatchParser() {
        Set<String> firstSaved = new HashSet<>();
        for (long seed = 0; seed < 200; seed++) {
            Random r = new Random(seed * 0x9E3779B97F4A7C15L);
            ComposedRecursion f = ComposedRecursion.forStack(r);
            List<String> frame = new ArrayList<>(f.frame());
            JdkRandom.mischen(frame, r);
            firstSaved.add(frame.get(0));
            AsmText t = StackTrace.program(f, frame);
            RiscvParser.Program p = t.programm();
            long befehle = t.zeilen().stream().filter(z -> z.befehl() != null).count();
            assertEquals(befehle, (long) p.befehle().size(), "keine Pseudobefehle, die RARS aufteilt");
            assertTrue(t.listing(true, false).contains("00400000"));
            // one frame per call, without gaps
            List<StackTrace.Entry> st = StackTrace.erwartet(f, frame, 0x7FFF_F000, new int[]{42, 43}, t);
            assertEquals(f.arguments().size() * frame.size(), st.size());
            for (int i = 0; i < st.size(); i++) {
                assertEquals(0x7FFF_F000 - 4 * (i + 1), st.get(i).adresse());
            }
        }
        assertTrue(firstSaved.size() >= 2, "Reihenfolge im Rahmen wechselt: " + firstSaved);
    }

    /** Composed functions: a value always survives the call, and there are many different ones. */
    @Test
    void composedRecursionIsVaried() {
        Set<String> functions = new HashSet<>();
        for (long seed = 0; seed < 300; seed++) {
            ComposedRecursion f = ComposedRecursion.forTranslation(new Random(seed * 0x9E3779B97F4A7C15L));
            assertTrue(!f.saved().isEmpty());
            assertTrue(f.arguments().size() >= 4, f.cCode());
            functions.add(f.cCode().replace(f.name, "f"));
        }
        assertTrue(functions.size() >= 280, "verschiedene Funktionen: " + functions.size());
    }

    /** The condition of a composed loop is sometimes true and sometimes false, and the loop changes something. */
    @Test
    void composedLoopsHaveAnEffect() {
        ArrayToAssembler ex = new ArrayToAssembler("baukasten");
        for (long seed = 0; seed < 500; seed++) {
            Exercise.Part p = ex.generate(new Random(seed * 0x9E3779B97F4A7C15L));
            assertFalse(p.antwort().equals("a0=0"), p.frage());
        }
        int[] a = {0, -3, 5, 9}; // only the 0 is even: result stays 0, as if the loop did nothing
        for (long seed = 0; seed < 500; seed++) {
            ComposedLoop l = ComposedLoop.draw(new Random(seed * 0x9E3779B97F4A7C15L));
            if (l.condition == ComposedLoop.Condition.A_EVEN && !l.action.inMemory() && l.value == ComposedLoop.Value.SCALED) {
                assertFalse(l.hasEffect(a, new int[4], 0));
            }
        }
    }

    @Test
    void arrayFormsAllWork() {
        for (ArrayToAssembler.Form form : ArrayToAssembler.Form.values()) {
            ArrayToAssembler ex = new ArrayToAssembler(form.name().toLowerCase());
            for (long seed = 0; seed < 150; seed++) {
                Exercise.Part p = ex.generate(new Random(seed)); // self-check simulator vs. C interpreter
                assertTrue(p.frage().startsWith(Selection.anzeige(form.name())), p.frage());
            }
        }
    }

    @Test
    void shiftSolutionsForAllConstants() {
        for (int c : ShiftArithmetic.ZWEI_BITS) {
            AsmText t = ShiftArithmetic.mal(c);
            for (int n : ShiftArithmetic.TESTWERTE) {
                assertEquals(n * c, t.run(Map.of(AsmText.reg("a0"), n)).ende()[AsmText.reg("a1")], "n*" + c);
            }
            assertTrue(!t.text().contains("mul"));
        }
        for (int c : ShiftArithmetic.DIFFERENZ) {
            AsmText t = ShiftArithmetic.mal(c);
            for (int n : ShiftArithmetic.TESTWERTE) {
                assertEquals(n * c, t.run(Map.of(AsmText.reg("a0"), n)).ende()[AsmText.reg("a1")], "n*" + c);
            }
        }
        for (int k = 1; k <= 4; k++) {
            AsmText t = ShiftArithmetic.durch(k);
            for (int n = -300; n <= 300; n++) {
                assertEquals(n / (1 << k), t.run(Map.of(AsmText.reg("a0"), n)).ende()[AsmText.reg("a1")], "n/" + (1 << k));
            }
        }
    }
}
