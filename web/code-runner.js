// Page "Code ausprobieren" (code runner), run in the web worker (WebApi.ausfuehren).
import { generatorStarten } from "./connection.js";
import { gemerkt, karteFaerben, meldung, merken } from "./page.js";

const SPEICHER = "probelauf-ro";

const BEISPIELE = {
  asm: `# Summe 1 + 2 + ... + n, Ergebnis in den Speicher
        addi a0, zero, 10      # n
        addi t0, zero, 0       # Summe
        addi t1, zero, 1       # i
schleife:
        blt  a0, t1, fertig    # i > n: fertig
        add  t0, t0, t1
        addi t1, t1, 1
        jal  zero, schleife
fertig:
        sw   t0, 0(gp)
`,
  c: `// Fakultät rekursiv
int fak(int n) {
    if (n <= 1) return 1;
    return n * fak(n - 1);
}

int main() {
    int x = fak(5);
    printf("fak(5) = %d\\n", x);
    return 0;
}
`,
};

const $ = (s) => document.querySelector(s);
const code = $("#code");
const generator = generatorStarten();

function sprache() {
  return $("#sprache").value;
}

function spracheAnpassen() {
  $("#nur-asm").hidden = sprache() === "c";
}

// --- remember (this browser only)

function speichern() {
  clearTimeout(merkenTimer);
  merken(SPEICHER, { quelle: code.value, sprache: sprache(), schritte: $("#schritte").checked, streng: $("#streng").checked });
}

/** Do not save on every keystroke; save immediately when running or leaving. */
let merkenTimer = 0;
function spaeterSpeichern() {
  clearTimeout(merkenTimer);
  merkenTimer = setTimeout(speichern, 300);
}
addEventListener("pagehide", speichern);

// --- line numbers

/** Lines with a message in the last report -> true = error (red number), false = hint (yellow), until the code changes. */
const gemeldeteZeilen = new Map();

function nummernZeigen() {
  const anzahl = code.value.split("\n").length;
  const breite = Math.max(2, String(anzahl).length);
  $("#nummern-breite").textContent = "0".repeat(breite);
  const teile = [];
  for (let n = 1; n <= anzahl; n++) {
    const text = String(n).padStart(breite);
    if (gemeldeteZeilen.has(n)) {
      const span = document.createElement("span");
      span.className = gemeldeteZeilen.get(n) ? "text-bg-danger" : "text-bg-warning";
      span.textContent = text;
      teile.push(span, "\n");
    } else teile.push(text + "\n");
  }
  $("#nummern").replaceChildren(...teile);
  nummernSchieben();
}

/** The numbers scroll with the code. */
function nummernSchieben() {
  $("#nummern").style.transform = `translateY(${-code.scrollTop}px)`;
}

/** Selects a line in the code field and scrolls to it. */
function zeileZeigen(n) {
  const zeilen = code.value.split("\n");
  const start = zeilen.slice(0, n - 1).reduce((s, z) => s + z.length + 1, 0);
  code.focus();
  code.setSelectionRange(start, start + (zeilen[n - 1] ?? "").length);
  code.scrollTop = (n - 4) * parseFloat(getComputedStyle(code).lineHeight);
  code.scrollLeft = 0;
}

// --- show report

const hex = (zahl) => "0x" + (zahl >>> 0).toString(16).toUpperCase().padStart(8, "0");

/** Fills a table body; a cell is a text or {text, klasse}. */
function tabelle(tbody, zeilen) {
  tbody.replaceChildren(...zeilen.map((zellen) => {
    const tr = document.createElement("tr");
    for (const z of zellen) {
      const td = tr.insertCell();
      td.textContent = z.text ?? z;
      if (z.klasse) td.className = z.klasse;
    }
    return tr;
  }));
}

const rechts = (text) => ({ text, klasse: "text-end" });

function meldungenZeigen(meldungen) {
  $("#meldungen").hidden = !meldungen.length;
  $("#meldungen").replaceChildren(...meldungen.map((m) => {
    const box = document.importNode($("#meldung").content, true).firstElementChild;
    box.classList.add(m.fehler ? "alert-danger" : "alert-warning");
    const link = box.querySelector(".js-zeile");
    if (m.zeile) {
      link.textContent = `Zeile ${m.zeile}`;
      link.addEventListener("click", (e) => { e.preventDefault(); zeileZeigen(m.zeile); });
    } else link.remove();
    box.querySelector(".js-text").textContent = (m.zeile ? ": " : "") + m.text;
    const quelltext = box.querySelector(".js-code");
    const einzug = Math.max(0, m.code.search(/\S/)); // without indentation, the arrow below moves along
    quelltext.textContent = m.code.split("\n").map((z) => z.slice(einzug)).join("\n");
    quelltext.hidden = !m.code;
    return box;
  }));
}

