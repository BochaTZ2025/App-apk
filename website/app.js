const PAIRS = [
  { sym: "XAUUSD", tv: "OANDA:XAUUSD", pipUsd: 10.0 },
  { sym: "EURUSD", tv: "OANDA:EURUSD", pipUsd: 10.0 },
  { sym: "GBPUSD", tv: "OANDA:GBPUSD", pipUsd: 10.0 },
  { sym: "USDJPY", tv: "OANDA:USDJPY", pipUsd: 6.8 },
  { sym: "GBPJPY", tv: "OANDA:GBPJPY", pipUsd: 6.8 },
  { sym: "US30", tv: "OANDA:US30USD", pipUsd: 1.0 },
  { sym: "NAS100", tv: "OANDA:NAS100USD", pipUsd: 1.0 }
];

const TIMEFRAMES = [
  { label: "M5", tv: "5", type: "Scalp" },
  { label: "M15", tv: "15", type: "Scalp" },
  { label: "H1", tv: "60", type: "Day Trade" },
  { label: "H4", tv: "240", type: "Swing" },
  { label: "D1", tv: "D", type: "Swing" }
];

const STORAGE_KEYS = {
  FINNHUB: "fxv_finnhub",
  GEMINI: "fxv_gemini",
  SIGNALS: "fxv_signals",
  JOURNAL: "fxv_journal"
};

const appState = {
  pair: "XAUUSD",
  tf: "M15",
  imageBase64: "",
  imageMime: "image/png",
  lastSetup: null,
  historyFilter: "ALL",
  isMonitoringSignals: false,
  aiMonitorStatus: "Ready to verify active TP/SL levels via Finnhub.",
  aiMonitorLastCheckedAt: 0,
  signals: loadJson(STORAGE_KEYS.SIGNALS, []),
  journal: loadJson(STORAGE_KEYS.JOURNAL, [])
};

const FINNHUB_SYMBOL_MAP = {
  XAUUSD: "OANDA:XAU_USD",
  XAGUSD: "OANDA:XAG_USD",
  EURUSD: "OANDA:EUR_USD",
  GBPUSD: "OANDA:GBP_USD",
  USDJPY: "OANDA:USD_JPY",
  GBPJPY: "OANDA:GBP_JPY",
  AUDUSD: "OANDA:AUD_USD",
  USDCAD: "OANDA:USD_CAD",
  USDCHF: "OANDA:USD_CHF",
  NZDUSD: "OANDA:NZD_USD",
  EURJPY: "OANDA:EUR_JPY",
  EURGBP: "OANDA:EUR_GBP",
  AUDJPY: "OANDA:AUD_JPY",
  US30: "OANDA:US30_USD",
  NAS100: "OANDA:NAS100_USD",
  SPX500: "OANDA:SPX500_USD"
};

function loadJson(key, fallback) {
  try {
    const raw = localStorage.getItem(key);
    return raw ? JSON.parse(raw) : fallback;
  } catch {
    return fallback;
  }
}

function persistState() {
  localStorage.setItem(STORAGE_KEYS.SIGNALS, JSON.stringify(appState.signals));
  localStorage.setItem(STORAGE_KEYS.JOURNAL, JSON.stringify(appState.journal));
}

function escapeHtml(value) {
  return String(value ?? "")
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;")
    .replace(/'/g, "&#39;");
}

function safeHttpUrl(url) {
  try {
    const parsed = new URL(String(url));
    return parsed.protocol === "https:" || parsed.protocol === "http:" ? parsed.href : "";
  } catch {
    return "";
  }
}

function tradeTypeForTimeframe(tf) {
  const match = TIMEFRAMES.find(item => item.label === String(tf || "").toUpperCase());
  return match ? match.type : "Scalp";
}

function switchTab(tab) {
  ["analyze", "scanner", "news", "calc", "journal"].forEach(id => {
    document.getElementById("tab-" + id).classList.toggle("hidden", id !== tab);
  });
  document.querySelectorAll(".nav-btn, .top-nav-btn").forEach(btn => {
    btn.classList.toggle("active", btn.dataset.tab === tab);
  });
  if (tab === "scanner") {
    updateSessions();
    renderSignals();
    monitorActiveSignalsWithAI("tab");
  } else if (tab === "journal") {
    renderJournalAndHistory();
  }
}

function toggleSettings(forceOpen) {
  const card = document.getElementById("settings-card");
  const open = typeof forceOpen === "boolean" ? forceOpen : card.classList.contains("hidden");
  card.classList.toggle("hidden", !open);
  if (open) {
    document.getElementById("finnhub-key").value = localStorage.getItem(STORAGE_KEYS.FINNHUB) || "";
    document.getElementById("gemini-key").value = localStorage.getItem(STORAGE_KEYS.GEMINI) || "";
  }
}

function saveKeys() {
  const finnhub = document.getElementById("finnhub-key").value.trim();
  const gemini = document.getElementById("gemini-key").value.trim();
  if (finnhub) localStorage.setItem(STORAGE_KEYS.FINNHUB, finnhub);
  else localStorage.removeItem(STORAGE_KEYS.FINNHUB);
  if (gemini) localStorage.setItem(STORAGE_KEYS.GEMINI, gemini);
  else localStorage.removeItem(STORAGE_KEYS.GEMINI);
  toggleSettings(false);
  fetchRealNews();
  monitorActiveSignalsWithAI("keys_saved");
}

function clearKeys() {
  localStorage.removeItem(STORAGE_KEYS.FINNHUB);
  localStorage.removeItem(STORAGE_KEYS.GEMINI);
  document.getElementById("finnhub-key").value = "";
  document.getElementById("gemini-key").value = "";
  document.getElementById("news-status").textContent = "Cleared saved API keys from browser localStorage.";
}

function renderSelectors() {
  const pairContainer = document.getElementById("pair-chips");
  pairContainer.innerHTML = PAIRS.map(p =>
    `<button class="chip ${p.sym === appState.pair ? "active" : ""}" data-pair="${escapeHtml(p.sym)}" type="button">${escapeHtml(p.sym)}</button>`
  ).join("");
  pairContainer.querySelectorAll("button").forEach(btn => {
    btn.addEventListener("click", () => {
      appState.pair = btn.dataset.pair;
      renderSelectors();
      loadTradingView();
    });
  });

  const tfContainer = document.getElementById("tf-chips");
  tfContainer.innerHTML = TIMEFRAMES.map(tf =>
    `<button class="chip cyan ${tf.label === appState.tf ? "active" : ""}" data-tf="${escapeHtml(tf.label)}" type="button">${escapeHtml(tf.label)}</button>`
  ).join("");
  tfContainer.querySelectorAll("button").forEach(btn => {
    btn.addEventListener("click", () => {
      appState.tf = btn.dataset.tf;
      renderSelectors();
      loadTradingView();
    });
  });

  document.getElementById("active-pair-pill").textContent = `${appState.pair} • ${appState.tf}`;
}

function loadTradingView() {
  const pairObj = PAIRS.find(p => p.sym === appState.pair) || PAIRS[0];
  const tfObj = TIMEFRAMES.find(t => t.label === appState.tf) || TIMEFRAMES[1];
  const container = document.getElementById("tv_chart_container");
  container.innerHTML = "";
  if (typeof TradingView === "undefined") {
    container.innerHTML = `<div class="muted" style="padding:20px;">TradingView widget script unavailable offline.</div>`;
    return;
  }
  new TradingView.widget({
    autosize: true,
    symbol: pairObj.tv,
    interval: tfObj.tv,
    timezone: "Etc/UTC",
    theme: "dark",
    style: "1",
    locale: "en",
    backgroundColor: "#0B0E14",
    gridColor: "rgba(255, 255, 255, 0.06)",
    hide_top_toolbar: true,
    studies: ["MAExp@tv-basicstudies", "RSI@tv-basicstudies"],
    container_id: "tv_chart_container"
  });
}

function handleImageFile(file) {
  if (!file || !file.type.startsWith("image/")) return;
  appState.imageMime = file.type;
  const reader = new FileReader();
  reader.onload = () => {
    const dataUrl = String(reader.result || "");
    appState.imageBase64 = dataUrl.split(",")[1] || "";
    const preview = document.getElementById("chart-preview");
    preview.src = dataUrl;
    preview.classList.remove("hidden");
    document.getElementById("dropzone-label").textContent = file.name || "Chart screenshot ready";
  };
  reader.readAsDataURL(file);
}

async function analyzeChart() {
  const apiKey = localStorage.getItem(STORAGE_KEYS.GEMINI) || "";
  const statusEl = document.getElementById("ai-status");
  if (!appState.imageBase64) {
    statusEl.textContent = "Upload, drop, or paste (Ctrl+V) a chart screenshot first.";
    return;
  }
  if (!apiKey) {
    statusEl.textContent = "Add your Gemini API key in 'API Keys' to run AI Vision analysis.";
    toggleSettings(true);
    return;
  }

  statusEl.textContent = "Analyzing chart structure & SMC levels...";
  const prompt = `Analyze this ${appState.pair} (${appState.tf}) chart using Smart Money Concepts and Price Action. Return ONLY valid JSON with keys: pair, timeframe, bias (BULLISH|BEARISH|CONSOLIDATION), confidence (0-100), entryZone, stopLoss, tp1, tp2, riskReward, slPips (number), reasoning (array of concise strings), invalidation.`;

  try {
    const response = await fetch(
      `https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=${encodeURIComponent(apiKey)}`,
      {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          contents: [{
            parts: [
              { text: prompt },
              { inline_data: { mime_type: appState.imageMime, data: appState.imageBase64 } }
            ]
          }]
        })
      }
    );
    const payload = await response.json();
    if (!response.ok) {
      throw new Error(payload?.error?.message || `HTTP ${response.status}`);
    }
    const rawText = payload?.candidates?.[0]?.content?.parts?.[0]?.text || "";
    const jsonMatch = rawText.replace(/```json|```/g, "").match(/\{[\s\S]*\}/);
    if (!jsonMatch) throw new Error("No JSON object returned by Vision model.");
    const setup = JSON.parse(jsonMatch[0]);
    appState.lastSetup = setup;
    statusEl.textContent = "Structured trade plan ready.";
    renderSetupCard(setup);
  } catch (err) {
    statusEl.textContent = `Vision analysis failed: ${err.message || "Verify Gemini API key."}`;
  }
}

