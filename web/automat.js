// Bedienung der Seite "Automat üben": Zustaende nach Fetch/Decode mit Steuersignalen fuellen und pruefen.
// Gerechnet wird im Web Worker (generator-kern.js -> WebApi.fsmKatalog / WebApi.fsmPruefen = FsmTrainer).
import { generatorStarten } from "./verbindung.js";
import { gemerkt, meldung, merken } from "./seite.js";

const SPEICHER = "automat-ro";

const $ = (s) => document.querySelector(s);
const generator = generatorStarten();

let katalog = null;
/** Eingaben je Befehl (nur in diesem Browser): {id: [[feld, ...], ...]} */
let felderJeBefehl = {};

function befehl() {
  return katalog.befehle.find((b) => b.id === $("#befehl").value);
}

function element(tag, klasse, text) {
  const e = document.createElement(tag);
  if (klasse) e.className = klasse;
  if (text !== undefined) e.textContent = text;
  return e;
}

// ---------------------------------------------------------------- Automat zeichnen

function pfeil() {
  const p = element("li", "fsm-pfeil", "↓");
  p.setAttribute("aria-hidden", "true");
  return p;
}

/** Fester Zustand (S0, S1): nur Signale zeigen. */
function gegebenerZustand(z) {
  const li = element("li", "fsm-zustand gegeben");
  const kopf = element("div", "z-kopf");
  kopf.append(element("span", "z-name", z.name), element("span", "z-titel", z.titel + " · gegeben"));
  const sig = element("ul", "z-signale");
  for (const s of z.signale) sig.append(element("li", "", s));
  li.append(kopf, sig);
  return li;
}

function zustandZeichnen(i, werte) {
  const li = element("li", "fsm-zustand offen");
  li.dataset.zustand = String(i);
  const kopf = element("div", "z-kopf");
  kopf.append(element("span", "z-name", "Z" + (i + 1)), element("span", "z-titel", "Takt " + (i + 3)));
  const felder = element("div", "z-felder");
  for (let f = 0; f < katalog.felder; f++) {
    const input = document.createElement("input");
    input.type = "text";
    input.setAttribute("list", "signale");
    input.spellcheck = false;
    input.autocapitalize = "off";
    input.setAttribute("aria-label", `Z${i + 1}, Signal ${f + 1}`);
    input.placeholder = f === 0 ? "z. B. ALUSrcA = 10" : "";
    input.value = werte?.[f] ?? "";
    input.addEventListener("input", eingabeGeaendert);
    felder.append(input);
  }
  li.append(kopf, felder, element("div", "z-meldungen"));
  return li;
}

function automatZeichnen() {
  const b = befehl();
  const liste = $("#zustaende");
  liste.replaceChildren();
  liste.append(gegebenerZustand(katalog.gegeben[0]), pfeil(), gegebenerZustand(katalog.gegeben[1]));
  const alt = felderJeBefehl[b.id] ?? [];
  for (let i = 0; i < b.zustaende; i++) {
    liste.append(pfeil(), zustandZeichnen(i, alt[i]));
  }
  const zurueck = element("li", "fsm-zurueck", "↺ zurück zu S0 (Fetch)");
  liste.append(pfeil(), zurueck);

  $("#b-syntax").textContent = b.syntax;
  $("#b-format").textContent = b.format + " · " + b.zustaende + (b.zustaende === 1 ? " Zustand" : " Zustände") + " nach Decode";
  $("#b-wirkung").textContent = b.wirkung;
  $("#befehl-info").hidden = false;
  ergebnisLeeren();
}

// ---------------------------------------------------------------- Eingaben

function eingaben() {
  return [...document.querySelectorAll(".fsm-zustand.offen")].map((z) =>
    [...z.querySelectorAll("input")].map((i) => i.value.trim()));
}

function speichern() {
  const b = befehl();
  if (!b) return;
  felderJeBefehl[b.id] = eingaben();
  merken(SPEICHER, { befehl: b.id, felder: felderJeBefehl });
}

function eingabeGeaendert(e) {
  e.target.classList.remove("falsch");
  e.target.removeAttribute("aria-invalid");
  e.target.title = "";
  ergebnisLeeren();
  speichern();
}

// ---------------------------------------------------------------- Ergebnis

function ergebnisLeeren() {
  $("#ergebnis").hidden = true;
  for (const z of document.querySelectorAll(".fsm-zustand.offen")) {
    z.classList.remove("fehlerhaft", "richtig");
    z.querySelector(".z-meldungen").replaceChildren();
  }
  meldung("");
}

function liste(ul, eintraege) {
  ul.replaceChildren(...eintraege.map((t) => element("li", "", t)));
  ul.hidden = eintraege.length === 0;
}

