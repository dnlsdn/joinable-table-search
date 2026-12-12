// HW5 deck "Joinable table search" (D7). Sober Metropolis style, as the group's homework 2 and 4
// decks: dark title band, orange progress bar, booktabs tables, no code on the slides.
// Content comes ONLY from slides/fabio.md, gioia.md, daniel.md: title, line (Riga), tables, figures
// (PNG paths named in Figura), footnote (Nota a piè), speech and source (speaker notes). The few
// drawn figures below (pipelines, big numbers) restate numbers written in those files; when a
// file changes, rebuild and check that the drawn numbers still match.
// Slides marked "DA COMPLETARE" are rendered as they are, with a visible tag and a dashed box in
// place of a missing figure: nothing is filled in here.
// Usage: python3 slides/build/build.py  (writes the pptx with notes and the PDF without notes).
// Env: OUT = output pptx, NONOTES=1 = no speaker notes.
const fs = require("fs");
const path = require("path");
const P = require("pptxgenjs");

const ROOT = path.resolve(__dirname, "..", "..");
const OUT = process.env.OUT || path.join(ROOT, "slides", "joinable-table-search.pptx");
const NOTES = !process.env.NONOTES;

// ---------- style ----------
const F = "Calibri";
const DK = "23373B", OR = "EB811B", BG = "FAFAFA", BL = "E9ECEC", MUT = "6B7B7E", SOFT = "C9D3D5", WH = "FFFFFF";
const W = 10, X0 = 0.45, CW = 9.1;
const TOP = 1.32, FOOTY = 4.74; // content area between the line and the footnote
const SPK = { Daniel: "Daniel Sadun", Fabio: "Fabio Massimo Di Marco", Gioia: "Gioia Buratti" };
// cover: alphabetical order by surname, institutional emails in the same order (null = still missing):
// Buratti from her answer to Daniel (11 Dec), Di Marco from his commits, Sadun from his homework 3 report
const TEAM = "Gioia Buratti, Fabio Massimo Di Marco, Daniel Sadun";
const EMAILS = ["gio.buratti2@stud.uniroma3.it", "fab.dimarco@stud.uniroma3.it", "dan.sadun@stud.uniroma3.it"];
const REPO = "github.com/dnlsdn/joinable-table-search";
const DEMO = "joinable-table-search.denmarkeast.cloudapp.azure.com"; // deploy/README.md

// order of the talk (PLAN.md, "Presentation"): [file, speaker, first slide, last slide, section]
const ORDER = [
  ["fabio.md", "Fabio", 1, 5, "Dataset"],
  ["gioia.md", "Gioia", 1, 5, "Sfide"],
  ["daniel.md", "Daniel", 1, 3, "Correttezza"],
  ["daniel.md", "Daniel", 4, 6, "Efficienza"],
  ["fabio.md", "Fabio", 6, 9, "Efficacia"],
  ["gioia.md", "Gioia", 6, 7, "Demo e limiti"],
];