function renderSetupCard(setup) {
  const bias = String(setup.bias || "CONSOLIDATION").toUpperCase();
  const biasClass = bias === "BEARISH" ? "pill-red" : bias === "BULLISH" ? "pill-green" : "pill-gold";
  const pair = escapeHtml(setup.pair || appState.pair);
  const tf = escapeHtml(setup.timeframe || appState.tf);
  const reasoningItems = Array.isArray(setup.reasoning)
    ? setup.reasoning.map(r => `<li>${escapeHtml(r)}</li>`).join("")
    : "";

  const box = document.getElementById("ai-result");
  box.classList.remove("hidden");
  box.innerHTML = `
    <div class="stat-box">
      <div class="row-between">
        <strong>${pair} ${tf} (${escapeHtml(tradeTypeForTimeframe(setup.timeframe || appState.tf))})</strong>
        <span class="pill ${biasClass}">${escapeHtml(bias)} • ${escapeHtml(setup.confidence ?? 0)}%</span>
      </div>
      <div class="grid-2" style="margin-top: 10px;">
        <div><div class="stat-label">Entry Zone</div><div class="stat-val">${escapeHtml(setup.entryZone || "--")}</div></div>
        <div><div class="stat-label">Stop Loss (${escapeHtml(setup.slPips ?? "--")}p)</div><div class="stat-val" style="color:var(--red)">${escapeHtml(setup.stopLoss || "--")}</div></div>
        <div><div class="stat-label">TP1</div><div class="stat-val" style="color:var(--green)">${escapeHtml(setup.tp1 || "--")}</div></div>
        <div><div class="stat-label">TP2 • R:R ${escapeHtml(setup.riskReward || "--")}</div><div class="stat-val" style="color:var(--gold)">${escapeHtml(setup.tp2 || "--")}</div></div>
      </div>
      <ul class="muted" style="padding-left: 18px; margin: 10px 0;">${reasoningItems}</ul>
      <div class="muted"><strong>Invalidation:</strong> ${escapeHtml(setup.invalidation || "--")}</div>
      <div class="row" style="margin-top: 12px;">
        <button class="btn btn-cyan btn-sm" id="sync-calc-btn" type="button">Sync Risk Calc</button>
        <button class="btn btn-green btn-sm" id="save-setup-btn" type="button">Save to Journal &amp; Signal Monitor</button>
      </div>
    </div>
  `;
  document.getElementById("sync-calc-btn").addEventListener("click", syncSetupToCalc);
  document.getElementById("save-setup-btn").addEventListener("click", saveSetupToJournal);
}

function syncSetupToCalc() {
  const s = appState.lastSetup;
  if (!s) return;
  const pairSelect = document.getElementById("calc-pair");
  const candidate = String(s.pair || appState.pair).toUpperCase();
  if ([...pairSelect.options].some(o => o.value === candidate)) {
    pairSelect.value = candidate;
  }
  if (Number(s.slPips) > 0) {
    document.getElementById("calc-sl").value = Number(s.slPips);
  }
  recalcRisk();
  switchTab("calc");
}

function saveSetupToJournal() {
  const s = appState.lastSetup;
  if (!s) return;
  const now = Date.now();
  const pair = String(s.pair || appState.pair).toUpperCase();
  const tf = String(s.timeframe || appState.tf).toUpperCase();
  const tradeType = tradeTypeForTimeframe(tf);
  const bias = String(s.bias || "BULLISH").toUpperCase();
  const slPips = Number(s.slPips) || 25;

  appState.journal.unshift({
    id: "j_" + now,
    pair,
    timeframe: tf,
    tradeType,
    bias,
    entryZone: String(s.entryZone || ""),
    stopLoss: String(s.stopLoss || ""),
    tp1: String(s.tp1 || ""),
    tp2: String(s.tp2 || ""),
    status: "PENDING",
    rMultiple: 0,
    notes: ""
  });

  appState.signals.unshift({
    id: "sig_" + now,
    pair,
    timeframe: tf,
    tradeType,
    bias,
    entryZone: String(s.entryZone || ""),
    stopLoss: String(s.stopLoss || ""),
    tp1: String(s.tp1 || ""),
    tp2: String(s.tp2 || ""),
    slPips,
    outcome: "ACTIVE",
    isBreakevenProtected: false,
    createdAt: now,
    hitAt: 0,
    resultPips: 0,
    resultR: 0
  });

  persistState();
  switchTab("journal");
  monitorActiveSignalsWithAI("ai_setup_saved");
}

