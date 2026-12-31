/* بهاسنج — منطق اپ */
var APP_VERSION = "1.4.4";
(function () {
  "use strict";
  var E = window.CostEngine;
  var $ = function (s, r) { return (r || document).querySelector(s); };
  var $$ = function (s, r) { return Array.prototype.slice.call((r || document).querySelectorAll(s)); };

  /* ---------- formatting ---------- */
  function faNum(n, d) {
    d = d || 0;
    return Number(n).toLocaleString("fa-IR", { minimumFractionDigits: d, maximumFractionDigits: d });
  }
  function faInt(n) { return Math.round(Number(n) || 0).toLocaleString("fa-IR"); }
  function faDigits(x) { return String(x).replace(/[0-9]/g, function (d) { return "۰۱۲۳۴۵۶۷۸۹"[+d]; }).replace(/\./g, "٫"); }
  function money(n) {
    var a = Math.abs(n);
    if (a >= 1e12) return { v: faNum(n / 1e12, 2), u: "هزار میلیارد تومان" };
    if (a >= 1e9) return { v: faNum(n / 1e9, 1), u: "میلیارد تومان" };
    if (a >= 1e6) return { v: faNum(n / 1e6, 1), u: "میلیون تومان" };
    return { v: faInt(n), u: "تومان" };
  }
  function moneyHTML(n, cls) {
    var m = money(n);
    return '<span class="' + (cls || "") + '">' + m.v + " <small>" + m.u + "</small></span>";
  }
  function pct(x, d) { return faNum(x, d == null ? 1 : d) + "٪"; }

  /* ---------- state ---------- */
  var DATA = null;        // live data from /api/data
  var RESULT = null;      // last estimate
  var STEP = 1;
  var MODE = "summary";
  var VIEW = "calc";

  var FORM = {
    type: "residential", province: "تهران", floors: 5, units: 4, totalArea: 400,
    structure: "concrete", quality: "standard",
    extras: { elevator: true, parking: true }, sideCosts: { permit: true, engineering: true, insurance: true, contractor: true },
    escalateBase: true, duration: 18, inflMode: "live", annualInflation: 40,
    untilStage: E.STAGES.length - 1,
    landPrice: 0, demolition: false, demoArea: 300, demoMethod: "machine", demoRate: 0
  };

  try { var saved = JSON.parse(localStorage.getItem("sazeyar.form") || "null"); if (saved) FORM = Object.assign(FORM, saved); } catch (e) {}
  function saveForm() { try { localStorage.setItem("sazeyar.form", JSON.stringify(FORM)); } catch (e) {} }

  /* ---------- build form controls from engine tables ---------- */
  function el(tag, cls, html) { var e = document.createElement(tag); if (cls) e.className = cls; if (html != null) e.innerHTML = html; return e; }

  function buildControls() {
    var tSel = $("#f-type");
    Object.keys(E.TYPE).forEach(function (k) {
      var o = el("option", null, E.TYPE[k].label); o.value = k; tSel.appendChild(o);
    });
    tSel.value = FORM.type;

    var pSel = $("#f-province");
    Object.keys(E.PROVINCES).sort(function (a, b) { return E.PROVINCES[b] - E.PROVINCES[a]; }).forEach(function (k) {
      pSel.appendChild(el("option", null, k));
    });
    pSel.value = FORM.province;

    function seg(container, table, key) {
      $$("button", container).length || Object.keys(table).forEach(function (k) {
        var b = el("button", null, table[k].label);
        b.type = "button"; b.dataset.v = k;
        b.onclick = function () {
          FORM[key] = k; saveForm();
          $$("button", container).forEach(function (x) { x.classList.toggle("on", x === b); });
          updateHints();
        };
        container.appendChild(b);
      });
      $$("button", container).forEach(function (b) { b.classList.toggle("on", b.dataset.v === FORM[key]); });
    }
    seg($("#structureSeg"), E.STRUCTURE, "structure");
    seg($("#qualitySeg"), E.QUALITY, "quality");

    // inflation segmented (built here, values are two modes)
    var inflSeg = $("#inflSeg");
    [["live", "خودکار (داده زنده)"], ["manual", "دستی"]].forEach(function (pair) {
      var b = el("button", null, pair[1]); b.type = "button"; b.dataset.v = pair[0];
      b.onclick = function () {
        FORM.inflMode = pair[0]; saveForm();
        $$("button", inflSeg).forEach(function (x) { x.classList.toggle("on", x === b); });
        $("#manualInflField").hidden = FORM.inflMode !== "manual";
        updateHints();
      };
      inflSeg.appendChild(b);
    });
    $$("button", inflSeg).forEach(function (b) { b.classList.toggle("on", b.dataset.v === FORM.inflMode); });
    $("#manualInflField").hidden = FORM.inflMode !== "manual";

    // extras chips
    var eb = $("#extrasBox");
    E.EXTRAS.forEach(function (x) {
      var c = el("button", "chip", x.label + "<small>" + faNum(x.pct * 100, 1) + "٪</small>");
      c.type = "button"; c.dataset.k = x.key;
      c.classList.toggle("on", !!FORM.extras[x.key]);
      c.onclick = function () { FORM.extras[x.key] = !FORM.extras[x.key]; c.classList.toggle("on", !!FORM.extras[x.key]); saveForm(); };
      eb.appendChild(c);
    });

    // side costs switches
    var sb = $("#sideBox");
    E.SIDE_COSTS.forEach(function (c) {
      var li = el("li");
      li.innerHTML = '<span class="lbl">' + c.label + '<span class="pct">' + faNum(c.pct * 100, 1) + "٪</span></span>" +
        '<label class="switch"><input type="checkbox" ' + (FORM.sideCosts[c.key] !== false ? "checked" : "") + ' aria-label="' + c.label + '"><i></i></label>';
      $("input", li).onchange = function (ev) { FORM.sideCosts[c.key] = ev.target.checked; saveForm(); };
      sb.appendChild(li);
    });

    // numbers & ranges
    var bindNum = function (id, key, cast) {
      var inp = $(id);
      inp.value = FORM[key];
      inp.oninput = function () {
        var v = cast ? cast(inp.value) : parseFloat(inp.value);
        if (isFinite(v)) { FORM[key] = v; saveForm(); }
        if (key === "units" || key === "totalArea") updateHints();
      };
    };
    bindNum("#f-floors", "floors");
    bindNum("#f-units", "units");
    bindNum("#f-area", "totalArea");
    bindNum("#f-annual", "annualInflation");
    bindNum("#f-land", "landPrice");
    bindNum("#f-demoarea", "demoArea");
    bindNum("#f-demorate", "demoRate");

    // تخریب و نوسازی
    var demoChk = $("#f-demo");
    demoChk.checked = !!FORM.demolition;
    $("#demoBox").hidden = !FORM.demolition;
    demoChk.onchange = function () { FORM.demolition = demoChk.checked; $("#demoBox").hidden = !FORM.demolition; saveForm(); };
    [["machine", "ماشینی (بیل مکانیکی)"], ["manual", "دستی"]].forEach(function (pair) {
      var b = el("button", null, pair[1]); b.type = "button"; b.dataset.v = pair[0];
      b.classList.toggle("on", b.dataset.v === FORM.demoMethod);
      b.onclick = function () {
        FORM.demoMethod = pair[0]; saveForm();
        $$("#demoSeg button").forEach(function (x) { x.classList.toggle("on", x === b); });
      };
      $("#demoSeg").appendChild(b);
    });

    var dur = $("#f-duration");
    dur.value = FORM.duration;
    $("#durationOut").textContent = faInt(FORM.duration) + " ماه";
    dur.oninput = function () {
      FORM.duration = parseInt(dur.value, 10);
      $("#durationOut").textContent = faInt(FORM.duration) + " ماه";
      saveForm(); updateHints();
    };

    // تا کدام مرحله؟
    var uSel = $("#f-until");
    var fullOpt = el("option", null, "کل پروژه — تا تحویل نهایی");
    fullOpt.value = String(E.STAGES.length - 1); uSel.appendChild(fullOpt);
    E.STAGES.forEach(function (st, i) {
      var o = el("option", null, st.label); o.value = String(i); uSel.appendChild(o);
    });
    if (FORM.untilStage == null) FORM.untilStage = E.STAGES.length - 1;
    uSel.value = String(FORM.untilStage);
    uSel.onchange = function () { FORM.untilStage = Number(uSel.value); saveForm(); updateHints(); };

    $("#f-escalate").checked = !!FORM.escalateBase;
    $("#f-escalate").onchange = function (e) { FORM.escalateBase = e.target.checked; saveForm(); };

    $("#f-type").onchange = function (e) { FORM.type = e.target.value; saveForm(); };
    $("#f-province").onchange = function (e) { FORM.province = e.target.value; saveForm(); updateHints(); };
  }

  function updateHints() {
    var reg = E.PROVINCES[FORM.province] || 1;
    $("#provinceHint").textContent = "ضریب منطقه‌ای " + FORM.province + " نسبت به میانگین کشوری: " + faNum(reg, 2) + " برابر";
    var avg = FORM.totalArea / Math.max(1, FORM.units);
    var sf = E.scaleFactor(FORM.units, FORM.totalArea);
    $("#areaHint").textContent = "میانگین هر واحد: " + faNum(avg, 0) + " مترمربع · ضریب صرفه‌جویی مقیاس: " +
      faNum(sf, 3) + " (" + pct((1 - sf) * 100) + " ارزان‌تر از ساخت تک‌واحدی با همین متراژ)";
    if (DATA) {
      var mb = E.monthsSinceBase(Date.now());
      var esc = Math.pow(1 + (DATA.inflation.monthly || 0) / 100, mb);
      $("#escalateHint").textContent = "(" + faNum(mb, 1) + " ماه × " + pct(DATA.inflation.monthly) + " ماهانه = ×" + faNum(esc, 2) + ")";
      $("#inflHint").innerHTML = FORM.inflMode === "live"
        ? "تورم سالانه " + pct(DATA.inflation.annual) + " · نقطه‌به‌نقطه " + pct(DATA.inflation.point) +
          " · ماهانه " + pct(DATA.inflation.monthly) + "<br>منبع: مرکز آمار ایران، گزارش " + DATA.inflation.month_label + " ۱۴۰۵"
        : "نرخی که خودت وارد کردی مبنای محاسبه قرار می‌گیرد.";
    }
    var ui = FORM.untilStage == null ? E.STAGES.length - 1 : Number(FORM.untilStage);
    ui = Math.max(0, Math.min(E.STAGES.length - 1, ui));
    var sh = 0; for (var k = 0; k <= ui; k++) sh += E.STAGES[k].share;
    var mEnd = Math.max(1, Math.round(E.STAGES[ui].end * (FORM.duration || 12)));
    $("#untilHint").textContent = ui === E.STAGES.length - 1
      ? "کل پروژه: ۱۰۰٪ مراحل، حدود " + faInt(FORM.duration) + " ماه"
      : "تا پایان این مرحله: حدود " + pct(sh * 100, 0) + " هزینه فیزیکی و " + faInt(mEnd) + " ماه از مدت ساخت";
  }

  /* ---------- steps ---------- */
  function goStep(n) {
    STEP = Math.max(1, Math.min(3, n));
    $$(".pane").forEach(function (p) { p.hidden = Number(p.dataset.pane) !== STEP; });
    $$(".step").forEach(function (s) {
      var sn = Number(s.dataset.step);
      s.classList.toggle("active", sn === STEP);
      s.classList.toggle("done", sn < STEP);
    });
    $("#stepBar").style.width = (STEP / 3 * 100) + "%";
    $("#prevBtn").hidden = STEP === 1;
    $("#nextBtn").hidden = STEP === 3;
    $("#submitBtn").hidden = STEP !== 3;
    $("#view-calc").scrollIntoView({ block: "start", behavior: "smooth" });
  }

  function validateStep(n) {
    var err = $("#err" + n); err.textContent = "";
    if (n === 1) {
      var problems = [];
      if (!(FORM.floors >= 1 && FORM.floors <= 40)) problems.push("تعداد طبقات باید بین ۱ تا ۴۰ باشد");
      if (!(FORM.units >= 1 && FORM.units <= 300)) problems.push("تعداد واحدها باید بین ۱ تا ۳۰۰ باشد");
      var avg = FORM.totalArea / Math.max(1, FORM.units);
      if (!(FORM.totalArea >= 20)) problems.push("زیربنا باید حداقل ۲۰ مترمربع باشد");
      else if (avg < 25) problems.push("میانگین هر واحد کمتر از ۲۵ مترمربع است؛ زیربنا یا تعداد واحد را اصلاح کن");
      else if (avg > 1200) problems.push("میانگین هر واحد بیش از ۱۲۰۰ مترمربع است؛ زیربنا یا تعداد واحد را اصلاح کن");
      if (!(FORM.landPrice >= 0)) problems.push("قیمت زمین نمی‌تواند منفی باشد");
      if (FORM.demolition && !(FORM.demoArea >= 1)) problems.push("زیربنای بنای موجود برای تخریب را وارد کن");
      if (problems.length) { err.textContent = problems.join(" · "); return false; }
    }
    if (n === 3) {
      if (!(FORM.duration >= 3 && FORM.duration <= 60)) { err.textContent = "مدت ساخت باید بین ۳ تا ۶۰ ماه باشد"; return false; }
      if (FORM.inflMode === "manual" && !(FORM.annualInflation >= 0 && FORM.annualInflation <= 300)) {
        err.textContent = "نرخ تورم را بین ۰ تا ۳۰۰ درصد وارد کن"; return false;
      }
    }
    return true;
  }

  /* ---------- run estimate ---------- */
  function runEstimate() {
    if (!validateStep(3)) return;
    var market = DATA ? DATA.inflation : { annual: 83.4, monthly: 6.3, point: 94.9, month_label: "آذر" };
    var inp = {
      units: FORM.units, floors: FORM.floors, totalArea: FORM.totalArea, province: FORM.province,
      quality: FORM.quality, structure: FORM.structure, type: FORM.type,
      duration: FORM.duration,
      untilStage: FORM.untilStage,
      extras: FORM.extras, sideCosts: FORM.sideCosts,
      escalateBase: FORM.escalateBase,
      useLiveInflation: FORM.inflMode === "live",
      annualInflation: FORM.annualInflation,
      landPrice: FORM.landPrice,
      demolition: FORM.demolition, demoArea: FORM.demoArea, demoMethod: FORM.demoMethod, demoRate: FORM.demoRate,
      now: Date.now()
    };
    RESULT = E.estimate(inp, market);
    RESULT.market = market;
    try { localStorage.setItem("sazeyar.result", JSON.stringify({ inp: inp, market: market, ts: Date.now() })); } catch (e) {}
    renderResult();
    showView("result");
  }
  window.__runEstimate = runEstimate;

  /* ---------- view switching ---------- */
  function showView(name) {
    VIEW = name;
    ["calc", "result", "prices", "guide", "about"].forEach(function (v) { $("#view-" + v).hidden = v !== name; });
    if (name === "about") renderAbout();
    renderHeaderState();
  $$(".tabbar button").forEach(function (b) { b.classList.toggle("on", b.dataset.view === name); });
    window.scrollTo({ top: 0, behavior: "instant" in window ? "auto" : "auto" });
  }

  /* ---------- data ---------- */
  /* چاپ / خروجی PDF: در اپ اندروید از پل بومی استفاده می‌کند، در مرورگر از چاپ خود مرورگر */
  function printReport() {
    if (window.AndroidPrint && typeof window.AndroidPrint.print === "function") {
      window.AndroidPrint.print();
      return;
    }
    window.print();
  }
  window.printReport = printReport;

  function fetchJSON(url) {
    return fetch(url, { cache: "no-store" }).then(function (r) {
      if (!r.ok) throw new Error("HTTP " + r.status);
      return r.json();
    });
  }

  /* اول سرور محلی (حالت با بک‌اند)؛ اگر نبود، data.json (حالت میزبانی رایگان استاتیک) */
  function fetchData(force) {
    var chip = $("#liveChip"); chip.classList.add("off"); $("#liveText").textContent = "در حال دریافت…";
    var bust = "?t=" + Date.now();
    return fetchJSON("api/data" + (force ? "?refresh=1" : ""))
      .catch(function () { return fetchJSON("data.json" + bust); })
      .then(function (d) {
        DATA = d;
        var ind = d.materials.indicators || [];
        var stamp = ind.length ? (ind[0].updated || "") : "";
        $("#liveText").textContent = ind.length ? ("قیمت‌ها: " + stamp) : "داده آفلاین";
        chip.classList.toggle("off", !ind.length);
        updateHints(); renderPrices(); renderGuide(); renderHeaderState();
        return d;
      })
      .catch(function () {
        chip.classList.add("off");
        $("#liveText").textContent = "اتصال برقرار نشد";
        DATA = DATA || window.__SNAPSHOT || { materials: { indicators: [], categories: {} }, inflation: { annual: 83.4, point: 94.9, monthly: 6.3, month_label: "آذر", fallback: true }, index: 1 };
        if (window.__SNAPSHOT) $("#liveText").textContent = "قیمت‌ها: " + ((DATA.materials.indicators || [])[0] || {}).updated;
        renderPrices(); renderGuide();
      });
  }
  function renderHeaderState() {
    var el = $(".brand small");
    if (el && el.textContent.indexOf("نسخه") < 0) el.textContent += " · نسخه " + faDigits(APP_VERSION);
  }

  /* ═════════════ RESULT ═════════════ */
  function renderResult() {
    var box = $("#resultBody");
    if (!RESULT) {
      box.innerHTML = '<div class="empty"><b>هنوز برآوردی ثبت نشده</b>مشخصات پروژه را در بخش «محاسبه» وارد کن تا نتیجه همین‌جا ساخته شود.' +
        '</div><button class="btn primary" type="button" onclick="__goCalc()">رفتن به فرم محاسبه</button>';
      $("#resultSub").textContent = "";
      return;
    }
    var r = RESULT, inp = r.inputs;
    $("#resultSub").textContent = inp.type + " · " + faInt(inp.units) + " واحد · " + faInt(inp.totalArea) +
      " مترمربع · " + faInt(inp.floors) + " طبقه · " + inp.province + " · " + inp.quality + " · " + inp.structure;
    box.innerHTML = MODE === "summary" ? summaryHTML(r) : detailHTML(r);
    $$("#detailSeg button").forEach(function (b) { b.classList.toggle("on", b.dataset.mode === MODE); });
    if (MODE === "detail") drawChart();
  }
  window.__goCalc = function () { showView("calc"); };
  window.__setMode = function (mode) { MODE = mode; renderResult(); window.scrollTo(0, 0); };

  function summaryHTML(r) {
    var p = r.partial;
    var scopeNo = p.isFull ? r.noInflation : p.noInflation;
    var scopeTot = p.isFull ? r.withInflation : p.withInflation;
    var scopePrem = scopeTot - scopeNo;
    var scopeDur = p.isFull ? r.inputs.duration : p.durationMonths;
    var h = "";
    h += '<div class="card hero">';
    h += '<div class="k">' + (p.isFull ? "هزینه نهایی پروژه با احتساب تورم" : "هزینه ساخت تا پایان «" + p.label + "» با احتساب تورم") + '</div>';
    h += '<div class="v">' + faNum(scopeTot / 1e9, 2) + ' <small>میلیارد تومان</small></div>';
    h += '<div class="exact">' + faInt(scopeTot) + ' تومان</div>';
    h += '<div class="sub">' + faInt(scopeDur) + ' ماه اجرا · تورم سالانه ' + pct(r.effectiveAnnualInflation) +
      ' · معادل امروز: ' + money(scopeNo).v + ' ' + money(scopeNo).u +
      (p.isFull ? '' : ' · ' + pct(p.share * 100, 0) + ' از کل پروژه') + '</div>';
    h += '</div>';

    h += '<div class="grid-2">';
    h += stat("هزینه بدون تورم (به پول امروز)", money(scopeNo).v, money(scopeNo).u, "");
    h += stat("اثر تورم در طول ساخت", money(scopePrem).v, money(scopePrem).u, "warn", pct(scopeNo > 0 ? scopePrem / scopeNo * 100 : 0) + " بیش از پول امروز");
    h += stat("هزینه هر مترمربع (با هزینه‌های جانبی)", money(scopeNo / r.inputs.totalArea).v, money(scopeNo / r.inputs.totalArea).u, "");
    h += stat("هزینه هر واحد (با هزینه‌های جانبی)", money(scopeNo / r.inputs.units).v, money(scopeNo / r.inputs.units).u, "");
    if (p.isFull) {
      h += stat("هر مترمربع با تورم", money(r.perM2WithInflation).v, money(r.perM2WithInflation).u, "accent");
      h += stat("بازه احتمالی خطا", "۸ تا ۱۵٪", "", "", "بین " + money(r.range.low).v + " تا " + money(r.range.high).v + " میلیارد");
    } else {
      h += stat("سهم از کل پروژه", pct(p.share * 100, 0), "", "accent", "کل پروژه با تورم: " + money(r.withInflation).v + " " + money(r.withInflation).u);
      h += stat("باقیمانده تا تحویل", money(p.remainingToFull).v, money(p.remainingToFull).u, "", "با تورم: " + money(p.remainingWithInflation).v + " " + money(p.remainingWithInflation).u);
    }
    h += '</div>';

    if (r.land.price > 0 || r.demolition.on) {
      h += '<div class="section-title"><h3>زمین و تخریب</h3><span>خارج از هزینه ساخت</span></div><div class="grid-2">';
      if (r.demolition.on) h += stat("هزینه تخریب و حمل نخاله", money(r.demolition.cost).v, money(r.demolition.cost).u, "warn",
        "زیربنا " + faInt(r.demolition.area) + " متر · " + (r.demolition.method === "manual" ? "دستی" : "ماشینی") + " · " + faInt(r.demolition.months) + " ماه · با تورم: " + money(r.demolition.inflated).v);
      if (r.land.price > 0) h += stat("قیمت زمین", money(r.land.price).v, money(r.land.price).u, "", "به پول امروز، بدون تورم");
      h += '</div>';
      h += '<div class="card hero" style="margin-top:10px"><div class="k">جمع کل پروژه (ساخت + تخریب + زمین)</div>' +
        '<div class="v">' + faNum(r.project.withInflation / 1e9, 2) + ' <small>میلیارد تومان</small></div>' +
        '<div class="exact">' + faInt(r.project.withInflation) + ' تومان</div>' +
        '<div class="sub">بدون تورم: ' + money(r.project.noInflation).v + ' ' + money(r.project.noInflation).u +
        ' · اثر تورم: ' + money(r.project.premium).v + ' ' + money(r.project.premium).u +
        ' · مدت کل با تخریب: ' + faInt(r.project.totalMonths) + ' ماه</div></div>';
    }
    if (!p.isFull) {
      h += '<p class="note" style="margin-top:10px">این عدد هزینه‌ی «تا پایان مرحله‌ی انتخاب‌شده» است. مدت این بخش ' +
        faInt(p.durationMonths) + ' ماه از ' + faInt(r.inputs.duration) + ' ماه در نظر گرفته شده و هزینه‌های جانبی (پروانه، نظارت، بیمه، سود پیمانکار) به نسبت همین بخش حساب شده‌اند.</p>';
    }

    h += '<div class="section-title"><h3>سهم بخش‌های ساخت</h3><span>روی هزینه بدون تورم کل پروژه</span></div>';
    h += '<div class="card"><div class="bars">';
    r.groups.forEach(function (g) {
      h += barRow(g.group, pct(g.share * 100, 1), g.share * 100, g.amount);
    });
    h += '</div><p class="hint" style="margin-top:6px">تفکیک ریز ۱۲ مرحله‌ای و برآورد تجمعی در نمای «گسترده».</p></div>';

    var sf = r.factors;
    h += '<div class="pills">';
    h += '<span class="pill ok">صرفه‌جویی مقیاس ' + pct(r.scaleSavingPct) + '</span>';
    h += '<span class="pill">ضریب منطقه ' + faNum(sf.region, 2) + '</span>';
    h += '<span class="pill">کیفیت ×' + faNum(sf.quality, 2) + '</span>';
    h += '<span class="pill">سازه ×' + faNum(sf.structure, 2) + '</span>';
    h += '<span class="pill">' + (r.inputs.useLiveInflation ? "تورم زنده" : "تورم دستی") + '</span>';
    h += '</div>';

    h += '<div class="section-title"><h3>قدم بعدی</h3></div>';
    h += '<div class="pane-actions" style="margin-top:0">' +
      '<button class="btn ghost" type="button" onclick="__setMode(\'detail\')">مشاهده جزئیات گسترده</button>' +
      '<button class="btn primary" type="button" onclick="printReport()">گزارش PDF</button></div>';

    h += '<p class="note" style="margin-top:14px">این عدد بر پایه <b>جدول رسمی هزینه ساخت متعارف ۱۴۰۵</b>، ضریب‌های اجرایی و <b>قیمت‌های روز مصالح</b> است؛ ' +
      'خرید وام و تغییرات غیرمنتظره بازار در آن لحاظ نشده است؛ قیمت زمین و هزینه تخریب فقط اگر خودت وارد کرده باشی در جمع کل آمده‌اند.</p>';
    return h;
  }

  function stat(k, v, unit, cls, sub) {
    return '<div class="stat ' + (cls || "") + '"><div class="k">' + k + '</div><div class="v">' + v +
      (unit ? " <small>" + unit + "</small>" : "") + '</div>' + (sub ? '<div class="k">' + sub + '</div>' : "") + '</div>';
  }
  function barRow(label, rightTxt, widthPct, amount) {
    return '<div class="bar-row"><div class="top"><span>' + label + '</span><b>' + rightTxt +
      (amount != null ? " · " + money(amount).v + " " + money(amount).u : "") + '</b></div>' +
      '<div class="bar"><i style="width:' + Math.max(2, Math.min(100, widthPct)) + '%"></i></div></div>';
  }

  function detailHTML(r) {
    var f = r.factors, h = "";

    h += '<div class="section-title"><h3>از کدام عدد به کدام عدد رسیدیم؟</h3><span>نردبان ضریب‌ها</span></div>';
    h += '<div class="card"><div class="factor-list">';
    h += factorRow("هزینه پایه جدول نظام مهندسی", "میانگین کشوری، " + faInt(r.inputs.floors) + " طبقه", money(r.factors.baseTable * 1e6).v + " " + money(r.factors.baseTable * 1e6).u);
    if (r.factors.monthsSinceBase > 0.05 && f.escBase !== 1)
      h += factorRow("تعدیل تا امروز", faNum(f.monthsSinceBase, 1) + " ماه × تورم ماهانه " + pct(r.market.monthly), "× " + faNum(f.escBase, 3), "mult");
    h += factorRow("ضریب منطقه‌ای", r.inputs.province, "× " + faNum(f.region, 2), "mult");
    h += factorRow("کیفیت ساخت", r.inputs.quality, "× " + faNum(f.quality, 2), "mult");
    h += factorRow("نوع سازه", r.inputs.structure, "× " + faNum(f.structure, 2), "mult");
    h += factorRow("کاربری پروژه", r.inputs.type, "× " + faNum(f.type, 2), "mult");
    h += factorRow("صرفه‌جویی مقیاس", faInt(r.inputs.units) + " واحد", "× " + faNum(f.scale, 3), "mult");
    if (f.extrasPct > 0) h += factorRow("امکانات انتخابی", pct(f.extrasPct * 100), "× " + faNum(1 + f.extrasPct, 3), "mult");
    h += factorRow("هزینه هر مترمربع", "بدون هزینه‌های جانبی", money(r.perM2).v + " " + money(r.perM2).u);
    h += '</div></div>';

    if (r.extras.length) {
      h += '<div class="section-title"><h3>امکانات انتخابی</h3></div><div class="card"><div class="mat-list">';
      r.extras.forEach(function (e) {
        h += '<div class="mat"><div class="n">' + e.label + '<small>' + faNum(e.pct * 100, 1) + '٪ از هزینه مترمربع</small></div>' +
          '<div class="p">' + money(e.amount).v + ' <small>' + money(e.amount).u + '</small></div></div>';
      });
      h += '</div></div>';
    }

    h += '<div class="section-title"><h3>تفکیک مرحله‌ای</h3><span>مبلغ هر مرحله روی هزینه امروز</span></div>';
    h += '<div class="card"><div class="table-wrap"><table class="tbl-compact"><thead><tr><th>مرحله</th>' +
      '<th class="num">مصالح</th><th class="num">دستمزد</th><th class="num">ماشین‌آلات</th><th class="num">جمع</th></tr></thead><tbody>' +
      '<tr><td colspan="5" class="hint" style="padding-top:2px">ارقام به میلیون تومان · سهم هر مرحله در جدول بعدی</td></tr>';
    r.stages.forEach(function (s) {
      h += '<tr><td>' + s.label + '</td>' +
        '<td class="num">' + faInt(s.material / 1e6) + '</td><td class="num">' + faInt(s.labor / 1e6) + '</td>' +
        '<td class="num">' + faInt(s.equipment / 1e6) + '</td><td class="num"><b>' + faInt(s.amount / 1e6) + '</b></td></tr>';
    });
    h += '<tr class="total"><td>جمع هزینه فیزیکی</td><td class="num">' + faInt(r.mixTotals.material / 1e6) +
      '</td><td class="num">' + faInt(r.mixTotals.labor / 1e6) + '</td><td class="num">' + faInt(r.mixTotals.equipment / 1e6) +
      '</td><td class="num">' + faInt(r.direct / 1e6) + '</td></tr></tbody></table></div>' +
      '<div class="bars" style="margin-top:14px">' +
      barRow("سهم مصالح", pct(r.mixTotals.material / r.direct * 100, 0), r.mixTotals.material / r.direct * 100) +
      barRow("سهم دستمزد", pct(r.mixTotals.labor / r.direct * 100, 0), r.mixTotals.labor / r.direct * 100) +
      barRow("سهم ماشین‌آلات", pct(r.mixTotals.equipment / r.direct * 100, 0), r.mixTotals.equipment / r.direct * 100) +
      '</div></div>';

    h += '<div class="section-title"><h3>برآورد تجمعی: تا پایان هر مرحله</h3><span>اگر ساخت را همان‌جا متوقف کنی</span></div>';
    h += '<div class="card"><div class="table-wrap"><table class="tbl-compact"><thead><tr><th>تا پایان مرحله</th><th class="num">سهم</th>' +
      '<th class="num">امروز</th><th class="num">با تورم</th></tr></thead><tbody>' +
      '<tr><td colspan="4" class="hint" style="padding-top:2px">ارقام به میلیون تومان · ماه پایان هر ردیف زیر نامش</td></tr>';
    r.stages.forEach(function (s) {
      var sel = s.idx === r.partial.untilIdx ? ' class="sel"' : '';
      h += '<tr' + sel + '><td>' + s.label + '<small style="display:block;color:#63736E;font-weight:400">پایان ماه ' + faInt(s.cumMonths) + '</small></td>' +
        '<td class="num">' + pct(s.cumShare * 100, 1) + '</td><td class="num">' +
        faInt(s.cumTotal / 1e6) + '</td><td class="num">' + faInt(s.cumInflated / 1e6) + '</td></tr>';
    });
    h += '</tbody></table></div><p class="hint" style="margin-top:8px">ردیف رنگی همان مرحله‌ای است که در فرم انتخاب کرده‌ای. ' +
      'مدت هر ردیف از ابتدای کار تا پایان همان مرحله است.</p></div>';

    h += '<div class="section-title"><h3>هزینه‌های جانبی</h3><span>روی هزینه فیزیکی</span></div><div class="card">';
    if (r.side.length) {
      h += '<div class="mat-list">';
      r.side.forEach(function (c) {
        h += '<div class="mat"><div class="n">' + c.label + '<small>' + faNum(c.pct * 100, 1) + '٪</small></div>' +
          '<div class="p">' + money(c.amount).v + ' <small>' + money(c.amount).u + '</small></div></div>';
      });
      h += '</div><div class="factor" style="border-bottom:0"><div class="f-label"><b>جمع هزینه‌های جانبی</b></div><div class="f-val">' +
        money(r.direct * f.sidePct).v + ' ' + money(r.direct * f.sidePct).u + '</div></div>';
    } else h += '<p class="note">همه هزینه‌های جانبی خاموش است؛ فقط هزینه فیزیکی محاسبه شده.</p>';
    h += '</div>';

    h += '<div class="section-title"><h3>جمع‌بندی مالی</h3></div><div class="card"><div class="factor-list">';
    h += factorRow("هزینه فیزیکی (امروز)", money(r.perM2Core).v + " در متر × " + faInt(r.inputs.totalArea) + " متر", money(r.direct).v + " " + money(r.direct).u);
    h += factorRow("هزینه‌های جانبی", pct(f.sidePct * 100), money(r.direct * f.sidePct).v + " " + money(r.direct * f.sidePct).u);
    h += factorRow("جمع بدون تورم", "به پول امروز", money(r.noInflation).v + " " + money(r.noInflation).u);
    h += factorRow("اثر تورم («" + pct(r.effectiveAnnualInflation) + "» سالانه در " + faInt(r.inputs.duration) + " ماه)", "نرخ ماهانه " + pct(r.monthlyRate, 2), money(r.inflationPremium).v + " " + money(r.inflationPremium).u);
    h += factorRow("<b>جمع نهایی با تورم</b>", "مبلغی که در پایان باید بپردازی", "<b>" + money(r.withInflation).v + " " + money(r.withInflation).u + "</b>");
    if (r.demolition.on) {
      h += factorRow("تخریب و حمل نخاله", faInt(r.demolition.area) + " متر × " + faInt(r.demolition.rate) + " تومان + " + pct(r.demolition.permitPct * 100, 0) + " عوارض", money(r.demolition.cost).v + " " + money(r.demolition.cost).u);
      h += factorRow("اثر تورم روی تخریب", faInt(r.demolition.months) + " ماه", money(r.demolition.inflated - r.demolition.cost).v + " " + money(r.demolition.inflated - r.demolition.cost).u);
    }
    if (r.land.price > 0) h += factorRow("قیمت زمین", "به پول امروز", money(r.land.price).v + " " + money(r.land.price).u);
    h += factorRow("<b>جمع کل پروژه</b>", "بدون تورم: " + money(r.project.noInflation).v + " · با تورم: " + money(r.project.withInflation).v + " " + money(r.project.withInflation).u, "<b>" + money(r.project.withInflation).v + " " + money(r.project.withInflation).u + "</b>");
    h += '</div></div>';

    h += '<div class="section-title"><h3>جریان پرداخت ماه‌به‌ماه</h3><span>مقدار اسمی هر ماه با تورم</span></div>';
    h += '<div class="chart" id="chartBox"></div>';
    h += '<div class="card" style="margin-top:12px"><div class="table-wrap"><table><thead><tr><th>ماه</th><th class="num">پرداخت امروز (میلیون تومان)</th>' +
      '<th class="num">ضریب تورم</th><th class="num">مبلغ اسمی</th><th class="num">جمع اسمی</th></tr></thead><tbody>';
    r.schedule.forEach(function (m) {
      h += '<tr><td>' + faInt(m.month) + '</td><td class="num">' + faInt(m.base / 1e6) + '</td><td class="num">×' + faNum(m.factor, 2) +
        '</td><td class="num">' + faInt(m.inflated / 1e6) + '</td><td class="num">' + faInt(m.cumInflated / 1e6) + '</td></tr>';
    });
    h += '<tr class="total"><td>جمع</td><td class="num">' + faInt(r.noInflation / 1e6) + '</td><td class="num">—</td><td class="num">' +
      faInt(r.withInflation / 1e6) + '</td><td class="num">—</td></tr></tbody></table></div>' +
      '<p class="hint" style="margin-top:8px">همه ارقام این جدول به میلیون تومان است؛ عدد دقیق در بخش خلاصه آمده.</p></div>';

    h += '<div class="section-title"><h3>فرض‌ها و یادداشت‌ها</h3></div>';
    h += '<div class="note"><ul class="notes">' +
      '<li>هزینه پایه از <b>جدول شماره ۱۰ سازمان نظام مهندسی ساختمان، سال ۱۴۰۵</b> (میانگین کشوری ساختمان متعارف، بدون هزینه‌های جانبی) گرفته شده و با ضریب‌های پروژه تعدیل شده است.</li>' +
      '<li>قیمت پایه با تورم ماهانه <b>' + pct(r.market.monthly) + '</b> از مهر ۱۴۰۵ تا امروز به‌روز شده' + (r.factors.escBase === 1 ? ' (این تعدیل خاموش است)' : '') + '.</li>' +
      '<li>هزینه‌های ماهانه با منحنی زمان‌بندی مراحل ساخت (پی، اسکلت، سفت‌کاری، تأسیسات، نازک‌کاری) پخش و هر پرداخت با نرخ ماهانه <b>' + pct(r.monthlyRate, 2) + '</b> مرکب شده است.</li>' +
      '<li>قیمت زمین، هزینه تأمین مالی و وام، خسارت تأخیر و نوسان‌های جهشی بازار در این مدل نیست.</li>' +
      '<li>خطای برآورد در پروژه‌های واقعی معمولاً ۱۰ تا ۱۵ درصد است؛ عدد را به‌عنوان مبنای مذاکره و بودجه‌بندی اولیه به کار ببر.</li>' +
      '</ul></div>';

    return h;
  }

  function factorRow(label, sub, val, cls) {
    return '<div class="factor ' + (cls || "") + '"><div class="f-label">' + label + (sub ? "<small>" + sub + "</small>" : "") +
      '</div><div class="f-val">' + val + '</div></div>';
  }

  function drawChart() {
    var r = RESULT, box = $("#chartBox"); if (!box) return;
    var rows = r.schedule, n = rows.length;
    var W = Math.max(320, n * 34 + 16), H = 190, padB = 30, padT = 16;
    var max = Math.max.apply(null, rows.map(function (x) { return x.inflated; })) || 1;
    var barW = 22, step = (W - 16) / n;
    var s = '<div style="overflow-x:auto;direction:ltr"><svg viewBox="0 0 ' + W + ' ' + H + '" width="' + W + '" height="' + H + '" role="img" aria-label="نمودار پرداخت ماهانه">';
    s += '<line x1="0.5" y1="' + (H - padB) + '" x2="' + W + '" y2="' + (H - padB) + '" stroke="#DFE6E1"/>';
    rows.forEach(function (m, i) {
      var x = 8 + i * step + (step - barW) / 2;
      var hAll = (H - padB - padT) * (m.inflated / max);
      var hBase = (H - padB - padT) * (m.base / max);
      var y = H - padB - hAll;
      s += '<rect x="' + x.toFixed(1) + '" y="' + y.toFixed(1) + '" width="' + barW + '" height="' + hAll.toFixed(1) + '" rx="4" fill="#0E7C66"><title>ماه ' + m.month + ' · ' + Math.round(m.inflated).toLocaleString("fa-IR") + ' تومان</title></rect>';
      s += '<rect x="' + x.toFixed(1) + '" y="' + (H - padB - hBase).toFixed(1) + '" width="' + barW + '" height="' + hBase.toFixed(1) + '" rx="4" fill="#BFE2D8"><title>پرداخت به پول امروز: ' + Math.round(m.base).toLocaleString("fa-IR") + ' تومان</title></rect>';
      if (n <= 18 || (i + 1) % Math.ceil(n / 12) === 0)
        s += '<text x="' + (x + barW / 2).toFixed(1) + '" y="' + (H - 10) + '" font-size="10" fill="#63736E" text-anchor="middle">' + (m.month).toLocaleString("fa-IR") + '</text>';
    });
    s += '</svg></div><div class="chart-legend"><span><i style="background:#BFE2D8"></i>پرداخت به پول امروز</span><span><i style="background:#0E7C66"></i>مبلغ اسمی با تورم</span></div>';
    box.innerHTML = s;
  }

  /* ═════════════ PRICES ═════════════ */
  function renderPrices() {
    var box = $("#pricesBody");
    if (!DATA) { box.innerHTML = '<div class="empty">در حال دریافت…</div>'; return; }
    var inf = DATA.inflation, inds = DATA.materials.indicators || [], cats = DATA.materials.categories || {};
    var h = "";

    h += '<div class="section-title"><h3>شاخص تورم</h3><span>مرکز آمار ایران، ' + (inf.month_label || "") + ' ۱۴۰۵</span></div>';
    h += '<div class="grid-2">' +
      stat("تورم سالانه", pct(inf.annual), "", "accent") +
      stat("تورم نقطه‌به‌نقطه", pct(inf.point), "", "") +
      stat("تورم ماهانه", pct(inf.monthly), "", "") +
      stat("نرخ ماهانه معادل", pct((Math.pow(1 + inf.annual / 100, 1 / 12) - 1) * 100, 2), "", "") +
      '</div>';
    if (inf.fallback) h += '<p class="note" style="margin-top:10px">دریافت زنده تورم ممکن نشد؛ از آخرین مقدار ذخیره‌شده استفاده شد.</p>';

    h += '<div class="section-title"><h3>مصالح پایه</h3><span>' + (DATA.materials.source || "") + '</span></div>';
    if (!inds.length) {
      h += '<div class="empty"><b>قیمتی دریافت نشد</b>اتصال اینترنت سرور برقرار نیست؛ بعداً دوباره تلاش می‌شود.</div>';
    } else {
      h += '<div class="card"><div class="mat-list">';
      inds.forEach(function (i) {
        h += '<div class="mat"><div class="n">' + i.title + '<small>میانه ' + faInt(i.n) + ' قیمت · بازه ' + faInt(i.min) + ' تا ' + faInt(i.max) +
          ' · بروزرسانی ' + (i.updated || "—") + (i.source ? ' · منبع ' + i.source : '') +
          (i.note ? '<br>' + i.note : '') + '</small></div><div class="p">' + faInt(i.median) + ' <small>تومان / ' + i.unit + '</small></div></div>';
      });
      h += '</div></div>';
    }

    h += '<div class="section-title"><h3>شاخص قیمت مصالح</h3><span>نسبت به اولین ثبت سرور</span></div>';
    h += '<div class="card"><div><div class="k" style="font-size:12.5px;color:#63736E">شاخص ترکیبی سبد مصالح</div>' +
      '<div style="font-size:28px;font-weight:700;line-height:1.4">' + faNum((DATA.index || 1) * 100, 1) + ' <small style="font-size:13px;font-weight:400;color:#63736E">(پایه ۱۰۰)</small></div>' +
      '<div class="sub">اولین بار که سرور قیمت‌ها را گرفت، مبنای ۱۰۰ ثبت شد؛ هر تغییر بعدی قیمت‌ها این شاخص را جابه‌جا می‌کند.</div></div></div>';

    var au = DATA.auto || {};
    h += '<div class="section-title"><h3>به‌روزرسانی خودکار</h3><span>زمان‌بند سرور</span></div>';
    h += '<div class="card"><div class="mat-list">' +
      '<div class="mat"><div class="n">دوره بازخوانی خودکار<small>هر ' + faNum(au.interval_hours || 3, 0) + ' ساعت و هر شب ساعت ' + (au.nightly || "۰۳:۱۰") + '</small></div><div class="p">' + (au.enabled ? "فعال" : "خاموش") + '</div></div>' +
      '<div class="mat"><div class="n">آخرین اجرای خودکار<small>' + (au.runs ? faInt(au.runs) + ' بار اجرا شده' : 'اولین اجرا در راه است') + '</small></div><div class="p">' + (au.last ? faDateTime(au.last) : '—') + '</div></div>' +
      '<div class="mat"><div class="n">اجرای بعدی<small>بدون دخالت کاربر</small></div><div class="p">' + (au.next ? faDateTime(au.next) : '—') + '</div></div>' +
      '</div></div>';

    h += '<p class="note" style="margin-top:14px">قیمت مصالح میانه‌ی قیمت فروشندگان آنلاین است و کرایه حمل ندارد. منبع سیمان، آجر، بلوک و گچ: khanedade.ir — ' +
      'منبع میلگرد: ahan-sazeh.ir (میانه نرخ کارخانه‌ها برای سایز ۱۴ تا ۲۵ به‌علاوه ۱۰٪ ارزش افزوده). نرخ تورم از گزارش مرکز آمار ایران.</p>';
    box.innerHTML = h;
  }

  /* ═════════════ GUIDE ═════════════ */
  function renderGuide() {
    var g = $("#guideBody"); if (!g) return;
    var inf = DATA ? DATA.inflation : null;
    var tb = '<div class="table-wrap"><table><thead><tr><th>تعداد طبقات</th><th class="num">میانگین کشوری (میلیون تومان بر مترمربع)</th></tr></thead><tbody>' +
      E.FLOOR_TABLE.map(function (p) { return '<tr><td>' + faInt(p[0]) + ' طبقه</td><td class="num">' + faNum(p[1], 2) + '</td></tr>'; }).join("") +
      '</tbody></table></div>';
    var provRows = Object.keys(E.PROVINCES).sort(function (a, b) { return E.PROVINCES[b] - E.PROVINCES[a]; })
      .map(function (k) { return '<tr><td>' + k + '</td><td class="num">×' + faNum(E.PROVINCES[k], 2) + '</td></tr>'; }).join("");

    var html = "";
    html += acc("عدد پایه از کجا می‌آید؟", true,
      "<p>پایه محاسبه، <b>جدول شماره ۱۰ سازمان نظام مهندسی ساختمان برای سال ۱۴۰۵</b> است: میانگین کشوری هزینه ساخت ساختمان‌های متعارف به تفکیک گروه طبقات. این ارقام بدون هزینه‌های جانبی (پروانه، نظارت، بیمه) هستند و جنبه استعلامی دارند.</p>" + tb);
    html += acc("ضریب‌های پروژه", false,
      "<p><b>کیفیت ساخت:</b> اقتصادی ×" + faNum(E.QUALITY.economy.f, 2) + " · متعارف ×" + faNum(E.QUALITY.standard.f, 2) + " · لوکس ×" + faNum(E.QUALITY.luxury.f, 2) + "</p>" +
      "<p><b>نوع سازه:</b> بتن‌آرمه ×" + faNum(E.STRUCTURE.concrete.f, 2) + " · فلزی ×" + faNum(E.STRUCTURE.steel.f, 2) + " · بنایی ×" + faNum(E.STRUCTURE.masonry.f, 2) + "</p>" +
      "<p><b>کاربری:</b> " + Object.keys(E.TYPE).map(function (k) { return E.TYPE[k].label + " ×" + faNum(E.TYPE[k].f, 2); }).join(" · ") + "</p>" +
      "<p><b>ضریب منطقه‌ای:</b> هزینه ساخت در تهران و استان‌های برخوردار بیشتر و در استان‌های کم‌برخوردار کمتر از میانگین کشوری است.</p>" +
      '<div class="table-wrap"><table><thead><tr><th>استان</th><th class="num">ضریب</th></tr></thead><tbody>' + provRows + "</tbody></table></div>");
    html += acc("تعداد واحد بیشتر، چرا ارزان‌تر می‌شود؟", false,
      "<p>بخشی از هزینه‌ها به تعداد واحدها وابسته نیست: تجهیز و برپایی کارگاه، ماشین‌آلات، دفتر فنی، انبارش، خرید عمده مصالح و سرپرستی. هرچه پروژه بزرگ‌تر باشد این‌ها روی واحد بیشتری پخش می‌شود.</p>" +
      "<p>مدل ما ضریب مقیاس را این‌طور می‌سازد:</p><formula>scale = 0.84 + 0.16 × (N × (A/100)^0.35)^-0.45</formula>" +
      "<p>که N تعداد واحد و A میانگین زیربنای هر واحد است. برای تک‌واحدی ۱۰۰ متری ضریب ۱ است و هرچه پروژه بزرگ‌تر می‌شود تا کف <b>۰٫۸۴</b> پایین می‌آید؛ یعنی حداکثر ۱۶ درصد ارزان‌تر.</p>");
    html += acc("تورم چطور حساب می‌شود؟", false,
      "<p>دو چیز جدا محاسبه می‌شود:</p>" +
      "<ol style='padding-inline-start:18px'><li><b>تعدیل پایه تا امروز:</b> جدول مبنا مربوط به مهر ۱۴۰۵ است؛ با تورم ماهانه" + (inf ? " " + pct(inf.monthly) : "") + " تا امروز جلو آورده می‌شود.</li>" +
      "<li><b>تورم دوره ساخت:</b> هزینه روی ۱۲ مرحله‌ی اجرا (از تجهیز کارگاه تا تحویل) پخش می‌شود و هر پرداخت ماهانه با نرخ مرکب جلو می‌رود.</li></ol>" +
      "<formula>Total = Σ (paymentₘ × (1 + r)^(m+0.5))</formula>" +
      "<p>نرخ سالانه به نرخ ماهانه مرکب تبدیل می‌شود: r = (1 + annual)^(1/12) − 1. نتیجه «با تورم» همان چیزی است که در پایان دوره باید هزینه شود و «بدون تورم» معادل به پول امروز است.</p>");
    html += acc("برآورد تا هر مرحله (ساخت نیمه‌کاره)", false,
      "<p>در مرحله سوم فرم، می‌توانی مشخص کنی قصد داری تا کدام مرحله پیش بروی؛ مثلاً «دیوارچینی، عایق‌کاری و بام» (همان سفت‌کاری). اپ هزینه‌ی فیزیکی مراحل تا همان نقطه را جمع می‌زند، " +
      "هزینه‌های جانبی را به همان نسبت حساب می‌کند و تورم را فقط برای مدت همان بخش (تا پایان آن مرحله) اعمال می‌کند.</p>" +
      "<p>در نمای «گسترده»، جدول «برآورد تجمعی» برای هر ۱۲ مرحله نشان می‌دهد اگر کار همان‌جا تمام شود چقدر هزینه دارد؛ هم به پول امروز و هم با تورم.</p>");
    html += acc("قیمت‌های زنده", false,
      "<p>قیمت مصالح پایه (سیمان، میلگرد، آجر، بلوک، گچ) هر ۳ ساعت و هر شب ساعت ۳:۱۰ به‌صورت خودکار از منابع آنلاین بازخوانی می‌شود؛ با دکمه‌ی «به‌روزرسانی» هم می‌شود همین حالا اجرایش کرد. میانه‌ی قیمت فروشندگان برای هر کالا محاسبه و شاخص ترکیبی آن ثبت می‌شود.</p>" +
      "<p>میلگرد از منبع جداگانه‌ای خوانده می‌شود (میانه نرخ کارخانه‌ها برای سایز ۱۴ تا ۲۵، به‌علاوه ۱۰٪ ارزش افزوده) تا قیمت آن همیشه روز باشد.</p>" +
      "<p>نرخ تورم از گزارش مرکز آمار ایران خوانده می‌شود. اگر دریافت زنده ممکن نباشد، آخرین مقدار معتبر ذخیره‌شده استفاده می‌شود.</p>");
    html += acc("محدودیت‌ها و هشدار", false,
      "<p>این اپ یک <b>ابزار برآورد و بودجه‌بندی اولیه</b> است، نه فایل محاسباتی سازه یا قرارداد پیمانکاری. قیمت زمین، هزینه تأمین مالی، خسارت تأخیر، جریمه‌ها و تغییرات ناگهانی بازار در آن نیست. برای قیمت قطعی، فهرست‌بها و مناقصه یا استعلام مستقیم از پیمانکار لازم است.</p>" +
      "<p>یادآوری: جدول پایه استعلامی است و نرخ مصوب نیست.</p>");
    g.innerHTML = html;
  }

  /* ═════════════ ABOUT ═════════════ */
  function faDateTime(epochSec) {
    try {
      return new Date(epochSec * 1000).toLocaleString("fa-IR", { dateStyle: "medium", timeStyle: "short" });
    } catch (e) { return "—"; }
  }

  function renderAbout() {
    var box = $("#aboutBody"); if (!box) return;
    var h = "";
    h += '<div class="card hero" style="padding:22px">' +
      '<img class="about-logo" src="icons/logo.svg" alt="نشان بهاسنج" width="52" height="52">' +
      '<div class="k">گروه سازنده</div>' +
      '<div class="v" style="font-size:30px">رونیا سازه</div>' +
      '<div class="sub">طراحی و توسعه‌ی ابزارهای کاربردی برای صنعت ساختمان</div></div>';

    h += '<div class="section-title"><h3>تیم ما</h3></div>';
    h += '<div class="card"><div class="mat-list">' +
      '<div class="mat"><div class="n">گروه رونیا سازه<small>ایده، مدل محاسبه و توسعه‌ی بهاسنج</small></div><div class="p">تیم فنی</div></div>' +
      '<div class="mat"><div class="n">امیرحسین میرکاظمی<small>ناظر پایه دو نظام مهندسی · علاقه‌مند به حوزه IT در صنعت ساختمان</small></div><div class="p">سرپرست</div></div>' +
      '</div></div>';

    h += '<div class="section-title"><h3>درباره‌ی من</h3></div>';
    h += '<div class="note" style="line-height:2">' +
      '<p style="margin:0 0 10px">امیرحسین میرکاظمی هستم؛ ناظر پایه دو سازمان نظام مهندسی ساختمان. سال‌ها در کارگاه‌های ساخت‌وساز کنار پیمانکار، کارفرما و عوامل اجرایی بوده‌ام و از نزدیک دیده‌ام که بزرگ‌ترین دغدغه‌ی هر پروژه، ' +
      '«این ساختمان چقدر تمام می‌شود؟» است؛ سؤالی که معمولاً با حدس و گمان یا عددهای قدیمی جواب داده می‌شود.</p>' +
      '<p style="margin:0 0 10px">به‌عنوان کسی که به حوزه‌ی فناوری اطلاعات در صنعت ساختمان علاقه‌مند است، بهاسنج را با همین هدف ساختم: ' +
      'عددی قابل اتکا، بر پایه‌ی جدول رسمی ۱۴۰۵، قیمت‌های روز مصالح و نرخ واقعی تورم، که هم برای بودجه‌بندی کارفرما به کار بیاید و هم برای مذاکره‌ی پیمانکار.</p>' +
      '<p style="margin:0">اگر پیشنهاد، انتقاد یا درخواست همکاری داشتی، خوشحال می‌شوم بشنوم.</p></div>';

    h += '<div class="section-title"><h3>ارتباط با ما</h3></div>';
    h += '<div class="card"><div class="mat-list">' +
      '<div class="mat"><div class="n">پشتیبانی بهاسنج<small>پاسخ به سؤال‌ها، گزارش خطا و پیشنهادها</small></div>' +
      '<div class="p"><a href="mailto:amirkazemi8@gmail.com?subject=%D8%B3%D8%A7%D8%B2%D9%87%E2%80%8C%DB%8C%D8%A7%D8%B1" dir="ltr" style="color:var(--brand);text-decoration:none;font-weight:700">amirkazemi8@gmail.com</a></div></div>' +
      '</div></div>';

    h += '<div class="section-title"><h3>نسخه‌ی اپلیکیشن</h3></div>';
    h += '<div class="card"><div class="mat-list">' +
      '<div class="mat"><div class="n">بهاسنج<small>برآورد هزینه‌ی ساخت‌وساز بر پایه‌ی قیمت‌های روز</small></div>' +
      '<div class="p" style="font-weight:700">نسخه ' + faDigits(APP_VERSION) + '</div></div>' +
      '<div class="mat"><div class="n">قیمت‌های مصالح<small>آخرین به‌روزرسانی ثبت‌شده در دیتابیس</small></div>' +
      '<div class="p">' + ((DATA && (DATA.materials.indicators || [])[0] || {}).updated || "—") + '</div></div>' +
      '</div></div>';

    h += '<p class="note" style="margin-top:14px">بهاسنج یک ابزار برآورد و بودجه‌بندی اولیه است؛ جای فهرست‌بها، فایل محاسباتی سازه و قرارداد پیمانکاری را نمی‌گیرد.</p>';
    box.innerHTML = h;
  }

  function acc(title, open, body) {
    return '<details class="acc"' + (open ? " open" : "") + '><summary>' + title + '</summary><div class="body">' + body + '</div></details>';
  }

  /* ═════════════ EVENTS & INIT ═════════════ */
  $$(".tabbar button").forEach(function (b) {
    b.onclick = function () {
      if (b.dataset.view === "result" && !RESULT) {
        // try restoring last saved scenario
        try {
          var s = JSON.parse(localStorage.getItem("sazeyar.result") || "null");
          if (s && s.inp) { RESULT = E.estimate(s.inp, s.market); }
        } catch (e) {}
      }
      showView(b.dataset.view);
      if (b.dataset.view === "result") renderResult();
      if (b.dataset.view === "about") renderAbout();
    };
  });
  $$(".step").forEach(function (s) {
    s.onclick = function () { var n = Number(s.dataset.step); if (n <= STEP || validateStep(STEP)) goStep(n); };
  });
  $("#nextBtn").onclick = function () { if (validateStep(STEP)) goStep(STEP + 1); };
  $("#prevBtn").onclick = function () { goStep(STEP - 1); };
  $("#calcForm").onsubmit = function (e) { e.preventDefault(); runEstimate(); };
  $("#printBtn").onclick = printReport;
  $$("#detailSeg button").forEach(function (b) {
    b.onclick = function () { MODE = b.dataset.mode; renderResult(); if (MODE === "detail") window.scrollTo(0, 0); };
  });
  $("#liveChip").onclick = function () { fetchData(true); };
  $("#refreshBtn").onclick = function () { fetchData(true); };

  buildControls();
  goStep(1);
  renderAbout();
  updateHints();
  fetchData(false).then(function () {
    if (DATA && DATA.inflation) { updateHints(); }
    renderResult();
  });
  // restore previous estimate silently
  try {
    var s = JSON.parse(localStorage.getItem("sazeyar.result") || "null");
    if (s && s.inp) { RESULT = E.estimate(s.inp, s.market); }
  } catch (e) {}
  renderResult();
})();
