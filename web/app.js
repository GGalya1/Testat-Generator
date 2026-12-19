// Page "Uebungsblaetter". The work is done by generator-kern.js (in a web worker).
import { generatorStarten } from "./verbindung.js";
import { gemerkt, meldung, merken } from "./seite.js";

// The four Testate (cards and groups) come from the catalogue (Testate.java), each
// { nr, titel, vorlage, aufgaben, typen }. Unknown types go to "Weitere".
let testate = [];

const MAX_AUFGABEN = 12;
const MAX_BLAETTER = 10;
const SPEICHER = "uebungsblaetter-ro";

const $ = (s) => document.querySelector(s);

const generator = generatorStarten();

// --- display

/** Copy of a <template> in the document (not in the inert template document). */
function vonVorlage(sel) {
  return document.importNode($(sel).content, true).firstElementChild;
}

function pfeile(text) {
  return text.replace(/->/g, "→");
}

/** Exercise types grouped by Testat (for "Eigene Auswahl"). */
function gruppiert(ids) {
  const gruppen = testate.map((t) => ({ name: `Testat ${t.nr}: ${t.titel}`, ids: t.typen.filter((id) => ids.includes(id)) }));
  const bekannt = new Set(testate.flatMap((t) => t.typen));
  const rest = ids.filter((id) => !bekannt.has(id));
  if (rest.length) gruppen.push({ name: "Weitere", ids: rest });
  return gruppen.filter((g) => g.ids.length);
}

/** One card per Testat, if the generator knows the template. */
function testateZeigen(katalog, gewaehlt) {
  const ziel = $("#vorlagen");
  ziel.replaceChildren();
  const vorhanden = new Set(katalog.vorlagen.map((v) => v.id));
  for (const t of testate.filter((t) => vorhanden.has(t.vorlage))) {
    const karte = vonVorlage("#testat-karte");
    const input = karte.querySelector("input");
    input.value = t.vorlage;
    input.checked = t.vorlage === gewaehlt;
    input.id = `testat-${t.nr}`;
    karte.querySelector("label").htmlFor = input.id;
    karte.querySelector(".js-nr").textContent = `Testat ${t.nr}`;
    karte.querySelector(".js-titel").textContent = t.titel;
    const liste = karte.querySelector(".js-aufgaben");
    for (const a of t.aufgaben) {
      const li = document.createElement("li");
      li.textContent = a;
      liste.append(li);
    }
    ziel.append(karte);
  }
  const erste = ziel.querySelector("input");
  if (erste && !ziel.querySelector("input:checked")) erste.checked = true;
}

let typen = [];

