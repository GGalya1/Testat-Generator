// Shared helpers for all pages (app.js, code-runner.js, fsm-trainer.js); feedback.html loads only this file.

// Footer of all pages. Update at the start of each semester, together with the git tag.
const KURS = "Rechnerorganisation (TU Darmstadt), SoSe27";
const VERSION = "1.0";
const REPO = "https://github.com/GGalya1/Testat-Generator";

const fusszeile = document.querySelector("#fusszeile");
fusszeile.classList.add("d-flex", "flex-wrap", "justify-content-between", "column-gap-3");
const stand = document.createElement("span");
stand.textContent = `${KURS}, Version\u00a0${VERSION}`;
const fehlerLink = document.createElement("a");
// Issue form .github/ISSUE_TEMPLATE/fehler.yml with the version already filled in
fehlerLink.href = `${REPO}/issues/new?template=fehler.yml&version=${encodeURIComponent(VERSION)}`;
fehlerLink.target = "_blank";
fehlerLink.rel = "noopener";
fehlerLink.className = "text-reset ms-auto";
fehlerLink.textContent = "Fehler melden";
fusszeile.replaceChildren(stand, fehlerLink);

/** Status line (#status) below the button; fehler = red. */
export function meldung(text, fehler = false) {
  const status = document.querySelector("#status");
  status.className = fehler ? "mt-3 text-danger fw-semibold" : "mt-3 text-body-secondary";
  status.textContent = text;
}

/** Colours a Bootstrap card (border and header): "success", "warning", "danger" or null = neutral. */
export function karteFaerben(karte, farbe) {
  const kopf = karte.querySelector(".card-header");
  for (const f of ["success", "warning", "danger"]) {
    karte.classList.toggle(`border-${f}`, f === farbe);
    kopf.classList.toggle(`bg-${f}-subtle`, f === farbe);
  }
}

/** Remembered values from localStorage (this browser only), otherwise {}. */
export function gemerkt(schluessel) {
  try {
    const wert = JSON.parse(localStorage.getItem(schluessel));
    return wert && typeof wert === "object" ? wert : {};
  } catch {
    return {};
  }
}

/** Adds values to the remembered ones (other fields stay). */
export function merken(schluessel, werte) {
  try {
    localStorage.setItem(schluessel, JSON.stringify({ ...gemerkt(schluessel), ...werte }));
  } catch {
    // private mode, storage full etc.: ignore
  }
}

// --- light/dark: the script in each <head> sets data-bs-theme before the first paint; here only the button

const THEMA = "ro-theme";

// icons as SVG: moon/sun characters are not centred in every font
const MOND = '<svg width="16" height="16" viewBox="0 0 24 24" aria-hidden="true" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M20.5 14.5A8.5 8.5 0 1 1 9.5 3.5a7 7 0 0 0 11 11z"/></svg>';
const SONNE = '<svg width="16" height="16" viewBox="0 0 24 24" aria-hidden="true" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><circle cx="12" cy="12" r="4.2"/><path d="M12 2.5v2.2M12 19.3v2.2M2.5 12h2.2M19.3 12h2.2M5.3 5.3l1.6 1.6M17.1 17.1l1.6 1.6M5.3 18.7l1.6-1.6M17.1 6.9l1.6-1.6"/></svg>';

function themaSetzen(thema) {
  document.documentElement.dataset.bsTheme = thema;
  const knopf = document.querySelector("#thema");
  if (!knopf) return;
  const dunkel = thema === "dark";
  knopf.innerHTML = dunkel ? SONNE : MOND;
  knopf.setAttribute("aria-label", dunkel ? "Helles Design" : "Dunkles Design");
}

const themaKnopf = document.querySelector("#thema");
if (themaKnopf) {
  themaSetzen(document.documentElement.dataset.bsTheme === "dark" ? "dark" : "light");
  themaKnopf.addEventListener("click", () => {
    const neu = document.documentElement.dataset.bsTheme === "dark" ? "light" : "dark";
    themaSetzen(neu);
    try {
      localStorage.setItem(THEMA, neu);
    } catch {
      // without storage the choice lasts until reload
    }
  });
  // follow the system while nothing is chosen
  matchMedia("(prefers-color-scheme: dark)").addEventListener?.("change", (e) => {
    try {
      if (localStorage.getItem(THEMA)) return;
    } catch {
      // ignore
    }
    themaSetzen(e.matches ? "dark" : "light");
  });
}