function saveManualSignal() {
  const now = Date.now();
  const pair = document.getElementById("sig-pair").value;
  const tf = document.getElementById("sig-tf").value;
  const bias = document.getElementById("sig-bias").value;
  const entryZone = document.getElementById("sig-entry").value.trim() || "Market";
  const stopLoss = document.getElementById("sig-sl").value.trim() || "--";
  const tp1 = document.getElementById("sig-tp1").value.trim() || "--";
  const tp2 = document.getElementById("sig-tp2").value.trim() || "--";
  const slPips = Number(document.getElementById("sig-sl-pips").value) || 25;

  appState.signals.unshift({
    id: "sig_" + now,
    pair,
    timeframe: tf,
    tradeType: tradeTypeForTimeframe(tf),
    bias,
    entryZone,
    stopLoss,
    tp1,
    tp2,
    slPips,
    outcome: "ACTIVE",
    isBreakevenProtected: false,
    createdAt: now,
    hitAt: 0,
    resultPips: 0,
    resultR: 0
  });
  persistState();
  document.getElementById("log-signal-form").classList.add("hidden");
  renderSignals();
  monitorActiveSignalsWithAI("manual_signal");
}

function getFinnhubSymbol(pair) {
  const clean = String(pair || "").trim().toUpperCase().replace(/[^A-Z0-9]/g, "");
  if (FINNHUB_SYMBOL_MAP[clean]) return FINNHUB_SYMBOL_MAP[clean];
  if (/^[A-Z]{6}$/.test(clean)) {
    return `OANDA:${clean.slice(0, 3)}_${clean.slice(3, 6)}`;
  }
  return clean;
}

function formatPriceForPair(pair, price) {
  if (!Number.isFinite(price)) return "--";
  const sym = String(pair || "").toUpperCase();
  if (sym.includes("JPY")) return price.toFixed(3);
  if (sym.includes("XAU") || sym.includes("US30") || sym.includes("NAS") || sym.includes("SPX")) {
    return price.toFixed(2);
  }
  return price.toFixed(5);
}

function parsePriceLevel(raw) {
  const text = String(raw ?? "").replace(/,/g, " ").trim();
  if (!text || text === "--") return null;
  const matches = text.match(/\d+(?:\.\d+)?/g);
  if (!matches || !matches.length) return null;
  const nums = matches.map(Number).filter(n => Number.isFinite(n) && n > 0);
  if (!nums.length) return null;
  if (nums.length >= 2 && /(?:-|–|—|\bto\b)/i.test(text)) {
    return (nums[0] + nums[1]) / 2;
  }
  return nums[0];
}

async function fetchFinnhubPriceForPair(pair, finnhubKey, ratesCache) {
  const clean = String(pair || "").trim().toUpperCase().replace(/[^A-Z0-9]/g, "");
  const finnhubSymbol = getFinnhubSymbol(clean);

  try {
    const quoteRes = await fetch(
      `https://finnhub.io/api/v1/quote?symbol=${encodeURIComponent(finnhubSymbol)}&token=${encodeURIComponent(finnhubKey)}`
    );
    if (quoteRes.status === 401 || quoteRes.status === 403) {
      throw new Error("Finnhub rejected API key or symbol quote permission.");
    }
    if (quoteRes.ok) {
      const q = await quoteRes.json();
      const current = Number(q?.c);
      if (Number.isFinite(current) && current > 0) {
        return {
          price: current,
          high: Number(q?.h) > 0 ? Number(q.h) : null,
          low: Number(q?.l) > 0 ? Number(q.l) : null,
          source: `Finnhub Quote (${finnhubSymbol})`
        };
      }
    }
  } catch (err) {
    if (err?.message?.includes("rejected API key")) throw err;
  }

  // Fallback to Finnhub Forex Rates API for FX & Metals when /quote is unavailable on free plans
  if (/^[A-Z]{6}$/.test(clean)) {
    const base = clean.slice(0, 3);
    const quote = clean.slice(3, 6);
    if (!ratesCache.data) {
      const ratesRes = await fetch(
        `https://finnhub.io/api/v1/forex/rates?base=USD&token=${encodeURIComponent(finnhubKey)}`
      );
      if (!ratesRes.ok) {
        throw new Error(`Finnhub rates HTTP ${ratesRes.status}`);
      }
      ratesCache.data = await ratesRes.json();
    }
    const quotes = ratesCache.data?.quote || {};
    const usdToBase = base === "USD" ? 1 : Number(quotes[base]);
    const usdToQuote = quote === "USD" ? 1 : Number(quotes[quote]);
    if (Number.isFinite(usdToBase) && usdToBase > 0 && Number.isFinite(usdToQuote) && usdToQuote > 0) {
      return {
        price: usdToQuote / usdToBase,
        high: null,
        low: null,
        source: "Finnhub FX Rates"
      };
    }
  }

  return null;
}

function evaluateSignalAgainstPrice(signal, currentPrice) {
  const bias = String(signal?.bias || "BULLISH").toUpperCase();
  const isBearish = bias.includes("BEAR") || bias.includes("SELL") || bias.includes("SHORT");
  const sl = parsePriceLevel(signal?.stopLoss);
  const tp1 = parsePriceLevel(signal?.tp1);
  const tp2 = parsePriceLevel(signal?.tp2);
  const entry = parsePriceLevel(signal?.entryZone);

  if (!Number.isFinite(currentPrice) || currentPrice <= 0) {
    return { status: "ACTIVE", outcome: "ACTIVE", flag: "", note: "Awaiting valid live market price." };
  }

  const fmtLive = formatPriceForPair(signal.pair, currentPrice);

  if (!isBearish) {
    if (tp2 !== null && currentPrice >= tp2) {
      return {
        status: "HIT_TP",
        outcome: "TP2_HIT",
        flag: "Hit TP",
        note: `Live ${fmtLive} reached TP2 (${formatPriceForPair(signal.pair, tp2)}).`
      };
    }
    if (tp1 !== null && currentPrice >= tp1) {
      return {
        status: "HIT_TP",
        outcome: "TP1_HIT",
        flag: "Hit TP",
        note: `Live ${fmtLive} reached TP1 (${formatPriceForPair(signal.pair, tp1)}).`
      };
    }
    if (sl !== null && currentPrice <= sl) {
      return {
        status: "HIT_SL",
        outcome: signal.isBreakevenProtected ? "BREAKEVEN_HIT" : "SL_HIT",
        flag: signal.isBreakevenProtected ? "Breakeven" : "Hit SL",
        note: `Live ${fmtLive} crossed Stop Loss (${formatPriceForPair(signal.pair, sl)}).`
      };
    }
  } else {
    if (tp2 !== null && currentPrice <= tp2) {
      return {
        status: "HIT_TP",
        outcome: "TP2_HIT",
        flag: "Hit TP",
        note: `Live ${fmtLive} reached TP2 (${formatPriceForPair(signal.pair, tp2)}).`
      };
    }
    if (tp1 !== null && currentPrice <= tp1) {
      return {
        status: "HIT_TP",
        outcome: "TP1_HIT",
        flag: "Hit TP",
        note: `Live ${fmtLive} reached TP1 (${formatPriceForPair(signal.pair, tp1)}).`
      };
    }
    if (sl !== null && currentPrice >= sl) {
      return {
        status: "HIT_SL",
        outcome: signal.isBreakevenProtected ? "BREAKEVEN_HIT" : "SL_HIT",
        flag: signal.isBreakevenProtected ? "Breakeven" : "Hit SL",
        note: `Live ${fmtLive} crossed Stop Loss (${formatPriceForPair(signal.pair, sl)}).`
      };
    }
  }

  if (tp1 !== null && sl !== null && entry !== null) {
    const distToTp = Math.abs(tp1 - currentPrice);
    const distToSl = Math.abs(currentPrice - sl);
    return {
      status: "ACTIVE",
      outcome: "ACTIVE",
      flag: "",
      note: `Live ${fmtLive} • ${formatPriceForPair(signal.pair, distToTp)} to TP1 / ${formatPriceForPair(signal.pair, distToSl)} from SL.`
    };
  }

  return {
    status: "ACTIVE",
    outcome: "ACTIVE",
    flag: "",
    note: `Live ${fmtLive} • Monitoring TP/SL levels.`
  };
}

