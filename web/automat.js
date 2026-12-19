// Page "Automat üben": add states after Fetch/Decode, fill in control signals and check.
// Computed in the web worker (WebApi.fsmKatalog / fsmBefehl / fsmPruefen = FsmTrainer).
import { generatorStarten } from "./verbindung.js";
import { gemerkt, karteFaerben, meldung, merken } from "./seite.js";

const SPEICHER = "automat-ro";
const EIGEN = "eigen";

const $ = (s) => document.querySelector(s);
const generator = generatorStarten();

let katalog = null;
/** Current instruction {id, syntax, format, wirkung} or null (custom without a valid choice). */
let aktuell = null;
/** Inputs per instruction (this browser only): {id: [[field, ...], ...]}, including the number of states. */
let felderJeBefehl = {};
/** Request counter, so an old fsmBefehl answer does not overwrite a newer instruction. */
let wahlNummer = 0;

function element(tag, klasse, text) {
  const e = document.createElement(tag);
  if (klasse) e.className = klasse;
  if (text !== undefined) e.textContent = text;
  return e;
}

// --- draw the FSM

function pfeil() {
  const p = element("li", "text-center text-body-secondary", "↓");
  p.setAttribute("aria-hidden", "true");
  return p;
}

/** Box of a state: card with name and title in the header; returns [card, body]. */
function zustandKarte(name, titel) {
  const li = element("li", "card border-2 rounded-4 overflow-hidden");
  const kopf = element("div", "card-header d-flex align-items-center gap-2 fw-semibold text-body-secondary");
  kopf.append(element("span", "badge rounded-pill text-bg-secondary font-monospace", name), titel);
  const inhalt = element("div", "card-body");
  li.append(kopf, inhalt);
  return [li, inhalt];
}

/** Row of fields, 5 per line (2 on a phone). */
function felderReihe(felder) {
  const reihe = element("div", "row row-cols-2 row-cols-md-5 g-2");
  for (const f of felder) {
    const spalte = element("div", "col");
    spalte.append(f);
    reihe.append(spalte);
  }
  return reihe;
}

/** Fixed state (S0, S1): the signals look like the filled-in fields below and show the notation. */
function gegebenerZustand(z) {
  const li = element("li", "border rounded-4 px-3 py-2 bg-body-tertiary");
  li.append(element("p", "fw-semibold text-body-secondary mb-2", `${z.name} ${z.titel} (gegeben)`),
    felderReihe(z.signale.map((s) => element("div", "form-control form-control-sm font-monospace bg-transparent text-nowrap", s))));
  return li;
}

function zustandZeichnen(i, werte, gesperrt) {
  const [li, inhalt] = zustandKarte("Z" + (i + 1), "Takt " + (i + 3));
  li.classList.add("js-offen");
  const felder = [];
  for (let f = 0; f < katalog.felder; f++) {
    const input = element("input", "form-control form-control-sm font-monospace");
    input.type = "text";
    input.setAttribute("list", "signale");
    input.spellcheck = false;
    input.autocapitalize = "off";
    input.setAttribute("aria-label", `Z${i + 1}, Signal ${f + 1}`);
    input.placeholder = f === 0 ? "z. B. RegWrite" : "";
    input.value = werte?.[f] ?? "";
    input.disabled = gesperrt;
    input.addEventListener("input", eingabeGeaendert);
    felder.push(input);
  }
  inhalt.append(felderReihe(felder), element("div", "js-meldungen"));
  return li;
}

/** Draws S0, S1 and the states from werte (at least one). */
function automatZeichnen(werte) {
  const n = Math.min(Math.max(werte.length, 1), katalog.maxZustaende);
  const liste = $("#zustaende");
  liste.replaceChildren();
  liste.append(gegebenerZustand(katalog.gegeben[0]), pfeil(), gegebenerZustand(katalog.gegeben[1]));
  for (let i = 0; i < n; i++) {
    liste.append(pfeil(), zustandZeichnen(i, werte[i], !aktuell));
  }
  const zurueck = element("li", "text-center");
  zurueck.append(element("span", "js-zurueck badge rounded-pill border fw-normal fs-6 text-body", "↺ zurück zu S0 (Fetch)"));
  liste.append(pfeil(), zurueck);
  $("#dazu").disabled = !aktuell || n >= katalog.maxZustaende;
  $("#weg").disabled = !aktuell || n <= 1;
  $("#dazu").textContent = n >= katalog.maxZustaende
    ? `Höchstens ${katalog.maxZustaende} Zustände` : "+ Zustand hinzufügen";
  ergebnisLeeren();
}

// --- instruction

