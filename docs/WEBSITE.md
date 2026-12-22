# Webseite

Statische Seite, auf der Studierende Testate zum Üben (ganzes Testat 1–4 oder eigene Auswahl, 1–10 Stück
mit zufälligem Seed, oder eines zu einem eingegebenen Seed, um es mit anderen zu teilen)
als ZIP für ShareLaTeX erzeugen, unter „Code ausprobieren“ eigenen Assembler- oder C-Code im
Probelauf ausführen und unter „Automat üben“ das Mehrtakt-Steuerwerk üben (siehe [unten](#automat-üben-fsm)). Die vier Testate entsprechen den Vorlagen `grundlagen`, `funktionen`,
`prozessor` und `speicherhierarchie` (Karten und Zuordnung in `web/TestatCards.java`, kommen über `WebApi.katalog()` auf die Seite; `TestatCardsTest` prüft, dass Karte und Vorlage zusammenpassen). Der Generator wird mit [TeaVM](https://teavm.org) nach JavaScript
übersetzt und läuft **komplett im Browser** – kein Server rechnet, nichts wird gesendet.
Nur Testate zum Üben mit zufälligen Seeds, Lösungen inklusive. Schlüssel, `.werk`-Dateien und
Zuordnungsdateien gibt es auf der Seite nicht; echte Testate entstehen weiter offline.

```
mvn -Pweb package                       # Tests + Seite nach target/site (generator.js, index.html, ...)
node web/test/smoke.mjs                 # generator.js gegen die JVM prüfen (target/site, target/web-reference.jsonl)
jwebserver -d <absoluter Pfad>/target/site   # lokal ansehen: http://127.0.0.1:8000
```

- `de.ro.testat.web.WebApi` – Schnittstelle für JavaScript (`katalog`, `setzeRessource`, `erzeugen`,
  `ausfuehren` für den Probelauf, `fsmKatalog`/`fsmPruefen` für „Automat üben“), nur Strings/JSON über die Grenze. Läuft auch auf der JVM (`WebApiTest`).
  Im Browser gilt für C eine Rekursionsgrenze von 500 Aufrufen (`WebApi.MAX_TIEFE_WEB`, Kommandozeile: 2000),
  weil der JavaScript-Stack nicht mehr hergibt. Bei verschachtelten Blöcken (und auf Handys) ist er schon früher voll;
  die Meldung ist dann dieselbe, nur mit kleinerer Zahl (`CInterpreter.stackVoll`).
- `web/` – die Seite: `index.html` + `app.js` (Testate), `code-runner.html` + `code-runner.js`
  (Code ausprobieren), `fsm-trainer.html` + `fsm-trainer.js` (Automat üben), `feedback.html` (Feedback geben, nur Text und Links), `bootstrap/` (Bootstrap 5.3.9, unverändert, lokal), `style.css` (nur was Bootstrap nicht kann), `connection.js` (Verbindung zum
  Worker) und `page.js` (Statuszeile, localStorage) für alle Seiten, `generator-worker.js` + `generator-core.js` (Generator im Web Worker),
  `zip.js` (ZIP ohne Bibliothek). Die LaTeX-Dateien aus `src/main/resources/latex` werden nach `target/site/latex` kopiert und von der Seite geladen.
- Fußzeile (Kurs, Semester, Version): `KURS` und `VERSION` oben in `web/page.js`, Semester im PDF:
  `src/main/resources/latex/header.tex` (zwei Stellen). Zu Semesterbeginn beides anpassen und
  denselben Stand als Git-Tag markieren (z. B. `v1.0`).
- Feedback: `feedback.html` sendet nichts. Die Links zum Moodle-Forum und zu den GitHub-Issues stehen direkt in der Datei;
  das Forum zu Semesterbeginn anpassen. „Fehler melden“ in der Fußzeile führt zu `feedback.html#fehler`.
  Das GitHub-Formular für Fehler ist `.github/ISSUE_TEMPLATE/fehler.yml` (gleiche Angaben wie auf der Seite, zusammen ändern).
- Aussehen: Bootstrap-Klassen direkt im HTML bzw. in den `.js`-Dateien. Klassen mit `js-` am Anfang haben kein Aussehen,
  darüber findet das JavaScript die Elemente. Bootstrap aktualisieren: `dist/css/bootstrap.min.css` und `LICENSE` aus dem
  npm-Paket `bootstrap` nach `web/bootstrap/` kopieren und die Version hier und in `SOURCES.md` anpassen.
- Kontrolle: `WebReferenceTest` schreibt mit `-Pweb` die JVM-Ausgabe für feste Seeds (alle Vorlagen und
  Aufgabentypen), für die Probelauf-Beispiele in `src/test/resources/runner` und für „Automat üben“ (Katalog,
  alle eigenen Kombinationen, je Befehl eine Lösung, veränderte/fehlerhafte Eingaben, Zustände zu viel/zu wenig), `web/test/smoke.mjs` lässt dieselben Fälle durch `generator.js` laufen und
  vergleicht Zeichen für Zeichen.
- Veröffentlichung: `.github/workflows/website.yml` baut bei jedem Push auf `main`, vergleicht und
  stellt `target/site` auf GitHub Pages (einmalig: Settings → Pages → Source: „GitHub Actions“).
  Weicht das JavaScript von der JVM ab, wird nichts veröffentlicht.
- Im Browser gibt es keine Threads: Der C-Interpreter läuft dort direkt (`CInterpreter.setAusfuehrung`).
  Die Kommandozeile schaltet mit `LargeStack.aktivieren()` auf den Thread mit 512 MB Stack um
  (nur für tiefe Rekursion im Probelauf nötig, der Generator kommt mit 256 KB aus).

## Automat üben (`fsm`)

Seite `fsm-trainer.html`, Einstieg im Code `fsm.FsmTrainer`.

**Ablauf:** Befehl wählen (Vorlesung: lw, sw, R-Typ,
I-Typ, beq, jal; neu: Katalog von `mehrtakt-neu`, auch zufällig; oder ein **eigener Befehl** aus Bausteinen:
was in rd landet, wohin der PC springt, was in den Speicher kommt – das Format ergibt sich daraus, Kombinationen
ohne passendes Format werden mit Begründung abgelehnt). S0/S1 sind gegeben, die übrigen Zustände legen
Studierende selbst an (1–6, je 5 Felder für Signale; nach dem letzten geht es zurück zu S0). Prüfen nennt den
ersten Zustand, ab dem die Wirkung nicht mehr erreichbar ist oder eine Regel verletzt wird, Hinweise (welches
Signal was auswählt, z. B. „In der Rechnung fehlt imm.“; jede Ursache nur einmal, die Seite zeigt sie direkt in diesem Zustand) und die Folge am Ende;
„Bis Z2 stimmt alles, es fehlt noch mindestens ein Zustand.“, wenn nur Zustände fehlen; mehr Zustände als nötig sind richtig,
mit Hinweis auf die kürzeste Folge. Anders als der Probelauf bewertet diese Seite – sie ist zum Üben gedacht.

**Klassen** (nur für die Webseite, die Aufgaben benutzen sie nicht): `FsmTrainer` (Prüfen, erste
Fehlerstelle), `FsmCatalog` (Befehle der Vorlesung, Katalog von mehrtakt-neu, eigene Befehle aus Bausteinen),
`FsmInstruction` (Format, Wirkung), `FsmSignals` (Eingabe lesen), `FsmDatapath` (ein Takt, symbolisch), `FsmSearch`
(noch erreichbar? kleinste Zahl, eine Lösung), `FsmFeedback` (Hinweise, Folge), `FsmValue` (symbolische Werte);
JSON für die Seite: `web.FsmJson`.

**Modell:** eigenes symbolisches Modell des Mehrtakt-Datenpfads mit **allen** Signalen der Vorlesung (AdrSrc,
IRWrite, ALUSrcA/B, ALUOp mit ALU-Decoder für funct3/funct7, ResultSrc, PCUpdate, Branch mit Zero,
RegWrite, MemWrite) und den Befehlsformaten (im I-Typ ist WriteData ein beliebiges Register, im
S-/B-Typ gibt es kein rd). Regeln wie in `exercise.cpu.Datapath`, Verstöße werden gemeldet statt verworfen.
Studierende wählen die Zahl der Zustände selbst (1–6). Erster Fehler = erster Zustand, der eine Regel
verletzt, etwas Falsches schreibt oder nach dem die Wirkung nicht mehr erreichbar ist (Suche wie in `Datapath`,
bis 6 Zustände); gibt es einen solchen, wird die Ursache auf dem kürzesten Weg gesucht (insgesamt
max(eigene Zahl, kleinste Zahl) Zustände), damit z. B. ein vergessenes imm in Z1 gemeldet wird und nicht erst das
Schreiben in Z2. Ohne Fehler, aber unvollständig: „es fehlen Zustände“. Hinweise aus dem Vergleich mit dem
ähnlichsten passenden Zustand. Speicher: Data übernimmt den alten Inhalt; was nach einem Schreibzugriff gelesen
wird, ist unbestimmt (Adressen könnten gleich sein). Eigene Befehle: Bausteine in `FsmCatalog.rdBausteine`/`pcBausteine`/
`memBausteine`; abgelehnt, wenn kein Format passt (rd + rs2 + imm; bedingter Sprung mit rd) oder ein Zustand mehr
als 5 Signale bräuchte. Kontrolle (`FsmTrainerTest`): Zustandszahl = Vorlesung (S0–S10) bzw.
`mehrtakt-neu`, deren Lösungen gelten als richtig, und über 15 000 veränderte Lösungen (auch eigene Befehle,
auch mit Zuständen zu viel oder zu wenig) werden mit einer unabhängigen Simulation mit Zahlen gegengeprüft. Neuer Befehl im Katalog von
`NewInstructionFsm` erscheint automatisch auch hier.