async function runAiSignalEvaluation(signal, currentPrice, deterministicEval, geminiKey) {
  if (!geminiKey) return deterministicEval;

  const prompt = [
    "You are an institutional trade-execution monitor.",
    `Evaluate whether the saved ${signal.pair} (${signal.bias}) signal has hit Take Profit or Stop Loss based on the live Finnhub market price.`,
    `Stored levels -> Entry: "${signal.entryZone}", SL: "${signal.stopLoss}", TP1: "${signal.tp1}", TP2: "${signal.tp2}", BreakevenProtected: ${Boolean(signal.isBreakevenProtected)}.`,
    `Current Finnhub price: ${currentPrice}.`,
    `Deterministic boundary check: ${deterministicEval.status} (${deterministicEval.note}).`,
    "Return ONLY valid JSON: {\"status\":\"HIT_TP|HIT_SL|ACTIVE\",\"hitLevel\":\"TP2|TP1|SL|NONE\",\"reason\":\"concise 1-sentence explanation\"}."
  ].join("\n");

  try {
    const res = await fetch(
      `https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=${encodeURIComponent(geminiKey)}`,
      {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          contents: [{ parts: [{ text: prompt }] }],
          generationConfig: { temperature: 0.1 }
        })
      }
    );
    if (!res.ok) return deterministicEval;
    const payload = await res.json();
    const raw = payload?.candidates?.[0]?.content?.parts?.[0]?.text || "";
    const match = raw.replace(/```json|```/g, "").match(/\{[\s\S]*\}/);
    if (!match) return deterministicEval;
    const parsed = JSON.parse(match[0]);
    const aiStatus = String(parsed.status || "").toUpperCase();
    const aiReason = String(parsed.reason || "").trim();

    // Trust deterministic price breach first if already triggered; let AI resolve ambiguous text zones too.
    if (deterministicEval.status !== "ACTIVE") {
      return {
        ...deterministicEval,
        note: aiReason ? `AI: ${aiReason}` : deterministicEval.note
      };
    }

    if (aiStatus === "HIT_TP") {
      const hitLevel = String(parsed.hitLevel || "TP1").toUpperCase();
      return {
        status: "HIT_TP",
        outcome: hitLevel === "TP2" ? "TP2_HIT" : "TP1_HIT",
        flag: "Hit TP",
        note: aiReason ? `AI: ${aiReason}` : deterministicEval.note
      };
    }
    if (aiStatus === "HIT_SL") {
      return {
        status: "HIT_SL",
        outcome: signal.isBreakevenProtected ? "BREAKEVEN_HIT" : "SL_HIT",
        flag: signal.isBreakevenProtected ? "Breakeven" : "Hit SL",
        note: aiReason ? `AI: ${aiReason}` : deterministicEval.note
      };
    }
    return {
      ...deterministicEval,
      note: aiReason ? `AI: ${aiReason}` : deterministicEval.note
    };
  } catch {
    return deterministicEval;
  }
}

async function monitorActiveSignalsWithAI(triggerSource = "auto") {
  if (appState.isMonitoringSignals) return;

  const activeSignals = appState.signals.filter(s => s.outcome === "ACTIVE");
  if (!activeSignals.length) {
    appState.aiMonitorStatus = "No active signals to monitor.";
    renderSignals();
    return;
  }

  const finnhubKey = localStorage.getItem(STORAGE_KEYS.FINNHUB) || "";
  if (!finnhubKey) {
    appState.aiMonitorStatus = "Add your Finnhub API key under 'API Keys' to monitor live prices against TP/SL.";
    renderSignals();
    return;
  }

  const geminiKey = localStorage.getItem(STORAGE_KEYS.GEMINI) || "";
  appState.isMonitoringSignals = true;
  appState.aiMonitorStatus = triggerSource === "manual"
    ? "Checking Finnhub live prices & AI TP/SL status..."
    : "Syncing live Finnhub prices for active signals...";
  renderSignals();

  const ratesCache = { data: null };
  const priceCache = {};
  let checkedCount = 0;
  let newHits = 0;
  let fetchError = "";

  try {
    for (const sig of activeSignals) {
      if (!(sig.pair in priceCache)) {
        try {
          priceCache[sig.pair] = await fetchFinnhubPriceForPair(sig.pair, finnhubKey, ratesCache);
        } catch (err) {
          priceCache[sig.pair] = null;
          fetchError = err?.message || "Finnhub quote request failed.";
        }
      }

      const quote = priceCache[sig.pair];
      if (!quote || !Number.isFinite(quote.price)) continue;
      checkedCount++;

      const deterministicEval = evaluateSignalAgainstPrice(sig, quote.price);
      const finalEval = await runAiSignalEvaluation(sig, quote.price, deterministicEval, geminiKey);

      sig.lastMarketPrice = quote.price;
      sig.lastPriceSource = quote.source;
      sig.aiCheckedAt = Date.now();
      sig.aiNote = finalEval.note;

      if (finalEval.status === "HIT_TP") {
        sig.aiFlag = "Hit TP";
        sig.outcome = finalEval.outcome;
        sig.hitAt = Date.now();
        const baseSl = Number(sig.slPips) || 25;
        const rMult = finalEval.outcome === "TP2_HIT" ? 2.5 : 1.5;
        sig.resultR = rMult;
        sig.resultPips = Number((baseSl * rMult).toFixed(1));
        newHits++;
      } else if (finalEval.status === "HIT_SL") {
        sig.aiFlag = finalEval.outcome === "BREAKEVEN_HIT" ? "Breakeven" : "Hit SL";
        sig.outcome = finalEval.outcome;
        sig.hitAt = Date.now();
        const baseSl = Number(sig.slPips) || 25;
        sig.resultR = finalEval.outcome === "BREAKEVEN_HIT" ? 0 : -1.0;
        sig.resultPips = finalEval.outcome === "BREAKEVEN_HIT" ? 0 : -baseSl;
        newHits++;
      } else {
        sig.aiFlag = "";
      }
    }

    appState.aiMonitorLastCheckedAt = Date.now();
    if (fetchError && checkedCount === 0) {
      appState.aiMonitorStatus = `Finnhub price check failed: ${fetchError}`;
    } else if (checkedCount === 0) {
      appState.aiMonitorStatus = "Could not retrieve Finnhub quotes for active signal pairs.";
    } else {
      const timeLabel = new Date(appState.aiMonitorLastCheckedAt).toLocaleTimeString();
      const modeLabel = geminiKey ? "Finnhub + Gemini AI" : "Finnhub AI Monitor";
      appState.aiMonitorStatus = newHits > 0
        ? `${modeLabel}: Flagged ${newHits} TP/SL hit${newHits > 1 ? "s" : ""} at ${timeLabel}.`
        : `${modeLabel}: Verified ${checkedCount} active signal${checkedCount > 1 ? "s" : ""} at ${timeLabel}.`;
    }

    persistState();
  } finally {
    appState.isMonitoringSignals = false;
    renderSignals();
    renderJournalAndHistory();
  }
}

