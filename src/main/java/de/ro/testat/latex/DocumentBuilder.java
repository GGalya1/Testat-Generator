package de.ro.testat.latex;

import de.ro.testat.exercise.Exercise;
import de.ro.testat.testat.Testat;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static de.ro.testat.latex.Tex.f;

/**
 * Builds the ShareLaTeX project on the TU class {@code tudaexercise}. main.tex (sheets) and loesungen.tex
 * (with solutions) include the same sheets; only the class option {@code solution} differs.
 *
 * <p>Sources: [TUDa-CI], [PGF], [Listings]. See QUELLEN.md.
 */
public final class DocumentBuilder {

    /** One student with their exercises. */
    public record Entry(String matrikel, long seed, List<Exercise.Part> parts) {
    }

    /** Static files copied unchanged into the project. */
    private static final List<String> RESOURCES = List.of("praeambel.tex", "kopf.tex", "riscv.tex");

    /**
     * Class options as in the TU template; LOESUNG = true/false.
     * No String.format: the "%%" in it confuses the TeaVM formatter.
     */
    private static final String DOCUMENTCLASS = """
            \\documentclass[
                german,
                points=true,% fuer die Aktivierung der Punktereferenzen, funktioniert nicht fuer TeX Versionen vor 2020
                match-task-subtask-syntax,
                accentcolor=TUDa-2b,
                textaccentcolor=TUDa-2b,
                identbarcolor=TUDa-2b,
                solution=LOESUNG
            ]{tudaexercise}
            """;

    private static final String HINWEIS =
            "\\textit{Hinweis:} Zur Hilfe k\\\"onnen Sie das ausgeteilte \\\"Ubersichtsblatt verwenden.\\par\\medskip";

    private DocumentBuilder() {
    }

    /** Returns path in zip -&gt; file content. */
    public static Map<String, String> build(Testat testat, String werkName, List<Entry> entries) {
        return build(testat, werkName, entries, DocumentBuilder::resource);
    }

    /** Names of the static files (praeambel.tex, ...) that {@code ressourcen} must provide. */
    public static List<String> resourceNames() {
        return RESOURCES;
    }

    /**
     * Like {@link #build(Testat, String, List)}, but static files come from {@code ressourcen} instead of the
     * classpath (the browser has no getResourceAsStream).
     */
    public static Map<String, String> build(Testat testat, String werkName, List<Entry> entries,
                                            java.util.function.Function<String, String> ressourcen) {
        Map<String, String> files = new LinkedHashMap<>();
        for (String r : RESOURCES) {
            files.put(r, ressourcen.apply(r));
        }
        files.put("zusatz.tex", zusatz(testat));

        StringBuilder body = new StringBuilder();
        for (int i = 0; i < entries.size(); i++) {
            Entry e = entries.get(i);
            if (i > 0) {
                body.append("\\clearpage\n");
            }
            body.append("\\input{blaetter/").append(e.matrikel()).append("}\n");
            files.put("blaetter/" + e.matrikel() + ".tex", blatt(testat, e));
        }
        // title and file name may come from the user: no line breaks inside the comment
        String comment = "% " + einzeilig(testat.title()) + " (" + einzeilig(werkName) + "), Vorlage: " + testat.id() + "\n";
        files.put("main.tex", comment + "% Aufgabenblaetter zum Drucken\n" + document(false, body));
        files.put("loesungen.tex", comment + "% Loesungen fuer Tutor:innen\n" + document(true, body));
        return files;
    }

    private static String document(boolean solution, CharSequence body) {
        return DOCUMENTCLASS.replace("LOESUNG", Boolean.toString(solution)) + "\\input{praeambel}\n\n\\begin{document}\n" + body + "\\end{document}\n";
    }

    /** One sheet: title box with matriculation number, then the exercises. */
    static String blatt(Testat testat, Entry e) {
        StringBuilder L = new StringBuilder();
        L.append("% Matrikelnummer ").append(e.matrikel()).append(f(", Seed %016x\n", e.seed()));
        L.append("\\title[\\TestatKurztitel]{").append(Tex.text(testat.title())).append("}\n");
        L.append("\\subtitle{Matrikelnummer: \\texttt{").append(e.matrikel()).append('}')
                .append(f("\\IfSolutionT{\\quad Seed: \\texttt{%016x}}}\n", e.seed()));
        L.append("\\author{\\TestatAutoren}\n");
        L.append("\\term{\\TestatSemester}\n");
        L.append("\\setcounter{task}{0}\n");
        L.append("\\BlattTitel\n");
        L.append("\\IfSolutionF{").append(HINWEIS).append("}\n\n");

        List<Exercise.Part> parts = e.parts();
        for (int i = 0; i < parts.size(); i++) {
            Exercise.Part p = parts.get(i);
            if (i > 0) {
                L.append("\\IfSolutionT{\\clearpage}\n"); // in the solution document each exercise on its own page
            }
            L.append("\\begin{task}{").append(p.titel()).append("}\n");
            L.append(p.aufgabe());
            L.append("\\begin{solution}\n").append(p.loesung()).append("\\end{solution}\n");
            L.append("\\end{task}\n\n");
        }
        return L.toString();
    }

    private static String einzeilig(String s) {
        return s.replace('\r', ' ').replace('\n', ' ');
    }

    private static String zusatz(Testat testat) {
        StringBuilder sb = new StringBuilder("% Vom Generator erzeugt: Pakete und Definitionen fuer die Aufgaben\n");
        sb.append("% dieses Testats (").append(testat.describe()).append(")\n");
        for (String line : testat.preamble()) {
            sb.append(line).append('\n');
        }
        return sb.toString();
    }

    private static String resource(String name) {
        try (InputStream in = DocumentBuilder.class.getResourceAsStream("/latex/" + name)) {
            if (in == null) {
                throw new IllegalStateException("Ressource fehlt: latex/" + name);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }
}