function befehlZeigen(b) {
  aktuell = b;
  $("#befehl-info").hidden = !b;
  $("#pruefen").disabled = !b;
  if (b) {
    $("#b-syntax").textContent = b.syntax;
    $("#b-syntax").hidden = b.gruppe !== "eigen"; // otherwise already in the select
    $("#b-format").textContent = b.format;
    $("#b-wirkung").textContent = b.wirkung;
  }
  automatZeichnen(b ? felderJeBefehl[b.id] ?? [[]] : [[]]);
}

function eigenId() {
  return `eigen:${$("#eigen-rd").value},${$("#eigen-pc").value},${$("#eigen-mem").value}`;
}

/** After each selection change: catalogue instruction directly, custom via fsmBefehl (format, errors). */
async function befehlWaehlen() {
  const nummer = ++wahlNummer;
  const wert = $("#befehl").value;
  const eigen = wert === EIGEN;
  $("#eigen").hidden = !eigen;
  $("#eigen-fehler").hidden = true;
  if (!eigen) {
    befehlZeigen(katalog.befehle.find((b) => b.id === wert));
    speichern();
    return;
  }
  const r = await generator("fsmBefehl", { id: eigenId() });
  if (nummer !== wahlNummer) return;
  if (!r.ok) {
    $("#eigen-fehler").textContent = r.fehler;
    $("#eigen-fehler").hidden = false;
    befehlZeigen(null);
  } else {
    befehlZeigen(r.befehl);
  }
  speichern();
}

// --- inputs

function eingaben() {
  return [...document.querySelectorAll(".js-offen")].map((z) =>
    [...z.querySelectorAll("input")].map((i) => i.value.trim()));
}

function speichern() {
  if (aktuell) felderJeBefehl[aktuell.id] = eingaben();
  merken(SPEICHER, {
    befehl: $("#befehl").value,
    eigen: { rd: $("#eigen-rd").value, pc: $("#eigen-pc").value, mem: $("#eigen-mem").value },
    felder: felderJeBefehl,
  });
}

function eingabeGeaendert(e) {
  e.target.classList.remove("is-invalid");
  e.target.removeAttribute("aria-invalid");
  e.target.title = "";
  ergebnisLeeren();
  speichern();
}

function zustaendeAendern(dazu) {
  const werte = eingaben();
  if (dazu) werte.push([]);
  else werte.pop();
  automatZeichnen(werte);
  speichern();
  if (dazu) {
    const felder = document.querySelectorAll(".js-offen");
    felder[felder.length - 1].querySelector("input").focus();
  }
}

// --- result

function ergebnisLeeren() {
  $("#ergebnis").hidden = true;
  for (const z of document.querySelectorAll(".js-offen")) {
    karteFaerben(z, null);
    z.querySelector(".js-meldungen").replaceChildren();
  }
  $(".js-zurueck")?.classList.remove("border-danger");
  meldung("");
}

/** Mark input errors at the fields (state -1: message in the status line). */
function eingabefehlerZeigen(fehler, zustaende) {
  for (const f of fehler) {
    const z = zustaende[f.zustand];
    if (!z) {
      meldung(f.text, true);
      continue;
    }
    const input = z.querySelectorAll("input")[f.feld];
    if (input) {
      input.classList.add("is-invalid");
      input.setAttribute("aria-invalid", "true");
      input.title = f.text;
    }
    z.querySelector(".js-meldungen").append(element("p", "small text-danger mt-2 mb-0", f.text));
  }
  if (zustaende.length && fehler.some((f) => zustaende[f.zustand])) meldung("Bitte die markierten Eingaben korrigieren.", true);
}

/** "Was passiert" in each state. */
function ablaufZeigen(ablauf, zustaende) {
  ablauf.forEach((wirkungen, i) => {
    const zeile = element("div", "d-flex flex-wrap column-gap-2 small mt-3");
    const ul = element("ul", "list-unstyled font-monospace mb-0");
    for (const w of wirkungen) ul.append(element("li", "", w));
    zeile.append(element("span", "text-body-secondary", "Was passiert:"), ul);
    zustaende[i].querySelector(".js-meldungen").append(zeile);
  });
}

/** Reasons of the first error, inside its state. */
function gruendeZeigen(gruende, zustand) {
  const box = element("div", "alert alert-danger px-3 py-2 mt-3 mb-0");
  if (gruende.length === 1) box.textContent = gruende[0];
  else {
    const ul = element("ul", "ps-3 mb-0");
    for (const g of gruende) ul.append(element("li", "", g));
    box.append(ul);
  }
  zustand.querySelector(".js-meldungen").append(box);
}

