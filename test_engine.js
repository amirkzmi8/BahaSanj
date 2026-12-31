const E = require("./web/engine.js");
const assert = require("assert");
const market = { annual: 83.4, monthly: 6.3, point: 94.9 };
const NOW = Date.UTC(2026, 11, 31);
const base = {
  units: 4, floors: 5, totalArea: 400, province: "تهران", quality: "standard",
  structure: "concrete", type: "residential", duration: 18,
  useLiveInflation: true, annualInflation: 0, escalateBase: true,
  extras: {}, sideCosts: {}, now: NOW
};
let ok = 0;
function t(name, fn) { try { fn(); ok++; console.log("PASS", name); } catch (e) { console.log("FAIL", name, "\n ", e.message); process.exitCode = 1; } }
const close = (a, b, tol) => assert(Math.abs(a - b) <= tol, `${a} != ${b} ±${tol}`);

t("table points exact", () => {
  close(E.basePerM2(2), 36.47, 1e-9);
  close(E.basePerM2(5), 43.69, 1e-9);
  close(E.basePerM2(10), 52.68, 1e-9);
  close(E.basePerM2(16), 66.65, 1e-9);
});
t("basePerM2 monotonic in floors", () => {
  for (let f = 1; f < 30; f++) assert(E.basePerM2(f) <= E.basePerM2(f + 1) + 1e-9, "floor " + f);
});
t("interpolation midpoint", () => {
  close(E.basePerM2(3.5), (36.47 + 43.69) / 2, 1e-9);
});
t("scale: single 100m² unit = 1", () => close(E.scaleFactor(1, 100), 1, 1e-9));
t("scale: more units -> cheaper per m²", () => {
  assert(E.scaleFactor(8, 800) < E.scaleFactor(4, 400));
  assert(E.scaleFactor(4, 400) < E.scaleFactor(1, 100));
});
t("scale: floor at 0.84", () => assert(E.scaleFactor(500, 60000) >= 0.84 - 1e-9));
t("scale: small unit costs more", () => assert(E.scaleFactor(1, 50) > 1));

const r = E.estimate(base, market);
t("per-m² in Tehran market band (60-80M)", () => {
  const pm = r.perM2 / 1e6;
  assert(pm > 55 && pm < 85, "perM2=" + pm.toFixed(1));
});
t("inflation increases total", () => assert(r.withInflation > r.noInflation));
t("schedule sums equal totals", () => {
  close(r.schedule.reduce((a, b) => a + b.base, 0), r.total, 1);
  close(r.schedule.reduce((a, b) => a + b.inflated, 0), r.withInflation, 1);
});
t("stages sum to direct cost", () => close(r.stages.reduce((a, s) => a + s.amount, 0), r.direct, 1));
t("stage mix sums to direct cost", () => {
  close(r.mixTotals.material + r.mixTotals.labor + r.mixTotals.equipment, r.direct, 1);
});
t("extras raise cost", () => {
  const r2 = E.estimate(Object.assign({}, base, { extras: { elevator: true, parking: true } }), market);
  assert(r2.total > r.total);
  close(r2.perM2 / r.perM2, 1.08, 1e-6);
});
t("side cost toggles change total", () => {
  const r2 = E.estimate(Object.assign({}, base, { sideCosts: { permit: false, engineering: false, insurance: false, contractor: false } }), market);
  close(r2.total, r2.direct, 1);
  assert(r2.total < r.total);
});
t("zero inflation => no premium", () => {
  const r2 = E.estimate(Object.assign({}, base, { useLiveInflation: false, annualInflation: 0 }), market);
  close(r2.withInflation, r2.noInflation, 1);
  close(r2.inflationPremium, 0, 1);
});
t("manual inflation overrides live", () => {
  const r2 = E.estimate(Object.assign({}, base, { useLiveInflation: false, annualInflation: 30 }), market);
  assert(r2.effectiveAnnualInflation === 30);
  assert(r2.withInflation < r.withInflation);
});
t("longer duration => more inflation premium", () => {
  const r2 = E.estimate(Object.assign({}, base, { duration: 30 }), market);
  assert(r2.inflationPremium > r.inflationPremium);
});
t("no base escalation option", () => {
  const r2 = E.estimate(Object.assign({}, base, { escalateBase: false }), market);
  close(r2.factors.baseToday, 43.69, 1e-9);
  assert(r2.total < r.total);
});
t("quality ordering", () => {
  const e = E.estimate(Object.assign({}, base, { quality: "economy" }), market);
  const l = E.estimate(Object.assign({}, base, { quality: "luxury" }), market);
  assert(e.total < r.total && r.total < l.total);
});
t("province ordering", () => {
  const s = E.estimate(Object.assign({}, base, { province: "سیستان و بلوچستان" }), market);
  assert(s.total < r.total);
});
t("garbage input does not crash", () => {
  const g = E.estimate({ units: -3, floors: 0, totalArea: "abc", duration: 0, province: "؟", annualInflation: "x" }, market);
  assert(isFinite(g.total) && g.total > 0 && g.withInflation >= g.noInflation);
});
t("weird: 1 unit huge area, 40 floors", () => {
  const g = E.estimate(Object.assign({}, base, { units: 1, floors: 40, totalArea: 20000 }), market);
  assert(isFinite(g.total) && g.perM2 > 0);
});
t("more units, same total area => cheaper per m² (scale)", () => {
  const a = E.estimate(Object.assign({}, base, { units: 2, totalArea: 800 }), market);
  const b = E.estimate(Object.assign({}, base, { units: 8, totalArea: 800 }), market);
  assert(b.perM2 < a.perM2);
});
t("monthWeights sum 1 for any duration", () => {
  [1, 3, 12, 24, 60].forEach(d => {
    const w = E.monthWeights(d);
    assert.strictEqual(w.length, d);
    close(w.reduce((a, b) => a + b, 0), 1, 1e-9);
    assert(w.every(x => x >= 0));
  });
});

