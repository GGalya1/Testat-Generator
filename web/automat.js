// Bedienung der Seite "Automat üben": Zustaende nach Fetch/Decode anlegen, mit Steuersignalen fuellen und pruefen.
// Gerechnet wird im Web Worker (generator-kern.js -> WebApi.fsmKatalog / fsmBefehl / fsmPruefen = FsmTrainer).
import { generatorStarten } from "./verbindung.js";
import { gemerkt, meldung, merken } from "./seite.js";

const SPEICHER = "automat-ro";
const EIGEN = "eigen";

const $ = (s) => document.querySelector(s);
const generator = generatorStarten();

let katalog = null;
/** Aktueller Befehl {id, syntax, format, wirkung} oder null (eigener Befehl ohne gueltige Wahl). */
let aktuell = null;
/** Eingaben je Befehl (nur in diesem Browser): {id: [[feld, ...], ...]}, die Zahl der Zustaende inklusive. */
let felderJeBefehl = {};
/** Laufende Nummer, damit eine alte Antwort von fsmBefehl keinen neueren Befehl ueberschreibt. */
let wahlNummer = 0;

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

function zustandZeichnen(i, werte, letzter, gesperrt) {
  const li = element("li", "fsm-zustand offen");
  li.dataset.zustand = String(i);
  const kopf = element("div", "z-kopf");
  kopf.append(element("span", "z-name", "Z" + (i + 1)),
    element("span", "z-titel", "Takt " + (i + 3) + (letzter ? " · danach zurück zu S0" : "")));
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
    input.disabled = gesperrt;
    input.addEventListener("input", eingabeGeaendert);
    felder.append(input);
  }
  li.append(kopf, felder, element("div", "z-meldungen"));
  return li;
}

/** Zeichnet S0, S1 und die Zustaende aus werte (mindestens einer). */
function automatZeichnen(werte) {
  const n = Math.min(Math.max(werte.length, 1), katalog.maxZustaende);
  const liste = $("#zustaende");
  liste.replaceChildren();
  liste.append(gegebenerZustand(katalog.gegeben[0]), pfeil(), gegebenerZustand(katalog.gegeben[1]));
  for (let i = 0; i < n; i++) {
    liste.append(pfeil(), zustandZeichnen(i, werte[i], i === n - 1, !aktuell));
  }
  liste.append(pfeil(), element("li", "fsm-zurueck", "↺ zurück zu S0 (Fetch)"));
  $("#dazu").disabled = !aktuell || n >= katalog.maxZustaende;
  $("#weg").disabled = !aktuell || n <= 1;
  $("#dazu").textContent = n >= katalog.maxZustaende
    ? `Höchstens ${katalog.maxZustaende} Zustände` : "+ Zustand hinzufügen";
  ergebnisLeeren();
}

// ---------------------------------------------------------------- Befehl

function befehlZeigen(b) {
  aktuell = b;
  $("#befehl-info").hidden = !b;
  $("#pruefen").disabled = !b;
  if (b) {
    $("#b-syntax").textContent = b.syntax;
    $("#b-format").textContent = b.format;
    $("#b-wirkung").textContent = b.wirkung;
  }
  automatZeichnen(b ? felderJeBefehl[b.id] ?? [[]] : [[]]);
}

function eigenId() {
  return `eigen:${$("#eigen-rd").value},${$("#eigen-pc").value},${$("#eigen-mem").value}`;
}

/** Nach jeder Aenderung der Auswahl: Katalogbefehl direkt, eigener Befehl ueber fsmBefehl (Format, Fehler). */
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

// ---------------------------------------------------------------- Eingaben

function eingaben() {
  return [...document.querySelectorAll(".fsm-zustand.offen")].map((z) =>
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
  e.target.classList.remove("falsch");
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
    const felder = document.querySelectorAll(".fsm-zustand.offen");
    felder[felder.length - 1].querySelector("input").focus();
  }
}

// ---------------------------------------------------------------- Ergebnis

