# Quellen: Aufgaben

Kürzel wie `[HH21]` sind in [SOURCES.md](../../../SOURCES.md) aufgelöst. Die Spalte „Beleg“ sagt, wie sicher die Zuordnung ist:
✔ stand schon vor dieser Liste im Code · ◐ Verfahren entspricht der Quelle eindeutig · ○ allgemeine Technik oder verwandtes Vorbild.

## RISC-V-Kodierung (`rv`, `exercise.encoding`, `latex`)

| Klasse | Verfahren | Quelle | Beleg |
|---|---|---|---|
| `rv.Format`, `rv.FieldSpec`, `rv.Mnemonic`, `rv.Encoder`, `exercise.encoding.*` | R/I/S/B/U/J-Formate, Bitfelder, „verdrehte“ Immediates bei B und J, Opcode/funct3/funct7 | [RV-Unpriv, Kap. RV32I: „Base Instruction Formats“, „Immediate Encoding Variants“]; Lehrbuch: [HH21, Kap. 6], [PH20, Kap. 2] | ◐ |
| `latex.MappingDiagram`, `latex.NibbleDiagram`, `EncodingTex` | Schema „welches Immediate-Bit landet wo im Befehlswort“, Befehlswort in 4er-Gruppen mit Hex-Ziffer | Bit-Zuordnung wie die Abbildung „Immediate Encoding Variants“ in [RV-Unpriv]; Darstellung und Farben sind eigene Idee | ○ |
| `rv.Registers`, Pseudobefehle | ABI-Namen (`ra`, `sp`, `a0`, `s0` …), Pseudobefehle | [RV-psABI] (Calling Convention); [RV-ASM] (Tabelle der Pseudobefehle) | ◐ |
| `EncoderLlvmTest` | **Differentialtest**: gleiche Befehle durch den eigenen Encoder und durch `llvm-mc` schicken und die Ergebnisse vergleichen | Prinzip: [McKeeman98]; bekannt durch Csmith: [YCER11]. Werkzeug: [LLVM-MC] | ✔ (llvm-mc im Test genannt) |

## Kontrollstrukturen (`exercise.control`)

| Klasse | Verfahren | Quelle | Beleg |
|---|---|---|---|
| `ProgramGenerator` | Zufallsprogramme nach Form, **Generate-and-Test** (Verwerfungsmethode): Kandidaten verwerfen, die nicht enden, deren Schleifen nicht 2–6 Mal laufen oder zu große Werte liefern | verwandt: Csmith erzeugt zufällige C-Programme mit garantiert wohldefiniertem Ablauf [YCER11] | ○ (gleiche Idee, anderer Zweck) |
| `Ast`, `Interpreter` | AST aus Records/sealed interfaces, Auswertung durch rekursives Durchlaufen des Baums (Tree-Walking-Interpreter); 32-Bit-Arithmetik mit Überlauf wie auf RISC-V | [Nystrom21, Kap. 5 „Representing Code“ und Kap. 7 „Evaluating Expressions“]. Überlauf: in C ist Überlauf bei `int` undefiniert [ISO-C, Abschn. 6.5]; hier wird bewusst wie RISC-V gerechnet (modulo 2³²) [RV-Unpriv] | ○ |
| `RiscvRenderer` (`LoopScheme` TOP / BOTTOM / DO) | Zwei Übersetzungsschemata für `while`/`for`: Prüfung oben mit Rücksprung unten, oder zuerst nach unten springen (Schleifeninversion); `do-while` mit bedingtem Rücksprung; Sprung bei „wahr“ oder „falsch“ | [HH21, Kap. 6] (if/else, Schleifen in RISC-V); [PH20, Kap. 2]; allgemein: [ASU06, Kap. 6 (Zwischencode, Kontrollfluss)] | ○ |
| `ControlExercise`, Selbstkontrolle (Simulator aus `runner` == Interpreter) | Jede Aufgabe wird auf zwei Wegen gerechnet und verglichen | Differentialtest [McKeeman98]; zwei unabhängige Umsetzungen: [Avizienis85] | ○ |

## Funktionen und Stack (`exercise.functions`)