function zeigen(r) {
  const zustaende = [...document.querySelectorAll(".fsm-zustand.offen")];
  if (r.eingabefehler.length) {
    for (const f of r.eingabefehler) {
      const z = zustaende[f.zustand];
      if (!z) {
        meldung(f.text, true);
        continue;
      }
      const input = z.querySelectorAll("input")[f.feld];
      if (input) {
        input.classList.add("falsch");
        input.setAttribute("aria-invalid", "true");
        input.title = f.text;
      }
      z.querySelector(".z-meldungen").append(element("p", "z-eingabefehler", f.text));
    }
    if (zustaende.length) meldung("Bitte die markierten Eingaben korrigieren.", true);
    return;
  }

  r.ablauf.forEach((wirkungen, i) => {
    const box = zustaende[i].querySelector(".z-meldungen");
    const ul = element("ul", "z-wirkung");
    ul.setAttribute("aria-label", "Was in diesem Zustand passiert");
    for (const w of wirkungen) ul.append(element("li", "", w));
    box.append(ul);
  });

  const ergebnis = $("#ergebnis");
  ergebnis.hidden = false;
  ergebnis.classList.toggle("ohne-fehler", r.richtig);
  ergebnis.classList.toggle("mit-fehler", !r.richtig);
  const b = befehl();
  if (r.richtig) {
    $("#ergebnis-titel").textContent = "Richtig";
    $("#ergebnis-info").textContent = b.id + " ist vollständig und nach den Regeln des Datenpfads umgesetzt.";
    zustaende.forEach((z) => z.classList.add("richtig"));
    $("#ergebnis-fehler").hidden = true;
    liste($("#ergebnis-hinweise"), []);
    $("#ergebnis-folge").hidden = true;
  } else {
    $("#ergebnis-titel").textContent = "Noch nicht richtig";
    $("#ergebnis-info").textContent = "Z" + (r.fehler.zustand + 1) + " ist der erste Zustand, ab dem es nicht mehr stimmt.";
    zustaende[r.fehler.zustand]?.classList.add("fehlerhaft");
    $("#ergebnis-fehler").textContent = r.fehler.text;
    $("#ergebnis-fehler").hidden = false;
    liste($("#ergebnis-hinweise"), r.fehler.hinweise);
    liste($("#folge-liste"), r.folge);
    $("#ergebnis-folge").hidden = r.folge.length === 0;
  }
  meldung("");
  ergebnis.scrollIntoView({ behavior: "smooth", block: "nearest" });
}

async function pruefen(e) {
  e.preventDefault();
  const b = befehl();
  if (!b) return;
  speichern();
  ergebnisLeeren();
  $("#pruefen").disabled = true;
  meldung("Wird geprüft …");
  const r = await generator("fsmPruefen", { befehl: b.id, zustaende: eingaben() });
  $("#pruefen").disabled = false;
  if (!r.ok) {
    meldung(r.fehler, true);
    return;
  }
  zeigen(r);
}

// ---------------------------------------------------------------- Start

function auswahlFuellen() {
  const sel = $("#befehl");
  sel.replaceChildren();
  const gruppen = [["standard", "Befehle der Vorlesung (S0–S10)"], ["neu", "Neue Befehle (wie in Testat 3)"]];
  for (const [g, titel] of gruppen) {
    const og = document.createElement("optgroup");
    og.label = titel;
    for (const b of katalog.befehle.filter((x) => x.gruppe === g)) {
      const o = element("option", "", b.syntax);
      o.value = b.id;
      og.append(o);
    }
    sel.append(og);
  }
  const dl = $("#signale");
  dl.replaceChildren(...katalog.vorschlaege.map((v) => {
    const o = document.createElement("option");
    o.value = v;
    return o;
  }));
}

function zufall() {
  const neu = katalog.befehle.filter((b) => b.gruppe === "neu" && b.id !== $("#befehl").value);
  $("#befehl").value = neu[Math.floor(Math.random() * neu.length)].id;
  automatZeichnen();
  speichern();
}

async function starten() {
  meldung("Wird geladen …");
  const r = await generator("fsmKatalog", {});
  if (!r.ok) {
    meldung("Laden fehlgeschlagen: " + r.fehler, true);
    return;
  }
  katalog = r;
  auswahlFuellen();
  const alt = gemerkt(SPEICHER);
  felderJeBefehl = alt.felder && typeof alt.felder === "object" ? alt.felder : {};
  if (katalog.befehle.some((b) => b.id === alt.befehl)) $("#befehl").value = alt.befehl;
  for (const id of ["#befehl", "#zufall", "#pruefen", "#leeren"]) $(id).disabled = false;
  automatZeichnen();
  meldung("");
}

$("#befehl").addEventListener("change", () => {
  automatZeichnen();
  speichern();
});
$("#zufall").addEventListener("click", zufall);
$("#leeren").addEventListener("click", () => {
  for (const i of document.querySelectorAll(".fsm-zustand.offen input")) {
    i.value = "";
    i.classList.remove("falsch");
  }
  ergebnisLeeren();
  speichern();
});
$("#formular").addEventListener("submit", pruefen);
starten();