function moveSignalToBreakeven(id) {
  const sig = appState.signals.find(s => s.id === id);
  if (!sig) return;
  sig.stopLoss = sig.entryZone || sig.stopLoss;
  sig.isBreakevenProtected = true;
  persistState();
  renderSignals();
}

function updateSignalOutcome(id, outcome) {
  const sig = appState.signals.find(s => s.id === id);
  if (!sig) return;
  sig.outcome = outcome;
  sig.aiFlag = (outcome === "TP1_HIT" || outcome === "TP2_HIT")
    ? "Hit TP"
    : outcome === "SL_HIT"
      ? "Hit SL"
      : outcome === "BREAKEVEN_HIT"
        ? "Breakeven"
        : "";
  sig.hitAt = outcome === "ACTIVE" ? 0 : Date.now();
  const baseSl = Number(sig.slPips) || 25;
  if (outcome === "TP1_HIT") {
    sig.resultR = 1.5;
    sig.resultPips = Number((baseSl * 1.5).toFixed(1));
  } else if (outcome === "TP2_HIT") {
    sig.resultR = 2.5;
    sig.resultPips = Number((baseSl * 2.5).toFixed(1));
  } else if (outcome === "SL_HIT") {
    sig.resultR = -1.0;
    sig.resultPips = -baseSl;
  } else if (outcome === "BREAKEVEN_HIT") {
    sig.resultR = 0;
    sig.resultPips = 0;
  } else if (outcome === "CLOSED_EARLY") {
    sig.resultR = 0.5;
    sig.resultPips = Number((baseSl * 0.5).toFixed(1));
  } else {
    sig.resultR = 0;
    sig.resultPips = 0;
  }
  persistState();
  renderSignals();
  renderJournalAndHistory();
}

function getSignalVisualFlag(sig) {
  if (sig.aiFlag === "Hit TP" || sig.outcome === "TP1_HIT" || sig.outcome === "TP2_HIT") {
    return {
      label: "Hit TP",
      pillClass: "pill-green",
      borderColor: "rgba(0, 230, 118, 0.55)",
      bgTint: "linear-gradient(135deg, rgba(0, 230, 118, 0.10), var(--bg))"
    };
  }
  if (sig.aiFlag === "Hit SL" || sig.outcome === "SL_HIT") {
    return {
      label: "Hit SL",
      pillClass: "pill-red",
      borderColor: "rgba(255, 82, 82, 0.55)",
      bgTint: "linear-gradient(135deg, rgba(255, 82, 82, 0.10), var(--bg))"
    };
  }
  if (sig.outcome === "BREAKEVEN_HIT") {
    return { label: "Breakeven", pillClass: "pill-gold", borderColor: "var(--border)", bgTint: "var(--bg)" };
  }
  if (sig.outcome === "CLOSED_EARLY") {
    return { label: "Closed Early", pillClass: "pill-gold", borderColor: "var(--border)", bgTint: "var(--bg)" };
  }
  return { label: "ACTIVE", pillClass: "pill-cyan", borderColor: "var(--border)", bgTint: "var(--bg)" };
}

function renderSignals() {
  const container = document.getElementById("active-signals-list");
  const activeCount = appState.signals.filter(s => s.outcome === "ACTIVE").length;
  const hitTpCount = appState.signals.filter(s => s.aiFlag === "Hit TP" || s.outcome === "TP1_HIT" || s.outcome === "TP2_HIT").length;
  const hitSlCount = appState.signals.filter(s => s.aiFlag === "Hit SL" || s.outcome === "SL_HIT").length;

  const monitorBarHtml = `
    <div id="ai-signal-monitor-bar" class="stat-box" style="margin-bottom: 10px; border-color: rgba(0, 229, 255, 0.35);">
      <div class="row-between">
        <div>
          <strong style="font-size: 13px; color: var(--cyan);">AI TP/SL Price Monitor (Finnhub)</strong>
          <div class="muted">${escapeHtml(appState.aiMonitorStatus)}</div>
        </div>
        <button class="btn btn-cyan btn-sm" id="run-ai-signal-monitor-btn" type="button" ${appState.isMonitoringSignals ? "disabled" : ""}>
          ${appState.isMonitoringSignals ? "Checking..." : "AI Price Check"}
        </button>
      </div>
      <div class="row" style="margin-top: 8px;">
        <span class="pill pill-cyan">Active: ${activeCount}</span>
        <span class="pill pill-green">Hit TP: ${hitTpCount}</span>
        <span class="pill pill-red">Hit SL: ${hitSlCount}</span>
      </div>
    </div>
  `;

  if (!appState.signals.length) {
    container.innerHTML = monitorBarHtml + `<p class="muted">No signals logged yet. Tap '+ Log Signal' or save an AI Chart setup.</p>`;
    document.getElementById("run-ai-signal-monitor-btn")?.addEventListener("click", () => monitorActiveSignalsWithAI("manual"));
    return;
  }

  container.innerHTML = monitorBarHtml + appState.signals.map(sig => {
    const isActive = sig.outcome === "ACTIVE";
    const visual = getSignalVisualFlag(sig);
    const livePriceHtml = Number.isFinite(Number(sig.lastMarketPrice))
      ? `<span class="pill pill-muted">Live: ${escapeHtml(formatPriceForPair(sig.pair, Number(sig.lastMarketPrice)))}</span>`
      : "";
    const aiNoteHtml = sig.aiNote
      ? `<div class="muted" style="margin-bottom: 8px; color: var(--text); font-size: 11px;">${escapeHtml(sig.aiNote)}</div>`
      : "";

    return `
      <div class="stat-box" style="margin-bottom: 10px; border-color: ${visual.borderColor}; background: ${visual.bgTint};">
        <div class="row-between">
          <strong>${escapeHtml(sig.pair)} ${escapeHtml(sig.timeframe)} • ${escapeHtml(sig.tradeType)} (${escapeHtml(sig.bias)})</strong>
          <div class="row">
            ${livePriceHtml}
            <span class="pill ${visual.pillClass}">${escapeHtml(visual.label)}</span>
          </div>
        </div>
        <div class="muted" style="margin: 4px 0 6px;">
          Entry ${escapeHtml(sig.entryZone)} • SL ${escapeHtml(sig.stopLoss)} • TP1 ${escapeHtml(sig.tp1)} • TP2 ${escapeHtml(sig.tp2)}
          ${sig.isBreakevenProtected ? " • BE Protected" : ""}
        </div>
        ${aiNoteHtml}
        <div class="row">
          ${isActive ? `<button class="btn btn-success-ghost btn-sm" data-action="be-protect" data-id="${escapeHtml(sig.id)}" type="button">Move SL to BE</button>` : ""}
          <button class="btn btn-ghost btn-sm" data-action="outcome" data-outcome="TP1_HIT" data-id="${escapeHtml(sig.id)}" type="button">TP1 Hit</button>
          <button class="btn btn-ghost btn-sm" data-action="outcome" data-outcome="TP2_HIT" data-id="${escapeHtml(sig.id)}" type="button">TP2 Hit</button>
          <button class="btn btn-danger-ghost btn-sm" data-action="outcome" data-outcome="SL_HIT" data-id="${escapeHtml(sig.id)}" type="button">SL Hit</button>
          <button class="btn btn-ghost btn-sm" data-action="outcome" data-outcome="BREAKEVEN_HIT" data-id="${escapeHtml(sig.id)}" type="button">Breakeven</button>
          <button class="btn btn-ghost btn-sm" data-action="outcome" data-outcome="CLOSED_EARLY" data-id="${escapeHtml(sig.id)}" type="button">Close Early</button>
        </div>
      </div>
    `;
  }).join("");

  document.getElementById("run-ai-signal-monitor-btn")?.addEventListener("click", () => monitorActiveSignalsWithAI("manual"));
  container.querySelectorAll("button[data-action]").forEach(btn => {
    btn.addEventListener("click", () => {
      if (btn.dataset.action === "be-protect") moveSignalToBreakeven(btn.dataset.id);
      else updateSignalOutcome(btn.dataset.id, btn.dataset.outcome);
    });
  });
}

