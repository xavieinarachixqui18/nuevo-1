// URL de la API centralizada (igual que ApiConfig.kt en Android)
const API_URL =
  "https://script.google.com/macros/s/AKfycbz7esFGdmdXYuX2IlCacg7lCxVwHKkVHQQdMtIFj61VLfVz7W0FZIRC_bgDAdMHwmx7/exec";
const QUERETARO_TIMEZONE = "America/Mexico_City";
const QUERETARO_TIME_API_URL =
  "https://timeapi.io/api/time/current/zone?timeZone=America/Mexico_City";

const STORAGE_KEY = "status_prototipos_prefs_v1";
const CACHE_KEY = "status_prototipos_cache_v1";

const MONTH_MAP = {
  EN: { code: "EN", name: "Enero", order: 1 },
  FB: { code: "FB", name: "Febrero", order: 2 },
  MZ: { code: "MZ", name: "Marzo", order: 3 },
  AB: { code: "AB", name: "Abril", order: 4 },
  MY: { code: "MY", name: "Mayo", order: 5 },
  JN: { code: "JN", name: "Junio", order: 6 },
  JL: { code: "JL", name: "Julio", order: 7 },
  AG: { code: "AG", name: "Agosto", order: 8 },
  SP: { code: "SP", name: "Septiembre", order: 9 },
  OCT: { code: "OCT", name: "Octubre", order: 10 },
  NV: { code: "NV", name: "Noviembre", order: 11 },
  DC: { code: "DC", name: "Diciembre", order: 12 },
};

const ALL_MONTHS = Object.values(MONTH_MAP).sort((a, b) => a.order - b.order);

const PROTOTYPE_REGEX = /^PR(\d{2})-\d+([A-Z]+)$/;

const PLACEHOLDER_SVG =
  "data:image/svg+xml;charset=UTF-8," +
  encodeURIComponent(
    `<svg xmlns="http://www.w3.org/2000/svg" width="120" height="120" viewBox="0 0 120 120">
      <rect width="120" height="120" rx="12" fill="#F5F6F8"/>
      <path d="M36 78l16-20 12 14 10-12 14 18H36z" fill="#C3C9D1"/>
      <circle cx="46" cy="44" r="7" fill="#C3C9D1"/>
    </svg>`
  );

function parsePrototypeCode(rawCode) {
  const normalized = String(rawCode || "").trim().toUpperCase();
  const match = PROTOTYPE_REGEX.exec(normalized);
  if (!match) return null;
  const yearDigits = Number.parseInt(match[1], 10);
  const monthCode = match[2];
  const month = MONTH_MAP[monthCode];
  if (!Number.isFinite(yearDigits) || !month) return null;
  return {
    year: 2000 + yearDigits,
    month,
    prototypeCode: normalized,
  };
}

const STAMP_LABELS = {
  MANUFACTURA: "USE AS IS MFG",
  INGENIERIA: "USE AS IS ING",
};

const STAT_PIE_PALETTE = [
  "#8C2D2D",
  "#2A5B8C",
  "#2D6E52",
  "#B07219",
  "#5F4B7A",
  "#2A7480",
  "#A84A2F",
  "#3B4D6B",
  "#4A7C59",
  "#7A3E4F",
  "#6E6A3A",
  "#5C5470",
];
const STAT_UNSPECIFIED_SLICE_COLOR = "#64707D";

function parseStatus(rawStatus) {
  const rawUpper = String(rawStatus || "").trim().toUpperCase();
  if (!rawUpper) {
    return { status: "OTRO", label: "SIN ESTATUS", stampType: "NONE" };
  }
  const normalized = rawUpper
    .normalize("NFD")
    .replace(/[\u0300-\u036f]/g, "")
    .replace(/[_\s]+/g, " ")
    .trim();

  if (normalized === "VALIDADO") {
    return { status: "VALIDADO", label: "VALIDADO", stampType: "NONE" };
  }
  if (normalized === "NO REVISADO") {
    return { status: "NO_REVISADO", label: "NO REVISADO", stampType: "NONE" };
  }
  if (normalized === "DETENIDO" || normalized === "DETENIDO DIMENSIONES") {
    return { status: "DETENIDO", label: "DETENIDO", stampType: "NONE" };
  }
  if (normalized === "MANUFACTURA" || normalized === "USE AS IS MFG") {
    return { status: "DETENIDO", label: "DETENIDO", stampType: "MANUFACTURA" };
  }
  if (normalized === "INGENIERIA" || normalized === "USE AS IS ING") {
    return { status: "DETENIDO", label: "DETENIDO", stampType: "INGENIERIA" };
  }
  return { status: "OTRO", label: rawUpper, stampType: "NONE" };
}

function formatSystemQueretaroTime(date = new Date()) {
  try {
    const parts = new Intl.DateTimeFormat("en-GB", {
      timeZone: QUERETARO_TIMEZONE,
      year: "numeric",
      month: "2-digit",
      day: "2-digit",
      hour: "2-digit",
      minute: "2-digit",
      second: "2-digit",
      hour12: false,
    }).formatToParts(date);
    const getPart = (type) => parts.find((p) => p.type === type)?.value || "00";
    const day = getPart("day");
    const month = getPart("month");
    const year = getPart("year");
    const hour = getPart("hour") === "24" ? "00" : getPart("hour");
    const minute = getPart("minute");
    const second = getPart("second");
    return {
      entryStamp: `${day}/${month}/${year} ${hour}:${minute}`,
      headerStamp: `${day}/${month} ${hour}:${minute}:${second}`,
    };
  } catch {
    const pad = (n) => String(n).padStart(2, "0");
    return {
      entryStamp: `${pad(date.getDate())}/${pad(date.getMonth() + 1)}/${date.getFullYear()} ${pad(date.getHours())}:${pad(date.getMinutes())}`,
      headerStamp: `${pad(date.getDate())}/${pad(date.getMonth() + 1)} ${pad(date.getHours())}:${pad(date.getMinutes())}:${pad(date.getSeconds())}`,
    };
  }
}

async function fetchQueretaroTime() {
  const controller = new AbortController();
  const timeoutId = setTimeout(() => controller.abort(), 4000);
  try {
    const res = await fetch(QUERETARO_TIME_API_URL, {
      method: "GET",
      headers: { Accept: "application/json" },
      signal: controller.signal,
    });
    if (!res.ok) return formatSystemQueretaroTime();
    const dto = await res.json();
    const year = Number(dto.year);
    const month = Number(dto.month);
    const day = Number(dto.day);
    const hour = Number(dto.hour);
    const minute = Number(dto.minute);
    const seconds = Number(dto.seconds ?? 0);
    if (
      !Number.isFinite(year) || year < 2020 ||
      !Number.isFinite(month) || month < 1 || month > 12 ||
      !Number.isFinite(day) || day < 1 || day > 31 ||
      !Number.isFinite(hour) || hour < 0 || hour > 23 ||
      !Number.isFinite(minute) || minute < 0 || minute > 59
    ) {
      return formatSystemQueretaroTime();
    }
    const pad = (n) => String(n).padStart(2, "0");
    return {
      entryStamp: `${pad(day)}/${pad(month)}/${year} ${pad(hour)}:${pad(minute)}`,
      headerStamp: `${pad(day)}/${pad(month)} ${pad(hour)}:${pad(minute)}:${pad(Math.max(0, Math.min(59, seconds)))}`,
    };
  } catch {
    return formatSystemQueretaroTime();
  } finally {
    clearTimeout(timeoutId);
  }
}

function keyItemsWithOccurrence(items) {
  const counts = new Map();
  return items.map((item) => {
    const baseKey = `${String(item.prototypeCode || "").trim().toUpperCase()}|${String(item.componentName || "").trim().toUpperCase()}`;
    const idx = counts.get(baseKey) || 0;
    counts.set(baseKey, idx + 1);
    return [`${baseKey}|${idx}`, item];
  });
}

function attachHistoryKeys(items) {
  return keyItemsWithOccurrence(items).map(([historyKey, item]) => ({
    ...item,
    historyKey,
  }));
}

function applyStatusTimestamps(newItems, previousItems, queretaroEntryStamp) {
  const previousMap = new Map(keyItemsWithOccurrence(previousItems || []));
  return keyItemsWithOccurrence(newItems).map(([historyKey, item]) => {
    const serverHistory = Array.isArray(item.serverHistory) ? item.serverHistory : [];
    if (serverHistory.length > 0) {
      const resolvedDate = item.serverEntryDate || serverHistory[0].date || queretaroEntryStamp;
      const { serverHistory: _sh, serverEntryDate: _sd, ...cleanItem } = item;
      return {
        ...cleanItem,
        historyKey,
        entryDate: resolvedDate,
        statusHistory: serverHistory,
      };
    }

    const { serverHistory: _sh, serverEntryDate: _sd, ...cleanItem } = item;
    const prev = previousMap.get(historyKey);
    const prevHistory =
      prev && Array.isArray(prev.statusHistory) && prev.statusHistory.length > 0
        ? prev.statusHistory
        : prev && prev.entryDate
        ? [{ status: prev.status, statusLabel: prev.statusLabel, date: prev.entryDate }]
        : [];
    if (
      prev &&
      prev.status === cleanItem.status &&
      prev.statusLabel === cleanItem.statusLabel &&
      prev.entryDate
    ) {
      return {
        ...cleanItem,
        historyKey,
        entryDate: prev.entryDate,
        statusHistory: prevHistory,
      };
    }
    const resolvedDate = cleanItem.serverEntryDate || queretaroEntryStamp;
    const newEntry = {
      status: cleanItem.status,
      statusLabel: cleanItem.statusLabel,
      date: resolvedDate,
    };
    return {
      ...cleanItem,
      historyKey,
      entryDate: resolvedDate,
      statusHistory: [newEntry, ...prevHistory],
    };
  });
}