// ---------- markdown ----------
const unescape = (t) => t.replace(/\\\|/g, "|");
const clean = (t) => unescape(t).replace(/`/g, "");
const plain = (t) => clean(t).replace(/\*\*/g, "");
// text runs: **bold** becomes bold orange
function runs(text, base = {}) {
  const out = [];
  const re = /\*\*(.+?)\*\*/g;
  let last = 0, m;
  while ((m = re.exec(text)) !== null) {
    if (m.index > last) out.push({ text: clean(text.slice(last, m.index)), options: { ...base } });
    out.push({ text: clean(m[1]), options: { ...base, bold: true, color: OR } });
    last = re.lastIndex;
  }
  if (last < text.length) out.push({ text: clean(text.slice(last)), options: { ...base } });
  return out.length ? out : [{ text: "", options: { ...base } }];
}
const cap = (t) => (t.startsWith("`") ? t : t.charAt(0).toUpperCase() + t.slice(1));
const splitRow = (l) => l.trim().replace(/^\|/, "").replace(/\|$/, "").split(/(?<!\\)\|/).map((c) => c.trim());

function parseFile(file, speaker) {
  const text = fs.readFileSync(path.join(ROOT, "slides", file), "utf-8");
  const parts = text.split(/^## Slide (\d+)\. (.*)$/m);
  const slides = [];
  for (let i = 1; i < parts.length; i += 3) {
    const num = +parts[i];
    let title = parts[i + 1].trim();
    const todo = /DA COMPLETARE/.test(title);
    title = title.replace(/\s*\(DA COMPLETARE\)\s*/, "");
    const s = { key: `${speaker.toLowerCase()}-${num}`, num, speaker, title, todo, lead: "", figure: "", tables: [], after: [], foot: "", source: "", speech: "", speechHead: "" };
    let mode = null, table = [];
    const flush = () => {
      if (table.length) s.tables.push(table.filter((l) => !/^\|\s*:?-/.test(l)).map(splitRow));
      table = [];
    };
    for (const raw of parts[i + 2].split("\n")) {
      const l = raw.trimEnd();
      if (/^---\s*$/.test(l)) { flush(); mode = null; continue; }
      const f = l.match(/^\*\*(Riga|Figura|Nota a piè|Fonte|Discorso)(?=[\s(:])(.*?):\*\*\s*(.*)$/);
      if (f) {
        flush();
        mode = { Riga: "lead", Figura: "figure", "Nota a piè": "foot", Fonte: "source", Discorso: "speech" }[f[1]];
        if (mode === "speech") s.speechHead = f[2].trim();
        s[mode] = f[3];
        continue;
      }
      if (l.startsWith("|") && (mode === "figure" || mode === "after")) { table.push(l); continue; }
      if (table.length) { flush(); mode = "after"; }
      if (l.trim() === "") { if (mode === "speech") s.speech += "\n\n"; continue; }
      if (!mode) continue;
      if (mode === "after") { s.after.push(l.trim()); continue; }
      s[mode] += (s[mode] && !s[mode].endsWith("\n") ? " " : "") + l.trim();
    }
    flush();
    // "after" lines: one paragraph per blank-separated block
    const after = s.after.join(" ").trim().replace(/^Sotto[^:]*:\s*/, "");
    s.after = after ? [after] : [];
    s.pngs = [...s.figure.matchAll(/`((?:results|docs)\/[^`]+\.png)`/g)].map((m) => m[1]);
    s.speech = s.speech.replace(/\n{3,}/g, "\n\n").trim();
    slides.push(s);
  }
  return slides;
}

// ---------- drawing helpers ----------
let pres;
const T = (s, text, o) => s.addText(text, Object.assign({ isTextBox: true, margin: 0, fontFace: F, color: DK, valign: "top" }, o));
const box = (s, x, y, w, h, color, line) => s.addShape(pres.ShapeType.rect, { x, y, w, h, fill: { color }, line: line || { type: "none" } });
const OWN_DPI = 220; // figures.py draws at this resolution, at the size they get on the slide
const ownFig = (file) => path.join(__dirname, "fig", path.basename(file));
const figExists = (file) => fs.existsSync(ownFig(file)) || fs.existsSync(path.join(ROOT, file));
function image(s, file, x, y, maxW, maxH, align) {
  const own = fs.existsSync(ownFig(file));
  const full = own ? ownFig(file) : path.join(ROOT, file);
  if (!fs.existsSync(full)) return missing(s, file, x, y, maxW, maxH);
  const b = fs.readFileSync(full);
  const iw = b.readUInt32BE(16), ih = b.readUInt32BE(20);
  const r = Math.min(maxW / iw, maxH / ih, own ? 1 / OWN_DPI : Infinity);
  const w = iw * r, h = ih * r;
  const xx = align === "center" ? x + (maxW - w) / 2 : x;
  s.addImage({ path: full, x: xx, y, w, h, altText: path.basename(file) });
  return { w, h };
}
function missing(s, file, x, y, w, h) {
  box(s, x, y, w, h, BG, { color: OR, width: 1, dashType: "dash" });
  T(s, [{ text: "Figura in arrivo\n", options: { bold: true, color: OR } }, { text: path.basename(file) }], { x, y, w, h, fontSize: 12, align: "center", valign: "middle", color: MUT });
  return { w, h };
}
// width-proportional columns and a rough height, to place what comes under a table
function layoutTable(rows, w, font) {
  const n = rows[0].length;
  const len = (c) => plain(c).length;
  const word = (c) => Math.max(0, ...plain(c).split(/\s+/).map((x) => x.length));
  const want = [...Array(n).keys()].map((ci) => Math.max(Math.min(Math.max(...rows.map((r) => len(r[ci] || ""))), 46), ...rows.map((r, ri) => word(r[ci] || "") * (ri === 0 ? 1.6 : 1.15))) + 5);
  const tot = want.reduce((a, b) => a + b, 0);
  const colW = want.map((x) => (w * x) / tot);
  const charW = (font / 72) * 0.5;
  const lineH = (font / 72) * 1.2;
  const h = rows.reduce((acc, r) => acc + 0.08 + lineH * Math.max(...r.map((c, ci) => Math.max(1, Math.ceil((len(c) * charW) / (colW[ci] - 0.16))))), 0);
  return { colW, h };
}
// booktabs table: thick rules above and below, thin under the header, no fills
function btable(s, rows, o) {
  const header = rows[0];
  const hasHead = header.some((c) => c !== "");
  const body = rows.slice(1);
  const font = o.font || 12;
  const { colW, h } = layoutTable(rows, o.w, font);
  const no = { type: "none" }, thick = { type: "solid", pt: 1.5, color: DK }, thin = { type: "solid", pt: 0.5, color: DK }, faint = { type: "solid", pt: 0.5, color: "D5DCDD" };
  const out = [];
  if (hasHead) out.push(header.map((c, ci) => ({ text: runs(c, { bold: true }), options: { bold: true, align: o.right && o.right.includes(ci) ? "right" : "left", border: [thick, no, thin, no] } })));
  body.forEach((r, ri) => {
    const last = ri === body.length - 1, first = ri === 0 && !hasHead;
    const hi = o.highlight && o.highlight.includes(ri);
    out.push(r.map((c, ci) => ({
      text: runs(c, { bold: (o.boldFirst && ci === 0) || hi, color: hi ? OR : DK }),
      options: { fill: hi ? { color: "FCEBD9" } : undefined, align: o.right && o.right.includes(ci) ? "right" : "left", border: [first ? thick : no, no, last ? thick : faint, no] },
    })));
  });
  s.addTable(out, { x: o.x, y: o.y, w: o.w, colW: o.colW || colW, fontFace: F, fontSize: font, color: DK, margin: [0.04, 0.08, 0.04, 0.08], valign: "middle", autoPage: false });
  return o.y + h;
}
// font that lets a table fit the height available
function fitFont(rows, w, maxH, start) {
  for (let f = start || 13; f > 9; f -= 0.5) if (layoutTable(rows, w, f).h <= maxH) return f;
  return 9;
}
// numeric columns are right-aligned: most body cells start with a digit
const numericCols = (rows) => rows[0].map((_, ci) => ci).filter((ci) => ci > 0 && rows.slice(1).filter((r) => /^[\d.,?\s/()%-]+(\s|$)/.test(plain(r[ci] || "")) && plain(r[ci] || "") !== "").length >= Math.ceil((rows.length - 1) * 0.7));
function table(s, rows, x, y, w, maxH, o = {}) {
  const font = o.font || fitFont(rows, w, maxH, o.start);
  return btable(s, rows, { x, y, w, font, right: numericCols(rows), ...o, font });
}
function afterLines(s, lines, y) {
  lines.forEach((t, i) => T(s, runs(cap(t)), { x: X0, y: y + 0.15 + i * 0.4, w: CW, h: 0.4, fontSize: 12.5 }));
}

// ---------- generic layout, from what the slide holds ----------
function generic(s, d) {
  const avail = FOOTY - TOP - 0.08 - (d.after.length ? 0.4 : 0);
  if (d.pngs.length >= 2) {
    const w = (CW - 0.2) / 2;
    d.pngs.slice(0, 2).forEach((p, i) => image(s, p, X0 + i * (w + 0.2), TOP, w, avail, "center"));
  } else if (d.pngs.length === 1 && d.tables.length && !figExists(d.pngs[0])) {
    const y = table(s, d.tables[0], X0, TOP, CW, avail * 0.62);
    missing(s, d.pngs[0], X0, y + 0.15, CW, Math.max(0.5, FOOTY - y - 0.3));
  } else if (d.pngs.length === 1 && d.tables.length) {
    const iw = 5.9;
    image(s, d.pngs[0], X0, TOP, iw, avail);
    T(s, "I valori più frequenti", { x: X0 + iw + 0.35, y: TOP + 0.05, w: CW - iw - 0.35, h: 0.3, fontSize: 12, bold: true });
    table(s, d.tables[0], X0 + iw + 0.35, TOP + 0.45, CW - iw - 0.35, avail - 0.5, { start: 13 });
  } else if (d.pngs.length === 1) {
    image(s, d.pngs[0], X0, TOP, CW, avail, "center");
  } else if (d.tables.length) {
    const y = table(s, d.tables[0], X0, TOP + 0.05, CW, avail, { start: d.tables[0].length <= 5 ? 16 : 14.5 });
    afterLines(s, d.after, y);
  }
}

// ---------- slides with a drawn figure (numbers as written in slides/<name>.md) ----------
const B = {};

// Plain on purpose (Daniel, 12 Dec): tables and figures only, no tiles, coloured boxes or big numbers.

// gioia.md slide 2: before/after table, then the two numbers of the Country query as a sentence
B["gioia-2"] = (s, d) => {
  const y = table(s, d.tables[0], X0, TOP + 0.05, 7.2, 2.2, { start: 15 });
  T(s, "Query \"Country\" (Martello tower): 14.415 posting letti prima della correzione, 74.422 dopo.\nPrimo risultato: paesi per debito estero, overlap 15 su 16.", { x: X0, y: y + 0.25, w: CW, h: 0.6, fontSize: 14 });
};

// gioia.md slide 3: the fields of a document (left), numbers of the full index (right)
B["gioia-3"] = (s, d) => {
  const w = 4.1, x2 = X0 + w + 0.4;
  table(s, [["Campo", "Contenuto"], ["value", "un termine per valore distinto, solo le occorrenze"], ["chiave", "5a708eef...#0 (tabella # colonna)"], ["tabella, intestazione, pagina", "salvati, per mostrare il risultato"]], X0, TOP + 0.05, w, FOOTY - TOP - 0.2, { font: 13, colW: [1.4, 2.7] });
  table(s, d.tables[0], x2, TOP + 0.05, CW - w - 0.4, FOOTY - TOP - 0.2, { font: 13, colW: [3.1, 1.5] });
};

// gioia.md slide 4: the example of the course slides (id-04, slide 23): Q = {Roma, La Spezia, Milano,
// Vienna}, counts X1 3, X73 3, X11 2, X45 2; the slide's top-2 lists the four sets
B["gioia-4"] = (s, d) => {
  T(s, "Esempio delle slide del corso: query { Roma, La Spezia, Milano, Vienna }, k = 2", { x: X0, y: TOP, w: CW, h: 0.3, fontSize: 14 });
  const y = table(s, [["Insieme", "Valori in comune", "Top-2 nelle slide", "Top-2 nostra"], ["X1", "3", "sì", "sì"], ["X73", "3", "sì", "sì"], ["X11", "2", "sì", "no"], ["X45", "2", "sì", "no"]], X0, TOP + 0.45, 7.2, 2, { font: 15, colW: [1.5, 1.9, 1.9, 1.9], right: [] });
  T(s, "Nel test E2 il pareggio cade a cavallo del k-esimo posto 3.701 volte.", { x: X0, y: y + 0.25, w: CW, h: 0.3, fontSize: 14 });
};

// gioia.md slide 6: the demo page (screenshot of `jts serve index/full`, warm, the Country query of the
// script) and the four queries of the table, in case the projector fails
B["gioia-6"] = (s, d) => {
  const shot = path.join(__dirname, "fig", "demo-country.png");
  const iw = 5.0, ih = (iw * 987) / 1600;
  if (fs.existsSync(shot)) {
    s.addImage({ path: shot, x: X0, y: TOP, w: iw, h: ih, altText: "pagina della demo" });
    s.addShape(pres.ShapeType.rect, { x: X0, y: TOP, w: iw, h: ih, fill: { type: "none" }, line: { color: SOFT, width: 0.75 } });
  } else missing(s, "demo-country.png", X0, TOP, iw, ih);
  const rows = d.tables[0].map((r, i) => (i ? [r[0], r[2], r[4]] : ["Query", "Posting letti", "ms"]));
  table(s, rows, X0 + iw + 0.3, TOP, CW - iw - 0.3, ih, { font: 12, colW: [1.75, 1.15, 0.9], right: [1, 2] });
};

// gioia.md slide 7: two columns of points
B["gioia-7"] = (s, d) => {
  const rows = d.tables[0];
  const w = (CW - 0.5) / 2;
  [0, 1].forEach((ci) => {
    const x = X0 + ci * (w + 0.5);
    T(s, plain(rows[0][ci]), { x, y: TOP, w, h: 0.34, fontSize: 15, bold: true, valign: "middle" });
    const items = rows.slice(1).map((r) => r[ci]).filter((t) => t);
    T(s, items.map((t, i) => ({ text: plain(cap(t)), options: { bullet: { indent: 12 }, breakLine: i < items.length - 1, paraSpaceAfter: 8 } })), { x, y: TOP + 0.42, w, h: FOOTY - TOP - 0.5, fontSize: 14 });
  });
};

// fabio.md slide 1: the counts (left), the per-table statistics as mean / median / max (right)
B["fabio-1"] = (s, d) => {
  const rows = d.tables[0].slice(1);
  const counts = rows.filter((r) => !/\(/.test(r[1])).map((r) => [plain(r[0]).replace(/ \(.*$/, ""), plain(r[1])]);
  // "17,16 (9, 6.101)" -> mean, median, max
  const per = rows.filter((r) => /\(/.test(r[1])).map((r) => {
    const m = plain(r[1]).match(/^([\d.,]+) \(([\d.,]+)(?:, ([\d.,]+))?\)$/);
    return [plain(r[0]).replace(/:.*$/, ""), m[1], m[2], m[3] || "-"];
  });
  table(s, [["Archivio intero", ""], ...counts], X0, TOP + 0.05, 3.4, 3, { font: 14, colW: [2.1, 1.3] });
  table(s, [["", "media", "mediana", "massimo"], ...per], X0 + 3.8, TOP + 0.05, CW - 3.8, 3, { font: 14, colW: [2.45, 0.85, 1.0, 1.0], right: [1, 2, 3] });
};

// fabio.md slides 7-8 (E6, E7): grouped bars drawn from the table of the slide itself, so that the
// chart and the numbers cannot differ; the table goes under it. Until the numbers are in
// ("?" cells) the generic layout keeps the dashed box.
const precision = (c) => {
  const m = plain(c || "").trim().match(/^(\d+(?:[.,]\d+)?)\s*(%?)(?:\s*\(.*\))?$/);
  return m ? Number(m[1].replace(",", ".")) / (m[2] ? 100 : 1) : null;
};
function barsOverTable(s, d, rows, series, groups) {
  const complete = series.every((x) => x.values.some((v) => v !== null)) && !rows.some((r) => r.some((c) => plain(c).trim() === "?"));
  if (!complete) return generic(s, d);
  const bad = series.flatMap((x) => x.values).filter((v) => v !== null && (v < 0 || v > 1));
  if (bad.length) throw new Error(`${d.key}: precision outside 0-1 (or 0-100%): ${bad.join(", ")}`);
  const avail = FOOTY - TOP - 0.1;
  const font = fitFont(rows, CW, avail * 0.45, 13);
  const th = layoutTable(rows, CW, font).h;
  const ch = avail - th - 0.12;
  s.addChart(pres.ChartType.bar, series.map((x) => ({ name: x.name, labels: groups, values: x.values })), {
    x: X0, y: TOP - 0.04, w: CW, h: ch, barDir: "col", barGrouping: "clustered", barGapWidthPct: 60,
    chartColors: [DK, OR, SOFT], showLegend: true, legendPos: "t", legendFontFace: F, legendFontSize: 11, legendColor: DK,
    showValue: true, dataLabelFormatCode: "0.00", dataLabelFontFace: F, dataLabelFontSize: 10, dataLabelColor: DK, dataLabelPosition: "outEnd",
    valAxisMinVal: 0, valAxisMaxVal: 1, valAxisMajorUnit: 0.25, valAxisLabelFormatCode: "0.00", valAxisLabelFontFace: F, valAxisLabelFontSize: 10, valAxisLabelColor: MUT,
    valGridLine: { color: "E2E6E7", size: 0.5 }, catAxisLabelFontFace: F, catAxisLabelFontSize: 12, catAxisLabelColor: DK,
  });
  table(s, rows, X0, TOP + ch + 0.08, CW, th + 0.1, { font });
}
// rows P@1, P@5, P@10 (then kappa, in the table only), columns = strata
B["fabio-7"] = (s, d) => {
  const rows = d.tables[0], groups = rows[0].slice(1).map(plain);
  const series = rows.slice(1).filter((r) => /^P@\d+/.test(plain(r[0]))).map((r) => ({ name: plain(r[0]), values: r.slice(1, 1 + groups.length).map(precision) }));
  barsOverTable(s, d, rows, series, groups);
};
// rows = variants, columns = strata, last column = p-value (in the table only)
B["fabio-8"] = (s, d) => {
  const rows = d.tables[0], n = rows[0].length - 2, groups = rows[0].slice(1, 1 + n).map(plain);
  const series = rows.slice(1).map((r) => ({ name: plain(r[0]).split(":")[0], values: r.slice(1, 1 + n).map(precision) }));
  barsOverTable(s, d, rows, series, groups);
};

// ---------- cover ----------
function cover(s) {
  T(s, "Ingegneria dei Dati · Homework 5", { x: 0.6, y: 0.75, w: 4.6, h: 0.3, fontSize: 13, color: SOFT });
  T(s, "Joinable table search", { x: 0.6, y: 1.15, w: 4.8, h: 0.7, fontSize: 32, bold: true, color: WH });
  T(s, "MergeList su Lucene: in 550.271 tabelle di Wikipedia, quelle con cui fare il join con la nostra", { x: 0.6, y: 1.9, w: 4.5, h: 0.95, fontSize: 15, color: SOFT });
  box(s, 0.6, 3.0, 4.5, 0.04, OR);
  T(s, "Presentato da", { x: 0.6, y: 3.15, w: 4.6, h: 0.25, fontSize: 12, color: OR });
  TEAM.split(", ").forEach((name, i) => {
    const y = 3.43 + i * 0.27;
    T(s, name, { x: 0.6, y, w: 2.3, h: 0.25, fontSize: 12, valign: "middle", color: WH });
    T(s, EMAILS[i] || "EMAIL DA INSERIRE", { x: 2.9, y, w: 2.5, h: 0.25, fontSize: 10.5, valign: "middle", color: EMAILS[i] ? SOFT : OR, bold: !EMAILS[i] });
  });
  T(s, [{ text: "Codice  ", options: { color: OR } }, { text: REPO, options: { hyperlink: { url: "https://" + REPO }, color: SOFT } }], { x: 0.6, y: 4.42, w: 4.8, h: 0.26, fontSize: 11.5 });
  T(s, [{ text: "Demo  ", options: { color: OR } }, { text: DEMO, options: { hyperlink: { url: "https://" + DEMO }, color: SOFT } }], { x: 0.6, y: 4.72, w: 4.8, h: 0.26, fontSize: 11.5 });
  // the idea of the talk, drawn on the dark background: the Country query of the demo and its first
  // result, real values in the order of the two tables (an extract), shared ones joined by a line
  const left = ["Australia", "Barbuda", "Canada", "Ireland", "Italy", "Jamaica", "Malta"];
  const right = ["France", "Italy", "Canada", "Australia", "Ireland", "Malta", "Jamaica"];
  const cw = 1.3, ch = 0.32, step = 0.4, lx = 5.75, rx = 8.1, cy = 1.45;
  const cell = (x, y, v, on) => {
    box(s, x, y, cw, ch, on ? "34504F" : DK, { color: on ? "34504F" : "4A6065", width: 0.75 });
    T(s, v, { x: x + 0.1, y, w: cw - 0.2, h: ch, fontSize: 12, valign: "middle", color: on ? WH : "8FA1A5" });
  };
  [[lx, "La nostra colonna", "Country"], [rx, "Trovata da MergeList", "Country/Region"]].forEach(([x, a, b]) => {
    T(s, a, { x, y: 0.78, w: 1.6, h: 0.22, fontSize: 10.5, color: SOFT });
    T(s, b, { x, y: 1.02, w: 1.6, h: 0.3, fontSize: 14, bold: true, color: WH });
  });
  left.forEach((v, i) => {
    const k = right.indexOf(v);
    if (k < 0) return;
    const y1 = cy + i * step + ch / 2, y2 = cy + k * step + ch / 2;
    s.addShape(pres.ShapeType.line, { x: lx + cw, y: Math.min(y1, y2), w: rx - lx - cw, h: Math.abs(y2 - y1), flipV: y2 < y1, line: { color: OR, width: 1.5 } });
  });
  left.forEach((v, i) => cell(lx, cy + i * step, v, right.includes(v)));
  right.forEach((v, i) => cell(rx, cy + i * step, v, left.includes(v)));
  T(s, [{ text: "15 valori in comune su 16", options: { bold: true, color: OR, fontSize: 16 } }], { x: lx, y: 4.36, w: 3.65, h: 0.32, valign: "middle" });
  T(s, "Martello tower e paesi per debito estero, estratto", { x: lx, y: 4.72, w: 3.65, h: 0.26, fontSize: 10.5, color: SOFT });
}

// ---------- main ----------
async function main() {
  pres = new P();
  pres.layout = "LAYOUT_16x9";
  pres.title = "Joinable table search - Homework 5";
  pres.author = "Buratti, Di Marco, Sadun";
  pres.theme = { headFontFace: F, bodyFontFace: F };
  const files = {};
  const slides = ORDER.flatMap(([file, spk, a, b, sec]) => {
    files[file] = files[file] || parseFile(file, spk);
    return files[file].filter((d) => d.num >= a && d.num <= b).map((d) => ({ ...d, sec }));
  });
  const TOTAL = slides.length + 1;

  pres.defineSlideMaster({ title: "COPERTINA", background: { color: DK }, objects: [] });
  pres.defineSlideMaster({
    title: "CONTENUTO",
    background: { color: BG },
    objects: [
      { rect: { x: 0, y: 0, w: W, h: 0.72, fill: { color: DK }, line: { type: "none" } } },
      { placeholder: { options: { name: "title", type: "title", x: X0, y: 0.1, w: CW, h: 0.52, fontFace: F, fontSize: 22, color: WH, valign: "middle", align: "left", margin: 0 }, text: "" } },
    ],
    slideNumber: { x: 9.1, y: 5.28, w: 0.45, h: 0.2, fontFace: F, fontSize: 9, color: MUT, align: "right" },
  });

  pres.addSection({ title: "Copertina" });
  const c = pres.addSlide({ masterName: "COPERTINA", sectionTitle: "Copertina" });
  cover(c);

  let n = 1, curSec = null;
  for (const d of slides) {
    n += 1;
    if (d.sec !== curSec) { pres.addSection({ title: d.sec }); curSec = d.sec; }
    const s = pres.addSlide({ masterName: "CONTENUTO", sectionTitle: d.sec });
    s.addText(d.title, { placeholder: "title", align: "left" });
    if (d.todo) {
      box(s, 7.85, 0.2, 1.7, 0.32, OR);
      T(s, "DA COMPLETARE", { x: 7.85, y: 0.2, w: 1.7, h: 0.32, fontSize: 11, bold: true, color: WH, align: "center", valign: "middle" });
    }
    if (d.lead) T(s, runs(cap(d.lead)), { x: X0, y: 0.82, w: CW, h: 0.46, fontSize: 13.5, color: DK, valign: "middle" });
    (B[d.key] || generic)(s, d);
    if (d.foot) T(s, runs(cap(d.foot)), { x: X0, y: FOOTY, w: CW, h: 0.5, fontSize: 8.5, color: MUT, valign: "bottom" });
    if (NOTES) {
      const head = `${SPK[d.speaker]}${d.speechHead ? " " + d.speechHead : ""}`;
      s.addNotes(`${head}\n\n${plain(d.speech)}${d.source ? "\n\nFonte: " + plain(d.source) : ""}`);
    }
  }
  await pres.writeFile({ fileName: OUT });
  console.log("written", path.relative(ROOT, OUT), TOTAL, "slides");
}

main();