| Klasse | Verfahren | Quelle | Beleg |
|---|---|---|---|
| `ConventionCheck`, `CallingConvention`, `RiscvMachine#runStreng` | Aufrufkonvention: `ra`, `sp`, `s0`–`s11` müssen erhalten bleiben, `t0`–`t6`, `a1`–`a7` nicht. Strenger Modus überschreibt Caller-saved-Register bei jedem Rücksprung mit Zufallswerten | [RV-psABI] (Procedure Calling Convention); [HH21, Kap. 6], [PH20, Kap. 2]. Idee „Aufrufkonvention zufällig testen“: [Lindig05] | ◐ (psABI), ○ (Lindig) |
| `StackTrace`, `RecursiveFunction`, `ComposedRecursion`, `RecursionToAssembler`, `AsmText` | Stackrahmen mit Prolog/Epilog, Rekursion in RISC-V, Adressen wie in RARS (deshalb keine Pseudobefehle im Listing) | [HH21, Kap. 6] (Funktionsaufrufe, Stack); [RARS] | ✔ (RARS im Kommentar), ◐ (Harris) |
| `RecursionForms` | Klassische Rekursionen: Fakultät/Produkt, Fibonacci, Euklid (ggT), Collatz, Binomialkoeffizient, Ziffernsumme | Euklid: [Knuth97, Abschn. 4.5.2]; sonst Standardbeispiele, z. B. [CLRS22] | ○ |
| `CallChain`, `CallToAssembler` | Blattfunktion + Aufrufer; Kombinationen, die nicht schnell enden, werden verworfen (wie `ProgramGenerator`) | [HH21, Kap. 6]; Generate-and-Test wie bei `ProgramGenerator` | ○ |
| `ComposedRecursion`, `ComposedLoop` | Funktionen und Schleifen aus Bausteinen, unpassende werden verworfen (wie `ProgramGenerator`) | verwandt: [YCER11] | ○ |
| `ShiftArithmetic` | Multiplikation mit Konstanten durch Shifts und Additionen/Subtraktionen (`n·(2^p−2^q)`); Division durch 2^k mit Vorzeichen (vorher Korrektur, damit Richtung 0 gerundet wird wie in C) | [Warren13, Abschn. 8–4 „Multiplication by Constants“ und 10–1 „Signed Division by a Known Power of 2“]; [Bernstein86]; Rundung Richtung 0: [ISO-C, Abschn. 6.5.5] | ○ |
| `ArrayToAssembler` | Arrays mit `la`/`lw`/`sw`, Schleife über Index | [HH21, Kap. 6] | ○ |

