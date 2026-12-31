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
    undoDelete: {
      txId: null,
      plate: '',
      timer: null,
    },
    editingTxId: null,
    editContainers: [],
    deletedContainerIds: [],
    lastAuthRefreshAt: 0,
    loggedInAt: Date.now(),
    onlyDuplicates: false,
    offShiftReadOnly: false,
    offShiftMessage: '',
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
    cgAdminLink: document.getElementById('cgAdminLink'),
    guestModeBanner: document.getElementById('guestModeBanner'),
    offShiftBanner: document.getElementById('offShiftBanner'),
    offShiftBannerText: document.getElementById('offShiftBannerText'),
    offShiftRecheckBtn: document.getElementById('offShiftRecheckBtn'),
    loginAlertBanner: document.getElementById('loginAlertBanner'),
    loginAlertText: document.getElementById('loginAlertText'),
    loginAlertDismissBtn: document.getElementById('loginAlertDismissBtn'),
    undoDeleteBar: document.getElementById('undoDeleteBar'),
    undoDeleteText: document.getElementById('undoDeleteText'),
    undoDeleteBtn: document.getElementById('undoDeleteBtn'),
    duplicateAlertBar: document.getElementById('duplicateAlertBar'),
    duplicateAlertText: document.getElementById('duplicateAlertText'),
    duplicateFilterToggleBtn: document.getElementById('duplicateFilterToggleBtn'),
    scrollTopBtn: document.getElementById('scrollTopBtn'),
    aksiColHeader: document.getElementById('aksiColHeader'),
    refreshBtn: document.getElementById('refreshBtn'),
    exportCsvBtn: document.getElementById('exportCsvBtn'),
    userNameDisplay: document.getElementById('userNameDisplay'),
    userRoleDisplay: document.getElementById('userRoleDisplay'),
    accountSettingsBtn: document.getElementById('accountSettingsBtn'),
    accountSettingsBtnMobile: document.getElementById('accountSettingsBtnMobile'),
    logoutBtn: document.getElementById('logoutBtn'),
    logoutBtnMobile: document.getElementById('logoutBtnMobile'),

    statTotal: document.getElementById('statTotal'),
    statIn: document.getElementById('statIn'),
    statInBreakdown: document.getElementById('statInBreakdown'),
    statOut: document.getElementById('statOut'),
    statOutBreakdown: document.getElementById('statOutBreakdown'),
    stat20: document.getElementById('stat20'),
    stat40: document.getElementById('stat40'),
    statFl: document.getElementById('statFl'),
    statMt: document.getElementById('statMt'),

    nightShiftSplitBar: document.getElementById('nightShiftSplitBar'),
    nightShiftSplitSubtitle: document.getElementById('nightShiftSplitSubtitle'),
    nightBeforeDateLabel: document.getElementById('nightBeforeDateLabel'),
    nightBeforeIn: document.getElementById('nightBeforeIn'),
    nightBeforeInSplit: document.getElementById('nightBeforeInSplit'),
    nightBeforeOut: document.getElementById('nightBeforeOut'),
    nightBeforeOutSplit: document.getElementById('nightBeforeOutSplit'),
    nightAfterDateLabel: document.getElementById('nightAfterDateLabel'),
    nightAfterIn: document.getElementById('nightAfterIn'),
    nightAfterInSplit: document.getElementById('nightAfterInSplit'),
    nightAfterOut: document.getElementById('nightAfterOut'),
    nightAfterOutSplit: document.getElementById('nightAfterOutSplit'),

    filterDate: document.getElementById('filterDate'),
    clearDateBtn: document.getElementById('clearDateBtn'),
    filterShift: document.getElementById('filterShift'),
    filterDirection: document.getElementById('filterDirection'),
    searchInput: document.getElementById('searchInput'),
    clearSearchBtn: document.getElementById('clearSearchBtn'),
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

    editTxModal: document.getElementById('editTxModal'),
    editTxForm: document.getElementById('editTxForm'),
    editTxError: document.getElementById('editTxError'),
    editTxPhotosBox: document.getElementById('editTxPhotosBox'),
    editTxPhotosStrip: document.getElementById('editTxPhotosStrip'),
    editTxPlate: document.getElementById('editTxPlate'),
    editTxDirection: document.getElementById('editTxDirection'),
    editTxDate: document.getElementById('editTxDate'),
    editTxTime: document.getElementById('editTxTime'),
    editTxShift: document.getElementById('editTxShift'),
    editTxOfficer: document.getElementById('editTxOfficer'),
    editTxAddContainerBtn: document.getElementById('editTxAddContainerBtn'),
    editTxContainersList: document.getElementById('editTxContainersList'),
    editTxCloseBtn: document.getElementById('editTxCloseBtn'),
    editTxCancelBtn: document.getElementById('editTxCancelBtn'),
    editTxSubmitBtn: document.getElementById('editTxSubmitBtn'),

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

  function getCurrentUserRole() {
    return String(pb.authStore.record?.role || '').trim().toLowerCase();
  }

  function isGuestUser() {
    return getCurrentUserRole() === 'guest';
  }

  function isReadOnlyUser() {
    return isGuestUser() || (getCurrentUserRole() === 'officer' && state.offShiftReadOnly);
  }

  function isAdminUser() {
    return getCurrentUserRole() === 'admin';
  }

  function applyRoleUi() {
    const model = pb.authStore.record;
    const role = getCurrentUserRole();
    const roleLabel = role === 'guest'
      ? 'tamu (lihat saja)'
      : (role === 'officer' && state.offShiftReadOnly ? 'officer (lihat saja)' : (role || 'tim'));
    el.userNameDisplay.textContent = model?.name || model?.email || 'Planner';
    el.userRoleDisplay.textContent = roleLabel;
    if (el.cgAdminLink) {
      el.cgAdminLink.classList.toggle('hidden', !isAdminUser());
    }
    if (el.guestModeBanner) {
      el.guestModeBanner.classList.toggle('hidden', !isGuestUser());
    }
    if (el.offShiftBanner) {
      const showOffShift = !isGuestUser() && getCurrentUserRole() === 'officer' && state.offShiftReadOnly;
      el.offShiftBanner.classList.toggle('hidden', !showOffShift);
      if (showOffShift && el.offShiftBannerText) {
        el.offShiftBannerText.textContent = state.offShiftMessage || 'Mode Lihat Saja karena akun ini tidak sedang bertugas di shift aktif.';
      }
    }
    if (el.aksiColHeader) {
      el.aksiColHeader.classList.toggle('hidden', isReadOnlyUser());
    }
  }

  function applyJadwalReadOnlyState(data) {
    if (!data || !data.scanPermission) return;
    const perm = data.scanPermission;
    const prev = state.offShiftReadOnly;
    if (getCurrentUserRole() === 'officer' && perm.canScan === false) {
      state.offShiftReadOnly = true;
      state.offShiftMessage = perm.message || 'Mode Lihat Saja (Bukan Shift Anda).';
    } else {
      state.offShiftReadOnly = false;
      state.offShiftMessage = '';
    }
    applyRoleUi();
    if (prev !== state.offShiftReadOnly) {
      renderBoard();
    }
  }

  async function refreshAuthSession(force = false) {
    if (!pb.authStore.isValid) return;
    const now = Date.now();
    if (!force && now - state.lastAuthRefreshAt < 6 * 3600 * 1000) return;
    try {
      await pb.collection('users').authRefresh();
      state.lastAuthRefreshAt = Date.now();
      applyRoleUi();
    } catch (err) {
      if (err && err.status === 401) {
        handleLogout();
        showToast('Sesi login telah berakhir. Silakan masuk kembali.');
      }
    }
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
    let flCount = 0;
    let mtCount = 0;

    for (const tx of rows) {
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
    el.statIn.textContent = String(inCount);
    if (el.statInBreakdown) el.statInBreakdown.textContent = `${in20}x20' | ${in40}x40'`;
    el.statOut.textContent = String(outCount);
    if (el.statOutBreakdown) el.statOutBreakdown.textContent = `${out20}x20' | ${out40}x40'`;
    el.stat20.textContent = String(size20);
    el.stat40.textContent = String(size40);
    el.statFl.textContent = String(flCount);
    el.statMt.textContent = String(mtCount);

    updateNightShiftSplit(rows);
  }

  function updateNightShiftSplit(rows) {
    if (!el.nightShiftSplitBar) return;
    const selectedDate = el.filterDate.value;
    const selectedShift = el.filterShift.value;

    if (selectedShift === 'PAGI') {
      el.nightShiftSplitBar.classList.add('hidden');
      return;
    }

    const malamRows = rows.filter((tx) => {
      const meta = getShiftMeta(tx);
      if (meta.shiftType !== 'MALAM') return false;
      if (selectedDate && meta.shiftStartDate !== selectedDate) return false;
      return true;
    });

    const uniqueStartDates = Array.from(new Set(malamRows.map((tx) => getShiftMeta(tx).shiftStartDate).filter(Boolean)));
    const targetStartDate = selectedDate || (uniqueStartDates.length === 1 ? uniqueStartDates[0] : '');

    if (!targetStartDate || (selectedShift !== 'MALAM' && malamRows.length === 0)) {
      el.nightShiftSplitBar.classList.add('hidden');
      return;
    }

    const nextDate = addDaysToYmd(targetStartDate, 1);
    let bIn20 = 0; let bIn40 = 0; let bOut20 = 0; let bOut40 = 0;
    let aIn20 = 0; let aIn40 = 0; let aOut20 = 0; let aOut40 = 0;

    for (const tx of malamRows) {
      const meta = getShiftMeta(tx);
      const items = state.containersByTx.get(tx.id) || [];
      for (const c of items) {
        const is20 = c.size_feet === "20'";
        const is40 = c.size_feet === "40'";
        if (meta.isNextDay) {
          if (tx.direction === 'IN') {
            if (is20) aIn20++;
            else if (is40) aIn40++;
          } else if (tx.direction === 'OUT') {
            if (is20) aOut20++;
            else if (is40) aOut40++;
          }
        } else {
          if (tx.direction === 'IN') {
            if (is20) bIn20++;
            else if (is40) bIn40++;
          } else if (tx.direction === 'OUT') {
            if (is20) bOut20++;
            else if (is40) bOut40++;
          }
        }
      }
    }

    const beforeShort = formatShortDateId(targetStartDate);
    const afterShort = formatShortDateId(nextDate);

    if (el.nightShiftSplitSubtitle) {
      el.nightShiftSplitSubtitle.textContent = `${targetStartDate} 20:00 s/d ${nextDate} 08:00`;
    }
    if (el.nightBeforeDateLabel) el.nightBeforeDateLabel.textContent = `${beforeShort} (20:00-23:59)`;
    if (el.nightBeforeIn) el.nightBeforeIn.textContent = String(bIn20 + bIn40);
    if (el.nightBeforeInSplit) el.nightBeforeInSplit.textContent = `${bIn20}x20' | ${bIn40}x40'`;
    if (el.nightBeforeOut) el.nightBeforeOut.textContent = String(bOut20 + bOut40);
    if (el.nightBeforeOutSplit) el.nightBeforeOutSplit.textContent = `${bOut20}x20' | ${bOut40}x40'`;

    if (el.nightAfterDateLabel) el.nightAfterDateLabel.textContent = `${afterShort} (00:00-07:59)`;
    if (el.nightAfterIn) el.nightAfterIn.textContent = String(aIn20 + aIn40);
    if (el.nightAfterInSplit) el.nightAfterInSplit.textContent = `${aIn20}x20' | ${aIn40}x40'`;
    if (el.nightAfterOut) el.nightAfterOut.textContent = String(aOut20 + aOut40);
    if (el.nightAfterOutSplit) el.nightAfterOutSplit.textContent = `${aOut20}x20' | ${aOut40}x40'`;

    el.nightShiftSplitBar.classList.remove('hidden');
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

  function computeDuplicateTxIds(rows) {
    const keyMap = new Map();
    for (const tx of rows) {
      const meta = getShiftMeta(tx);
      const dir = String(tx.direction || '').toUpperCase();
      const items = state.containersByTx.get(tx.id) || [];
      for (const c of items) {
        const num = compactCode(c.container_number);
        if (!num) continue;
        const key = `${meta.shiftStartDate}|${meta.shiftType}|${dir}|${num}`;
        if (!keyMap.has(key)) keyMap.set(key, new Set());
        keyMap.get(key).add(tx.id);
      }
    }
    const dups = new Set();
    for (const ids of keyMap.values()) {
      if (ids.size > 1) {
        ids.forEach((id) => dups.add(id));
      }
    }
    return dups;
  }

  function renderBoard() {
    const baseFiltered = getFilteredTransactions();
    const duplicateIds = computeDuplicateTxIds(baseFiltered);

    if (duplicateIds.size === 0 && state.onlyDuplicates) {
      state.onlyDuplicates = false;
    }

    if (el.duplicateAlertBar && el.duplicateAlertText && el.duplicateFilterToggleBtn) {
      if (duplicateIds.size > 0) {
        el.duplicateAlertText.textContent = `Terdeteksi ${duplicateIds.size} transaksi dengan nomor kontainer & arah yang sama pada shift ini. Periksa agar tidak dobel.`;
        el.duplicateFilterToggleBtn.textContent = state.onlyDuplicates
          ? 'Tampilkan Semua'
          : `Tampilkan Duplikat (${duplicateIds.size})`;
        el.duplicateAlertBar.classList.remove('hidden');
      } else {
        el.duplicateAlertBar.classList.add('hidden');
      }
    }

    const filtered = state.onlyDuplicates
      ? baseFiltered.filter((tx) => duplicateIds.has(tx.id))
      : baseFiltered;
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

        const isDup = duplicateIds.has(tx.id);
        const dupBadge = isDup
          ? '<span class="inline-flex items-center px-1.5 py-0.5 rounded text-[10px] font-bold bg-red-100 text-red-800 border border-red-300">DUPLIKAT</span>'
          : '';

        const rowClasses = [
          'transition-colors hover:bg-slate-50',
          isDup ? 'bg-red-50/40' : '',
          state.newHighlightIds.has(tx.id) ? 'row-new' : '',
        ]
          .filter(Boolean)
          .join(' ');

        const meta = getShiftMeta(tx);
        const dayChangeBadge = meta.isNextDay
          ? '<span class="inline-flex items-center px-1.5 py-0.5 rounded text-[10px] font-bold bg-amber-50 text-amber-800 border border-amber-300 mt-1">Ganti Hari</span>'
          : '';

        return `
          <tr class="${rowClasses}" data-tx-row="${escapeHtml(tx.id)}">
            <td class="py-3.5 pl-4 pr-3 align-top whitespace-nowrap">
              <div class="flex items-center gap-1.5 flex-wrap">
                <span class="font-mono font-bold text-slate-900">${escapeHtml(tx.display_time)}</span>
                ${dirBadge}
                ${dupBadge}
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
              ${
                tx.updated_by
                  ? `<div class="mt-0.5 text-[11px] text-amber-700 font-medium" title="Terakhir diperbarui oleh ${escapeHtml(tx.updated_by)}">Diedit: ${escapeHtml(tx.updated_by)}</div>`
                  : ''
              }
            </td>
            ${
              isReadOnlyUser()
                ? ''
                : `<td class="py-3.5 pl-2 pr-4 align-top text-right whitespace-nowrap">
                    <div class="inline-flex items-center gap-1.5">
                      <button
                        type="button"
                        data-edit-tx="${escapeHtml(tx.id)}"
                        aria-label="Edit transaksi ${escapeHtml(compactCode(tx.license_plate))}"
                        class="min-h-[32px] px-2.5 py-1 rounded border border-harbor-700/30 bg-harbor-50 hover:bg-blue-100 text-xs font-semibold text-harbor-900 transition-colors"
                      >Edit</button>
                      <button
                        type="button"
                        data-delete-tx="${escapeHtml(tx.id)}"
                        aria-label="Hapus transaksi ${escapeHtml(compactCode(tx.license_plate))}"
                        class="min-h-[32px] px-2.5 py-1 rounded border border-red-200 bg-red-50 hover:bg-red-100 text-xs font-semibold text-red-700 transition-colors"
                      >Hapus</button>
                    </div>
                  </td>`
            }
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

        const isDup = duplicateIds.has(tx.id);
        const dupBadge = isDup
          ? '<span class="inline-flex items-center px-1.5 py-0.5 rounded text-[10px] font-bold bg-red-100 text-red-800 border border-red-300">DUPLIKAT</span>'
          : '';

        const meta = getShiftMeta(tx);
        const cardClasses = [
          'p-4 space-y-3',
          isDup ? 'bg-red-50/40' : '',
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
                ${dupBadge}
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
                <div class="text-right">
                  <span class="text-xs text-slate-600">Petugas: <strong class="text-slate-800">${escapeHtml(tx.officer_name)}</strong></span>
                  ${
                    tx.updated_by
                      ? `<div class="text-[11px] text-amber-700 font-medium">Diedit: ${escapeHtml(tx.updated_by)}</div>`
                      : ''
                  }
                </div>
                ${
                  isReadOnlyUser()
                    ? ''
                    : `<button
                        type="button"
                        data-edit-tx="${escapeHtml(tx.id)}"
                        aria-label="Edit transaksi ${escapeHtml(compactCode(tx.license_plate))}"
                        class="min-h-[40px] px-3 rounded-lg border border-harbor-700/30 bg-harbor-50 hover:bg-blue-100 text-xs font-semibold text-harbor-900"
                      >Edit</button>
                      <button
                        type="button"
                        data-delete-tx="${escapeHtml(tx.id)}"
                        aria-label="Hapus transaksi ${escapeHtml(compactCode(tx.license_plate))}"
                        class="min-h-[40px] px-3 rounded-lg border border-red-200 bg-red-50 hover:bg-red-100 text-xs font-semibold text-red-700"
                      >Hapus</button>`
                }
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
          filter: 'deleted_at = ""',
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

      const pendingHideId = state.undoDelete.txId;
      state.transactions = transactions.filter((t) => !t.deleted_at && t.id !== pendingHideId);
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

      await pb.collection('login_events').subscribe('*', (e) => {
        if (e.action !== 'create' || !e.record) return;
        const myId = pb.authStore.record?.id || '';
        if (!myId || e.record.user !== myId) return;
        if (Date.now() - state.loggedInAt < 6000) return;
        const device = e.record.device_label || (e.record.client_type === 'android' ? 'Aplikasi Android' : 'Browser Web');
        const ip = e.record.ip_address || '-';
        const nowStr = new Date().toLocaleTimeString('id-ID', { hour: '2-digit', minute: '2-digit' });
        if (el.loginAlertText && el.loginAlertBanner) {
          el.loginAlertText.textContent = `Perangkat lain baru saja masuk memakai akun Anda: ${device} (IP: ${ip}) pukul ${nowStr}.`;
          el.loginAlertBanner.classList.remove('hidden');
        }
        playNotificationChime();
        showToast(`Login baru terdeteksi: ${device}`);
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
      await pb.collection('login_events').unsubscribe('*');
    } catch (_) {
      // Ignore cleanup errors
    }
    state.isSubscribed = false;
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
    if (!el.editTxModal || el.editTxModal.classList.contains('hidden')) {
      document.body.style.overflow = '';
    }
  }

  function openDeleteModal(txId) {
    if (isReadOnlyUser()) return;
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

  function isIso6346Valid(rawCode) {
    const code = compactCode(rawCode);
    if (!/^[A-Z]{4}\d{7}$/.test(code)) return false;
    const letterVals = {
      A: 10, B: 12, C: 13, D: 14, E: 15, F: 16, G: 17, H: 18, I: 19,
      J: 20, K: 21, L: 23, M: 24, N: 25, O: 26, P: 27, Q: 28, R: 29,
      S: 30, T: 31, U: 32, V: 34, W: 35, X: 36, Y: 37, Z: 38,
    };
    let sum = 0;
    for (let i = 0; i < 10; i++) {
      const ch = code[i];
      const val = i < 4 ? letterVals[ch] : Number(ch);
      sum += val * Math.pow(2, i);
    }
    const expected = (sum % 11) % 10;
    return expected === Number(code[10]);
  }

  function inferFromIsoCode(rawIso) {
    const iso = compactCode(rawIso);
    if (iso.length < 2) return {};
    const out = {};
    if (iso[0] === '2') out.size_feet = "20'";
    else if (iso[0] === '4' || iso[0] === 'L') out.size_feet = "40'";
    if (iso.length >= 3) {
      const t = iso[2];
      if (t === 'R') out.container_type = 'REEFER';
      else if (t === 'U') out.container_type = 'OPEN_TOP';
      else if (t === 'P') out.container_type = 'FLAT_RACK';
      else if (t === 'T') out.container_type = 'TANK';
      else if (t === 'G') out.container_type = 'DRY';
    }
    return out;
  }

  function showEditTxError(message) {
    if (!el.editTxError) return;
    if (!message) {
      el.editTxError.classList.add('hidden');
      el.editTxError.textContent = '';
      return;
    }
    el.editTxError.textContent = message;
    el.editTxError.classList.remove('hidden');
  }

  function renderEditTxContainers() {
    if (!el.editTxContainersList) return;
    if (el.editTxAddContainerBtn) {
      el.editTxAddContainerBtn.classList.toggle('hidden', state.editContainers.length >= 2);
    }

    el.editTxContainersList.innerHTML = state.editContainers
      .map((item, idx) => {
        const num = compactCode(item.container_number || '');
        const valid = isIso6346Valid(num);
        const badgeHtml = num
          ? (valid
            ? '<span class="px-2 py-0.5 rounded bg-emerald-50 text-emerald-800 border border-emerald-200 text-[10px] font-bold">ISO Valid</span>'
            : '<span class="px-2 py-0.5 rounded bg-amber-50 text-amber-800 border border-amber-200 text-[10px] font-bold">Cek Digit</span>')
          : '';
        const typeVal = item.container_type || 'DRY';
        const sizeVal = item.size_feet === "20'" ? "20'" : "40'";
        const loadVal = item.load_status === 'MT' ? 'MT' : 'FL';

        return `
          <div data-edit-cidx="${idx}" class="rounded-lg border border-slate-200 bg-slate-50/70 p-3 space-y-2.5">
            <div class="flex items-center justify-between gap-2">
              <div class="flex items-center gap-2">
                <span class="text-xs font-bold text-harbor-900">Kontainer #${idx + 1}</span>
                <span data-edit-iso-badge="${idx}">${badgeHtml}</span>
              </div>
              ${
                state.editContainers.length > 1
                  ? `<button type="button" data-remove-edit-cidx="${idx}" class="min-h-[30px] px-2.5 py-0.5 rounded border border-red-200 bg-red-50 hover:bg-red-100 text-[11px] font-semibold text-red-700">Hapus #${idx + 1}</button>`
                  : ''
              }
            </div>

            <div class="grid grid-cols-1 sm:grid-cols-2 gap-2.5">
              <div>
                <label class="block text-[11px] font-semibold text-slate-600 mb-1">No. Kontainer</label>
                <input
                  type="text"
                  data-edit-field="container_number"
                  data-edit-idx="${idx}"
                  value="${escapeHtml(num)}"
                  placeholder="MSKU1234567"
                  class="w-full min-h-[40px] rounded-lg border border-slate-300 bg-white px-3 py-1.5 font-mono font-bold uppercase text-sm text-slate-900"
                />
              </div>
              <div>
                <label class="block text-[11px] font-semibold text-slate-600 mb-1">Kode ISO (opsional)</label>
                <input
                  type="text"
                  data-edit-field="iso_code"
                  data-edit-idx="${idx}"
                  value="${escapeHtml(compactCode(item.iso_code || ''))}"
                  placeholder="45G1 / 22G1"
                  maxlength="6"
                  class="w-full min-h-[40px] rounded-lg border border-slate-300 bg-white px-3 py-1.5 font-mono font-semibold uppercase text-sm text-slate-900"
                />
              </div>
            </div>

            <div class="grid grid-cols-3 gap-2">
              <div>
                <label class="block text-[11px] font-semibold text-slate-600 mb-1">Ukuran</label>
                <select
                  data-edit-field="size_feet"
                  data-edit-idx="${idx}"
                  class="w-full min-h-[38px] rounded-lg border border-slate-300 bg-white px-2.5 py-1.5 text-xs font-semibold text-slate-900"
                >
                  <option value="20'" ${sizeVal === "20'" ? 'selected' : ''}>20'</option>
                  <option value="40'" ${sizeVal === "40'" ? 'selected' : ''}>40'</option>
                </select>
              </div>
              <div>
                <label class="block text-[11px] font-semibold text-slate-600 mb-1">Muatan</label>
                <select
                  data-edit-field="load_status"
                  data-edit-idx="${idx}"
                  class="w-full min-h-[38px] rounded-lg border border-slate-300 bg-white px-2.5 py-1.5 text-xs font-semibold text-slate-900"
                >
                  <option value="FL" ${loadVal === 'FL' ? 'selected' : ''}>FL (Full)</option>
                  <option value="MT" ${loadVal === 'MT' ? 'selected' : ''}>MT (Empty)</option>
                </select>
              </div>
              <div>
                <label class="block text-[11px] font-semibold text-slate-600 mb-1">Tipe</label>
                <select
                  data-edit-field="container_type"
                  data-edit-idx="${idx}"
                  class="w-full min-h-[38px] rounded-lg border border-slate-300 bg-white px-2.5 py-1.5 text-xs font-semibold text-slate-900"
                >
                  <option value="DRY" ${typeVal === 'DRY' ? 'selected' : ''}>DRY</option>
                  <option value="REEFER" ${typeVal === 'REEFER' ? 'selected' : ''}>REEFER</option>
                  <option value="OPEN_TOP" ${typeVal === 'OPEN_TOP' ? 'selected' : ''}>OPEN TOP</option>
                  <option value="FLAT_RACK" ${typeVal === 'FLAT_RACK' ? 'selected' : ''}>FLAT RACK</option>
                  <option value="TANK" ${typeVal === 'TANK' ? 'selected' : ''}>TANK</option>
                </select>
              </div>
            </div>
          </div>
        `;
      })
      .join('');
  }

  function openEditTxModal(txId) {
    if (isReadOnlyUser()) return;
    const tx = state.transactions.find((t) => t.id === txId);
    if (!tx || !el.editTxModal) return;

    const items = (state.containersByTx.get(tx.id) || [])
      .slice()
      .sort((a, b) => a.sequence_order - b.sequence_order);
    const photos = collectTxPhotos(tx, items);

    state.editingTxId = tx.id;
    state.deletedContainerIds = [];
    state.editContainers = items.length
      ? items.map((c) => ({
          id: c.id,
          client_item_id: c.client_item_id || '',
          container_number: compactCode(c.container_number || ''),
          iso_code: compactCode(c.iso_code || ''),
          size_feet: c.size_feet === "20'" ? "20'" : "40'",
          load_status: c.load_status === 'MT' ? 'MT' : 'FL',
          container_type: c.container_type || 'DRY',
        }))
      : [
          {
            id: null,
            client_item_id: '',
            container_number: '',
            iso_code: '',
            size_feet: "40'",
            load_status: 'FL',
            container_type: 'DRY',
          },
        ];

    showEditTxError('');
    el.editTxPlate.value = compactCode(tx.license_plate || '');
    el.editTxDirection.value = tx.direction === 'OUT' ? 'OUT' : 'IN';
    el.editTxDate.value = String(tx.shift_date || '').trim();
    const rawTime = String(tx.display_time || '00:00').trim();
    el.editTxTime.value = /^\d{2}:\d{2}/.test(rawTime) ? rawTime.slice(0, 5) : '00:00';
    el.editTxShift.value = tx.shift_type === 'MALAM' ? 'MALAM' : 'PAGI';
    el.editTxOfficer.value = tx.officer_name || '';

    if (photos.length && el.editTxPhotosBox && el.editTxPhotosStrip) {
      el.editTxPhotosBox.classList.remove('hidden');
      el.editTxPhotosStrip.innerHTML = photos
        .map(
          (p, i) => `
          <button
            type="button"
            data-edit-photo-idx="${i}"
            class="group relative w-16 h-16 rounded-lg overflow-hidden border border-slate-300 bg-slate-100 hover:border-cargo-600 shrink-0"
            title="Perbesar ${escapeHtml(p.label)}"
          >
            <img src="${escapeHtml(p.thumbUrl)}" alt="${escapeHtml(p.label)}" class="w-full h-full object-cover group-hover:scale-105 transition-transform" />
            <span class="absolute bottom-0 inset-x-0 bg-slate-900/75 text-[9px] text-white font-semibold px-1 py-0.5 truncate">${escapeHtml(p.shortTag)}</span>
          </button>`
        )
        .join('');
    } else if (el.editTxPhotosBox) {
      el.editTxPhotosBox.classList.add('hidden');
      if (el.editTxPhotosStrip) el.editTxPhotosStrip.innerHTML = '';
    }

    renderEditTxContainers();
    el.editTxModal.classList.remove('hidden');
    document.body.style.overflow = 'hidden';
    el.editTxPlate.focus();
  }

  function closeEditTxModal() {
    if (!el.editTxModal) return;
    state.editingTxId = null;
    state.editContainers = [];
    state.deletedContainerIds = [];
    el.editTxModal.classList.add('hidden');
    document.body.style.overflow = '';
  }

  async function submitEditTxForm(e) {
    e.preventDefault();
    const txId = state.editingTxId;
    if (!txId) return;

    const plate = compactCode(el.editTxPlate.value);
    const direction = el.editTxDirection.value === 'OUT' ? 'OUT' : 'IN';
    const shiftDate = String(el.editTxDate.value || '').trim();
    const displayTime = String(el.editTxTime.value || '').trim();
    const shiftType = el.editTxShift.value === 'MALAM' ? 'MALAM' : 'PAGI';
    const officerName = String(el.editTxOfficer.value || '').trim();

    if (!plate) {
      showEditTxError('No. Polisi (Nopol) tidak boleh kosong.');
      el.editTxPlate.focus();
      return;
    }
    if (!/^\d{4}-\d{2}-\d{2}$/.test(shiftDate)) {
      showEditTxError('Tanggal transaksi harus valid (YYYY-MM-DD).');
      el.editTxDate.focus();
      return;
    }
    if (!/^\d{2}:\d{2}$/.test(displayTime)) {
      showEditTxError('Jam transaksi harus valid (HH:MM).');
      el.editTxTime.focus();
      return;
    }
    if (!officerName) {
      showEditTxError('Nama petugas tidak boleh kosong.');
      el.editTxOfficer.focus();
      return;
    }

    const cleanedContainers = state.editContainers.map((c) => ({
      ...c,
      container_number: compactCode(c.container_number || ''),
      iso_code: compactCode(c.iso_code || ''),
    }));
    const validContainers = cleanedContainers.filter((c) => c.container_number.length > 0);
    if (!validContainers.length) {
      showEditTxError('Minimal 1 nomor kontainer harus diisi.');
      return;
    }

    showEditTxError('');
    el.editTxSubmitBtn.disabled = true;
    el.editTxSubmitBtn.textContent = 'Menyimpan...';

    try {
      await pb.collection('gate_transactions').update(txId, {
        license_plate: plate,
        direction,
        shift_date: shiftDate,
        display_time: displayTime,
        shift_type: shiftType,
        officer_name: officerName,
      });

      // Delete any removed container items (e.g. removed container #2 or cleared existing item)
      const idsToDelete = new Set(state.deletedContainerIds);
      cleanedContainers.forEach((c) => {
        if (c.id && !c.container_number) idsToDelete.add(c.id);
      });
      for (const delId of idsToDelete) {
        await pb.collection('container_items').delete(delId);
      }

      // Update existing or create new container items
      for (let i = 0; i < validContainers.length; i++) {
        const c = validContainers[i];
        const payload = {
          transaction: txId,
          sequence_order: i + 1,
          container_number: c.container_number,
          iso_code: c.iso_code,
          size_feet: c.size_feet === "20'" ? "20'" : "40'",
          load_status: c.load_status === 'MT' ? 'MT' : 'FL',
          container_type: c.container_type || 'DRY',
          is_iso_valid: isIso6346Valid(c.container_number),
        };
        if (c.id) {
          await pb.collection('container_items').update(c.id, payload);
        } else {
          const clientItemId =
            (window.crypto && typeof window.crypto.randomUUID === 'function')
              ? window.crypto.randomUUID()
              : `web-${Date.now()}-${Math.random().toString(36).slice(2, 10)}`;
          await pb.collection('container_items').create({
            ...payload,
            client_item_id: clientItemId,
          });
        }
      }

      closeEditTxModal();
      await loadAllData({ silent: true });
      showToast(`Transaksi ${plate} berhasil diperbarui.`);
    } catch (err) {
      showEditTxError(err?.message || 'Gagal menyimpan perubahan transaksi.');
    } finally {
      el.editTxSubmitBtn.disabled = false;
      el.editTxSubmitBtn.textContent = 'Simpan Perubahan';
    }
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

  async function commitTrashTransaction(txId, plate) {
    if (!txId) return;
    try {
      const res = await fetch(`${window.location.origin}/api/transactions/${encodeURIComponent(txId)}/trash`, {
        method: 'POST',
        headers: {
          Authorization: pb.authStore.token,
          'Content-Type': 'application/json',
        },
        body: '{}',
      });
      if (!res.ok) {
        const errData = await res.json().catch(() => ({}));
        throw new Error(errData.message || `HTTP ${res.status}`);
      }
      showToast(`Transaksi ${plate || ''} dipindahkan ke Tempat Sampah (30 hari).`.trim());
    } catch (err) {
      showToast(`Gagal menghapus: ${err?.message || 'Coba lagi'}`);
      await loadAllData({ silent: true });
    }
  }

  function undoScheduledDelete() {
    if (!state.undoDelete.txId) return;
    clearTimeout(state.undoDelete.timer);
    const plate = state.undoDelete.plate;
    state.undoDelete.txId = null;
    state.undoDelete.plate = '';
    state.undoDelete.timer = null;
    if (el.undoDeleteBar) el.undoDeleteBar.classList.add('hidden');
    loadAllData({ silent: true });
    showToast(`Penghapusan ${plate || 'transaksi'} dibatalkan.`);
  }

  async function confirmDeleteTransaction() {
    const txId = state.pendingDeleteTxId;
    if (!txId) return;
    const tx = state.transactions.find((t) => t.id === txId);
    const plate = tx ? compactCode(tx.license_plate) : '';
    closeDeleteModal();

    // If another delete was pending undo, finalize it immediately first
    if (state.undoDelete.txId) {
      clearTimeout(state.undoDelete.timer);
      const prevId = state.undoDelete.txId;
      const prevPlate = state.undoDelete.plate;
      state.undoDelete.txId = null;
      state.undoDelete.plate = '';
      state.undoDelete.timer = null;
      commitTrashTransaction(prevId, prevPlate);
    }

    // Hide immediately from board and give 6 seconds to Undo
    state.transactions = state.transactions.filter((t) => t.id !== txId);
    renderBoard();

    state.undoDelete.txId = txId;
    state.undoDelete.plate = plate;
    if (el.undoDeleteText) {
      el.undoDeleteText.textContent = plate ? `Transaksi ${plate} dihapus` : 'Transaksi dihapus';
    }
    if (el.undoDeleteBar) el.undoDeleteBar.classList.remove('hidden');

    state.undoDelete.timer = setTimeout(() => {
      const targetId = state.undoDelete.txId;
      const targetPlate = state.undoDelete.plate;
      state.undoDelete.txId = null;
      state.undoDelete.plate = '';
      state.undoDelete.timer = null;
      if (el.undoDeleteBar) el.undoDeleteBar.classList.add('hidden');
      commitTrashTransaction(targetId, targetPlate);
    }, 6000);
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
          '', '', '', '', '', '',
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
        { wch: 11 }, { wch: 8 }, { wch: 14 }, { wch: 24 },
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
    applyRoleUi();
    el.loginView.classList.add('hidden');
    el.boardView.classList.remove('hidden');
    updateSoundButtonUI();
    refreshAuthSession(true);
    loadAllData();
    startRealtimeSubscriptions();
    fetchJadwalShift(0, false)
      .then((data) => {
        if (data) {
          state.jadwal.data = data;
          updateJadwalHeaderButton(data);
          applyJadwalReadOnlyState(data);
        }
      })
      .catch(() => {});
  }

  document.addEventListener('visibilitychange', () => {
    if (document.visibilityState === 'visible' && pb.authStore.isValid) {
      refreshAuthSession(false);
    }
  });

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
      state.loggedInAt = Date.now();
      if (el.loginAlertBanner) el.loginAlertBanner.classList.add('hidden');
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
  if (el.loginAlertDismissBtn && el.loginAlertBanner) {
    el.loginAlertDismissBtn.addEventListener('click', () => {
      el.loginAlertBanner.classList.add('hidden');
    });
  }
  if (el.offShiftRecheckBtn) {
    el.offShiftRecheckBtn.addEventListener('click', async () => {
      el.offShiftRecheckBtn.disabled = true;
      el.offShiftRecheckBtn.textContent = 'Memeriksa...';
      try {
        await refreshAuthSession(true);
        const data = await fetchJadwalShift(0, true);
        if (data) {
          state.jadwal.data = data;
          updateJadwalHeaderButton(data);
          applyJadwalReadOnlyState(data);
          if (!state.offShiftReadOnly) {
            showToast('Jadwal diperbarui! Akun Anda sekarang aktif di shift ini.');
          } else {
            showToast(state.offShiftMessage || 'Jadwal diperbarui. Akun masih di luar shift aktif.');
          }
        }
      } catch (err) {
        showToast(err?.message || 'Gagal memeriksa jadwal.');
      } finally {
        el.offShiftRecheckBtn.disabled = false;
        el.offShiftRecheckBtn.textContent = 'Cek Jadwal Lagi';
      }
    });
  }
  if (el.undoDeleteBtn) {
    el.undoDeleteBtn.addEventListener('click', undoScheduledDelete);
  }
  if (el.duplicateFilterToggleBtn) {
    el.duplicateFilterToggleBtn.addEventListener('click', () => {
      state.onlyDuplicates = !state.onlyDuplicates;
      renderBoard();
    });
  }
  if (el.scrollTopBtn) {
    window.addEventListener('scroll', () => {
      el.scrollTopBtn.classList.toggle('hidden', window.scrollY < 320);
    }, { passive: true });
    el.scrollTopBtn.addEventListener('click', () => {
      window.scrollTo({ top: 0, behavior: 'smooth' });
    });
  }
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
  function syncClearSearchBtn() {
    if (!el.clearSearchBtn) return;
    el.clearSearchBtn.classList.toggle('hidden', !el.searchInput.value);
  }
  el.searchInput.addEventListener('input', () => {
    syncClearSearchBtn();
    renderBoard();
  });
  if (el.clearSearchBtn) {
    el.clearSearchBtn.addEventListener('click', () => {
      el.searchInput.value = '';
      syncClearSearchBtn();
      renderBoard();
      el.searchInput.focus();
    });
  }
  el.resetFiltersBtn.addEventListener('click', () => {
    el.filterDate.value = getActiveShiftDateString();
    el.filterShift.value = 'ALL';
    if (el.filterDirection) el.filterDirection.value = 'ALL';
    el.searchInput.value = '';
    state.onlyDuplicates = false;
    syncClearSearchBtn();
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

    const editBtn = e.target.closest('[data-edit-tx]');
    if (editBtn) {
      openEditTxModal(editBtn.getAttribute('data-edit-tx'));
      return;
    }

    const delBtn = e.target.closest('[data-delete-tx]');
    if (delBtn) {
      openDeleteModal(delBtn.getAttribute('data-delete-tx'));
    }
  }

  el.txTableBody.addEventListener('click', handleBoardClick);
  el.mobileCardList.addEventListener('click', handleBoardClick);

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

  // Edit Transaction modal listeners
  if (el.editTxCloseBtn) el.editTxCloseBtn.addEventListener('click', closeEditTxModal);
  if (el.editTxCancelBtn) el.editTxCancelBtn.addEventListener('click', closeEditTxModal);
  if (el.editTxForm) el.editTxForm.addEventListener('submit', submitEditTxForm);
  if (el.editTxModal) {
    el.editTxModal.addEventListener('click', (e) => {
      if (e.target === el.editTxModal && !el.editTxSubmitBtn.disabled) closeEditTxModal();
    });
  }
  if (el.editTxTime) {
    el.editTxTime.addEventListener('change', () => {
      const hour = getDisplayHour(el.editTxTime.value);
      if (hour >= 8 && hour < 20) el.editTxShift.value = 'PAGI';
      else if (hour >= 0) el.editTxShift.value = 'MALAM';
    });
  }
  if (el.editTxPhotosStrip) {
    el.editTxPhotosStrip.addEventListener('click', (e) => {
      const btn = e.target.closest('[data-edit-photo-idx]');
      if (!btn || !state.editingTxId) return;
      openLightbox(state.editingTxId, Number(btn.getAttribute('data-edit-photo-idx') || 0));
    });
  }
  if (el.editTxAddContainerBtn) {
    el.editTxAddContainerBtn.addEventListener('click', () => {
      if (state.editContainers.length >= 2) return;
      state.editContainers.push({
        id: null,
        client_item_id: '',
        container_number: '',
        iso_code: '',
        size_feet: "20'",
        load_status: 'FL',
        container_type: 'DRY',
      });
      renderEditTxContainers();
    });
  }
  if (el.editTxContainersList) {
    el.editTxContainersList.addEventListener('click', (e) => {
      const rmBtn = e.target.closest('[data-remove-edit-cidx]');
      if (!rmBtn) return;
      const idx = Number(rmBtn.getAttribute('data-remove-edit-cidx'));
      if (!Number.isFinite(idx) || state.editContainers.length <= 1) return;
      const removed = state.editContainers.splice(idx, 1)[0];
      if (removed && removed.id) state.deletedContainerIds.push(removed.id);
      renderEditTxContainers();
    });

    el.editTxContainersList.addEventListener('input', (e) => {
      const field = e.target.getAttribute('data-edit-field');
      const idx = Number(e.target.getAttribute('data-edit-idx'));
      if (!field || !Number.isFinite(idx) || !state.editContainers[idx]) return;
      const item = state.editContainers[idx];

      if (field === 'container_number') {
        item.container_number = compactCode(e.target.value);
        const badge = el.editTxContainersList.querySelector(`[data-edit-iso-badge="${idx}"]`);
        if (badge) {
          badge.innerHTML = item.container_number
            ? (isIso6346Valid(item.container_number)
              ? '<span class="px-2 py-0.5 rounded bg-emerald-50 text-emerald-800 border border-emerald-200 text-[10px] font-bold">ISO Valid</span>'
              : '<span class="px-2 py-0.5 rounded bg-amber-50 text-amber-800 border border-amber-200 text-[10px] font-bold">Cek Digit</span>')
            : '';
        }
      } else if (field === 'iso_code') {
        item.iso_code = compactCode(e.target.value);
        const inferred = inferFromIsoCode(item.iso_code);
        const card = el.editTxContainersList.querySelector(`[data-edit-cidx="${idx}"]`);
        if (inferred.size_feet) {
          item.size_feet = inferred.size_feet;
          const sizeSel = card && card.querySelector('[data-edit-field="size_feet"]');
          if (sizeSel) sizeSel.value = inferred.size_feet;
        }
        if (inferred.container_type) {
          item.container_type = inferred.container_type;
          const typeSel = card && card.querySelector('[data-edit-field="container_type"]');
          if (typeSel) typeSel.value = inferred.container_type;
        }
      }
    });

    el.editTxContainersList.addEventListener('change', (e) => {
      const field = e.target.getAttribute('data-edit-field');
      const idx = Number(e.target.getAttribute('data-edit-idx'));
      if (!field || !Number.isFinite(idx) || !state.editContainers[idx]) return;
      if (field === 'size_feet' || field === 'load_status' || field === 'container_type') {
        state.editContainers[idx][field] = e.target.value;
      }
    });
  }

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
      if (!el.lightboxModal.classList.contains('hidden')) {
        closeLightbox();
        return;
      }
      if (el.editTxModal && !el.editTxModal.classList.contains('hidden') && !el.editTxSubmitBtn.disabled) {
        closeEditTxModal();
      }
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
    let swReloading = false;
    navigator.serviceWorker.addEventListener('controllerchange', () => {
      if (swReloading) return;
      swReloading = true;
      window.location.reload();
    });
    window.addEventListener('load', () => {
      navigator.serviceWorker
        .register('./sw.js', { updateViaCache: 'none' })
        .then((reg) => reg.update().catch(() => {}))
        .catch(() => {});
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
