# Aufgabentypen im Detail

Modelle, Zufallsparameter und Selbstkontrollen je Paket. Überblick und „Neuer Aufgabentyp“: [ENTWICKLUNG.md](../ENTWICKLUNG.md).

## Kontrollstrukturen (`exercise.control`)

```
ProgramGenerator ──► Program (AST) ──► Interpreter ──► Endwerte, Durchläufe, if-Ablauf
                          │
                          ├──► CRenderer      ──► C-Code
                          └──► RiscvRenderer  ──► RISC-V (zufälliges Übersetzungsschema)
                                                     │
                     Selbstkontrolle bei jeder Aufgabe: Probelauf-Simulator(Assembler) == Interpreter(C)
```

- Formen (`Shape`): `if-if`, `if-elseif` (if / else if / else), `if-else`, `while`, `for`,
  `do-while`. Keine Verschachtelung. Jedes Programm beginnt mit zwei Konstanten und einer
  Multiplikation (M-Extension).
- Der Generator verwirft Programme, die nicht enden, deren Schleifen nicht 2–6 Mal laufen oder
  bei denen (bei `if-if`) kein Zweig greift.
- Variablennamen, Register, Vergleichsoperatoren, Konstanten und Übersetzungsschema
  (Prüfung oben/unten, Sprung bei wahr/falsch) sind zufällig. Marken heißen `L1`, `L2`, …
- C → RISC-V: Die Musterlösung sichert ein benötigtes Hilfsregister auf dem Stack.
- Die Aufgaben bestehen nur aus der Aufgabenstellung; es gibt keine Zusatz- oder Theoriefragen.

## Funktionen und Speicher (`exercise.functions`, Testat 2)

| Aufgabe | Zufällig | Gefragt | Selbstkontrolle |
|---|---|---|---|
| `rekursion` – Rekursive Funktion in RISC-V | Form (12 Stück, Parameter `rekursion:<form>`): prod, summe, linear, fib, fib_mul (klassisch, ein Argument), potenz (x, n), ggt (Euklid oder Anzahl Schritte), ziffern (Ziffernsumme/-anzahl zur Basis 10, 8, 5), bits (`n & m`, `n >> s`), collatz (zwei Aufrufstellen), binom (zwei Argumente, zwei Aufrufe, 3 s-Register), bereich (a..b); Konstanten, Name, Argumente für main | Funktion nach Aufrufkonvention + Hauptprogramm | Werte aus dem C-Interpreter; Musterlösung im Simulator für alle Kontrollargumente, auch im strengen Modus; `sp` und s0–s11 unverändert |
| `aufruf` – Funktionsaufrufe in RISC-V | Blattfunktion g (if/else, max/min/Abstand, for-Summe, wiederholtes Abziehen, Begrenzen, Potenz-Schleife) × Aufrufer f (`summe`: for mit s += g(..), `zaehlen`: if (g(..) > K), `iteration`: x = g(x) bis x ≤ K, `zwei_aufrufe`: u = g(..), v = g(..), if/else, `bedingt`: while mit g nur bei geraden/ungeraden n); Konstanten, Argumentausdrücke, Namen | g und f nach Aufrufkonvention + Hauptprogramm | wie `rekursion`; Kombinationen, die nicht schnell enden oder zu große Werte liefern, werden verworfen |
| `stack` – Stack nachvollziehen | Funktion (eine Rekursion), n, Start-`sp`, Start-`s0` | `sp` und Stackinhalt beim ersten Basisfall (Haltepunkt), Ergebnis | Simulator-Haltepunkt == erwarteter Aufbau der Stackrahmen |
| `array` – Arrays im Speicher | Form (Skalarprodukt, Summe > k, Maximum, Zählen, Umrechnen, Umdrehen, Präfixsumme), Werte | C-Schleife → RISC-V mit `la`/`lw`/`sw` | Simulator == C-Interpreter (Probelauf) |
| `shift` – Multiplikation/Division durch Shift | n·c (zwei Bits), n·c (2^p − 2^q), n / 2^k | ohne `mul`/`div` | Simulator == Java-Arithmetik für viele n (inkl. negative, MIN/MAX) |

**Strenger Modus.** `RiscvMaschine.runStreng` überschreibt bei jedem Rücksprung (`jalr zero, 0(ra)`) alle Register,
die eine Funktion nicht erhalten muss (t0–t6, a1–a7), mit Zufallswerten. Eine Lösung, die sich nach einem Aufruf noch auf
ein t- oder a-Register verlässt, fällt dabei auf, auch wenn die aufgerufene Funktion das Register zufällig nicht verändert.
`ConventionCheck.pruefe` lässt jede Musterlösung normal und zweimal streng laufen.
Der strenge Modus im Probelauf (`--streng`) ist eine andere Prüfung: Er meldet Verstöße direkt mit Zeile,
statt Register zu überschreiben. Alle Musterlösungen von `rekursion`, `aufruf` und `stack` laufen auch dort ohne Meldung.

