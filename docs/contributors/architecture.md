# Aufbau

Derselbe Java-Code läuft auf der Kommandozeile (echte Testate) und, nach JavaScript übersetzt, im Browser (zum Üben).

## So entsteht ein Blatt

```
Vorlage "grundlagen"  ──►  Testat  ──►  Exercise.generate(rng)  ──►  DocumentBuilder  ──►  ZIP
 (Templates)               (Liste       (Text + Lösung,             (main.tex,
                            von          einmal je Aufgabe)          loesungen.tex, …)
                            Aufgaben)
```

- **Gleicher Seed, gleiches Blatt.** Jede Aufgabe bekommt einen eigenen Zufallsgenerator aus Seed und Position.
  Tauscht man Aufgabe 3 aus, bleiben Aufgabe 1 und 2 gleich.
- **Lösungen werden berechnet und kontrolliert.** Zum Beispiel läuft die Musterlösung im Simulator, und das Ergebnis muss
  zum C-Interpreter passen. Sonst bricht der Generator ab.

## Pakete

Alles unter `src/main/java/de/ro/testat/`:

| Paket | Inhalt |
|---|---|
| `Main` | Kommandozeile |
| `web` | `WebApi`: Schnittstelle für die Webseite; `TestatCards`: die vier Testate auf der Startseite |
| `sheet` | `Templates` (Vorlagen), `Exercises` (alle Aufgabentypen), `Testat`, `DocumentBuilder` |
| `exercise` | `Exercise` (Interface jeder Aufgabe), `Selection` (Parameter lesen) |
| `exercise.encoding`, `.control` | Testat 1 |
| `exercise.functions` | Testat 2 |
| `exercise.cpu` | Testat 3 |
| `exercise.memory` | Testat 4 |
| `fsm` | Seite „Automat üben“ |
| `runner` | Seite „Code ausprobieren“: RISC-V-Simulator, C-Interpreter |
| `io` | `.werk`-Datei, Seeds, ZIP, CSV (nur Kommandozeile) |
| `latex`, `rv`, `util` | LaTeX-Hilfen, RISC-V-Kodierung, Zufallszahlen |

Abhängigkeiten gehen nur in eine Richtung:

```
Main, web  ──►  sheet, fsm  ──►  exercise.*  ──►  latex, runner  ──►  rv, util
```

## Wo ändere ich was?

| Ich möchte … | Datei |
|---|---|
| den Text einer Aufgabe ändern | die Klasse der Aufgabe, zu finden über `sheet/Exercises.java` |
| Name und Beschreibung in „Eigene Auswahl“ ändern | `sheet/Exercises.java` |
| eine Karte auf der Startseite ändern | `web/TestatCards.java` |
| eine Fehlermeldung für C-Code ändern | `runner/CParser.java` (Syntax), `CChecker.java` (Namen, Typen), `CInterpreter.java` (Laufzeit), `JavaPythonHints.java` (Texte für Java/Python) |
| eine Fehlermeldung für Assembler ändern | `runner/RiscvParser.java` (Syntax), `AssemblerHints.java` (Texte für typische Fehler), `RiscvMachine.java` (Laufzeit), `CallTracker.java` (falscher Rücksprung) |
| Semester oder Autor:innen ändern | [new-semester.md](new-semester.md) |
