# Quellen und Vorbilder

Zu jedem größeren Baustein des Testat-Generators steht hier, **auf welchem bekannten Algorithmus,
Konzept oder Lehrbuchmodell** er beruht. Das Projekt wurde mit KI-Unterstützung (Claude) entwickelt;
die KI stützt sich dabei auf allgemein bekanntes Wissen. Diese Liste macht sichtbar, woher die
Ideen stammen, damit man sie nachlesen und prüfen kann.

## Wie man diese Liste liest

Die Zuordnung wurde **nachträglich** anhand des Quelltexts erstellt. Sie belegt, welche Quelle
dem Verfahren entspricht, nicht, welche Seite beim Schreiben tatsächlich aufgeschlagen wurde.

In den Tabellen stehen nur **Kürzel** wie `[HH21, Kap. 8]`. Die vollständige Angabe mit Link steht
einmal im [Literaturverzeichnis](#literaturverzeichnis) am Ende. Im Quelltext stehen dieselben
Kürzel (siehe [Kommentare im Quelltext](#kommentare-im-quelltext)).

Die Spalte „Beleg“ sagt, wie sicher die Zuordnung ist:

| Zeichen | Bedeutung |
|---|---|
| ✔ | Die Quelle stand schon vor dieser Liste im Quelltext (Javadoc/Kommentar). |
| ◐ | Das Verfahren entspricht der Quelle eindeutig (z. B. gleiche Konstanten), war im Code aber nicht genannt. |
| ○ | Allgemeine Technik oder verwandtes Vorbild; kein direktes Vorbild nachweisbar. |

Inzwischen haben alle hier genannten Klassen eine Zeile `Sources: [...]` im Javadoc. Die Spalte
„Beleg“ zeigt also vor allem, wie sicher die Zuordnung ist.

Links im Literaturverzeichnis wurden am 17.12.2026 aufgerufen bzw. über eine Suche gefunden.
Einträge mit „(Link nicht geprüft)“ wurden nicht geöffnet; dort ist nur die Literaturangabe gesichert.

---

## 0. Grundidee: individuelle Aufgaben mit zufälligen Parametern

| Teil | Verfahren | Quelle | Beleg |
|---|---|---|---|
| `Testat`, `Exercise#generate`, `SeedDeriver` | Jede Person bekommt eine eigene Variante derselben Aufgabe: feste Aufgabenform, zufällige Parameter, Lösung wird berechnet. In der Literatur heißt das „parametrisierte Aufgaben“ bzw. „Automatic Item Generation“. | [BS05] (QuizPACK: parametrisierte C-Aufgaben, Lösung durch Ausführen des Codes); [WHZ15] (PrairieLearn: Fragegeneratoren mit zufälligen Parametern) | ○ |
| Webseite „Testate“ | Beliebig viele neue Varianten zum Üben, mit Lösung | [WHZ15] | ○ |

## 1. Zufall, Seeds, Reproduzierbarkeit

| Klasse | Verfahren | Quelle | Beleg |
|---|---|---|---|
| `util.JdkRandom` | 48-Bit-LCG mit Multiplikator `0x5DEECE66D`, Addend `0xB`; `nextInt(bound)` mit Verwerfen zur Gleichverteilung. Die Javadoc von `java.util.Random` schreibt diese Algorithmen allen Java-Implementierungen vor; deshalb darf man sie nachbauen und bekommt dieselbe Folge. | [JavaRandom]; LCG allgemein: [Knuth97, Abschn. 3.2.1]. Verwandt (schnelleres Verwerfen): [Lemire19] | ✔ (Klasse nennt `java.util.Random`, keine Literatur) |
| `JdkRandom#mischen` | Entspricht `Collections.shuffle`: Fisher-Yates in der Variante von Durstenfeld (von hinten nach vorn, Tausch mit zufälliger Position davor) | [Durstenfeld64]; [Knuth97, Abschn. 3.4.2, Algorithmus P] | ◐ |
| `sheet.Testat#subSeed` | Seed je Aufgabenposition = SplitMix64: `z = seed + (i+1)·0x9E3779B97F4A7C15`, dann `(z ^ z>>>30)·0xBF58476D1CE4E5B9`, `(z ^ z>>>27)·0x94D049BB133111EB`, `z ^ z>>>31`. Konstanten **und** Shifts sind dieselben wie in Vignas Referenzcode. `subSeed(seed, i)` ist also genau die (i+1)-te Ausgabe von SplitMix64 mit Startwert `seed`. | [Vigna]; Ursprung: [SLF14]. Verwandte Idee „Zufallszahl = Funktion(Schlüssel, Zähler)“: [SMDS11] | ◐ (Kommentar sagt nur „SplitMix64-Mischung“) |
| `io.SeedDeriver` | Seed = erste 8 Byte von HMAC-SHA256(Schlüssel, `thema\|matrikel`), oberstes Bit gelöscht (63 Bit): deterministisch, ohne Schlüssel nicht vorhersagbar. Ohne Schlüssel: `SecureRandom`. | HMAC: [RFC2104]; SHA-256: [FIPS180-4]; Testvektoren zum Nachprüfen: [RFC4231]. HMAC-SHA256 selbst kommt aus `javax.crypto.Mac`. | ✔ (Name HMAC-SHA256 im Code, kein RFC) |
| `rv.InstanceGenerator` | Zufällige Operanden aus festen Wertebereichen, Gleichverteilung über `nextInt(hi-lo+1)` | keine eigene Quelle nötig (Standardtechnik). Textbasis `0x00400000` wie in [RARS] | ✔ (RARS im Kommentar) |

## 2. Eingabe, Ausgabe, Dateiformate

| Klasse | Verfahren | Quelle | Beleg |
|---|---|---|---|
| `io.OutputWriter#feld` | CSV-Felder in Anführungszeichen, `"` verdoppelt (Trennzeichen `;` wegen deutschem Excel) | [RFC4180] | ✔ |
| `io.OutputWriter#writeZip` | ZIP über `java.util.zip` | [JavaZip] | ○ |
| `web/zip.js` | ZIP von Hand ohne Kompression („stored“); Bit 11 im Header = Dateinamen in UTF-8; DOS-Zeit/-Datum im Header; CRC-32 mit Tabelle (Polynom `0xEDB88320`, reflektiert) | Format: [APPNOTE] (Aufbau, Datum/Zeit im MS-DOS-Format, Bit 11 für UTF-8). CRC-32: [RFC1952, Abschn. 8] | ◐ |
| `io.WerkFile` | Zeilenformat mit Kommentaren, BOM-Entfernung, Fallback ISO-8859-1 | eigene Konvention, keine Quelle | ○ |
| `web.Json` | Minimaler JSON-Schreiber ohne Bibliothek (wegen TeaVM) | JSON-Syntax: [RFC8259] | ○ |
| `web/page.js` | Einstellungen in `localStorage`, Hell/Dunkel nach `prefers-color-scheme` | [MDN-Storage], [MDN-ColorScheme] | ○ |

## 3. RISC-V: Befehlskodierung (`rv`, `exercise.encoding`, `latex`)

| Klasse | Verfahren | Quelle | Beleg |
|---|---|---|---|
| `rv.Format`, `rv.FieldSpec`, `rv.Mnemonic`, `rv.Encoder`, `exercise.encoding.*` | R/I/S/B/U/J-Formate, Bitfelder, „verdrehte“ Immediates bei B und J, Opcode/funct3/funct7 | [RV-Unpriv, Kap. RV32I: „Base Instruction Formats“, „Immediate Encoding Variants“]; Lehrbuch: [HH21, Kap. 6], [PH20, Kap. 2] | ◐ |
| `latex.MappingDiagram`, `latex.NibbleDiagram`, `EncodingTex` | Schema „welches Immediate-Bit landet wo im Befehlswort“, Befehlswort in 4er-Gruppen mit Hex-Ziffer | Bit-Zuordnung wie die Abbildung „Immediate Encoding Variants“ in [RV-Unpriv]; Darstellung und Farben sind eigene Idee | ○ |
| `rv.Registers`, Pseudobefehle | ABI-Namen (`ra`, `sp`, `a0`, `s0` …), Pseudobefehle | [RV-psABI] (Calling Convention); [RV-ASM] (Tabelle der Pseudobefehle) | ◐ |
| `EncoderLlvmTest` | **Differentialtest**: gleiche Befehle durch den eigenen Encoder und durch `llvm-mc` schicken und die Ergebnisse vergleichen | Prinzip: [McKeeman98]; bekannt durch Csmith: [YCER11]. Werkzeug: [LLVM-MC] | ✔ (llvm-mc im Test genannt) |

## 4. Kontrollstrukturen (`exercise.control`)

| Klasse | Verfahren | Quelle | Beleg |
|---|---|---|---|
| `ProgramGenerator` | Zufallsprogramme nach Form, **Generate-and-Test** (Verwerfungsmethode): Kandidaten verwerfen, die nicht enden, deren Schleifen nicht 2–6 Mal laufen oder zu große Werte liefern | verwandt: Csmith erzeugt zufällige C-Programme mit garantiert wohldefiniertem Ablauf [YCER11] | ○ (gleiche Idee, anderer Zweck) |
| `Ast`, `Interpreter` | AST aus Records/sealed interfaces, Auswertung durch rekursives Durchlaufen des Baums (Tree-Walking-Interpreter); 32-Bit-Arithmetik mit Überlauf wie auf RISC-V | [Nystrom21, Kap. 5 „Representing Code“ und Kap. 7 „Evaluating Expressions“]. Überlauf: in C ist Überlauf bei `int` undefiniert [ISO-C, Abschn. 6.5]; hier wird bewusst wie RISC-V gerechnet (modulo 2³²) [RV-Unpriv] | ○ |
| `RiscvRenderer` (`LoopScheme` TOP / BOTTOM / DO) | Zwei Übersetzungsschemata für `while`/`for`: Prüfung oben mit Rücksprung unten, oder zuerst nach unten springen (Schleifeninversion); `do-while` mit bedingtem Rücksprung; Sprung bei „wahr“ oder „falsch“ | [HH21, Kap. 6] (if/else, Schleifen in RISC-V); [PH20, Kap. 2]; allgemein: [ASU06, Kap. 6 (Zwischencode, Kontrollfluss)] | ○ |
| `ControlExercise`, Selbstkontrolle (Simulator aus `runner` == Interpreter) | Jede Aufgabe wird auf zwei Wegen gerechnet und verglichen | Differentialtest [McKeeman98]; zwei unabhängige Umsetzungen: [Avizienis85] | ○ |

## 5. Funktionen und Stack (`exercise.functions`)

| Klasse | Verfahren | Quelle | Beleg |
|---|---|---|---|
| `ConventionCheck`, `CallingConvention`, `RiscvMachine#runStreng` | Aufrufkonvention: `ra`, `sp`, `s0`–`s11` müssen erhalten bleiben, `t0`–`t6`, `a1`–`a7` nicht. Strenger Modus überschreibt Caller-saved-Register bei jedem Rücksprung mit Zufallswerten | [RV-psABI] (Procedure Calling Convention); [HH21, Kap. 6], [PH20, Kap. 2]. Idee „Aufrufkonvention zufällig testen“: [Lindig05] | ◐ (psABI), ○ (Lindig) |
| `StackTrace`, `RecursiveFunction`, `RecursionToAssembler`, `AsmText` | Stackrahmen mit Prolog/Epilog, Rekursion in RISC-V, Adressen wie in RARS (deshalb keine Pseudobefehle im Listing) | [HH21, Kap. 6] (Funktionsaufrufe, Stack); [RARS] | ✔ (RARS im Kommentar), ◐ (Harris) |
| `RecursionForms` | Klassische Rekursionen: Fakultät/Produkt, Fibonacci, Euklid (ggT), Collatz, Binomialkoeffizient, Ziffernsumme | Euklid: [Knuth97, Abschn. 4.5.2]; sonst Standardbeispiele, z. B. [CLRS22] | ○ |
| `CallChain`, `CallToAssembler` | Blattfunktion + Aufrufer; Kombinationen, die nicht schnell enden, werden verworfen (wie `ProgramGenerator`) | [HH21, Kap. 6]; Generate-and-Test siehe Abschnitt 4 | ○ |
| `ShiftArithmetic` | Multiplikation mit Konstanten durch Shifts und Additionen/Subtraktionen (`n·(2^p−2^q)`); Division durch 2^k mit Vorzeichen (vorher Korrektur, damit Richtung 0 gerundet wird wie in C) | [Warren13, Abschn. 8–4 „Multiplication by Constants“ und 10–1 „Signed Division by a Known Power of 2“]; [Bernstein86]; Rundung Richtung 0: [ISO-C, Abschn. 6.5.5] | ○ |
| `ArrayToAssembler` | Arrays mit `la`/`lw`/`sw`, Schleife über Index | [HH21, Kap. 6] | ○ |

Hinweis: Mehrere Klassen nennen „wie Übung 3.4/3.6/3.7/3.10“. Siehe [Offene Punkte](#offene-punkte).

## 6. Speicherhierarchie (`exercise.memory`)

| Klasse | Verfahren | Quelle | Beleg |
|---|---|---|---|
| `CacheModel`, `CacheParameters`, `CacheSimulation`, `CacheProgram` | 32-Bit-Adresse = Tag \| Satz \| Block-Offset \| Byte-Offset; direkt abgebildet bis voll assoziativ; LRU-Ersetzung | [HH21, Kap. 8]; zweites Lehrbuch: [PH20, Kap. 5] | ✔ in `CacheModel`, `CacheProgram` (Kap. 8.3) und `docs/EXERCISES.md`; ◐ in `CacheParameters`, `CacheSimulation` |
| Miss-Arten in `CacheSimulation` | Compulsory / Capacity (Vergleich mit gleich großem voll assoziativem LRU-Cache) / Conflict (Rest) | Einführung der „3 Cs“: [Hill87]; Messverfahren mit voll assoziativem Vergleichs-Cache: [HS89] | ◐ (H&H nennt dieselbe Einteilung) |
| `CacheSimulation#lruUnabhaengig` | Zweite, absichtlich anders geschriebene LRU-Simulation als Kontrolle | Zwei unabhängige Umsetzungen vergleichen: [Avizienis85] | ○ |
| `WritePolicy` | Write-Back/Write-Allocate gegen Write-Through/No-Allocate, Dirty-Bits | [HH21, Kap. 8], [PH20, Kap. 5] | ◐ (nur in `docs/EXERCISES.md` für das Paket genannt) |
| `AccessTime` | AMAT = Trefferzeit + Miss-Rate · Miss-Penalty, mehrstufig; Rechnung exakt mit `BigDecimal`, zweite Kontrollrechnung mit Brüchen | [HH21, Gl. 8.2]; [HP17, Anhang B]; zwei Rechenwege: [Avizienis85] | ✔ (Javadoc nennt H&H Gl. 8.2) |
| `VirtualMemory` | Seitentabelle, VPN/PPN/Offset, TLB | [HH21, Kap. 8.4]; [PH20, Kap. 5] | ✔ |

Zum Nachprüfen einzelner Aufgaben eignen sich der Cache-Simulator in [Ripes] und das Werkzeug „Data Cache Simulator“ in RARS/MARS ([RARS], [MARS06]).

## 7. Prozessor (`exercise.cpu`, `fsm`)

| Klasse | Verfahren | Quelle | Beleg |
|---|---|---|---|
| `SingleCycleTiming` | Eintaktprozessor: Taktzeit = längster Pfad (immer `lw`) | [HH21, Kap. 7] (Eintaktprozessor, Performance); [PH20, Kap. 4] | ◐ (im Code „wie im bisherigen Testat“, kein Buch genannt) |
| `MulticycleFsm` | Mehrtakt-Steuerwerk mit Zuständen S0–S10 und Steuersignalen | [HH21, Kap. 7] (Multicycle Processor) | ✔ |
| `Datapath`, `NewInstructionFsm` | Datenpfad symbolisch modelliert. `shortest` sucht alle kürzesten Steuerfolgen mit **iterativer Tiefensuche** (Iterative Deepening: Tiefensuche mit Grenze 1, 2, 3, …; die erste Grenze mit Treffer liefert alle kürzesten Folgen). Es werden nur Schritte probiert, die Teilwerte der gewünschten Wirkung berechnen. | Suche: [Korf85]. Datenpfad: [HH21, Kap. 7] | ✔ (Datenpfad, H&H im Javadoc), ○ (Suche) |
| `FsmSearch` | Tiefenbeschränkte Suche „ist die Wirkung in höchstens n Zuständen noch erreichbar?“ mit Merktabelle (Memoization, Schlüssel = Lage + Restzahl) | [Korf85]; Memoization: [CLRS22, Kap. 14 (Dynamische Programmierung)] | ○ |
| `FsmDatapath`, `FsmValue`, `FsmSignals` | Symbolische Werte in kanonischer Form (`rs1+imm`, feste Reihenfolge der Summanden) zum Vergleichen | Datenpfad: [HH21, Kap. 7]. Die kanonische Form ist eine Standardtechnik, keine einzelne Quelle. | ✔ (H&H), ○ (Normalform) |
| `FsmTrainer`, `FsmFeedback` | Erste fehlerhafte Stelle melden, Hinweise aus dem Vergleich mit dem ähnlichsten passenden Zustand, keine Musterlösung zeigen | Einordnung von automatischem Feedback: [KJH19] | ○ |
| `PipelineHazards` | 5-stufige Pipeline, Registerfeld schreibt in der ersten und liest in der zweiten Takthälfte, Forwarding nach EX, Stall bei Load-Use; Umordnung nur ohne vertauschte RAW/WAR/WAW-Abhängigkeit | [HH21, Kap. 7] (Pipelined Processor, Hazards); [PH20, Kap. 4]; Abhängigkeiten RAW/WAR/WAW: [HP17, Kap. 3] | ✔ (H&H im Kommentar) |

Zum Nachprüfen der Pipeline-Aufgaben (Forwarding, Stalls) eignet sich [Ripes].

## 8. Probelauf: Parser und Simulatoren (`runner`)

| Klasse | Verfahren | Quelle | Beleg |
|---|---|---|---|
| `RiscvParser` | Assembler mit **zwei Durchgängen**: erst Marken und Adressen sammeln, dann Sprungziele auflösen; Pseudobefehle (`li` mit großem Wert = `lui` + `addi`); `.text`/`.data`; Adressen und Ausrichtung wie in RARS; alle Fehler mit Zeilennummer sammeln | [RARS]; Pseudobefehle: [RV-ASM]. Zwei-Pass-Assembler allgemein: [Beck97, Kap. 2]; [Larus, Abschn. A.2] | ✔ (RARS), ○ (Zwei-Pass) |
| `RiscvMachine` | Fetch-Decode-Execute-Schleife, Speicher als Byte-Map, Schrittlimit gegen Endlosschleifen | Semantik: [RV-Unpriv] | ✔ |
| `RiscvMachine` (Startwerte, ecall) | `sp = 0x7FFFEFFC`, `gp = 0x10008000`; ecall 1, 4, 10, 11, 34 wie in MARS, 93 (exit) wie unter Linux | [RARS], [RARS-Ecalls]. Speicheraufteilung stammt aus den MIPS-Simulatoren: [MARS06], [Larus, Abschn. A.5] | ✔ (RARS), ○ (MIPS-Herkunft) |
| `RiscvMachine` (`DIV`/`REM`) | Division durch 0 ergibt −1 bzw. den Dividenden; `MIN / −1` ergibt `MIN` bzw. Rest 0 | [RV-M] (Tabelle zu Division durch 0 und Überlauf) | ◐ |
| `CallingConvention` | Während des Laufs Aufrufe und Rücksprünge verfolgen und Verstöße melden | [RV-psABI]; [Lindig05] | ◐ |
| `CParser` (Lexer + Parser) | Von Hand geschriebener **Recursive-Descent-Parser**; Binärausdrücke über eine Tabelle von Prioritätsstufen (`STUFEN`), je Stufe eine Schleife (links-assoziativ) | [Nystrom21, Kap. 6 „Parsing Expressions“]; [Norvell] (dort „klassische Lösung“; hier als Tabelle statt einer Methode je Stufe). Prioritäten der Operatoren: [ISO-C, Abschn. 6.5] | ◐ |
| `CParser#aehnlich`, `#abstand` | „Meinten Sie …?“ per **Edit-Distanz**: dynamische Programmierung (Wagner-Fischer) mit Einfügen, Löschen, Ersetzen und Vertauschen benachbarter Zeichen. Genau genommen ist das die eingeschränkte Variante („Optimal String Alignment“), nicht die volle Damerau-Levenshtein-Distanz; bei Schwelle 1 bzw. 2 macht das praktisch keinen Unterschied. | Algorithmus: [WF74]; Distanz: [Levenshtein66]; Vertauschung: [Damerau64]. Vorbild für die Art der Hinweise: „did you mean“ in GCC/Clang | ✔ (Kommentar „Levenshtein“), ○ (GCC) |
| `CParser` Hinweise (`if (x = 0)`, `1 < x < 3`, `;` nach `if (...)`) | Typische Anfängerfehler als Hinweis statt als Fehler | GCC-Warnungen `-Wparentheses` (in `-Wall`) und `-Wempty-body` (in `-Wextra`): [GCC-Warn]. Gestaltung von Fehlermeldungen für Anfänger: [Becker19] | ✔ (Kommentar „wie gcc -Wall“), ○ (Becker) |
| `JavaPythonHints`; `CParser` Hinweise (`2 ^ 3`, irreführende Einrückung) | Erklärungen für Gewohnheiten aus Java und Python (`arr.length`, for-each, `elif`, …), eigene Zusammenstellung | GCC-Warnung `-Wmisleading-indentation` (in `-Wall`): [GCC-Warn]; `2 ^ 3` wie `-Wxor-used-as-pow` (ab GCC 13). Gestaltung der Meldungen: [Becker19] | ✔ (Kommentar „gcc -Wmisleading-indentation“), ○ (übrige) |
| `CInterpreter` | Tree-Walking-Interpreter, 32-Bit-`int` mit Überlauf, Division rundet Richtung 0, Schrittlimit („Fuel“) gegen Endlosschleifen, Rekursionsgrenze; `printf` mit Breite/Flags | [Nystrom21, Kap. 7–10]; Division: [ISO-C, Abschn. 6.5.5]; `INT_MIN / −1` ist in C undefiniert, hier wie [RV-M]; `printf`: [ISO-C, Abschn. 7.21.6.1] | ○ |
| `Message`, `CodeRunner`, `Report` | Fehler und Hinweise mit Zeile/Spalte, gleiche Hinweise nur einmal je Zeile | [Becker19] (Empfehlungen für Fehlermeldungen) | ○ |
| `LargeStack` | Lauf in einem Thread mit 512 MB Stack für tiefe Rekursion | [JavaThread] (Konstruktor mit `stackSize`) | ○ |

## 9. Teststrategien

| Test | Technik | Quelle |
|---|---|---|
| `FingerprintTest` | **Golden Master / Charakterisierungstest**: SHA-256 der Ausgabe je Vorlage; gleicher Seed muss dasselbe Blatt ergeben | [Feathers04, Kap. 13 (Characterization Tests)]; SHA-256: [FIPS180-4] |
| `WebReferenceTest` + `web/test/smoke.mjs` | **Differentialtest** JVM gegen JavaScript (TeaVM), Zeichen für Zeichen | [McKeeman98]; [YCER11] |
| `JdkRandomTest` | `JdkRandom` gegen `java.util.Random` | Differentialtest, wie oben |
| `CodeRunnerTest`, `ConventionCheck`, Selbstkontrollen in den Aufgaben | Zwei unabhängige Rechnungen vergleichen (z. B. Simulator gegen C-Interpreter, zwei LRU-Simulationen, `BigDecimal` gegen Brüche) | [McKeeman98]; [Avizienis85] |
| Viele Seeds je Aufgabentyp, `FsmTrainerTest` (über 15 000 veränderte Lösungen) | **Zufallstests mit Eigenschaften** („für alle Seeds gilt …“) statt einzelner Beispiele | [CH00] (QuickCheck, eigenschaftsbasiertes Testen) |
| `EncoderLlvmTest` | Differentialtest gegen `llvm-mc` | siehe Abschnitt 3 |
| `CpuTest` | Pipeline-Takte gegen eine taktgenaue Simulation mit Hazard-Einheit | [HH21, Kap. 7]; Prinzip wie [McKeeman98] |

## 10. Webseite und Build

| Teil | Technik | Quelle |
|---|---|---|
| `web.WebApi` | Java-Code wird mit **TeaVM** nach JavaScript übersetzt; Export mit `@JSExport`; nur Strings/JSON über die Grenze | [TeaVM] (auch im Projekt verlinkt), [TeaVM-Modules] |
| `JdkRandom`, `CacheSimulation` (eigener `hashCode`), `LinkedHashSet` statt `distinct()` | Abweichungen von TeaVM gegenüber dem JDK umgehen | eigene Beobachtung, durch `WebReferenceTest` abgesichert. Dass der `hashCode` eines `record` nicht festgelegt ist: [JavaRecord] |
| `generator-worker.js`, `connection.js` | Generator läuft in einem **Web Worker** (Modul-Worker), damit die Seite nicht blockiert; ohne Modul-Worker direkt auf der Seite | [MDN-Workers]; Modul-Worker: [WebDev-ModuleWorkers] |
| `web/bootstrap/`, Klassen in den HTML-Seiten | Aussehen der Webseite mit dem CSS-Framework **Bootstrap** 5.3.9 (MIT-Lizenz, unverändert, lokal eingebunden) | [Bootstrap] |
| `.github/workflows/website.yml` | Veröffentlichung über GitHub Pages mit eigenem Actions-Workflow | [GH-Pages] |

## 11. LaTeX

| Teil | Technik | Quelle |
|---|---|---|
| `sheet.DocumentBuilder`, `preamble.tex` | TU-Klasse `tudaexercise` (Umgebungen `task`, `subtask`, `solution`; Klassenoption `solution`) | [TUDa-CI] |
| `NibbleDiagram`, `MappingDiagram`, FSM- und Cache-Zeichnungen | TikZ-Diagramme (`remember picture`, `overlay` für Markierungen) | [PGF] |
| `riscv.tex` | `listings`-Stil für RISC-V | [Listings] |
| `latex.Tex#f` | Zahlen mit `Locale.ROOT`, damit TikZ einen Punkt statt Komma bekommt | [JavaLocale] |

## 12. Verwandte Werkzeuge

Diese Programme machen Ähnliches und eignen sich, um einzelne Aufgaben oder Lösungen von Hand gegenzuprüfen.

| Werkzeug | Wofür | Quelle |
|---|---|---|
| RARS | Referenz für Adressen, Startwerte, ecalls; Cache-Simulator | [RARS] |
| MARS | Vorgänger von RARS (MIPS), Herkunft der ecall-Nummern | [MARS06] |
| Ripes | Pipeline mit Forwarding/Stalls und Caches grafisch ansehen | [Ripes] |
| `llvm-mc` | Kodierung einzelner Befehle prüfen | [LLVM-MC] |

---

## Offene Punkte

- **„wie Übung 3.4/3.6/3.7/3.10“** (`RecursionToAssembler`, `ShiftArithmetic`, `ArrayToAssembler`): Es ist nicht klar,
  ob das Übungsblätter der Vorlesung oder Exercises aus [HH21] sind. Bitte Quelle mit Semester bzw. Buch nachtragen.
- **„wie im bisherigen Testat“ / „wie im Beispieltestat“** (`SingleCycleTiming`, `ProgramGenerator`, `Templates`): Das
  alte Testat ist eine interne Quelle. Für Nachfolger sollte stehen, welches Dokument gemeint ist (Semester, Ablageort).
- Einträge mit „(Link nicht geprüft)“ im Literaturverzeichnis.

## Kommentare im Quelltext

Jede Klasse (oder Methode), die auf einem Verfahren aus dieser Liste beruht, hat im Javadoc eine Zeile
`Sources:` mit **denselben Kürzeln** wie hier. Alle Kommentare im Code sind kurz und auf Englisch; Deutsch steht nur noch in
zitierten Texten, die Studierende sehen (z. B. Aufgabentitel).

```java
/**
 * SplitMix64: independent seed per position; equals the (index+1)-th SplitMix64 output.
 *
 * <p>Sources: [Vigna], [SLF14]. See SOURCES.md.
 */
static long subSeed(long seed, int index) { ... }
```

Wo der Code eine Tabelle oder Konstanten direkt aus einer Quelle übernimmt, steht der Verweis
zusätzlich als Zeilenkommentar an genau dieser Stelle (z. B. `DIV`/`REM` in `RiscvMachine`).
In JavaScript-Dateien steht die Zeile `// Sources: ...` im Kopfkommentar.

So findet `grep -rn "\[HH21" src web` alle Stellen, die auf Harris & Harris beruhen.

**Neue Klasse mit bekanntem Verfahren:** im Javadoc `Sources: [...]. See SOURCES.md.` ergänzen und hier
eine Tabellenzeile sowie, falls neu, einen Eintrag im Literaturverzeichnis anlegen.

## Hinweis zur Lizenz

Das Projekt steht unter GPL-3.0. Ideen, Algorithmen und Formate sind frei verwendbar, nur
übernommener **Quelltext** wäre lizenzrelevant. Einen Textvergleich
mit den genannten Quellen habe ich nicht gemacht; beim Lesen ist mir kein kopierter Code
aufgefallen. Die Konstanten in `subSeed` sind Zahlenwerte des Algorithmus, und `splitmix64.c`
ist laut seinem Kopfkommentar gemeinfrei (public domain). Die Algorithmen von `java.util.Random`
sind in dessen Javadoc als verbindliche Spezifikation beschrieben; `JdkRandom` setzt diese
Beschreibung um. Wer ganz sicher gehen will, vergleicht `JdkRandom` und die Parser stichprobenartig
mit den Quellen.

---

## Literaturverzeichnis

### Lehrbücher

- **[HH21]** S. Harris, D. Harris: *Digital Design and Computer Architecture, RISC-V Edition.* Morgan Kaufmann, 2021. ISBN 978-0-12-820064-3. <https://shop.elsevier.com/books/digital-design-and-computer-architecture/harris/978-0-12-820064-3>
- **[PH20]** D. A. Patterson, J. L. Hennessy: *Computer Organization and Design RISC-V Edition*, 2. Aufl. Morgan Kaufmann, 2020. ISBN 978-0-12-820331-6. <https://shop.elsevier.com/books/computer-organization-and-design-risc-v-edition/patterson/978-0-12-820331-6>
- **[HP17]** J. L. Hennessy, D. A. Patterson: *Computer Architecture: A Quantitative Approach*, 6. Aufl. Morgan Kaufmann, 2017. (Link nicht geprüft)
- **[Larus]** J. R. Larus: *Assemblers, Linkers, and the SPIM Simulator.* Anhang A in den MIPS-Ausgaben von *Computer Organization and Design* (Patterson/Hennessy). (Link nicht geprüft)
- **[Knuth97]** D. E. Knuth: *The Art of Computer Programming, Vol. 2: Seminumerical Algorithms*, 3. Aufl. Addison-Wesley, 1997. (Link nicht geprüft)
- **[CLRS22]** T. H. Cormen, C. E. Leiserson, R. L. Rivest, C. Stein: *Introduction to Algorithms*, 4. Aufl. MIT Press, 2022. (Link nicht geprüft)
- **[ASU06]** A. V. Aho, M. S. Lam, R. Sethi, J. D. Ullman: *Compilers: Principles, Techniques, and Tools*, 2. Aufl. Addison-Wesley, 2006. (Link nicht geprüft)
- **[Beck97]** L. L. Beck: *System Software: An Introduction to Systems Programming*, 3. Aufl. Addison-Wesley, 1997. (Link nicht geprüft)
- **[Warren13]** H. S. Warren: *Hacker's Delight*, 2. Aufl. Addison-Wesley, 2013. ISBN 978-0-321-84268-8. Inhaltsverzeichnis: <https://www.oreilly.com/library/view/hackers-delight-second/9780133084993/>
- **[Nystrom21]** R. Nystrom: *Crafting Interpreters.* 2021. Online frei lesbar: <https://craftinginterpreters.com/contents.html> (Kap. 6: <https://craftinginterpreters.com/parsing-expressions.html>, Kap. 7: <https://craftinginterpreters.com/evaluating-expressions.html>)
- **[Feathers04]** M. Feathers: *Working Effectively with Legacy Code.* Prentice Hall, 2004. ISBN 0-13-117705-2. Kap. 13: <https://www.oreilly.com/library/view/working-effectively-with/0131177052/ch13.html>

### Spezifikationen und Normen

- **[RV-Unpriv]** *The RISC-V Instruction Set Manual, Vol. I: Unprivileged ISA*, Kapitel RV32I: <https://docs.riscv.org/reference/isa/unpriv/rv32.html>; Repository: <https://github.com/riscv/riscv-isa-manual>
- **[RV-M]** Ebenda, Kapitel „M“ Extension (Multiplikation/Division, Tabelle zu Division durch 0 und Überlauf): <https://docs.riscv.org/reference/isa/unpriv/m-st-ext.html>
- **[RV-psABI]** *RISC-V ELF psABI* (Calling Convention): <https://github.com/riscv-non-isa/riscv-elf-psabi-doc>
- **[RV-ASM]** *RISC-V Assembly Programmer's Manual* (Pseudobefehle): <https://github.com/riscv-non-isa/riscv-asm-manual>
- **[ISO-C]** ISO/IEC 9899:2011 (C11), insbesondere Abschn. 6.5 (Ausdrücke, Prioritäten), 6.5.5 (Division rundet Richtung 0) und 7.21.6.1 (`printf`). (Norm kostenpflichtig; Link nicht geprüft)
- **[RFC2104]** H. Krawczyk, M. Bellare, R. Canetti: *HMAC: Keyed-Hashing for Message Authentication.* 1997. <https://www.rfc-editor.org/rfc/rfc2104>
- **[RFC4231]** M. Nystrom: *Identifiers and Test Vectors for HMAC-SHA-224, HMAC-SHA-256, HMAC-SHA-384, and HMAC-SHA-512.* 2005. <https://www.rfc-editor.org/rfc/rfc4231>
- **[FIPS180-4]** NIST: *Secure Hash Standard (SHS)*, FIPS 180-4, 2015. <https://doi.org/10.6028/NIST.FIPS.180-4>
- **[RFC4180]** Y. Shafranovich: *Common Format and MIME Type for CSV Files.* 2005. <https://www.rfc-editor.org/rfc/rfc4180>
- **[RFC8259]** T. Bray (Hrsg.): *The JavaScript Object Notation (JSON) Data Interchange Format.* 2017. <https://www.rfc-editor.org/rfc/rfc8259> (Link nicht geprüft)
- **[RFC1952]** P. Deutsch: *GZIP file format specification version 4.3*, Abschn. 8 (CRC-32). 1996. <https://www.rfc-editor.org/rfc/rfc1952> (Link nicht geprüft)
- **[APPNOTE]** PKWARE: *APPNOTE.TXT – .ZIP File Format Specification.* Laut dem Dokument selbst unter <http://www.pkware.com/appnote> (Link nicht geprüft). Beschreibung der Versionen bei der Library of Congress: <https://loc.gov/preservation/digital/formats/fdd/fdd000354.shtml>

### Artikel

- **[SLF14]** G. L. Steele, D. Lea, C. H. Flood: *Fast Splittable Pseudorandom Number Generators.* OOPSLA 2014, S. 453–472. <https://doi.org/10.1145/2660193.2660195>
- **[SMDS11]** J. K. Salmon, M. A. Moraes, R. O. Dror, D. E. Shaw: *Parallel Random Numbers: As Easy as 1, 2, 3.* SC11, 2011. PDF: <https://users.cs.utah.edu/~hari/teaching/bigdata/random123sc11.pdf>
- **[Lemire19]** D. Lemire: *Fast Random Integer Generation in an Interval.* ACM TOMACS 29(1), 2019. <https://arxiv.org/abs/1805.10941>
- **[Durstenfeld64]** R. Durstenfeld: *Algorithm 235: Random Permutation.* Communications of the ACM 7(7):420, 1964. <https://doi.org/10.1145/364520.364540>
- **[Levenshtein66]** V. I. Levenshtein: *Binary Codes Capable of Correcting Deletions, Insertions, and Reversals.* Soviet Physics Doklady 10(8):707–710, 1966. (Link nicht geprüft)
- **[Damerau64]** F. J. Damerau: *A Technique for Computer Detection and Correction of Spelling Errors.* Communications of the ACM 7(3):171–176, 1964. <https://doi.org/10.1145/363958.363994>
- **[WF74]** R. A. Wagner, M. J. Fischer: *The String-to-String Correction Problem.* Journal of the ACM 21(1):168–173, 1974. <https://doi.org/10.1145/321796.321811>
- **[Norvell]** T. Norvell: *Parsing Expressions by Recursive Descent.* 1999. <https://www.engr.mun.ca/~theo/Misc/exp_parsing.htm>
- **[Korf85]** R. E. Korf: *Depth-First Iterative-Deepening: An Optimal Admissible Tree Search.* Artificial Intelligence 27(1):97–109, 1985. <https://doi.org/10.1016/0004-3702(85)90084-0>
- **[Hill87]** M. D. Hill: *Aspects of Cache Memory and Instruction Buffer Performance.* Dissertation, UC Berkeley, UCB/CSD-87-381, 1987. <https://www2.eecs.berkeley.edu/Pubs/TechRpts/1987/5701.html>
- **[HS89]** M. D. Hill, A. J. Smith: *Evaluating Associativity in CPU Caches.* IEEE Transactions on Computers 38(12):1612–1630, 1989. <https://doi.org/10.1109/12.40842>
- **[Bernstein86]** R. Bernstein: *Multiplication by Integer Constants.* Software – Practice and Experience 16(7):641–652, 1986. Zusammenfassung: <https://research.ibm.com/publications/multiplication-by-integer-constants>
- **[McKeeman98]** W. M. McKeeman: *Differential Testing for Software.* Digital Technical Journal 10(1), 1998. (Link nicht geprüft)
- **[YCER11]** X. Yang, Y. Chen, E. Eide, J. Regehr: *Finding and Understanding Bugs in C Compilers.* PLDI 2011. <https://doi.org/10.1145/1993316.1993532>
- **[Lindig05]** C. Lindig: *Random Testing of C Calling Conventions.* AADEBUG 2005, S. 3–12. <https://doi.org/10.1145/1085130.1085132>; PDF: <https://www.st.cs.uni-saarland.de/publications/files/lindig-aadebug-2005.pdf>
- **[CH00]** K. Claessen, J. Hughes: *QuickCheck: A Lightweight Tool for Random Testing of Haskell Programs.* ICFP 2000, S. 268–279. <https://doi.org/10.1145/351240.351266>
- **[Avizienis85]** A. Avizienis: *The N-Version Approach to Fault-Tolerant Software.* IEEE Transactions on Software Engineering SE-11(12):1491–1501, 1985. <https://doi.org/10.1109/TSE.1985.231893>
- **[BS05]** P. Brusilovsky, S. Sosnovsky: *Individualized Exercises for Self-Assessment of Programming Knowledge: An Evaluation of QuizPACK.* ACM Journal on Educational Resources in Computing 5(3), 2005. <https://doi.org/10.1145/1163405.1163411>
- **[WHZ15]** M. West, G. L. Herman, C. Zilles: *PrairieLearn: Mastery-based Online Problem Solving with Adaptive Scoring and Recommendations Driven by Machine Learning.* ASEE Annual Conference 2015. <https://doi.org/10.18260/p.24575>
- **[Becker19]** B. A. Becker u. a.: *Compiler Error Messages Considered Unhelpful: The Landscape of Text-Based Programming Error Message Research.* ITiCSE Working Group Reports 2019, S. 177–210. <https://doi.org/10.1145/3344429.3372508>
- **[KJH19]** H. Keuning, J. Jeuring, B. Heeren: *A Systematic Literature Review of Automated Feedback Generation for Programming Exercises.* ACM Transactions on Computing Education 19(1):1–43, 2019. <https://cs.ou.nl/members/bastiaan/AutomatedFeedbackGeneration.html>
- **[MARS06]** K. Vollmar, P. Sanderson: *MARS: An Education-Oriented MIPS Assembly Language Simulator.* SIGCSE 2006, S. 239–243. <https://doi.org/10.1145/1121341.1121415>

### Software und Dokumentation

- **[Vigna]** S. Vigna: `splitmix64.c` (Referenzimplementierung, gemeinfrei). <https://prng.di.unimi.it/splitmix64.c>
- **[JavaRandom]** Javadoc `java.util.Random` (beschreibt die vorgeschriebenen Algorithmen und verweist auf Knuth). <https://docs.oracle.com/javase/8/docs/api/java/util/Random.html>; gleicher Text bei Android: <https://developer.android.com/reference/java/util/Random.html>. Die Konstanten stehen auch im alten JDK-Quelltext: <https://sites.cc.gatech.edu/computing/pag/tmp/html_dir/java/util/Random.java.html>
- **[JavaZip]** Javadoc `java.util.zip.ZipOutputStream`. (Link nicht geprüft)
- **[JavaThread]** Javadoc `java.lang.Thread`, Konstruktor `Thread(ThreadGroup, Runnable, String, long stackSize)`. (Link nicht geprüft)
- **[JavaRecord]** Javadoc `java.lang.Record#hashCode`. (Link nicht geprüft)
- **[JavaLocale]** Javadoc `java.util.Locale#ROOT`. (Link nicht geprüft)
- **[RARS]** RARS – RISC-V Assembler and Runtime Simulator. <https://github.com/TheThirdOne/rars>
- **[RARS-Ecalls]** RARS-Wiki, *Environment Calls*. <https://github.com/TheThirdOne/rars/wiki/Environment-Calls>
- **[Ripes]** M. B. Petersen: *Ripes* – grafischer RISC-V-Simulator (Pipeline, Caches). <https://github.com/mortbopet/Ripes>
- **[LLVM-MC]** LLVM-Dokumentation zu `llvm-mc`. (Link nicht geprüft)
- **[GCC-Warn]** GCC-Handbuch, *Options to Request or Suppress Warnings*. <https://gcc.gnu.org/onlinedocs/gcc-11.5.0/gcc/Warning-Options.html>
- **[TeaVM]** TeaVM. <https://teavm.org>
- **[TeaVM-Modules]** TeaVM-Dokumentation, *Creating JavaScript modules* (`@JSExport`). <https://www.teavm.org/docs/runtime/js-modules.html>
- **[MDN-Workers]** MDN, *Using Web Workers*. <https://developer.mozilla.org/en-US/docs/Web/API/Web_Workers_API/Using_web_workers>
- **[WebDev-ModuleWorkers]** web.dev, Artikel zu Modul-Workern (`new Worker(url, { type: "module" })`). <https://web.dev/articles/module-workers>
- **[MDN-Storage]** MDN, `Window.localStorage`. (Link nicht geprüft)
- **[MDN-ColorScheme]** MDN, `prefers-color-scheme`. (Link nicht geprüft)
- **[Bootstrap]** Bootstrap 5.3, Dokumentation. <https://getbootstrap.com/docs/5.3/> (Link nicht geprüft). Lizenz: `web/bootstrap/LICENSE`
- **[GH-Pages]** GitHub-Dokumentation, *Configuring a publishing source for your GitHub Pages site*. <https://docs.github.com/en/pages/getting-started-with-github-pages/configuring-a-publishing-source-for-your-github-pages-site>
- **[TUDa-CI]** M. Peischl: *TUDa-CI – LaTeX-Vorlagen im Corporate Design der TU Darmstadt* (enthält `tudaexercise.cls`). CTAN: <https://ctan.org/pkg/tuda-ci>; Repository: <https://github.com/tudace/tuda_latex_templates>
- **[PGF]** T. Tantau: *The TikZ and PGF Packages* (Handbuch), CTAN-Paket `pgf`. (Link nicht geprüft)
- **[Listings]** CTAN-Paket `listings`. (Link nicht geprüft)
