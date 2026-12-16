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

const PROTOTYPE_REGEX = /^PR(\d{2})-\d+([A-Z]+)$/;

const PLACEHOLDER_SVG =
  "data:image/svg+xml;charset=UTF-8," +
  encodeURIComponent(
    `<svg xmlns="http://www.w3.org/2000/svg" width="120" height="120" viewBox="0 0 120 120">
      <rect width="120" height="120" rx="12" fill="#FAF5F5"/>
      <path d="M36 78l16-20 12 14 10-12 14 18H36z" fill="#D6C4C4"/>
      <circle cx="46" cy="44" r="7" fill="#D6C4C4"/>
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

function parseStatus(rawStatus) {
  const rawUpper = String(rawStatus || "").trim().toUpperCase();
  if (!rawUpper) {
    return { status: "OTRO", label: "SIN ESTATUS" };
  }
  const normalized = rawUpper
    .normalize("NFD")
    .replace(/[\u0300-\u036f]/g, "")
    .replace(/[_\s]+/g, " ")
    .trim();

  if (normalized === "VALIDADO") {
    return { status: "VALIDADO", label: "VALIDADO" };
  }
  if (normalized === "NO REVISADO") {
    return { status: "NO_REVISADO", label: "NO REVISADO" };
  }
  if (normalized === "DETENIDO" || normalized === "DETENIDO DIMENSIONES") {
    return { status: "DETENIDO", label: "DETENIDO" };
  }
  return { status: "OTRO", label: rawUpper };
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
      return {
        ...item,
        status: finalStatus,
        statusLabel: finalLabel,
        entryDate: trimmedEntryDate,
        statusHistory: finalHistory,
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
      cliente: item.cliente,
      entryDate: item.entryDate || "",
      statusHistory: Array.isArray(item.statusHistory) ? item.statusHistory : [],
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
};

// Referencias DOM
const dom = {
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
  toastNotice: document.getElementById("toastNotice"),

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
      a.cliente !== b.cliente ||
      a.rawImageUrl !== b.rawImageUrl ||
      a.entryDate !== b.entryDate ||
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
      items.push({
        id: `${parsed.prototypeCode}_${rawComp}_${index}`,
        componentName: rawComp || "SIN NOMBRE",
        prototypeCode: parsed.prototypeCode,
        year: parsed.year,
        month: parsed.month,
        status: statusInfo.status,
        statusLabel: statusInfo.label,
        cliente: rawCliente || "SIN CLIENTE",
        entryDate: "",
        serverEntryDate,
        serverHistory,
        rawImageUrl: String(dto.imagen || "").trim(),
        imageCandidates: buildImageCandidates(dto.imagen),
      });
    });

    const queretaroNow = await fetchQueretaroTime();
    const previousItems =
      state.allItems.length > 0 ? state.allItems : loadCachedData()?.items || [];
    const stampedItems = applyStatusTimestamps(items, previousItems, queretaroNow.entryStamp);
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
    }
  });

  dom.btnRefresh.addEventListener("click", () => fetchData({ silent: false }));
  dom.btnRetry.addEventListener("click", () => fetchData({ silent: false }));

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