function classifyClosedSignal(sig) {
  if (sig.outcome === "TP1_HIT") return { label: "Win", tp1: "Hit", tp2: "Not Hit" };
  if (sig.outcome === "TP2_HIT") return { label: "Win", tp1: "Hit", tp2: "Hit" };
  if (sig.outcome === "SL_HIT") return { label: "Loss", tp1: "Missed", tp2: "Missed" };
  if (sig.outcome === "BREAKEVEN_HIT") return { label: "Breakeven", tp1: "Not Hit", tp2: "Not Hit" };
  if (sig.outcome === "CLOSED_EARLY") {
    const label = Math.abs(sig.resultR) < 0.05 && Math.abs(sig.resultPips) < 0.5
      ? "Breakeven"
      : (sig.resultR > 0 || sig.resultPips > 0 ? "Win" : "Loss");
    return { label, tp1: "Not Hit", tp2: "Not Hit" };
  }
  return null;
}

function renderJournalAndHistory() {
  const closedJournal = appState.journal.filter(j => j.status !== "PENDING");
  const journalWins = closedJournal.filter(j => j.status === "WIN").length;
  const winRate = closedJournal.length ? ((journalWins / closedJournal.length) * 100).toFixed(0) : "0";
  const netR = closedJournal.reduce((acc, item) => acc + (Number(item.rMultiple) || 0), 0);
  const pairTotals = {};
  closedJournal.forEach(item => {
    pairTotals[item.pair] = (pairTotals[item.pair] || 0) + (Number(item.rMultiple) || 0);
  });
  const bestPair = Object.entries(pairTotals).sort((a, b) => b[1] - a[1])[0]?.[0] || "--";

  document.getElementById("journal-stats").innerHTML = `
    <div class="stat-box"><div class="stat-label">Win Rate</div><div class="stat-val" style="color:var(--green)">${escapeHtml(winRate)}%</div></div>
    <div class="stat-box"><div class="stat-label">Net R-Multiple</div><div class="stat-val" style="color:${netR >= 0 ? "var(--green)" : "var(--red)"}">${netR >= 0 ? "+" : ""}${netR.toFixed(1)}R</div></div>
    <div class="stat-box"><div class="stat-label">Best Pair</div><div class="stat-val" style="color:var(--gold)">${escapeHtml(bestPair)}</div></div>
    <div class="stat-box"><div class="stat-label">Journal Entries</div><div class="stat-val" style="color:var(--cyan)">${appState.journal.length}</div></div>
  `;

  const closedSignals = appState.signals
    .filter(s => s.outcome !== "ACTIVE")
    .sort((a, b) => Math.max(b.hitAt, b.createdAt) - Math.max(a.hitAt, a.createdAt))
    .map(sig => ({ sig, cls: classifyClosedSignal(sig) }));

  const winCount = closedSignals.filter(x => x.cls.label === "Win").length;
  const lossCount = closedSignals.filter(x => x.cls.label === "Loss").length;
  const beCount = closedSignals.filter(x => x.cls.label === "Breakeven").length;

  document.getElementById("trade-history-heading").textContent = `Trade History (${closedSignals.length})`;
  document.getElementById("trade-history-sub").textContent =
    `Closed Signals • Win ${winCount} / Loss ${lossCount} / Breakeven ${beCount}`;

  const filters = [
    { key: "ALL", label: `All (${closedSignals.length})`, cls: "cyan" },
    { key: "Win", label: `Win (${winCount})`, cls: "green" },
    { key: "Loss", label: `Loss (${lossCount})`, cls: "red" },
    { key: "Breakeven", label: `Breakeven (${beCount})`, cls: "" }
  ];
  const filterRow = document.getElementById("history-filters");
  filterRow.innerHTML = filters.map(f =>
    `<button class="chip ${f.cls} ${appState.historyFilter === f.key ? "active" : ""}" data-filter="${f.key}" type="button">${escapeHtml(f.label)}</button>`
  ).join("");
  filterRow.querySelectorAll("button").forEach(btn => {
    btn.addEventListener("click", () => {
      appState.historyFilter = btn.dataset.filter;
      renderJournalAndHistory();
    });
  });

  const shown = appState.historyFilter === "ALL"
    ? closedSignals
    : closedSignals.filter(x => x.cls.label === appState.historyFilter);

  const historyEl = document.getElementById("trade-history-list");
  const tpClass = status => status === "Hit" ? "pill-green" : status === "Missed" ? "pill-red" : "pill-muted";

  historyEl.innerHTML = shown.length ? shown.map(({ sig, cls }) => {
    const badgeCls = cls.label === "Win" ? "pill-green" : cls.label === "Loss" ? "pill-red" : "pill-gold";
    return `
      <div class="stat-box" style="margin-bottom: 10px;">
        <div class="row-between">
          <strong>${escapeHtml(sig.pair)} ${escapeHtml(sig.timeframe)} • ${escapeHtml(sig.tradeType)} (${escapeHtml(sig.bias)})</strong>
          <span class="pill ${badgeCls}">${escapeHtml(cls.label)}</span>
        </div>
        <div class="muted" style="margin: 4px 0;">
          Opened: ${escapeHtml(new Date(sig.createdAt).toLocaleString())}
          ${sig.hitAt ? ` • Hit: ${escapeHtml(new Date(sig.hitAt).toLocaleString())}` : ""}
        </div>
        <div style="font-size: 12px; font-weight: 700; margin-bottom: 8px;">
          ${sig.resultPips >= 0 ? "+" : ""}${escapeHtml(sig.resultPips)} pips • ${sig.resultR >= 0 ? "+" : ""}${escapeHtml(sig.resultR)}R
        </div>
        <div class="grid-2">
          <div class="stat-box" style="padding: 8px;">
            <div class="row-between">
              <span style="color:var(--gold); font-size:11px; font-weight:800;">TP1</span>
              <span class="pill ${tpClass(cls.tp1)}">${escapeHtml(cls.tp1)}</span>
            </div>
            <div class="muted" style="margin-top: 4px;">${escapeHtml(sig.tp1 || "--")}</div>
          </div>
          <div class="stat-box" style="padding: 8px;">
            <div class="row-between">
              <span style="color:var(--gold); font-size:11px; font-weight:800;">TP2</span>
              <span class="pill ${tpClass(cls.tp2)}">${escapeHtml(cls.tp2)}</span>
            </div>
            <div class="muted" style="margin-top: 4px;">${escapeHtml(sig.tp2 || "--")}</div>
          </div>
        </div>
      </div>
    `;
  }).join("") : `<p class="muted">No closed signals match this filter yet.</p>`;

  document.getElementById("journal-heading").textContent = `AI Trade Journal (${appState.journal.length})`;
  const journalEl = document.getElementById("journal-list");
  journalEl.innerHTML = appState.journal.length ? appState.journal.map(entry => `
    <div class="stat-box" style="margin-bottom: 10px;">
      <div class="row-between">
        <strong>${escapeHtml(entry.pair)} ${escapeHtml(entry.timeframe)} (${escapeHtml(entry.bias)})</strong>
        <span class="pill pill-cyan">${escapeHtml(entry.status)} (${entry.rMultiple >= 0 ? "+" : ""}${escapeHtml(entry.rMultiple)}R)</span>
      </div>
      <div class="muted" style="margin: 4px 0 8px;">
        Entry ${escapeHtml(entry.entryZone)} • SL ${escapeHtml(entry.stopLoss)} • TP1 ${escapeHtml(entry.tp1)}
      </div>
      <div class="row">
        <button class="btn btn-success-ghost btn-sm" data-jid="${escapeHtml(entry.id)}" data-status="WIN" data-r="2.5" type="button">Mark Win</button>
        <button class="btn btn-danger-ghost btn-sm" data-jid="${escapeHtml(entry.id)}" data-status="LOSS" data-r="-1.0" type="button">Mark Loss</button>
        <button class="btn btn-ghost btn-sm" data-jid="${escapeHtml(entry.id)}" data-status="BREAKEVEN" data-r="0" type="button">Mark Breakeven</button>
      </div>
    </div>
  `).join("") : `<p class="muted">No trades logged yet. Run an AI chart analysis and save a setup.</p>`;

  journalEl.querySelectorAll("button[data-jid]").forEach(btn => {
    btn.addEventListener("click", () => {
      const target = appState.journal.find(j => j.id === btn.dataset.jid);
      if (target) {
        target.status = btn.dataset.status;
        target.rMultiple = Number(btn.dataset.r);
        persistState();
        renderJournalAndHistory();
      }
    });
  });
}

