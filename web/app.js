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

/** One row per Testat, if the generator knows the template. "Eigene Auswahl" is fixed in the HTML. */
function testateZeigen(katalog, gewaehlt) {
  const ziel = $("#vorlagen");
  $("#laden").remove();
  const vorhanden = new Set(katalog.vorlagen.map((v) => v.id));
  for (const t of testate.filter((t) => vorhanden.has(t.vorlage))) {
    const zeile = vonVorlage("#testat-zeile");
    const input = zeile.querySelector("input");
    input.value = t.vorlage;
    input.checked = t.vorlage === gewaehlt;
    input.id = `testat-${t.nr}`;
    zeile.querySelector("label").htmlFor = input.id;
    zeile.querySelector(".js-titel").textContent = `Testat ${t.nr}: ${t.titel}`;
    zeile.querySelector(".js-aufgaben").textContent = t.aufgaben.join(", ");
    $("#eigen-zeile").before(zeile);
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

function gewaehlteVorlage() {
  return document.querySelector('input[name="vorlage"]:checked')?.value ?? "";
}

/** "eigen" (own exercises) or "vorlage" (a whole Testat). */
function modus() {
  return gewaehlteVorlage() === "eigen" ? "eigen" : "vorlage";
}

function modusZeigen() {
  $("#bereich-eigen").hidden = modus() !== "eigen";
}

/** A given seed means exactly one sheet. */
function seedGeaendert() {
  $("#anzahl").disabled = $("#seed").value.trim() !== "";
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
    return { modus: "vorlage", vorlage: gewaehlteVorlage(), anzahl };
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
  if ($("#seed").value.trim()) {
    const seed = seedLesen();
    if (!seed) {
      meldung("Ein Seed besteht aus 1 bis 16 Hex-Ziffern (0–9, a–f), z. B. 28f75d14275fd065.", true);
      $("#optionen").open = true;
      $("#seed").focus();
      return;
    }
    seeds = [seed];
  }
  merken(SPEICHER, auftrag); // the custom selection stays when a whole Testat is generated
  if (seeds) auftrag.anzahl = 1; // the remembered count stays for random sheets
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
    ? "Mit diesem Seed entsteht immer dieses Blatt:"
    : `Für dasselbe Blatt: ${teilenText(auftrag)} und dieser Seed.`;
  $("#ergebnis-titel").textContent = r.blaetter.length === 1 ? "1 Blatt erzeugt" : `${r.blaetter.length} Blätter erzeugt`;
  $("#ergebnis").hidden = false;
  meldung("Der Download startet automatisch.");
  link.click();
  $("#ergebnis").scrollIntoView({ behavior: "smooth", block: "nearest" });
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
  if (alt.anzahl > 1) $("#optionen").open = true; // do not hide a changed value
  modusZeigen();
  $("#seed").value = ""; // seed only on explicit request: always random on load
  seedGeaendert();
  $("#seed").addEventListener("input", seedGeaendert);
  for (const r of document.querySelectorAll('input[name="vorlage"]')) r.addEventListener("change", modusZeigen);
  $("#aufgabe-dazu").addEventListener("click", () => aufgabeHinzufuegen()?.focus());
  $("#formular").addEventListener("submit", erzeugenKlick);
  $("#erzeugen").disabled = false;
}

start();
