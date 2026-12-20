# Testate erzeugen (für Tutor:innen)

Voraussetzung: Java 17 oder neuer.

1. `.werk`-Datei vom Testat-Team erhalten (oder selbst anlegen, siehe unten).
2. Erzeugen:
   ```
   java -jar testat-generator.jar gruppe_A.werk
   ```
3. Im selben Ordner liegen danach:
   - `gruppe_A_kodierung_<Zeitstempel>.zip` – das ShareLaTeX-Projekt
   - `gruppe_A_kodierung_<Zeitstempel>_zuordnung.csv` – welche Matrikelnummer welchen Seed
     und welche Aufgabe bekommen hat (**nicht weitergeben, enthält die Lösungen**)
4. In ShareLaTeX: *New Project → Upload Project* → Zip auswählen.
   - `main.tex` = Aufgabenblätter, eine Seite pro Matrikelnummer → drucken
   - `loesungen.tex` = Lösungen mit Zuordnungsschema → über *Menu → Main document* umschalten
5. Das Projekt **nur mit Tutor:innen teilen**, nicht über Moodle oder öffentliche Links.

## Aufbau der `.werk`-Datei

```
# Kommentare und Leerzeilen werden ignoriert
mein-geheimer-schluessel-testat1-x8Fq2      <- optional, nur in der ersten Zeile
123456
234567   # Kommentar hinter einer Matrikelnummer ist erlaubt
```

- **Mit Schlüssel:** Seed = HMAC-SHA256(Schlüssel, Thema | Matrikelnummer). Dieselbe Datei
  erzeugt immer dieselben Aufgaben; ohne den Schlüssel sind sie nicht vorhersagbar.
  Thema ist die Vorlage (`--vorlage`) bzw. bei `--aufgaben` der Titel zusammen mit der Aufgabenliste –
  zwei verschiedene eigene Testate liefern also auch bei gleichem Schlüssel verschiedene Aufgaben.
  Für einen Nachtermin einen **neuen** Schlüssel verwenden.
- **Ohne Schlüssel:** zufällige Seeds. Reproduzierbar nur über die Zuordnungsdatei.
- Der Schlüssel muss mindestens ein Zeichen enthalten, das keine Ziffer ist (so wird eine
  vertippte Matrikelnummer nie als Schlüssel gelesen). Empfohlen: ≥ 12 zufällige Zeichen.
- Matrikelnummern: 6 oder 7 Ziffern, dahinter optional `# Kommentar` (z. B. der Name). Ungültige
  Zeilen und Duplikate werden mit Warnung übersprungen. Das Format steht in `WerkFile.MATRIKEL`.
  Der Schlüssel wird dagegen genau so genommen, wie er dasteht (ein `#` darin gehört dazu).

## Vorlagen und eigene Ketten

Ein Testatblatt ist eine Kette von Aufgaben. Fertige Ketten heißen **Vorlagen**:

```
java -jar testat-generator.jar --liste                          # alle Vorlagen und Aufgabentypen
java -jar testat-generator.jar gruppe_A.werk --vorlage spruenge
```

| Vorlage | Aufgaben |
|---|---|
| `kodierung` (Standard) | asm2bin(zufall), bin2asm(zufall) |
| `kodierung-stufen` | asm2bin(R,I) – leicht, asm2bin(S,Load,Shift) – mittel, asm2bin(B,J) – schwer, bin2asm(zufall) |
| `spruenge` | asm2bin(B), asm2bin(J), bin2asm(B,J) |
| `speicher` | asm2bin(S), bin2asm(Load) |
| `kontrollstrukturen` | c2asm(zufall), asm2c(zufall) |
| `verzweigungen` | c2asm(if), asm2c(if) |
| `schleifen` | c2asm(schleife), asm2c(schleife) |
| `grundlagen` | asm2bin, bin2asm, c2asm, asm2c (alle zufall) – ganzes Testat 1 (Webseite) |
| `funktionen` | rekursion, aufruf, stack, array (alle zufall) – Testat 2; `shift` bei Bedarf über `--aufgaben` |
| `speicherhierarchie` | cache-bits, cache-sim, cache-prog, amat, vm (alle zufall) – Testat 4; `schreiben` bei Bedarf über `--aufgaben` |
| `prozessor` | eintakt, mehrtakt(zufall), hazards |
| `prozessor-neu` | eintakt, mehrtakt-neu(zufall), hazards |

Eigene Kette ohne Programmieren (Reihenfolge = Reihenfolge auf dem Blatt):

```
java -jar testat-generator.jar gruppe_A.werk --aufgaben "asm2bin:B,J asm2bin:sw bin2asm" --titel "Mini-Testat"
```

Befehlsauswahl nach dem Doppelpunkt: `R`, `I`, `Shift`, `Load`, `jalr`, `S`, `B`, `U`, `J`,
ein Befehl (`beq`) oder eine Liste (`B,J,S`); ohne Angabe beliebig.

Für `c2asm`/`asm2c`: Form nach dem Doppelpunkt (`if`, `schleife`, `if-if`, `if-elseif`,
`if-else`, `while`, `for`, `do-while` oder Liste), z. B. `c2asm:while,for`.

Für `mehrtakt`: zu ergänzender Befehl (`sw`, `add`, `sub`, `and`, `or`, `mul`, `addi`, `andi`,
`ori`, `beq`, `jal`) oder Klasse (`R`, `I`), z. B. `mehrtakt:sw,beq`. Für `mehrtakt-neu`: Befehle
aus dem Katalog (`jalr`, `auipc`, `lwr`, `lwpc`, `swpc`, `lwi`, `swi`, `jrr`, `jalrr`, `jm`, `jalm`,
`jmpc`), z. B. `mehrtakt-neu:jalm,lwi`. `eintakt` und `hazards` haben keine Parameter.

## Optionen

| Option | Bedeutung | Standard |
|---|---|---|
| `--vorlage <id>` | fertige Vorlage | `kodierung` |
| `--aufgaben "<kette>"` | eigene Kette statt Vorlage | – |
| `--titel "<text>"` | Überschrift für `--aufgaben` | `Testat` |
| `--out` | Ausgabeordner | Ordner der `.werk`-Datei |
| `--seed <hex> --matrikel <nr>` | ein einzelnes Blatt aus der Zuordnungsdatei neu erzeugen (mit derselben Vorlage/Kette wie damals) | – |
| `--liste` | Vorlagen und Aufgabentypen anzeigen | – |
