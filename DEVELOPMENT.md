# Testat-Generator Rechnerorganisation – Entwicklung

Der Generator erzeugt zu jedem Seed ein eigenes Testatblatt mit Lösung als ShareLaTeX-Projekt (Zip). Derselbe Java-Code
läuft auf der Kommandozeile (echte Testate) und, nach JavaScript übersetzt, auf der Webseite (Testate zum Üben).

| Ich möchte … | Datei |
|---|---|
| Testate für meine Gruppe erzeugen | [docs/TUTORS.md](docs/TUTORS.md) |
| den Code verstehen, eine Vorlage oder einen Aufgabentyp hinzufügen | diese Datei |
| wissen, wie eine Aufgabe ausgewürfelt und geprüft wird, oder die LaTeX-Vorlage ändern | [docs/EXERCISES.md](docs/EXERCISES.md) |
| die Webseite bauen oder ändern, Semester umstellen | [docs/WEBSITE.md](docs/WEBSITE.md) |
| „Code ausprobieren“ / den Probelauf ändern | [docs/CODE_RUNNER.md](docs/CODE_RUNNER.md) |
| Algorithmen und Literatur nachschlagen | [SOURCES.md](SOURCES.md) |

## Bauen

Voraussetzung: JDK 17 oder neuer, Maven; für die Webseite zusätzlich Node.js.

```
mvn package          # baut target/testat-generator.jar (+ target/testat-generator-runner.jar) und führt die Tests aus
mvn test             # nur Tests
mvn -Pweb package    # zusätzlich die Webseite nach target/site
mvn clean            # löscht target/ (alles darin wird beim nächsten Bauen neu erzeugt)
```

## Ordner

```
├── src/main/java/         Java-Code (Pakete siehe unten)
├── src/main/resources/    feste LaTeX-Dateien (Präambel, Kopf mit Semester)
├── src/test/              Tests; resources/ = Probelauf-Beispiele und erwartete Prüfsummen
├── web/                   die Webseite: HTML, CSS, JavaScript (ohne generator.js, das entsteht aus dem Java-Code)
├── docs/                  Anleitungen zu einzelnen Themen
├── example/              Beispiel für eine .werk-Datei
└── target/                Ergebnis von mvn, nicht im Repository
```

`src/main/java/de/ro/testat/` ist so tief verschachtelt, weil Java für das Paket `de.ro.testat` genau diese Ordner verlangt.
Darin liegt pro Paket ein Ordner.

## Pakete

```
de.ro.testat
├── Main          Kommandozeile
├── web/          WebApi = Schnittstelle für die Webseite (TeaVM), JSON, TestatCards (die vier Testate auf der Startseite)
├── sheet/        ein Blatt zusammenstellen: Testat (Aufgabenkette), Templates (Vorlagen),
│                 Exercises (Liste aller Aufgabentypen), DocumentBuilder (ShareLaTeX-Projekt)
├── exercise/     Exercise (Interface, das jede Aufgabe implementiert), Selection (Parameter lesen)
│   ├── encoding/    Testat 1: asm2bin, bin2asm
│   ├── control/     Testat 1: c2asm, asm2c
│   ├── functions/   Testat 2: rekursion, aufruf, stack, array, shift
│   ├── cpu/         Testat 3: eintakt, mehrtakt, mehrtakt-neu, hazards
│   └── memory/      Testat 4: cache-bits, cache-sim, cache-prog, amat, schreiben, vm
├── fsm/          „Automat üben“ auf der Webseite: prüft Zustände des Mehrtakt-Steuerwerks
├── runner/       „Code ausprobieren“: RISC-V-Simulator und C-Interpreter (eigenes jar); die Aufgaben prüfen damit ihre Lösungen
├── io/           .werk-Datei, Seeds, Zip und Zuordnungsdatei (nur Kommandozeile)
├── latex/        LaTeX-Hilfen und TikZ-Schemata
├── rv/           RISC-V-Befehle: Formate, Kodierung, Zufallsoperanden
└── util/         JdkRandom (gleiche Zufallszahlen auf JVM und im Browser)
```

Abhängigkeiten gehen nur von oben nach unten, Kreise gibt es keine:

```
Main, web  ──►  sheet, fsm  ──►  exercise.*  ──►  latex, runner  ──►  rv, util
```

Ein Blatt entsteht so:

```
Vorlage oder --aufgaben  ──►  Testat  ──►  Exercise.generate(rng) je Aufgabe  ──►  DocumentBuilder  ──►  Zip
(Templates / Exercises)                   (rng aus Seed + Position)               (main.tex, loesungen.tex, …)
```

**Sprache:** Kommentare im Code sind kurz und auf Englisch, Texte für Studierende und Tutor:innen auf Deutsch. Datei-, Paket- und
Klassennamen sind Englisch; Methoden, Felder und Variablen sind zum Teil noch Deutsch. Neue Namen bitte immer auf Englisch.
„Testat“ bleibt als Name der Prüfung stehen, ebenso die Dateien im erzeugten Zip (`loesungen.tex`, `blaetter/`, `zusatz.tex`).

