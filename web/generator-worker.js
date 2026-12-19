// Runs as a web worker so the page does not freeze while generating or running code.
import { bearbeiten } from "./generator-kern.js";

self.onmessage = async (e) => {
  const { id, typ, auftrag } = e.data;
  try {
    const r = await bearbeiten(typ, auftrag);
    // id last: a field "id" in the answer must not overwrite the request id
    self.postMessage({ ...r, id }, r.ok && r.zip ? [r.zip.buffer] : []);
  } catch (err) {
    self.postMessage({ id, ok: false, fehler: String(err && err.message ? err.message : err) });
  }
};

// only now onmessage is set; earlier messages could be lost
self.postMessage({ bereit: true });
