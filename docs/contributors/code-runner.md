# Code-Runner (`runner`)

Führt Code von Studierenden aus und meldet Fehler, bewertet aber nicht. Bedienung: [für Studierende](../students/code-runner.md).

```
Assembler:  RiscvParser ───────────────► RiscvMachine ──┐
C:          CParser ──► CChecker ──────► CInterpreter ──┴──► Report ──► Text (Kommandozeile) oder JSON (Webseite)
```

| Klasse | Aufgabe |
|---|---|
| `CodeRunner` | Einstieg, erkennt die Sprache |
| `CParser` | Syntax; hört beim ersten Fehler auf |
| `CChecker` | Namen, Argumente, `int` oder Array: vor dem Start, auch in Zweigen und Funktionen, die nie laufen |
| `CInterpreter` | führt aus; meldet nur, was von den Werten abhängt (Division durch 0, Index, Endlosschleife) |
| `PrintfFormat` | zerlegt das Format von `printf` für Prüfung und Ausgabe |
| `CallingConvention` | Aufrufkonvention im strengen Modus |
| `JavaPythonHints` | Erklärungen für Gewohnheiten aus Java und Python |
| `Message`, `Report` | Meldung mit Zeile und Spalte, Ergebnis eines Laufs |

Die Aufgaben prüfen mit denselben Klassen ihre Musterlösungen.

## Neue Fehlererklärung

Beispiel: Jemand schreibt `null`. Der Text gehört in `JavaPythonHints`:

```java
case "null", "None", "NULL" -> "eine int-Variable hat in C immer eine Zahl als Wert (z. B. 0 oder -1)";
```

Dazu ein Test in `JavaPythonHintsTest`:

```java
error("int x = None;", 1, "immer eine Zahl");
```

Ein Wort darf nur dort besonders sein, wo es in C ein Fehler wäre. Eine Variable darf weiter `in` oder `len` heißen;
das sichert der Test `noFalseAlarm`.

## Verhalten

- **C:** Bei einem Syntaxfehler wird nur der erste im Text gemeldet, sonst alle, die `CChecker` findet.
  Ausnahme: zu viele Werte für ein Array (`int a[2] = {1, 2, 3};`) haben Vorrang vor einem Syntaxfehler weiter unten.
  **Assembler:** alle auf einmal.
- Anders als in echtem C geht eine Variable ohne Deklaration, wenn ihr irgendwo in der Funktion oder auf der obersten Ebene mit `=` ein
  Wert zugewiesen wird (die Aufgaben zeigen Code ohne Deklarationen).
  Dazu kommt ein Hinweis, auch für Zweige, die nicht laufen.
- Eine lokale Variable darf wie eine Funktion heißen. Sie verdeckt die Funktion, ein Aufruf ist dort ein Fehler.
- Derselbe Hinweis erscheint je Zeile nur einmal, auch in einer Schleife.
- Division durch 0 ist in C ein Fehler; in Assembler liefert sie den Wert der RISC-V-Spezifikation und einen Hinweis.

| Grenze | Wert |
|---|---|
| Schritte | 100 000 Assembler, 1 000 000 C |
| C-Aufrufe ineinander | 500 im Browser, 2000 auf der Kommandozeile |
| Elemente aller C-Arrays | 50 Millionen |
| Ausgabe | 500 Zeilen oder 20 000 Zeichen |
| gezeigte Speicherwörter | 256 |

## Strenger Modus

`--streng` meldet, wenn eine Funktion `sp` oder `s0`–`s11` verändert zurückgibt, `ra` nicht gesichert ist oder jemand nach einem
Aufruf `t`-Register und `a1`–`a7` weiterverwendet. Die Werte am Ende bleiben gleich.

Nicht verwechseln mit `RiscvMachine.runStreng`: Das überschreibt diese Register mit Zufallswerten und
[prüft die Musterlösungen](exercises/functions.md#strenge-kontrolle).
