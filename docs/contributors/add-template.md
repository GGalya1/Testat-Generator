# Neue Vorlage (eigenes Testat)

Eine Vorlage ist eine benannte Liste von Aufgaben. Für einen einmaligen Zweck brauchst du keine:
[`--aufgaben`](../tutors/choose-exercises.md#eigenes-testat-zusammenstellen) geht ohne Programmieren.

## 1. Eintragen

In `sheet/Templates.java` im `static`-Block:

```java
register("stack-training", () -> Testat.builder("stack-training", "Stack üben")
        .add(new StackTrace())
        .add(new RecursionToAssembler("fib,ggt"))
        .build());
```

- Die id steht zweimal da und muss gleich sein. Erlaubt sind `a-z`, `0-9` und `-`.
- `"Stack üben"` ist die Überschrift auf dem Blatt.
- In Klammern steht der Parameter der Aufgabe, ohne Angabe zufällig. Alle Typen: `--liste`.

## 2. Testen

```
mvn test-compile
java -cp target/classes:target/test-classes de.ro.testat.Fingerprint --write
mvn package
java -jar target/testat-generator.jar example/group_A.werk --vorlage stack-training --out target
```

Unter Windows `;` statt `:` im `-cp`. In `fingerprints.txt` dürfen sich nur `vorlage stack-training` (neu) und `katalog` ändern.

## Vorlage auf der Startseite

Dort stehen genau die Testate aus `web/TestatCards.java`, nicht alle Vorlagen. Um z. B. bei Testat 3 einen Befehl der
Vorlesung statt eines ausgedachten zu nehmen, dort `"prozessor-neu"` durch `"prozessor"` ersetzen:

```java
new Card(3, "prozessor",
        List.of("Ein-Takt-Prozessor: Timing", "Mehrtakt-Steuerwerk erweitern", "Pipeline-Hazards"),
        List.of("eintakt", "mehrtakt", "mehrtakt-neu", "hazards")),
```

- Erste Liste: ein Text je Aufgabe der Vorlage, in derselben Reihenfolge.
- Zweite Liste: Typen für „Eigene Auswahl“. Jeder Typ gehört zu **genau einer** Karte. Eine fünfte Karte braucht deshalb
  eigene Typen oder übernimmt welche von einer anderen.

`TestatCardsTest` meldet, wenn etwas nicht zusammenpasst. Prüfsummen wie in Schritt 2 neu schreiben, hier ändert sich nur `katalog`.
