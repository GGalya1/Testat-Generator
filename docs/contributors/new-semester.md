# Neues Semester

| Datei | Was ändern |
|---|---|
| `web/page.js` | `KURS` und `VERSION` (Fußzeile der Seite) |
| `src/main/resources/latex/header.tex` | Kurztitel, Semester, Autor:innen (Kopf der Blätter) |
| `web/feedback.html` | Link zum Moodle-Forum |

Dann:

1. Prüfsummen neu schreiben, denn der Kopf steht auf jedem Blatt ([so geht es](tests.md#fingerprinttest)).
2. [Webseite bauen und prüfen](website.md#bauen-und-prüfen).
3. Stand markieren, damit alle im Semester dieselbe Version meinen:
   ```
   git tag v1.0
   git push origin v1.0
   ```

Aus dem alten Semester nichts weiterverwenden: Tutor:innen brauchen neue [`.werk`-Dateien](../tutors/werk-file.md) mit neuem Schlüssel.