function buildImageCandidates(rawUrl) {
  const trimmed = String(rawUrl || "").trim();
  if (!trimmed) return [PLACEHOLDER_SVG];

  const fileMatch = /https?:\/\/drive\.google\.com\/file\/d\/([^/?#]+)/.exec(trimmed);
  const openMatch = /https?:\/\/drive\.google\.com\/open\?id=([^&#]+)/.exec(trimmed);
  const ucMatch = /https?:\/\/drive\.google\.com\/uc\?(?:[^#]*&)?id=([^&#]+)/.exec(trimmed);
  const fileId = (fileMatch && fileMatch[1]) || (openMatch && openMatch[1]) || (ucMatch && ucMatch[1]);

  if (fileId) {
    return [
      `https://drive.google.com/thumbnail?id=${fileId}&sz=w800`,
      `https://lh3.googleusercontent.com/d/${fileId}=w800`,
      `https://drive.google.com/uc?export=view&id=${fileId}`,
      PLACEHOLDER_SVG,
    ];
  }
  return [trimmed, PLACEHOLDER_SVG];
}

function attachImageWithFallbacks(imgEl, candidates, altText) {
  let index = 0;
  imgEl.alt = altText;
  imgEl.src = candidates[0] || PLACEHOLDER_SVG;
  imgEl.onerror = () => {
    index += 1;
    if (index < candidates.length) {
      imgEl.src = candidates[index];
    } else {
      imgEl.onerror = null;
    }
  };
}

function loadPreferences() {
  try {
    const raw = localStorage.getItem(STORAGE_KEY);
    if (!raw) return { year: null, monthCode: null, prototypeCode: null, cliente: null, musicEnabled: true };
    const parsed = JSON.parse(raw);
    return {
      year: typeof parsed.year === "number" ? parsed.year : null,
      monthCode: typeof parsed.monthCode === "string" ? parsed.monthCode : null,
      prototypeCode: typeof parsed.prototypeCode === "string" ? parsed.prototypeCode : null,
      cliente: typeof parsed.cliente === "string" ? parsed.cliente : null,
      musicEnabled: typeof parsed.musicEnabled === "boolean" ? parsed.musicEnabled : true,
    };
  } catch {
    return { year: null, monthCode: null, prototypeCode: null, cliente: null, musicEnabled: true };
  }
}

function savePreferences(prefs) {
  try {
    localStorage.setItem(STORAGE_KEY, JSON.stringify(prefs));
  } catch {
    // Ignorar errores de almacenamiento restringido
  }
}

function loadCachedData() {
  try {
    const raw = localStorage.getItem(CACHE_KEY);
    if (!raw) return null;
    const parsed = JSON.parse(raw);
    if (!parsed || !Array.isArray(parsed.items)) return null;
    const restoredItems = parsed.items.map((item) => {
      const reparsed = parseStatus(item.statusLabel);
      const finalStatus = reparsed.status !== "OTRO" ? reparsed.status : item.status;
      const finalLabel =
        reparsed.status !== "OTRO"
          ? reparsed.label
          : finalStatus === "DETENIDO"
          ? "DETENIDO"
          : item.statusLabel;
      const trimmedEntryDate = typeof item.entryDate === "string" ? item.entryDate.trim() : "";
      const rawHistory = Array.isArray(item.statusHistory) ? item.statusHistory : [];
      const restoredHistory = rawHistory
        .map((entry) => {
          const entryDate = typeof entry?.date === "string" ? entry.date.trim() : "";
          if (!entryDate) return null;
          const repEntry = parseStatus(entry.statusLabel);
          const finalEntryStatus = repEntry.status !== "OTRO" ? repEntry.status : entry.status || "OTRO";
          const finalEntryLabel =
            repEntry.status !== "OTRO"
              ? repEntry.label
              : finalEntryStatus === "DETENIDO"
              ? "DETENIDO"
              : entry.statusLabel;
          return {
            status: finalEntryStatus,
            statusLabel: finalEntryLabel,
            date: entryDate,
          };
        })
        .filter(Boolean);
      const finalHistory =
        restoredHistory.length > 0
          ? restoredHistory
          : trimmedEntryDate
          ? [{ status: finalStatus, statusLabel: finalLabel, date: trimmedEntryDate }]
          : [];
      const restoredStampType =
        typeof item.stampType === "string" && STAMP_LABELS[item.stampType]
          ? item.stampType
          : "NONE";
      return {
        ...item,
        status: finalStatus,
        statusLabel: finalLabel,
        stampType: restoredStampType,
        entryDate: trimmedEntryDate,
        statusHistory: finalHistory,
        detainReason: typeof item.detainReason === "string" ? item.detainReason.trim() : "",
        imageCandidates: buildImageCandidates(item.rawImageUrl),
      };
    });
    return {
      items: attachHistoryKeys(restoredItems),
      lastUpdatedTime: typeof parsed.lastUpdatedTime === "string" ? parsed.lastUpdatedTime : "",
    };
  } catch {
    return null;
  }
}

function saveCachedData(items, lastUpdatedTime) {
  try {
    const compactItems = items.map((item) => ({
      id: item.id,
      componentName: item.componentName,
      prototypeCode: item.prototypeCode,
      year: item.year,
      month: item.month,
      status: item.status,
      statusLabel: item.statusLabel,
      stampType: item.stampType || "NONE",
      cliente: item.cliente,
      entryDate: item.entryDate || "",
      statusHistory: Array.isArray(item.statusHistory) ? item.statusHistory : [],
      detainReason: item.detainReason || "",
      rawImageUrl: item.rawImageUrl,
    }));
    localStorage.setItem(
      CACHE_KEY,
      JSON.stringify({
        lastUpdatedTime,
        items: compactItems,
      })
    );
  } catch {
    // Ignorar errores de cuota/almacenamiento
  }
}

function formatTimestamp(date) {
  return formatSystemQueretaroTime(date).headerStamp;
}

// Estado de la aplicación
const state = {
  allItems: [],
  isLoading: false,
  isFetching: false,
  lastFetchAt: 0,
  errorMessage: null,
  lastUpdatedTime: null,
  selectedYear: null,
  selectedMonth: null,
  selectedPrototype: null,
  selectedCliente: null,
  musicEnabled: true,
  hasRestoredSavedSelection: false,
  expandedHistoryIds: new Set(),
  isDetalleOpen: false,
  isStatOpen: false,
};

// Referencias DOM
const dom = {
  appShell: document.getElementById("appShell"),
  headerMeta: document.getElementById("headerMeta"),
  progressBar: document.getElementById("progressBar"),
  btnMusicToggle: document.getElementById("btnMusicToggle"),
  iconMusicOn: document.getElementById("iconMusicOn"),
  iconMusicOff: document.getElementById("iconMusicOff"),
  bgMusic: document.getElementById("bgMusic"),

  btnDropdownYear: document.getElementById("btnDropdownYear"),
  valDropdownYear: document.getElementById("valDropdownYear"),
  menuYear: document.getElementById("menuYear"),

  btnDropdownMonth: document.getElementById("btnDropdownMonth"),
  valDropdownMonth: document.getElementById("valDropdownMonth"),
  menuMonth: document.getElementById("menuMonth"),

  btnDropdownPrototype: document.getElementById("btnDropdownPrototype"),
  valDropdownPrototype: document.getElementById("valDropdownPrototype"),
  menuPrototype: document.getElementById("menuPrototype"),

  clienteDisplayBox: document.getElementById("clienteDisplayBox"),
  valDropdownCliente: document.getElementById("valDropdownCliente"),

  summaryStrip: document.getElementById("summaryStrip"),
  summaryTitle: document.getElementById("summaryTitle"),
  countValidado: document.getElementById("countValidado"),
  countNoRevisado: document.getElementById("countNoRevisado"),
  countDetenido: document.getElementById("countDetenido"),

  componentsList: document.getElementById("componentsList"),
  emptyStateCard: document.getElementById("emptyStateCard"),
  emptyTitle: document.getElementById("emptyTitle"),
  emptyBody: document.getElementById("emptyBody"),
  errorStateCard: document.getElementById("errorStateCard"),
  errorMessage: document.getElementById("errorMessage"),
  btnRetry: document.getElementById("btnRetry"),
  btnRefresh: document.getElementById("btnRefresh"),
  btnDetalle: document.getElementById("btnDetalle"),
  horseCanvas: document.getElementById("horseCanvas"),
  toastNotice: document.getElementById("toastNotice"),

  detalleView: document.getElementById("detalleView"),
  btnDetalleBack: document.getElementById("btnDetalleBack"),
  btnStat: document.getElementById("btnStat"),
  detalleHeaderYear: document.getElementById("detalleHeaderYear"),
  detalleYearBanner: document.getElementById("detalleYearBanner"),
  detalleTotalSummary: document.getElementById("detalleTotalSummary"),
  detalleMonthsList: document.getElementById("detalleMonthsList"),

  statView: document.getElementById("statView"),
  btnStatBack: document.getElementById("btnStatBack"),
  statHeaderYear: document.getElementById("statHeaderYear"),
  statKpiDetained: document.getElementById("statKpiDetained"),
  statKpiComponents: document.getElementById("statKpiComponents"),
  statKpiReasons: document.getElementById("statKpiReasons"),
  statEmptyYear: document.getElementById("statEmptyYear"),
  statComponentsCard: document.getElementById("statComponentsCard"),
  statComponentsPie: document.getElementById("statComponentsPie"),
  statComponentsList: document.getElementById("statComponentsList"),
  statReasonsCard: document.getElementById("statReasonsCard"),
  statReasonsPie: document.getElementById("statReasonsPie"),
  statReasonsList: document.getElementById("statReasonsList"),

  statusChangeAlert: document.getElementById("statusChangeAlert"),
  statusChangeAlertTitle: document.getElementById("statusChangeAlertTitle"),
  statusChangeAlertList: document.getElementById("statusChangeAlertList"),
  btnStatusAlertView: document.getElementById("btnStatusAlertView"),
  btnStatusAlertClose: document.getElementById("btnStatusAlertClose"),

  imageModal: document.getElementById("imageModal"),
  modalComponentName: document.getElementById("modalComponentName"),
  modalComponentMeta: document.getElementById("modalComponentMeta"),
  modalFullImage: document.getElementById("modalFullImage"),
  btnCloseModal: document.getElementById("btnCloseModal"),
};

// Utilidades de filtrado en cascada
function getAvailableYears() {
  return [...new Set(state.allItems.map((i) => i.year))].sort((a, b) => b - a);
}

function getAvailableMonths(year) {
  if (year == null) return [];
  const map = new Map();
  for (const item of state.allItems) {
    if (item.year === year && !map.has(item.month.code)) {
      map.set(item.month.code, item.month);
    }
  }
  return [...map.values()].sort((a, b) => a.order - b.order);
}

function getAvailablePrototypes(year, month) {
  if (year == null || !month) return [];
  return [
    ...new Set(
      state.allItems
        .filter((i) => i.year === year && i.month.code === month.code)
        .map((i) => i.prototypeCode)
    ),
  ].sort();
}

function resolveClienteLabel(components) {
  if (!components || components.length === 0) return null;
  const named = [...new Set(components.map((c) => c.cliente).filter((c) => c && c !== "SIN CLIENTE"))];
  return named.length > 0 ? named.join(", ") : "SIN CLIENTE";
}

function getFilteredComponents() {
  if (state.selectedYear == null || !state.selectedMonth || !state.selectedPrototype) {
    return [];
  }
  return state.allItems.filter(
    (i) =>
      i.year === state.selectedYear &&
      i.month.code === state.selectedMonth.code &&
      i.prototypeCode === state.selectedPrototype
  );
}

function extractPrototypeSequence(code) {
  const afterDash = String(code || "").split("-")[1] || "";
  const match = /^(\d+)/.exec(afterDash);
  return match ? Number.parseInt(match[1], 10) : Number.MAX_SAFE_INTEGER;
}

function buildMonthlyDetainedSummary(items, year) {
  if (year == null) return [];
  const yearDetained = (items || []).filter(
    (item) =>
      item.year === year &&
      item.status === "DETENIDO" &&
      (!item.stampType || item.stampType === "NONE")
  );
  const rows = [];
  for (const month of ALL_MONTHS) {
    const byProto = new Map();
    for (const item of yearDetained) {
      if (item.month?.code !== month.code) continue;
      if (!byProto.has(item.prototypeCode)) {
        byProto.set(item.prototypeCode, []);
      }
      byProto.get(item.prototypeCode).push(item);
    }
    if (byProto.size === 0) continue;
    const detainedPrototypes = [...byProto.entries()]
      .map(([prototypeCode, detainedItems]) => {
        const mappedItems = detainedItems.map((entry) => ({
          componentName: entry.componentName,
          reason: String(entry.detainReason || "").trim(),
          stampType: entry.stampType || "NONE",
        }));
        const stampTypes = [
          ...new Set(mappedItems.map((entry) => entry.stampType).filter((t) => t && t !== "NONE")),
        ];
        return {
          prototypeCode,
          month,
          detainedItems: mappedItems,
          detainedComponents: mappedItems.map((entry) => entry.componentName),
          detainedCount: mappedItems.length,
          stampTypes,
        };
      })
      .sort((a, b) => {
        const seqDiff =
          extractPrototypeSequence(a.prototypeCode) -
          extractPrototypeSequence(b.prototypeCode);
        return seqDiff !== 0 ? seqDiff : a.prototypeCode.localeCompare(b.prototypeCode);
      });
    rows.push({ month, detainedPrototypes });
  }
  return rows;
}

function normalizeReasonKey(rawReason) {
  return String(rawReason || "")
    .trim()
    .toUpperCase()
    .normalize("NFD")
    .replace(/[\u0300-\u036f]/g, "")
    .replace(/[_\s]+/g, " ")
    .trim();
}

function buildDetainedYearStats(items, year) {
  if (year == null) {
    return {
      year: null,
      totalDetainedCount: 0,
      affectedPrototypesCount: 0,
      distinctComponentsCount: 0,
      distinctReasonsCount: 0,
      componentStats: [],
      reasonStats: [],
    };
  }
  const yearDetained = (items || []).filter(
    (item) =>
      item.year === year &&
      item.status === "DETENIDO" &&
      (!item.stampType || item.stampType === "NONE")
  );
  if (yearDetained.length === 0) {
    return {
      year,
      totalDetainedCount: 0,
      affectedPrototypesCount: 0,
      distinctComponentsCount: 0,
      distinctReasonsCount: 0,
      componentStats: [],
      reasonStats: [],
    };
  }

  const totalDetainedCount = yearDetained.length;
  const affectedPrototypesCount = new Set(
    yearDetained.map((item) => String(item.prototypeCode || "").trim().toUpperCase())
  ).size;

  const compMap = new Map();
  const reasonMap = new Map();

  for (const item of yearDetained) {
    const compName = String(item.componentName || "").trim().toUpperCase() || "SIN COMPONENTE";
    const protoCode = String(item.prototypeCode || "").trim().toUpperCase();
    const trimmedReason = String(item.detainReason || "").trim();
    const reasonKey = trimmedReason ? normalizeReasonKey(trimmedReason) : "";

    if (!compMap.has(compName)) {
      compMap.set(compName, { componentName: compName, count: 0, protos: new Set(), reasons: new Map() });
    }
    const cEntry = compMap.get(compName);
    cEntry.count += 1;
    if (protoCode) cEntry.protos.add(protoCode);
    if (trimmedReason) {
      if (!cEntry.reasons.has(reasonKey)) {
        cEntry.reasons.set(reasonKey, { count: 0, labels: new Map() });
      }
      const rObj = cEntry.reasons.get(reasonKey);
      rObj.count += 1;
      rObj.labels.set(trimmedReason, (rObj.labels.get(trimmedReason) || 0) + 1);
    }

    if (!reasonMap.has(reasonKey)) {
      reasonMap.set(reasonKey, {
        isUnspecified: !reasonKey,
        count: 0,
        labels: new Map(),
        protos: new Set(),
        comps: new Map(),
      });
    }
    const gEntry = reasonMap.get(reasonKey);
    gEntry.count += 1;
    if (trimmedReason) {
      gEntry.labels.set(trimmedReason, (gEntry.labels.get(trimmedReason) || 0) + 1);
    }
    if (protoCode) gEntry.protos.add(protoCode);
    gEntry.comps.set(compName, (gEntry.comps.get(compName) || 0) + 1);
  }

  const componentStats = [...compMap.values()]
    .map((entry) => {
      let topReason = "";
      if (entry.reasons.size > 0) {
        const bestReasonGroup = [...entry.reasons.values()].sort((a, b) => b.count - a.count)[0];
        topReason = [...bestReasonGroup.labels.entries()]
          .sort((a, b) => b[1] - a[1] || a[0].localeCompare(b[0]))[0][0];
      }
      return {
        componentName: entry.componentName,
        count: entry.count,
        percentage: Math.min(100, Math.max(0, Math.round((entry.count * 100) / totalDetainedCount))),
        prototypeCount: entry.protos.size,
        topReason,
      };
    })
    .sort((a, b) => b.count - a.count || a.componentName.localeCompare(b.componentName));

  const reasonStats = [...reasonMap.values()]
    .map((entry) => {
      const reasonLabel = entry.isUnspecified
        ? "Sin motivo especificado"
        : [...entry.labels.entries()].sort((a, b) => b[1] - a[1] || a[0].localeCompare(b[0]))[0][0];
      const sortedComps = [...entry.comps.entries()].sort(
        (a, b) => b[1] - a[1] || a[0].localeCompare(b[0])
      );
      const topComps = sortedComps
        .slice(0, 3)
        .map(([name, c]) => (c > 1 ? `${name} (${c})` : name))
        .join(", ");
      const extraCount = sortedComps.length - 3;
      const componentsSummary = extraCount > 0 ? `${topComps} +${extraCount} más` : topComps;
      return {
        reasonLabel,
        isUnspecified: entry.isUnspecified,
        count: entry.count,
        percentage: Math.min(100, Math.max(0, Math.round((entry.count * 100) / totalDetainedCount))),
        prototypeCount: entry.protos.size,
        componentsSummary,
      };
    })
    .sort(
      (a, b) =>
        b.count - a.count ||
        Number(a.isUnspecified) - Number(b.isUnspecified) ||
        a.reasonLabel.localeCompare(b.reasonLabel)
    );

  return {
    year,
    totalDetainedCount,
    affectedPrototypesCount,
    distinctComponentsCount: componentStats.length,
    distinctReasonsCount: reasonStats.filter((r) => !r.isUnspecified).length,
    componentStats,
    reasonStats,
  };
}

function persistCurrentSelection() {
  savePreferences({
    year: state.selectedYear,
    monthCode: state.selectedMonth ? state.selectedMonth.code : null,
    prototypeCode: state.selectedPrototype,
    musicEnabled: state.musicEnabled,
  });
}

function showToast(message) {
  dom.toastNotice.textContent = message;
  dom.toastNotice.classList.remove("hidden");
  clearTimeout(showToast._timer);
  showToast._timer = setTimeout(() => {
    dom.toastNotice.classList.add("hidden");
  }, 4000);
}

// Menús desplegables accesibles
function closeAllMenus() {
  [
    [dom.btnDropdownYear, dom.menuYear],
    [dom.btnDropdownMonth, dom.menuMonth],
    [dom.btnDropdownPrototype, dom.menuPrototype],
  ].forEach(([btn, menu]) => {
    menu.classList.add("hidden");
    btn.setAttribute("aria-expanded", "false");
  });
}

function setupDropdownTrigger(btn, menu) {
  btn.addEventListener("click", (e) => {
    e.stopPropagation();
    if (btn.disabled) return;
    const isOpen = !menu.classList.contains("hidden");
    closeAllMenus();
    if (!isOpen) {
      menu.classList.remove("hidden");
      btn.setAttribute("aria-expanded", "true");
    }
  });
}

function populateDropdown(menuEl, options, selectedValue, onSelect) {
  menuEl.innerHTML = "";
  for (const opt of options) {
    const li = document.createElement("li");
    const btn = document.createElement("button");
    btn.type = "button";
    btn.className = "dropdown-option" + (opt.value === selectedValue ? " is-selected" : "");
    btn.textContent = opt.label;
    btn.setAttribute("role", "option");
    btn.setAttribute("aria-selected", String(opt.value === selectedValue));
    btn.addEventListener("click", (e) => {
      e.stopPropagation();
      closeAllMenus();
      onSelect(opt.value);
    });
    li.appendChild(btn);
    menuEl.appendChild(li);
  }
}

function statusMeta(status) {
  if (status === "VALIDADO") {
    return {
      cls: "status-validado",
      iconPath:
        "M12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zm-2 15l-5-5 1.41-1.41L10 14.17l7.59-7.59L19 8l-9 9z",
    };
  }
  if (status === "NO_REVISADO") {
    return {
      cls: "status-no-revisado",
      iconPath:
        "M12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zm1 15h-2v-6h2v6zm0-8h-2V7h2v2z",
    };
  }
  if (status === "DETENIDO") {
    return {
      cls: "status-detenido",
      iconPath:
        "M15.73 3H8.27L3 8.27v7.46L8.27 21h7.46L21 15.73V8.27L15.73 3zM16 14.59L14.59 16 12 13.41 9.41 16 8 14.59 10.59 12 8 9.41 9.41 8 12 10.59 14.59 8 16 9.41 13.41 12 16 14.59z",
    };
  }
  return {
    cls: "status-other",
    iconPath:
      "M12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zm1 15h-2v-6h2v6zm0-8h-2V7h2v2z",
  };
}

function render() {
  // Progreso y botones
  dom.progressBar.classList.toggle("hidden", !state.isLoading);
  dom.btnRefresh.disabled = state.isLoading;

  // Música
  dom.iconMusicOn.classList.toggle("hidden", !state.musicEnabled);
  dom.iconMusicOff.classList.toggle("hidden", state.musicEnabled);

  // Subtítulo encabezado
  if (state.lastUpdatedTime) {
    dom.headerMeta.textContent = `${state.allItems.length} registros cargados • Actualizado ${state.lastUpdatedTime}`;
  } else {
    dom.headerMeta.textContent = "Conectando con Google Sheets...";
  }

  // 1. Año
  const years = getAvailableYears();
  dom.btnDropdownYear.disabled = years.length === 0;
  if (state.selectedYear != null) {
    dom.valDropdownYear.textContent = String(state.selectedYear);
    dom.valDropdownYear.classList.remove("is-placeholder");
  } else {
    dom.valDropdownYear.textContent = "Año";
    dom.valDropdownYear.classList.add("is-placeholder");
  }
  populateDropdown(
    dom.menuYear,
    years.map((y) => ({ value: String(y), label: String(y) })),
    state.selectedYear != null ? String(state.selectedYear) : null,
    (val) => {
      const nextYear = Number.parseInt(val, 10);
      if (state.selectedYear === nextYear) return;
      state.hasRestoredSavedSelection = true;
      state.selectedYear = nextYear;
      state.selectedMonth = null;
      state.selectedPrototype = null;
      state.selectedCliente = null;
      persistCurrentSelection();
      render();
    }
  );

  // 2. Mes
  const months = getAvailableMonths(state.selectedYear);
  dom.btnDropdownMonth.disabled = state.selectedYear == null || months.length === 0;
  if (state.selectedMonth) {
    dom.valDropdownMonth.textContent = state.selectedMonth.name;
    dom.valDropdownMonth.classList.remove("is-placeholder");
  } else {
    dom.valDropdownMonth.textContent = "Mes";
    dom.valDropdownMonth.classList.add("is-placeholder");
  }
  populateDropdown(
    dom.menuMonth,
    months.map((m) => ({ value: m.code, label: m.name })),
    state.selectedMonth ? state.selectedMonth.code : null,
    (code) => {
      const nextMonth = months.find((m) => m.code === code) || null;
      if (!nextMonth || (state.selectedMonth && state.selectedMonth.code === nextMonth.code)) return;
      state.hasRestoredSavedSelection = true;
      state.selectedMonth = nextMonth;
      state.selectedPrototype = null;
      state.selectedCliente = null;
      persistCurrentSelection();
      render();
    }
  );

  // 3. Prototipo
  const prototypes = getAvailablePrototypes(state.selectedYear, state.selectedMonth);
  dom.btnDropdownPrototype.disabled = !state.selectedMonth || prototypes.length === 0;
  if (state.selectedPrototype) {
    dom.valDropdownPrototype.textContent = state.selectedPrototype;
    dom.valDropdownPrototype.classList.remove("is-placeholder");
  } else {
    dom.valDropdownPrototype.textContent = "Prototipo";
    dom.valDropdownPrototype.classList.add("is-placeholder");
  }
  populateDropdown(
    dom.menuPrototype,
    prototypes.map((p) => ({ value: p, label: p })),
    state.selectedPrototype,
    (proto) => {
      if (state.selectedPrototype === proto) return;
      state.hasRestoredSavedSelection = true;
      state.selectedPrototype = proto;
      persistCurrentSelection();
      render();
    }
  );

  // Lista de componentes y cliente derivado automáticamente del Prototipo
  const components = getFilteredComponents();
  state.selectedCliente = state.selectedPrototype ? resolveClienteLabel(components) : null;

  // 4. Campo de solo lectura Cliente
  const hasCliente = Boolean(state.selectedPrototype && state.selectedCliente);
  dom.clienteDisplayBox.classList.toggle("is-disabled", !hasCliente);
  if (hasCliente) {
    dom.valDropdownCliente.textContent = state.selectedCliente;
    dom.valDropdownCliente.classList.remove("is-placeholder");
  } else {
    dom.valDropdownCliente.textContent = "Cliente";
    dom.valDropdownCliente.classList.add("is-placeholder");
  }

  const hasPrototypeSelected = Boolean(state.selectedPrototype);
  dom.summaryStrip.classList.toggle("hidden", !(hasPrototypeSelected && components.length > 0));

  if (hasPrototypeSelected) {
    const vCount = components.filter((c) => c.status === "VALIDADO").length;
    const nrCount = components.filter((c) => c.status === "NO_REVISADO").length;
    const dCount = components.filter((c) => c.status === "DETENIDO").length;
    const label = components.length === 1 ? "1 componente" : `${components.length} componentes`;
    dom.summaryTitle.textContent = `${state.selectedPrototype} • ${label}`;
    dom.countValidado.textContent = `${vCount} V`;
    dom.countNoRevisado.textContent = `${nrCount} NR`;
    dom.countDetenido.textContent = `${dCount} D`;
    dom.countValidado.classList.toggle("is-active", vCount > 0);
    dom.countDetenido.classList.toggle("is-active", dCount > 0);
  } else {
    dom.countValidado.classList.remove("is-active");
    dom.countDetenido.classList.remove("is-active");
  }

  const showErrorFull = Boolean(state.errorMessage && state.allItems.length === 0 && !state.isLoading);
  dom.errorStateCard.classList.toggle("hidden", !showErrorFull);
  if (showErrorFull) {
    dom.errorMessage.textContent = state.errorMessage;
  }

  const showEmpty = !showErrorFull && !state.isLoading && components.length === 0;
  dom.emptyStateCard.classList.toggle("hidden", !showEmpty);
  dom.componentsList.classList.toggle("hidden", components.length === 0);

  if (showEmpty) {
    if (state.allItems.length === 0) {
      dom.emptyTitle.textContent = "Sin registros disponibles";
      dom.emptyBody.textContent = "No se encontraron prototipos válidos en la respuesta del servidor.";
    } else if (!state.selectedPrototype) {
      dom.emptyTitle.textContent = "Selecciona un prototipo";
      dom.emptyBody.textContent = "Elige Año, Mes y Prototipo en las listas superiores para ver el cliente y el estatus de cada subensamble.";
    } else {
      dom.emptyTitle.textContent = "Sin componentes";
      dom.emptyBody.textContent = "Este prototipo no tiene componentes registrados.";
    }
  }

  renderComponentsList(components);
  renderDetalleView();
  renderStatView();
}

function renderComponentsList(components) {
  dom.componentsList.innerHTML = "";
  for (const item of components) {
    const meta = statusMeta(item.status);
    const resolvedHistory =
      Array.isArray(item.statusHistory) && item.statusHistory.length > 0
        ? item.statusHistory
        : item.entryDate
        ? [{ status: item.status, statusLabel: item.statusLabel, date: item.entryDate }]
        : [];

    const wrapper = document.createElement("div");
    wrapper.className = "component-item-group";
    wrapper.setAttribute("role", "listitem");

    const row = document.createElement("div");
    row.className = `component-row ${meta.cls}`;
    row.tabIndex = 0;

    const strip = document.createElement("div");
    strip.className = "status-strip";

    const img = document.createElement("img");
    img.className = "component-thumb";
    img.loading = "lazy";
    attachImageWithFallbacks(img, item.imageCandidates, item.componentName);

    const info = document.createElement("div");
    info.className = "component-info";

    const name = document.createElement("div");
    name.className = "component-name";
    name.textContent = item.componentName;

    const statusRow = document.createElement("div");
    statusRow.className = "status-row";

    const hasStamp = Boolean(item.stampType && STAMP_LABELS[item.stampType]);
    if (hasStamp) {
      const stampSlot = document.createElement("div");
      stampSlot.className = "status-stamp-slot";

      const stampEl = document.createElement("div");
      stampEl.className = `status-stamp-overlay is-row-stamp ${
        item.stampType === "MANUFACTURA" ? "stamp-manufactura" : "stamp-ingenieria"
      }`;
      stampEl.textContent = STAMP_LABELS[item.stampType];
      stampSlot.appendChild(stampEl);
      statusRow.appendChild(stampSlot);
    } else {
      const badge = document.createElement("div");
      badge.className = "status-badge";
      badge.innerHTML = `<svg class="status-badge-icon" viewBox="0 0 24 24" aria-hidden="true"><path fill="currentColor" d="${meta.iconPath}"/></svg>`;
      const badgeText = document.createElement("span");
      badgeText.textContent = item.statusLabel;
      badge.appendChild(badgeText);
      if (item.status === "VALIDADO") {
        ["sparkle-1", "sparkle-2", "sparkle-3"].forEach((sparkleClass) => {
          const star = document.createElementNS("http://www.w3.org/2000/svg", "svg");
          star.setAttribute("viewBox", "0 0 24 24");
          star.setAttribute("aria-hidden", "true");
          star.setAttribute("class", `sparkle-star ${sparkleClass}`);
          star.innerHTML = '<path fill="currentColor" d="M12 2L14.2 9.8L22 12L14.2 14.2L12 22L9.8 14.2L2 12L9.8 9.8Z"/>';
          badge.appendChild(star);
        });
      }
      statusRow.appendChild(badge);
    }

    const itemKey = item.historyKey || item.id;
    let dateBtn = null;
    if (item.entryDate) {
      dateBtn = document.createElement("button");
      dateBtn.type = "button";
      dateBtn.className = "entry-date-btn";
      dateBtn.setAttribute(
        "aria-label",
        `Mostrar historial de cambios de estatus del ${item.entryDate}`
      );
      const isExpanded =
        resolvedHistory.length > 0 && state.expandedHistoryIds.has(itemKey);
      dateBtn.setAttribute("aria-expanded", String(isExpanded));

      const dateTextEl = document.createElement("span");
      dateTextEl.textContent = item.entryDate;

      const arrowSvg = document.createElementNS("http://www.w3.org/2000/svg", "svg");
      arrowSvg.setAttribute("viewBox", "0 0 24 24");
      arrowSvg.setAttribute("aria-hidden", "true");
      arrowSvg.setAttribute("class", "entry-date-arrow");
      arrowSvg.innerHTML = '<path fill="currentColor" d="M7 10l5 5 5-5z"/>';

      dateBtn.appendChild(dateTextEl);
      dateBtn.appendChild(arrowSvg);
      statusRow.appendChild(dateBtn);
    }

    info.appendChild(name);
    info.appendChild(statusRow);

    const chevron = document.createElement("svg");
    chevron.className = "chevron-icon";
    chevron.setAttribute("viewBox", "0 0 24 24");
    chevron.setAttribute("aria-hidden", "true");
    chevron.innerHTML = '<path fill="currentColor" d="M8.59 16.59L13.17 12 8.59 7.41 10 6l6 6-6 6z"/>';

    row.appendChild(strip);
    row.appendChild(img);
    row.appendChild(info);
    row.appendChild(chevron);

    const historyDropdown = document.createElement("div");
    historyDropdown.className = "history-dropdown";
    const initialExpanded =
      resolvedHistory.length > 0 && state.expandedHistoryIds.has(itemKey);
    historyDropdown.classList.toggle("hidden", !initialExpanded);

    if (resolvedHistory.length > 0) {
      const header = document.createElement("p");
      header.className = "history-dropdown-header";
      header.textContent = `Historial de cambios (${resolvedHistory.length})`;

      const list = document.createElement("div");
      list.className = "history-dropdown-list";

      for (const entry of resolvedHistory) {
        const entryMeta = statusMeta(entry.status);
        const entryRow = document.createElement("div");
        entryRow.className = "history-entry-row";

        const pill = document.createElement("span");
        pill.className = `history-status-pill ${entryMeta.cls}`;
        pill.innerHTML = `<svg viewBox="0 0 24 24" aria-hidden="true"><path fill="currentColor" d="${entryMeta.iconPath}"/></svg>`;
        const pillText = document.createElement("span");
        pillText.textContent = entry.statusLabel;
        pill.appendChild(pillText);

        const entryDateEl = document.createElement("span");
        entryDateEl.className = "history-entry-date";
        entryDateEl.textContent = entry.date;

        entryRow.appendChild(pill);
        entryRow.appendChild(entryDateEl);
        list.appendChild(entryRow);
      }

      historyDropdown.appendChild(header);
      historyDropdown.appendChild(list);
    }

    if (dateBtn) {
      dateBtn.addEventListener("click", (e) => {
        e.stopPropagation();
        if (resolvedHistory.length === 0) return;
        const nextExpanded = !state.expandedHistoryIds.has(itemKey);
        if (nextExpanded) {
          state.expandedHistoryIds.add(itemKey);
        } else {
          state.expandedHistoryIds.delete(itemKey);
        }
        dateBtn.setAttribute("aria-expanded", String(nextExpanded));
        historyDropdown.classList.toggle("hidden", !nextExpanded);
      });
    }

    const openModal = () => openImageModal(item);
    row.addEventListener("click", openModal);
    row.addEventListener("keydown", (e) => {
      if (e.key === "Enter" || e.key === " ") {
        e.preventDefault();
        openModal();
      }
    });

    wrapper.appendChild(row);
    wrapper.appendChild(historyDropdown);
    dom.componentsList.appendChild(wrapper);
  }
}

function renderDetalleView() {
  const years = getAvailableYears();
  const detailYear = state.selectedYear != null ? state.selectedYear : years[0] ?? null;
  const yearLabel = detailYear != null ? `AÑO ${detailYear}` : "SIN AÑO";

  dom.detalleHeaderYear.textContent = yearLabel;
  dom.detalleYearBanner.textContent = yearLabel;

  const summary = buildMonthlyDetainedSummary(state.allItems, detailYear);
  const totalDetainedPrototypes = summary.reduce((acc, row) => acc + row.detainedPrototypes.length, 0);
  const totalDetainedSubassemblies = summary.reduce(
    (acc, row) => acc + row.detainedPrototypes.reduce((subAcc, p) => subAcc + p.detainedCount, 0),
    0
  );
  dom.detalleTotalSummary.textContent = `${totalDetainedPrototypes} prototipos • ${totalDetainedSubassemblies} subensambles detenidos`;

  dom.detalleMonthsList.innerHTML = "";
  if (summary.length === 0) {
    const emptyEl = document.createElement("div");
    emptyEl.className = "detalle-empty-year";
    emptyEl.textContent = "No hay prototipos ni subensambles detenidos en este año.";
    dom.detalleMonthsList.appendChild(emptyEl);
    return;
  }

  const stopIconPath = statusMeta("DETENIDO").iconPath;

  for (const monthRow of summary) {
    const rowEl = document.createElement("div");
    rowEl.className = "detalle-month-row";

    const monthNameEl = document.createElement("div");
    monthNameEl.className = "detalle-month-name";
    monthNameEl.textContent = monthRow.month.name.toUpperCase();
    rowEl.appendChild(monthNameEl);

    const wrapEl = document.createElement("div");
    wrapEl.className = "detalle-prototypes-wrap";

    for (const proto of monthRow.detainedPrototypes) {
      const cardBtn = document.createElement("button");
      cardBtn.type = "button";
      cardBtn.className = "detalle-proto-card";
      const ariaDetails = proto.detainedItems
        .map((entry) => `${entry.componentName} (${entry.reason || "Sin motivo especificado"})`)
        .join(", ");
      cardBtn.setAttribute(
        "aria-label",
        `${proto.prototypeCode} DETENIDO: ${ariaDetails}`
      );

      const chipEl = document.createElement("span");
      chipEl.className = "detalle-proto-chip";
      chipEl.innerHTML = `<svg viewBox="0 0 24 24" aria-hidden="true"><path fill="currentColor" d="${stopIconPath}"/></svg><span>${proto.prototypeCode}</span>`;
      cardBtn.appendChild(chipEl);

      const listWrapEl = document.createElement("div");
      listWrapEl.className = "detalle-subassemblies-wrap";

      const listEl = document.createElement("ul");
      listEl.className = "detalle-subassemblies-list";
      for (const detail of proto.detainedItems) {
        const li = document.createElement("li");
        li.className = "detalle-subassembly-row";

        const compSpan = document.createElement("span");
        compSpan.className = "detalle-comp-name";
        compSpan.textContent = detail.componentName;

        const sepSpan = document.createElement("span");
        sepSpan.className = "detalle-comp-sep";
        sepSpan.textContent = " — ";

        const reasonSpan = document.createElement("span");
        const hasReason = Boolean(detail.reason);
        reasonSpan.className = "detalle-comp-reason" + (hasReason ? "" : " is-empty");
        reasonSpan.textContent = hasReason ? detail.reason : "Sin motivo especificado";

        li.appendChild(compSpan);
        li.appendChild(sepSpan);
        li.appendChild(reasonSpan);
        listEl.appendChild(li);
      }
      listWrapEl.appendChild(listEl);
      cardBtn.appendChild(listWrapEl);

      cardBtn.addEventListener("click", () => {
        if (detailYear == null) return;
        state.hasRestoredSavedSelection = true;
        state.selectedYear = detailYear;
        state.selectedMonth = proto.month;
        state.selectedPrototype = proto.prototypeCode;
        persistCurrentSelection();
        render();
        closeDetalleView();
      });
      wrapEl.appendChild(cardBtn);
    }

    rowEl.appendChild(wrapEl);
    dom.detalleMonthsList.appendChild(rowEl);
  }
}

function renderStatPieSvg(containerEl, slices, ariaLabel) {
  if (!containerEl) return;
  containerEl.innerHTML = "";
  const valid = (slices || []).filter((s) => s.value > 0);
  const total = valid.reduce((acc, s) => acc + s.value, 0);
  if (total <= 0) return;

  const svgNs = "http://www.w3.org/2000/svg";
  const svg = document.createElementNS(svgNs, "svg");
  svg.setAttribute("viewBox", "0 0 220 220");
  svg.setAttribute("class", "stat-pie-svg");
  svg.setAttribute("role", "img");
  svg.setAttribute("aria-label", ariaLabel || "Gráfico de pastel");

  const cx = 110;
  const cy = 110;
  const r = 96;

  if (valid.length === 1) {
    const circle = document.createElementNS(svgNs, "circle");
    circle.setAttribute("cx", String(cx));
    circle.setAttribute("cy", String(cy));
    circle.setAttribute("r", String(r));
    circle.setAttribute("fill", valid[0].color);
    circle.setAttribute("stroke", "#FFFFFF");
    circle.setAttribute("stroke-width", "2");
    svg.appendChild(circle);

    const text = document.createElementNS(svgNs, "text");
    text.setAttribute("x", String(cx));
    text.setAttribute("y", String(cy));
    text.setAttribute("class", "stat-pie-label");
    text.textContent = `${valid[0].percentage}%`;
    svg.appendChild(text);

    containerEl.appendChild(svg);
    return;
  }

  let startDeg = -90;
  valid.forEach((slice, idx) => {
    const sweepDeg =
      idx === valid.length - 1 ? 270 - startDeg : (slice.value / total) * 360;
    const endDeg = startDeg + sweepDeg;

    if (sweepDeg > 0.05) {
      const startRad = (startDeg * Math.PI) / 180;
      const endRad = (endDeg * Math.PI) / 180;
      const x1 = cx + r * Math.cos(startRad);
      const y1 = cy + r * Math.sin(startRad);
      const x2 = cx + r * Math.cos(endRad);
      const y2 = cy + r * Math.sin(endRad);
      const largeArc = sweepDeg > 180 ? 1 : 0;

      const path = document.createElementNS(svgNs, "path");
      path.setAttribute(
        "d",
        `M ${cx} ${cy} L ${x1.toFixed(2)} ${y1.toFixed(2)} A ${r} ${r} 0 ${largeArc} 1 ${x2.toFixed(2)} ${y2.toFixed(2)} Z`
      );
      path.setAttribute("fill", slice.color);
      path.setAttribute("stroke", "#FFFFFF");
      path.setAttribute("stroke-width", "2");
      path.setAttribute("stroke-linejoin", "round");

      const titleEl = document.createElementNS(svgNs, "title");
      titleEl.textContent = `${slice.label}: ${slice.value} (${slice.percentage}%)`;
      path.appendChild(titleEl);
      svg.appendChild(path);

      if (sweepDeg >= 28) {
        const midRad = (((startDeg + endDeg) / 2) * Math.PI) / 180;
        const lx = cx + r * 0.62 * Math.cos(midRad);
        const ly = cy + r * 0.62 * Math.sin(midRad);
        const label = document.createElementNS(svgNs, "text");
        label.setAttribute("x", lx.toFixed(2));
        label.setAttribute("y", ly.toFixed(2));
        label.setAttribute("class", "stat-pie-label");
        label.textContent = `${slice.percentage}%`;
        svg.appendChild(label);
      }
    }

    startDeg = endDeg;
  });

  containerEl.appendChild(svg);
}

function createStatRankRow({ rank, title, countText, metaText, barPercent, sliceColor, isUnspecified }) {
  const row = document.createElement("div");
  row.className = "stat-rank-row";

  const top = document.createElement("div");
  top.className = "stat-rank-top";

  const rankBadge = document.createElement("span");
  rankBadge.className = "stat-rank-badge";
  rankBadge.textContent = `#${rank}`;

  const colorDot = document.createElement("span");
  colorDot.className = "stat-color-dot";
  colorDot.style.backgroundColor = sliceColor;
  colorDot.setAttribute("aria-hidden", "true");

  const titleEl = document.createElement("div");
  titleEl.className = "stat-rank-title" + (isUnspecified ? " is-unspecified" : "");
  titleEl.textContent = title;

  const countBadge = document.createElement("span");
  countBadge.className = "stat-rank-count";
  countBadge.textContent = countText;

  top.appendChild(rankBadge);
  top.appendChild(colorDot);
  top.appendChild(titleEl);
  top.appendChild(countBadge);

  const track = document.createElement("div");
  track.className = "stat-bar-track";
  const fill = document.createElement("div");
  fill.className = "stat-bar-fill";
  fill.style.width = `${Math.max(6, Math.min(100, barPercent))}%`;
  fill.style.backgroundColor = sliceColor;
  track.appendChild(fill);

  const metaEl = document.createElement("div");
  metaEl.className = "stat-rank-meta";
  metaEl.textContent = metaText;

  row.appendChild(top);
  row.appendChild(track);
  row.appendChild(metaEl);
  return row;
}

function renderStatView() {
  const years = getAvailableYears();
  const detailYear = state.selectedYear != null ? state.selectedYear : years[0] ?? null;
  const yearLabel = detailYear != null ? `AÑO ${detailYear}` : "SIN AÑO";
  dom.statHeaderYear.textContent = yearLabel;

  const stats = buildDetainedYearStats(state.allItems, detailYear);
  dom.statKpiDetained.textContent = String(stats.totalDetainedCount);
  dom.statKpiComponents.textContent = String(stats.distinctComponentsCount);
  dom.statKpiReasons.textContent = String(stats.distinctReasonsCount);

  const hasStats = stats.totalDetainedCount > 0;
  dom.statEmptyYear.classList.toggle("hidden", hasStats);
  dom.statComponentsCard.classList.toggle("hidden", !hasStats);
  dom.statReasonsCard.classList.toggle("hidden", !hasStats);

  dom.statComponentsList.innerHTML = "";
  dom.statReasonsList.innerHTML = "";
  if (!hasStats) {
    renderStatPieSvg(dom.statComponentsPie, [], "");
    renderStatPieSvg(dom.statReasonsPie, [], "");
    return;
  }

  const componentSlices = stats.componentStats.map((comp, idx) => ({
    label: comp.componentName,
    value: comp.count,
    percentage: comp.percentage,
    color: STAT_PIE_PALETTE[idx % STAT_PIE_PALETTE.length],
  }));
  renderStatPieSvg(dom.statComponentsPie, componentSlices, "Gráfico de pastel de componentes detenidos");

  const maxCompCount = Math.max(1, ...stats.componentStats.map((c) => c.count));
  stats.componentStats.forEach((comp, idx) => {
    const sliceColor = componentSlices[idx].color;
    const metaText = comp.topReason
      ? `${comp.prototypeCount} prototipos • Motivo principal: ${comp.topReason}`
      : `${comp.prototypeCount} prototipos afectados`;
    dom.statComponentsList.appendChild(
      createStatRankRow({
        rank: idx + 1,
        title: comp.componentName,
        countText: `${comp.count} (${comp.percentage}%)`,
        metaText,
        barPercent: (comp.count * 100) / maxCompCount,
        sliceColor,
        isUnspecified: false,
      })
    );
  });

  const reasonSlices = stats.reasonStats.map((reason, idx) => ({
    label: reason.reasonLabel,
    value: reason.count,
    percentage: reason.percentage,
    color: reason.isUnspecified
      ? STAT_UNSPECIFIED_SLICE_COLOR
      : STAT_PIE_PALETTE[idx % STAT_PIE_PALETTE.length],
  }));
  renderStatPieSvg(dom.statReasonsPie, reasonSlices, "Gráfico de pastel de motivos de detención");

  const maxReasonCount = Math.max(1, ...stats.reasonStats.map((r) => r.count));
  stats.reasonStats.forEach((reason, idx) => {
    const sliceColor = reasonSlices[idx].color;
    const metaText = `${reason.prototypeCount} prototipos • ${reason.componentsSummary}`;
    dom.statReasonsList.appendChild(
      createStatRankRow({
        rank: idx + 1,
        title: reason.reasonLabel,
        countText: `${reason.count} (${reason.percentage}%)`,
        metaText,
        barPercent: (reason.count * 100) / maxReasonCount,
        sliceColor,
        isUnspecified: reason.isUnspecified,
      })
    );
  });
}

function openDetalleView() {
  if (state.isDetalleOpen) return;
  closeAllMenus();
  renderDetalleView();
  state.isDetalleOpen = true;
  dom.appShell.classList.add("is-detalle-open");
  dom.detalleView.setAttribute("aria-hidden", "false");
  try {
    if (!window.history.state || !window.history.state.detalleOpen) {
      window.history.pushState({ detalleOpen: true }, "");
    }
  } catch {
    // Ignorar en entornos sin history API
  }
}

function closeDetalleView({ fromPopState = false } = {}) {
  if (!state.isDetalleOpen) return;
  if (state.isStatOpen) {
    closeStatView({ fromPopState });
  }
  state.isDetalleOpen = false;
  dom.appShell.classList.remove("is-detalle-open");
  dom.detalleView.setAttribute("aria-hidden", "true");
  if (!fromPopState) {
    try {
      if (window.history.state && window.history.state.detalleOpen) {
        window.history.back();
      }
    } catch {
      // Ignorar en entornos sin history API
    }
  }
}

function openStatView() {
  if (state.isStatOpen) return;
  renderStatView();
  state.isStatOpen = true;
  dom.appShell.classList.add("is-stat-open");
  dom.statView.setAttribute("aria-hidden", "false");
  try {
    if (!window.history.state || !window.history.state.statOpen) {
      window.history.pushState({ detalleOpen: true, statOpen: true }, "");
    }
  } catch {
    // Ignorar en entornos sin history API
  }
}

function closeStatView({ fromPopState = false } = {}) {
  if (!state.isStatOpen) return;
  state.isStatOpen = false;
  dom.appShell.classList.remove("is-stat-open");
  dom.statView.setAttribute("aria-hidden", "true");
  if (!fromPopState) {
    try {
      if (window.history.state && window.history.state.statOpen) {
        window.history.back();
      }
    } catch {
      // Ignorar en entornos sin history API
    }
  }
}

function openImageModal(item) {
  if (!item.rawImageUrl) {
    showToast("Este componente no tiene imagen disponible.");
    return;
  }
  dom.modalComponentName.textContent = item.componentName;
  dom.modalComponentMeta.textContent = [item.prototypeCode, item.statusLabel, item.entryDate]
    .filter(Boolean)
    .join(" • ");
  attachImageWithFallbacks(dom.modalFullImage, item.imageCandidates, item.componentName);
  dom.imageModal.classList.remove("hidden");
}

function closeImageModal() {
  dom.imageModal.classList.add("hidden");
}

function applyLoadedItems(items, updatedTime, saved) {
  state.allItems = items;
  state.hasRestoredSavedSelection = true;

  const years = getAvailableYears();
  const targetYear = state.selectedYear != null ? state.selectedYear : saved?.year;
  state.selectedYear = years.includes(targetYear) ? targetYear : null;

  const months = getAvailableMonths(state.selectedYear);
  const targetMonthCode = state.selectedMonth ? state.selectedMonth.code : saved?.monthCode;
  state.selectedMonth = months.find((m) => m.code === targetMonthCode) || null;

  const protos = getAvailablePrototypes(state.selectedYear, state.selectedMonth);
  const targetProto = state.selectedPrototype || saved?.prototypeCode;
  state.selectedPrototype = protos.includes(targetProto) ? targetProto : null;
  state.selectedCliente = state.selectedPrototype ? resolveClienteLabel(getFilteredComponents()) : null;

  persistCurrentSelection();

  state.lastUpdatedTime = updatedTime;
  state.isLoading = false;
  state.errorMessage = null;
}

function hasItemsContentChanged(prevItems, nextItems) {
  if (!Array.isArray(prevItems) || prevItems.length !== nextItems.length) {
    return true;
  }
  for (let i = 0; i < nextItems.length; i += 1) {
    const a = prevItems[i];
    const b = nextItems[i];
    const aHist = Array.isArray(a.statusHistory) ? a.statusHistory : [];
    const bHist = Array.isArray(b.statusHistory) ? b.statusHistory : [];
    if (
      a.historyKey !== b.historyKey ||
      a.status !== b.status ||
      a.statusLabel !== b.statusLabel ||
      (a.stampType || "NONE") !== (b.stampType || "NONE") ||
      a.cliente !== b.cliente ||
      a.rawImageUrl !== b.rawImageUrl ||
      a.entryDate !== b.entryDate ||
      (a.detainReason || "") !== (b.detainReason || "") ||
      aHist.length !== bHist.length
    ) {
      return true;
    }
    for (let j = 0; j < bHist.length; j += 1) {
      if (
        aHist[j].status !== bHist[j].status ||
        aHist[j].statusLabel !== bHist[j].statusLabel ||
        aHist[j].date !== bHist[j].date
      ) {
        return true;
      }
    }
  }
  return false;
}

async function fetchData({ silent = false } = {}) {
  if (state.isFetching) return;
  state.isFetching = true;

  if (!silent) {
    state.isLoading = true;
    state.errorMessage = null;
    render();
  }

  const saved = !state.hasRestoredSavedSelection && state.selectedYear == null ? loadPreferences() : null;
  if (saved) {
    state.musicEnabled = saved.musicEnabled;
  }

  try {
    const controller = new AbortController();
    const timeoutId = setTimeout(() => controller.abort(), 30000);
    const response = await fetch(API_URL, {
      method: "GET",
      redirect: "follow",
      cache: "no-store",
      signal: controller.signal,
    });
    clearTimeout(timeoutId);

    if (!response.ok) {
      throw new Error(`Error del servidor (${response.status})`);
    }

    const rawList = await response.json();
    if (!Array.isArray(rawList)) {
      throw new Error("Formato de respuesta inválido");
    }

    const items = [];
    rawList.forEach((dto, index) => {
      const rawProto = String(dto.prototipo || "").trim();
      const rawComp = String(dto.componente || "").trim();
      if (!rawProto && !rawComp) return;

      const parsed = parsePrototypeCode(rawProto);
      if (!parsed) return;

      const statusInfo = parseStatus(dto.estatus);
      const rawCliente = String(dto.cliente ?? dto.Cliente ?? dto.CLIENTE ?? "").trim();
      const serverHistory = Array.isArray(dto.historial)
        ? dto.historial
            .map((entry) => {
              const entryDate = String(entry?.fecha ?? entry?.date ?? "").trim();
              if (!entryDate) return null;
              const entryStatusInfo = parseStatus(
                entry?.estatus ?? entry?.statusLabel ?? entry?.status
              );
              return {
                status: entryStatusInfo.status,
                statusLabel: entryStatusInfo.label,
                date: entryDate,
              };
            })
            .filter(Boolean)
        : [];
      const serverEntryDate =
        String(dto.fechaCambio || "").trim() || (serverHistory[0]?.date || "");
      const detainReason = String(
        dto.motivo ??
          dto.Motivo ??
          dto.MOTIVO ??
          dto.motivoDetencion ??
          dto.motivo_detencion ??
          dto.razon ??
          dto.observacion ??
          dto.observaciones ??
          ""
      ).trim();
      items.push({
        id: `${parsed.prototypeCode}_${rawComp}_${index}`,
        componentName: rawComp || "SIN NOMBRE",
        prototypeCode: parsed.prototypeCode,
        year: parsed.year,
        month: parsed.month,
        status: statusInfo.status,
        statusLabel: statusInfo.label,
        stampType: statusInfo.stampType,
        cliente: rawCliente || "SIN CLIENTE",
        entryDate: "",
        serverEntryDate,
        serverHistory,
        detainReason,
        rawImageUrl: String(dto.imagen || "").trim(),
        imageCandidates: buildImageCandidates(dto.imagen),
      });
    });

    const queretaroNow = await fetchQueretaroTime();
    const previousItems =
      state.allItems.length > 0 ? state.allItems : loadCachedData()?.items || [];
    const stampedItems = applyStatusTimestamps(items, previousItems, queretaroNow.entryStamp);
    const statusChanges = detectStatusChanges(previousItems, stampedItems);
    const updatedTime = queretaroNow.headerStamp;
    state.lastFetchAt = Date.now();

    const changed = hasItemsContentChanged(state.allItems, stampedItems);
    saveCachedData(stampedItems, updatedTime);

    if (silent && state.allItems.length > 0 && !changed) {
      state.lastUpdatedTime = updatedTime;
      state.errorMessage = null;
      dom.headerMeta.textContent = `${state.allItems.length} registros cargados • Actualizado ${state.lastUpdatedTime}`;
    } else {
      applyLoadedItems(stampedItems, updatedTime, saved);
      render();
    }

    if (statusChanges.length > 0) {
      showStatusChangeAlert(statusChanges);
      notifyWebBrowserIfAllowed(statusChanges);
    }
  } catch (err) {
    if (!silent) {
      state.isLoading = false;
      state.errorMessage =
        err.name === "AbortError"
          ? "Tiempo de espera agotado al conectar con el servidor."
          : err.message || "Error de red inesperado";
      if (state.allItems.length > 0) {
        showToast(state.errorMessage);
      }
      render();
    }
  } finally {
    state.isFetching = false;
    if (state.isLoading) {
      state.isLoading = false;
      render();
    }
  }
}

function effectiveStatusDisplay(item) {
  if (item?.stampType === "MANUFACTURA") return "USE AS IS MFG";
  if (item?.stampType === "INGENIERIA") return "USE AS IS ING";
  return item?.statusLabel || "";
}

function detectStatusChanges(previousItems, newItems) {
  if (!Array.isArray(previousItems) || previousItems.length === 0 || !Array.isArray(newItems)) {
    return [];
  }
  const previousByKey = new Map();
  for (const { key, item } of keyItemsWithOccurrence(previousItems)) {
    previousByKey.set(key, item);
  }
  const changes = [];
  for (const { key, item } of keyItemsWithOccurrence(newItems)) {
    const prev = previousByKey.get(key);
    if (!prev) continue;
    const prevStamp = prev.stampType || "NONE";
    const nextStamp = item.stampType || "NONE";
    if (
      prev.status !== item.status ||
      prev.statusLabel !== item.statusLabel ||
      prevStamp !== nextStamp
    ) {
      changes.push({
        prototypeCode: item.prototypeCode,
        componentName: item.componentName,
        year: item.year,
        month: item.month,
        previousLabel: effectiveStatusDisplay(prev),
        newLabel: effectiveStatusDisplay(item),
        detainReason: String(item.detainReason || "").trim(),
      });
    }
  }
  return changes;
}

let latestAlertTarget = null;

function showStatusChangeAlert(changes) {
  if (!changes || changes.length === 0 || !dom.statusChangeAlert) return;
  latestAlertTarget = changes[0];
  dom.statusChangeAlertTitle.textContent =
    changes.length === 1
      ? `Cambio de estatus: ${changes[0].prototypeCode}`
      : `${changes.length} cambios de estatus detectados`;

  dom.statusChangeAlertList.innerHTML = "";
  changes.slice(0, 4).forEach((ch) => {
    const li = document.createElement("li");
    const baseText = `${ch.prototypeCode} • ${ch.componentName}: ${ch.previousLabel} → ${ch.newLabel}`;
    li.textContent = ch.detainReason ? `${baseText} (${ch.detainReason})` : baseText;
    dom.statusChangeAlertList.appendChild(li);
  });
  if (changes.length > 4) {
    const extraLi = document.createElement("li");
    extraLi.textContent = `y ${changes.length - 4} cambios más…`;
    dom.statusChangeAlertList.appendChild(extraLi);
  }
  dom.statusChangeAlert.classList.remove("hidden");
  showToast(
    changes.length === 1
      ? `${changes[0].prototypeCode} • ${changes[0].componentName}: ${changes[0].previousLabel} → ${changes[0].newLabel}`
      : `${changes.length} cambios de estatus detectados`
  );
}

function closeStatusChangeAlert() {
  if (dom.statusChangeAlert) {
    dom.statusChangeAlert.classList.add("hidden");
  }
}

function requestWebNotificationPermissionOnce() {
  if (typeof Notification === "undefined") return;
  if (Notification.permission === "default") {
    try {
      Notification.requestPermission().catch(() => {});
    } catch {
      // Ignorar en navegadores sin soporte de promesa
    }
  }
}

function notifyWebBrowserIfAllowed(changes) {
  if (!changes || changes.length === 0 || typeof Notification === "undefined") return;
  if (Notification.permission !== "granted") return;

  const first = changes[0];
  const title =
    changes.length === 1
      ? `Cambio de estatus: ${first.prototypeCode}`
      : `${changes.length} cambios de estatus en prototipos`;
  const body =
    changes.length === 1
      ? `${first.componentName}: ${first.previousLabel} → ${first.newLabel}`
      : changes
          .slice(0, 3)
          .map((ch) => `${ch.prototypeCode} • ${ch.componentName}: ${ch.previousLabel} → ${ch.newLabel}`)
          .join("\n");

  const options = {
    body,
    icon: "assets/favicon.jpg",
    badge: "assets/favicon.jpg",
    tag: "status-prototipos-change",
    renotify: true,
  };

  if ("serviceWorker" in navigator) {
    navigator.serviceWorker.ready
      .then((reg) => reg.showNotification(title, options))
      .catch(() => {
        try {
          new Notification(title, options);
        } catch {
          // Ignorar
        }
      });
  } else {
    try {
      new Notification(title, options);
    } catch {
      // Ignorar
    }
  }
}

// Música navideña con respeto a políticas de autoplay del navegador
function syncAudioPlayback() {
  dom.bgMusic.volume = 0.45;
  if (!state.musicEnabled || document.hidden) {
    dom.bgMusic.pause();
    return;
  }
  const playPromise = dom.bgMusic.play();
  if (playPromise && typeof playPromise.catch === "function") {
    playPromise.catch(() => {
      // El navegador espera interacción del usuario; se iniciará al primer clic/toque
    });
  }
}

function setupMusicInteractionUnlock() {
  const unlock = () => {
    if (state.musicEnabled && dom.bgMusic.paused) {
      syncAudioPlayback();
    }
  };
  document.addEventListener("pointerdown", unlock, { once: true });
}

// Efecto ligero de nieve en Canvas para cabecera y pie POTROTIPOS
function startSnowfall(canvas, { color, flakeCount }) {
  const ctx = canvas.getContext("2d");
  if (!ctx) return;

  let width = 0;
  let height = 0;
  let dpr = Math.min(window.devicePixelRatio || 1, 2);
  let flakes = [];
  let elapsed = 0;
  let lastTs = 0;

  function initFlakes() {
    flakes = Array.from({ length: flakeCount }, (_, idx) => {
      const r = 1.6 + Math.random() * 2.5;
      return {
        x: Math.random() * width,
        y: Math.random() * height,
        r,
        speedY: 16 + Math.random() * 22,
        amp: 4 + Math.random() * 7,
        freq: 0.8 + Math.random() * 1.1,
        phase: Math.random() * Math.PI * 2,
        alpha: 0.48 + Math.random() * 0.45,
        isStar: idx % 4 === 0 && r > 2.7,
      };
    });
  }

  function resize() {
    const rect = canvas.getBoundingClientRect();
    width = rect.width;
    height = rect.height;
    dpr = Math.min(window.devicePixelRatio || 1, 2);
    canvas.width = Math.max(1, Math.floor(width * dpr));
    canvas.height = Math.max(1, Math.floor(height * dpr));
    ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
    if (width > 0 && height > 0) initFlakes();
  }

  function frame(ts) {
    if (!document.hidden && width > 0 && height > 0) {
      const dt = lastTs ? Math.min((ts - lastTs) / 1000, 0.034) : 0.016;
      lastTs = ts;
      elapsed += dt;

      ctx.clearRect(0, 0, width, height);
      ctx.fillStyle = color;
      ctx.strokeStyle = color;
      ctx.lineCap = "round";

      for (const f of flakes) {
        f.y += f.speedY * dt;
        if (f.y - f.r > height) {
          f.y = -f.r * 2;
          f.x = (f.x + width * 0.37) % width;
        }
        const drawX = Math.max(-f.r, Math.min(width + f.r, f.x + Math.sin(elapsed * f.freq + f.phase) * f.amp));
        const drawY = f.y;
        ctx.globalAlpha = f.alpha;

        if (f.isStar) {
          const sr = f.r * 1.45;
          const d = sr * 0.7071;
          ctx.lineWidth = f.r * 0.42;
          ctx.beginPath();
          ctx.moveTo(drawX, drawY - sr);
          ctx.lineTo(drawX, drawY + sr);
          ctx.moveTo(drawX - d, drawY - d);
          ctx.lineTo(drawX + d, drawY + d);
          ctx.moveTo(drawX - d, drawY + d);
          ctx.lineTo(drawX + d, drawY - d);
          ctx.stroke();
        } else {
          ctx.beginPath();
          ctx.arc(drawX, drawY, f.r, 0, Math.PI * 2);
          ctx.fill();
        }
      }
      ctx.globalAlpha = 1;
    } else {
      lastTs = ts;
    }
    requestAnimationFrame(frame);
  }

  resize();
  window.addEventListener("resize", resize);
  requestAnimationFrame(frame);
}

let horseAudioCtx = null;
let horseNeighBuffer = null;

function playHorseNeigh() {
  try {
    const AudioCtx = window.AudioContext || window.webkitAudioContext;
    if (!AudioCtx) return;
    if (!horseAudioCtx) {
      horseAudioCtx = new AudioCtx();
    }
    if (horseAudioCtx.state === "suspended") {
      horseAudioCtx.resume().catch(() => {});
    }
    const sampleRate = horseAudioCtx.sampleRate || 22050;
    if (!horseNeighBuffer || horseNeighBuffer.sampleRate !== sampleRate) {
      const durationSec = 1.18;
      const totalSamples = Math.floor(sampleRate * durationSec);
      const buffer = horseAudioCtx.createBuffer(1, totalSamples, sampleRate);
      const data = buffer.getChannelData(0);

      let phase = 0;
      let flutterPhase = 0;
      let noiseState = 0x13579bdf;

      for (let i = 0; i < totalSamples; i += 1) {
        const t = i / sampleRate;
        noiseState = (Math.imul(noiseState, 1664525) + 1013904223) >>> 0;
        const whiteNoise = ((noiseState >>> 16) & 0xffff) / 32768 - 1;

        let sampleVal = 0;
        if (t < 0.9) {
          const baseFreq =
            t < 0.16
              ? 440 + 480 * Math.sin((t / 0.16) * Math.PI * 0.5)
              : (() => {
                  const p = (t - 0.16) / 0.74;
                  return 920 - 540 * (p * p * 0.75 + p * 0.25);
                })();

          const vibratoRate = t < 0.16 ? 18.0 : 15.5;
          const vibratoDepth = t < 0.16 ? 35.0 : 72.0;
          const instFreq = baseFreq + vibratoDepth * Math.sin(2 * Math.PI * vibratoRate * t);
          phase += (2 * Math.PI * instFreq) / sampleRate;

          const h1 = Math.sin(phase);
          const h2 = 0.62 * Math.sin(2 * phase + 0.3);
          const h3 = 0.38 * Math.sin(3 * phase + 0.7);
          const h4 = 0.2 * Math.sin(4 * phase);
          const harmonic = (h1 + h2 + h3 + h4) / 2.1;

          const tremolo =
            t < 0.16
              ? 0.85 + 0.15 * Math.sin(2 * Math.PI * 18.0 * t)
              : 0.56 + 0.44 * Math.sin(2 * Math.PI * 15.5 * t);

          const attack = Math.min(1, Math.max(0, t / 0.025));
          const tailFade = t > 0.76 ? Math.min(1, Math.max(0, (0.9 - t) / 0.14)) : 1;
          const breath = 0.14 * whiteNoise * (1 - (t / 0.9) * 0.4);
          sampleVal = (harmonic * tremolo + breath) * attack * tailFade;
        } else {
          const p = Math.min(1, Math.max(0, (t - 0.9) / 0.28));
          const flutterFreq = 25.0 - 5.0 * p;
          flutterPhase += (2 * Math.PI * flutterFreq) / sampleRate;
          const carrierFreq = 185.0 - 55.0 * p;
          phase += (2 * Math.PI * carrierFreq) / sampleRate;

          const flutterEnv = 0.5 + 0.5 * Math.sin(flutterPhase);
          const snort = 0.55 * Math.sin(phase) + 0.3 * Math.sin(2 * phase) + 0.35 * whiteNoise;
          const fade = Math.exp(-3.4 * p) * Math.min(1, Math.max(0, (1 - p) / 0.25));
          sampleVal = snort * flutterEnv * fade * 0.75;
        }

        data[i] = Math.max(-0.95, Math.min(0.95, sampleVal * 0.78));
      }
      horseNeighBuffer = buffer;
    }

    const source = horseAudioCtx.createBufferSource();
    source.buffer = horseNeighBuffer;
    const gain = horseAudioCtx.createGain();
    gain.gain.value = 0.85;
    source.connect(gain);
    gain.connect(horseAudioCtx.destination);
    source.start();
  } catch {
    // Ignorar en navegadores sin Web Audio API disponible
  }
}

// Caballo POTROTIPOS animado: relincha, patea, gira al frente cada 10s, crines al viento y se sacude al tocarlo
function startAnimatedHorse(canvas) {
  if (!canvas) return;
  const ctx = canvas.getContext("2d");
  if (!ctx) return;

  const COLS = 22;
  const ROWS = 16;
  const REACTION_DURATION_SEC = 1.25;

  function smoothStep(t) {
    const c = Math.max(0, Math.min(1, t));
    return c * c * (3 - 2 * c);
  }

  function evaluateReactionEnvelope(tSec) {
    if (tSec < 0 || tSec >= REACTION_DURATION_SEC) return 0;
    const p = Math.max(0, Math.min(1, tSec / REACTION_DURATION_SEC));
    const attack = smoothStep(p / 0.12);
    const decay = 1 - smoothStep((p - 0.18) / 0.82);
    return Math.max(0, Math.min(1, attack * decay));
  }

  function evaluateReactionShakeOffset(tSec) {
    const env = evaluateReactionEnvelope(tSec);
    if (env <= 0) return [0, 0];
    const shakeX = 0.022 * env * Math.sin(2 * Math.PI * 11.5 * tSec);
    const rearUp = -0.026 * env;
    const bounceY = 0.016 * env * Math.cos(2 * Math.PI * 14.0 * tSec);
    return [shakeX, rearUp + bounceY];
  }

  function evaluateReactionHeadAngleRad(tSec) {
    const env = evaluateReactionEnvelope(tSec);
    if (env <= 0) return 0;
    const tossUp = -0.19 * env;
    const headShake = 0.11 * env * Math.sin(2 * Math.PI * 10.5 * tSec);
    return tossUp + headShake;
  }

  function evaluateReactionLegAngleRad(tSec) {
    const env = evaluateReactionEnvelope(tSec);
    if (env <= 0) return 0;
    return 0.24 * env * (0.55 + 0.45 * Math.sin(2 * Math.PI * 6.5 * tSec));
  }

  function evaluateHeadAngleRad(tSec) {
    const cycle = ((tSec % 5.2) + 5.2) % 5.2;
    if (cycle > 1.85) return 0;
    const p = Math.max(0, Math.min(1, cycle / 1.85));
    const env = Math.sin(Math.PI * p);
    const gesture = Math.sin(Math.PI * 2 * p);
    return 0.072 * env * (0.55 + 0.45 * gesture);
  }

  function evaluateFrontLookFactor(tSec) {
    const cycle = ((tSec % 10.0) + 10.0) % 10.0;
    if (cycle > 2.6) return 0;
    if (cycle < 0.7) return smoothStep(cycle / 0.7);
    if (cycle < 1.85) return 1;
    return 1 - smoothStep((cycle - 1.85) / 0.75);
  }

  function evaluateFrontLegAngleRad(tSec, isUpperLeg) {
    const cycle = ((tSec % 3.4) + 3.4) % 3.4;
    if (cycle > 2.1) {
      const idlePhase = isUpperLeg ? tSec * 2.1 : tSec * 2.1 + 0.9;
      return 0.022 * Math.sin(idlePhase);
    }
    const p = Math.max(0, Math.min(1, cycle / 2.1));
    const env = Math.sin(Math.PI * p);
    const phaseShift = isUpperLeg ? 0.0 : 0.75;
    const kick = Math.sin(Math.PI * 4.0 * p - phaseShift);
    const lift = isUpperLeg ? 0.145 : 0.115;
    return lift * env * (0.45 + 0.55 * kick);
  }

  function bodyWeight(u, v) {
    if (u < 0.08 || u > 0.93 || v < 0.03 || v > 0.70) return 0;
    const leftFade = smoothStep((u - 0.08) / 0.05);
    const rightFade = 1 - smoothStep((u - 0.88) / 0.05);
    const topFade = smoothStep((v - 0.03) / 0.04);
    const bottomFade = 1 - smoothStep((v - 0.63) / 0.07);
    return leftFade * rightFade * topFade * bottomFade;
  }

  function headWeight(u, v) {
    if (u < 0.22 || u > 0.41 || v < 0.04 || v > 0.34) return 0;
    const leftFade = smoothStep((u - 0.22) / 0.05);
    const rightFade = 1 - smoothStep((u - 0.34) / 0.07);
    const topFade = smoothStep((v - 0.04) / 0.05);
    const bottomFade = 1 - smoothStep((v - 0.27) / 0.07);
    return leftFade * rightFade * topFade * bottomFade;
  }

  function frontLegWeight(u, v) {
    if (u < 0.12 || u > 0.385 || v < 0.35 || v > 0.665) return 0;
    const leftFade = smoothStep((u - 0.12) / 0.05);
    const shoulderFade = 1 - smoothStep((u - 0.315) / 0.07);
    const topFade = smoothStep((v - 0.35) / 0.05);
    const bottomFade = 1 - smoothStep((v - 0.605) / 0.06);
    return leftFade * shoulderFade * topFade * bottomFade;
  }

  function maneWeight(u, v) {
    if (u < 0.34 || u > 0.65 || v < 0.04 || v > 0.40) return 0;
    const rootAnchor = smoothStep((u - 0.34) / 0.14);
    const tipFade = 1 - smoothStep((u - 0.59) / 0.06);
    const topFade = smoothStep((v - 0.04) / 0.05);
    const bottomFade = 1 - smoothStep((v - 0.33) / 0.07);
    return rootAnchor * tipFade * topFade * bottomFade;
  }

  function tailWeight(u, v) {
    if (u < 0.665 || u > 0.92 || v < 0.34 || v > 0.72) return 0;
    const rootAnchor = smoothStep((u - 0.665) / 0.09);
    const tipFade = 1 - smoothStep((u - 0.87) / 0.05);
    const topFade = smoothStep((v - 0.34) / 0.06);
    const bottomFade = 1 - smoothStep((v - 0.65) / 0.07);
    return rootAnchor * tipFade * topFade * bottomFade;
  }

  const img = new Image();
  let imgReady = false;
  img.onload = () => {
    imgReady = true;
    resize();
  };
  img.src = "assets/potrotipos-horse.jpg";

  let width = 0;
  let height = 0;
  let dpr = Math.min(window.devicePixelRatio || 1, 2);
  let elapsed = 0;
  let reactionTimer = -1;
  let lastTs = 0;

  const triggerHorseReaction = () => {
    reactionTimer = 0;
    playHorseNeigh();
  };

  canvas.tabIndex = 0;
  canvas.setAttribute("role", "button");
  canvas.addEventListener("click", triggerHorseReaction);
  canvas.addEventListener("keydown", (e) => {
    if (e.key === "Enter" || e.key === " ") {
      e.preventDefault();
      triggerHorseReaction();
    }
  });

  const gridX = new Float32Array((ROWS + 1) * (COLS + 1));
  const gridY = new Float32Array((ROWS + 1) * (COLS + 1));

  function resize() {
    const rect = canvas.getBoundingClientRect();
    width = rect.width;
    height = rect.height;
    dpr = Math.min(window.devicePixelRatio || 1, 2);
    canvas.width = Math.max(1, Math.floor(width * dpr));
    canvas.height = Math.max(1, Math.floor(height * dpr));
  }

  function drawTexturedTriangle(u0, v0, u1, v1, u2, v2, x0, y0, x1, y1, x2, y2) {
    const du1 = u1 - u0;
    const dv1 = v1 - v0;
    const du2 = u2 - u0;
    const dv2 = v2 - v0;
    const det = du1 * dv2 - du2 * dv1;
    if (Math.abs(det) < 1e-6) return;

    const cx = (x0 + x1 + x2) / 3;
    const cy = (y0 + y1 + y2) / 3;
    const expand = (px, py) => {
      const vx = px - cx;
      const vy = py - cy;
      const len = Math.hypot(vx, vy) || 1;
      return [px + (vx / len) * 0.48, py + (vy / len) * 0.48];
    };
    const [ex0, ey0] = expand(x0, y0);
    const [ex1, ey1] = expand(x1, y1);
    const [ex2, ey2] = expand(x2, y2);

    const dx1 = x1 - x0;
    const dx2 = x2 - x0;
    const dy1 = y1 - y0;
    const dy2 = y2 - y0;

    const a = (dx1 * dv2 - dx2 * dv1) / det;
    const c = (dx2 * du1 - dx1 * du2) / det;
    const b = (dy1 * dv2 - dy2 * dv1) / det;
    const d = (dy2 * du1 - dy1 * du2) / det;
    const e = x0 - a * u0 - c * v0;
    const f = y0 - b * u0 - d * v0;

    ctx.save();
    ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
    ctx.beginPath();
    ctx.moveTo(ex0, ey0);
    ctx.lineTo(ex1, ey1);
    ctx.lineTo(ex2, ey2);
    ctx.closePath();
    ctx.clip();
    ctx.setTransform(dpr * a, dpr * b, dpr * c, dpr * d, dpr * e, dpr * f);
    ctx.drawImage(img, 0, 0);
    ctx.restore();
  }

  function frame(ts) {
    if (!document.hidden && width > 0 && height > 0 && imgReady && img.naturalWidth > 0) {
      const dt = lastTs ? Math.min((ts - lastTs) / 1000, 0.034) : 0.016;
      lastTs = ts;
      elapsed += dt;
      if (reactionTimer >= 0) {
        reactionTimer += dt;
        if (reactionTimer > REACTION_DURATION_SEC) {
          reactionTimer = -1;
        }
      }

      const scale = Math.min(width / img.naturalWidth, height / img.naturalHeight);
      const drawW = img.naturalWidth * scale;
      const drawH = img.naturalHeight * scale;
      const drawLeft = (width - drawW) * 0.5;
      const drawTop = (height - drawH) * 0.5;

      const reactionEnv = reactionTimer >= 0 ? evaluateReactionEnvelope(reactionTimer) : 0;
      const [shakeNormX, shakeNormY] =
        reactionTimer >= 0 ? evaluateReactionShakeOffset(reactionTimer) : [0, 0];
      const reactionHeadAngle = reactionTimer >= 0 ? evaluateReactionHeadAngleRad(reactionTimer) : 0;
      const reactionLegAngle = reactionTimer >= 0 ? evaluateReactionLegAngleRad(reactionTimer) : 0;

      const headAngle = evaluateHeadAngleRad(elapsed) + reactionHeadAngle;
      const frontLook = Math.min(1, evaluateFrontLookFactor(elapsed) + reactionEnv * 0.45);
      const upperLegAngle = evaluateFrontLegAngleRad(elapsed, true) + reactionLegAngle;
      const lowerLegAngle = evaluateFrontLegAngleRad(elapsed, false) + reactionLegAngle * 0.85;
      const gust = (0.72 + 0.28 * Math.sin(elapsed * 0.9)) * (1 + 1.55 * reactionEnv);

      const headPivotX = drawLeft + 0.365 * drawW;
      const headPivotY = drawTop + 0.305 * drawH;
      const frontCenterX = drawLeft + 0.348 * drawW;
      const cosH = Math.cos(headAngle);
      const sinH = Math.sin(headAngle);

      const legPivotX = drawLeft + 0.365 * drawW;
      const legPivotY = drawTop + 0.425 * drawH;
      const cosUpperL = Math.cos(upperLegAngle);
      const sinUpperL = Math.sin(upperLegAngle);
      const cosLowerL = Math.cos(lowerLegAngle);
      const sinLowerL = Math.sin(lowerLegAngle);

      for (let row = 0; row <= ROWS; row += 1) {
        const v = row / ROWS;
        const baseY = drawTop + v * drawH;
        for (let col = 0; col <= COLS; col += 1) {
          const u = col / COLS;
          let x = drawLeft + u * drawW;
          let y = baseY;

          if (reactionEnv > 0.001) {
            const bW = bodyWeight(u, v);
            if (bW > 0.001) {
              x += shakeNormX * drawW * bW;
              y += shakeNormY * drawH * bW;
            }
          }

          const headW = headWeight(u, v);
          if (headW > 0.001) {
            if (frontLook > 0.001) {
              const dxToFront = (frontCenterX - x) * 0.34 * frontLook;
              const verticalSquash = (0.18 - v) * drawH * 0.055 * frontLook;
              const muzzleDrop = (Math.max(0, 0.35 - u) / 0.13) * drawH * 0.022 * frontLook;
              x += dxToFront * headW;
              y += (muzzleDrop - verticalSquash) * headW;
            }
            if (headAngle !== 0) {
              const rx = x - headPivotX;
              const ry = y - headPivotY;
              const rotX = headPivotX + rx * cosH - ry * sinH;
              const rotY = headPivotY + rx * sinH + ry * cosH;
              x += (rotX - x) * headW;
              y += (rotY - y) * headW;
            }
          }

          const legW = frontLegWeight(u, v);
          if (legW > 0.001) {
            const upperBlend = 1 - smoothStep((v - 0.44) / 0.1);
            const cosL = cosUpperL * upperBlend + cosLowerL * (1 - upperBlend);
            const sinL = sinUpperL * upperBlend + sinLowerL * (1 - upperBlend);
            const rx = x - legPivotX;
            const ry = y - legPivotY;
            const rotX = legPivotX + rx * cosL - ry * sinL;
            const rotY = legPivotY + rx * sinL + ry * cosL;
            x += (rotX - x) * legW;
            y += (rotY - y) * legW;
          }

          const maneW = maneWeight(u, v);
          if (maneW > 0.001) {
            const wave1 = Math.sin(u * 14 - elapsed * 3.0 + v * 5.2);
            const wave2 = Math.sin(u * 23 - elapsed * 4.7 - v * 4.0);
            const swayX = Math.cos(u * 12 - elapsed * 2.8 + v * 4.0);
            const whip = reactionTimer >= 0 ? Math.sin(reactionTimer * 36 + u * 18) * reactionEnv : 0;
            x += maneW * (gust * drawW * 0.0085 * swayX + drawW * 0.015 * whip);
            y += maneW * (gust * (drawH * 0.023 * wave1 + drawH * 0.010 * wave2) + drawH * 0.020 * whip);
          }

          const tailW = tailWeight(u, v);
          if (tailW > 0.001) {
            const wave1 = Math.sin(u * 13 - elapsed * 2.7 + v * 6.0);
            const wave2 = Math.sin(u * 21 - elapsed * 4.4 - v * 3.5);
            const swayX = Math.sin(v * 10 - elapsed * 2.5);
            const whip = reactionTimer >= 0 ? Math.cos(reactionTimer * 34 + v * 16) * reactionEnv : 0;
            x += tailW * (gust * drawW * 0.010 * swayX + drawW * 0.018 * whip);
            y += tailW * (gust * (drawH * 0.026 * wave1 + drawH * 0.011 * wave2) + drawH * 0.022 * whip);
          }

          const idx = row * (COLS + 1) + col;
          gridX[idx] = x;
          gridY[idx] = y;
        }
      }

      ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
      ctx.clearRect(0, 0, width, height);

      const iw = img.naturalWidth;
      const ih = img.naturalHeight;
      for (let row = 0; row < ROWS; row += 1) {
        const sv0 = (row / ROWS) * ih;
        const sv1 = ((row + 1) / ROWS) * ih;
        for (let col = 0; col < COLS; col += 1) {
          const su0 = (col / COLS) * iw;
          const su1 = ((col + 1) / COLS) * iw;

          const i00 = row * (COLS + 1) + col;
          const i10 = i00 + 1;
          const i01 = i00 + (COLS + 1);
          const i11 = i01 + 1;

          drawTexturedTriangle(
            su0, sv0, su1, sv0, su1, sv1,
            gridX[i00], gridY[i00], gridX[i10], gridY[i10], gridX[i11], gridY[i11]
          );
          drawTexturedTriangle(
            su0, sv0, su1, sv1, su0, sv1,
            gridX[i00], gridY[i00], gridX[i11], gridY[i11], gridX[i01], gridY[i01]
          );
        }
      }

      // Sutil hilo de brisa sedosa acompañando las crines
      ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
      const breezeAlpha = 0.07 + 0.055 * (0.5 + 0.5 * Math.sin(elapsed * 1.4));
      ctx.strokeStyle = `rgba(147, 197, 253, ${breezeAlpha.toFixed(3)})`;
      ctx.lineWidth = 1.1;
      ctx.lineCap = "round";
      const shift = (elapsed * 0.14) % 1;
      const startX = drawLeft + (0.40 + shift * 0.18) * drawW;
      const startY = drawTop + (0.19 + 0.02 * Math.sin(elapsed * 2.6)) * drawH;
      const endX = startX + 0.11 * drawW;
      const endY = startY - 0.015 * drawH + 0.015 * drawH * Math.cos(elapsed * 3.1);
      ctx.beginPath();
      ctx.moveTo(startX, startY);
      ctx.lineTo(endX, endY);
      ctx.stroke();
    } else {
      lastTs = ts;
    }
    requestAnimationFrame(frame);
  }

  resize();
  window.addEventListener("resize", resize);
  requestAnimationFrame(frame);
}

// Inicialización
function init() {
  const prefs = loadPreferences();
  state.musicEnabled = prefs.musicEnabled;

  setupDropdownTrigger(dom.btnDropdownYear, dom.menuYear);
  setupDropdownTrigger(dom.btnDropdownMonth, dom.menuMonth);
  setupDropdownTrigger(dom.btnDropdownPrototype, dom.menuPrototype);

  document.addEventListener("click", closeAllMenus);
  document.addEventListener("keydown", (e) => {
    if (e.key === "Escape") {
      closeAllMenus();
      closeImageModal();
      if (state.isStatOpen) {
        closeStatView();
      } else {
        closeDetalleView();
      }
    }
  });

  window.addEventListener("popstate", () => {
    if (state.isStatOpen) {
      closeStatView({ fromPopState: true });
    } else if (state.isDetalleOpen) {
      closeDetalleView({ fromPopState: true });
    }
  });

  dom.btnRefresh.addEventListener("click", () => {
    requestWebNotificationPermissionOnce();
    fetchData({ silent: false });
  });
  dom.btnRetry.addEventListener("click", () => fetchData({ silent: false }));
  dom.btnDetalle.addEventListener("click", openDetalleView);
  dom.btnDetalleBack.addEventListener("click", () => closeDetalleView());
  dom.btnStat.addEventListener("click", openStatView);
  dom.btnStatBack.addEventListener("click", () => closeStatView());

  if (dom.btnStatusAlertClose) {
    dom.btnStatusAlertClose.addEventListener("click", closeStatusChangeAlert);
  }
  if (dom.btnStatusAlertView) {
    dom.btnStatusAlertView.addEventListener("click", () => {
      if (latestAlertTarget) {
        state.hasRestoredSavedSelection = true;
        state.selectedYear = latestAlertTarget.year;
        state.selectedMonth = latestAlertTarget.month;
        state.selectedPrototype = latestAlertTarget.prototypeCode;
        persistCurrentSelection();
        render();
        if (state.isStatOpen) closeStatView();
        if (state.isDetalleOpen) closeDetalleView();
      }
      closeStatusChangeAlert();
    });
  }

  dom.btnMusicToggle.addEventListener("click", () => {
    state.musicEnabled = !state.musicEnabled;
    persistCurrentSelection();
    render();
    syncAudioPlayback();
  });

  dom.btnCloseModal.addEventListener("click", closeImageModal);
  dom.imageModal.addEventListener("click", (e) => {
    if (e.target === dom.imageModal) closeImageModal();
  });

  document.addEventListener("visibilitychange", () => {
    syncAudioPlayback();
    if (!document.hidden && Date.now() - state.lastFetchAt >= 30000) {
      fetchData({ silent: true });
    }
  });
  setupMusicInteractionUnlock();

  startSnowfall(document.getElementById("snowHeaderCanvas"), {
    color: "#FFFFFF",
    flakeCount: 22,
  });
  startSnowfall(document.getElementById("snowHorseCanvas"), {
    color: "#60A5FA",
    flakeCount: 18,
  });
  startAnimatedHorse(dom.horseCanvas);

  const cached = loadCachedData();
  if (cached) {
    applyLoadedItems(cached.items, cached.lastUpdatedTime, prefs);
    render();
    syncAudioPlayback();
    if (cached.items.some((item) => !item.entryDate || !Array.isArray(item.statusHistory) || item.statusHistory.length === 0)) {
      fetchQueretaroTime()
        .then((now) => {
          const filled = cached.items.map((item) => {
            const entryDate = item.entryDate || now.entryStamp;
            const statusHistory =
              Array.isArray(item.statusHistory) && item.statusHistory.length > 0
                ? item.statusHistory
                : entryDate
                ? [{ status: item.status, statusLabel: item.statusLabel, date: entryDate }]
                : [];
            return { ...item, entryDate, statusHistory };
          });
          saveCachedData(filled, cached.lastUpdatedTime);
          applyLoadedItems(filled, cached.lastUpdatedTime, prefs);
          render();
        })
        .finally(() => {
          fetchData({ silent: true });
        });
    } else {
      fetchData({ silent: true });
    }
  } else {
    render();
    syncAudioPlayback();
    fetchData({ silent: false });
  }

  setInterval(() => {
    if (!document.hidden && !state.isFetching) {
      fetchData({ silent: true });
    }
  }, 60000);
}

init();

if ("serviceWorker" in navigator) {
  window.addEventListener("load", () => {
    let hasReloadedForSw = false;
    navigator.serviceWorker.addEventListener("controllerchange", () => {
      if (!hasReloadedForSw) {
        hasReloadedForSw = true;
        window.location.reload();
      }
    });

    navigator.serviceWorker
      .register("sw.js", { updateViaCache: "none" })
      .then((reg) => {
        reg.update().catch(() => {});
        document.addEventListener("visibilitychange", () => {
          if (!document.hidden) {
            reg.update().catch(() => {});
          }
        });
        reg.onupdatefound = () => {
          const installing = reg.installing;
          if (installing) {
            installing.onstatechange = () => {
              if (installing.state === "installed" && navigator.serviceWorker.controller && !hasReloadedForSw) {
                hasReloadedForSw = true;
                window.location.reload();
              }
            };
          }
        };
      })
      .catch((err) => console.log("SW registration error:", err));
  });
}

