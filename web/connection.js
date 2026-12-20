// Connection from a page to the generator core: in a web worker if module workers are supported,
// otherwise directly on the page.
// Sources: [MDN-Workers], [WebDev-ModuleWorkers]. See SOURCES.md.

/**
 * Starts the worker and returns (typ, auftrag) => Promise<Antwort>.
 * typ: "katalog", "erzeugen", "ausfuehren", "fsmKatalog", "fsmBefehl" or "fsmPruefen" (see generator-core.js).
 */
export function generatorStarten() {
  let direkt = null;
  const direktAusfuehren = async (typ, auftrag) => {
    direkt ??= import("./generator-core.js");
    try {
      return await (await direkt).bearbeiten(typ, auftrag);
    } catch (err) {
      return { ok: false, fehler: String(err && err.message ? err.message : err) };
    }
  };

  let worker = null;
  try {
    worker = new Worker(new URL("generator-worker.js", import.meta.url), { type: "module" });
  } catch {
    worker = null;
  }
  if (!worker) return direktAusfuehren;

  let naechste = 1;
  const offen = new Map();
  let ohneWorker = false;
  // send requests only after the worker has loaded its module (it says "bereit")
  let workerBereit;
  const bereit = new Promise((r) => { workerBereit = r; });
  worker.onmessage = (e) => {
    if (e.data.bereit) {
      workerBereit();
      return;
    }
    const eintrag = offen.get(e.data.id);
    offen.delete(e.data.id);
    eintrag?.fertig(e.data);
  };
  // browser without module workers: same directly on the page
  worker.onerror = (e) => {
    e.preventDefault();
    ohneWorker = true;
    worker.terminate();
    for (const [id, eintrag] of offen) {
      offen.delete(id);
      direktAusfuehren(eintrag.typ, eintrag.auftrag).then(eintrag.fertig);
    }
  };
  return (typ, auftrag) => {
    if (ohneWorker) return direktAusfuehren(typ, auftrag);
    return new Promise((fertig) => {
      const id = naechste++;
      offen.set(id, { typ, auftrag, fertig });
      bereit.then(() => {
        if (!ohneWorker && offen.has(id)) worker.postMessage({ id, typ, auftrag });
      });
    });
  };
}
