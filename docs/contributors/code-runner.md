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
| `CallTracker` | erklärt den ersten Rücksprung an eine falsche Stelle und Werte, die eine Funktion überschreibt, siehe [unten](#falscher-rücksprung) |
| `RegisterUse` | welche Register ein Aufruf liest und schreibt, für `CallTracker` |
| `AssemblerHints` | Texte für typische Fehler in Assembler, z. B. Befehle aus ARM und MIPS |
| `ForeignSyntax` | findet Java- und Python-Schreibweisen in den Tokens; `CParser` fragt dort nach |
| `JavaPythonHints` | Texte der Erklärungen für Gewohnheiten aus Java und Python |
| `PastedCharacters` | Zeichen aus PDF, Word und Folien, die nur richtig aussehen; für beide Parser |
| `Message`, `Report` | Meldung mit Zeile und Spalte, Ergebnis eines Laufs |

Die Aufgaben prüfen mit denselben Klassen ihre Musterlösungen.

## Neue Fehlererklärung

Beispiel: Jemand schreibt `null`. Der Text gehört in `JavaPythonHints`:

```java
case "null", "None", "NULL" -> "eine int-Variable hat in C immer eine Zahl als Wert (z. B. 0 oder -1)";
```

Die Stelle im Code findet eine von drei Klassen:

- `ForeignSyntax`, wenn man sie an den Tokens erkennt (`int[] a`, `for x in a`, `x // 2`). `CParser` ruft die Methode dort auf, wo es
  sonst eine unklare Meldung gäbe.
- `CParser`, wenn ein einzelnes Zeichen genügt (`:` nach `if (...)`) oder der gelesene Ausdruck nötig ist (`a, b = b, a`, `arr.length`).
- `CChecker`, wenn es um Namen geht (`None`, `len(a)`).

Dazu ein Test in `JavaPythonHintsTest`:

```java
error("int x = None;", 1, "immer eine Zahl");
```

Für Assembler gehört der Text in `AssemblerHints` und der Test in `AssemblerHintsTest`; die Stelle findet `RiscvParser`.

Ein Wort darf nur dort besonders sein, wo es in C ein Fehler wäre. Eine Variable darf weiter `in` oder `len` heißen;
das sichert der Test `noFalseAlarm`.

## Verhalten

- **C:** Bei einem Syntaxfehler wird nur der erste im Text gemeldet, sonst alle, die `CChecker` findet.
  Ausnahme: zu viele Werte für ein Array (`int a[2] = {1, 2, 3};`) haben Vorrang vor einem Syntaxfehler weiter unten.
  **Assembler:** alle auf einmal.
- Anders als in echtem C geht eine Variable ohne Deklaration, wenn ihr irgendwo in der Funktion oder auf der obersten Ebene mit `=` ein
  Wert zugewiesen wird (die Aufgaben zeigen Code ohne Deklarationen).
  Dazu kommt ein Hinweis, auch für Zweige, die nicht laufen.
- Das Komma ist in C auch ein Operator (`i = 0, j = 9`). Er gilt nur, wenn der Teil davor etwas bewirkt (Zuweisung, `++`, Aufruf).
  Sonst ist das Komma ein Fehler und bekommt eine eigene Erklärung (`a, b = b, a`, `x > 3, y > 4`).
- Eine lokale Variable darf wie eine Funktion heißen. Sie verdeckt die Funktion, ein Aufruf ist dort ein Fehler.
- Derselbe Hinweis erscheint je Zeile nur einmal, auch in einer Schleife.
- Ein Assembler-Programm beginnt in der ersten Zeile. Nur wenn `main` von dort nicht erreichbar ist (darüber steht eine Funktion),
  beginnt es bei `main` (`RiscvParser#start`). Fehlt `main` und oben steht eine Funktion, kommt ein Hinweis.
- 12-Bit-Immediates wie in LLVM: `0xFFFFF987` geht, `0x987` ist ein Fehler, denn der Befehl würde mit -1657 rechnen.
- Division durch 0 ist in C ein Fehler; in Assembler liefert sie den Wert der RISC-V-Spezifikation und einen Hinweis.

| Grenze | Wert |
|---|---|
| Schritte | 100 000 Assembler, 1 000 000 C |
| C-Aufrufe ineinander | 500 im Browser, 2000 auf der Kommandozeile |
| Elemente aller C-Arrays | 50 Millionen |
| Ausgabe | 500 Zeilen oder 20 000 Zeichen |
| gezeigte Speicherwörter | 256 |

## Falscher Rücksprung

Die häufigsten Fehler bei Funktionen sehen in Assembler nur wie eine Endlosschleife aus. `CallTracker` merkt sich die offenen
Aufrufe und nennt den Grund, auch ohne strengen Modus:

| Fehler | Erkannt daran |
|---|---|
| Das Hauptprogramm läuft in die Funktion darunter hinein | Rücksprung ohne offenen Aufruf |
| Das Hauptprogramm endet nach einem Aufruf mit `ret` | Rücksprung ohne offenen Aufruf |
| `ra` hat beim Rücksprung einer Funktion einen falschen Wert | Rücksprung passt zu keinem offenen Aufruf, Grund siehe unten |
| Rekursion ohne Ende, oder `jal ra, loop` statt `j loop` | über 1000 offene Aufrufe am Schrittlimit |

Warum `ra` falsch ist, wird nicht aus dem falschen Rücksprung geraten, sondern während des Laufs mitgeschrieben: Wo hat jeder Aufruf seine
Rücksprungadresse gesichert, wer hat danach dorthin geschrieben, woher wurde `ra` geladen? Die Meldung steht bei der Zeile mit der Ursache:

| `ra` kommt beim Rücksprung | Ursache (`CallTracker#reason`) |
|---|---|
| vom letzten Aufruf | nicht gesichert, oder gesichert und nicht wieder geladen |
| aus einer anderen Stelle im Speicher, um so viel verschoben wie `sp` | eine Funktion hat `sp` nicht zurückgesetzt; Zeile ihres `ret` |
| aus einer anderen Stelle im Speicher | falscher Offset, oder dieser Aufruf hat `ra` nicht (oder zu spät) gesichert |
| aus der richtigen Stelle | der Wert wurde dort überschrieben; Zeile des `sw` |
| aus einem anderen Befehl (`li`, `mv`) | dieser Befehl |

Der strenge Modus und die Meldung bei einem Sprung an eine ungültige Adresse verwenden dieselbe Begründung.

Am Schrittlimit ist das die Fehlermeldung, sonst ein Hinweis. Gemeldet wird nur der erste Fall, die übrigen folgen daraus.
Läuft das Programm trotzdem richtig (`ra` steht in einem anderen Register, eine Funktion geht in die nächste über), kommt nichts.

## Verlorene Werte

Nicht nur `ra` geht verloren. `CallTracker` merkt sich deshalb für jedes Wort auf dem Stack und (`RegisterUse`) für jedes Register,
welcher Aufruf es geschrieben hat. Gemeldet wird erst ein Schaden: Ein Aufruf liest seinen eigenen Wert wieder, aber eine Funktion hat
ihn inzwischen überschrieben. Beispiele: zu wenig Platz mit `sp` reserviert, `t0` über einen Aufruf hinweg benutzt, `s1` nicht gesichert.

Eine Regel wie „nichts oberhalb des eigenen `sp` schreiben“ würde auch richtigen Code melden. Kein Schaden, also keine Meldung:

- Die Funktion schreibt über einen Zeiger (Array auf dem Stack des Aufrufers).
- Sie liest das Wort oder Register zuerst (Argument) oder benutzt den geschriebenen Wert selbst nicht mehr (Ergebnis).
- Der Aufrufer liest den Wert nicht mehr oder hat ihn neu gesetzt.

## Strenger Modus

`--streng` meldet, wenn eine Funktion `sp` oder `s0`–`s11` verändert zurückgibt, `ra` nicht gesichert ist oder jemand nach einem
Aufruf `t`-Register und `a1`–`a7` weiterverwendet. Ein `t`-Register am Anfang der Funktion zu sichern ist erlaubt. Die Werte am Ende bleiben gleich.

Nicht verwechseln mit `RiscvMachine.runStreng`: Das überschreibt diese Register mit Zufallswerten und
[prüft die Musterlösungen](exercises/functions.md#strenge-kontrolle).
