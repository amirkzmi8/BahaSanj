/* بهاسنج — موتور برآورد هزینه ساخت (خالص، بدون وابستگی) */
(function (root) {
  "use strict";

  // جدول رسمی میانگین کشوری هزینه ساخت ۱۴۰۵ (نظام مهندسی) — میلیون تومان بر مترمربع، متعارف، بدون هزینه‌های جانبی
  var FLOOR_TABLE = [
    [2, 36.47], [5, 43.69], [7, 48.33], [10, 52.68], [12, 56.79], [15, 63.24], [16, 66.65]
  ];
  // تاریخ مبنای جدول: مهر ۱۴۰۵
  var BASE_DATE = Date.UTC(2026, 9, 1);

  var QUALITY = {
    economy: { label: "اقتصادی", f: 0.85 },
    standard: { label: "متعارف", f: 1.0 },
    luxury: { label: "لوکس", f: 1.45 }
  };
  var STRUCTURE = {
    concrete: { label: "بتن‌آرمه (قاب خمشی)", f: 1.0 },
    steel: { label: "اسکلت فلزی", f: 0.97 },
    masonry: { label: "بنایی / باربر", f: 0.90 }
  };
  var TYPE = {
    residential: { label: "مسکونی", f: 1.0 },
    mixed: { label: "مسکونی–تجاری", f: 1.06 },
    commercial: { label: "تجاری", f: 1.09 },
    office: { label: "اداری", f: 1.05 },
    villa: { label: "ویلایی", f: 0.98 }
  };
  // ضریب منطقه‌ای نسبت به میانگین کشوری
  var PROVINCES = {
    "تهران": 1.45, "البرز": 1.25, "اصفهان": 1.12, "قم": 1.10, "گیلان": 1.10, "مازندران": 1.08,
    "فارس": 1.05, "آذربایجان شرقی": 1.05, "هرمزگان": 1.05, "خوزستان": 1.00, "یزد": 1.00,
    "قزوین": 1.00, "سمنان": 1.00, "بوشهر": 1.00, "خراسان رضوی": 1.02, "مرکزی": 0.97,
    "کرمان": 0.95, "آذربایجان غربی": 0.95, "همدان": 0.92, "کرمانشاه": 0.92, "زنجان": 0.92,
    "گلستان": 0.92, "اردبیل": 0.90, "لرستان": 0.90, "چهارمحال و بختیاری": 0.90,
    "کهگیلویه و بویراحمد": 0.88, "خراسان شمالی": 0.90, "خراسان جنوبی": 0.90,
    "سیستان و بلوچستان": 0.85, "کردستان": 0.87, "ایلام": 0.86
  };

  var EXTRAS = [
    { key: "elevator", label: "آسانسور", pct: 0.035 },
    { key: "parking", label: "پارکینگ / پیلوت", pct: 0.045 },
    { key: "roofgarden", label: "روف‌گاردن و فضای سبز بام", pct: 0.025 },
    { key: "pool", label: "استخر و سونای مشترک", pct: 0.03 },
    { key: "smart", label: "هوشمندسازی", pct: 0.025 },
    { key: "facade", label: "نمای خاص (سنگ/کامپوزیت)", pct: 0.055 }
  ];
  var SIDE_COSTS = [
    { key: "permit", label: "پروانه ساخت و عوارض شهرداری", pct: 0.025 },
    { key: "engineering", label: "طراحی، محاسبات و نظارت", pct: 0.03 },
    { key: "insurance", label: "بیمه و HSE کارگاه", pct: 0.01 },
    { key: "contractor", label: "سود و سربار پیمانکار", pct: 0.08 }
  ];

  // مراحل ریز ساخت — سهم از هزینه فیزیکی، بازه زمانی (کسری از مدت کل) و ترکیب [مصالح، دستمزد، ماشین‌آلات]
  var STAGES = [
    { key: "setup", group: "زیرسازی", label: "تجهیز کارگاه و آماده‌سازی", share: 0.030, start: 0.00, end: 0.06, mix: [0.35, 0.45, 0.20] },
    { key: "excavation", group: "زیرسازی", label: "گودبرداری، خاک‌ریزی و پایدارسازی", share: 0.045, start: 0.02, end: 0.13, mix: [0.12, 0.30, 0.58] },
    { key: "foundation", group: "زیرسازی", label: "فونداسیون: آرماتوربندی و بتن‌ریزی", share: 0.075, start: 0.07, end: 0.20, mix: [0.62, 0.26, 0.12] },
    { key: "structure", group: "اسکلت", label: "اسکلت: ستون، تیر و سقف", share: 0.220, start: 0.15, end: 0.40, mix: [0.68, 0.22, 0.10] },
    { key: "masonry", group: "سفت‌کاری", label: "دیوارچینی، عایق‌کاری و بام", share: 0.090, start: 0.33, end: 0.58, mix: [0.68, 0.29, 0.03] },
    { key: "mep_mech", group: "تأسیسات", label: "تأسیسات مکانیکی: لوله‌کشی، کانال، رادیاتور", share: 0.090, start: 0.30, end: 0.72, mix: [0.72, 0.26, 0.02] },
    { key: "mep_elec", group: "تأسیسات", label: "تأسیسات برقی، روشنایی و تابلوها", share: 0.070, start: 0.34, end: 0.80, mix: [0.75, 0.23, 0.02] },
    { key: "plaster", group: "نازک‌کاری", label: "اندود، گچ‌کاری و سفیدکاری", share: 0.080, start: 0.45, end: 0.80, mix: [0.58, 0.40, 0.02] },
    { key: "tiling", group: "نازک‌کاری", label: "کاشی، سرامیک و سنگ‌کاری", share: 0.085, start: 0.55, end: 0.90, mix: [0.72, 0.26, 0.02] },
    { key: "doors_facade", group: "نازک‌کاری", label: "در و پنجره، نما و شیشه", share: 0.120, start: 0.50, end: 0.92, mix: [0.76, 0.22, 0.02] },
    { key: "painting", group: "نازک‌کاری", label: "نقاشی و رنگ‌آمیزی", share: 0.050, start: 0.80, end: 0.97, mix: [0.60, 0.38, 0.02] },
    { key: "siteworks", group: "پایانی", label: "محوطه‌سازی، نظافت و تحویل", share: 0.045, start: 0.86, end: 1.00, mix: [0.40, 0.45, 0.15] }
  ];
  // نرمال‌سازی سهم‌ها تا جمع دقیقاً ۱ شود
  (function () {
    var s = STAGES.reduce(function (a, x) { return a + x.share; }, 0);
    STAGES.forEach(function (x) { x.share = x.share / s; });
  })();

  function clamp(x, a, b) { return Math.max(a, Math.min(b, x)); }

  /** هزینه ساخت متعارف هر مترمربع بر اساس تعداد طبقات (میلیون تومان، مبنای مهر ۱۴۰۵) */
  function basePerM2(floors) {
    floors = clamp(Number(floors) || 1, 1, 40);
    if (floors <= FLOOR_TABLE[0][0]) {
      return Math.max(30, FLOOR_TABLE[0][1] - (FLOOR_TABLE[0][0] - floors) * 1.3);
    }
    var last = FLOOR_TABLE[FLOOR_TABLE.length - 1];
    if (floors >= last[0]) return last[1] + Math.min(floors - last[0], 10) * 2.6;
    for (var i = 1; i < FLOOR_TABLE.length; i++) {
      var a = FLOOR_TABLE[i - 1], b = FLOOR_TABLE[i];
      if (floors <= b[0]) {
        var t = (floors - a[0]) / (b[0] - a[0]);
        return a[1] + t * (b[1] - a[1]);
      }
    }
    return last[1];
  }

  /** ضریب صرفه‌جویی مقیاس: هرچه واحد و زیربنا بیشتر، هزینه هر متر کمتر (کف 0.84) */
  function scaleFactor(units, totalArea) {
    units = Math.max(1, Number(units) || 1);
    totalArea = Math.max(1, Number(totalArea) || units * 100);
    var avg = totalArea / units;
    var nEff = units * Math.pow(avg / 100, 0.35);
    var f = 0.84 + 0.16 * Math.pow(nEff, -0.45);
    return clamp(f, 0.84, 1.06);
  }

  /** چند ماه از مبنای جدول (مهر ۱۴۰۵) گذشته است */
  function monthsSinceBase(nowMs) {
    return clamp((nowMs - BASE_DATE) / (30.4375 * 86400000), 0, 14);
  }

  /** توزیع هزینه یک مجموعه مرحله روی ماه‌های ساخت → آرایه وزن‌ها (جمع = 1) */
  function weightsFor(stages, durationMonths) {
    var T = Math.max(1, Math.round(durationMonths));
    var w = new Array(T).fill(0);
    var sum = stages.reduce(function (a, s) { return a + s.share; }, 0) || 1;
    stages.forEach(function (st) {
      var share = st.share / sum;
      var a = Math.round(st.start * T), b = Math.max(a + 1, Math.round(st.end * T));
      b = Math.min(T, b);
      var cnt = b - a;
      if (cnt <= 0) { w[T - 1] += share; return; }
      for (var m = a; m < b; m++) w[m] += share / cnt;
    });
    var s = w.reduce(function (x, y) { return x + y; }, 0) || 1;
    return w.map(function (x) { return x / s; });
  }

  /** توزیع هزینه روی ماه‌های ساخت برای همه مراحل */
  function monthWeights(durationMonths) {
    return weightsFor(STAGES, durationMonths);
  }

  /** ارزش آینده‌ی یک جریان پرداخت ماهانه با نرخ ماهانه مرکب rM */
  function inflateSchedule(total, weights, rM) {
    var cum = 0, inflated = 0, rows = [];
    if (!rM) {
      // بدون تورم: جمع دقیقاً برابر مبلغ امروز
      for (var k = 0; k < weights.length; k++) {
        var p0 = total * weights[k];
        cum += p0;
        rows.push({ month: k + 1, base: p0, factor: 1, inflated: p0, cumInflated: cum });
      }
      return { rows: rows, inflated: total };
    }
    for (var m = 0; m < weights.length; m++) {
      var pmt = total * weights[m];
      var factor = Math.pow(1 + rM, m + 0.5);
      cum += pmt;
      inflated += pmt * factor;
      rows.push({ month: m + 1, base: pmt, factor: factor, inflated: pmt * factor, cumInflated: inflated });
    }
    return { rows: rows, inflated: inflated };
  }

  /**
   * محاسبه کامل برآورد
   * @param {object} inp ورودی‌های کاربر
   * @param {object} market {annual, monthly, point} درصدها از داده زنده
   */
  function estimate(inp, market) {
    var units = Math.max(1, Math.round(Number(inp.units) || 1));
    var floors = clamp(Math.round(Number(inp.floors) || 1), 1, 40);
    var totalArea = Math.max(1, Number(inp.totalArea) || units * 100);
    var duration = clamp(Math.round(Number(inp.duration) || 12), 1, 120);
    var annual = inp.useLiveInflation ? Number(market.annual) : Number(inp.annualInflation);
    if (!isFinite(annual) || annual < 0) annual = 0;

    var province = PROVINCES[inp.province] != null ? inp.province : "تهران";
    var q = QUALITY[inp.quality] || QUALITY.standard;
    var s = STRUCTURE[inp.structure] || STRUCTURE.concrete;
    var ty = TYPE[inp.type] || TYPE.residential;

    var baseTable = basePerM2(floors); // میلیون تومان
    var monthsBase = monthsSinceBase(inp.now || Date.now());
    var escMonthly = (market.monthly || 0) / 100;
    var escBase = inp.escalateBase ? Math.pow(1 + escMonthly, monthsBase) : 1;
    var baseToday = baseTable * escBase;

    var sf = scaleFactor(units, totalArea);
    var extrasPct = 0, extrasRows = [];
    EXTRAS.forEach(function (e) {
      if (inp.extras && inp.extras[e.key]) {
        extrasPct += e.pct;
        extrasRows.push({ key: e.key, label: e.label, pct: e.pct, amount: 0 });
      }
    });

    var perM2Core = baseToday * q.f * s.f * PROVINCES[province] * ty.f * sf; // میلیون تومان
    var perM2 = perM2Core * (1 + extrasPct);
    var direct = perM2 * totalArea * 1e6; // تومان

    extrasRows.forEach(function (r) { r.amount = baseToday * q.f * s.f * PROVINCES[province] * ty.f * sf * r.pct * totalArea * 1e6; });

    var sidePct = 0, sideRows = [];
    SIDE_COSTS.forEach(function (c) {
      if (inp.sideCosts && inp.sideCosts[c.key] !== false) {
        sidePct += c.pct;
        sideRows.push({ key: c.key, label: c.label, pct: c.pct, amount: direct * c.pct });
      }
    });
    var total = direct * (1 + sidePct);

    // ---- تخریب و نوسازی (اختیاری)
    var demoOn = !!inp.demolition;
    var demoMethod = inp.demoMethod === "manual" ? "manual" : "machine";
    var DEMO_RATE = { manual: 1600000, machine: 900000 }; // تومان بر مترمربع (تخریب + بارگیری + حمل نخاله)، ۱۴۰۵
    var demoArea = demoOn ? Math.max(1, Number(inp.demoArea) || totalArea) : 0;
    var demoRate = Number(inp.demoRate) > 0 ? Number(inp.demoRate) : DEMO_RATE[demoMethod];
    var demoPermitPct = 0.05;
    var demoBase = demoOn ? demoArea * demoRate : 0;
    var demoCost = demoBase * (1 + demoPermitPct);
    var demoMonths = demoOn ? clamp(Math.ceil(demoArea / 800), 1, 4) : 0;

    // ---- قیمت زمین (اختیاری، به پول امروز)
    var landPrice = Math.max(0, Number(inp.landPrice) || 0);

    // ---- نرخ ماهانه تورم
    var rM = Math.pow(1 + annual / 100, 1 / 12) - 1;

    // ---- breakdown مرحله‌ای (ریز) + تجمعی
    var cumShare = 0;
    var stageRows = STAGES.map(function (st, idx) {
      cumShare += st.share;
      var amount = direct * st.share;
      return {
        idx: idx, key: st.key, group: st.group, label: st.label, share: st.share,
        start: st.start, end: st.end,
        monthStart: Math.max(1, Math.round(st.start * duration) + 1),
        monthEnd: Math.max(1, Math.round(st.end * duration)),
        amount: amount,
        material: amount * st.mix[0],
        labor: amount * st.mix[1],
        equipment: amount * st.mix[2],
        cumShare: cumShare,
        cumAmount: direct * cumShare,
        cumTotal: direct * cumShare * (1 + sidePct)
      };
    });

    // ---- هزینه تجمعی با تورم برای هر مرحله (اگر تا این مرحله پیش بروی)
    stageRows.forEach(function (row) {
      var mEnd = Math.max(1, Math.round(STAGES[row.idx].end * duration));
      row.cumMonths = mEnd;
      row.cumInflated = inflateSchedule(row.cumTotal, weightsFor(STAGES.slice(0, row.idx + 1), mEnd), rM).inflated;
    });

    // ---- تجمیع گروهی
    var groupRows = [];
    stageRows.forEach(function (r) {
      var g = groupRows.filter(function (x) { return x.group === r.group; })[0];
      if (!g) { g = { group: r.group, share: 0, amount: 0, material: 0, labor: 0, equipment: 0 }; groupRows.push(g); }
      g.share += r.share; g.amount += r.amount;
      g.material += r.material; g.labor += r.labor; g.equipment += r.equipment;
    });

    var matTotal = stageRows.reduce(function (a, r) { return a + r.material; }, 0);
    var labTotal = stageRows.reduce(function (a, r) { return a + r.labor; }, 0);
    var eqTotal = stageRows.reduce(function (a, r) { return a + r.equipment; }, 0);

    // ---- جدول ماهانه و تورم (کل پروژه)
    var w = monthWeights(duration);
    if (demoMonths) { var zeros = []; for (var z = 0; z < demoMonths; z++) zeros.push(0); w = zeros.concat(w); }
    var sch = inflateSchedule(total, w, rM);
    var inflated = sch.inflated;
    var premium = inflated - total;
    var demoInflated = demoCost > 0 ? demoCost * Math.pow(1 + rM, demoMonths / 2) : 0;

    // ---- برآورد مرحله‌ای: «تا پایان مرحله‌ی انتخاب‌شده»
    var untilIdx = inp.untilStage == null || inp.untilStage === "" ? STAGES.length - 1
      : clamp(Math.round(Number(inp.untilStage)), 0, STAGES.length - 1);
    if (!isFinite(untilIdx)) untilIdx = STAGES.length - 1;
    var incl = STAGES.slice(0, untilIdx + 1);
    var inclShare = incl.reduce(function (a, x) { return a + x.share; }, 0);
    var partDirect = direct * inclShare;
    var partTotal = partDirect * (1 + sidePct);
    var partDuration = Math.max(1, Math.round(STAGES[untilIdx].end * duration));
    var partInflated = inflateSchedule(partTotal, weightsFor(incl, partDuration), rM).inflated;
    var partial = {
      untilIdx: untilIdx,
      key: STAGES[untilIdx].key,
      label: STAGES[untilIdx].label,
      group: STAGES[untilIdx].group,
      isFull: untilIdx === STAGES.length - 1,
      share: untilIdx === STAGES.length - 1 ? 1 : inclShare,
      direct: partDirect,
      noInflation: partTotal + demoCost,
      withInflation: (untilIdx === STAGES.length - 1 ? inflated : partInflated) + demoInflated,
      premium: ((untilIdx === STAGES.length - 1 ? inflated : partInflated) + demoInflated) - (partTotal + demoCost),
      durationMonths: partDuration,
      perM2: (partTotal + demoCost) / totalArea,
      perUnit: (partTotal + demoCost) / units,
      remainingToFull: Math.max(0, total + demoCost - (partTotal + demoCost)),
      remainingWithInflation: Math.max(0, inflated + demoInflated - ((untilIdx === STAGES.length - 1 ? inflated : partInflated) + demoInflated))
    };

    return {
      inputs: { units: units, floors: floors, totalArea: totalArea, duration: duration,
        province: province, quality: q.label, structure: s.label, type: ty.label,
        annualInflation: annual, useLiveInflation: !!inp.useLiveInflation, untilStage: untilIdx,
        demolition: demoOn, demoArea: demoArea, demoMethod: demoMethod, landPrice: landPrice },
      factors: {
        baseTable: baseTable, monthsSinceBase: monthsBase, escBase: escBase, baseToday: baseToday,
        quality: q.f, structure: s.f, region: PROVINCES[province], type: ty.f, scale: sf,
        extrasPct: extrasPct, sidePct: sidePct
      },
      scaleSavingPct: (1 - sf) * 100,
      perM2Core: perM2Core * 1e6,
      perM2: perM2 * 1e6,
      perM2BaseTable: baseTable * 1e6,
      direct: direct,
      extras: extrasRows,
      side: sideRows,
      total: total,
      perUnit: total / units,
      avgUnitArea: totalArea / units,
      demolition: { on: demoOn, area: demoArea, method: demoMethod, rate: demoRate, permitPct: demoPermitPct,
        cost: demoCost, months: demoMonths, inflated: demoInflated },
      land: { price: landPrice },
      project: {
        noInflation: total + demoCost + landPrice,
        withInflation: inflated + demoInflated + landPrice,
        premium: (inflated + demoInflated) - (total + demoCost),
        totalMonths: duration + demoMonths
      },
      stages: stageRows,
      groups: groupRows,
      mixTotals: { material: matTotal, labor: labTotal, equipment: eqTotal },
      noInflation: total,
      withInflation: inflated,
      inflationPremium: premium,
      inflationPct: total > 0 ? (premium / total) * 100 : 0,
      perM2WithInflation: inflated / totalArea,
      effectiveAnnualInflation: annual,
      monthlyRate: rM * 100,
      schedule: sch.rows,
      partial: partial,
      range: { low: total * 0.88, high: total * 1.15 }
    };
  }

  var Engine = {
    FLOOR_TABLE: FLOOR_TABLE, QUALITY: QUALITY, STRUCTURE: STRUCTURE, TYPE: TYPE,
    PROVINCES: PROVINCES, EXTRAS: EXTRAS, SIDE_COSTS: SIDE_COSTS, STAGES: STAGES,
    DEMO_RATE: { manual: 1600000, machine: 900000 },
    basePerM2: basePerM2, scaleFactor: scaleFactor, monthsSinceBase: monthsSinceBase,
    monthWeights: monthWeights, weightsFor: weightsFor, estimate: estimate
  };
  if (typeof module !== "undefined" && module.exports) module.exports = Engine;
  root.CostEngine = Engine;
})(typeof globalThis !== "undefined" ? globalThis : this);
