# Webseite

Eine statische Seite ohne Server. [TeaVM](https://teavm.org) übersetzt den Java-Code nach `generator.js`, gerechnet wird im Browser.

## Bauen und prüfen

```
mvn -Pweb package                             # Seite nach target/site
node web/test/smoke.mjs                       # rechnet das JavaScript wie Java?
jwebserver -d /voller/pfad/zu/target/site     # ansehen: http://127.0.0.1:8000
```

`jwebserver` gibt es ab JDK 18.

## Veröffentlichen

Jeder Push auf `main` baut und prüft die Seite und stellt sie auf GitHub Pages (`.github/workflows/website.yml`).
Weicht das JavaScript von Java ab, wird nichts veröffentlicht.
Einmalig einstellen: **Settings → Pages → Source: GitHub Actions**.

## Dateien in `web/`

| Datei | Inhalt |
|---|---|
| `index.html`, `app.js` | Testate |
| `code-runner.html`, `code-runner.js` | Code ausprobieren |
| `fsm-trainer.html`, `fsm-trainer.js` | Automat üben |
| `feedback.html` | Feedback geben (nur Text und Links) |
| `page.js` | Fußzeile, Hell/Dunkel, gemerkte Eingaben |
| `connection.js`, `generator-worker.js`, `generator-core.js` | starten den Generator im Hintergrund (Web Worker) |
| `zip.js` | schreibt die ZIP-Datei |
| `helpy.svg` | Helpy auf der Startseite (sitzt auf der Liste) |
| `bootstrap/`, `style.css` | Aussehen; `style.css` nur für das, was Bootstrap nicht kann |

## Von der Seite zu Java

Alle Aufrufe gehen durch `web/WebApi.java`, hinein und heraus nur Text (JSON). Beispiel (`generator` kommt aus `connection.js`):

```js
const r = await generator("ausfuehren", { quelle: "int x = 5;", sprache: "c", schritte: false, streng: false });
// r.variablen → [{ name: "x", wert: "5" }]
```

Klassen mit `js-` am Anfang haben kein Aussehen, darüber findet das JavaScript die Elemente.

## Vorsicht mit TeaVM

- `stream().distinct()` und der `hashCode` von Records verhalten sich anders als in Java. `smoke.mjs` findet solche Unterschiede.
- Es gibt keine Threads, und der Stack ist klein: Im Browser sind höchstens 500 C-Aufrufe ineinander erlaubt
  (`WebApi.MAX_TIEFE_WEB`), auf der Kommandozeile 2000.

## Bootstrap aktualisieren

`dist/css/bootstrap.min.css` und `LICENSE` aus dem npm-Paket `bootstrap` nach `web/bootstrap/` kopieren und die Version in
[sources/generator.md](sources/generator.md) anpassen (jetzt 5.3.9).
