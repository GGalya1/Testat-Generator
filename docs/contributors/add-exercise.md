# Neuer Aufgabentyp

Beispiel: eine Aufgabe `hex`, die eine Dezimalzahl umrechnen lässt. Vier Schritte.

## 1. Klasse schreiben

`src/main/java/de/ro/testat/exercise/encoding/DecimalToHex.java`:

```java
package de.ro.testat.exercise.encoding;

import de.ro.testat.exercise.Exercise;
import de.ro.testat.latex.Tex;

import java.util.Random;

/** "Dezimal -> Hexadezimal": converts one random number. */
public final class DecimalToHex implements Exercise {

    @Override
    public String id() {
        return "hex";
    }

    @Override
    public Part generate(Random rng) {
        int value = 16 + rng.nextInt(240);
        String hex = Tex.hex(value);
        if (Integer.parseInt(hex.substring(2), 16) != value) { // self-check
            throw new IllegalStateException("hex: " + value + " != " + hex);
        }
        return new Part(
                "Dezimal $\\rightarrow$ Hexadezimal",                     // title
                "Geben Sie " + Tex.num(value) + " hexadezimal an.\n",     // exercise (LaTeX)
                Tex.num(value) + " = " + Tex.tt(hex) + "\n",              // solution (LaTeX)
                value + " -> hex", hex);                                  // short form for the CSV
    }
}
```

Drei Regeln:

- **Zufall nur aus `rng`**, sonst ist die Aufgabe nicht reproduzierbar.
- **Lösung kontrollieren**, möglichst auf einem zweiten Rechenweg. Bei Assembler: im Simulator laufen lassen
  (Vorbild: `ShiftArithmetic`).
- **Kein `\begin{task}` und `\begin{solution}`**, das ergänzt der Generator.

## 2. Registrieren

In `sheet/Exercises.java` im `static`-Block (und die Klasse importieren):

```java
register("hex", new Info("Dezimal -> Hexadezimal", "", ""), arg -> new DecimalToHex());
```

## 3. Einem Testat zuordnen

In `web/TestatCards.java` die id bei **genau einem** Testat unter `typen` ergänzen. Damit steht sie auf der Webseite unter
„Eigene Auswahl“:

```java
List.of("asm2bin", "bin2asm", "c2asm", "asm2c", "hex")),
```

## 4. Ansehen und testen

```
mvn test-compile
java -cp target/classes:target/test-classes de.ro.testat.Fingerprint --write
mvn package
java -jar target/testat-generator.jar example/group_A.werk --aufgaben "hex" --out target
```

Unter Windows `;` statt `:` im `-cp`. In `fingerprints.txt` dürfen sich nur `typ hex` (neu) und `katalog` ändern.
Steht dort mehr, hat sich eine andere Aufgabe mitverändert ([Tests](tests.md#fingerprinttest)).

Das ZIP in ShareLaTeX hochladen und beide PDFs ansehen, dann die [Webseite prüfen](website.md#bauen-und-prüfen).

Fertig. In ein ganzes Testat kommt die Aufgabe über eine [Vorlage](add-template.md).

---

## Mit Parameter

Damit `hex:klein` und `hex:gross` gehen:

```java
private final String auswahl;

public DecimalToHex(String auswahl) {
    this.auswahl = Selection.variante(auswahl, "hex", "klein", "gross"); // otherwise "zufall"
}

@Override
public String describe() {
    return id() + "(" + auswahl + ")";
}
```

Registrieren mit `new Info("Dezimal -> Hexadezimal", "", "klein, gross oder zufall"), DecimalToHex::new`.
Für Listen wie `B,J` gibt es `Selection.liste` und `Selection.formen` (Vorbild: `ArrayToAssembler`).

## Zusätzliche LaTeX-Pakete

```java
@Override
public List<String> preamble() {
    return List.of("\\usepackage{tabularx}");
}
```

Kommazahlen für LaTeX immer mit `Tex.f("%.2f", x)`: `String.format` schreibt auf einem deutschen Rechner ein Komma.

## Bestehenden Typ erweitern

Oft reicht eine neue Variante:

| Was | Wo |
|---|---|
| ausgedachter Befehl für `mehrtakt-neu` | eine Zeile in `NewInstructionFsm.CATALOG` ([Beispiel](exercises/processor.md#neuer-befehl-im-katalog)) |
| rekursive Funktion | `RecursionForms`: Eintrag in `Form` und eine Methode |
| Schleife über Arrays | `ArrayToAssembler.Form` |