// ---- مراحل ریز و برآورد مرحله‌ای
t("stages: at least 10 fine stages, shares sum to 1, mix sums to 1", () => {
  assert(E.STAGES.length >= 10);
  close(E.STAGES.reduce((a, s) => a + s.share, 0), 1, 1e-9);
  E.STAGES.forEach(s => {
    assert(s.share > 0.01 && s.share < 0.3, s.key + " share " + s.share);
    close(s.mix[0] + s.mix[1] + s.mix[2], 1, 1e-9);
    assert(s.end > s.start && s.end <= 1 && s.start >= 0);
  });
  assert.strictEqual(new Set(E.STAGES.map(s => s.label)).size, E.STAGES.length);
});
t("groups sum to 1 and cover every stage", () => {
  close(r.groups.reduce((a, g) => a + g.share, 0), 1, 1e-9);
  close(r.groups.reduce((a, g) => a + g.amount, 0), r.direct, 1);
});
t("stage cumulative ends at direct cost", () => {
  const last = r.stages[r.stages.length - 1];
  close(last.cumShare, 1, 1e-9);
  close(last.cumAmount, r.direct, 1);
  close(last.cumTotal, r.total, 1);
});
t("partial: full project == whole estimate", () => {
  assert(r.partial.isFull);
  close(r.partial.noInflation, r.noInflation, 1);
  close(r.partial.withInflation, r.withInflation, 1);
  close(r.partial.durationMonths, r.inputs.duration, 0);
});
t("partial: monotonic in stage index and below full", () => {
  let prev = 0;
  for (let i = 0; i < E.STAGES.length; i++) {
    const p = E.estimate(Object.assign({}, base, { untilStage: i }), market).partial;
    assert(p.noInflation >= prev - 1, "not monotonic at " + i);
    assert(p.withInflation >= p.noInflation - 1);
    assert(p.noInflation <= r.noInflation + 1);
    assert(p.durationMonths >= 1 && p.durationMonths <= r.inputs.duration);
    close(p.noInflation, p.direct * (1 + r.factors.sidePct), 1);
    prev = p.noInflation;
  }
});
t("partial: up to shell (دیوارچینی و بام) is ~46% of cost", () => {
  const i = E.STAGES.findIndex(s => s.key === "masonry");
  const p = E.estimate(Object.assign({}, base, { untilStage: i }), market).partial;
  assert(p.share > 0.4 && p.share < 0.55, "share=" + p.share);
  assert(p.remainingToFull > 0);
  close(p.remainingToFull, r.noInflation - p.noInflation, 1);
  assert(p.durationMonths < r.inputs.duration);
});
t("partial: zero inflation => inflated equals today's money", () => {
  const p = E.estimate(Object.assign({}, base, { untilStage: 2, useLiveInflation: false, annualInflation: 0 }), market).partial;
  close(p.withInflation, p.noInflation, 1e-6);
});
t("partial: out-of-range index is clamped", () => {
  const hi = E.estimate(Object.assign({}, base, { untilStage: 999 }), market).partial;
  const lo = E.estimate(Object.assign({}, base, { untilStage: -5 }), market).partial;
  assert(hi.isFull);
  assert.strictEqual(lo.untilIdx, 0);
  assert(lo.noInflation > 0 && lo.noInflation < r.noInflation);
});
console.log(`\n${ok} tests passed`);
console.log("sample:", {
  perM2M: +(r.perM2 / 1e6).toFixed(1), totalB: +(r.total / 1e9).toFixed(2),
  inflatedB: +(r.withInflation / 1e9).toFixed(2), premiumPct: +r.inflationPct.toFixed(1),
  scale: +r.factors.scale.toFixed(3), escBase: +r.factors.escBase.toFixed(3)
});
