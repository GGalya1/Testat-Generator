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

// Symbole als SVG: Mond/Sonne als Schriftzeichen sitzen je nach Schrift nicht in der Mitte des runden Knopfs
const MOND = '<svg viewBox="0 0 24 24" aria-hidden="true" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M20.5 14.5A8.5 8.5 0 1 1 9.5 3.5a7 7 0 0 0 11 11z"/></svg>';
const SONNE = '<svg viewBox="0 0 24 24" aria-hidden="true" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><circle cx="12" cy="12" r="4.2"/><path d="M12 2.5v2.2M12 19.3v2.2M2.5 12h2.2M19.3 12h2.2M5.3 5.3l1.6 1.6M17.1 17.1l1.6 1.6M5.3 18.7l1.6-1.6M17.1 6.9l1.6-1.6"/></svg>';

function themaSetzen(thema) {
  document.documentElement.dataset.thema = thema;
  const knopf = document.querySelector("#thema");
  if (!knopf) return;
  const dunkel = thema === "dunkel";
  knopf.innerHTML = dunkel ? SONNE : MOND;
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