function exportCsv() {
  const headers = ["Pair", "Timeframe", "TradeType", "Bias", "Outcome", "TP1Status", "TP2Status", "ResultPips", "ResultR"];
  const rows = [headers];
  appState.signals.forEach(sig => {
    const cls = classifyClosedSignal(sig) || { label: "Active", tp1: "Pending", tp2: "Pending" };
    rows.push([
      sig.pair, sig.timeframe, sig.tradeType, sig.bias,
      cls.label, cls.tp1, cls.tp2, sig.resultPips, sig.resultR
    ]);
  });
  const csv = rows.map(r => r.map(v => `"${String(v).replace(/"/g, '""')}"`).join(",")).join("\n");
  const blob = new Blob([csv], { type: "text/csv;charset=utf-8" });
  const link = document.createElement("a");
  link.href = URL.createObjectURL(blob);
  link.download = "fx-vision-trade-history.csv";
  link.click();
}

function updateSessions() {
  const now = new Date();
  const minsUtc = now.getUTCHours() * 60 + now.getUTCMinutes();
  document.getElementById("utc-clock-pill").textContent =
    `${String(now.getUTCHours()).padStart(2, "0")}:${String(now.getUTCMinutes()).padStart(2, "0")} UTC`;

  const sessions = [
    { name: "Asian", start: 0, end: 540, kzStart: 60, kzEnd: 240 },
    { name: "London", start: 480, end: 1020, kzStart: 480, kzEnd: 660 },
    { name: "New York", start: 780, end: 1320, kzStart: 780, kzEnd: 960 }
  ];

  document.getElementById("session-grid").innerHTML = sessions.map(s => {
    const open = minsUtc >= s.start && minsUtc < s.end;
    const killzone = minsUtc >= s.kzStart && minsUtc < s.kzEnd;
    const target = open ? s.end : (minsUtc < s.start ? s.start : s.start + 1440);
    const diff = target - minsUtc;
    const h = Math.floor(diff / 60);
    const m = diff % 60;
    const stateLabel = killzone ? "KILLZONE" : (open ? "OPEN" : "CLOSED");
    const color = killzone ? "var(--gold)" : (open ? "var(--green)" : "var(--muted)");
    return `
      <div class="stat-box">
        <div style="font-weight:800; font-size:14px;">${escapeHtml(s.name)}</div>
        <div style="font-size:11px; font-weight:800; color:${color}; margin:3px 0;">${stateLabel}</div>
        <div class="muted">${open ? "Closes" : "Opens"} in ${h}h ${m}m</div>
      </div>
    `;
  }).join("");
}