function ergebnisLeeren() {
  $("#ergebnis").hidden = true;
  for (const z of document.querySelectorAll(".fsm-zustand.offen")) {
    z.classList.remove("fehlerhaft", "richtig");
    z.querySelector(".z-meldungen").replaceChildren();
  }
  $(".fsm-zurueck")?.classList.remove("fehlerhaft");
  meldung("");
}

function liste(ul, eintraege) {
  ul.replaceChildren(...eintraege.map((t) => element("li", "", t)));
  ul.hidden = eintraege.length === 0;
}

function absatz(p, text) {
  p.textContent = text ?? "";
  p.hidden = !text;
}

/** Eingabefehler an den Feldern markieren (Zustand -1: Meldung in der Statuszeile). */
function eingabefehlerZeigen(fehler, zustaende) {
  for (const f of fehler) {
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
  if (zustaende.length && fehler.some((f) => zustaende[f.zustand])) meldung("Bitte die markierten Eingaben korrigieren.", true);
}

/** "Was passiert" in jedem Zustand. */
function ablaufZeigen(ablauf, zustaende) {
  ablauf.forEach((wirkungen, i) => {
    const ul = element("ul", "z-wirkung");
    ul.setAttribute("aria-label", "Was in diesem Zustand passiert");
    for (const w of wirkungen) ul.append(element("li", "", w));
    zustaende[i].querySelector(".z-meldungen").append(ul);
  });
}

/** Kasten "Ergebnis" und die Markierung im Automaten. */
function ergebnisZeigen(r, zustaende) {
  const ergebnis = $("#ergebnis");
  ergebnis.hidden = false;
  ergebnis.classList.toggle("ohne-fehler", r.richtig);
  ergebnis.classList.toggle("mit-fehler", !r.richtig);
  if (r.richtig) {
    $("#ergebnis-titel").textContent = "Richtig";
    $("#ergebnis-info").textContent = "Die Wirkung stimmt, und alle Regeln des Datenpfads sind eingehalten.";
    zustaende.forEach((z) => z.classList.add("richtig"));
    absatz($("#ergebnis-hinweis"), r.hinweis);
    absatz($("#ergebnis-fehler"), null);
    liste($("#ergebnis-hinweise"), []);
    $("#ergebnis-folge").hidden = true;
  } else {
    const fehlt = r.fehler.zustand >= zustaende.length;
    $("#ergebnis-titel").textContent = fehlt ? "Noch nicht fertig" : "Noch nicht richtig";
    $("#ergebnis-info").textContent = fehlt ? "Bis hierher stimmt es, es fehlen noch Zustände."
      : "Z" + (r.fehler.zustand + 1) + " ist der erste Zustand, ab dem es nicht mehr stimmt.";
    if (fehlt) $(".fsm-zurueck").classList.add("fehlerhaft");
    else zustaende[r.fehler.zustand].classList.add("fehlerhaft");
    absatz($("#ergebnis-hinweis"), null);
    absatz($("#ergebnis-fehler"), r.fehler.text);
    liste($("#ergebnis-hinweise"), r.fehler.hinweise);
    liste($("#folge-liste"), r.folge);
    $("#ergebnis-folge").hidden = r.folge.length === 0;
  }
  ergebnis.scrollIntoView({ behavior: "smooth", block: "nearest" });
}

function zeigen(r) {
  const zustaende = [...document.querySelectorAll(".fsm-zustand.offen")];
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

// ---------------------------------------------------------------- Start

/** Optionen aus [{id, text}] (text fehlt bei der datalist). */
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

/** Gemerkten Wert setzen, wenn es ihn (noch) gibt. */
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
  // Vorschlag fuer den eigenen Befehl: rd <- PC + 4, PC <- Mem[rs1 + imm] (wie jalm)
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
  for (const i of document.querySelectorAll(".fsm-zustand.offen input")) {
    i.value = "";
    i.classList.remove("falsch");
  }
  ergebnisLeeren();
  speichern();
});
$("#formular").addEventListener("submit", pruefen);
starten();
