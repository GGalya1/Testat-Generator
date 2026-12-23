# Loslegen

Du brauchst JDK 17 oder neuer und Maven, für die Webseite zusätzlich Node.js.

```
git clone https://github.com/GGalya1/testat-generator.git
cd testat-generator
mvn package
```

Danach liegt alles in `target/`. Ausprobieren:

```
java -jar target/testat-generator.jar example/group_A.werk --vorlage grundlagen --out target
java -jar target/testat-generator-runner.jar src/test/resources/runner/c-main.c
```

| Befehl | Zweck |
|---|---|
| `mvn package` | jars bauen und testen |
| `mvn test` | nur Tests |
| `mvn -Pweb package` | zusätzlich die Webseite nach `target/site` |
| `mvn clean` | `target/` löschen |

## Ordner

```
src/main/java/         Generator, Code-Runner, Automat (alles in Java)
src/main/resources/    feste LaTeX-Dateien
src/test/              Tests und Beispielprogramme
web/                   Webseite (HTML, CSS, JavaScript)
docs/                  diese Dokumentation
example/               Beispiel für eine .werk-Datei
```

## Eine Änderung beitragen

1. Branch anlegen, ändern, `mvn package` muss durchlaufen.
2. Schlägt nur `FingerprintTest` fehl, hat sich die Ausgabe geändert: [war das Absicht?](tests.md#fingerprinttest)
3. Bei Änderungen an Java-Code oder `web/` auch die [Webseite prüfen](website.md#bauen-und-prüfen).
4. Pull Request auf `main`. Ein Push auf `main` veröffentlicht die Seite automatisch.

Weiter: [Aufbau](architecture.md) · [Neuer Aufgabentyp](add-exercise.md) · [Neue Vorlage](add-template.md)
