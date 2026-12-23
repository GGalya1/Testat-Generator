# Quellen: Generator und Webseite

Kürzel wie `[HH21]` sind in [SOURCES.md](../../../SOURCES.md) aufgelöst. Die Spalte „Beleg“ sagt, wie sicher die Zuordnung ist:
✔ stand schon vor dieser Liste im Code · ◐ Verfahren entspricht der Quelle eindeutig · ○ allgemeine Technik oder verwandtes Vorbild.

## Grundidee: individuelle Aufgaben

| Teil | Verfahren | Quelle | Beleg |
|---|---|---|---|
| `Testat`, `Exercise#generate`, `SeedDeriver` | Jede Person bekommt eine eigene Variante derselben Aufgabe: feste Aufgabenform, zufällige Parameter, Lösung wird berechnet. In der Literatur heißt das „parametrisierte Aufgaben“ bzw. „Automatic Item Generation“. | [BS05] (QuizPACK: parametrisierte C-Aufgaben, Lösung durch Ausführen des Codes); [WHZ15] (PrairieLearn: Fragegeneratoren mit zufälligen Parametern) | ○ |
| Webseite „Testate“ | Beliebig viele neue Varianten zum Üben, mit Lösung | [WHZ15] | ○ |

## Zufall und Seeds

| Klasse | Verfahren | Quelle | Beleg |
|---|---|---|---|
| `util.JdkRandom` | 48-Bit-LCG mit Multiplikator `0x5DEECE66D`, Addend `0xB`; `nextInt(bound)` mit Verwerfen zur Gleichverteilung. Die Javadoc von `java.util.Random` schreibt diese Algorithmen allen Java-Implementierungen vor; deshalb darf man sie nachbauen und bekommt dieselbe Folge. | [JavaRandom]; LCG allgemein: [Knuth97, Abschn. 3.2.1]. Verwandt (schnelleres Verwerfen): [Lemire19] | ✔ (Klasse nennt `java.util.Random`, keine Literatur) |
| `JdkRandom#mischen` | Entspricht `Collections.shuffle`: Fisher-Yates in der Variante von Durstenfeld (von hinten nach vorn, Tausch mit zufälliger Position davor) | [Durstenfeld64]; [Knuth97, Abschn. 3.4.2, Algorithmus P] | ◐ |
| `sheet.Testat#subSeed` | Seed je Aufgabenposition = SplitMix64: `z = seed + (i+1)·0x9E3779B97F4A7C15`, dann `(z ^ z>>>30)·0xBF58476D1CE4E5B9`, `(z ^ z>>>27)·0x94D049BB133111EB`, `z ^ z>>>31`. Konstanten **und** Shifts sind dieselben wie in Vignas Referenzcode. `subSeed(seed, i)` ist also genau die (i+1)-te Ausgabe von SplitMix64 mit Startwert `seed`. | [Vigna]; Ursprung: [SLF14]. Verwandte Idee „Zufallszahl = Funktion(Schlüssel, Zähler)“: [SMDS11] | ◐ (Kommentar sagt nur „SplitMix64-Mischung“) |
| `io.SeedDeriver` | Seed = erste 8 Byte von HMAC-SHA256(Schlüssel, `thema\|matrikel`), oberstes Bit gelöscht (63 Bit): deterministisch, ohne Schlüssel nicht vorhersagbar. Ohne Schlüssel: `SecureRandom`. | HMAC: [RFC2104]; SHA-256: [FIPS180-4]; Testvektoren zum Nachprüfen: [RFC4231]. HMAC-SHA256 selbst kommt aus `javax.crypto.Mac`. | ✔ (Name HMAC-SHA256 im Code, kein RFC) |
| `rv.InstanceGenerator` | Zufällige Operanden aus festen Wertebereichen, Gleichverteilung über `nextInt(hi-lo+1)` | keine eigene Quelle nötig (Standardtechnik). Textbasis `0x00400000` wie in [RARS] | ✔ (RARS im Kommentar) |

## Dateiformate

