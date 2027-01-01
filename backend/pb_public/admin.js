(() => {
  'use strict';

  const STORAGE_KEY = 'cg_admin_auth_v1';

  const state = {
    token: '',
    record: null,
    users: [],
    shiftGroupsData: null,
    activeTab: 'accounts',
    recap: null,
    recapAllMode: false,
    recapView: 'shifts',
    editingUserId: null,
    deletingUser: null,
    purgingTx: null,
    trashItems: [],
    deferredInstallPrompt: null,
    toastTimer: null,
  };

  const el = {
    loginView: document.getElementById('loginView'),
    adminView: document.getElementById('adminView'),
    loginForm: document.getElementById('loginForm'),
    loginEmail: document.getElementById('loginEmail'),
    loginPassword: document.getElementById('loginPassword'),
    loginSubmitBtn: document.getElementById('loginSubmitBtn'),
    loginError: document.getElementById('loginError'),
    installAdminLoginBtn: document.getElementById('installAdminLoginBtn'),
    installAdminBtn: document.getElementById('installAdminBtn'),

    adminIdentityText: document.getElementById('adminIdentityText'),
    logoutBtn: document.getElementById('logoutBtn'),
    tabAccountsBtn: document.getElementById('tabAccountsBtn'),
    tabShiftsBtn: document.getElementById('tabShiftsBtn'),
    tabRecapBtn: document.getElementById('tabRecapBtn'),
    tabTrashBtn: document.getElementById('tabTrashBtn'),
    tabLogsBtn: document.getElementById('tabLogsBtn'),
    accountsPanel: document.getElementById('accountsPanel'),
    shiftsPanel: document.getElementById('shiftsPanel'),
    shiftNowBadge: document.getElementById('shiftNowBadge'),
    refreshShiftsBtn: document.getElementById('refreshShiftsBtn'),
    shiftsLoadingState: document.getElementById('shiftsLoadingState'),
    shiftsErrorState: document.getElementById('shiftsErrorState'),
    shiftsErrorMsg: document.getElementById('shiftsErrorMsg'),
    shiftsRetryBtn: document.getElementById('shiftsRetryBtn'),
    shiftGroupsGrid: document.getElementById('shiftGroupsGrid'),
    shiftAssignSection: document.getElementById('shiftAssignSection'),
    shiftAssignList: document.getElementById('shiftAssignList'),
    recapPanel: document.getElementById('recapPanel'),
    trashPanel: document.getElementById('trashPanel'),
    logsPanel: document.getElementById('logsPanel'),
    refreshTrashBtn: document.getElementById('refreshTrashBtn'),
    trashLoadingState: document.getElementById('trashLoadingState'),
    trashErrorState: document.getElementById('trashErrorState'),
    trashErrorMsg: document.getElementById('trashErrorMsg'),
    trashRetryBtn: document.getElementById('trashRetryBtn'),
    trashEmptyState: document.getElementById('trashEmptyState'),
    trashList: document.getElementById('trashList'),
    purgeModal: document.getElementById('purgeModal'),
    purgeDesc: document.getElementById('purgeDesc'),
    purgeForm: document.getElementById('purgeForm'),
    purgeFeedback: document.getElementById('purgeFeedback'),
    purgeAdminPass: document.getElementById('purgeAdminPass'),
    purgeCancelBtn: document.getElementById('purgeCancelBtn'),
    purgeConfirmBtn: document.getElementById('purgeConfirmBtn'),
    refreshLogsBtn: document.getElementById('refreshLogsBtn'),
    logsLoadingState: document.getElementById('logsLoadingState'),
    logsErrorState: document.getElementById('logsErrorState'),
    logsErrorMsg: document.getElementById('logsErrorMsg'),
    logsRetryBtn: document.getElementById('logsRetryBtn'),
    logsEmptyState: document.getElementById('logsEmptyState'),
    logsList: document.getElementById('logsList'),
    refreshBtn: document.getElementById('refreshBtn'),
    openCreateBtn: document.getElementById('openCreateBtn'),

    recapFrom: document.getElementById('recapFrom'),
    recapTo: document.getElementById('recapTo'),
    presetAllBtn: document.getElementById('presetAllBtn'),
    presetThisMonthBtn: document.getElementById('presetThisMonthBtn'),
    presetLastMonthBtn: document.getElementById('presetLastMonthBtn'),
    preset7DaysBtn: document.getElementById('preset7DaysBtn'),
    loadRecapBtn: document.getElementById('loadRecapBtn'),
    exportRecapXlsxBtn: document.getElementById('exportRecapXlsxBtn'),
    exportRecapCsvBtn: document.getElementById('exportRecapCsvBtn'),
    recapDirectionFilter: document.getElementById('recapDirectionFilter'),
    recapSizeFilter: document.getElementById('recapSizeFilter'),
    recapSearchInput: document.getElementById('recapSearchInput'),
    clearRecapSearchBtn: document.getElementById('clearRecapSearchBtn'),
    recapResetFilterBtn: document.getElementById('recapResetFilterBtn'),
    recapViewShiftsBtn: document.getElementById('recapViewShiftsBtn'),
    recapViewRowsBtn: document.getElementById('recapViewRowsBtn'),
    recapFilterBadge: document.getElementById('recapFilterBadge'),
    recapTruckBox: document.getElementById('recapTruckBox'),
    recapShiftCount: document.getElementById('recapShiftCount'),
    recapInTotal: document.getElementById('recapInTotal'),
    recapInSplit: document.getElementById('recapInSplit'),
    recapOutTotal: document.getElementById('recapOutTotal'),
    recapOutSplit: document.getElementById('recapOutSplit'),
    recapFlMt: document.getElementById('recapFlMt'),
    recapSizeSplit: document.getElementById('recapSizeSplit'),
    recapLoadingState: document.getElementById('recapLoadingState'),
    recapErrorState: document.getElementById('recapErrorState'),
    recapErrorMsg: document.getElementById('recapErrorMsg'),
    recapRetryBtn: document.getElementById('recapRetryBtn'),
    recapEmptyState: document.getElementById('recapEmptyState'),
    recapShiftList: document.getElementById('recapShiftList'),
    recapRowList: document.getElementById('recapRowList'),

    statTotal: document.getElementById('statTotal'),
    statAdmin: document.getElementById('statAdmin'),
    statOfficer: document.getElementById('statOfficer'),
    statPlanner: document.getElementById('statPlanner'),

    loadingState: document.getElementById('loadingState'),
    errorState: document.getElementById('errorState'),
    errorStateMsg: document.getElementById('errorStateMsg'),
    retryBtn: document.getElementById('retryBtn'),
    emptyState: document.getElementById('emptyState'),
    usersList: document.getElementById('usersList'),

    userModal: document.getElementById('userModal'),
    userModalTitle: document.getElementById('userModalTitle'),
    userModalCloseBtn: document.getElementById('userModalCloseBtn'),
    userModalCancelBtn: document.getElementById('userModalCancelBtn'),
    userModalSubmitBtn: document.getElementById('userModalSubmitBtn'),
    userForm: document.getElementById('userForm'),
    userFormFeedback: document.getElementById('userFormFeedback'),
    uName: document.getElementById('uName'),
    uEmail: document.getElementById('uEmail'),
    uRole: document.getElementById('uRole'),
    uShiftGroup: document.getElementById('uShiftGroup'),
    uShiftGroupWrap: document.getElementById('uShiftGroupWrap'),
    uShiftGroupHint: document.getElementById('uShiftGroupHint'),
    uPass: document.getElementById('uPass'),
    uPassLabel: document.getElementById('uPassLabel'),
    uAdminPass: document.getElementById('uAdminPass'),
    generatePassBtn: document.getElementById('generatePassBtn'),

    deleteModal: document.getElementById('deleteModal'),
    deleteDesc: document.getElementById('deleteDesc'),
    deleteForm: document.getElementById('deleteForm'),
    deleteFeedback: document.getElementById('deleteFeedback'),
    deleteAdminPass: document.getElementById('deleteAdminPass'),
    deleteCancelBtn: document.getElementById('deleteCancelBtn'),
    deleteConfirmBtn: document.getElementById('deleteConfirmBtn'),

    toastBanner: document.getElementById('toastBanner'),
  };

  function escapeHtml(val) {
    return String(val ?? '')
      .replace(/&/g, '&amp;')
      .replace(/</g, '&lt;')
      .replace(/>/g, '&gt;')
      .replace(/"/g, '&quot;')
      .replace(/'/g, '&#39;');
  }

  function showToast(msg) {
    el.toastBanner.textContent = msg;
    el.toastBanner.classList.remove('hidden');
    clearTimeout(state.toastTimer);
    state.toastTimer = setTimeout(() => el.toastBanner.classList.add('hidden'), 3200);
  }

  function saveAuth(token, record) {
    state.token = token;
    state.record = record;
    localStorage.setItem(STORAGE_KEY, JSON.stringify({ token, record }));
  }

  function clearAuth() {
    state.token = '';
    state.record = null;
    state.users = [];
    localStorage.removeItem(STORAGE_KEY);
  }

  function loadStoredAuth() {
    try {
      const raw = localStorage.getItem(STORAGE_KEY);
      if (!raw) return false;
      const parsed = JSON.parse(raw);
      if (parsed?.token && parsed?.record && String(parsed.record.role || '').toLowerCase() === 'admin') {
        state.token = parsed.token;
        state.record = parsed.record;
        return true;
      }
    } catch (_) {
      // Ignore corrupt storage
    }
    return false;
  }

  async function apiFetch(path, options = {}) {
    const headers = Object.assign({ 'Content-Type': 'application/json' }, options.headers || {});
    if (state.token) {
      headers.Authorization = state.token;
    }
    const res = await fetch(`${window.location.origin}${path}`, Object.assign({}, options, { headers }));
    const data = await res.json().catch(() => ({}));
    if (res.status === 401 || res.status === 403) {
      if (path !== '/api/collections/users/auth-with-password') {
        clearAuth();
        showLoginView(data.message || 'Sesi berakhir atau akses ditolak. Silakan masuk lagi.');
      }
    }
    if (!res.ok) {
      throw new Error(data.message || `Permintaan gagal (HTTP ${res.status})`);
    }
    return data;
  }

  function generateStrongPassword() {
    const chars = 'ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789';
    const arr = new Uint32Array(12);
    window.crypto.getRandomValues(arr);
    let out = 'Cg#';
    for (let i = 0; i < arr.length; i++) {
      out += chars[arr[i] % chars.length];
    }
    return out;
  }

  function roleBadgeHtml(role) {
    const r = String(role || 'officer').toLowerCase();
    if (r === 'admin') {
      return '<span class="px-2 py-0.5 rounded text-[11px] font-bold bg-harbor-900 text-white uppercase">ADMIN</span>';
    }
    if (r === 'planner') {
      return '<span class="px-2 py-0.5 rounded text-[11px] font-bold bg-blue-100 text-blue-800 uppercase">PLANNER</span>';
    }
    if (r === 'guest') {
      return '<span class="px-2 py-0.5 rounded text-[11px] font-bold bg-slate-200 text-slate-700 uppercase">TAMU</span>';
    }
    return '<span class="px-2 py-0.5 rounded text-[11px] font-bold bg-emerald-100 text-emerald-800 uppercase">OFFICER</span>';
  }

  function initialsOf(name, email) {
    const src = String(name || email || 'U').trim();
    const parts = src.split(/\s+/).slice(0, 2);
    return parts.map((p) => p[0]?.toUpperCase() || '').join('') || 'U';
  }

  function shiftGroupLabel(groupId) {
    if (groupId === 'grup_a') return 'Grup A';
    if (groupId === 'grup_b') return 'Grup B';
    if (groupId === 'grup_c') return 'Grup C';
    return '';
  }

  function shiftGroupBadgeForUser(u) {
    if (String(u.role || '').toLowerCase() === 'guest') return '';
    const sgData = state.shiftGroupsData;
    const match = sgData && Array.isArray(sgData.allUsers)
      ? sgData.allUsers.find((x) => x.id === u.id)
      : null;
    const explicit = String(u.shiftGroup || match?.shiftGroup || '').toLowerCase();
    const effective = explicit || String(match?.effectiveGroup || '').toLowerCase();
    if (!effective) return '';
    const label = shiftGroupLabel(effective);
    const groupInfo = sgData && Array.isArray(sgData.groups)
      ? sgData.groups.find((g) => g.id === effective)
      : null;
    const statusText = groupInfo ? ` (${groupInfo.activeShiftType})` : '';
    const prefix = explicit ? '' : 'Auto: ';
    const cls = groupInfo && groupInfo.isOnDutyNow
      ? 'bg-emerald-50 text-emerald-800 border border-emerald-200'
      : 'bg-harbor-50 text-harbor-900 border border-slate-200';
    return `<span class="px-2 py-0.5 rounded text-[10px] font-bold ${cls}">${escapeHtml(prefix + label + statusText)}</span>`;
  }

  function syncShiftGroupDropdownOptions() {
    if (!el.uShiftGroup) return;
    const prevVal = el.uShiftGroup.value;
    const groups = Array.isArray(state.shiftGroupsData?.groups) ? state.shiftGroupsData.groups : [];
    const options = ['<option value="">Otomatis (Cocokkan nama di jadwalbsi)</option>'];
    const fallbackIds = ['grup_a', 'grup_b', 'grup_c'];
    fallbackIds.forEach((gid) => {
      const g = groups.find((x) => x.id === gid);
      if (g) {
        const membersPreview = (g.jadwalMembers || []).slice(0, 4).join(', ');
        const statusTag = g.isOnDutyNow ? `Aktif: ${g.activeShiftType}` : g.activeShiftType;
        options.push(
          `<option value="${gid}">${escapeHtml(g.label)} (${escapeHtml(statusTag)}${membersPreview ? ' | ' + escapeHtml(membersPreview) : ''})</option>`
        );
      } else {
        options.push(`<option value="${gid}">${escapeHtml(shiftGroupLabel(gid))}</option>`);
      }
    });
    el.uShiftGroup.innerHTML = options.join('');
    el.uShiftGroup.value = prevVal;
  }

  function syncShiftGroupFieldByRole() {
    if (!el.uShiftGroup || !el.uRole) return;
    const isGuestRole = el.uRole.value === 'guest';
    el.uShiftGroup.disabled = isGuestRole;
    if (isGuestRole) {
      el.uShiftGroup.value = '';
      if (el.uShiftGroupHint) {
        el.uShiftGroupHint.textContent = 'Akun Tamu (Guest) selalu mode lihat saja sehingga tidak memerlukan grup shift.';
      }
    } else if (el.uShiftGroupHint) {
      el.uShiftGroupHint.textContent = 'Pilih salah satu dari 3 grup agar akun langsung mengikuti jadwal shift grup tersebut.';
    }
  }

  function renderUsers() {
    const list = state.users;
    el.statTotal.textContent = String(list.length);
    el.statAdmin.textContent = String(list.filter((u) => String(u.role).toLowerCase() === 'admin').length);
    el.statOfficer.textContent = String(list.filter((u) => String(u.role).toLowerCase() === 'officer').length);
    el.statPlanner.textContent = String(list.filter((u) => String(u.role).toLowerCase() === 'planner').length);

    if (!list.length) {
      el.emptyState.classList.remove('hidden');
      el.usersList.innerHTML = '';
      return;
    }
    el.emptyState.classList.add('hidden');

    const myId = state.record?.id || '';
    el.usersList.innerHTML = list.map((u) => {
      const isSelf = u.id === myId;
      return `
        <article class="bg-white rounded-xl border border-slate-200 p-4 flex flex-wrap items-center justify-between gap-3">
          <div class="flex items-center gap-3 min-w-0">
            <div class="w-11 h-11 rounded-full bg-harbor-900 text-white font-bold text-sm flex items-center justify-center shrink-0">${escapeHtml(initialsOf(u.name, u.email))}</div>
            <div class="min-w-0">
              <div class="flex flex-wrap items-center gap-2">
                <span class="font-bold text-sm text-slate-900 truncate">${escapeHtml(u.name || '-')}</span>
                ${roleBadgeHtml(u.role)}
                ${shiftGroupBadgeForUser(u)}
                ${isSelf ? '<span class="px-2 py-0.5 rounded text-[10px] font-bold bg-amber-100 text-amber-800">Akun Anda</span>' : ''}
              </div>
              <div class="text-xs font-mono text-slate-600 truncate">${escapeHtml(u.email)}</div>
            </div>
          </div>

          <div class="flex items-center gap-2">
            <button
              type="button"
              data-edit-user="${escapeHtml(u.id)}"
              class="min-h-[40px] px-3.5 py-1.5 rounded-lg border border-slate-300 bg-white hover:bg-slate-100 text-xs font-semibold text-slate-800"
            >Edit / Reset Sandi</button>
            ${
              isSelf
                ? ''
                : `<button
                    type="button"
                    data-delete-user="${escapeHtml(u.id)}"
                    class="min-h-[40px] px-3 py-1.5 rounded-lg border border-red-200 bg-red-50 hover:bg-red-100 text-xs font-semibold text-red-700"
                  >Hapus</button>`
            }
          </div>
        </article>
      `;
    }).join('');
  }

  async function loadUsers() {
    el.loadingState.classList.remove('hidden');
    el.errorState.classList.add('hidden');
    el.emptyState.classList.add('hidden');
    el.usersList.innerHTML = '';

    try {
      const data = await apiFetch('/api/admin/users', { method: 'GET' });
      state.users = Array.isArray(data.items) ? data.items : [];
      el.loadingState.classList.add('hidden');
      renderUsers();
    } catch (err) {
      el.loadingState.classList.add('hidden');
      el.errorStateMsg.textContent = err.message || 'Gagal memuat daftar akun.';
      el.errorState.classList.remove('hidden');
    }
  }

  function showLoginView(errorMsg = '') {
    el.adminView.classList.add('hidden');
    el.loginView.classList.remove('hidden');
    if (errorMsg) {
      el.loginError.textContent = errorMsg;
      el.loginError.classList.remove('hidden');
    } else {
      el.loginError.classList.add('hidden');
    }
  }

  function formatYmd(d) {
    return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
  }

  function applyRecapPreset(kind) {
    const now = new Date();
    if (kind === 'all') {
      state.recapAllMode = true;
      el.recapFrom.value = '';
      el.recapTo.value = '';
      loadRecap();
      return;
    }
    state.recapAllMode = false;
    if (kind === 'this_month') {
      const start = new Date(now.getFullYear(), now.getMonth(), 1);
      el.recapFrom.value = formatYmd(start);
      el.recapTo.value = formatYmd(now);
    } else if (kind === 'last_month') {
      const start = new Date(now.getFullYear(), now.getMonth() - 1, 1);
      const end = new Date(now.getFullYear(), now.getMonth(), 0);
      el.recapFrom.value = formatYmd(start);
      el.recapTo.value = formatYmd(end);
    } else if (kind === 'last_7') {
      const start = new Date(now.getFullYear(), now.getMonth(), now.getDate() - 6);
      el.recapFrom.value = formatYmd(start);
      el.recapTo.value = formatYmd(now);
    }
    loadRecap();
  }

  function getFilteredRecapRows() {
    const allRows = Array.isArray(state.recap?.rows) ? state.recap.rows : [];
    const dir = el.recapDirectionFilter ? el.recapDirectionFilter.value : 'ALL';
    const size = el.recapSizeFilter ? el.recapSizeFilter.value : 'ALL';
    const q = el.recapSearchInput ? el.recapSearchInput.value.trim().toLowerCase() : '';

    return allRows.filter((r) => {
      if (dir !== 'ALL' && r.direction !== dir) return false;
      if (size !== 'ALL' && r.sizeFeet !== size) return false;
      if (q) {
        const hay = [
          r.licensePlate,
          r.containerNumber,
          r.isoCode,
          r.containerType,
          r.officerName,
          r.actualDate,
          r.displayTime,
          r.direction,
        ]
          .filter(Boolean)
          .join(' ')
          .toLowerCase();
        if (!hay.includes(q)) return false;
      }
      return true;
    });
  }

  function computeRecapAggregates(rows) {
    const truckKeys = new Set();
    const shiftMap = new Map();
    const summary = {
      totalTrucks: 0,
      totalBoxes: 0,
      inBoxes: 0,
      in20: 0,
      in40: 0,
      outBoxes: 0,
      out20: 0,
      out40: 0,
      total20: 0,
      total40: 0,
      fl: 0,
      mt: 0,
    };

    for (const r of rows) {
      const txKey = `${r.actualDate}|${r.displayTime}|${r.licensePlate}|${r.direction}|${r.capturedAt}`;
      const isNewTx = !truckKeys.has(txKey);
      if (isNewTx) {
        truckKeys.add(txKey);
        summary.totalTrucks++;
      }

      const shiftType = String(r.shiftLabel || '').startsWith('PAGI') ? 'PAGI' : 'MALAM';
      const sKey = `${r.shiftStartDate}|${shiftType}`;
      if (!shiftMap.has(sKey)) {
        shiftMap.set(sKey, {
          shiftStartDate: r.shiftStartDate,
          shiftType,
          shiftLabel: r.shiftLabel,
          txSet: new Set(),
          trucks: 0,
          boxes: 0,
          in20: 0,
          in40: 0,
          out20: 0,
          out40: 0,
          beforeIn20: 0,
          beforeIn40: 0,
          beforeOut20: 0,
          beforeOut40: 0,
          afterIn20: 0,
          afterIn40: 0,
          afterOut20: 0,
          afterOut40: 0,
          fl: 0,
          mt: 0,
          officersSet: new Set(),
        });
      }
      const b = shiftMap.get(sKey);
      if (!b.txSet.has(txKey)) {
        b.txSet.add(txKey);
        b.trucks++;
      }
      if (r.officerName) b.officersSet.add(r.officerName);

      if (r.containerNumber) {
        summary.totalBoxes++;
        b.boxes++;
        const is20 = r.sizeFeet === "20'";
        const is40 = r.sizeFeet === "40'";
        const isNextDayRow = shiftType === 'MALAM' && (
          r.dayNote === 'Ganti Hari (+1)' ||
          (r.actualDate && r.shiftStartDate && r.actualDate > r.shiftStartDate)
        );
        if (is20) summary.total20++;
        if (is40) summary.total40++;
        if (r.direction === 'IN') {
          summary.inBoxes++;
          if (is20) {
            summary.in20++;
            b.in20++;
            if (isNextDayRow) b.afterIn20++; else b.beforeIn20++;
          }
          if (is40) {
            summary.in40++;
            b.in40++;
            if (isNextDayRow) b.afterIn40++; else b.beforeIn40++;
          }
        } else {
          summary.outBoxes++;
          if (is20) {
            summary.out20++;
            b.out20++;
            if (isNextDayRow) b.afterOut20++; else b.beforeOut20++;
          }
          if (is40) {
            summary.out40++;
            b.out40++;
            if (isNextDayRow) b.afterOut40++; else b.beforeOut40++;
          }
        }
        if (r.loadStatus === 'FL') { summary.fl++; b.fl++; }
        if (r.loadStatus === 'MT') { summary.mt++; b.mt++; }
      }
    }

    function addDaysYmdAdmin(ymd, delta) {
      if (!/^\d{4}-\d{2}-\d{2}$/.test(String(ymd || ''))) return '';
      const p = ymd.split('-').map(Number);
      const d = new Date(Date.UTC(p[0], p[1] - 1, p[2] + delta));
      return `${d.getUTCFullYear()}-${String(d.getUTCMonth() + 1).padStart(2, '0')}-${String(d.getUTCDate()).padStart(2, '0')}`;
    }

    const byShift = Array.from(shiftMap.entries())
      .sort((a, b) => b[0].localeCompare(a[0]))
      .map(([, b]) => ({
        shiftStartDate: b.shiftStartDate,
        nextDate: addDaysYmdAdmin(b.shiftStartDate, 1),
        shiftType: b.shiftType,
        shiftLabel: b.shiftLabel,
        trucks: b.trucks,
        boxes: b.boxes,
        in20: b.in20,
        in40: b.in40,
        out20: b.out20,
        out40: b.out40,
        beforeIn20: b.beforeIn20,
        beforeIn40: b.beforeIn40,
        beforeOut20: b.beforeOut20,
        beforeOut40: b.beforeOut40,
        afterIn20: b.afterIn20,
        afterIn40: b.afterIn40,
        afterOut20: b.afterOut20,
        afterOut40: b.afterOut40,
        fl: b.fl,
        mt: b.mt,
        officers: Array.from(b.officersSet).join(', '),
      }));

    return { summary, byShift };
  }

  function setRecapSubView(view) {
    state.recapView = view;
    const showShifts = view === 'shifts';
    el.recapViewShiftsBtn.className = showShifts
      ? 'min-h-[36px] px-3 py-1 rounded-md bg-harbor-900 text-white text-xs font-bold'
      : 'min-h-[36px] px-3 py-1 rounded-md text-slate-700 hover:bg-slate-100 text-xs font-semibold';
    el.recapViewRowsBtn.className = !showShifts
      ? 'min-h-[36px] px-3 py-1 rounded-md bg-harbor-900 text-white text-xs font-bold'
      : 'min-h-[36px] px-3 py-1 rounded-md text-slate-700 hover:bg-slate-100 text-xs font-semibold';
    renderRecap();
  }

  function renderRecap() {
    if (!state.recap) return;
    const rows = getFilteredRecapRows();
    const { summary: s, byShift: shifts } = computeRecapAggregates(rows);

    el.recapTruckBox.textContent = `${s.totalTrucks} / ${s.totalBoxes}`;
    el.recapShiftCount.textContent = `${shifts.length} shift tercatat`;
    el.recapInTotal.textContent = String(s.inBoxes);
    el.recapInSplit.textContent = `${s.in20}x20' | ${s.in40}x40'`;
    el.recapOutTotal.textContent = String(s.outBoxes);
    el.recapOutSplit.textContent = `${s.out20}x20' | ${s.out40}x40'`;
    el.recapFlMt.textContent = `${s.fl} / ${s.mt}`;
    el.recapSizeSplit.textContent = `20': ${s.total20} | 40': ${s.total40}`;

    el.recapViewShiftsBtn.textContent = `Ringkasan Per Shift (${shifts.length})`;
    el.recapViewRowsBtn.textContent = `Daftar Transaksi (${rows.length})`;

    const periodLabel = state.recapAllMode
      ? 'Semua Data'
      : `${state.recap.from || '-'} s/d ${state.recap.to || '-'}`;
    el.recapFilterBadge.textContent = `Periode: ${periodLabel}`;

    if (!rows.length) {
      el.recapEmptyState.classList.remove('hidden');
      el.recapShiftList.classList.add('hidden');
      el.recapRowList.classList.add('hidden');
      el.recapShiftList.innerHTML = '';
      el.recapRowList.innerHTML = '';
      return;
    }

    el.recapEmptyState.classList.add('hidden');

    if (state.recapView === 'shifts') {
      el.recapRowList.classList.add('hidden');
      el.recapShiftList.classList.remove('hidden');
      el.recapShiftList.innerHTML = shifts.map((b) => {
        const isPagi = b.shiftType === 'PAGI';
        const badge = isPagi
          ? '<span class="px-2 py-0.5 rounded text-[11px] font-bold bg-emerald-100 text-emerald-800 font-mono">PAGI 08-20</span>'
          : '<span class="px-2 py-0.5 rounded text-[11px] font-bold bg-blue-100 text-harbor-900 font-mono">MALAM 20-08</span>';
        const malamSplitHtml = !isPagi
          ? `
            <div class="grid grid-cols-1 sm:grid-cols-2 gap-2 pt-2 border-t border-slate-100">
              <div class="rounded-lg bg-slate-50 border border-slate-200 px-3 py-2 flex items-center justify-between gap-2 text-xs">
                <div>
                  <div class="font-mono font-bold text-slate-900">${escapeHtml(b.shiftStartDate)}</div>
                  <div class="text-[10px] text-slate-500">Sebelum 00:00 (20:00-23:59)</div>
                </div>
                <div class="font-mono text-right space-y-0.5">
                  <div class="text-emerald-700 font-semibold">IN ${b.beforeIn20 + b.beforeIn40} <span class="text-[10px] font-normal">(${b.beforeIn20}x20' | ${b.beforeIn40}x40')</span></div>
                  <div class="text-blue-700 font-semibold">OUT ${b.beforeOut20 + b.beforeOut40} <span class="text-[10px] font-normal">(${b.beforeOut20}x20' | ${b.beforeOut40}x40')</span></div>
                </div>
              </div>
              <div class="rounded-lg bg-slate-50 border border-slate-200 px-3 py-2 flex items-center justify-between gap-2 text-xs">
                <div>
                  <div class="font-mono font-bold text-slate-900">${escapeHtml(b.nextDate || '-')}</div>
                  <div class="text-[10px] text-slate-500">Sesudah 00:00 (00:00-07:59)</div>
                </div>
                <div class="font-mono text-right space-y-0.5">
                  <div class="text-emerald-700 font-semibold">IN ${b.afterIn20 + b.afterIn40} <span class="text-[10px] font-normal">(${b.afterIn20}x20' | ${b.afterIn40}x40')</span></div>
                  <div class="text-blue-700 font-semibold">OUT ${b.afterOut20 + b.afterOut40} <span class="text-[10px] font-normal">(${b.afterOut20}x20' | ${b.afterOut40}x40')</span></div>
                </div>
              </div>
            </div>
          `
          : '';
        return `
          <article class="bg-white rounded-xl border border-slate-200 p-4 space-y-2">
            <div class="flex flex-wrap items-center justify-between gap-2">
              <div class="flex items-center gap-2">
                <span class="font-mono font-bold text-sm text-slate-900">${escapeHtml(b.shiftStartDate)}</span>
                ${badge}
              </div>
              <span class="text-xs font-semibold text-slate-600">Petugas: ${escapeHtml(b.officers || '-')}</span>
            </div>
            <div class="grid grid-cols-2 sm:grid-cols-4 gap-2 text-xs pt-1 border-t border-slate-100">
              <div><span class="text-slate-500">Truk / Box:</span> <strong class="font-mono text-slate-900">${b.trucks} / ${b.boxes}</strong></div>
              <div><span class="text-emerald-700 font-semibold">IN:</span> <strong class="font-mono">${b.in20}x20' | ${b.in40}x40'</strong></div>
              <div><span class="text-blue-700 font-semibold">OUT:</span> <strong class="font-mono">${b.out20}x20' | ${b.out40}x40'</strong></div>
              <div><span class="text-slate-500">FL / MT:</span> <strong class="font-mono text-slate-900">${b.fl} / ${b.mt}</strong></div>
            </div>
            ${malamSplitHtml}
          </article>
        `;
      }).join('');
    } else {
      el.recapShiftList.classList.add('hidden');
      el.recapRowList.classList.remove('hidden');
      const ordered = rows.slice().reverse();
      el.recapRowList.innerHTML = ordered.map((r) => {
        const isIn = r.direction === 'IN';
        const dirBadge = isIn
          ? '<span class="px-2 py-0.5 rounded text-[11px] font-bold bg-emerald-100 text-emerald-800">IN</span>'
          : '<span class="px-2 py-0.5 rounded text-[11px] font-bold bg-blue-100 text-blue-800">OUT</span>';
        return `
          <article class="bg-white rounded-xl border border-slate-200 px-4 py-3 flex flex-wrap items-center justify-between gap-2">
            <div class="space-y-1 min-w-0">
              <div class="flex flex-wrap items-center gap-2">
                ${dirBadge}
                <span class="font-mono font-bold text-sm text-slate-900">${escapeHtml(r.containerNumber || '-')}</span>
                <span class="px-1.5 py-0.5 rounded bg-slate-100 text-slate-700 font-mono text-[11px] font-bold">${escapeHtml(r.loadStatus || '-')} ${escapeHtml(r.sizeFeet || '')}</span>
                <span class="font-mono font-semibold text-xs text-harbor-900">${escapeHtml(r.licensePlate || '-')}</span>
              </div>
              <div class="text-[11px] text-slate-500">
                ${escapeHtml(r.actualDate)} ${escapeHtml(r.displayTime)} &bull; ${escapeHtml(r.shiftLabel)} &bull; Petugas: ${escapeHtml(r.officerName || '-')}${r.updatedBy ? ` &bull; <span class="text-amber-700 font-semibold">Diedit: ${escapeHtml(r.updatedBy)}</span>` : ''}
              </div>
            </div>
            <div class="flex items-center gap-1.5 shrink-0">
              ${r.containerNumber ? `<button type="button" data-copy-text="${escapeHtml(r.containerNumber)}" class="min-h-[34px] px-2.5 py-1 rounded border border-slate-300 bg-white hover:bg-slate-100 text-[11px] font-semibold text-slate-700">Salin Kont.</button>` : ''}
              ${r.licensePlate ? `<button type="button" data-copy-text="${escapeHtml(r.licensePlate)}" class="min-h-[34px] px-2.5 py-1 rounded border border-slate-300 bg-white hover:bg-slate-100 text-[11px] font-semibold text-slate-700">Salin Nopol</button>` : ''}
            </div>
          </article>
        `;
      }).join('');
    }
  }

  async function loadRecap() {
    el.recapLoadingState.classList.remove('hidden');
    el.recapErrorState.classList.add('hidden');
    el.recapEmptyState.classList.add('hidden');
    el.recapShiftList.innerHTML = '';
    el.recapRowList.innerHTML = '';

    const params = new URLSearchParams();
    if (state.recapAllMode) {
      params.set('all', '1');
    } else {
      if (el.recapFrom.value) params.set('from', el.recapFrom.value);
      if (el.recapTo.value) params.set('to', el.recapTo.value);
    }

    try {
      const data = await apiFetch(`/api/admin/recap?${params.toString()}`, { method: 'GET' });
      state.recap = data;
      if (!state.recapAllMode) {
        el.recapFrom.value = data.from || el.recapFrom.value;
        el.recapTo.value = data.to || el.recapTo.value;
      }
      el.recapLoadingState.classList.add('hidden');
      renderRecap();
    } catch (err) {
      el.recapLoadingState.classList.add('hidden');
      el.recapErrorMsg.textContent = err.message || 'Gagal memuat rekap shift.';
      el.recapErrorState.classList.remove('hidden');
    }
  }

  function exportRecap(format) {
    const data = state.recap;
    const filteredRows = getFilteredRecapRows();
    if (!data || filteredRows.length === 0) {
      showToast('Tidak ada data transaksi sesuai filter untuk di-export.');
      return;
    }
    const { summary: s, byShift } = computeRecapAggregates(filteredRows);

    const headers = [
      'No', 'No_Kontainer', 'Muatan', 'Ukuran', 'Nopol',
      'Arah', 'Jam', 'Tanggal_Aktual', 'Keterangan_Hari',
      'Tanggal_Shift', 'Shift', 'Tipe_Kontainer', 'Kode_ISO',
      'Valid_ISO', 'Urutan_Kontainer', 'Petugas', 'Waktu_Capture',
    ];

    function mapRows(rowList) {
      return rowList.map((r, idx) => [
        idx + 1, r.containerNumber, r.loadStatus, r.sizeFeet, r.licensePlate,
        r.direction, r.displayTime, r.actualDate, r.dayNote,
        r.shiftStartDate, r.shiftLabel, r.containerType, r.isoCode,
        r.validIso, r.sequenceOrder, r.officerName, r.capturedAt,
      ]);
    }

    const dirTag = (el.recapDirectionFilter?.value || 'ALL').toLowerCase();
    const periodTag = state.recapAllMode ? 'semua_data' : `${data.from}_sd_${data.to}`;
    const tag = `${periodTag}_${dirTag}`;

    if (format === 'XLSX') {
      if (typeof XLSX === 'undefined') {
        showToast('Library Excel belum termuat. Coba CSV atau muat ulang.');
        return;
      }
      const wb = XLSX.utils.book_new();
      const colWidths = [
        { wch: 5 }, { wch: 15 }, { wch: 8 }, { wch: 8 }, { wch: 13 },
        { wch: 6 }, { wch: 7 }, { wch: 13 }, { wch: 18 },
        { wch: 13 }, { wch: 18 }, { wch: 10 }, { wch: 9 },
        { wch: 11 }, { wch: 8 }, { wch: 14 }, { wch: 24 },
      ];

      const shiftHeaders = ['Tanggal_Shift', 'Shift', 'Truk', 'Total_Box', "IN_20'", "IN_40'", "OUT_20'", "OUT_40'", 'FL', 'MT', 'Petugas'];
      const shiftRows = byShift.map((b) => [
        b.shiftStartDate, b.shiftLabel, b.trucks, b.boxes, b.in20, b.in40, b.out20, b.out40, b.fl, b.mt, b.officers,
      ]);
      const wsShift = XLSX.utils.aoa_to_sheet([shiftHeaders, ...shiftRows]);
      wsShift['!cols'] = [{ wch: 13 }, { wch: 18 }, { wch: 7 }, { wch: 10 }, { wch: 8 }, { wch: 8 }, { wch: 9 }, { wch: 9 }, { wch: 6 }, { wch: 6 }, { wch: 18 }];
      XLSX.utils.book_append_sheet(wb, wsShift, 'Rekap Per Shift');

      const wsAll = XLSX.utils.aoa_to_sheet([headers, ...mapRows(filteredRows)]);
      wsAll['!cols'] = colWidths;
      XLSX.utils.book_append_sheet(wb, wsAll, 'Semua (IN & OUT)');

      const wsIn = XLSX.utils.aoa_to_sheet([headers, ...mapRows(filteredRows.filter((r) => r.direction === 'IN'))]);
      wsIn['!cols'] = colWidths;
      XLSX.utils.book_append_sheet(wb, wsIn, 'Masuk (IN)');

      const wsOut = XLSX.utils.aoa_to_sheet([headers, ...mapRows(filteredRows.filter((r) => r.direction === 'OUT'))]);
      wsOut['!cols'] = colWidths;
      XLSX.utils.book_append_sheet(wb, wsOut, 'Keluar (OUT)');

      const wsSum = XLSX.utils.aoa_to_sheet([
        ['Metrik', 'Nilai'],
        ['Periode', state.recapAllMode ? 'Semua Data' : `${data.from} s/d ${data.to}`],
        ['Filter Arah', el.recapDirectionFilter?.value || 'ALL'],
        ['Jumlah Shift', byShift.length],
        ['Total Truk', s.totalTrucks || 0],
        ['Total Box Kontainer', s.totalBoxes || 0],
        ['IN Total (Box)', s.inBoxes || 0],
        ["IN 20'", s.in20 || 0],
        ["IN 40'", s.in40 || 0],
        ['OUT Total (Box)', s.outBoxes || 0],
        ["OUT 20'", s.out20 || 0],
        ["OUT 40'", s.out40 || 0],
        ["Total 20'", s.total20 || 0],
        ["Total 40'", s.total40 || 0],
        ['Full (FL)', s.fl || 0],
        ['Empty (MT)', s.mt || 0],
      ]);
      wsSum['!cols'] = [{ wch: 24 }, { wch: 26 }];
      XLSX.utils.book_append_sheet(wb, wsSum, 'Ringkasan');

      const filename = `containergate_rekap_${tag}.xlsx`;
      XLSX.writeFile(wb, filename);
      showToast(`Excel rekap diunduh: ${filename}`);
      return;
    }

    function csvEsc(v) {
      const str = String(v ?? '');
      return /[",\n\r]/.test(str) ? `"${str.replace(/"/g, '""')}"` : str;
    }
    const lines = [headers.join(','), ...mapRows(filteredRows).map((row) => row.map(csvEsc).join(','))];
    const blob = new Blob(['\uFEFF' + lines.join('\r\n')], { type: 'text/csv;charset=utf-8;' });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = `containergate_rekap_${tag}.csv`;
    document.body.appendChild(a);
    a.click();
    document.body.removeChild(a);
    URL.revokeObjectURL(url);
    showToast(`CSV rekap diunduh: containergate_rekap_${tag}.csv`);
  }

  function formatWibDateTime(isoStr) {
    if (!isoStr) return '-';
    const ms = Date.parse(isoStr.replace(' ', 'T'));
    if (!Number.isFinite(ms)) return isoStr;
    const d = new Date(ms + 7 * 3600 * 1000);
    const y = d.getUTCFullYear();
    const m = String(d.getUTCMonth() + 1).padStart(2, '0');
    const day = String(d.getUTCDate()).padStart(2, '0');
    const h = String(d.getUTCHours()).padStart(2, '0');
    const min = String(d.getUTCMinutes()).padStart(2, '0');
    return `${y}-${m}-${day} ${h}:${min} WIB`;
  }

  async function loadLoginLogs() {
    if (!el.logsList) return;
    el.logsLoadingState.classList.remove('hidden');
    el.logsErrorState.classList.add('hidden');
    el.logsEmptyState.classList.add('hidden');
    el.logsList.innerHTML = '';

    try {
      const data = await apiFetch('/api/admin/login-logs', { method: 'GET' });
      const items = Array.isArray(data.items) ? data.items : [];
      el.logsLoadingState.classList.add('hidden');
      if (!items.length) {
        el.logsEmptyState.classList.remove('hidden');
        return;
      }
      el.logsList.innerHTML = items.map((item) => {
        const isAndroid = item.clientType === 'android';
        const clientBadge = isAndroid
          ? '<span class="px-2 py-0.5 rounded text-[10px] font-bold bg-emerald-100 text-emerald-800 uppercase">ANDROID</span>'
          : '<span class="px-2 py-0.5 rounded text-[10px] font-bold bg-slate-200 text-slate-700 uppercase">WEB</span>';
        return `
          <article class="bg-white rounded-xl border border-slate-200 px-4 py-3 flex flex-wrap items-center justify-between gap-2">
            <div class="space-y-1 min-w-0">
              <div class="flex flex-wrap items-center gap-2">
                <span class="font-bold text-sm text-slate-900">${escapeHtml(item.userName)}</span>
                ${roleBadgeHtml(item.userRole)}
                ${clientBadge}
              </div>
              <div class="text-xs text-slate-600">${escapeHtml(item.deviceLabel)} &bull; <span class="font-mono text-slate-500">${escapeHtml(item.userEmail)}</span></div>
            </div>
            <div class="text-right font-mono text-xs shrink-0">
              <div class="font-bold text-slate-900">${escapeHtml(formatWibDateTime(item.created))}</div>
              <div class="text-[11px] text-slate-500">IP: ${escapeHtml(item.ipAddress)}</div>
            </div>
          </article>
        `;
      }).join('');
    } catch (err) {
      el.logsLoadingState.classList.add('hidden');
      el.logsErrorState.classList.remove('hidden');
      el.logsErrorMsg.textContent = err.message || 'Gagal memuat riwayat login.';
    }
  }

  async function loadTrash() {
    if (!el.trashList) return;
    el.trashLoadingState.classList.remove('hidden');
    el.trashErrorState.classList.add('hidden');
    el.trashEmptyState.classList.add('hidden');
    el.trashList.innerHTML = '';

    try {
      const data = await apiFetch('/api/admin/trash', { method: 'GET' });
      const items = Array.isArray(data.items) ? data.items : [];
      state.trashItems = items;
      el.trashLoadingState.classList.add('hidden');
      if (!items.length) {
        el.trashEmptyState.classList.remove('hidden');
        return;
      }

      el.trashList.innerHTML = items.map((tx) => {
        const isIn = tx.direction === 'IN';
        const dirBadge = isIn
          ? '<span class="px-2 py-0.5 rounded text-[11px] font-bold bg-emerald-100 text-emerald-800">IN</span>'
          : '<span class="px-2 py-0.5 rounded text-[11px] font-bold bg-blue-100 text-blue-800">OUT</span>';
        const containersText = (tx.containers || [])
          .map((c) => `${c.containerNumber || '-'} (${c.loadStatus || '-'} ${c.sizeFeet || ''})`)
          .join(', ') || 'Tanpa kontainer';
        return `
          <article class="bg-white rounded-xl border border-slate-200 p-4 flex flex-wrap items-center justify-between gap-3">
            <div class="space-y-1 min-w-0">
              <div class="flex flex-wrap items-center gap-2">
                ${dirBadge}
                <span class="font-mono font-bold text-sm text-slate-900">${escapeHtml(tx.licensePlate)}</span>
                <span class="text-xs font-mono text-slate-600">${escapeHtml(tx.shiftDate)} ${escapeHtml(tx.displayTime)} (${escapeHtml(tx.shiftType)})</span>
              </div>
              <div class="text-xs font-mono text-slate-800">${escapeHtml(containersText)}</div>
              <div class="text-[11px] text-slate-500">
                Petugas: ${escapeHtml(tx.officerName)} &bull; Dihapus oleh <strong class="text-red-700">${escapeHtml(tx.deletedBy)}</strong> (${escapeHtml(formatWibDateTime(tx.deletedAt))}) &bull; Sisa ${tx.remainingDays} hari
              </div>
            </div>
            <div class="flex items-center gap-2 shrink-0">
              <button
                type="button"
                data-restore-tx="${escapeHtml(tx.id)}"
                class="min-h-[38px] px-3.5 py-1.5 rounded-lg bg-emerald-600 hover:bg-emerald-700 text-xs font-bold text-white"
              >Pulihkan</button>
              <button
                type="button"
                data-purge-tx="${escapeHtml(tx.id)}"
                class="min-h-[38px] px-3 py-1.5 rounded-lg border border-red-200 bg-red-50 hover:bg-red-100 text-xs font-semibold text-red-700"
              >Hapus Permanen</button>
            </div>
          </article>
        `;
      }).join('');
    } catch (err) {
      el.trashLoadingState.classList.add('hidden');
      el.trashErrorState.classList.remove('hidden');
      el.trashErrorMsg.textContent = err.message || 'Gagal memuat Tempat Sampah.';
    }
  }

  function openPurgeModal(tx) {
    if (!tx || !el.purgeModal) return;
    state.purgingTx = tx;
    el.purgeDesc.textContent = `Transaksi ${tx.licensePlate} (${tx.shiftDate} ${tx.displayTime}) beserta foto terkait akan dihapus permanen dan tidak bisa dipulihkan lagi.`;
    el.purgeAdminPass.value = '';
    el.purgeFeedback.classList.add('hidden');
    el.purgeModal.classList.remove('hidden');
    el.purgeAdminPass.focus();
  }

  function closePurgeModal() {
    if (!el.purgeModal) return;
    el.purgeModal.classList.add('hidden');
    state.purgingTx = null;
  }

  function shortDayName(ymd) {
    const parts = String(ymd || '').split('-').map(Number);
    if (parts.length !== 3) return '';
    const d = new Date(Date.UTC(parts[0], parts[1] - 1, parts[2]));
    const names = ['Min', 'Sen', 'Sel', 'Rab', 'Kam', 'Jum', 'Sab'];
    return `${names[d.getUTCDay()]} ${parts[2]}`;
  }

  function renderShiftGroups() {
    const data = state.shiftGroupsData;
    if (!data) return;

    if (el.shiftNowBadge) {
      el.shiftNowBadge.textContent = `Aktif: ${data.currentShiftType} (${data.activeShiftDate})`;
    }

    const groups = Array.isArray(data.groups) ? data.groups : [];
    if (el.shiftGroupsGrid) {
      el.shiftGroupsGrid.innerHTML = groups.map((g) => {
        const isOnDuty = Boolean(g.isOnDutyNow);
        const statusCls = g.activeShiftType === 'PAGI'
          ? 'bg-emerald-100 text-emerald-800 border-emerald-200'
          : (g.activeShiftType === 'MALAM'
            ? 'bg-blue-100 text-blue-800 border-blue-200'
            : 'bg-slate-100 text-slate-600 border-slate-200');
        const cardBorder = isOnDuty ? 'border-emerald-400 ring-1 ring-emerald-200' : 'border-slate-200';
        const statusText = isOnDuty ? `TUGAS: ${g.activeShiftType}` : g.activeShiftType;

        const weekStrip = (g.weekSchedule || []).map((day) => {
          const isToday = day.tanggal === data.today;
          const code = day.shiftType === 'PAGI' ? 'P' : (day.shiftType === 'MALAM' ? 'M' : 'O');
          const pillCls = day.shiftType === 'PAGI'
            ? 'bg-emerald-50 text-emerald-800 border-emerald-200'
            : (day.shiftType === 'MALAM'
              ? 'bg-blue-50 text-blue-800 border-blue-200'
              : 'bg-slate-50 text-slate-500 border-slate-200');
          return `
            <div class="flex flex-col items-center rounded border px-1 py-1 text-center ${pillCls} ${isToday ? 'ring-1 ring-harbor-900 font-bold' : ''}">
              <span class="text-[9px] leading-tight">${escapeHtml(shortDayName(day.tanggal))}</span>
              <span class="text-[11px] font-mono font-bold mt-0.5">${code}</span>
            </div>
          `;
        }).join('');

        const jadwalMembersHtml = (g.jadwalMembers || []).length
          ? g.jadwalMembers.map((m) => `<span class="px-2 py-0.5 rounded bg-slate-100 text-slate-700 text-[11px] font-medium">${escapeHtml(m)}</span>`).join('')
          : '<span class="text-xs text-slate-400">Belum ada nama di jadwal</span>';

        const assignedUsersHtml = (g.assignedUsers || []).length
          ? g.assignedUsers.map((u) => `
              <div class="flex items-center justify-between gap-2 rounded-lg bg-slate-50 border border-slate-200 px-2.5 py-2">
                <div class="min-w-0">
                  <div class="flex items-center gap-1.5 flex-wrap">
                    <span class="font-bold text-xs text-slate-900 truncate">${escapeHtml(u.name || '-')}</span>
                    ${roleBadgeHtml(u.role)}
                  </div>
                  <div class="text-[10px] text-slate-500 truncate">${escapeHtml(u.isExplicit ? 'Diatur Admin' : 'Otomatis dari nama')}</div>
                </div>
                <button
                  type="button"
                  data-edit-user="${escapeHtml(u.id)}"
                  class="min-h-[30px] px-2 py-1 rounded border border-slate-300 bg-white hover:bg-slate-100 text-[11px] font-semibold text-slate-700 shrink-0"
                >Edit</button>
              </div>
            `).join('')
          : '<div class="text-xs text-slate-400 italic py-1">Belum ada akun ContainerGate di grup ini.</div>';

        return `
          <article class="bg-white rounded-xl border ${cardBorder} p-4 flex flex-col justify-between gap-3">
            <div class="space-y-3">
              <div class="flex items-center justify-between gap-2">
                <h3 class="text-base font-bold text-harbor-900">${escapeHtml(g.label)}</h3>
                <span class="px-2 py-0.5 rounded border text-[11px] font-bold font-mono ${statusCls}">${escapeHtml(statusText)}</span>
              </div>

              <div class="grid grid-cols-7 gap-1" title="P = Pagi, M = Malam, O = Off">${weekStrip}</div>

              <div class="space-y-1">
                <div class="text-[10px] font-bold uppercase text-slate-500">Anggota di jadwalbsi.rilah.site</div>
                <div class="flex flex-wrap gap-1">${jadwalMembersHtml}</div>
              </div>

              <div class="space-y-1.5 pt-2 border-t border-slate-100">
                <div class="text-[10px] font-bold uppercase text-slate-500">Akun ContainerGate (${(g.assignedUsers || []).length})</div>
                <div class="space-y-1.5">${assignedUsersHtml}</div>
              </div>
            </div>

            <button
              type="button"
              data-create-user-group="${escapeHtml(g.id)}"
              class="w-full min-h-[38px] px-3 py-1.5 rounded-lg border border-cargo-600 text-cargo-600 hover:bg-orange-50 text-xs font-bold transition-colors"
            >+ Buat Akun di ${escapeHtml(g.label)}</button>
          </article>
        `;
      }).join('');
    }

    const allUsers = Array.isArray(data.allUsers) ? data.allUsers : [];
    if (el.shiftAssignSection && el.shiftAssignList) {
      el.shiftAssignSection.classList.toggle('hidden', allUsers.length === 0);
      el.shiftAssignList.innerHTML = allUsers.map((u) => {
        const isGuest = u.role === 'guest';
        const autoNote = !u.isExplicit && u.autoGroup
          ? `Cocok otomatis: ${shiftGroupLabel(u.autoGroup)}`
          : (u.isExplicit ? `Diatur manual ke ${shiftGroupLabel(u.shiftGroup)}` : 'Belum terhubung ke grup');
        return `
          <div class="py-3 flex flex-wrap items-center justify-between gap-3">
            <div class="min-w-0">
              <div class="flex flex-wrap items-center gap-2">
                <span class="font-bold text-sm text-slate-900">${escapeHtml(u.name || '-')}</span>
                ${roleBadgeHtml(u.role)}
              </div>
              <div class="text-xs text-slate-500">
                <span class="font-mono">${escapeHtml(u.email)}</span> &bull; ${escapeHtml(isGuest ? 'Selalu mode lihat saja' : autoNote)}
              </div>
            </div>
            <div class="flex items-center gap-2 shrink-0">
              ${
                isGuest
                  ? '<span class="px-2.5 py-1.5 rounded-lg bg-slate-100 text-slate-500 text-xs font-semibold">Mode Tamu</span>'
                  : `<select
                      data-assign-shift-user="${escapeHtml(u.id)}"
                      aria-label="Pilih grup shift untuk ${escapeHtml(u.name || u.email)}"
                      class="min-h-[40px] rounded-lg border border-slate-300 px-3 py-1.5 text-xs font-semibold text-slate-900 bg-white"
                    >
                      <option value="" ${u.shiftGroup === '' ? 'selected' : ''}>Otomatis${u.autoGroup ? ' (' + escapeHtml(shiftGroupLabel(u.autoGroup)) + ')' : ''}</option>
                      <option value="grup_a" ${u.shiftGroup === 'grup_a' ? 'selected' : ''}>Grup A</option>
                      <option value="grup_b" ${u.shiftGroup === 'grup_b' ? 'selected' : ''}>Grup B</option>
                      <option value="grup_c" ${u.shiftGroup === 'grup_c' ? 'selected' : ''}>Grup C</option>
                    </select>`
              }
            </div>
          </div>
        `;
      }).join('');
    }
  }

  async function loadShiftGroups(forceRefresh = false, silent = false) {
    if (!silent && el.shiftsLoadingState) {
      el.shiftsLoadingState.classList.remove('hidden');
      if (el.shiftsErrorState) el.shiftsErrorState.classList.add('hidden');
      if (el.shiftGroupsGrid) el.shiftGroupsGrid.innerHTML = '';
      if (el.shiftAssignSection) el.shiftAssignSection.classList.add('hidden');
    }
    try {
      const q = forceRefresh ? '?refresh=1' : '';
      const data = await apiFetch(`/api/admin/shift-groups${q}`, { method: 'GET' });
      state.shiftGroupsData = data;
      syncShiftGroupDropdownOptions();
      if (!silent && el.shiftsLoadingState) el.shiftsLoadingState.classList.add('hidden');
      renderShiftGroups();
      if (state.users.length) renderUsers();
    } catch (err) {
      if (!silent) {
        if (el.shiftsLoadingState) el.shiftsLoadingState.classList.add('hidden');
        if (el.shiftsErrorMsg) el.shiftsErrorMsg.textContent = err.message || 'Gagal memuat grup shift.';
        if (el.shiftsErrorState) el.shiftsErrorState.classList.remove('hidden');
      }
    }
  }

  function switchAdminTab(tab) {
    state.activeTab = tab;
    const isAcc = tab === 'accounts';
    const isShifts = tab === 'shifts';
    const isRecap = tab === 'recap';
    const isTrash = tab === 'trash';
    const isLogs = tab === 'logs';
    el.accountsPanel.classList.toggle('hidden', !isAcc);
    if (el.shiftsPanel) el.shiftsPanel.classList.toggle('hidden', !isShifts);
    el.recapPanel.classList.toggle('hidden', !isRecap);
    if (el.trashPanel) el.trashPanel.classList.toggle('hidden', !isTrash);
    if (el.logsPanel) el.logsPanel.classList.toggle('hidden', !isLogs);

    const activeCls = 'min-h-[42px] rounded-lg bg-harbor-900 text-white text-xs sm:text-sm font-bold transition-colors';
    const idleCls = 'min-h-[42px] rounded-lg bg-transparent text-slate-700 hover:bg-slate-100 text-xs sm:text-sm font-semibold transition-colors';
    el.tabAccountsBtn.className = isAcc ? activeCls : idleCls;
    if (el.tabShiftsBtn) el.tabShiftsBtn.className = isShifts ? activeCls : idleCls;
    el.tabRecapBtn.className = isRecap ? activeCls : idleCls;
    if (el.tabTrashBtn) el.tabTrashBtn.className = isTrash ? activeCls : idleCls;
    if (el.tabLogsBtn) el.tabLogsBtn.className = isLogs ? activeCls : idleCls;

    if (isShifts) {
      loadShiftGroups(false, false);
    } else if (isRecap && !state.recap) {
      applyRecapPreset('this_month');
    } else if (isTrash) {
      loadTrash();
    } else if (isLogs) {
      loadLoginLogs();
    }
  }

  function showAdminView() {
    el.loginView.classList.add('hidden');
    el.adminView.classList.remove('hidden');
    el.adminIdentityText.textContent = `${state.record?.name || 'Admin'} (${state.record?.email || ''})`;
    switchAdminTab('accounts');
    loadUsers();
    loadShiftGroups(false, true);
  }

  function setUserFormFeedback(isOk, msg) {
    if (!msg) {
      el.userFormFeedback.classList.add('hidden');
      return;
    }
    el.userFormFeedback.textContent = msg;
    el.userFormFeedback.className = isOk
      ? 'rounded-lg px-3.5 py-2.5 text-xs font-medium bg-emerald-50 text-emerald-800 border border-emerald-200'
      : 'rounded-lg px-3.5 py-2.5 text-xs font-medium bg-red-50 text-red-800 border border-red-200';
  }

  function openUserModal(user = null, presetShiftGroup = '') {
    state.editingUserId = user ? user.id : null;
    setUserFormFeedback(false, '');
    syncShiftGroupDropdownOptions();
    el.uName.value = user ? (user.name || '') : '';
    el.uEmail.value = user ? (user.email || '') : '';
    el.uRole.value = user ? String(user.role || 'officer').toLowerCase() : 'officer';
    if (el.uShiftGroup) {
      el.uShiftGroup.value = user ? String(user.shiftGroup || '').toLowerCase() : String(presetShiftGroup || '').toLowerCase();
    }
    syncShiftGroupFieldByRole();
    el.uPass.value = '';
    el.uPass.type = 'password';
    el.uAdminPass.value = '';
    el.uAdminPass.type = 'password';

    if (user) {
      el.userModalTitle.textContent = `Edit Akun: ${user.name || user.email}`;
      el.uPassLabel.textContent = 'Reset Kata Sandi (opsional, min. 8 karakter)';
      el.uPass.placeholder = 'Kosongkan jika tidak mengubah sandi';
      el.userModalSubmitBtn.textContent = 'Simpan Perubahan';
    } else {
      const grpSuffix = presetShiftGroup ? ` (${shiftGroupLabel(presetShiftGroup)})` : '';
      el.userModalTitle.textContent = `Tambah Akun Baru${grpSuffix}`;
      el.uPassLabel.textContent = 'Kata Sandi Awal (wajib, min. 8 karakter)';
      el.uPass.placeholder = 'Minimal 8 karakter';
      el.userModalSubmitBtn.textContent = 'Buat Akun';
    }

    el.userModal.classList.remove('hidden');
    el.uName.focus();
  }

  function closeUserModal() {
    el.userModal.classList.add('hidden');
    state.editingUserId = null;
  }

  function openDeleteModal(user) {
    state.deletingUser = user;
    el.deleteDesc.textContent = `Akun ${user.name || '-'} (${user.email}) akan dihapus permanen dan tidak bisa masuk lagi ke aplikasi.`;
    el.deleteFeedback.classList.add('hidden');
    el.deleteAdminPass.value = '';
    el.deleteAdminPass.type = 'password';
    el.deleteModal.classList.remove('hidden');
    el.deleteAdminPass.focus();
  }

  function closeDeleteModal() {
    el.deleteModal.classList.add('hidden');
    state.deletingUser = null;
  }

  // Event listeners
  document.addEventListener('click', (e) => {
    const toggleBtn = e.target.closest('[data-toggle-pass]');
    if (toggleBtn) {
      const targetId = toggleBtn.getAttribute('data-toggle-pass');
      const input = document.getElementById(targetId);
      if (!input) return;
      const showing = input.type === 'text';
      input.type = showing ? 'password' : 'text';
      toggleBtn.textContent = showing ? 'Lihat' : 'Tutup';
      return;
    }

    const createGroupBtn = e.target.closest('[data-create-user-group]');
    if (createGroupBtn) {
      const grp = createGroupBtn.getAttribute('data-create-user-group') || '';
      openUserModal(null, grp);
      return;
    }

    const editBtn = e.target.closest('[data-edit-user]');
    if (editBtn) {
      const uid = editBtn.getAttribute('data-edit-user');
      const user = state.users.find((u) => u.id === uid)
        || (state.shiftGroupsData?.allUsers || []).find((u) => u.id === uid);
      if (user) openUserModal(user);
      return;
    }

    const delBtn = e.target.closest('[data-delete-user]');
    if (delBtn) {
      const uid = delBtn.getAttribute('data-delete-user');
      const user = state.users.find((u) => u.id === uid);
      if (user) openDeleteModal(user);
      return;
    }

    const copyBtn = e.target.closest('[data-copy-text]');
    if (copyBtn) {
      const text = copyBtn.getAttribute('data-copy-text') || '';
      if (text && navigator.clipboard) {
        navigator.clipboard.writeText(text).then(() => showToast(`Disalin: ${text}`)).catch(() => {});
      }
    }
  });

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
      const res = await apiFetch('/api/collections/users/auth-with-password', {
        method: 'POST',
        body: JSON.stringify({ identity: email, password }),
      });
      const rec = res.record || {};
      if (String(rec.role || '').toLowerCase() !== 'admin') {
        clearAuth();
        el.loginError.textContent = 'Akses ditolak. Hanya akun dengan peran ADMIN yang dapat membuka panel ini.';
        el.loginError.classList.remove('hidden');
        return;
      }
      saveAuth(res.token, rec);
      el.loginPassword.value = '';
      showAdminView();
    } catch (err) {
      el.loginError.textContent = err.message || 'Email atau kata sandi tidak cocok.';
      el.loginError.classList.remove('hidden');
    } finally {
      el.loginSubmitBtn.disabled = false;
      el.loginSubmitBtn.textContent = 'Masuk Panel Admin';
    }
  });

  el.logoutBtn.addEventListener('click', () => {
    clearAuth();
    showLoginView();
  });

  el.tabAccountsBtn.addEventListener('click', () => switchAdminTab('accounts'));
  if (el.tabShiftsBtn) el.tabShiftsBtn.addEventListener('click', () => switchAdminTab('shifts'));
  if (el.refreshShiftsBtn) el.refreshShiftsBtn.addEventListener('click', () => loadShiftGroups(true, false));
  if (el.shiftsRetryBtn) el.shiftsRetryBtn.addEventListener('click', () => loadShiftGroups(true, false));
  if (el.uRole) el.uRole.addEventListener('change', syncShiftGroupFieldByRole);
  if (el.shiftAssignList) {
    el.shiftAssignList.addEventListener('change', async (e) => {
      const sel = e.target.closest('[data-assign-shift-user]');
      if (!sel) return;
      const userId = sel.getAttribute('data-assign-shift-user');
      const shiftGroup = sel.value;
      sel.disabled = true;
      try {
        const res = await apiFetch('/api/admin/shift-groups/assign', {
          method: 'POST',
          body: JSON.stringify({ userId, shiftGroup }),
        });
        const label = shiftGroup ? shiftGroupLabel(shiftGroup) : 'Otomatis';
        showToast(`${res.record?.name || 'Akun'} ditempatkan ke ${label}.`);
        await Promise.all([loadShiftGroups(false, true), loadUsers()]);
      } catch (err) {
        showToast(err.message || 'Gagal memindahkan grup shift.');
        await loadShiftGroups(false, true);
      } finally {
        sel.disabled = false;
      }
    });
  }
  el.tabRecapBtn.addEventListener('click', () => switchAdminTab('recap'));
  if (el.tabTrashBtn) el.tabTrashBtn.addEventListener('click', () => switchAdminTab('trash'));
  if (el.tabLogsBtn) el.tabLogsBtn.addEventListener('click', () => switchAdminTab('logs'));
  if (el.refreshTrashBtn) el.refreshTrashBtn.addEventListener('click', loadTrash);
  if (el.trashRetryBtn) el.trashRetryBtn.addEventListener('click', loadTrash);
  if (el.trashList) {
    el.trashList.addEventListener('click', async (e) => {
      const restoreBtn = e.target.closest('[data-restore-tx]');
      if (restoreBtn) {
        const id = restoreBtn.getAttribute('data-restore-tx');
        restoreBtn.disabled = true;
        restoreBtn.textContent = 'Memulihkan...';
        try {
          const res = await apiFetch(`/api/admin/trash/${encodeURIComponent(id)}/restore`, {
            method: 'POST',
            body: '{}',
          });
          showToast(`Transaksi ${res.licensePlate || ''} berhasil dipulihkan.`);
          await loadTrash();
        } catch (err) {
          showToast(err.message || 'Gagal memulihkan transaksi.');
          restoreBtn.disabled = false;
          restoreBtn.textContent = 'Pulihkan';
        }
        return;
      }
      const purgeBtn = e.target.closest('[data-purge-tx]');
      if (purgeBtn) {
        const id = purgeBtn.getAttribute('data-purge-tx');
        const target = state.trashItems.find((t) => t.id === id);
        if (target) openPurgeModal(target);
      }
    });
  }
  if (el.purgeCancelBtn) el.purgeCancelBtn.addEventListener('click', closePurgeModal);
  if (el.purgeModal) {
    el.purgeModal.addEventListener('click', (e) => {
      if (e.target === el.purgeModal) closePurgeModal();
    });
  }
  if (el.purgeForm) {
    el.purgeForm.addEventListener('submit', async (e) => {
      e.preventDefault();
      if (!state.purgingTx) return;
      el.purgeFeedback.classList.add('hidden');
      const adminPassword = el.purgeAdminPass.value;
      if (!adminPassword) {
        el.purgeFeedback.textContent = 'Kata sandi Admin Anda wajib diisi.';
        el.purgeFeedback.classList.remove('hidden');
        return;
      }
      el.purgeConfirmBtn.disabled = true;
      el.purgeConfirmBtn.textContent = 'Menghapus...';
      try {
        const target = state.purgingTx;
        await apiFetch(`/api/admin/trash/${encodeURIComponent(target.id)}/purge`, {
          method: 'POST',
          body: JSON.stringify({ adminPassword }),
        });
        closePurgeModal();
        showToast(`Transaksi ${target.licensePlate} dihapus permanen.`);
        await loadTrash();
      } catch (err) {
        el.purgeFeedback.textContent = err.message || 'Gagal menghapus permanen.';
        el.purgeFeedback.classList.remove('hidden');
      } finally {
        el.purgeConfirmBtn.disabled = false;
        el.purgeConfirmBtn.textContent = 'Hapus Permanen';
      }
    });
  }
  if (el.refreshLogsBtn) el.refreshLogsBtn.addEventListener('click', loadLoginLogs);
  if (el.logsRetryBtn) el.logsRetryBtn.addEventListener('click', loadLoginLogs);
  el.presetAllBtn.addEventListener('click', () => applyRecapPreset('all'));
  el.presetThisMonthBtn.addEventListener('click', () => applyRecapPreset('this_month'));
  el.presetLastMonthBtn.addEventListener('click', () => applyRecapPreset('last_month'));
  el.preset7DaysBtn.addEventListener('click', () => applyRecapPreset('last_7'));
  el.loadRecapBtn.addEventListener('click', () => {
    state.recapAllMode = !el.recapFrom.value && !el.recapTo.value;
    loadRecap();
  });
  el.recapRetryBtn.addEventListener('click', loadRecap);
  el.exportRecapXlsxBtn.addEventListener('click', () => exportRecap('XLSX'));
  el.exportRecapCsvBtn.addEventListener('click', () => exportRecap('CSV'));
  el.recapViewShiftsBtn.addEventListener('click', () => setRecapSubView('shifts'));
  el.recapViewRowsBtn.addEventListener('click', () => setRecapSubView('rows'));
  el.recapDirectionFilter.addEventListener('change', () => {
    if (el.recapDirectionFilter.value !== 'ALL' && state.recapView !== 'rows') {
      setRecapSubView('rows');
    } else {
      renderRecap();
    }
  });
  el.recapSizeFilter.addEventListener('change', () => {
    if (el.recapSizeFilter.value !== 'ALL' && state.recapView !== 'rows') {
      setRecapSubView('rows');
    } else {
      renderRecap();
    }
  });
  function syncClearRecapSearchBtn() {
    if (!el.clearRecapSearchBtn) return;
    el.clearRecapSearchBtn.classList.toggle('hidden', !el.recapSearchInput.value);
  }
  el.recapSearchInput.addEventListener('input', () => {
    syncClearRecapSearchBtn();
    if (el.recapSearchInput.value.trim() && state.recapView !== 'rows') {
      setRecapSubView('rows');
    } else {
      renderRecap();
    }
  });
  if (el.clearRecapSearchBtn) {
    el.clearRecapSearchBtn.addEventListener('click', () => {
      el.recapSearchInput.value = '';
      syncClearRecapSearchBtn();
      renderRecap();
      el.recapSearchInput.focus();
    });
  }
  el.recapResetFilterBtn.addEventListener('click', () => {
    el.recapDirectionFilter.value = 'ALL';
    el.recapSizeFilter.value = 'ALL';
    el.recapSearchInput.value = '';
    syncClearRecapSearchBtn();
    renderRecap();
  });

  el.refreshBtn.addEventListener('click', loadUsers);
  el.retryBtn.addEventListener('click', loadUsers);
  el.openCreateBtn.addEventListener('click', () => openUserModal(null));
  el.userModalCloseBtn.addEventListener('click', closeUserModal);
  el.userModalCancelBtn.addEventListener('click', closeUserModal);
  el.userModal.addEventListener('click', (e) => {
    if (e.target === el.userModal) closeUserModal();
  });

  el.generatePassBtn.addEventListener('click', () => {
    const pw = generateStrongPassword();
    el.uPass.value = pw;
    el.uPass.type = 'text';
    const toggle = el.uPass.parentElement?.querySelector('[data-toggle-pass="uPass"]');
    if (toggle) toggle.textContent = 'Tutup';
    if (navigator.clipboard) {
      navigator.clipboard.writeText(pw).catch(() => {});
      showToast('Sandi acak dibuat & disalin ke clipboard.');
    }
  });

  el.userForm.addEventListener('submit', async (e) => {
    e.preventDefault();
    setUserFormFeedback(false, '');

    const name = el.uName.value.trim();
    const email = el.uEmail.value.trim();
    const role = el.uRole.value;
    const shiftGroup = role === 'guest' ? '' : (el.uShiftGroup ? el.uShiftGroup.value : '');
    const pass = el.uPass.value;
    const adminPassword = el.uAdminPass.value;

    if (!name || !email) {
      setUserFormFeedback(false, 'Nama dan email wajib diisi.');
      return;
    }
    if (!state.editingUserId && pass.length < 8) {
      setUserFormFeedback(false, 'Kata sandi akun baru minimal 8 karakter.');
      return;
    }
    if (state.editingUserId && pass && pass.length < 8) {
      setUserFormFeedback(false, 'Kata sandi baru minimal 8 karakter.');
      return;
    }
    if (!adminPassword) {
      setUserFormFeedback(false, 'Kata sandi Admin Anda wajib diisi untuk verifikasi.');
      return;
    }

    el.userModalSubmitBtn.disabled = true;
    const prevLabel = el.userModalSubmitBtn.textContent;
    el.userModalSubmitBtn.textContent = 'Menyimpan...';

    try {
      if (state.editingUserId) {
        const res = await apiFetch(`/api/admin/users/${encodeURIComponent(state.editingUserId)}`, {
          method: 'PATCH',
          body: JSON.stringify({
            adminPassword,
            name,
            email,
            role,
            shiftGroup,
            newPassword: pass,
          }),
        });
        if (res.freshToken && res.record) {
          saveAuth(res.freshToken, res.record);
          el.adminIdentityText.textContent = `${res.record.name || 'Admin'} (${res.record.email || ''})`;
        }
        closeUserModal();
        showToast(pass ? `Akun ${name} diperbarui & sandi direset.` : `Akun ${name} diperbarui.`);
      } else {
        await apiFetch('/api/admin/users', {
          method: 'POST',
          body: JSON.stringify({
            adminPassword,
            name,
            email,
            role,
            shiftGroup,
            password: pass,
          }),
        });
        closeUserModal();
        const grpNote = shiftGroup ? ` di ${shiftGroupLabel(shiftGroup)}` : '';
        showToast(`Akun baru ${name} berhasil dibuat${grpNote}.`);
      }
      await Promise.all([loadUsers(), loadShiftGroups(false, true)]);
    } catch (err) {
      setUserFormFeedback(false, err.message || 'Gagal menyimpan perubahan akun.');
    } finally {
      el.userModalSubmitBtn.disabled = false;
      el.userModalSubmitBtn.textContent = prevLabel;
    }
  });

  el.deleteCancelBtn.addEventListener('click', closeDeleteModal);
  el.deleteModal.addEventListener('click', (e) => {
    if (e.target === el.deleteModal) closeDeleteModal();
  });

  el.deleteForm.addEventListener('submit', async (e) => {
    e.preventDefault();
    if (!state.deletingUser) return;
    el.deleteFeedback.classList.add('hidden');

    const adminPassword = el.deleteAdminPass.value;
    if (!adminPassword) {
      el.deleteFeedback.textContent = 'Kata sandi Admin Anda wajib diisi.';
      el.deleteFeedback.classList.remove('hidden');
      return;
    }

    el.deleteConfirmBtn.disabled = true;
    el.deleteConfirmBtn.textContent = 'Menghapus...';

    try {
      const target = state.deletingUser;
      await apiFetch(`/api/admin/users/${encodeURIComponent(target.id)}/delete`, {
        method: 'POST',
        body: JSON.stringify({ adminPassword }),
      });
      closeDeleteModal();
      showToast(`Akun ${target.name || target.email} telah dihapus.`);
      await loadUsers();
    } catch (err) {
      el.deleteFeedback.textContent = err.message || 'Gagal menghapus akun.';
      el.deleteFeedback.classList.remove('hidden');
    } finally {
      el.deleteConfirmBtn.disabled = false;
      el.deleteConfirmBtn.textContent = 'Ya, Hapus Akun';
    }
  });

  document.addEventListener('keydown', (e) => {
    if (e.key === 'Escape') {
      if (!el.userModal.classList.contains('hidden')) closeUserModal();
      if (!el.deleteModal.classList.contains('hidden')) closeDeleteModal();
      if (el.purgeModal && !el.purgeModal.classList.contains('hidden')) closePurgeModal();
    }
  });

  // PWA Install
  function setInstallVisible(visible) {
    [el.installAdminBtn, el.installAdminLoginBtn].forEach((btn) => {
      if (!btn) return;
      btn.classList.toggle('hidden', !visible);
    });
  }

  async function triggerInstall() {
    if (!state.deferredInstallPrompt) return;
    const ev = state.deferredInstallPrompt;
    state.deferredInstallPrompt = null;
    ev.prompt();
    const res = await ev.userChoice;
    if (res?.outcome === 'accepted') {
      setInstallVisible(false);
      showToast('Aplikasi CG Admin sedang dipasang...');
    }
  }

  if (el.installAdminBtn) el.installAdminBtn.addEventListener('click', triggerInstall);
  if (el.installAdminLoginBtn) el.installAdminLoginBtn.addEventListener('click', triggerInstall);

  window.addEventListener('beforeinstallprompt', (e) => {
    e.preventDefault();
    state.deferredInstallPrompt = e;
    setInstallVisible(true);
  });

  window.addEventListener('appinstalled', () => {
    state.deferredInstallPrompt = null;
    setInstallVisible(false);
  });

  let lastAdminRefreshAt = 0;
  async function refreshAdminSession(force = false) {
    if (!state.token) return;
    const now = Date.now();
    if (!force && now - lastAdminRefreshAt < 6 * 3600 * 1000) return;
    try {
      const res = await apiFetch('/api/collections/users/auth-refresh', { method: 'POST' });
      if (res && res.token && res.record) {
        if (String(res.record.role || '').toLowerCase() !== 'admin') {
          clearAuth();
          showLoginView('Akses ditolak. Peran akun Anda bukan Admin.');
          return;
        }
        saveAuth(res.token, res.record);
        lastAdminRefreshAt = Date.now();
        el.adminIdentityText.textContent = `${res.record.name || 'Admin'} (${res.record.email || ''})`;
      }
    } catch (_) {
      // apiFetch already handles 401/403 logout
    }
  }

  document.addEventListener('visibilitychange', () => {
    if (document.visibilityState === 'visible' && state.token) {
      refreshAdminSession(false);
    }
  });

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
  if (loadStoredAuth()) {
    showAdminView();
    refreshAdminSession(true);
  } else {
    showLoginView();
  }
})();