Die Musterlösungen verwenden nur echte Befehle (`addi` statt `li`, `jal ra` statt `call`, `jalr zero, 0(ra)` statt `ret`),
damit die Adressen im Listing der Stack-Aufgabe genau wie in RARS stimmen. `RecursiveFunction`, `RecursionForms`, `CallChain`, `ConventionCheck` und `AsmText` sind
Hilfsklassen; geprüft wird mit dem Simulator aus `probelauf`.

## Speicherhierarchie (`exercise.memory`, Testat 4)

Grundlage ist Harris & Harris, Kap. 8: 32-Bit-Byteadressen, Wörter zu 4 Byte, Adresse = Tag | Satz | Block-Offset | Byte-Offset,
Ersetzung LRU (neuer Block in den freien Weg mit der kleinsten Nummer), Misses eingeteilt in Compulsory (erster Zugriff auf den
Block), Capacity (auch ein gleich großer voll assoziativer LRU-Cache verfehlt) und Conflict (Rest).

| Aufgabe | Zufällig | Gefragt | Selbstkontrolle |
|---|---|---|---|
| `cache-bits` – Cache-Parameter | Kapazität 1–256 KiB, Block 8–64 Byte, N (direkt, 2/4/8-fach, voll bis 4 KiB), Write-Back/-Through, Adresse; Parameter `vorwaerts`/`rueckwaerts` | B, S, Bitbreiten, Speicherbedarf in Bit, Zerlegung einer Adresse; rückwärts: aus der Aufteilung Block, S, B, Kapazität und Aufteilung bei doppeltem N | Zerlegung per Division == per Bitmaske, ergibt zusammengesetzt die Adresse |
| `cache-sim` – Zugriffsfolge | kleiner Cache (8/16 Wörter, Block 1–4 Wörter), Parameter `direkt`/`assoziativ`/`voll`; 10–12 Adressen mit Konflikten und Lokalität | Satz, Tag, Hit/Miss, Miss-Art je Zugriff, Endinhalt, Miss-Rate | zweite, anders geschriebene LRU-Simulation; Folge muss Hits, Verdrängung und Conflict- (bzw. Capacity-) Misses enthalten |
| `cache-prog` – Miss-Rate eines Programms | `schleife`: RISC-V-Schleife mit festen `lw`-Adressen (wie H&H 8.3), `array`: C-Schleife über zwei Arrays mit/ohne Satzkonflikt | Miss-Rate für Cache A (direkt) und B (2-fach bzw. voll), Anzahl je Miss-Art | Adressfolge des Modells == Speicherzugriffe, die der RISC-V-Simulator beim Ausführen aufzeichnet |
| `amat` – mittlere Zugriffszeit | t, Miss-Raten, L2, Hauptspeicher, Ziel-AMAT, Anteil Lade-/Speicherbefehle, Takt | AMAT mit L1, mit L2, nötige Miss-Rate, CPI und Laufzeit | exakt mit BigDecimal, zweite Rechnung in ganzen Zahlen |
| `schreiben` – Schreibstrategien | 4 Blöcke à 1–2 Wörter, 8–10 `lw`/`sw` | Hit/Miss bei Write-Through/no-allocate und Write-Back/allocate, Rückschreiben, Zahl der Speicherzugriffe, Dirty-Blöcke | eigene Zählung über Tabelle Satz → (Tag, dirty) und Invarianten |
| `vm` – virtueller Speicher | physische Adressbreite 24–30 Bit, Seiten 1–16 KiB, Seitentabellen-Ausschnitt, TLB | Offset/VPN/PPN, Seitenzahlen, Größe der Seitentabelle, Übersetzung (TLB-Treffer, Seitentabelle, Seitenfehler) | Übersetzung per Bits == per Division, TLB passt zur Seitentabelle |

Die Lehrbuchwerte aus H&H (Schleife 5 × `lw 0x4, 0xC, 0x8` → 3/15; `lw 0x4, 0x24` → 10/10 direkt, 2/10 2-fach) sind als Tests hinterlegt.

## Prozessor (`exercise.cpu`)

| Aufgabe | Zufällig | Gefragt |
|---|---|---|
| `eintakt` – Rechenleistung und kritischer Pfad | Programm (3–5 Befehle, in ~40 % ohne `lw`), Verzögerungszeiten | Takte, Pfad eines Befehls, Tc, Gesamtzeit |
| `mehrtakt` – Erweiterung des Steuerwerks | gegebene FSM (`lw`, evtl. + eine Klasse), zu ergänzender Befehl | neue Zustände + Übergänge, Steuersignale, Takte |
| `mehrtakt-neu` – Neuer Befehl im Mehrtakt-Steuerwerk | Befehl aus dem Katalog (meist ausgedacht, custom-Opcode), gegeben nur Fetch/Decode oder zusätzlich `lw` | neue Zustände + Übergänge, Steuersignale, Takte (minimal) |
| `hazards` – Datenkonflikte in der Pipeline | Programm aus 5–6 Befehlen ohne Sprünge | RAW-Abhängigkeiten, minimale `nop`s ohne Forwarding, Stalls + Pipeline-Diagramm mit Forwarding, Umordnung ohne Stall |

