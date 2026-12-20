package de.ro.testat.runner;

import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Supplier;

/**
 * Runs C programs in a reused thread with a large stack (deep recursion, up to 2000 calls). JVM only;
 * in the browser the interpreter runs directly.
 *
 * <p>Sources: [JavaThread]. See SOURCES.md.
 */
public final class LargeStack implements CInterpreter.Execution {

    private static final ExecutorService THREAD = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(null, r, "c-probelauf", 512L << 20);
        t.setDaemon(true);
        return t;
    });

    private LargeStack() {
    }

    /** Switches the C interpreter to the large-stack thread. */
    public static void aktivieren() {
        CInterpreter.setAusfuehrung(new LargeStack());
    }

    @Override
    public CInterpreter.Result ausfuehren(Supplier<CInterpreter.Result> lauf) {
        try {
            return THREAD.submit(lauf::get).get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("unterbrochen", e);
        } catch (ExecutionException e) {
            if (e.getCause() instanceof RuntimeException re) {
                throw re;
            }
            throw new IllegalStateException("Interner Fehler im C-Interpreter: " + e.getCause(), e.getCause());
        }
    }
}