/** Fills the select with all exercise types, grouped by Testat. */
function typenFuellen(select) {
  for (const g of gruppiert(typen.map((t) => t.id))) {
    const og = document.createElement("optgroup");
    og.label = g.name;
    for (const id of g.ids) {
      const t = typen.find((x) => x.id === id);
      const o = document.createElement("option");
      o.value = id;
      const kurz = pfeile(t.hilfe.split(/[,;]\s*Parameter|\s+\(/)[0]);
      o.textContent = `${id}: ${kurz}`;
      og.append(o);
    }
    select.append(og);
  }
}

function aufgabeHinzufuegen(typ = null, param = "") {
  const liste = $("#aufgaben");
  if (liste.children.length >= MAX_AUFGABEN) return;
  const zeile = vonVorlage("#aufgabe-zeile");
  const select = zeile.querySelector(".js-typ");
  typenFuellen(select);
  liste.append(zeile); // insert first, then set values
  const input = zeile.querySelector(".js-param");
  const hilfe = zeile.querySelector(".js-hilfe");
  select.value = typ && typen.some((t) => t.id === typ) ? typ : typen[0].id;
  input.value = param;

  const aktualisieren = () => {
    const t = typen.find((x) => x.id === select.value);
    hilfe.textContent = pfeile(t.hilfe);
    const ohne = /ohne Parameter/i.test(t.hilfe);
    input.disabled = ohne;
    input.placeholder = ohne ? "keine Parameter" : "Parameter (optional)";
    if (ohne) input.value = "";
  };
  select.addEventListener("change", aktualisieren);
  aktualisieren();

  zeile.querySelector(".js-weg").addEventListener("click", () => {
    zeile.remove();
    knoepfeAnpassen();
  });
  knoepfeAnpassen();
  return select;
}

function knoepfeAnpassen() {
  const n = $("#aufgaben").children.length;
  $("#aufgabe-dazu").hidden = n >= MAX_AUFGABEN;
  for (const b of document.querySelectorAll(".js-weg")) b.hidden = n <= 1;
}

function modus() {
  return document.querySelector('input[name="modus"]:checked').value;
}

function modusZeigen() {
  const eigen = modus() === "eigen";
  $("#bereich-vorlage").hidden = eigen;
  $("#bereich-eigen").hidden = !eigen;
}

/** "zufall" or "eigen" (seed given: exactly one sheet with this seed). */
function seedModus() {
  return document.querySelector('input[name="seedmodus"]:checked').value;
}

function seedModusZeigen() {
  const eigen = seedModus() === "eigen";
  $("#seed-feld").hidden = !eigen;
  $("#anzahl-feld").hidden = eigen;
}

/** Entered seed as hex (0x and spaces allowed); otherwise null. */
function seedLesen() {
  const s = $("#seed").value.replace(/\s+/g, "").replace(/^0x/i, "").toLowerCase();
  return /^[0-9a-f]{1,16}$/.test(s) ? s : null;
}

/** How to share the sheet: Testat number or "eigene Auswahl", plus the seed. */
function teilenText(auftrag) {
  if (auftrag.modus === "eigen") return "dieselbe eigene Auswahl";
  const t = testate.find((x) => x.vorlage === auftrag.vorlage);
  return t ? `Testat ${t.nr}` : "dieselbe Vorlage";
}

// --- generate

function auftragLesen() {
  const anzahl = Math.min(MAX_BLAETTER, Math.max(1, parseInt($("#anzahl").value, 10) || 1));
  $("#anzahl").value = anzahl;
  if (modus() === "vorlage") {
    const v = document.querySelector('input[name="vorlage"]:checked');
    return { modus: "vorlage", vorlage: v ? v.value : "", anzahl };
  }
  const zeilen = [...document.querySelectorAll(".js-aufgabe")].map((z) => ({
    typ: z.querySelector("select").value,
    param: z.querySelector(".js-param").value.replace(/\s+/g, ""),
  }));
  const kette = zeilen.map((z) => (z.param ? `${z.typ}:${z.param}` : z.typ)).join(" ");
  return { modus: "eigen", kette, zeilen, titel: $("#titel").value.trim(), anzahl };
}

let letzteUrl = null;

async function erzeugenKlick(e) {
  e.preventDefault();
  const knopf = $("#erzeugen");
  const auftrag = auftragLesen();
  let seeds;
  if (seedModus() === "eigen") {
    const seed = seedLesen();
    if (!seed) {
      meldung("Ein Seed besteht aus 1 bis 16 Hex-Ziffern (0–9, a–f), z. B. 28f75d14275fd065.", true);
      $("#seed").focus();
      return;
    }
    seeds = [seed];
  }
  merken(SPEICHER, auftrag); // the custom selection stays when a whole Testat is generated
  if (seeds) auftrag.anzahl = 1; // the remembered count stays for "Zufaellig"
  knopf.disabled = true;
  meldung(auftrag.anzahl === 1 ? "Blatt wird erzeugt …" : `${auftrag.anzahl} Blätter werden erzeugt …`);

  const r = await generator("erzeugen", auftrag.modus === "vorlage"
    ? { vorlage: auftrag.vorlage, anzahl: auftrag.anzahl, seeds }
    : { kette: auftrag.kette, titel: auftrag.titel, anzahl: auftrag.anzahl, seeds });
  knopf.disabled = false;

  if (!r.ok) {
    meldung(r.fehler, true);
    return;
  }

  if (letzteUrl) URL.revokeObjectURL(letzteUrl);
  letzteUrl = URL.createObjectURL(new Blob([r.zip], { type: "application/zip" }));
  const dateiname = `${r.name}.zip`;
  const link = $("#download");
  link.href = letzteUrl;
  link.download = dateiname;
  link.textContent = `${dateiname} herunterladen`;

  const liste = $("#blaetter");
  liste.replaceChildren();
  r.blaetter.forEach((b, i) => {
    const li = document.createElement("li");
    li.append(`Blatt ${i + 1}: ${r.titel}, Seed `);
    const c = document.createElement("code");
    c.textContent = b.seed;
    li.append(c, " ", kopierKnopf(b.seed));
    liste.append(li);
  });
  $("#ergebnis-hinweis").textContent = seeds
    ? "Mit diesem Seed entsteht immer dieses Blatt."
    : `Zum Teilen: ${teilenText(auftrag)} und Seed weitergeben.`;
  $("#ergebnis-titel").textContent = r.blaetter.length === 1 ? "1 Blatt erzeugt" : `${r.blaetter.length} Blätter erzeugt`;
  $("#ergebnis").hidden = false;
  meldung(`Fertig in ${r.dauer} ms. Der Download startet automatisch.`);
  link.click();
}

/** Button that copies the seed to the clipboard. */
function kopierKnopf(seed) {
  const k = document.createElement("button");
  k.type = "button";
  k.className = "btn btn-sm btn-link py-0";
  k.textContent = "Kopieren";
  k.setAttribute("aria-label", `Seed ${seed} kopieren`);
  k.addEventListener("click", async () => {
    try {
      await navigator.clipboard.writeText(seed);
      k.textContent = "Kopiert";
    } catch {
      // no clipboard (e.g. http): select the seed, then Ctrl+C
      getSelection().selectAllChildren(k.previousElementSibling);
      k.textContent = "Markiert – Strg+C";
    }
    setTimeout(() => { k.textContent = "Kopieren"; }, 2000);
  });
  return k;
}

// --- start

async function start() {
  const r = await generator("katalog");
  if (!r.ok) {
    $("#vorlagen").replaceChildren();
    meldung("Der Generator konnte nicht geladen werden: " + r.fehler, true);
    return;
  }
  const alt = gemerkt(SPEICHER);
  typen = r.katalog.typen;
  testate = r.katalog.testate ?? [];
  testateZeigen(r.katalog, alt.vorlage);

  const zeilen = Array.isArray(alt.zeilen) && alt.zeilen.length ? alt.zeilen : [{ typ: "asm2bin", param: "" }];
  for (const z of zeilen) aufgabeHinzufuegen(z.typ, z.param ?? "");
  if (typeof alt.titel === "string") $("#titel").value = alt.titel;
  if (alt.anzahl) $("#anzahl").value = alt.anzahl;
  // always start with "Ganzes Testat"; the custom selection is remembered
  document.querySelector('input[name="modus"][value="vorlage"]').checked = true;
  modusZeigen();
  // seed only on explicit request: always "Zufaellig" on load
  document.querySelector('input[name="seedmodus"][value="zufall"]').checked = true;
  seedModusZeigen();
  for (const r of document.querySelectorAll('input[name="seedmodus"]')) {
    r.addEventListener("change", () => {
      seedModusZeigen();
      if (seedModus() === "eigen") $("#seed").focus();
    });
  }

  for (const r of document.querySelectorAll('input[name="modus"]')) r.addEventListener("change", modusZeigen);
  $("#aufgabe-dazu").addEventListener("click", () => aufgabeHinzufuegen()?.focus());
  $("#formular").addEventListener("submit", erzeugenKlick);
  $("#erzeugen").disabled = false;
}

start();