| Klasse | Verfahren | Quelle | Beleg |
|---|---|---|---|
| `io.OutputWriter#feld` | CSV-Felder in Anführungszeichen, `"` verdoppelt (Trennzeichen `;` wegen deutschem Excel) | [RFC4180] | ✔ |
| `io.OutputWriter#writeZip` | ZIP über `java.util.zip` | [JavaZip] | ○ |
| `web/zip.js` | ZIP von Hand ohne Kompression („stored“); Bit 11 im Header = Dateinamen in UTF-8; DOS-Zeit/-Datum im Header; CRC-32 mit Tabelle (Polynom `0xEDB88320`, reflektiert) | Format: [APPNOTE] (Aufbau, Datum/Zeit im MS-DOS-Format, Bit 11 für UTF-8). CRC-32: [RFC1952, Abschn. 8] | ◐ |
| `io.WerkFile` | Zeilenformat mit Kommentaren, BOM-Entfernung, Fallback ISO-8859-1 | eigene Konvention, keine Quelle | ○ |
| `web.Json` | Minimaler JSON-Schreiber ohne Bibliothek (wegen TeaVM) | JSON-Syntax: [RFC8259] | ○ |
| `web/page.js` | Einstellungen in `localStorage`, Hell/Dunkel nach `prefers-color-scheme` | [MDN-Storage], [MDN-ColorScheme] | ○ |

## Tests

| Test | Technik | Quelle |
|---|---|---|
| `FingerprintTest` | **Golden Master / Charakterisierungstest**: SHA-256 der Ausgabe je Vorlage; gleicher Seed muss dasselbe Blatt ergeben | [Feathers04, Kap. 13 (Characterization Tests)]; SHA-256: [FIPS180-4] |
| `WebReferenceTest` + `web/test/smoke.mjs` | **Differentialtest** JVM gegen JavaScript (TeaVM), Zeichen für Zeichen | [McKeeman98]; [YCER11] |
| `JdkRandomTest` | `JdkRandom` gegen `java.util.Random` | Differentialtest, wie oben |
| `CodeRunnerTest`, `ConventionCheck`, Selbstkontrollen in den Aufgaben | Zwei unabhängige Rechnungen vergleichen (z. B. Simulator gegen C-Interpreter, zwei LRU-Simulationen, `BigDecimal` gegen Brüche) | [McKeeman98]; [Avizienis85] |
| Viele Seeds je Aufgabentyp, `FsmTrainerTest` (über 15 000 veränderte Lösungen) | **Zufallstests mit Eigenschaften** („für alle Seeds gilt …“) statt einzelner Beispiele | [CH00] (QuickCheck, eigenschaftsbasiertes Testen) |
| `EncoderLlvmTest` | Differentialtest gegen `llvm-mc` | siehe [Aufgaben](exercises.md#risc-v-kodierung-rv-exerciseencoding-latex) |
| `CpuTest` | Pipeline-Takte gegen eine taktgenaue Simulation mit Hazard-Einheit | [HH21, Kap. 7]; Prinzip wie [McKeeman98] |

## Webseite und Build

| Teil | Technik | Quelle |
|---|---|---|
| `web.WebApi` | Java-Code wird mit **TeaVM** nach JavaScript übersetzt; Export mit `@JSExport`; nur Strings/JSON über die Grenze | [TeaVM] (auch im Projekt verlinkt), [TeaVM-Modules] |
| `JdkRandom`, `CacheSimulation` (eigener `hashCode`), `LinkedHashSet` statt `distinct()` | Abweichungen von TeaVM gegenüber dem JDK umgehen | eigene Beobachtung, durch `WebReferenceTest` abgesichert. Dass der `hashCode` eines `record` nicht festgelegt ist: [JavaRecord] |
| `generator-worker.js`, `connection.js` | Generator läuft in einem **Web Worker** (Modul-Worker), damit die Seite nicht blockiert; ohne Modul-Worker direkt auf der Seite | [MDN-Workers]; Modul-Worker: [WebDev-ModuleWorkers] |
| `web/bootstrap/`, Klassen in den HTML-Seiten | Aussehen der Webseite mit dem CSS-Framework **Bootstrap** 5.3.9 (MIT-Lizenz, unverändert, lokal eingebunden) | [Bootstrap] |
| `.github/workflows/website.yml` | Veröffentlichung über GitHub Pages mit eigenem Actions-Workflow | [GH-Pages] |

## LaTeX

| Teil | Technik | Quelle |
|---|---|---|
| `sheet.DocumentBuilder`, `preamble.tex` | TU-Klasse `tudaexercise` (Umgebungen `task`, `subtask`, `solution`; Klassenoption `solution`) | [TUDa-CI] |
| `NibbleDiagram`, `MappingDiagram`, FSM- und Cache-Zeichnungen | TikZ-Diagramme (`remember picture`, `overlay` für Markierungen) | [PGF] |
| `riscv.tex` | `listings`-Stil für RISC-V | [Listings] |
| `latex.Tex#f` | Zahlen mit `Locale.ROOT`, damit TikZ einen Punkt statt Komma bekommt | [JavaLocale] |