/** Short result below the button; the explanation of an error is in the state itself. */
function ergebnisZeigen(r, zustaende) {
  const ergebnis = $("#ergebnis");
  let titel = "Richtig";
  let info = "Die Wirkung stimmt, und alle Regeln des Datenpfads sind eingehalten.";
  let ziel = ergebnis; // scroll here
  if (r.richtig) zustaende.forEach((z) => karteFaerben(z, "success"));
  else if (r.fehler.zustand >= zustaende.length) {
    titel = "Noch nicht fertig";
    info = r.fehler.gruende[0];
    $(".js-zurueck").classList.add("border-danger");
  } else {
    titel = "Noch nicht richtig";
    info = `Erster Fehler in Z${r.fehler.zustand + 1}.`;
    ziel = zustaende[r.fehler.zustand];
    karteFaerben(ziel, "danger");
    gruendeZeigen(r.fehler.gruende, ziel);
  }
  karteFaerben(ergebnis, r.richtig ? "success" : "danger");
  $("#ergebnis-titel").textContent = titel;
  $("#ergebnis-info").textContent = info;
  const saetze = r.richtig ? [r.hinweis].filter(Boolean) : r.folge;
  $("#ergebnis-text").replaceChildren(...saetze.map((t) => element("li", "", t)));
  $("#ergebnis-text").hidden = !saetze.length; // nothing to say: header only
  ergebnis.hidden = false;
  ziel.scrollIntoView({ behavior: "smooth", block: "nearest" });
}

function zeigen(r) {
  const zustaende = [...document.querySelectorAll(".js-offen")];
  if (r.eingabefehler.length) {
    eingabefehlerZeigen(r.eingabefehler, zustaende);
    return;
  }
  ablaufZeigen(r.ablauf, zustaende);
  ergebnisZeigen(r, zustaende);
  meldung("");
}

async function pruefen(e) {
  e.preventDefault();
  if (!aktuell) return;
  speichern();
  ergebnisLeeren();
  $("#pruefen").disabled = true;
  meldung("Wird geprüft …");
  const r = await generator("fsmPruefen", { befehl: aktuell.id, zustaende: eingaben() });
  $("#pruefen").disabled = false;
  if (!r.ok) {
    meldung(r.fehler, true);
    return;
  }
  zeigen(r);
}

// --- start

/** Options from [{id, text}] (text missing for the datalist). */
function optionen(select, eintraege) {
  select.replaceChildren(...eintraege.map((b) => {
    const o = element("option", "", b.text);
    o.value = b.id;
    return o;
  }));
}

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
  const og = document.createElement("optgroup");
  og.label = "Eigener Befehl";
  const o = element("option", "", "Eigenen Befehl zusammenstellen …");
  o.value = EIGEN;
  og.append(o);
  sel.append(og);

  optionen($("#eigen-rd"), katalog.eigen.rd);
  optionen($("#eigen-pc"), katalog.eigen.pc);
  optionen($("#eigen-mem"), katalog.eigen.mem);
  optionen($("#signale"), katalog.vorschlaege.map((v) => ({ id: v })));
}

function zufall() {
  const neu = katalog.befehle.filter((b) => b.gruppe === "neu" && b.id !== $("#befehl").value);
  $("#befehl").value = neu[Math.floor(Math.random() * neu.length)].id;
  befehlWaehlen();
}

/** Set the remembered value if it (still) exists. */
function setzen(select, wert) {
  if ([...select.options].some((o) => o.value === wert)) select.value = wert;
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
  setzen($("#befehl"), alt.befehl);
  // suggestion for a custom instruction: rd <- PC + 4, PC <- Mem[rs1 + imm] (like jalm)
  setzen($("#eigen-rd"), alt.eigen?.rd ?? "pc4");
  setzen($("#eigen-pc"), alt.eigen?.pc ?? "m_rs1imm");
  setzen($("#eigen-mem"), alt.eigen?.mem ?? "-");
  for (const id of ["#befehl", "#zufall", "#leeren"]) $(id).disabled = false;
  await befehlWaehlen();
  meldung("");
}

$("#befehl").addEventListener("change", befehlWaehlen);
for (const id of ["#eigen-rd", "#eigen-pc", "#eigen-mem"]) $(id).addEventListener("change", befehlWaehlen);
$("#zufall").addEventListener("click", zufall);
$("#dazu").addEventListener("click", () => zustaendeAendern(true));
$("#weg").addEventListener("click", () => zustaendeAendern(false));
$("#leeren").addEventListener("click", () => {
  for (const i of document.querySelectorAll(".js-offen input")) {
    i.value = "";
    i.classList.remove("is-invalid");
  }
  ergebnisLeeren();
  speichern();
});
$("#formular").addEventListener("submit", pruefen);
starten();
