# Quellen: Code-Runner

Kürzel wie `[HH21]` sind in [SOURCES.md](../../../SOURCES.md) aufgelöst. Die Spalte „Beleg“ sagt, wie sicher die Zuordnung ist:
✔ stand schon vor dieser Liste im Code · ◐ Verfahren entspricht der Quelle eindeutig · ○ allgemeine Technik oder verwandtes Vorbild.

## Parser und Simulatoren (`runner`)

| Klasse | Verfahren | Quelle | Beleg |
|---|---|---|---|
| `RiscvParser` | Assembler mit **zwei Durchgängen**: erst Marken und Adressen sammeln, dann Sprungziele auflösen; Pseudobefehle (`li` mit großem Wert = `lui` + `addi`); `.text`/`.data`; Adressen und Ausrichtung wie in RARS; alle Fehler mit Zeilennummer sammeln | [RARS]; Pseudobefehle: [RV-ASM]. Zwei-Pass-Assembler allgemein: [Beck97, Kap. 2]; [Larus, Abschn. A.2] | ✔ (RARS), ○ (Zwei-Pass) |
| `RiscvMachine` | Fetch-Decode-Execute-Schleife, Speicher als Byte-Map, Schrittlimit gegen Endlosschleifen | Semantik: [RV-Unpriv] | ✔ |
| `RiscvMachine` (Startwerte, ecall) | `sp = 0x7FFFEFFC`, `gp = 0x10008000`; ecall 1, 4, 10, 11, 34 wie in MARS, 93 (exit) wie unter Linux | [RARS], [RARS-Ecalls]. Speicheraufteilung stammt aus den MIPS-Simulatoren: [MARS06], [Larus, Abschn. A.5] | ✔ (RARS), ○ (MIPS-Herkunft) |
| `RiscvMachine` (`DIV`/`REM`) | Division durch 0 ergibt −1 bzw. den Dividenden; `MIN / −1` ergibt `MIN` bzw. Rest 0 | [RV-M] (Tabelle zu Division durch 0 und Überlauf) | ◐ |
| `CallingConvention` | Während des Laufs Aufrufe und Rücksprünge verfolgen und Verstöße melden | [RV-psABI]; [Lindig05] | ◐ |
| `CallTracker`, `RegisterUse` | Offene Aufrufe auf einem Stapel mitführen; für Stack-Wörter und Register merken, welcher Aufruf sie geschrieben hat, und so den ersten falschen Rücksprung oder verlorenen Wert erklären | Rolle von `ra`, `sp` und der Register: [RV-psABI]; Gestaltung der Meldungen: [Becker19] | ○ |
| `AssemblerHints` | Erklärungen für Befehle und Schreibweisen aus ARM und MIPS, eigene Zusammenstellung | Pseudobefehle: [RV-ASM]; Gestaltung der Meldungen: [Becker19] | ○ |
| `CParser` (Lexer + Parser) | Von Hand geschriebener **Recursive-Descent-Parser**; Binärausdrücke über eine Tabelle von Prioritätsstufen (`STUFEN`), je Stufe eine Schleife (links-assoziativ) | [Nystrom21, Kap. 6 „Parsing Expressions“]; [Norvell] (dort „klassische Lösung“; hier als Tabelle statt einer Methode je Stufe). Prioritäten der Operatoren: [ISO-C, Abschn. 6.5] | ◐ |
| `CParser#aehnlich`, `#abstand` | „Meinten Sie …?“ per **Edit-Distanz**: dynamische Programmierung (Wagner-Fischer) mit Einfügen, Löschen, Ersetzen und Vertauschen benachbarter Zeichen. Genau genommen ist das die eingeschränkte Variante („Optimal String Alignment“), nicht die volle Damerau-Levenshtein-Distanz; bei Schwelle 1 bzw. 2 macht das praktisch keinen Unterschied. | Algorithmus: [WF74]; Distanz: [Levenshtein66]; Vertauschung: [Damerau64]. Vorbild für die Art der Hinweise: „did you mean“ in GCC/Clang | ✔ (Kommentar „Levenshtein“), ○ (GCC) |
| `CParser` Hinweise (`if (x = 0)`, `1 < x < 3`, `;` nach `if (...)`) | Typische Anfängerfehler als Hinweis statt als Fehler | GCC-Warnungen `-Wparentheses` (in `-Wall`) und `-Wempty-body` (in `-Wextra`): [GCC-Warn]. Gestaltung von Fehlermeldungen für Anfänger: [Becker19] | ✔ (Kommentar „wie gcc -Wall“), ○ (Becker) |
| `JavaPythonHints`, `ForeignSyntax`; `CParser` Hinweise (`2 ^ 3`, irreführende Einrückung, Aufruf vor der Funktion) | Erklärungen für Gewohnheiten aus Java und Python (`arr.length`, for-each, `elif`, …), eigene Zusammenstellung | GCC-Warnungen `-Wmisleading-indentation` und `-Wimplicit-function-declaration` (beide in `-Wall`): [GCC-Warn]; `2 ^ 3` wie `-Wxor-used-as-pow` (ab GCC 13). Gestaltung der Meldungen: [Becker19] | ✔ (Kommentare „gcc -W…“), ○ (übrige) |
| `CChecker` | Eigener Durchlauf über den Baum vor dem Start: Namen mit einem Stapel von Blöcken auflösen, Argumente und `int`/Array prüfen; jeder unbekannte Name einmal je Funktion | [Nystrom21, Kap. 11 „Resolving and Binding“]; Sichtbarkeit und Aufrufe: [ISO-C, Abschn. 6.2.1 und 6.5.2.2]. Vorbild für „einmal je Funktion“: GCC | ○ |
| `CInterpreter`, `PrintfFormat` | Tree-Walking-Interpreter, 32-Bit-`int` mit Überlauf, Division rundet Richtung 0, Schrittlimit („Fuel“) gegen Endlosschleifen, Rekursionsgrenze; `printf` mit Breite/Flags | [Nystrom21, Kap. 7–10]; Division: [ISO-C, Abschn. 6.5.5]; `INT_MIN / −1` ist in C undefiniert, hier wie [RV-M]; `printf`: [ISO-C, Abschn. 7.21.6.1] | ○ |
| `Message`, `CodeRunner`, `Report` | Fehler und Hinweise mit Zeile/Spalte, gleiche Hinweise nur einmal je Zeile | [Becker19] (Empfehlungen für Fehlermeldungen) | ○ |
| `LargeStack` | Lauf in einem Thread mit 512 MB Stack für tiefe Rekursion | [JavaThread] (Konstruktor mit `stackSize`) | ○ |