async function fetchRealNews() {
  const key = localStorage.getItem(STORAGE_KEYS.FINNHUB) || "";
  const statusEl = document.getElementById("news-status");
  const listEl = document.getElementById("news-list");
  const bannerEl = document.getElementById("volatility-banner");

  if (!key) {
    statusEl.textContent = "Add your Finnhub API key under 'API Keys' to load real forex news & high-impact warnings.";
    bannerEl.classList.add("hidden");
    listEl.innerHTML = "";
    return;
  }

  statusEl.textContent = "Loading live forex headlines from Finnhub...";
  try {
    const res = await fetch(`https://finnhub.io/api/v1/news?category=forex&token=${encodeURIComponent(key)}`);
    const items = await res.json();
    if (!res.ok || !Array.isArray(items)) {
      throw new Error(items?.error || `HTTP ${res.status}`);
    }
    statusEl.textContent = `Loaded ${items.length} real-time forex headlines from Finnhub.`;

    const nowSec = Date.now() / 1000;
    const redEvent = items.find(i =>
      /(NFP|Non-?Farm|CPI|FOMC|Interest Rate|Federal Reserve|ECB|BOE|BOJ)/i.test(i.headline || "") &&
      Math.abs(nowSec - (Number(i.datetime) || 0)) <= 1800
    );

    if (redEvent) {
      bannerEl.classList.remove("hidden");
      bannerEl.innerHTML = `<strong>VOLATILITY LOCKOUT GUARD:</strong> ${escapeHtml(redEvent.headline)} — avoid tight scalps around high-impact release.`;
    } else {
      bannerEl.classList.add("hidden");
    }

    listEl.innerHTML = items.slice(0, 18).map(item => {
      const link = safeHttpUrl(item.url);
      const isHighImpact = /(NFP|CPI|FOMC|Rate|GDP|PMI|Central Bank|Fed)/i.test(item.headline || "");
      return `
        <div class="stat-box" style="margin-bottom: 10px;">
          <div class="row-between">
            <span class="pill ${isHighImpact ? "pill-red" : "pill-cyan"}">${isHighImpact ? "HIGH IMPACT" : "FOREX NEWS"}</span>
            <span class="muted">${escapeHtml(new Date((Number(item.datetime) || 0) * 1000).toLocaleString())}</span>
          </div>
          <div style="font-weight:700; font-size:13px; margin-top:6px;">${escapeHtml(item.headline)}</div>
          <p class="muted">${escapeHtml((item.summary || "").slice(0, 220))}</p>
          <div class="row-between" style="margin-top:6px;">
            <span class="muted">${escapeHtml(item.source || "Finnhub")}</span>
            ${link ? `<a class="news-link" href="${escapeHtml(link)}" target="_blank" rel="noopener noreferrer">Read Source</a>` : ""}
          </div>
        </div>
      `;
    }).join("");
  } catch (err) {
    statusEl.textContent = `Finnhub fetch failed: ${err.message || "Check your Finnhub key."}`;
  }
}

function recalcRisk() {
  const balance = Math.max(0, Number(document.getElementById("calc-balance").value) || 0);
  const riskPct = Math.max(0.05, Number(document.getElementById("calc-risk").value) || 1);
  const pairSym = document.getElementById("calc-pair").value;
  const slPips = Math.max(0.5, Number(document.getElementById("calc-sl").value) || 25);
  const tp1Pips = Math.max(0, Number(document.getElementById("calc-tp1").value) || 0);
  const tp2Pips = Math.max(0, Number(document.getElementById("calc-tp2").value) || 0);
  const pipUsd = (PAIRS.find(p => p.sym === pairSym) || PAIRS[0]).pipUsd;

  const riskUsd = balance * (riskPct / 100);
  const stdLots = riskUsd / (slPips * pipUsd);
  const tp1Profit = stdLots * tp1Pips * pipUsd;
  const tp2Profit = stdLots * tp2Pips * pipUsd;

  document.getElementById("prop-guard").classList.toggle("hidden", riskPct <= 4.0);
  document.getElementById("calc-outputs").innerHTML = `
    <div class="stat-box"><div class="stat-label">Standard Lots</div><div class="stat-val" style="color:var(--gold)">${stdLots.toFixed(2)}</div></div>
    <div class="stat-box"><div class="stat-label">Mini / Micro</div><div class="stat-val">${(stdLots * 10).toFixed(1)} / ${(stdLots * 100).toFixed(0)}</div></div>
    <div class="stat-box"><div class="stat-label">USD Risk</div><div class="stat-val" style="color:var(--red)">$${riskUsd.toFixed(2)}</div></div>
    <div class="stat-box"><div class="stat-label">TP1 Profit</div><div class="stat-val" style="color:var(--green)">+$${tp1Profit.toFixed(2)}</div></div>
    <div class="stat-box"><div class="stat-label">TP2 Profit</div><div class="stat-val" style="color:var(--green)">+$${tp2Profit.toFixed(2)}</div></div>
    <div class="stat-box"><div class="stat-label">R:R Ratio</div><div class="stat-val" style="color:var(--cyan)">1:${(tp2Pips / slPips).toFixed(1)}</div></div>
  `;
}

function wireEvents() {
  document.querySelectorAll(".nav-btn, .top-nav-btn").forEach(btn => {
    btn.addEventListener("click", () => switchTab(btn.dataset.tab));
  });
  document.getElementById("toggle-settings-btn").addEventListener("click", () => toggleSettings());
  document.getElementById("save-keys-btn").addEventListener("click", saveKeys);
  document.getElementById("clear-keys-btn").addEventListener("click", clearKeys);

  const dropzone = document.getElementById("dropzone");
  const fileInput = document.getElementById("chart-file");
  dropzone.addEventListener("click", () => fileInput.click());
  dropzone.addEventListener("dragover", e => {
    e.preventDefault();
    dropzone.classList.add("drag-over");
  });
  dropzone.addEventListener("dragleave", () => dropzone.classList.remove("drag-over"));
  dropzone.addEventListener("drop", e => {
    e.preventDefault();
    dropzone.classList.remove("drag-over");
    handleImageFile(e.dataTransfer?.files?.[0]);
  });
  fileInput.addEventListener("change", () => handleImageFile(fileInput.files?.[0]));
  document.addEventListener("paste", e => {
    const imgItem = [...(e.clipboardData?.items || [])].find(i => i.type.startsWith("image/"));
    if (imgItem) handleImageFile(imgItem.getAsFile());
  });

  document.getElementById("analyze-btn").addEventListener("click", analyzeChart);
  document.getElementById("open-log-signal-btn").addEventListener("click", () => {
    document.getElementById("log-signal-form").classList.remove("hidden");
  });
  document.getElementById("cancel-log-signal-btn").addEventListener("click", () => {
    document.getElementById("log-signal-form").classList.add("hidden");
  });
  document.getElementById("save-log-signal-btn").addEventListener("click", saveManualSignal);
  document.getElementById("refresh-news-btn").addEventListener("click", fetchRealNews);
  document.getElementById("export-csv-btn").addEventListener("click", exportCsv);

  ["calc-balance", "calc-risk", "calc-pair", "calc-sl", "calc-tp1", "calc-tp2"].forEach(id => {
    document.getElementById(id).addEventListener("input", recalcRisk);
    document.getElementById(id).addEventListener("change", recalcRisk);
  });

  document.querySelectorAll(".risk-preset").forEach(btn => {
    btn.addEventListener("click", () => {
      document.getElementById("calc-risk").value = btn.dataset.risk;
      document.querySelectorAll(".risk-preset").forEach(b => b.classList.remove("active"));
      btn.classList.add("active");
      recalcRisk();
    });
  });
}

wireEvents();
renderSelectors();
loadTradingView();
updateSessions();
setInterval(updateSessions, 30000);
setInterval(() => monitorActiveSignalsWithAI("interval"), 30000);
recalcRisk();
renderSignals();
renderJournalAndHistory();
fetchRealNews();
monitorActiveSignalsWithAI("startup");
