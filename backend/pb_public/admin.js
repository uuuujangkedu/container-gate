(() => {
  'use strict';

  const STORAGE_KEY = 'cg_admin_auth_v1';

  const state = {
    token: '',
    record: null,
    users: [],
    activeTab: 'accounts',
    recap: null,
    editingUserId: null,
    deletingUser: null,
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
    tabRecapBtn: document.getElementById('tabRecapBtn'),
    accountsPanel: document.getElementById('accountsPanel'),
    recapPanel: document.getElementById('recapPanel'),
    refreshBtn: document.getElementById('refreshBtn'),
    openCreateBtn: document.getElementById('openCreateBtn'),

    recapFrom: document.getElementById('recapFrom'),
    recapTo: document.getElementById('recapTo'),
    presetThisMonthBtn: document.getElementById('presetThisMonthBtn'),
    presetLastMonthBtn: document.getElementById('presetLastMonthBtn'),
    preset7DaysBtn: document.getElementById('preset7DaysBtn'),
    loadRecapBtn: document.getElementById('loadRecapBtn'),
    exportRecapXlsxBtn: document.getElementById('exportRecapXlsxBtn'),
    exportRecapCsvBtn: document.getElementById('exportRecapCsvBtn'),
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
    return '<span class="px-2 py-0.5 rounded text-[11px] font-bold bg-emerald-100 text-emerald-800 uppercase">OFFICER</span>';
  }

  function initialsOf(name, email) {
    const src = String(name || email || 'U').trim();
    const parts = src.split(/\s+/).slice(0, 2);
    return parts.map((p) => p[0]?.toUpperCase() || '').join('') || 'U';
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

  function renderRecap() {
    const data = state.recap;
    if (!data) return;
    const s = data.summary || {};
    const shifts = Array.isArray(data.byShift) ? data.byShift : [];

    el.recapTruckBox.textContent = `${s.totalTrucks || 0} / ${s.totalBoxes || 0}`;
    el.recapShiftCount.textContent = `${shifts.length} shift tercatat`;
    el.recapInTotal.textContent = String(s.inBoxes || 0);
    el.recapInSplit.textContent = `${s.in20 || 0}x20' | ${s.in40 || 0}x40'`;
    el.recapOutTotal.textContent = String(s.outBoxes || 0);
    el.recapOutSplit.textContent = `${s.out20 || 0}x20' | ${s.out40 || 0}x40'`;
    el.recapFlMt.textContent = `${s.fl || 0} / ${s.mt || 0}`;
    el.recapSizeSplit.textContent = `20': ${s.total20 || 0} | 40': ${s.total40 || 0}`;

    if (!shifts.length) {
      el.recapEmptyState.classList.remove('hidden');
      el.recapShiftList.innerHTML = '';
      return;
    }
    el.recapEmptyState.classList.add('hidden');
    el.recapShiftList.innerHTML = shifts.map((b) => {
      const isPagi = b.shiftType === 'PAGI';
      const badge = isPagi
        ? '<span class="px-2 py-0.5 rounded text-[11px] font-bold bg-emerald-100 text-emerald-800 font-mono">PAGI 08-20</span>'
        : '<span class="px-2 py-0.5 rounded text-[11px] font-bold bg-blue-100 text-harbor-900 font-mono">MALAM 20-08</span>';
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
        </article>
      `;
    }).join('');
  }

  async function loadRecap() {
    el.recapLoadingState.classList.remove('hidden');
    el.recapErrorState.classList.add('hidden');
    el.recapEmptyState.classList.add('hidden');
    el.recapShiftList.innerHTML = '';

    const params = new URLSearchParams();
    if (el.recapFrom.value) params.set('from', el.recapFrom.value);
    if (el.recapTo.value) params.set('to', el.recapTo.value);

    try {
      const data = await apiFetch(`/api/admin/recap?${params.toString()}`, { method: 'GET' });
      state.recap = data;
      el.recapFrom.value = data.from || el.recapFrom.value;
      el.recapTo.value = data.to || el.recapTo.value;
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
    if (!data || !Array.isArray(data.rows) || data.rows.length === 0) {
      showToast('Tidak ada data transaksi pada rentang ini untuk di-export.');
      return;
    }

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

    const tag = `${data.from}_sd_${data.to}`;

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
      const shiftRows = (data.byShift || []).map((b) => [
        b.shiftStartDate, b.shiftLabel, b.trucks, b.boxes, b.in20, b.in40, b.out20, b.out40, b.fl, b.mt, b.officers,
      ]);
      const wsShift = XLSX.utils.aoa_to_sheet([shiftHeaders, ...shiftRows]);
      wsShift['!cols'] = [{ wch: 13 }, { wch: 18 }, { wch: 7 }, { wch: 10 }, { wch: 8 }, { wch: 8 }, { wch: 9 }, { wch: 9 }, { wch: 6 }, { wch: 6 }, { wch: 18 }];
      XLSX.utils.book_append_sheet(wb, wsShift, 'Rekap Per Shift');

      const wsAll = XLSX.utils.aoa_to_sheet([headers, ...mapRows(data.rows)]);
      wsAll['!cols'] = colWidths;
      XLSX.utils.book_append_sheet(wb, wsAll, 'Semua (IN & OUT)');

      const wsIn = XLSX.utils.aoa_to_sheet([headers, ...mapRows(data.rows.filter((r) => r.direction === 'IN'))]);
      wsIn['!cols'] = colWidths;
      XLSX.utils.book_append_sheet(wb, wsIn, 'Masuk (IN)');

      const wsOut = XLSX.utils.aoa_to_sheet([headers, ...mapRows(data.rows.filter((r) => r.direction === 'OUT'))]);
      wsOut['!cols'] = colWidths;
      XLSX.utils.book_append_sheet(wb, wsOut, 'Keluar (OUT)');

      const s = data.summary || {};
      const wsSum = XLSX.utils.aoa_to_sheet([
        ['Metrik', 'Nilai'],
        ['Periode', `${data.from} s/d ${data.to}`],
        ['Jumlah Shift', (data.byShift || []).length],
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
    const lines = [headers.join(','), ...mapRows(data.rows).map((row) => row.map(csvEsc).join(','))];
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

  function switchAdminTab(tab) {
    state.activeTab = tab;
    const isAcc = tab === 'accounts';
    el.accountsPanel.classList.toggle('hidden', !isAcc);
    el.recapPanel.classList.toggle('hidden', isAcc);
    el.tabAccountsBtn.className = isAcc
      ? 'min-h-[42px] rounded-lg bg-harbor-900 text-white text-xs sm:text-sm font-bold transition-colors'
      : 'min-h-[42px] rounded-lg bg-transparent text-slate-700 hover:bg-slate-100 text-xs sm:text-sm font-semibold transition-colors';
    el.tabRecapBtn.className = !isAcc
      ? 'min-h-[42px] rounded-lg bg-harbor-900 text-white text-xs sm:text-sm font-bold transition-colors'
      : 'min-h-[42px] rounded-lg bg-transparent text-slate-700 hover:bg-slate-100 text-xs sm:text-sm font-semibold transition-colors';
    if (!isAcc && !state.recap) {
      applyRecapPreset('this_month');
    }
  }

  function showAdminView() {
    el.loginView.classList.add('hidden');
    el.adminView.classList.remove('hidden');
    el.adminIdentityText.textContent = `${state.record?.name || 'Admin'} (${state.record?.email || ''})`;
    switchAdminTab('accounts');
    loadUsers();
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

  function openUserModal(user = null) {
    state.editingUserId = user ? user.id : null;
    setUserFormFeedback(false, '');
    el.uName.value = user ? (user.name || '') : '';
    el.uEmail.value = user ? (user.email || '') : '';
    el.uRole.value = user ? String(user.role || 'officer').toLowerCase() : 'officer';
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
      el.userModalTitle.textContent = 'Tambah Akun Baru';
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

    const editBtn = e.target.closest('[data-edit-user]');
    if (editBtn) {
      const uid = editBtn.getAttribute('data-edit-user');
      const user = state.users.find((u) => u.id === uid);
      if (user) openUserModal(user);
      return;
    }

    const delBtn = e.target.closest('[data-delete-user]');
    if (delBtn) {
      const uid = delBtn.getAttribute('data-delete-user');
      const user = state.users.find((u) => u.id === uid);
      if (user) openDeleteModal(user);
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
  el.tabRecapBtn.addEventListener('click', () => switchAdminTab('recap'));
  el.presetThisMonthBtn.addEventListener('click', () => applyRecapPreset('this_month'));
  el.presetLastMonthBtn.addEventListener('click', () => applyRecapPreset('last_month'));
  el.preset7DaysBtn.addEventListener('click', () => applyRecapPreset('last_7'));
  el.loadRecapBtn.addEventListener('click', loadRecap);
  el.recapRetryBtn.addEventListener('click', loadRecap);
  el.exportRecapXlsxBtn.addEventListener('click', () => exportRecap('XLSX'));
  el.exportRecapCsvBtn.addEventListener('click', () => exportRecap('CSV'));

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
            password: pass,
          }),
        });
        closeUserModal();
        showToast(`Akun baru ${name} berhasil dibuat.`);
      }
      await loadUsers();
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

  if ('serviceWorker' in navigator) {
    window.addEventListener('load', () => {
      navigator.serviceWorker.register('./sw.js').catch(() => {});
    });
  }

  // Boot
  if (loadStoredAuth()) {
    showAdminView();
  } else {
    showLoginView();
  }
})();