## Neue Vorlage

In `sheet.Templates` eine Kette eintragen:

```java
register("mein-testat", () -> Testat.builder("mein-testat", "Mein Testat")
        .add(new AsmToMachineCode("B,J"))
        .add(new MachineCodeToAsm("R"))
        .build());
```

Jede Aufgabe bekommt einen eigenen, aus Seed und Position abgeleiteten Zufallsgenerator:
Wird z. B. Aufgabe 3 ausgetauscht, bleiben Aufgabe 1 und 2 für dieselbe Matrikelnummer gleich.

## Neuer Aufgabentyp

1. Klasse anlegen, die `exercise.Exercise` implementiert:
   ```java
   public final class CToAssembler implements Exercise {
       public String id() { return "c2asm"; }

       // optional: Pakete/Definitionen, die nur diese Aufgabe braucht
       public List<String> preamble() { return List.of("\\usepackage{tabularx}"); }

       public Part generate(Random rng) {
           // Zufall NUR aus rng ziehen, sonst ist die Aufgabe nicht reproduzierbar
           String titel   = "C $\\rightarrow$ RISC-V";          // "Aufgabe N:" setzt tudaexercise
           String aufgabe = "\\begin{lstlisting}[language=C] ... \\end{lstlisting}";
           String loesung = "\\begin{lstlisting} ... \\end{lstlisting}"; // ohne \begin{solution}
           return new Part(titel, aufgabe, loesung, "Kurzfassung Frage", "Kurzfassung Antwort");
       }
   }
   ```
   `\begin{task}{titel}` und `\begin{solution}` erzeugt der Generator selbst. Teilaufgaben
   gehen wie gewohnt im Aufgabentext: `\begin{subtask}[title={...}] ... \end{subtask}`.
2. In `sheet.Exercises` mit einer Zeile registrieren: Damit gibt es den Typ in `--aufgaben "c2asm:..."` und `--liste`.
3. In `web.TestatCards` die id bei genau einem Testat unter `typen` eintragen (sonst schlägt `TestatCardsTest` fehl):
   Damit steht der Typ auf der Webseite unter „Eigene Auswahl“.
4. Bei Bedarf in Vorlagen mit `.add(new CToAssembler())` verwenden.
5. `Fingerprint --write` starten (siehe [Tests](#tests)); im Diff dürfen nur der neue Typ und der Katalog auftauchen.

Hinweis für LaTeX-Ausgaben: Zahlen immer über `Tex.f(...)` formatieren (Locale.ROOT).
Mit deutschem Locale würde `String.format("%.2f")` ein Komma erzeugen und TikZ-Koordinaten
zerstören.

## Tests

`FingerprintTest` vergleicht bei jedem `mvn test` die Ausgabe aller Vorlagen, Aufgabentypen,
Probelauf-Beispiele und des Katalogs (SHA-256) mit `src/test/resources/fingerprints.txt`: Gleicher Seed
muss dasselbe Blatt ergeben. Ändert man die Ausgabe absichtlich, `de.ro.testat.Fingerprint` mit dem
Argument `--write` starten (in `src/test/java`, IntelliJ: `main`) und die neue Datei mit committen –
im Diff sieht man dann, welche Vorlagen/Typen betroffen sind.

Jedes Probelauf-Beispiel in `src/test/resources/runner` nennt am Ende sein erwartetes Ergebnis
(`# ERWARTET: ...` bzw. `// ERWARTET: ...`, dazu `ERWARTET-CLI`/`ERWARTET-STRENG`); `CodeRunnerExamplesTest`
prüft das. Neues Beispiel: Ergebnis von Hand überlegen und eintragen.

`EncoderLlvmTest` vergleicht die Kodierung von ~2200 zufälligen Befehlen mit `llvm-mc`
(LLVM-Assembler). Ist `llvm-mc` nicht installiert, wird der Test übersprungen.

Die Webseite prüft zusätzlich, ob das JavaScript dasselbe ausgibt wie die JVM (siehe [docs/WEBSITE.md](docs/WEBSITE.md)).

## Quellen

Auf welchen Lehrbüchern, Spezifikationen und Algorithmen die Klassen beruhen, steht in
[SOURCES.md](SOURCES.md). Im Javadoc verweist eine Zeile `Sources: [Kürzel] ... See SOURCES.md.` darauf.
Neue Klasse mit bekanntem Verfahren: diese Zeile ergänzen und in `SOURCES.md` eintragen.

## Nicht ins Repository

`.werk`-Dateien (Schlüssel + Matrikelnummern), erzeugte Zips und Zuordnungsdateien
(siehe `.gitignore`).