Modell (bitte mit der Vorlesung abgleichen, Änderungen jeweils an einer Stelle):

- **Eintakt** (`SingleCycleTiming.Kind`): Pfade wie im bisherigen Testat 2 (ohne Ergebnis-Mux
  und Extend-Einheit). Logikbefehle (`and`, `or`, …) laufen über die ALU; das AND-OR-Gatter
  liegt im `beq`-Pfad (Sprunglogik). Tc = langsamste Befehlsklasse des **Prozessors**
  (immer `lw`), nicht des Programms. Die Lösung weist darauf hin, wenn `lw` im Programm fehlt.
- **Mehrtakt** (`MulticycleFsm.State`): Zustände S0–S10 und Steuersignale wie im Harris &
  Harris (RISC-V Edition). Die FSM wird als TikZ gezeichnet, neue Teile in der Lösung farbig.
  Das Schaltbild des Mehrtakt-Prozessors ist **nicht** enthalten (bei Bedarf als Bild ergänzen).
- **Neuer Befehl** (`NewInstructionFsm`, `Datapath`): Die Lösung wird berechnet, nicht
  nachgeschlagen. `Datapath` modelliert den Mehrtakt-Datenpfad symbolisch (pro Takt eine
  ALU-Operation, ein Speicherzugriff, ein Registerschreibzugriff; ALU-Ergebnis im selben Takt nur in
  den PC, sonst über ALUOut) und sucht die kürzeste Steuerfolge für die Wirkung des Befehls.
  Vorhandene Zustände werden wiederverwendet, wenn Signale und Nachfolger passen; Zustände mit
  den Signalen eines Vorlesungszustands (S2, S3, S4, S5, S7) behalten dessen Namen, sonst S11, S12, …
  Kontrolle: Das Modell findet für lw/sw/jal/add/addi genau die Taktzahlen der Vorlesung, und jede
  Lösung wird mit konkreten Zahlen simuliert (unbenutzte Signale = Zufall). Neuer Befehl: Eintrag in
  `NewInstructionFsm.CATALOG` mit seiner Wirkung, z. B. `new Goal("pc+4", "M[rs1+imm]", null, null)`
  für `rd ← PC+4; PC ← Mem[rs1+imm]`. Nicht umsetzbare Befehle (z. B. zwei Registerschreibzugriffe)
  findet die Suche nicht und sie werden verworfen.
- **Pipeline** (`PipelineHazards`): Registerfeld schreibt in der ersten, liest in der zweiten
  Takthälfte (ohne Forwarding: Abstand ≥ 3). Forwarding in die EX-Stufe; Stall nur bei `lw`
  mit direkt folgendem Verbraucher (auch `sw`). Der Generator nimmt nur Programme mit
  ≥ 2 Konflikten ohne Forwarding, ≥ 1 Load-Use-Stall und einer Umordnung ohne Stall.
  Zulässige Umordnung: keine RAW/WAR/WAW-Abhängigkeit umgedreht, `sw` nicht über `lw`/`sw`.

Selbstkontrolle (`CpuTest`): Pipeline-Takte gegen eine taktgenaue Simulation mit
Hazard-Einheit, `nop`s ausreichend und minimal, jede zulässige Umordnung liefert dieselben
Register- und Speicherwerte, Takte der Mehrtakt-Befehle (lw 5, sw/R/I/jal 4, beq 3).

## LaTeX-Vorlage (TU-Klasse `tudaexercise`)

Das erzeugte ShareLaTeX-Projekt:

| Datei | Inhalt | Quelle |
|---|---|---|
| `main.tex` | Aufgabenblätter, `solution=false` | erzeugt |
| `loesungen.tex` | dieselben Blätter mit Lösungen, `solution=true` | erzeugt |
| `praeambel.tex` | gemeinsame Präambel nach TU-Vorlage | `src/main/resources/latex/` |
| `kopf.tex` | Kurztitel, Autor:innen, Semester für die Titelbox | `src/main/resources/latex/` |
| `riscv.tex` | `listings`-Stil für RISC-V | `src/main/resources/latex/` |
| `zusatz.tex` | Pakete, die die Aufgaben dieses Testats brauchen (`Exercise.preamble()`) | erzeugt |
| `blaetter/NNNNNN.tex` | ein Blatt pro Matrikelnummer: Titelbox + `task`/`solution` | erzeugt |

Beide Hauptdateien binden dieselben Blätter ein; nur die Klassenoption `solution` entscheidet,
ob die `solution`-Umgebungen gedruckt werden. Semester oder Autor:innen ändern: `kopf.tex`
(in `src/main/resources/latex/` dauerhaft oder direkt im ShareLaTeX-Projekt).

Die Klasse, die TU-Schriften und `tuda_logo.pdf` müssen in der TeX-Installation vorhanden sein
(auf dem ShareLaTeX der TU der Fall). Fehlt das Logo, `tuda_logo.pdf` ins Projekt hochladen.