Bei einigen Klassen ist die genaue Vorlage noch offen: [Offene Punkte](../../../SOURCES.md#offene-punkte).

## Speicherhierarchie (`exercise.memory`)

| Klasse | Verfahren | Quelle | Beleg |
|---|---|---|---|
| `CacheModel`, `CacheParameters`, `CacheSimulation`, `CacheProgram` | 32-Bit-Adresse = Tag \| Set \| Block-Offset \| Byte-Offset; direct-mapped bis vollassoziativ; LRU-Ersetzung | [HH21, Kap. 8]; zweites Lehrbuch: [PH20, Kap. 5] | ✔ in `CacheModel` und `CacheProgram` (Kap. 8.3); ◐ in `CacheParameters`, `CacheSimulation` |
| Miss-Arten in `CacheSimulation` | Compulsory / Capacity (Vergleich mit gleich großem vollassoziativem LRU-Cache) / Conflict (Rest) | Einführung der „3 Cs“: [Hill87]; Messverfahren mit vollassoziativem Vergleichs-Cache: [HS89] | ◐ (H&H nennt dieselbe Einteilung) |
| `CacheSimulation#lruUnabhaengig` | Zweite, absichtlich anders geschriebene LRU-Simulation als Kontrolle | Zwei unabhängige Umsetzungen vergleichen: [Avizienis85] | ○ |
| `WritePolicy` | Write-Back/Write-Allocate gegen Write-Through/No-Allocate, Dirty-Bits | [HH21, Kap. 8], [PH20, Kap. 5] | ◐ |
| `AccessTime` | AMAT = Zugriffszeit + Miss-Rate · Miss-Penalty, mehrstufig; Rechnung exakt mit `BigDecimal`, zweite Kontrollrechnung mit Brüchen | [HH21, Gl. 8.2]; [HP17, Anhang B]; zwei Rechenwege: [Avizienis85] | ✔ (Javadoc nennt H&H Gl. 8.2) |
| `VirtualMemory` | Seitentabelle, VPN/PPN/Offset, TLB | [HH21, Kap. 8.4]; [PH20, Kap. 5] | ✔ |

Zum Nachprüfen einzelner Aufgaben eignen sich der Cache-Simulator in [Ripes] und das Werkzeug „Data Cache Simulator“ in RARS/MARS ([RARS], [MARS06]).

## Prozessor und Automat (`exercise.cpu`, `fsm`)

| Klasse | Verfahren | Quelle | Beleg |
|---|---|---|---|
| `SingleCycleTiming` | Ein-Takt-Prozessor: Taktzeit = längster Pfad aller unterstützten Befehle (mit `lw` immer `lw`) | [HH21, Kap. 7] (Ein-Takt-Prozessor, Performance); [PH20, Kap. 4] | ◐ (im Code „wie im bisherigen Testat“, kein Buch genannt) |
| `MulticycleFsm` | Mehrtakt-Steuerwerk mit Zuständen S0–S10 und Steuersignalen | [HH21, Kap. 7] (Multicycle Processor) | ✔ |
| `Datapath`, `NewInstructionFsm` | Datenpfad symbolisch modelliert. `shortest` sucht alle kürzesten Steuerfolgen mit **iterativer Tiefensuche** (Iterative Deepening: Tiefensuche mit Grenze 1, 2, 3, …; die erste Grenze mit Treffer liefert alle kürzesten Folgen). Es werden nur Schritte probiert, die Teilwerte der gewünschten Wirkung berechnen. | Suche: [Korf85]. Datenpfad: [HH21, Kap. 7] | ✔ (Datenpfad, H&H im Javadoc), ○ (Suche) |
| `FsmSearch` | Tiefenbeschränkte Suche „ist die Wirkung in höchstens n Zuständen noch erreichbar?“ mit Merktabelle (Memoization, Schlüssel = Lage + Restzahl) | [Korf85]; Memoization: [CLRS22, Kap. 14 (Dynamische Programmierung)] | ○ |
| `FsmDatapath`, `FsmValue`, `FsmSignals` | Symbolische Werte in kanonischer Form (`rs1+imm`, feste Reihenfolge der Summanden) zum Vergleichen | Datenpfad: [HH21, Kap. 7]. Die kanonische Form ist eine Standardtechnik, keine einzelne Quelle. | ✔ (H&H), ○ (Normalform) |
| `FsmTrainer`, `FsmFeedback` | Erste fehlerhafte Stelle melden, Hinweise aus dem Vergleich mit dem ähnlichsten passenden Zustand, keine Musterlösung zeigen | Einordnung von automatischem Feedback: [KJH19] | ○ |
| `PipelineHazards` | 5-stufige Pipeline, Registerfeld schreibt in der ersten und liest in der zweiten Takthälfte, Forwarding nach Execute, Stall bei Load-Use; Umordnung nur ohne vertauschte RAW/WAR/WAW-Abhängigkeit | [HH21, Kap. 7] (Pipelined Processor, Hazards); [PH20, Kap. 4]; Abhängigkeiten RAW/WAR/WAW: [HP17, Kap. 3] | ✔ (H&H im Kommentar) |

Zum Nachprüfen der Pipeline-Aufgaben (Forwarding, Stalls) eignet sich [Ripes].

## Verwandte Werkzeuge

Diese Programme machen Ähnliches und eignen sich, um einzelne Aufgaben oder Lösungen von Hand gegenzuprüfen.

| Werkzeug | Wofür | Quelle |
|---|---|---|
| RARS | Referenz für Adressen, Startwerte, ecalls; Cache-Simulator | [RARS] |
| MARS | Vorgänger von RARS (MIPS), Herkunft der ecall-Nummern | [MARS06] |
| Ripes | Pipeline mit Forwarding/Stalls und Caches grafisch ansehen | [Ripes] |
| `llvm-mc` | Kodierung einzelner Befehle prüfen | [LLVM-MC] |