/** Errors first, then output and values. Empty parts are hidden. */
function berichtZeigen(r) {
  meldungenZeigen(r.meldungen);
  $("#konvention").hidden = !r.konvention;
  $("#konvention").textContent = `Aufrufkonvention: ${r.konvention}.`;

  $("#ausgabe").hidden = !r.ausgabe;
  $("#ausgabe .js-text").textContent = r.ausgabe;
  $("#rueckgabe").hidden = r.rueckgabe === null;
  $("#rueckgabe .js-wert").textContent = r.rueckgabe;

  const variablen = r.variablen ?? [];
  $("#variablen").hidden = !variablen.length;
  tabelle($("#variablen tbody"), variablen.map((v) => [{ text: v.name, klasse: "pe-4" }, v.wert]));

  const register = r.register ?? [];
  $("#asm-werte").hidden = !register.length && !r.speicher.length;
  $("#register").hidden = !register.length;
  tabelle($("#register tbody"), register.map((x) => [`${x.name} (x${x.nummer})`, rechts(x.wert), rechts(hex(x.wert))]));
  $("#speicher").hidden = !r.speicher.length;
  tabelle($("#speicher tbody"), r.speicher.map((w) => [hex(w.adresse), rechts(w.wert), rechts(hex(w.wert))]));
  $("#speicher .js-rest").textContent = r.speicherRest ? `${r.speicherRest} weitere Wörter nicht gezeigt` : "";

  $("#befehle").hidden = !r.schritte.length;
  $("#befehle .js-rest").textContent = r.gekuerzt ? ` (die ersten ${r.schritte.length})` : "";
  tabelle($("#befehle tbody"), r.schritte.map((s) => [{ text: s.zeile, klasse: "text-end pe-3" },
    { text: hex(s.adresse), klasse: "d-none d-sm-table-cell" }, s.befehl,
    s.aenderungen.map((a) => `${a.ziel}: ${a.alt} → ${a.neu}`).join(", ")]));
  $("#schritte-liste").scrollTop = 0;

  // nothing to say (e.g. a program without any effect): header only
  const inhalt = $("#bericht .card-body");
  inhalt.hidden = [...inhalt.children].every((e) => e.hidden);
}

async function ausfuehrenKlick(e) {
  e.preventDefault();
  const knopf = $("#ausfuehren");
  if (knopf.disabled) return;
  speichern();
  knopf.disabled = true;
  meldung("Wird ausgeführt …");
  const r = await generator("ausfuehren", {
    quelle: code.value, sprache: sprache(), schritte: $("#schritte").checked, streng: $("#streng").checked,
  });
  knopf.disabled = false;

  if (!r.ok) {
    $("#bericht").hidden = true;
    meldung(r.fehler, true);
    return;
  }
  meldung("");
  const bericht = $("#bericht");
  const hinweise = r.meldungen.filter((m) => !m.fehler).length;
  karteFaerben(bericht, r.fehler ? "danger" : hinweise ? "warning" : "success");
  $("#bericht-titel").textContent = r.fehler ? "Fehler gefunden"
    : hinweise ? `Durchgelaufen, mit ${hinweise === 1 ? "Hinweis" : "Hinweisen"}` : "Ohne Fehler durchgelaufen";
  const erkannt = r.erkannt ? `${r.sprache === "asm" ? "Assembler" : "C"} erkannt, ` : "";
  $("#bericht-info").textContent = erkannt + (r.ablauf ?? r.syntax);
  berichtZeigen(r);
  gemeldeteZeilen.clear();
  for (const m of r.meldungen) gemeldeteZeilen.set(m.zeile, m.fehler || gemeldeteZeilen.get(m.zeile) === true);
  nummernZeigen();
  bericht.hidden = false;
  if (bericht.getBoundingClientRect().top > innerHeight * 0.6) bericht.scrollIntoView({ behavior: "smooth", block: "start" });
}

// --- input field

let escGedrueckt = false;

function einfuegen(text) {
  // execCommand keeps undo (Ctrl+Z) working; otherwise setRangeText
  if (!document.execCommand || !document.execCommand("insertText", false, text)) {
    code.setRangeText(text, code.selectionStart, code.selectionEnd, "end");
  }
}

code.addEventListener("keydown", (e) => {
  if (e.key === "Enter" && (e.ctrlKey || e.metaKey)) {
    e.preventDefault();
    $("#formular").requestSubmit();
    return;
  }
  if (e.key === "Escape") {
    escGedrueckt = true;
    return;
  }
  if (e.key === "Tab" && !e.shiftKey && !e.ctrlKey && !e.altKey && !e.metaKey && !escGedrueckt) {
    e.preventDefault();
    einfuegen("    ");
  }
  escGedrueckt = false;
});
code.addEventListener("input", () => {
  gemeldeteZeilen.clear();
  nummernZeigen();
  spaeterSpeichern();
});
code.addEventListener("scroll", nummernSchieben);

for (const b of document.querySelectorAll("[data-beispiel]")) {
  b.addEventListener("click", () => {
    const neu = BEISPIELE[b.dataset.beispiel];
    const leerOderBeispiel = !code.value.trim() || Object.values(BEISPIELE).includes(code.value);
    if (!leerOderBeispiel && !confirm("Den Code im Feld durch das Beispiel ersetzen?")) return;
    code.value = neu;
    gemeldeteZeilen.clear();
    nummernZeigen();
    $("#sprache").value = b.dataset.beispiel;
    spracheAnpassen();
    spaeterSpeichern();
    code.focus();
    code.setSelectionRange(0, 0);
    code.scrollTop = 0;
  });
}

// --- start

const alt = gemerkt(SPEICHER);
if (typeof alt.quelle === "string") code.value = alt.quelle;
nummernZeigen();
if (["", "asm", "c"].includes(alt.sprache)) $("#sprache").value = alt.sprache;
$("#schritte").checked = alt.schritte === true;
$("#streng").checked = alt.streng === true;
spracheAnpassen();

$("#sprache").addEventListener("change", () => { spracheAnpassen(); spaeterSpeichern(); });
$("#schritte").addEventListener("change", spaeterSpeichern);
$("#streng").addEventListener("change", spaeterSpeichern);
$("#formular").addEventListener("submit", ausfuehrenKlick);
$("#ausfuehren").disabled = false;
