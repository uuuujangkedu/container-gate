(() => {
  'use strict';

  const pb = new PocketBase(window.location.origin);
  pb.autoCancellation(false);

  const state = {
    transactions: [],
    containersByTx: new Map(),
    soundEnabled: localStorage.getItem('cg_sound_enabled') !== 'false',
    newHighlightIds: new Set(),
    lightbox: {
      photos: [],
      index: 0,
      zoom: 1,
    },
    isSubscribed: false,
    reloadTimer: null,
    deferredInstallPrompt: null,
    pendingDeleteTxId: null,
    jadwal: {
      data: null,
      weekOffset: 0,
      showAll: false,
      loading: false,
    },
  };

  // DOM References
  const el = {
    loginView: document.getElementById('loginView'),
    boardView: document.getElementById('boardView'),
    loginForm: document.getElementById('loginForm'),
    loginEmail: document.getElementById('loginEmail'),
    loginPassword: document.getElementById('loginPassword'),
    togglePasswordBtn: document.getElementById('togglePasswordBtn'),
    loginSubmitBtn: document.getElementById('loginSubmitBtn'),
    loginError: document.getElementById('loginError'),

    liveStatusDot: document.getElementById('liveStatusDot'),
    liveStatusText: document.getElementById('liveStatusText'),
    installAppBtn: document.getElementById('installAppBtn'),
    installAppLoginBtn: document.getElementById('installAppLoginBtn'),
    soundToggleBtn: document.getElementById('soundToggleBtn'),
    soundIcon: document.getElementById('soundIcon'),
    jadwalBtn: document.getElementById('jadwalBtn'),
    jadwalBtnText: document.getElementById('jadwalBtnText'),
    refreshBtn: document.getElementById('refreshBtn'),
    exportCsvBtn: document.getElementById('exportCsvBtn'),
    userNameDisplay: document.getElementById('userNameDisplay'),
    userRoleDisplay: document.getElementById('userRoleDisplay'),
    accountSettingsBtn: document.getElementById('accountSettingsBtn'),
    accountSettingsBtnMobile: document.getElementById('accountSettingsBtnMobile'),
    logoutBtn: document.getElementById('logoutBtn'),
    logoutBtnMobile: document.getElementById('logoutBtnMobile'),

    statTotal: document.getElementById('statTotal'),
    statUnprocessed: document.getElementById('statUnprocessed'),
    statIn: document.getElementById('statIn'),
    statInBreakdown: document.getElementById('statInBreakdown'),
    statOut: document.getElementById('statOut'),
    statOutBreakdown: document.getElementById('statOutBreakdown'),
    stat20: document.getElementById('stat20'),
    stat40: document.getElementById('stat40'),
    statFl: document.getElementById('statFl'),
    statMt: document.getElementById('statMt'),

    filterDate: document.getElementById('filterDate'),
    clearDateBtn: document.getElementById('clearDateBtn'),
    filterShift: document.getElementById('filterShift'),
    filterDirection: document.getElementById('filterDirection'),
    filterStatus: document.getElementById('filterStatus'),
    searchInput: document.getElementById('searchInput'),
    resetFiltersBtn: document.getElementById('resetFiltersBtn'),

    loadingState: document.getElementById('loadingState'),
    errorState: document.getElementById('errorState'),
    errorStateMsg: document.getElementById('errorStateMsg'),
    retryLoadBtn: document.getElementById('retryLoadBtn'),
    emptyState: document.getElementById('emptyState'),
    tableWrapper: document.getElementById('tableWrapper'),
    txTableBody: document.getElementById('txTableBody'),
    mobileCardList: document.getElementById('mobileCardList'),

    lightboxModal: document.getElementById('lightboxModal'),
    lightboxTitle: document.getElementById('lightboxTitle'),
    lightboxSubtitle: document.getElementById('lightboxSubtitle'),
    lightboxImage: document.getElementById('lightboxImage'),
    lightboxThumbsBar: document.getElementById('lightboxThumbsBar'),
    lightboxDownloadBtn: document.getElementById('lightboxDownloadBtn'),
    lightboxCloseBtn: document.getElementById('lightboxCloseBtn'),
    zoomOutBtn: document.getElementById('zoomOutBtn'),
    zoomResetBtn: document.getElementById('zoomResetBtn'),
    zoomInBtn: document.getElementById('zoomInBtn'),
    lightboxStage: document.getElementById('lightboxStage'),

    deleteModal: document.getElementById('deleteModal'),
    deleteModalDesc: document.getElementById('deleteModalDesc'),
    deleteCancelBtn: document.getElementById('deleteCancelBtn'),
    deleteConfirmBtn: document.getElementById('deleteConfirmBtn'),

    accountModal: document.getElementById('accountModal'),
    accountForm: document.getElementById('accountForm'),
    accountFeedback: document.getElementById('accountFeedback'),
    accName: document.getElementById('accName'),
    accEmail: document.getElementById('accEmail'),
    accCurrentPass: document.getElementById('accCurrentPass'),
    accNewPass: document.getElementById('accNewPass'),
    accConfirmPass: document.getElementById('accConfirmPass'),
    accountCloseBtn: document.getElementById('accountCloseBtn'),
    accountCancelBtn: document.getElementById('accountCancelBtn'),
    accountSubmitBtn: document.getElementById('accountSubmitBtn'),

    exportModal: document.getElementById('exportModal'),
    exportSummaryInfo: document.getElementById('exportSummaryInfo'),
    exportDirectionSelect: document.getElementById('exportDirectionSelect'),
    exportFormatSelect: document.getElementById('exportFormatSelect'),
    exportCloseBtn: document.getElementById('exportCloseBtn'),
    exportCancelBtn: document.getElementById('exportCancelBtn'),
    exportConfirmBtn: document.getElementById('exportConfirmBtn'),

    jadwalModal: document.getElementById('jadwalModal'),
    jadwalModalTitle: document.getElementById('jadwalModalTitle'),
    jadwalCloseBtn: document.getElementById('jadwalCloseBtn'),
    jadwalPrevBtn: document.getElementById('jadwalPrevBtn'),
    jadwalResetWeekBtn: document.getElementById('jadwalResetWeekBtn'),
    jadwalNextBtn: document.getElementById('jadwalNextBtn'),
    jadwalTabMine: document.getElementById('jadwalTabMine'),
    jadwalTabAll: document.getElementById('jadwalTabAll'),
    jadwalBody: document.getElementById('jadwalBody'),

    toastBanner: document.getElementById('toastBanner'),
  };

  function formatDateYmd(dateObj) {
    const y = dateObj.getFullYear();
    const m = String(dateObj.getMonth() + 1).padStart(2, '0');
    const d = String(dateObj.getDate()).padStart(2, '0');
    return `${y}-${m}-${d}`;
  }

  function addDaysToYmd(ymd, deltaDays) {
    if (!ymd) return '';
    const parts = ymd.split('-').map(Number);
    if (parts.length !== 3) return ymd;
    const d = new Date(parts[0], parts[1] - 1, parts[2]);
    d.setDate(d.getDate() + deltaDays);
    return formatDateYmd(d);
  }

  function getActiveShiftDateString() {
    const now = new Date();
    // Shift MALAM runs 20:00 - 08:00: between 00:00 and 07:59, active shift started yesterday
    if (now.getHours() < 8) {
      now.setDate(now.getDate() - 1);
    }
    return formatDateYmd(now);
  }

  function getDisplayHour(displayTime) {
    const str = String(displayTime || '').trim();
    const parts = str.split(':');
    const h = parseInt(parts[0], 10);
    return Number.isFinite(h) ? h : -1;
  }

  /**
   * Computes the operational Shift Date and Shift Type (PAGI 08:00-20:00 / MALAM 20:00-08:00)
   * plus whether a transaction crossed midnight (+1 day) relative to its shift start date.
   */
  function getShiftMeta(tx) {
    const actualDate = String(tx.shift_date || '').trim();
    const hour = getDisplayHour(tx.display_time);
    let shiftType = tx.shift_type || 'PAGI';
    if (hour >= 8 && hour < 20) {
      shiftType = 'PAGI';
    } else if (hour >= 20 || (hour >= 0 && hour < 8)) {
      shiftType = 'MALAM';
    }
    const isNextDay = shiftType === 'MALAM' && hour >= 0 && hour < 8;
    const shiftStartDate = isNextDay ? addDaysToYmd(actualDate, -1) : actualDate;
    const shiftWindow = shiftType === 'PAGI'
      ? `${shiftStartDate} 08:00 - 20:00`
      : `${shiftStartDate} 20:00 - ${addDaysToYmd(shiftStartDate, 1)} 08:00`;

    return {
      actualDate,
      shiftStartDate,
      shiftType,
      shiftLabel: shiftType === 'PAGI' ? 'PAGI (08:00-20:00)' : 'MALAM (20:00-08:00)',
      shiftWindow,
      isNextDay,
    };
  }

  let toastTimeout = null;
  function showToast(message) {
    el.toastBanner.textContent = message;
    el.toastBanner.classList.remove('hidden');
    clearTimeout(toastTimeout);
    toastTimeout = setTimeout(() => {
      el.toastBanner.classList.add('hidden');
    }, 2400);
  }

  function playNotificationChime() {
    if (!state.soundEnabled) return;
    try {
      const AudioCtx = window.AudioContext || window.webkitAudioContext;
      if (!AudioCtx) return;
      const ctx = new AudioCtx();
      const now = ctx.currentTime;

      const osc1 = ctx.createOscillator();
      const gain1 = ctx.createGain();
      osc1.type = 'sine';
      osc1.frequency.setValueAtTime(660, now);
      gain1.gain.setValueAtTime(0.08, now);
      gain1.gain.exponentialRampToValueAtTime(0.001, now + 0.18);
      osc1.connect(gain1);
      gain1.connect(ctx.destination);
      osc1.start(now);
      osc1.stop(now + 0.19);

      const osc2 = ctx.createOscillator();
      const gain2 = ctx.createGain();
      osc2.type = 'sine';
      osc2.frequency.setValueAtTime(880, now + 0.12);
      gain2.gain.setValueAtTime(0.08, now + 0.12);
      gain2.gain.exponentialRampToValueAtTime(0.001, now + 0.34);
      osc2.connect(gain2);
      gain2.connect(ctx.destination);
      osc2.start(now + 0.12);
      osc2.stop(now + 0.35);
    } catch (_) {
      // Browser autoplay restriction before user interaction
    }
  }

  function updateSoundButtonUI() {
    el.soundToggleBtn.setAttribute('aria-pressed', String(state.soundEnabled));
    el.soundIcon.textContent = state.soundEnabled ? 'Suara: Aktif' : 'Suara: Mati';
  }

  function setLiveStatus(connected, text) {
    el.liveStatusText.textContent = text;
    el.liveStatusDot.className = connected
      ? 'w-2 h-2 rounded-full bg-emerald-400'
      : 'w-2 h-2 rounded-full bg-amber-400';
  }

  function compactCode(str) {
    return String(str ?? '').toUpperCase().replace(/\s+/g, '');
  }

  function escapeHtml(str) {
    return String(str ?? '')
      .replace(/&/g, '&amp;')
      .replace(/</g, '&lt;')
      .replace(/>/g, '&gt;')
      .replace(/"/g, '&quot;')
      .replace(/'/g, '&#39;');
  }

  async function copyToClipboard(text, buttonEl) {
    if (!text) return;
    try {
      await navigator.clipboard.writeText(text);
    } catch (_) {
      const ta = document.createElement('textarea');
      ta.value = text;
      ta.style.position = 'fixed';
      ta.style.opacity = '0';
      document.body.appendChild(ta);
      ta.select();
      document.execCommand('copy');
      document.body.removeChild(ta);
    }
    showToast(`Disalin: ${text}`);
    if (buttonEl) {
      const original = buttonEl.textContent;
      buttonEl.textContent = 'Disalin';
      buttonEl.classList.add('bg-emerald-50', 'text-emerald-800', 'border-emerald-300');
      setTimeout(() => {
        buttonEl.textContent = original;
        buttonEl.classList.remove('bg-emerald-50', 'text-emerald-800', 'border-emerald-300');
      }, 1100);
    }
  }

  function getFileUrl(record, filename, thumb) {
    if (!record || !filename) return '';
    return pb.files.getURL(record, filename, thumb ? { thumb } : undefined);
  }

  function getFilteredTransactions() {
    const selectedDate = el.filterDate.value.trim();
    const selectedShift = el.filterShift.value;
    const selectedDirection = el.filterDirection ? el.filterDirection.value : 'ALL';
    const selectedStatus = el.filterStatus.value;
    const query = el.searchInput.value.trim().toLowerCase();

    return state.transactions.filter((tx) => {
      const meta = getShiftMeta(tx);
      if (selectedShift !== 'ALL' && meta.shiftType !== selectedShift) return false;
      if (selectedDate) {
        if (selectedShift === 'MALAM') {
          // Shift MALAM on date D covers D 20:00-23:59 AND (D+1) 00:00-07:59
          if (meta.shiftStartDate !== selectedDate) return false;
        } else if (selectedShift === 'PAGI') {
          if (meta.actualDate !== selectedDate) return false;
        } else {
          // ALL shifts on date D: match either actual date D or active shift starting on D
          if (meta.shiftStartDate !== selectedDate && meta.actualDate !== selectedDate) return false;
        }
      }
      if (selectedDirection !== 'ALL' && tx.direction !== selectedDirection) return false;
      if (selectedStatus === 'PENDING' && tx.is_processed_by_planner) return false;
      if (selectedStatus === 'DONE' && !tx.is_processed_by_planner) return false;

      if (query) {
        const items = state.containersByTx.get(tx.id) || [];
        const haystack = [
          tx.license_plate,
          compactCode(tx.license_plate),
          tx.officer_name,
          tx.display_time,
          tx.shift_date,
          ...items.flatMap((c) => [c.container_number, compactCode(c.container_number), c.iso_code, resolveContainerType(c)]),
        ]
          .filter(Boolean)
          .join(' ')
          .toLowerCase();
        if (!haystack.includes(query)) return false;
      }
      return true;
    });
  }

  function updateSummaryStats(rows) {
    let in20 = 0;
    let in40 = 0;
    let out20 = 0;
    let out40 = 0;
    let unprocessed = 0;
    let flCount = 0;
    let mtCount = 0;

    for (const tx of rows) {
      if (!tx.is_processed_by_planner) unprocessed++;

      const items = state.containersByTx.get(tx.id) || [];
      for (const c of items) {
        if (tx.direction === 'IN') {
          if (c.size_feet === "20'") in20++;
          else if (c.size_feet === "40'") in40++;
        } else if (tx.direction === 'OUT') {
          if (c.size_feet === "20'") out20++;
          else if (c.size_feet === "40'") out40++;
        }
        if (c.load_status === 'FL') flCount++;
        else if (c.load_status === 'MT') mtCount++;
      }
    }

    const inCount = in20 + in40;
    const outCount = out20 + out40;
    const size20 = in20 + out20;
    const size40 = in40 + out40;

    el.statTotal.textContent = String(rows.length);
    el.statUnprocessed.textContent = String(unprocessed);
    el.statIn.textContent = String(inCount);
    if (el.statInBreakdown) el.statInBreakdown.textContent = `${in20}x20' | ${in40}x40'`;
    el.statOut.textContent = String(outCount);
    if (el.statOutBreakdown) el.statOutBreakdown.textContent = `${out20}x20' | ${out40}x40'`;
    el.stat20.textContent = String(size20);
    el.stat40.textContent = String(size40);
    el.statFl.textContent = String(flCount);
    el.statMt.textContent = String(mtCount);
  }

  function collectTxPhotos(tx, items) {
    const photos = [];
    if (tx.truck_photo) {
      photos.push({
        label: `Truk (${tx.license_plate})`,
        thumbUrl: getFileUrl(tx, tx.truck_photo, '200x200'),
        fullUrl: getFileUrl(tx, tx.truck_photo),
        filename: `${tx.license_plate.replace(/\s+/g, '_')}_truk.jpg`,
      });
    }
    items.forEach((item, idx) => {
      if (item.container_photo) {
        photos.push({
          label: `Kontainer ${item.sequence_order || idx + 1} (${item.container_number})`,
          thumbUrl: getFileUrl(item, item.container_photo, '200x200'),
          fullUrl: getFileUrl(item, item.container_photo),
          filename: `${item.container_number}_kontainer${item.sequence_order || idx + 1}.jpg`,
        });
      }
    });
    return photos;
  }

  function resolveContainerType(item) {
    const saved = String(item?.container_type || '').trim().toUpperCase();
    if (saved) return saved;
    const code = String(item?.iso_code || '').trim().toUpperCase();
    if (code.length < 3) return 'DRY';
    const heightChar = code[1];
    const groupChar = code[2];
    if (groupChar === 'R') return 'RFR';
    if (groupChar === 'T') return 'TNK';
    if (groupChar === 'U') return 'OT';
    if (groupChar === 'P') return 'FR';
    if (heightChar === '5') return 'HC';
    return 'DRY';
  }

  function renderContainerMarkup(item) {
    const isoValidBadge = item.is_iso_valid
      ? '<span class="inline-flex items-center px-1.5 py-0.5 rounded text-[11px] font-semibold bg-emerald-50 text-emerald-800 border border-emerald-200" title="Digit cek ISO 6346 valid">ISO Valid</span>'
      : '<span class="inline-flex items-center px-1.5 py-0.5 rounded text-[11px] font-semibold bg-amber-50 text-amber-800 border border-amber-300" title="Perlu verifikasi manual">Cek ISO</span>';

    const containerType = resolveContainerType(item);
    const typeClass =
      containerType === 'RFR'
        ? 'bg-sky-50 text-sky-800 border border-sky-200'
        : containerType === 'HC'
          ? 'bg-indigo-50 text-indigo-800 border border-indigo-200'
          : 'bg-slate-100 text-slate-700 border border-slate-200';

    const isoMeta = item.iso_code
      ? `${escapeHtml(item.iso_code)} (${escapeHtml(item.size_feet)})`
      : escapeHtml(item.size_feet);

    const loadClass =
      item.load_status === 'FL'
        ? 'bg-slate-800 text-white'
        : 'bg-slate-100 text-slate-700 border border-slate-300';

    const containerCode = compactCode(item.container_number);
    return `
      <div class="flex flex-wrap items-center gap-2 py-1">
        <span class="inline-flex items-center justify-center w-5 h-5 rounded bg-slate-100 text-[11px] font-bold text-slate-600 shrink-0">${escapeHtml(item.sequence_order)}</span>
        <span class="font-mono font-bold text-slate-900 tracking-wide">${escapeHtml(containerCode)}</span>
        <button
          type="button"
          data-copy="${escapeHtml(containerCode)}"
          aria-label="Salin nomor kontainer ${escapeHtml(containerCode)}"
          class="min-h-[28px] px-2 py-0.5 rounded border border-slate-300 bg-white hover:bg-slate-100 text-[11px] font-semibold text-slate-700 transition-colors"
        >Salin</button>
        ${isoValidBadge}
        <span class="font-mono text-xs text-slate-600">${isoMeta}</span>
        <span class="px-1.5 py-0.5 rounded text-[11px] font-bold ${typeClass}">${escapeHtml(containerType)}</span>
        <span class="px-1.5 py-0.5 rounded text-[11px] font-bold ${loadClass}">${escapeHtml(item.load_status)}</span>
      </div>
    `;
  }

  function renderPhotosMarkup(tx, photos) {
    if (!photos.length) {
      return '<span class="text-xs text-slate-400">Tanpa foto</span>';
    }
    return `
      <div class="flex flex-wrap items-center gap-2">
        ${photos
          .map(
            (p, idx) => `
          <button
            type="button"
            data-lightbox-tx="${escapeHtml(tx.id)}"
            data-lightbox-idx="${idx}"
            aria-label="Lihat foto ${escapeHtml(p.label)}"
            class="group relative w-12 h-12 rounded-lg overflow-hidden border border-slate-300 hover:border-cargo-600 bg-slate-100 shrink-0 transition-colors"
          >
            <img
              src="${escapeHtml(p.thumbUrl)}"
              alt="${escapeHtml(p.label)}"
              width="48"
              height="48"
              loading="lazy"
              class="w-full h-full object-cover"
            />
          </button>`
          )
          .join('')}
      </div>
    `;
  }

  function renderBoard() {
    const filtered = getFilteredTransactions();
    updateSummaryStats(filtered);

    el.loadingState.classList.add('hidden');
    el.errorState.classList.add('hidden');

    if (filtered.length === 0) {
      el.emptyState.classList.remove('hidden');
      el.tableWrapper.classList.add('hidden');
      el.mobileCardList.classList.add('hidden');
      return;
    }

    el.emptyState.classList.add('hidden');
    el.tableWrapper.classList.remove('hidden');
    el.tableWrapper.classList.add('hidden', 'md:block');
    el.mobileCardList.classList.remove('hidden');
    el.mobileCardList.classList.add('md:hidden');

    // Desktop table rows
    el.txTableBody.innerHTML = filtered
      .map((tx) => {
        const items = (state.containersByTx.get(tx.id) || []).slice().sort((a, b) => a.sequence_order - b.sequence_order);
        const photos = collectTxPhotos(tx, items);
        const dirBadge =
          tx.direction === 'IN'
            ? '<span class="inline-flex items-center px-2 py-0.5 rounded text-xs font-bold bg-emerald-50 text-emerald-800 border border-emerald-200">IN</span>'
            : '<span class="inline-flex items-center px-2 py-0.5 rounded text-xs font-bold bg-blue-50 text-blue-800 border border-blue-200">OUT</span>';

        const rowClasses = [
          'transition-colors hover:bg-slate-50',
          tx.is_processed_by_planner ? 'row-processed' : '',
          state.newHighlightIds.has(tx.id) ? 'row-new' : '',
        ]
          .filter(Boolean)
          .join(' ');

        const checkboxId = `chk-desktop-${tx.id}`;
        const meta = getShiftMeta(tx);
        const dayChangeBadge = meta.isNextDay
          ? '<span class="inline-flex items-center px-1.5 py-0.5 rounded text-[10px] font-bold bg-amber-50 text-amber-800 border border-amber-300 mt-1">Ganti Hari</span>'
          : '';

        return `
          <tr class="${rowClasses}" data-tx-row="${escapeHtml(tx.id)}">
            <td class="py-3.5 pl-4 pr-2 align-top">
              <label for="${checkboxId}" class="inline-flex items-center gap-2 min-h-[36px] select-none">
                <input
                  id="${checkboxId}"
                  type="checkbox"
                  data-toggle-processed="${escapeHtml(tx.id)}"
                  ${tx.is_processed_by_planner ? 'checked' : ''}
                  class="w-4 h-4 rounded border-slate-400 text-cargo-600 focus:ring-cargo-600"
                />
                <span class="text-xs font-semibold ${tx.is_processed_by_planner ? 'text-emerald-700' : 'text-slate-700'}">
                  ${tx.is_processed_by_planner ? 'Sudah' : 'Belum'}
                </span>
              </label>
            </td>
            <td class="py-3.5 px-3 align-top whitespace-nowrap">
              <div class="flex items-center gap-2">
                <span class="font-mono font-bold text-slate-900">${escapeHtml(tx.display_time)}</span>
                ${dirBadge}
              </div>
              <div class="text-xs text-slate-500 mt-1">${escapeHtml(meta.actualDate)} / ${escapeHtml(meta.shiftType)}</div>
              ${dayChangeBadge}
            </td>
            <td class="py-3.5 px-3 align-top whitespace-nowrap">
              <div class="flex items-center gap-2">
                <span class="font-mono font-bold text-slate-900 text-[15px]">${escapeHtml(compactCode(tx.license_plate))}</span>
                <button
                  type="button"
                  data-copy="${escapeHtml(compactCode(tx.license_plate))}"
                  aria-label="Salin nomor polisi ${escapeHtml(compactCode(tx.license_plate))}"
                  class="min-h-[28px] px-2 py-0.5 rounded border border-slate-300 bg-white hover:bg-slate-100 text-[11px] font-semibold text-slate-700 transition-colors"
                >Salin</button>
              </div>
            </td>
            <td class="py-3.5 px-3 align-top">
              ${
                items.length
                  ? `<div class="divide-y divide-slate-100">${items.map(renderContainerMarkup).join('')}</div>`
                  : '<span class="text-xs text-slate-400">Menunggu item kontainer...</span>'
              }
            </td>
            <td class="py-3.5 px-3 align-top">
              ${renderPhotosMarkup(tx, photos)}
            </td>
            <td class="py-3.5 px-3 align-top">
              <div class="text-sm font-medium text-slate-800">${escapeHtml(tx.officer_name)}</div>
            </td>
            <td class="py-3.5 pl-2 pr-4 align-top text-right whitespace-nowrap">
              <button
                type="button"
                data-delete-tx="${escapeHtml(tx.id)}"
                aria-label="Hapus transaksi ${escapeHtml(compactCode(tx.license_plate))}"
                class="min-h-[32px] px-2.5 py-1 rounded border border-red-200 bg-red-50 hover:bg-red-100 text-xs font-semibold text-red-700 transition-colors"
              >Hapus</button>
            </td>
          </tr>
        `;
      })
      .join('');

    // Mobile cards
    el.mobileCardList.innerHTML = filtered
      .map((tx) => {
        const items = (state.containersByTx.get(tx.id) || []).slice().sort((a, b) => a.sequence_order - b.sequence_order);
        const photos = collectTxPhotos(tx, items);
        const dirBadge =
          tx.direction === 'IN'
            ? '<span class="inline-flex items-center px-2 py-0.5 rounded text-xs font-bold bg-emerald-50 text-emerald-800 border border-emerald-200">IN</span>'
            : '<span class="inline-flex items-center px-2 py-0.5 rounded text-xs font-bold bg-blue-50 text-blue-800 border border-blue-200">OUT</span>';

        const checkboxId = `chk-mobile-${tx.id}`;
        const meta = getShiftMeta(tx);
        const cardClasses = [
          'p-4 space-y-3',
          tx.is_processed_by_planner ? 'row-processed' : '',
          state.newHighlightIds.has(tx.id) ? 'row-new' : '',
        ]
          .filter(Boolean)
          .join(' ');

        return `
          <article class="${cardClasses}">
            <div class="flex items-start justify-between gap-2">
              <div class="flex items-center gap-2 flex-wrap">
                <span class="font-mono font-bold text-base text-slate-900">${escapeHtml(compactCode(tx.license_plate))}</span>
                <button
                  type="button"
                  data-copy="${escapeHtml(compactCode(tx.license_plate))}"
                  class="min-h-[32px] px-2.5 py-1 rounded border border-slate-300 bg-white text-xs font-semibold text-slate-700"
                >Salin</button>
                ${dirBadge}
              </div>
              <div class="text-right shrink-0">
                <div class="font-mono font-bold text-sm text-slate-900">${escapeHtml(tx.display_time)}</div>
                <div class="text-[11px] text-slate-500">${escapeHtml(meta.actualDate)} / ${escapeHtml(meta.shiftType)}${meta.isNextDay ? ' (Ganti Hari)' : ''}</div>
              </div>
            </div>

            <div class="border-t border-slate-100 pt-2 divide-y divide-slate-100">
              ${
                items.length
                  ? items.map(renderContainerMarkup).join('')
                  : '<span class="text-xs text-slate-400">Menunggu item kontainer...</span>'
              }
            </div>

            <div class="flex flex-wrap items-center justify-between gap-3 pt-1">
              ${renderPhotosMarkup(tx, photos)}
              <div class="flex flex-wrap items-center gap-2 ml-auto">
                <span class="text-xs text-slate-600">Petugas: <strong class="text-slate-800">${escapeHtml(tx.officer_name)}</strong></span>
                <label for="${checkboxId}" class="inline-flex items-center gap-2 min-h-[40px] px-3 rounded-lg border border-slate-300 bg-white">
                  <input
                    id="${checkboxId}"
                    type="checkbox"
                    data-toggle-processed="${escapeHtml(tx.id)}"
                    ${tx.is_processed_by_planner ? 'checked' : ''}
                    class="w-4 h-4 rounded border-slate-400 text-cargo-600"
                  />
                  <span class="text-xs font-semibold text-slate-800">Sudah Diinput</span>
                </label>
                <button
                  type="button"
                  data-delete-tx="${escapeHtml(tx.id)}"
                  aria-label="Hapus transaksi ${escapeHtml(compactCode(tx.license_plate))}"
                  class="min-h-[40px] px-3 rounded-lg border border-red-200 bg-red-50 hover:bg-red-100 text-xs font-semibold text-red-700"
                >Hapus</button>
              </div>
            </div>
          </article>
        `;
      })
      .join('');
  }

  async function loadAllData({ silent = false } = {}) {
    if (!silent) {
      el.loadingState.classList.remove('hidden');
      el.errorState.classList.add('hidden');
      el.emptyState.classList.add('hidden');
      el.tableWrapper.classList.add('hidden');
      el.mobileCardList.classList.add('hidden');
    }

    try {
      const [transactions, containers] = await Promise.all([
        pb.collection('gate_transactions').getFullList({
          sort: '-created',
          batch: 200,
        }),
        pb.collection('container_items').getFullList({
          sort: 'sequence_order',
          batch: 500,
        }),
      ]);

      const byTx = new Map();
      for (const c of containers) {
        if (!byTx.has(c.transaction)) byTx.set(c.transaction, []);
        byTx.get(c.transaction).push(c);
      }

      state.transactions = transactions;
      state.containersByTx = byTx;
      renderBoard();
    } catch (err) {
      if (err && (err.status === 401 || err.status === 403)) {
        handleLogout();
        return;
      }
      el.loadingState.classList.add('hidden');
      el.errorState.classList.remove('hidden');
      el.errorStateMsg.textContent = err?.message || 'Periksa koneksi jaringan ke server PocketBase.';
    }
  }

  function scheduleSilentReload() {
    clearTimeout(state.reloadTimer);
    state.reloadTimer = setTimeout(() => {
      loadAllData({ silent: true });
    }, 300);
  }

  async function startRealtimeSubscriptions() {
    if (state.isSubscribed) return;
    setLiveStatus(false, 'Menyambung...');
    try {
      await pb.collection('gate_transactions').subscribe('*', (e) => {
        if (e.action === 'create') {
          state.newHighlightIds.add(e.record.id);
          setTimeout(() => state.newHighlightIds.delete(e.record.id), 3000);
          playNotificationChime();
          showToast(`Truk baru: ${e.record.license_plate} (${e.record.direction})`);
        }
        scheduleSilentReload();
      });

      await pb.collection('container_items').subscribe('*', () => {
        scheduleSilentReload();
      });

      state.isSubscribed = true;
      setLiveStatus(true, 'Terhubung Live');
    } catch (_) {
      state.isSubscribed = false;
      setLiveStatus(false, 'Mode Manual');
    }
  }

  async function stopRealtimeSubscriptions() {
    if (!state.isSubscribed) return;
    try {
      await pb.collection('gate_transactions').unsubscribe('*');
      await pb.collection('container_items').unsubscribe('*');
    } catch (_) {
      // Ignore cleanup errors
    }
    state.isSubscribed = false;
  }

  async function toggleProcessed(txId, checked, inputEl) {
    const tx = state.transactions.find((t) => t.id === txId);
    if (!tx) return;

    const previous = Boolean(tx.is_processed_by_planner);
    tx.is_processed_by_planner = checked;
    renderBoard();

    try {
      await pb.collection('gate_transactions').update(txId, {
        is_processed_by_planner: checked,
      });
      showToast(checked ? `Ditandai sudah diinput: ${tx.license_plate}` : `Status dikembalikan: ${tx.license_plate}`);
    } catch (err) {
      tx.is_processed_by_planner = previous;
      if (inputEl) inputEl.checked = previous;
      renderBoard();
      showToast(`Gagal memperbarui status: ${err?.message || 'Coba lagi'}`);
    }
  }

  function openLightbox(txId, photoIndex) {
    const tx = state.transactions.find((t) => t.id === txId);
    if (!tx) return;
    const items = (state.containersByTx.get(tx.id) || []).slice().sort((a, b) => a.sequence_order - b.sequence_order);
    const photos = collectTxPhotos(tx, items);
    if (!photos.length) return;

    state.lightbox.photos = photos;
    state.lightbox.index = Math.max(0, Math.min(photoIndex, photos.length - 1));
    state.lightbox.zoom = 1;
    renderLightboxContent();
    el.lightboxModal.classList.remove('hidden');
    document.body.style.overflow = 'hidden';
    el.lightboxCloseBtn.focus();
  }

  function renderLightboxContent() {
    const { photos, index, zoom } = state.lightbox;
    const current = photos[index];
    if (!current) return;

    el.lightboxTitle.textContent = current.label;
    el.lightboxSubtitle.textContent = `Foto ${index + 1} dari ${photos.length} - Klik foto atau gunakan tombol +/- untuk zoom`;
    el.lightboxImage.src = current.fullUrl;
    el.lightboxImage.alt = current.label;
    el.lightboxImage.style.transform = `scale(${zoom})`;
    el.zoomResetBtn.textContent = `${Math.round(zoom * 100)}%`;
    el.lightboxDownloadBtn.href = current.fullUrl;
    el.lightboxDownloadBtn.setAttribute('download', current.filename);

    if (photos.length > 1) {
      el.lightboxThumbsBar.classList.remove('hidden');
      el.lightboxThumbsBar.innerHTML = photos
        .map(
          (p, i) => `
          <button
            type="button"
            data-lightbox-switch="${i}"
            class="min-h-[36px] px-3 py-1 rounded-lg text-xs font-semibold shrink-0 border transition-colors ${
              i === index
                ? 'bg-cargo-600 text-white border-cargo-600'
                : 'bg-slate-800 text-slate-200 border-slate-700 hover:bg-slate-700'
            }"
          >${escapeHtml(p.label)}</button>`
        )
        .join('');
    } else {
      el.lightboxThumbsBar.classList.add('hidden');
    }
  }

  function setLightboxZoom(nextZoom) {
    state.lightbox.zoom = Math.max(0.5, Math.min(4, Number(nextZoom.toFixed(2))));
    el.lightboxImage.style.transform = `scale(${state.lightbox.zoom})`;
    el.zoomResetBtn.textContent = `${Math.round(state.lightbox.zoom * 100)}%`;
  }

  function closeLightbox() {
    el.lightboxModal.classList.add('hidden');
    document.body.style.overflow = '';
  }

  function openDeleteModal(txId) {
    const tx = state.transactions.find((t) => t.id === txId);
    if (!tx) return;
    const items = (state.containersByTx.get(tx.id) || []).slice().sort((a, b) => a.sequence_order - b.sequence_order);
    const plate = compactCode(tx.license_plate);
    const containers = items.map((c) => compactCode(c.container_number)).filter(Boolean).join(', ');
    state.pendingDeleteTxId = txId;
    el.deleteModalDesc.textContent = containers
      ? `Anda akan menghapus transaksi ${plate} (${containers}) jam ${tx.display_time}.`
      : `Anda akan menghapus transaksi ${plate} jam ${tx.display_time}.`;
    el.deleteModal.classList.remove('hidden');
    document.body.style.overflow = 'hidden';
    el.deleteCancelBtn.focus();
  }

  function closeDeleteModal() {
    state.pendingDeleteTxId = null;
    el.deleteModal.classList.add('hidden');
    document.body.style.overflow = '';
  }

  function openAccountModal() {
    const rec = pb.authStore.record;
    if (!rec) return;
    el.accName.value = rec.name || '';
    el.accEmail.value = rec.email || '';
    el.accCurrentPass.value = '';
    el.accNewPass.value = '';
    el.accConfirmPass.value = '';
    el.accountFeedback.classList.add('hidden');
    el.accountModal.classList.remove('hidden');
    document.body.style.overflow = 'hidden';
    el.accEmail.focus();
  }

  function closeAccountModal() {
    el.accountModal.classList.add('hidden');
    document.body.style.overflow = '';
  }

  function showAccountFeedback(ok, message) {
    el.accountFeedback.textContent = message;
    el.accountFeedback.className = ok
      ? 'rounded-lg border border-emerald-200 bg-emerald-50 text-emerald-800 px-3.5 py-2.5 text-xs font-medium'
      : 'rounded-lg border border-red-200 bg-red-50 text-red-800 px-3.5 py-2.5 text-xs font-medium';
  }

  async function confirmDeleteTransaction() {
    const txId = state.pendingDeleteTxId;
    if (!txId) return;
    el.deleteConfirmBtn.disabled = true;
    el.deleteConfirmBtn.textContent = 'Menghapus...';
    try {
      await pb.collection('gate_transactions').delete(txId);
      state.transactions = state.transactions.filter((t) => t.id !== txId);
      state.containersByTx.delete(txId);
      closeDeleteModal();
      renderBoard();
      showToast('Transaksi berhasil dihapus.');
    } catch (err) {
      showToast(`Gagal menghapus: ${err?.message || 'Coba lagi'}`);
    } finally {
      el.deleteConfirmBtn.disabled = false;
      el.deleteConfirmBtn.textContent = 'Ya, Hapus';
    }
  }

  function csvEscape(value) {
    const str = String(value ?? '');
    if (/[",\r\n]/.test(str)) {
      return `"${str.replace(/"/g, '""')}"`;
    }
    return str;
  }

  function buildExportRows(txList, { includeDayDivider = false } = {}) {
    const ordered = txList.slice().sort((a, b) => {
      const ma = getShiftMeta(a);
      const mb = getShiftMeta(b);
      const ka = `${ma.actualDate} ${a.display_time || ''}`;
      const kb = `${mb.actualDate} ${b.display_time || ''}`;
      return ka.localeCompare(kb);
    });

    const headers = [
      'No',
      'No_Kontainer',
      'Muatan',
      'Ukuran',
      'Nopol',
      'Arah',
      'Jam',
      'Tanggal_Aktual',
      'Keterangan_Hari',
      'Tanggal_Shift',
      'Shift',
      'Tipe_Kontainer',
      'Kode_ISO',
      'Valid_ISO',
      'Urutan_Kontainer',
      'Petugas',
      'Status_Input',
      'Waktu_Capture',
    ];

    const dataRows = [];
    let rowNo = 1;
    let lastActualDate = null;

    for (const tx of ordered) {
      const meta = getShiftMeta(tx);
      if (includeDayDivider && lastActualDate && meta.actualDate !== lastActualDate) {
        dataRows.push([
          '',
          `--- GANTI HARI: ${meta.actualDate} ---`,
          '', '', '',
          '',
          '00:00',
          meta.actualDate,
          'Ganti Hari (+1)',
          meta.shiftStartDate,
          meta.shiftLabel,
          '', '', '', '', '', '', '',
        ]);
      }
      lastActualDate = meta.actualDate;

      const dayNote = meta.isNextDay ? 'Ganti Hari (+1)' : 'Hari Shift';
      const items = (state.containersByTx.get(tx.id) || []).slice().sort((a, b) => a.sequence_order - b.sequence_order);
      if (items.length === 0) {
        dataRows.push([
          rowNo++,
          '',
          '',
          '',
          compactCode(tx.license_plate),
          tx.direction,
          tx.display_time,
          meta.actualDate,
          dayNote,
          meta.shiftStartDate,
          meta.shiftLabel,
          '',
          '',
          '',
          '',
          tx.officer_name,
          tx.is_processed_by_planner ? 'Sudah Diinput' : 'Belum Diinput',
          tx.captured_at,
        ]);
      } else {
        for (const item of items) {
          dataRows.push([
            rowNo++,
            compactCode(item.container_number),
            item.load_status,
            item.size_feet,
            compactCode(tx.license_plate),
            tx.direction,
            tx.display_time,
            meta.actualDate,
            dayNote,
            meta.shiftStartDate,
            meta.shiftLabel,
            resolveContainerType(item),
            item.iso_code || '',
            item.is_iso_valid ? 'VALID' : 'CEK_MANUAL',
            item.sequence_order,
            tx.officer_name,
            tx.is_processed_by_planner ? 'Sudah Diinput' : 'Belum Diinput',
            tx.captured_at,
          ]);
        }
      }
    }
    return { headers, dataRows };
  }

  function openExportModal() {
    const baseRows = getFilteredTransactions();
    const inCount = baseRows.filter((t) => t.direction === 'IN').length;
    const outCount = baseRows.filter((t) => t.direction === 'OUT').length;
    const dateLabel = el.filterDate.value || 'Semua tanggal';
    const shiftSel = el.filterShift.value;
    const shiftDesc = shiftSel === 'MALAM' && el.filterDate.value
      ? `MALAM (${el.filterDate.value} 20:00 s/d ${addDaysToYmd(el.filterDate.value, 1)} 08:00)`
      : shiftSel === 'PAGI'
        ? `PAGI (${dateLabel} 08:00-20:00)`
        : `${dateLabel} / Semua Shift`;
    el.exportSummaryInfo.textContent = `Periode: ${shiftDesc}. Total: ${baseRows.length} truk (${inCount} IN, ${outCount} OUT).`;
    if (el.filterDirection && el.filterDirection.value !== 'ALL') {
      el.exportDirectionSelect.value = el.filterDirection.value;
    } else {
      el.exportDirectionSelect.value = 'BOTH';
    }
    el.exportFormatSelect.value = 'XLSX';
    el.exportModal.classList.remove('hidden');
    document.body.style.overflow = 'hidden';
    el.exportConfirmBtn.focus();
  }

  function closeExportModal() {
    el.exportModal.classList.add('hidden');
    document.body.style.overflow = '';
  }

  function runExport() {
    const baseRows = getFilteredTransactions();
    const dirChoice = el.exportDirectionSelect.value;
    const formatChoice = el.exportFormatSelect.value;

    const selectedTx = dirChoice === 'BOTH'
      ? baseRows
      : baseRows.filter((t) => t.direction === dirChoice);

    if (!selectedTx.length) {
      showToast('Tidak ada data transaksi sesuai pilihan arah.');
      return;
    }

    const dateTag = el.filterDate.value || 'semua-tanggal';
    const shiftTag = el.filterShift.value.toLowerCase();
    const dirTag = dirChoice.toLowerCase();

    if (formatChoice === 'XLSX') {
      if (typeof XLSX === 'undefined') {
        showToast('Library Excel belum termuat. Coba pilih CSV atau muat ulang halaman.');
        return;
      }

      const wb = XLSX.utils.book_new();
      const colWidths = [
        { wch: 5 }, { wch: 15 }, { wch: 8 }, { wch: 8 }, { wch: 13 },
        { wch: 6 }, { wch: 7 }, { wch: 13 }, { wch: 24 },
        { wch: 13 }, { wch: 18 }, { wch: 10 }, { wch: 9 },
        { wch: 11 }, { wch: 8 }, { wch: 14 }, { wch: 14 }, { wch: 24 },
      ];

      function appendSheet(name, txSubset) {
        const { headers, dataRows } = buildExportRows(txSubset, { includeDayDivider: true });
        const ws = XLSX.utils.aoa_to_sheet([headers, ...dataRows]);
        ws['!cols'] = colWidths;
        XLSX.utils.book_append_sheet(wb, ws, name);
      }

      if (dirChoice === 'BOTH') {
        appendSheet('Semua (IN & OUT)', selectedTx);
        appendSheet('Masuk (IN)', selectedTx.filter((t) => t.direction === 'IN'));
        appendSheet('Keluar (OUT)', selectedTx.filter((t) => t.direction === 'OUT'));
      } else if (dirChoice === 'IN') {
        appendSheet('Masuk (IN)', selectedTx);
      } else {
        appendSheet('Keluar (OUT)', selectedTx);
      }

      // Summary sheet
      let in20 = 0; let in40 = 0; let out20 = 0; let out40 = 0; let fl = 0; let mt = 0;
      const actualDates = new Set();
      for (const tx of selectedTx) {
        actualDates.add(getShiftMeta(tx).actualDate);
        for (const c of (state.containersByTx.get(tx.id) || [])) {
          if (tx.direction === 'IN') {
            if (c.size_feet === "20'") in20++; else if (c.size_feet === "40'") in40++;
          } else if (tx.direction === 'OUT') {
            if (c.size_feet === "20'") out20++; else if (c.size_feet === "40'") out40++;
          }
          if (c.load_status === 'FL') fl++; else if (c.load_status === 'MT') mt++;
        }
      }
      const datesSorted = Array.from(actualDates).sort();
      const summaryAoa = [
        ['Metrik', 'Nilai'],
        ['Shift', el.filterShift.value === 'MALAM' ? 'MALAM (20:00-08:00)' : el.filterShift.value === 'PAGI' ? 'PAGI (08:00-20:00)' : 'Semua Shift'],
        ['Tanggal Tercakup', datesSorted.join(' -> ') || dateTag],
        ['Total Truk', selectedTx.length],
        ['Total Box Kontainer', in20 + in40 + out20 + out40],
        ['IN Total (Box)', in20 + in40],
        ["IN 20'", in20],
        ["IN 40'", in40],
        ['OUT Total (Box)', out20 + out40],
        ["OUT 20'", out20],
        ["OUT 40'", out40],
        ["Total 20'", in20 + out20],
        ["Total 40'", in40 + out40],
        ['Full (FL)', fl],
        ['Empty (MT)', mt],
      ];
      const wsSummary = XLSX.utils.aoa_to_sheet(summaryAoa);
      wsSummary['!cols'] = [{ wch: 24 }, { wch: 28 }];
      XLSX.utils.book_append_sheet(wb, wsSummary, 'Ringkasan');

      const filename = `containergate_${dateTag}_${shiftTag}_${dirTag}.xlsx`;
      XLSX.writeFile(wb, filename);
      closeExportModal();
      showToast(`Excel diunduh: ${filename}`);
      return;
    }

    // CSV export
    const { headers, dataRows } = buildExportRows(selectedTx, { includeDayDivider: false });
    const csvLines = [headers.join(','), ...dataRows.map((row) => row.map(csvEscape).join(','))];
    const filename = `containergate_${dateTag}_${shiftTag}_${dirTag}.csv`;
    const blob = new Blob(['\uFEFF' + csvLines.join('\r\n')], { type: 'text/csv;charset=utf-8;' });
    const url = URL.createObjectURL(blob);
    const link = document.createElement('a');
    link.href = url;
    link.download = filename;
    document.body.appendChild(link);
    link.click();
    document.body.removeChild(link);
    URL.revokeObjectURL(url);
    closeExportModal();
    showToast(`CSV diunduh: ${filename}`);
  }

  function formatShortDateId(ymd) {
    if (!ymd) return '-';
    const parts = String(ymd).split('-').map(Number);
    if (parts.length !== 3) return ymd;
    const d = new Date(parts[0], parts[1] - 1, parts[2]);
    const days = ['Min', 'Sen', 'Sel', 'Rab', 'Kam', 'Jum', 'Sab'];
    const months = ['Jan', 'Feb', 'Mar', 'Apr', 'Mei', 'Jun', 'Jul', 'Agu', 'Sep', 'Okt', 'Nov', 'Des'];
    return `${days[d.getDay()]}, ${d.getDate()} ${months[d.getMonth()]}`;
  }

  function renderJadwalBadgeHtml(shiftType) {
    if (shiftType === 'PAGI') {
      return '<span class="px-2 py-0.5 rounded bg-emerald-100 text-emerald-800 font-mono text-xs font-bold">PAGI 08-20</span>';
    }
    if (shiftType === 'MALAM') {
      return '<span class="px-2 py-0.5 rounded bg-blue-100 text-harbor-900 font-mono text-xs font-bold">MALAM 20-08</span>';
    }
    return '<span class="px-2 py-0.5 rounded bg-slate-200 text-slate-600 font-mono text-xs font-bold">OFF / Libur</span>';
  }

  async function fetchJadwalShift(weekOffset = 0, forceRefresh = false) {
    if (!pb.authStore.isValid) return null;
    const params = new URLSearchParams({ geser: String(weekOffset) });
    if (forceRefresh) params.set('refresh', '1');
    const res = await fetch(`${window.location.origin}/api/jadwal-shift?${params.toString()}`, {
      headers: { Authorization: pb.authStore.token },
    });
    const data = await res.json().catch(() => ({}));
    if (!res.ok) {
      throw new Error(data.message || `Gagal memuat jadwal (HTTP ${res.status})`);
    }
    return data;
  }

  function updateJadwalHeaderButton(data) {
    if (!el.jadwalBtnText || !data) return;
    const entry = data.activeEntry || data.todayEntry;
    const name = data.matchedName || 'Rizki';
    if (entry) {
      el.jadwalBtnText.textContent = `Jadwal ${name}: ${entry.shiftType}`;
    } else {
      el.jadwalBtnText.textContent = `Jadwal ${name}`;
    }
  }

  function renderJadwalModalBody() {
    if (!el.jadwalBody) return;
    const data = state.jadwal.data;
    if (!data) {
      el.jadwalBody.innerHTML = '<p class="text-xs text-slate-500 text-center py-6">Memuat jadwal shift...</p>';
      return;
    }

    const name = data.matchedName || 'Rizki';
    if (el.jadwalModalTitle) el.jadwalModalTitle.textContent = `Jadwal Shift ${name}`;
    if (el.jadwalTabMine) el.jadwalTabMine.textContent = name;
    if (el.jadwalResetWeekBtn) {
      el.jadwalResetWeekBtn.textContent = (data.weekStart && data.weekEnd)
        ? `${formatShortDateId(data.weekStart).replace(/^[^,]+,\s*/, '')} - ${formatShortDateId(data.weekEnd).replace(/^[^,]+,\s*/, '')}`
        : 'Minggu Ini';
    }

    if (el.jadwalTabMine && el.jadwalTabAll) {
      const mineActive = !state.jadwal.showAll;
      el.jadwalTabMine.className = mineActive
        ? 'min-h-[34px] px-3 py-1 text-xs font-bold bg-harbor-900 text-white'
        : 'min-h-[34px] px-3 py-1 text-xs font-semibold bg-white text-slate-700 hover:bg-slate-100';
      el.jadwalTabAll.className = !mineActive
        ? 'min-h-[34px] px-3 py-1 text-xs font-bold bg-harbor-900 text-white'
        : 'min-h-[34px] px-3 py-1 text-xs font-semibold bg-white text-slate-700 hover:bg-slate-100';
    }

    if (!state.jadwal.showAll) {
      const list = Array.isArray(data.myWeek) ? data.myWeek : [];
      if (!list.length) {
        el.jadwalBody.innerHTML = `<p class="text-xs text-slate-500 text-center py-6">Belum ada jadwal untuk ${escapeHtml(name)} pada minggu ini.</p>`;
        return;
      }
      const rowsHtml = list.map((item) => {
        const isToday = item.tanggal === data.today;
        const canFilter = item.shiftType === 'PAGI' || item.shiftType === 'MALAM';
        const borderClass = isToday ? 'border-cargo-600 bg-orange-50/50' : 'border-slate-200 bg-white';
        const actionAttr = canFilter
          ? `data-jadwal-filter-date="${escapeHtml(item.tanggal)}" data-jadwal-filter-shift="${escapeHtml(item.shiftType)}"`
          : '';
        const clickableClass = canFilter ? 'cursor-pointer hover:border-harbor-900 transition-colors' : '';
        return `
          <div ${actionAttr} class="rounded-lg border ${borderClass} ${clickableClass} px-3.5 py-2.5 flex items-center justify-between gap-2">
            <div>
              <div class="flex items-center gap-2">
                <span class="text-sm font-bold text-slate-900">${escapeHtml(formatShortDateId(item.tanggal))}</span>
                ${isToday ? '<span class="px-1.5 py-0.5 rounded bg-amber-100 text-amber-800 text-[10px] font-bold">Hari ini</span>' : ''}
              </div>
              <div class="text-[11px] font-mono text-slate-500">${escapeHtml(item.tanggal)}</div>
            </div>
            ${renderJadwalBadgeHtml(item.shiftType)}
          </div>
        `;
      }).join('');
      el.jadwalBody.innerHTML = `<p class="text-[11px] text-slate-500 pb-1">Klik baris PAGI atau MALAM untuk memfilter tabel transaksi ke shift tersebut.</p>${rowsHtml}`;
      return;
    }

    const all = Array.isArray(data.allWeek) ? data.allWeek : [];
    const grouped = new Map();
    all.forEach((item) => {
      if (!grouped.has(item.tanggal)) grouped.set(item.tanggal, []);
      grouped.get(item.tanggal).push(item);
    });
    const dates = Array.from(grouped.keys()).sort();
    if (!dates.length) {
      el.jadwalBody.innerHTML = '<p class="text-xs text-slate-500 text-center py-6">Belum ada data jadwal minggu ini.</p>';
      return;
    }
    el.jadwalBody.innerHTML = dates.map((tgl) => {
      const items = grouped.get(tgl) || [];
      const isToday = tgl === data.today;
      const pagi = items.filter((i) => i.shiftType === 'PAGI').map((i) => i.nama);
      const malam = items.filter((i) => i.shiftType === 'MALAM').map((i) => i.nama);
      return `
        <div class="rounded-lg border ${isToday ? 'border-cargo-600 bg-orange-50/50' : 'border-slate-200 bg-white'} px-3.5 py-2.5 space-y-1">
          <div class="flex items-center gap-2">
            <span class="text-xs font-bold text-slate-900">${escapeHtml(formatShortDateId(tgl))}</span>
            ${isToday ? '<span class="px-1.5 py-0.5 rounded bg-amber-100 text-amber-800 text-[10px] font-bold">Hari ini</span>' : ''}
          </div>
          <div class="text-xs text-emerald-700"><span class="font-semibold">Pagi:</span> ${escapeHtml(pagi.join(', ') || '-')}</div>
          <div class="text-xs text-harbor-900"><span class="font-semibold">Malam:</span> ${escapeHtml(malam.join(', ') || '-')}</div>
        </div>
      `;
    }).join('');
  }

  async function loadJadwalForModal(weekOffset = 0, forceRefresh = false) {
    state.jadwal.weekOffset = Math.max(-4, Math.min(4, weekOffset));
    state.jadwal.loading = true;
    if (el.jadwalBody) {
      el.jadwalBody.innerHTML = '<p class="text-xs text-slate-500 text-center py-6">Memuat jadwal shift...</p>';
    }
    try {
      const data = await fetchJadwalShift(state.jadwal.weekOffset, forceRefresh);
      state.jadwal.data = data;
      if (state.jadwal.weekOffset === 0) updateJadwalHeaderButton(data);
      renderJadwalModalBody();
    } catch (err) {
      if (el.jadwalBody) {
        el.jadwalBody.innerHTML = `<div class="text-center py-5 space-y-2"><p class="text-xs text-red-600">${escapeHtml(err.message || 'Gagal memuat jadwal.')}</p><button id="jadwalRetryBtn" type="button" class="px-3 py-1.5 rounded-lg border border-slate-300 text-xs font-semibold text-slate-700 hover:bg-slate-100">Coba Lagi</button></div>`;
        const retry = document.getElementById('jadwalRetryBtn');
        if (retry) retry.addEventListener('click', () => loadJadwalForModal(state.jadwal.weekOffset, true));
      }
    } finally {
      state.jadwal.loading = false;
    }
  }

  function openJadwalModal() {
    if (!el.jadwalModal) return;
    el.jadwalModal.classList.remove('hidden');
    loadJadwalForModal(state.jadwal.weekOffset, false);
  }

  function closeJadwalModal() {
    if (!el.jadwalModal) return;
    el.jadwalModal.classList.add('hidden');
  }

  function showBoardView() {
    const model = pb.authStore.record;
    el.userNameDisplay.textContent = model?.name || model?.email || 'Planner';
    el.userRoleDisplay.textContent = model?.role || 'tim';
    el.loginView.classList.add('hidden');
    el.boardView.classList.remove('hidden');
    updateSoundButtonUI();
    loadAllData();
    startRealtimeSubscriptions();
    fetchJadwalShift(0, false)
      .then((data) => {
        if (data) {
          state.jadwal.data = data;
          updateJadwalHeaderButton(data);
        }
      })
      .catch(() => {});
  }

  function showLoginView() {
    stopRealtimeSubscriptions();
    el.boardView.classList.add('hidden');
    el.loginView.classList.remove('hidden');
    el.loginError.classList.add('hidden');
    el.loginEmail.focus();
  }

  function handleLogout() {
    pb.authStore.clear();
    state.transactions = [];
    state.containersByTx.clear();
    showLoginView();
  }

  // Event Listeners
  if (el.togglePasswordBtn) {
    el.togglePasswordBtn.addEventListener('click', () => {
      const showing = el.loginPassword.type === 'text';
      el.loginPassword.type = showing ? 'password' : 'text';
      el.togglePasswordBtn.textContent = showing ? 'Lihat' : 'Tutup';
      el.togglePasswordBtn.setAttribute('aria-pressed', String(!showing));
      el.togglePasswordBtn.setAttribute('aria-label', showing ? 'Tampilkan kata sandi' : 'Sembunyikan kata sandi');
    });
  }

  el.loginForm.addEventListener('submit', async (e) => {
    e.preventDefault();
    const email = el.loginEmail.value.trim();
    const password = el.loginPassword.value;

    el.loginError.classList.add('hidden');

    if (!email || !password) {
      el.loginError.textContent = 'Email dan kata sandi wajib diisi.';
      el.loginError.classList.remove('hidden');
      return;
    }

    el.loginSubmitBtn.disabled = true;
    el.loginSubmitBtn.textContent = 'Memeriksa akun...';

    try {
      await pb.collection('users').authWithPassword(email, password);
      el.loginPassword.value = '';
      showBoardView();
    } catch (err) {
      el.loginError.textContent = err?.status === 400
        ? 'Email atau kata sandi tidak cocok.'
        : (err?.message || 'Gagal terhubung ke server PocketBase.');
      el.loginError.classList.remove('hidden');
    } finally {
      el.loginSubmitBtn.disabled = false;
      el.loginSubmitBtn.textContent = 'Masuk ke Papan Planner';
    }
  });

  el.logoutBtn.addEventListener('click', handleLogout);
  el.logoutBtnMobile.addEventListener('click', handleLogout);
  if (el.accountSettingsBtn) el.accountSettingsBtn.addEventListener('click', openAccountModal);
  if (el.accountSettingsBtnMobile) el.accountSettingsBtnMobile.addEventListener('click', openAccountModal);
  if (el.accountCloseBtn) el.accountCloseBtn.addEventListener('click', closeAccountModal);
  if (el.accountCancelBtn) el.accountCancelBtn.addEventListener('click', closeAccountModal);
  if (el.accountModal) {
    el.accountModal.addEventListener('click', (e) => {
      if (e.target === el.accountModal) closeAccountModal();
      const toggleBtn = e.target.closest('[data-toggle-pass]');
      if (toggleBtn) {
        const input = document.getElementById(toggleBtn.getAttribute('data-toggle-pass'));
        if (input) {
          const showing = input.type === 'text';
          input.type = showing ? 'password' : 'text';
          toggleBtn.textContent = showing ? 'Lihat' : 'Tutup';
        }
      }
    });
  }
  if (el.accountForm) {
    el.accountForm.addEventListener('submit', async (e) => {
      e.preventDefault();
      const currentPassword = el.accCurrentPass.value;
      const newEmail = el.accEmail.value.trim();
      const newPassword = el.accNewPass.value;
      const confirmPass = el.accConfirmPass.value;
      const newName = el.accName.value.trim();

      if (!currentPassword) {
        showAccountFeedback(false, 'Kata sandi saat ini wajib diisi.');
        return;
      }
      if (newPassword && newPassword.length < 8) {
        showAccountFeedback(false, 'Kata sandi baru minimal 8 karakter.');
        return;
      }
      if (newPassword && newPassword !== confirmPass) {
        showAccountFeedback(false, 'Konfirmasi kata sandi baru tidak cocok.');
        return;
      }

      el.accountSubmitBtn.disabled = true;
      el.accountSubmitBtn.textContent = 'Menyimpan...';
      try {
        const resp = await fetch(`${window.location.origin}/api/account/update-credentials`, {
          method: 'POST',
          headers: {
            'Content-Type': 'application/json',
            Authorization: pb.authStore.token,
          },
          body: JSON.stringify({ currentPassword, newEmail, newPassword, newName }),
        });
        const data = await resp.json().catch(() => ({}));
        if (!resp.ok) {
          throw new Error(data.message || `Gagal memperbarui akun (HTTP ${resp.status})`);
        }
        pb.authStore.save(data.token, data.record);
        el.userNameDisplay.textContent = data.record?.name || data.record?.email || 'Planner';
        closeAccountModal();
        showToast('Email / kata sandi berhasil diperbarui.');
      } catch (err) {
        showAccountFeedback(false, err?.message || 'Gagal memperbarui akun.');
      } finally {
        el.accountSubmitBtn.disabled = false;
        el.accountSubmitBtn.textContent = 'Simpan Perubahan';
      }
    });
  }

  el.soundToggleBtn.addEventListener('click', () => {
    state.soundEnabled = !state.soundEnabled;
    localStorage.setItem('cg_sound_enabled', String(state.soundEnabled));
    updateSoundButtonUI();
    if (state.soundEnabled) playNotificationChime();
  });

  el.refreshBtn.addEventListener('click', () => loadAllData());
  el.retryLoadBtn.addEventListener('click', () => loadAllData());
  el.exportCsvBtn.addEventListener('click', openExportModal);
  if (el.exportCloseBtn) el.exportCloseBtn.addEventListener('click', closeExportModal);
  if (el.exportCancelBtn) el.exportCancelBtn.addEventListener('click', closeExportModal);
  if (el.exportConfirmBtn) el.exportConfirmBtn.addEventListener('click', runExport);
  if (el.exportModal) {
    el.exportModal.addEventListener('click', (e) => {
      if (e.target === el.exportModal) closeExportModal();
    });
  }

  el.filterDate.addEventListener('change', renderBoard);
  el.clearDateBtn.addEventListener('click', () => {
    el.filterDate.value = '';
    renderBoard();
  });
  el.filterShift.addEventListener('change', renderBoard);
  if (el.filterDirection) el.filterDirection.addEventListener('change', renderBoard);
  el.filterStatus.addEventListener('change', renderBoard);
  el.searchInput.addEventListener('input', renderBoard);
  el.resetFiltersBtn.addEventListener('click', () => {
    el.filterDate.value = getActiveShiftDateString();
    el.filterShift.value = 'ALL';
    if (el.filterDirection) el.filterDirection.value = 'ALL';
    el.filterStatus.value = 'ALL';
    el.searchInput.value = '';
    renderBoard();
  });

  // Delegated actions for table and mobile cards
  function handleBoardClick(e) {
    const copyBtn = e.target.closest('[data-copy]');
    if (copyBtn) {
      copyToClipboard(copyBtn.getAttribute('data-copy'), copyBtn);
      return;
    }

    const lbBtn = e.target.closest('[data-lightbox-tx]');
    if (lbBtn) {
      const txId = lbBtn.getAttribute('data-lightbox-tx');
      const idx = Number(lbBtn.getAttribute('data-lightbox-idx') || 0);
      openLightbox(txId, idx);
      return;
    }

    const delBtn = e.target.closest('[data-delete-tx]');
    if (delBtn) {
      openDeleteModal(delBtn.getAttribute('data-delete-tx'));
    }
  }

  function handleBoardChange(e) {
    const chk = e.target.closest('[data-toggle-processed]');
    if (chk) {
      const txId = chk.getAttribute('data-toggle-processed');
      toggleProcessed(txId, chk.checked, chk);
    }
  }

  el.txTableBody.addEventListener('click', handleBoardClick);
  el.txTableBody.addEventListener('change', handleBoardChange);
  el.mobileCardList.addEventListener('click', handleBoardClick);
  el.mobileCardList.addEventListener('change', handleBoardChange);

  // Lightbox controls
  el.lightboxCloseBtn.addEventListener('click', closeLightbox);
  el.zoomInBtn.addEventListener('click', () => setLightboxZoom(state.lightbox.zoom + 0.35));
  el.zoomOutBtn.addEventListener('click', () => setLightboxZoom(state.lightbox.zoom - 0.35));
  el.zoomResetBtn.addEventListener('click', () => setLightboxZoom(1));
  el.lightboxImage.addEventListener('click', () => {
    setLightboxZoom(state.lightbox.zoom > 1.1 ? 1 : 2);
  });
  el.lightboxStage.addEventListener('wheel', (e) => {
    e.preventDefault();
    const delta = e.deltaY < 0 ? 0.2 : -0.2;
    setLightboxZoom(state.lightbox.zoom + delta);
  }, { passive: false });
  el.lightboxThumbsBar.addEventListener('click', (e) => {
    const btn = e.target.closest('[data-lightbox-switch]');
    if (btn) {
      state.lightbox.index = Number(btn.getAttribute('data-lightbox-switch'));
      state.lightbox.zoom = 1;
      renderLightboxContent();
    }
  });
  el.lightboxModal.addEventListener('click', (e) => {
    if (e.target === el.lightboxStage) closeLightbox();
  });
  el.deleteCancelBtn.addEventListener('click', closeDeleteModal);
  el.deleteConfirmBtn.addEventListener('click', confirmDeleteTransaction);
  el.deleteModal.addEventListener('click', (e) => {
    if (e.target === el.deleteModal) closeDeleteModal();
  });

  if (el.jadwalBtn) el.jadwalBtn.addEventListener('click', openJadwalModal);
  if (el.jadwalCloseBtn) el.jadwalCloseBtn.addEventListener('click', closeJadwalModal);
  if (el.jadwalModal) {
    el.jadwalModal.addEventListener('click', (e) => {
      if (e.target === el.jadwalModal) closeJadwalModal();
    });
  }
  if (el.jadwalPrevBtn) el.jadwalPrevBtn.addEventListener('click', () => loadJadwalForModal(state.jadwal.weekOffset - 1, false));
  if (el.jadwalNextBtn) el.jadwalNextBtn.addEventListener('click', () => loadJadwalForModal(state.jadwal.weekOffset + 1, false));
  if (el.jadwalResetWeekBtn) el.jadwalResetWeekBtn.addEventListener('click', () => loadJadwalForModal(0, true));
  if (el.jadwalTabMine) {
    el.jadwalTabMine.addEventListener('click', () => {
      state.jadwal.showAll = false;
      renderJadwalModalBody();
    });
  }
  if (el.jadwalTabAll) {
    el.jadwalTabAll.addEventListener('click', () => {
      state.jadwal.showAll = true;
      renderJadwalModalBody();
    });
  }
  if (el.jadwalBody) {
    el.jadwalBody.addEventListener('click', (e) => {
      const row = e.target.closest('[data-jadwal-filter-date]');
      if (!row) return;
      const date = row.getAttribute('data-jadwal-filter-date');
      const shift = row.getAttribute('data-jadwal-filter-shift');
      if (date) el.filterDate.value = date;
      if (shift) el.filterShift.value = shift;
      closeJadwalModal();
      renderBoard();
      showToast(`Filter diarahkan ke ${shift} (${date}).`);
    });
  }

  document.addEventListener('keydown', (e) => {
    if (e.key === 'Escape') {
      if (!el.lightboxModal.classList.contains('hidden')) closeLightbox();
      if (!el.deleteModal.classList.contains('hidden')) closeDeleteModal();
      if (el.accountModal && !el.accountModal.classList.contains('hidden')) closeAccountModal();
      if (el.exportModal && !el.exportModal.classList.contains('hidden')) closeExportModal();
      if (el.jadwalModal && !el.jadwalModal.classList.contains('hidden')) closeJadwalModal();
    }
  });

  // PWA Install & Service Worker
  function isStandaloneMode() {
    return window.matchMedia('(display-mode: standalone)').matches || window.navigator.standalone === true;
  }

  function isIosSafari() {
    const ua = window.navigator.userAgent || '';
    const isIos = /iPad|iPhone|iPod/.test(ua);
    const isSafari = /Safari/.test(ua) && !/CriOS|FxiOS|EdgiOS/.test(ua);
    return isIos && isSafari;
  }

  function setInstallButtonsVisible(visible, label) {
    [el.installAppBtn, el.installAppLoginBtn].forEach((btn) => {
      if (!btn) return;
      if (visible) {
        btn.classList.remove('hidden');
        if (label) btn.textContent = label;
      } else {
        btn.classList.add('hidden');
      }
    });
  }

  async function triggerPwaInstall() {
    if (state.deferredInstallPrompt) {
      const promptEvent = state.deferredInstallPrompt;
      state.deferredInstallPrompt = null;
      promptEvent.prompt();
      const choice = await promptEvent.userChoice;
      if (choice && choice.outcome === 'accepted') {
        setInstallButtonsVisible(false);
        showToast('Aplikasi Planner sedang dipasang...');
      }
      return;
    }
    if (isIosSafari()) {
      showToast('Di Safari: ketuk ikon Bagikan lalu pilih "Tambah ke Layar Utama".');
    }
  }

  if (el.installAppBtn) el.installAppBtn.addEventListener('click', triggerPwaInstall);
  if (el.installAppLoginBtn) el.installAppLoginBtn.addEventListener('click', triggerPwaInstall);

  window.addEventListener('beforeinstallprompt', (e) => {
    e.preventDefault();
    state.deferredInstallPrompt = e;
    if (!isStandaloneMode()) {
      setInstallButtonsVisible(true);
    }
  });

  window.addEventListener('appinstalled', () => {
    state.deferredInstallPrompt = null;
    setInstallButtonsVisible(false);
    showToast('ContainerGate Planner berhasil dipasang.');
  });

  if (!isStandaloneMode() && isIosSafari()) {
    setInstallButtonsVisible(true, 'Tambah ke Layar Utama');
  }

  if ('serviceWorker' in navigator) {
    window.addEventListener('load', () => {
      navigator.serviceWorker.register('./sw.js').catch(() => {});
    });
  }

  // Boot
  el.filterDate.value = getActiveShiftDateString();
  if (pb.authStore.isValid) {
    showBoardView();
  } else {
    showLoginView();
  }
})();
