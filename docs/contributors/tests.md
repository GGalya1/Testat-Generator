# Tests

```
mvn test                      # alle
mvn test -Dtest=CpuTest       # eine Klasse
```

| Test | Prüft |
|---|---|
| `CpuTest`, `ControlTest`, `FunctionsTest`, `MemoryTest` | Aufgaben und Lösungen mit vielen Seeds |
| `CodeRunnerTest`, `JavaPythonHintsTest`, `AssemblerHintsTest` | Simulator, C-Interpreter, Fehlermeldungen |
| `CodeRunnerExamplesTest` | die Beispiele in `src/test/resources/runner` |
| `FsmTrainerTest` | „Automat üben“ |
| `TestatCardsTest` | Karten auf der Startseite passen zu Vorlagen und Typen |
| `EncoderLlvmTest` | Befehlskodierung gegen `llvm-mc` (ohne `llvm-mc` übersprungen) |
| `FingerprintTest` | Ausgabe unverändert |

## FingerprintTest

Gleicher Seed muss immer dasselbe Blatt ergeben. Darum vergleicht der Test Prüfsummen der ganzen Ausgabe mit
`src/test/resources/fingerprints.txt`.

Er schlägt fehl? Zwei Möglichkeiten:

- **Du wolltest die Ausgabe nicht ändern:** dann ist es ein Fehler. Die Meldung nennt die betroffenen Typen.
- **Du wolltest sie ändern:** neue Prüfsummen schreiben, im Diff nachsehen und mit committen.
  ```
  mvn test-compile
  java -cp target/classes:target/test-classes de.ro.testat.Fingerprint --write
  ```
  Unter Windows `;` statt `:`. In IntelliJ: `Fingerprint` mit dem Argument `--write` starten.

## Beispiel für den Code-Runner hinzufügen

Datei in `src/test/resources/runner/` anlegen und das von Hand überlegte Ergebnis ans Ende schreiben:

```c
int a = 5;
int b = a / 2;

// ERWARTET: b = 2
```

In Assembler mit `#`. `ERWARTET-STRENG` gilt für den strengen Modus, `ERWARTET-CLI` nur für die Kommandozeile.
Danach die Prüfsummen neu schreiben.

## Webseite

Ob das JavaScript dasselbe ausgibt wie Java, prüft ein eigenes Skript: [website.md](website.md#bauen-und-prüfen).
