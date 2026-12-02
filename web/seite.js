// Kleinigkeiten, die alle Seiten (app.js, probelauf.js, automat.js) brauchen.

/** Statuszeile (#status) unter dem Knopf; fehler = rot. */
export function meldung(text, fehler = false) {
  const status = document.querySelector("#status");
  status.className = fehler ? "status fehler" : "status";
  status.textContent = text;
}

/** Gemerktes aus localStorage (nur in diesem Browser), sonst {}. */
export function gemerkt(schluessel) {
  try {
    const wert = JSON.parse(localStorage.getItem(schluessel));
    return wert && typeof wert === "object" ? wert : {};
  } catch {
    return {};
  }
}

/** Werte zum Gemerkten hinzufuegen (vorhandene Felder bleiben, wenn sie nicht mitkommen). */
export function merken(schluessel, werte) {
  try {
    localStorage.setItem(schluessel, JSON.stringify({ ...gemerkt(schluessel), ...werte }));
  } catch {
    // privater Modus, Speicher voll o. ae.: dann eben nicht
  }
}

// ---------------------------------------------------------------- Hell/Dunkel
// Das Skript im <head> jeder Seite setzt data-thema schon vor dem ersten Zeichnen (gemerkte Wahl,
// sonst wie das System). Hier nur der Knopf #thema in der Reiterleiste.

const THEMA = "ro-thema";

function themaSetzen(thema) {
  document.documentElement.dataset.thema = thema;
  const knopf = document.querySelector("#thema");
  if (!knopf) return;
  const dunkel = thema === "dunkel";
  knopf.textContent = dunkel ? "☀" : "☾";
  knopf.setAttribute("aria-label", dunkel ? "Helles Design" : "Dunkles Design");
}

const themaKnopf = document.querySelector("#thema");
if (themaKnopf) {
  themaSetzen(document.documentElement.dataset.thema === "dunkel" ? "dunkel" : "hell");
  themaKnopf.addEventListener("click", () => {
    const neu = document.documentElement.dataset.thema === "dunkel" ? "hell" : "dunkel";
    themaSetzen(neu);
    try {
      localStorage.setItem(THEMA, neu);
    } catch {
      // ohne Speicher gilt die Wahl nur bis zum Neuladen
    }
  });
  // Solange nichts gewaehlt ist, dem System folgen (z. B. automatischer Wechsel am Abend)
  matchMedia("(prefers-color-scheme: dark)").addEventListener?.("change", (e) => {
    try {
      if (localStorage.getItem(THEMA)) return;
    } catch {
      // egal
    }
    themaSetzen(e.matches ? "dunkel" : "hell");
  });
}
