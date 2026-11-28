let APP_STATE = null;
let SELECTED_MOD_FOLDER = "1.8.9";
let LOG_TIMER = null;
let BADLION_DL_TIMER = null;
let AUTO_LAUNCH_AFTER_DL = false;
let UPDATE_PROMPTED_SIG = "";
let UPDATE_MODAL_LAUNCH_MODE = false;

const $ = (id) => document.getElementById(id);

function showToast(msg, type = "ok") {
  const el = $("toastBanner");
  el.textContent = msg;
  el.className = `toast ${type}`;
  clearTimeout(el._timer);
  el._timer = setTimeout(() => el.classList.add("hidden"), 4500);
}

async function api(url, opts = {}) {
  const res = await fetch(url, opts);
  const raw = await res.text();
  let data = {};
  if (raw) {
    try {
      data = JSON.parse(raw);
    } catch (_) {
      throw new Error(res.ok ? raw : `HTTP ${res.status}: ${raw.slice(0, 140)}`);
    }
  }
  if (!res.ok || data.ok === false) {
    throw new Error(data.error || `HTTP ${res.status}`);
  }
  return data;
}

function escapeHtml(str) {
  return String(str ?? "")
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;");
}

function switchTab(tab) {
  document.querySelectorAll(".nav-item").forEach((b) => b.classList.toggle("active", b.dataset.tab === tab));
  document.querySelectorAll(".tab-panel").forEach((p) => p.classList.toggle("active", p.id === `tab-${tab}`));
  const scrollArea = document.querySelector(".content-scroll");
  if (scrollArea) scrollArea.scrollTop = 0;
  const titles = {
    play: ["Khởi Chạy & Phiên Bản", "Launcher hợp nhất cho NovaClient 1.8.9 Forge, 1.21.11, 26.1 & 26.2 Fabric"],
    mods: ["Quản Lý Mod & Đồng Bộ NovaClient", "Cách ly thư mục mods/<phiên_bản> và kiểm tra xung đột OptiFine / Arsenic"],
    profiles: ["Profile & Badlion Importer", "Chuyển Preset FPS nhanh hoặc nạp profile .zip của Badlion Client"],
    cosmetics: ["Tủ Đồ & Trang Bị 3D (Lunar & Nova Wardrobe)", "Xem trực tiếp 12 Chủ Đề 3D Đa Khớp, Áo Choàng Sóng Lụa (Wavey Capes) và từng món Mũ, Cánh, Thú Cưng, Vũ Khí, Pháp Trận"],
    uiscale: ["Chỉnh Giao Diện (Ô Vật Phẩm, Túi Đồ & Cửa Hàng)", "Giữ nguyên HUD chính gọn gàng, phóng to riêng Hotbar (+25%), Túi Đồ và Cửa Hàng BedWars"],
    packs: ["Resource Packs & Bundle", "Cài đặt Resource_Packs_Bundle chuẩn Custom Sky & Anti-OOM Pack Reload"],
    screenshots: ["Thư Viện Ảnh Chụp F2 (Screenshots)", "Xem, sao chép ảnh thẳng vào Clipboard Windows để gửi Discord/Zalo hoặc dọn dẹp ảnh cũ"],
    badlion: ["BadlionClientModAPI & Server Compatibility", "Quản lý gói badlion:mods phía client và tạo config.json cho chủ server"],
    settings: ["Java & Cấu Hình JVM", "Quản lý bộ nhớ RAM theo Cluster, dGPU RTX, bộ cờ GC và đa phiên bản Java 8 / 21 / 25"],
  };
  $("pageTitle").textContent = titles[tab][0];
  $("pageSubtitle").textContent = titles[tab][1];

  if (tab === "mods") loadModsTab();
  if (tab === "packs") loadPacksTab();
  if (tab === "screenshots") loadScreenshotsTab();
}

async function refreshState(overrideGameDir = null, { justExitedGame = false } = {}) {
  const q = overrideGameDir ? `?game_dir=${encodeURIComponent(overrideGameDir)}` : "";
  const state = await api(`/api/state${q}`);
  APP_STATE = state;
  renderAll({ justExitedGame });
}

function renderAll(opts = {}) {
  const s = APP_STATE;
  const st = s.settings;

  // Game Dir selector
  const dirSel = $("gameDirSelect");
  dirSel.innerHTML = "";
  s.known_dirs.forEach((d) => {
    const opt = document.createElement("option");
    opt.value = d.path;
    opt.textContent = `${d.label}${d.has_versions ? "" : " (Chưa có versions)"}`;
    if (d.path.toLowerCase() === s.game_dir.toLowerCase()) opt.selected = true;
    dirSel.appendChild(opt);
  });
  $("gameDirPath").textContent = s.game_dir;

  // Dock & Settings sync
  const activeCluster = s.active_cluster || null;
  const effRamSetting = activeCluster && st.auto_cluster_jvm !== false ? activeCluster.ram_mb : st.ram_mb;
  const effJvmSetting = activeCluster && st.auto_cluster_jvm !== false ? activeCluster.jvm_preset : st.jvm_preset;
  $("dockUsername").value = st.username;
  $("setUsername").value = st.username;
  $("setRamRange").value = effRamSetting;
  $("setRamValue").textContent = `${effRamSetting} MB`;
  $("setJvmPreset").value = effJvmSetting;
  $("setCustomJvm").value = st.custom_jvm_args || "";
  $("setWidth").value = st.width;
  $("setHeight").value = st.height;
  if ($("setPreferDgpu")) $("setPreferDgpu").checked = st.prefer_dgpu !== false;
  if ($("setAutoClusterJvm")) $("setAutoClusterJvm").checked = st.auto_cluster_jvm !== false;
  if ($("setConfirmUpdates")) $("setConfirmUpdates").checked = st.confirm_updates_before_apply !== false;
  $("setAutoSync").checked = !!st.auto_sync_nova;
  $("setAutoPostOptimize").checked = st.auto_post_optimize !== false;
  $("setAllowDownload").checked = !!st.allow_download;

  // Quick Join Server bar
  const qjs = st.quick_join_server || "";
  if ($("quickJoinInput")) $("quickJoinInput").value = qjs;
  document.querySelectorAll("[data-quick-server]").forEach((chip) => {
    chip.classList.toggle("active", (chip.dataset.quickServer || "") === qjs);
  });

  // Screenshots nav badge
  if ($("navScreenshotsBadge")) {
    const cnt = Number(s.screenshots_count || 0);
    $("navScreenshotsBadge").textContent = cnt > 0 ? `(${cnt})` : "";
  }

  // Java override select
  const javaSel = $("setJavaOverride");
  javaSel.innerHTML = `<option value="">Tự động chọn Java phù hợp (Khuyên dùng)</option>`;
  s.runtimes.forEach((r) => {
    const opt = document.createElement("option");
    opt.value = r.path;
    opt.textContent = r.label;
    if (st.java_override === r.path) opt.selected = true;
    javaSel.appendChild(opt);
  });

  renderVersions();
  renderAccounts();
  renderCompat();
  renderSyncCards();
  renderProfiles();
  renderCosmeticsTab();
  renderUiScaleTab();
  renderBadlionSection();
  renderRuntimes();
  renderPostSessionSummary(s.post_session);
  renderPendingUpdates(s.pending_updates, opts);
  renderSession(s.session);
}

const ACCOUNT_AVATAR_PALETTE = [
  "#0284c7", "#0d9488", "#2563eb", "#7c3aed",
  "#d97706", "#db2777", "#16a34a", "#dc2626",
];

function accountAvatarBg(username) {
  const clean = String(username || "NovaPlayer");
  let hash = 0;
  for (let i = 0; i < clean.length; i += 1) {
    hash = ((hash << 5) - hash + clean.charCodeAt(i)) | 0;
  }
  return ACCOUNT_AVATAR_PALETTE[Math.abs(hash) % ACCOUNT_AVATAR_PALETTE.length];
}

function applyAccountAvatar(el, username) {
  if (!el) return;
  const clean = String(username || "N").trim() || "N";
  el.textContent = clean.slice(0, 1).toUpperCase();
  el.style.background = accountAvatarBg(clean);
}

function setAccountPopoverOpen(open) {
  const pop = $("accountPopover");
  const btn = $("dockAccountToggleBtn");
  if (!pop || !btn) return;
  pop.classList.toggle("hidden", !open);
  btn.setAttribute("aria-expanded", open ? "true" : "false");
}

function syncAccountResponse(res) {
  if (!APP_STATE) return;
  if (res.settings) APP_STATE.settings = res.settings;
  if (res.accounts) APP_STATE.accounts = res.accounts;
  if (res.username) {
    $("dockUsername").value = res.username;
    $("setUsername").value = res.username;
  }
  renderAccounts();
}

async function selectAccount(username) {
  try {
    const res = await api("/api/accounts/select", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ username }),
    });
    syncAccountResponse(res);
    setAccountPopoverOpen(false);
    showToast(`Đã chọn tài khoản: ${res.username}`);
  } catch (e) {
    showToast(e.message, "err");
  }
}

async function addAccount(rawName, inputEl = null) {
  const clean = String(rawName || "").trim();
  if (!clean) {
    showToast("Hãy nhập tên nhân vật muốn thêm.", "err");
    return;
  }
  try {
    const res = await api("/api/accounts/add", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ username: clean, select: true }),
    });
    syncAccountResponse(res);
    if (inputEl) inputEl.value = "";
    showToast(`Đã thêm & chọn tài khoản: ${res.username}`);
  } catch (e) {
    showToast(e.message, "err");
  }
}

async function removeAccount(username) {
  try {
    const res = await api("/api/accounts/remove", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ username }),
    });
    syncAccountResponse(res);
    showToast(`Đã xóa "${username}" khỏi danh sách (có thể Quét Legacy để khôi phục).`);
  } catch (e) {
    showToast(e.message, "err");
  }
}

async function rescanLegacyAccounts() {
  try {
    const res = await api("/api/accounts/rescan", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({}),
    });
    syncAccountResponse(res);
    showToast(`Đã quét Legacy & đồng bộ ${res.accounts.length} tài khoản/tên đã dùng!`);
  } catch (e) {
    showToast(e.message, "err");
  }
}

function renderAccounts() {
  const accounts = APP_STATE?.accounts || [];
  const curName = $("dockUsername")?.value || APP_STATE?.settings?.username || "NovaPlayer";
  applyAccountAvatar($("dockAccountAvatar"), curName);
  const badge = $("dockAccountCount");
  if (badge) badge.textContent = String(accounts.length);

  applyAccountAvatar($("heroAccountAvatar"), curName);
  if ($("heroActiveUser")) $("heroActiveUser").textContent = curName;
  const activePacks = APP_STATE?.active_packs || [];
  if ($("heroActivePackText")) {
    $("heroActivePackText").textContent = activePacks.length
      ? `Giữ Resource Pack phiên cũ: ${activePacks.join(", ")}`
      : "Resource Pack: Mặc định (chưa chọn pack riêng)";
  }
  const heroPills = $("heroAccountPills");
  if (heroPills) {
    heroPills.innerHTML = accounts.slice(0, 10).map((a) => `
      <button type="button" class="hero-acc-chip ${a.active ? "active" : ""}" data-hero-account="${escapeHtml(a.username)}">
        <span>${escapeHtml(a.username)}</span>
      </button>
    `).join("");
    heroPills.querySelectorAll("[data-hero-account]").forEach((btn) => {
      btn.addEventListener("click", () => selectAccount(btn.dataset.heroAccount));
    });
  }

  const popList = $("accountPopoverList");
  if (popList) {
    if (!accounts.length) {
      popList.innerHTML = `<div class="list-row-sub" style="padding: 10px;">Chưa có tài khoản nào được lưu.</div>`;
    } else {
      popList.innerHTML = accounts.map((a) => {
        const isLegacy = (a.sources || []).includes("legacy");
        return `
          <div class="account-popover-item ${a.active ? "active" : ""}" data-account="${escapeHtml(a.username)}" role="option" aria-selected="${a.active ? "true" : "false"}">
            <span class="account-avatar-sm" style="background:${accountAvatarBg(a.username)}">${escapeHtml(a.username.slice(0, 1).toUpperCase())}</span>
            <div class="account-popover-main">
              <div class="account-popover-name-row">
                <span class="account-popover-name">${escapeHtml(a.username)}</span>
                <span class="account-source-tag ${a.active ? "active-tag" : (isLegacy ? "legacy" : "")}">${escapeHtml(a.active ? "Đang dùng" : (isLegacy ? "Legacy" : "Đã dùng"))}</span>
              </div>
              <div class="account-popover-sub">${escapeHtml(a.source_label)} • <span class="mono">${escapeHtml(String(a.uuid || "").slice(0, 8))}</span></div>
            </div>
            <button type="button" class="account-remove-btn" data-remove-account="${escapeHtml(a.username)}" title="Xóa khỏi danh sách">&times;</button>
          </div>
        `;
      }).join("");

      popList.querySelectorAll(".account-popover-item").forEach((row) => {
        row.addEventListener("click", (e) => {
          if (e.target.closest("[data-remove-account]")) return;
          selectAccount(row.dataset.account);
        });
      });
      popList.querySelectorAll("[data-remove-account]").forEach((btn) => {
        btn.addEventListener("click", (e) => {
          e.stopPropagation();
          removeAccount(btn.dataset.removeAccount);
        });
      });
    }
  }

  const manageEl = $("accountsManageList");
  if (manageEl) {
    if (!accounts.length) {
      manageEl.innerHTML = `<div class="list-row-sub">Chưa có tài khoản nào. Hãy thêm tên mới hoặc bấm Quét Lại Legacy.</div>`;
    } else {
      manageEl.innerHTML = accounts.map((a) => {
        const isLegacy = (a.sources || []).includes("legacy");
        return `
          <div class="list-row">
            <span class="account-avatar-sm" style="background:${accountAvatarBg(a.username)}">${escapeHtml(a.username.slice(0, 1).toUpperCase())}</span>
            <div class="list-row-main">
              <div class="list-row-title">
                ${escapeHtml(a.username)}
                <span class="account-source-tag ${a.active ? "active-tag" : (isLegacy ? "legacy" : "")}" style="margin-left:6px;">${escapeHtml(a.source_label)}</span>
              </div>
              <div class="list-row-sub mono">Offline UUID: ${escapeHtml(a.uuid)}</div>
            </div>
            <div class="row-gap">
              ${a.active ? `<span class="pill ok">Đang dùng</span>` : `<button type="button" class="btn-secondary btn-sm" data-select-account="${escapeHtml(a.username)}">Chọn dùng</button>`}
              <button type="button" class="btn-danger btn-sm" data-remove-account="${escapeHtml(a.username)}">Xóa</button>
            </div>
          </div>
        `;
      }).join("");

      manageEl.querySelectorAll("[data-select-account]").forEach((btn) => {
        btn.addEventListener("click", () => selectAccount(btn.dataset.selectAccount));
      });
      manageEl.querySelectorAll("[data-remove-account]").forEach((btn) => {
        btn.addEventListener("click", () => removeAccount(btn.dataset.removeAccount));
      });
    }
  }
}

function computeUpdateSig(pending) {
  if (!pending || !pending.has_updates) return "";
  const modsSig = (pending.mod_updates || []).map((m) => `${m.mc_version}:${m.new_size_kb}`).join(",");
  const lSig = pending.launcher_update ? pending.launcher_update.staged_sha256 || "staged" : "";
  return `${modsSig}|${lSig}`;
}

function renderPendingUpdates(pending, { justExitedGame = false } = {}) {
  const banner = $("updateBanner");
  if (!banner) return;
  if (!pending || !pending.has_updates) {
    banner.classList.add("hidden");
    closeUpdateConfirmModal();
    return;
  }

  const modNames = (pending.mod_updates || []).map((m) => `NovaClient ${m.mc_version}`);
  const items = [];
  if (modNames.length) items.push(modNames.join(", "));
  if (pending.launcher_update) items.push("NovaLauncher.exe");

  const mcRunning = !!pending.mc_running;
  banner.classList.remove("hidden");
  banner.classList.toggle("waiting", mcRunning);

  $("updateBannerTitle").textContent = mcRunning
    ? `Có bản cập nhật mới (${items.join(" + ")}) — Đang chờ tắt game`
    : `Có bản cập nhật mới sẵn sàng (${items.join(" + ")})`;
  $("updateBannerDetail").textContent = mcRunning
    ? "Sẽ giữ nguyên file hiện tại khi game đang chạy; sau khi tắt game launcher sẽ hỏi xác nhận cập nhật."
    : "Bấm Xác Nhận Cập Nhật hoặc xem chi tiết để áp dụng an toàn.";

  const applyBtn = $("updateBannerApplyBtn");
  if (applyBtn) {
    applyBtn.disabled = mcRunning;
    applyBtn.textContent = mcRunning ? "Chờ tắt game" : "Xác Nhận Cập Nhật";
  }

  const sig = computeUpdateSig(pending);
  const confirmEnabled = APP_STATE?.settings?.confirm_updates_before_apply !== false;
  if (!mcRunning && confirmEnabled && (justExitedGame || sig !== UPDATE_PROMPTED_SIG)) {
    UPDATE_PROMPTED_SIG = sig;
    openUpdateConfirmModal({ pending, launchMode: false });
  }
}

function openUpdateConfirmModal({ pending = null, launchMode = false, targetMc = "" } = {}) {
  const data = pending || APP_STATE?.pending_updates;
  if (!data || !data.has_updates) return;
  UPDATE_MODAL_LAUNCH_MODE = !!launchMode;

  const listEl = $("updateModalList");
  const rows = [];
  (data.mod_updates || []).forEach((m) => {
    if (launchMode && targetMc && m.mc_version !== targetMc) return;
    rows.push(`
      <div class="audit-row ok">
        <div class="audit-title">${escapeHtml(m.action_label)} (${escapeHtml(m.jar_name)})</div>
        <div class="audit-desc">${escapeHtml(m.detail)}</div>
      </div>
    `);
  });
  if (!launchMode && data.launcher_update) {
    const lu = data.launcher_update;
    rows.push(`
      <div class="audit-row ok">
        <div class="audit-title">Cập nhật ${escapeHtml(lu.name)} (${lu.new_size_mb} MB)</div>
        <div class="audit-desc">${escapeHtml(lu.notes)} • Build lúc ${escapeHtml(lu.built_at)} (tự khởi động lại Launcher sau khi xác nhận)</div>
      </div>
    `);
  }

  const mcRunning = !!data.mc_running;
  $("updateModalTitle").textContent = launchMode
    ? `Cập Nhật NovaClient ${targetMc} Trước Khi Vào Game?`
    : "Phát Hiện Bản Cập Nhật Mới";
  $("updateModalSubtitle").textContent = launchMode
    ? "Bạn có muốn cập nhật bản NovaClient mới nhất trước khi khởi chạy không?"
    : "Xác nhận áp dụng các bản cập nhật bên dưới (chỉ ghi file khi game đang tắt).";
  $("updateModalRunningWarn").classList.toggle("hidden", !mcRunning);
  listEl.innerHTML = rows.join("");

  $("updateModalSkipBtn").classList.toggle("hidden", !launchMode);
  $("updateModalConfirmBtn").disabled = mcRunning;
  $("updateModalConfirmBtn").textContent = launchMode ? "Cập Nhật & Vào Game" : "Xác Nhận Cập Nhật";
  $("updateConfirmModal").classList.remove("hidden");
}

function closeUpdateConfirmModal() {
  const modal = $("updateConfirmModal");
  if (modal) modal.classList.add("hidden");
  UPDATE_MODAL_LAUNCH_MODE = false;
}

async function applyConfirmedUpdates({ includeLauncher = true } = {}) {
  try {
    const res = await api("/api/updates/apply", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({
        confirmed: true,
        apply_mods: true,
        apply_launcher: includeLauncher,
        game_dir: APP_STATE?.game_dir || "",
      }),
    });
    if (res.deferred) {
      showToast(res.error || "Minecraft đang chạy — chưa thể cập nhật.", "err");
      await refreshState();
      return;
    }
    closeUpdateConfirmModal();
    if (res.launcher_restarting) {
      showToast("Đã xác nhận cập nhật! NovaLauncher đang khởi động lại sang bản mới...");
      return;
    }
    showToast((res.logs && res.logs.length) ? res.logs.join(" | ") : "Đã áp dụng cập nhật an toàn!");
    await refreshState();
    if ($("tab-mods").classList.contains("active")) loadModsTab();
  } catch (e) {
    showToast(e.message, "err");
  }
}

let WAS_GAME_RUNNING = false;

function renderPostSessionSummary(report) {
  const box = $("postSessionSummary");
  if (!box) return;
  if (!report) {
    box.innerHTML = `<div class="audit-row ok"><div class="audit-title">Tối Ưu Tự Động Sau Phiên Chơi: Đang Bật</div><div class="audit-desc">Mỗi khi bạn tắt game, NovaLauncher sẽ tự đọc log/crash gần nhất và tinh chỉnh thông số an toàn.</div></div>`;
    return;
  }
  const findingsHtml = (report.findings || []).slice(0, 3).map((f) => `
    <div class="audit-row ${escapeHtml(f.level)}">
      <div class="audit-title">${escapeHtml(f.title)} (${escapeHtml(report.display_time)})</div>
      <div class="audit-desc">${escapeHtml(f.detail)}</div>
    </div>
  `).join("");
  const acts = report.optimization?.actions || [];
  const actHtml = acts.length
    ? `<div class="audit-row ok"><div class="audit-title">Đã Áp Dụng Tự Động (${acts.length} mục)</div><div class="audit-desc">${escapeHtml(acts.join(" • "))}</div></div>`
    : "";
  box.innerHTML = findingsHtml + actHtml;
}

function renderEditionSwitchers(edition) {
  document.querySelectorAll(".edition-btn").forEach((btn) => {
    btn.classList.toggle("active", btn.dataset.edition === edition);
  });
}

function updateBadlionDownloadUi(b2) {
  if (!b2) return;
  const dl = b2.download || {};
  const wrap = $("badlionDlProgressWrap");
  if (dl.downloading) {
    wrap.classList.remove("hidden");
    $("badlionDlLabel").textContent = `Đang tải Badlion ${dl.tag} (${dl.downloaded_mb} / ${dl.total_mb} MB)...`;
    $("badlionDlPct").textContent = `${dl.percent}%`;
    $("badlionDlBar").style.width = `${dl.percent}%`;
    $("heroDownloadBadlionBtn").disabled = true;
    if (!BADLION_DL_TIMER) {
      BADLION_DL_TIMER = setInterval(pollBadlion2Download, 600);
    }
  } else {
    wrap.classList.add("hidden");
    $("heroDownloadBadlionBtn").disabled = false;
    if (BADLION_DL_TIMER) {
      clearInterval(BADLION_DL_TIMER);
      BADLION_DL_TIMER = null;
    }
    if (dl.error) {
      showToast(`Lỗi tải Badlion 2.0.0: ${dl.error}`, "err");
    }
  }
}

async function pollBadlion2Download() {
  try {
    const tag = APP_STATE?.settings?.badlion_release || "v3.0.0";
    const status = await api(`/api/badlion2/status?tag=${encodeURIComponent(tag)}`);
    APP_STATE.badlion2 = status;
    updateBadlionDownloadUi(status);
    if (!status.download.downloading) {
      await refreshState();
      if (status.selected_installed) {
        showToast(`Đã tải xong Badlion ${status.selected_release}!`);
        if (AUTO_LAUNCH_AFTER_DL) {
          AUTO_LAUNCH_AFTER_DL = false;
          await launchGame(false);
        }
      } else {
        AUTO_LAUNCH_AFTER_DL = false;
      }
    }
  } catch (_) {}
}

function renderVersions() {
  const st = APP_STATE.settings;
  const edition = st.client_edition === "badlion" ? "badlion" : "nova";
  const versions = APP_STATE.versions;
  const selectedId = st.selected_version;
  const b2 = APP_STATE.badlion2;
  const dockSel = $("dockVersionSelect");

  renderEditionSwitchers(edition);
  updateBadlionDownloadUi(b2);

  $("novaVersionsSection").classList.toggle("hidden", edition === "badlion");
  $("badlionVersionsSection").classList.toggle("hidden", edition !== "badlion");

  if (edition === "badlion") {
    if (!b2) return;
    const releases = b2.releases || [];
    const curRel = releases.find((r) => r.tag === b2.selected_release) || releases[0];
    dockSel.innerHTML = "";
    releases.forEach((r) => {
      const opt = document.createElement("option");
      opt.value = r.tag;
      opt.textContent = `${r.label} (MC 1.8.9)`;
      if (r.tag === b2.selected_release) opt.selected = true;
      dockSel.appendChild(opt);
    });

    const j8 = (APP_STATE.runtimes || []).find((r) => r.major === 8);
    $("heroEyebrow").textContent = "BADLION CLIENT 2.0.0 • SIRHUMZA REPACKAGE";
    $("heroVersionTitle").textContent = curRel ? curRel.label : "Badlion 2.0.0 (1.8.9)";
    $("heroVersionMeta").textContent = `Minecraft 1.8.9 • OptiFine 1.8.8 HD U I7 • ${j8 ? j8.label : "Cần Java 8"}`;
    $("auditTargetTag").textContent = `Badlion ${curRel ? curRel.tag : "v3.0.0"}`;
    $("heroPills").innerHTML = [
      `<span class="pill accent">MC 1.8.9 + OptiFine 1.8.8</span>`,
      `<span class="pill ${j8 ? "ok" : "warn"}">Java 8</span>`,
      `<span class="pill ${b2.selected_installed ? "ok" : "warn"}">${b2.selected_installed ? "badlion-all.jar OK" : "Chưa tải (~286 MB)"}</span>`,
      `<span class="pill ${st.ram_mb >= 3072 ? "ok" : "warn"}">Min RAM 3072 MB</span>`,
    ].join("");

    const dlBtn = $("heroDownloadBadlionBtn");
    dlBtn.classList.toggle("hidden", b2.selected_installed);
    dlBtn.textContent = b2.download?.downloading
      ? `Đang tải (${b2.download.percent}%)...`
      : `Tải Badlion ${curRel ? curRel.tag : "v3.0.0"} (~${curRel ? curRel.expected_size_mb : 286} MB)`;

    $("badlionBoostRamBtn").classList.toggle("hidden", Number(st.ram_mb) >= 3072);

    const relGrid = $("badlionReleaseGrid");
    relGrid.innerHTML = releases
      .map((r) => {
        const sel = r.tag === b2.selected_release ? "selected" : "";
        const pill = r.installed
          ? `<span class="pill ok">Đã Sẵn Sàng (${r.installed_size_mb} MB)</span>`
          : `<span class="pill warn">Chưa Tải (~${r.expected_size_mb} MB)</span>`;
        return `
          <div class="ver-card ${sel}" data-b2-tag="${escapeHtml(r.tag)}">
            <div class="ver-card-top">
              <span class="ver-name">${escapeHtml(r.label)}</span>
              ${pill}
            </div>
            <div class="list-row-sub">${escapeHtml(r.notes)}</div>
            <div class="mono-caption">GitHub: SirHumza/Badlion-2.0.0 • ${escapeHtml(r.tag)} • Java 8</div>
          </div>
        `;
      })
      .join("");

    relGrid.querySelectorAll(".ver-card").forEach((card) => {
      card.addEventListener("click", () => selectBadlionRelease(card.dataset.b2Tag));
    });
    return;
  }

  $("heroDownloadBadlionBtn").classList.add("hidden");
  $("heroEyebrow").textContent = "NOVACLIENT MULTI-VERSION LAUNCHER";
  const onlyNova = $("onlyNovaTargets").checked;

  // Dock selector (Nova versions)
  dockSel.innerHTML = "";
  versions.forEach((v) => {
    const opt = document.createElement("option");
    opt.value = v.id;
    opt.textContent = `${v.id} (${v.loader} ${v.mc_version})`;
    if (v.id === selectedId) opt.selected = true;
    dockSel.appendChild(opt);
  });

  const cur = versions.find((v) => v.id === selectedId) || versions[0];
  if (cur) {
    $("heroVersionTitle").textContent = cur.id;
    $("heroVersionMeta").textContent = `${cur.loader} • Minecraft ${cur.mc_version} • ${cur.java_label}`;
    $("auditTargetTag").textContent = cur.mc_version;
    $("heroPills").innerHTML = [
      `<span class="pill accent">${escapeHtml(cur.loader)} ${escapeHtml(cur.mc_version)}</span>`,
      `<span class="pill ${cur.java_path ? "ok" : "warn"}">Java ${cur.java_required}</span>`,
      `<span class="pill ${cur.has_client_jar ? "ok" : "warn"}">${cur.has_client_jar ? "Client JAR OK" : "Thiếu Client JAR"}</span>`,
      `<span class="pill ${st.prefer_dgpu !== false ? "ok" : ""}">${st.prefer_dgpu !== false ? "dGPU High-Perf" : "GPU Mặc Định"}</span>`,
      APP_STATE.active_cluster
        ? `<span class="pill ok">${APP_STATE.active_cluster.ram_mb}M • ${APP_STATE.active_cluster.jvm_preset === "nova_zgc" ? "ZGC" : "G1GC"}</span>`
        : "",
    ].join("");
  } else {
    $("heroVersionTitle").textContent = "Chưa phát hiện phiên bản";
    const altWithVersions = (APP_STATE?.known_dirs || []).find((d) => d.has_versions && d.path.toLowerCase() !== (APP_STATE?.game_dir || "").toLowerCase());
    if (altWithVersions) {
      $("heroVersionMeta").innerHTML = `Thư mục hiện tại chưa có phiên bản. Đã tìm thấy phiên bản trong <strong>${escapeHtml(altWithVersions.label)}</strong>.<br>` +
        `<button id="btnSwitchGameDirHero" class="btn primary btn-sm" style="margin-top: 8px;">⚡ Chuyển sang ${escapeHtml(altWithVersions.label)}</button>`;
      setTimeout(() => {
        const btn = $("btnSwitchGameDirHero");
        if (btn) {
          btn.onclick = async () => {
            await api("/api/settings", {
              method: "POST",
              headers: { "Content-Type": "application/json" },
              body: JSON.stringify({ game_dir: altWithVersions.path }),
            });
            await loadStatus();
            showToast(`Đã chuyển sang ${altWithVersions.label}!`);
          };
        }
      }, 0);
    } else {
      $("heroVersionMeta").textContent = "Hãy chọn thư mục TLauncher hoặc .minecraft bên trái.";
    }
    $("heroPills").innerHTML = "";
  }

  const grid = $("versionGrid");
  const filtered = onlyNova ? versions.filter((v) => v.is_nova_target) : versions;
  if (!filtered.length) {
    grid.innerHTML = `<div class="subtext">Không tìm thấy phiên bản trong thư mục này. Bỏ chọn bộ lọc hoặc đổi thư mục GameDir.</div>`;
    return;
  }

  grid.innerHTML = filtered
    .map((v) => {
      const sel = v.id === selectedId ? "selected" : "";
      const syncInfo = APP_STATE.nova_sync.find((x) => x.mc_version === v.mc_version);
      const badge = syncInfo
        ? syncInfo.up_to_date
          ? `<span class="pill ok">NovaClient Mới Nhất</span>`
          : syncInfo.installed
          ? `<span class="pill warn">Cần Cập Nhật</span>`
          : `<span class="pill warn">Chưa Sync</span>`
        : `<span class="pill">${escapeHtml(v.loader)}</span>`;
      return `
        <div class="ver-card ${sel}" data-ver="${escapeHtml(v.id)}">
          <div class="ver-card-top">
            <span class="ver-name">${escapeHtml(v.id)}</span>
            ${badge}
          </div>
          <div class="list-row-sub">MC ${escapeHtml(v.mc_version)} • ${escapeHtml(v.loader)}</div>
          <div class="mono-caption">${escapeHtml(v.java_label)}</div>
        </div>
      `;
    })
    .join("");

  grid.querySelectorAll(".ver-card").forEach((card) => {
    card.addEventListener("click", () => selectVersion(card.dataset.ver));
  });
}

async function selectClientEdition(edition) {
  await api("/api/settings", {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ client_edition: edition }),
  });
  await refreshState();
}

async function selectBadlionRelease(tag) {
  await api("/api/settings", {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ client_edition: "badlion", badlion_release: tag }),
  });
  await refreshState();
}

async function startBadlionDownload(tag) {
  try {
    const res = await api("/api/badlion2/install", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ tag }),
    });
    APP_STATE.badlion2 = res.badlion2;
    updateBadlionDownloadUi(res.badlion2);
    if (res.already_installed) {
      showToast(`Badlion ${tag} đã sẵn sàng trên máy.`);
    } else {
      showToast(`Đang tải Badlion ${tag} từ GitHub Releases (~${res.expected_mb || 286} MB)...`);
      pollBadlion2Download();
    }
  } catch (e) {
    showToast(e.message, "err");
  }
}

async function selectVersion(verId) {
  try {
    const matched = (APP_STATE?.versions || []).find((v) => v.id === verId);
    if (matched?.mc_version) {
      SELECTED_MOD_FOLDER = matched.mc_version;
    }
    await api("/api/settings", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ selected_version: verId }),
    });
    await refreshState();
  } catch (e) {
    showToast(e.message, "err");
  }
}

function renderCompat() {
  const list = APP_STATE.compatibility || [];
  $("compatList").innerHTML = list
    .map(
      (c) => `
      <div class="audit-row ${escapeHtml(c.level)}">
        <div class="audit-title">${escapeHtml(c.title)}</div>
        <div class="audit-desc">${escapeHtml(c.detail)}</div>
      </div>`
    )
    .join("");
}

function renderSyncCards() {
  $("syncGrid").innerHTML = APP_STATE.nova_sync
    .map((item) => {
      const statusPill = item.up_to_date
        ? `<span class="pill ok">Đã Sync Mới Nhất</span>`
        : item.installed
        ? `<span class="pill warn">Bản Cũ — Cần Sync</span>`
        : `<span class="pill warn">Chưa Cài</span>`;
      return `
        <div class="sync-card">
          <div class="ver-card-top">
            <strong>MC ${escapeHtml(item.mc_version)}</strong>
            ${statusPill}
          </div>
          <div class="mono-caption">${escapeHtml(item.jar_name)} <span style="white-space:nowrap">(${item.dist_size_kb} KB)</span></div>
          <button class="btn-secondary btn-sm sync-one-btn" data-mc="${escapeHtml(item.mc_version)}">Đồng bộ vào mods/${escapeHtml(item.mc_version)}/</button>
        </div>
      `;
    })
    .join("");

  document.querySelectorAll(".sync-one-btn").forEach((b) => {
    b.addEventListener("click", async () => {
      try {
        const res = await api("/api/mods/sync", {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({ mc_version: b.dataset.mc }),
        });
        showToast(res.logs.join(" | "), res.deferred ? "err" : "ok");
        await refreshState();
        loadModsTab();
      } catch (e) {
        showToast(e.message, "err");
      }
    });
  });
}

async function loadModsTab() {
  try {
    const data = await api(`/api/mods?folder=${encodeURIComponent(SELECTED_MOD_FOLDER)}`);
    const sel = $("modFolderSelect");
    sel.innerHTML = "";
    data.folders.forEach((f) => {
      const opt = document.createElement("option");
      opt.value = f;
      opt.textContent = `mods/${f}/`;
      if (f === data.selected_folder) opt.selected = true;
      sel.appendChild(opt);
    });

    const warn = $("looseWarning");
    if (data.loose_root.length) {
      warn.classList.remove("hidden");
      warn.textContent = `Phát hiện ${data.loose_root.length} file nằm lỏng ở thư mục gốc mods/: ${data.loose_root.join(", ")}. Hãy bấm "Phân Loại mods/ Tự Động".`;
    } else {
      warn.classList.add("hidden");
    }

    const tbl = $("modsTable");
    if (!data.mods.length) {
      tbl.innerHTML = `<div class="subtext">Chưa có mod nào trong mods/${escapeHtml(data.selected_folder)}/</div>`;
      return;
    }

    tbl.innerHTML = data.mods
      .map(
        (m) => `
        <div class="list-row">
          <div class="list-row-main">
            <div class="list-row-title">${escapeHtml(m.name)} ${m.is_novaclient ? `<span class="pill accent">NovaClient</span>` : ""}</div>
            <div class="list-row-sub">${m.size_kb} KB • Trạng thái: ${m.enabled ? "Đang Bật" : "Đang Tắt (.disabled)"}</div>
          </div>
          <div class="row-gap">
            <button class="btn-secondary btn-sm mod-toggle-btn" data-file="${escapeHtml(m.name)}">${m.enabled ? "Tắt" : "Bật"}</button>
            <button class="btn-danger btn-sm mod-del-btn" data-file="${escapeHtml(m.name)}">Xóa</button>
          </div>
        </div>`
      )
      .join("");

    tbl.querySelectorAll(".mod-toggle-btn").forEach((b) => {
      b.addEventListener("click", async () => {
        try {
          await api("/api/mods/toggle", {
            method: "POST",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify({ folder: SELECTED_MOD_FOLDER, filename: b.dataset.file }),
          });
          loadModsTab();
          refreshState();
        } catch (e) {
          showToast(e.message, "err");
        }
      });
    });

    tbl.querySelectorAll(".mod-del-btn").forEach((b) => {
      b.addEventListener("click", async () => {
        if (!confirm(`Xóa file ${b.dataset.file}?`)) return;
        try {
          await api("/api/mods/delete", {
            method: "POST",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify({ folder: SELECTED_MOD_FOLDER, filename: b.dataset.file }),
          });
          loadModsTab();
          refreshState();
        } catch (e) {
          showToast(e.message, "err");
        }
      });
    });
  } catch (e) {
    showToast(e.message, "err");
  }
}

function renderProfiles() {
  const p = APP_STATE.profiles;
  $("activeProfileTag").textContent = p.active_profile || `Preset: ${p.active_preset}`;
  document.querySelectorAll(".preset-card").forEach((c) => {
    c.classList.toggle("active", !p.active_profile && c.dataset.preset === p.active_preset);
  });

  const list = $("profilesList");
  if (!p.profiles.length) {
    list.innerHTML = `<div class="subtext">Chưa có profile nào trong config/novaclient/profiles/. Hãy vào game 1 lần hoặc nạp Badlion .zip.</div>`;
    return;
  }

  list.innerHTML = p.profiles
    .map(
      (pr) => `
      <div class="list-row">
        <div class="list-row-main">
          <div class="list-row-title">${escapeHtml(pr.name)} ${pr.active ? `<span class="pill ok">Đang Dùng</span>` : pr.builtin ? `<span class="pill accent">Mẫu</span>` : ""}</div>
          <div class="list-row-sub">${escapeHtml(pr.description || "Cấu hình NovaClient")} (${pr.enabled_count}/${pr.total_count} mod bật)</div>
        </div>
        <button class="btn-primary btn-sm apply-prof-btn" data-file="${escapeHtml(pr.file)}">Áp Dụng</button>
      </div>`
    )
    .join("");

  list.querySelectorAll(".apply-prof-btn").forEach((b) => {
    b.addEventListener("click", async () => {
      try {
        const res = await api("/api/profiles/apply", {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({ file: b.dataset.file }),
        });
        showToast(`Đã kích hoạt profile: ${res.active_profile}`);
        refreshState();
      } catch (e) {
        showToast(e.message, "err");
      }
    });
  });
}

async function loadPacksTab() {
  $("bundledPacksList").innerHTML = `<div class="subtext">Đang quét danh sách Resource Pack...</div>`;
  $("installedPacksList").innerHTML = `<div class="subtext">Đang tải danh sách pack đã cài...</div>`;
  try {
    const data = await api("/api/packs");
    const bundledEl = $("bundledPacksList");
    if (!data.bundled.length) {
      bundledEl.innerHTML = `<div class="subtext">Không tìm thấy pack .zip trong Resource_Packs_Bundle.</div>`;
    } else {
      bundledEl.innerHTML = data.bundled
        .map(
          (pk) => `
          <div class="sync-card">
            <div class="ver-card-top">
              <strong>${escapeHtml(pk.name)}</strong>
              <span class="pill ${pk.installed ? "ok" : "accent"}">${pk.installed ? "Đã Có" : `Format ${pk.pack_format}`}</span>
            </div>
            <div class="list-row-sub">${pk.size_mb} MB • ${pk.has_custom_sky ? "OptiFine Custom Sky 3x2" : "Texture Pack"}</div>
            <button class="btn-secondary btn-sm install-pack-btn" data-rel="${escapeHtml(pk.source_rel)}" data-fmt="${pk.pack_format || 1}">
              ${pk.installed ? "Cài Lại vào resourcepacks/" : "Cài vào resourcepacks/"}
            </button>
          </div>`
        )
        .join("");

      bundledEl.querySelectorAll(".install-pack-btn").forEach((b) => {
        b.addEventListener("click", async () => {
          try {
            const sub = b.dataset.fmt === "1" ? "1.8.9" : "";
            const res = await api("/api/packs/install", {
              method: "POST",
              headers: { "Content-Type": "application/json" },
              body: JSON.stringify({ source_rel: b.dataset.rel, subfolder: sub }),
            });
            showToast(`Đã cài ${res.name} vào resourcepacks/${sub || "(root)"}`);
            loadPacksTab();
          } catch (e) {
            showToast(e.message, "err");
          }
        });
      });
    }

    const instEl = $("installedPacksList");
    if (!data.installed.length) {
      instEl.innerHTML = `<div class="subtext">Chưa có Resource Pack nào trong ${escapeHtml(data.resourcepacks_dir)}</div>`;
    } else {
      instEl.innerHTML = data.installed
        .map(
          (pk) => `
          <div class="list-row">
            <div class="list-row-main">
              <div class="list-row-title">${escapeHtml(pk.name)} ${pk.folder ? `<span class="pill accent">${escapeHtml(pk.folder)}/</span>` : ""}</div>
              <div class="list-row-sub">${pk.size_mb} MB • Format ${pk.pack_format ?? "?"} ${pk.has_custom_sky ? "• Custom Sky" : ""}</div>
            </div>
          </div>`
        )
        .join("");
    }
  } catch (e) {
    showToast(e.message, "err");
  }
}

function renderBadlionSection() {
  const pol = APP_STATE.badlion_policy || {};
  const badge = $("livePolicyBadge");
  if (pol.active) {
    badge.classList.add("active-policy");
    badge.querySelector("span:last-child").textContent = `BadlionAPI: ${(pol.lockedModules || []).length} khóa`;
  } else {
    badge.classList.remove("active-policy");
    badge.querySelector("span:last-child").textContent = "BadlionAPI: Không giới hạn";
  }

  $("livePolicySummary").innerHTML = pol.active
    ? `<strong>Đang có Policy Server:</strong> Khóa ${(pol.lockedModules || []).length} module (${escapeHtml((pol.rawDisallowed || []).join(", ") || "extra_data")}) | CPS Max: L=${pol.leftCpsLimit || "∞"} / R=${pol.rightCpsLimit || "∞"}`
    : "Chưa nhận gói hạn chế <span class='mono'>badlion:mods</span> từ server nào. Mọi module NovaClient đang mở hoàn toàn.";

  const boxGrid = $("badlionModCheckboxes");
  if (!boxGrid.children.length && APP_STATE.badlion_catalog) {
    boxGrid.innerHTML = APP_STATE.badlion_catalog
      .map(
        (m) => `
        <label class="toggle-inline">
          <input type="checkbox" class="blc-mod-cb" value="${escapeHtml(m.blc)}" ${["Perspective", "TNT Time"].includes(m.blc) ? "checked" : ""} />
          <span>${escapeHtml(m.blc)}</span>
        </label>`
      )
      .join("");
    generateBadlionPreview(false);
  }
}

async function generateBadlionPreview(savePreview) {
  const disabledMods = Array.from(document.querySelectorAll(".blc-mod-cb:checked")).map((c) => c.value);
  const payload = {
    clicksPerSecondLimit: Number($("cpsLeftInput").value || 0),
    clicksPerSecondLimitRight: Number($("cpsRightInput").value || 0),
    disabledMods,
    blockInventorySneak: $("flagInvSneak").checked,
    blockBiome: $("flagBlockBiome").checked,
    forceRemoveHitDelay: $("flagForceHitDelay").checked,
    save_preview: savePreview,
  };
  const res = await api("/api/badlion/generate", {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(payload),
  });
  $("badlionJsonPreview").textContent = JSON.stringify(res.config, null, 2);
  if (savePreview) {
    APP_STATE.badlion_policy = res.live_policy;
    renderBadlionSection();
    showToast(`Đã xuất và lưu policy test vào ${res.saved_path}`);
  }
}

function renderRuntimes() {
  const list = $("runtimesList");
  list.innerHTML = APP_STATE.runtimes
    .map(
      (r) => `
      <div class="list-row">
        <div class="list-row-main">
          <div class="list-row-title">${escapeHtml(r.label)} ${r.is_jdk ? `<span class="pill ok">JDK</span>` : `<span class="pill">JRE</span>`}</div>
          <div class="mono-caption">${escapeHtml(r.path)}</div>
        </div>
        <span class="pill accent">Java ${r.major}</span>
      </div>`
    )
    .join("");
}

function renderSession(sess) {
  const running = !!sess.running;
  const edition = APP_STATE?.settings?.client_edition === "badlion" ? "badlion" : "nova";
  $("dockLaunchBtn").disabled = running;
  $("heroLaunchBtn").disabled = running;
  $("dockStopBtn").disabled = !running;
  const idleLabel = edition === "badlion" ? "KHỞI CHẠY BADLION 2.0" : "KHỞI CHẠY MINECRAFT";
  $("dockLaunchBtn").textContent = running ? `ĐANG CHẠY (${sess.active_version})` : idleLabel;
  $("heroLaunchBtn").textContent = running ? `ĐANG CHẠY (${sess.active_version})` : (edition === "badlion" ? "Khởi Chạy Badlion 2.0" : "Khởi Chạy Ngay");

  const clusterRam = APP_STATE.active_cluster ? APP_STATE.active_cluster.ram_mb : APP_STATE.settings.ram_mb;
  const effRam = edition === "badlion" ? Math.max(Number(clusterRam || 2048), 3072) : clusterRam;
  const gcBadge = APP_STATE.active_cluster?.jvm_preset === "nova_zgc" ? "ZGC" : "G1GC";
  const modeNote = edition === "badlion" ? `Badlion ${APP_STATE.settings.badlion_release || "v3.0.0"}` : (APP_STATE.profiles.active_profile || APP_STATE.profiles.active_preset);
  $("dockSummary").textContent = `${effRam} MB (${gcBadge}) • ${modeNote}`;

  if (running) {
    $("sessionMeta").textContent = `PID ${sess.pid} • Đang chạy ${sess.active_version} (${sess.uptime_sec}s)`;
  } else if (sess.last_exit_code !== null && sess.last_exit_code !== undefined) {
    $("sessionMeta").textContent = `Phiên gần nhất kết thúc (exit code ${sess.last_exit_code})`;
  } else {
    $("sessionMeta").textContent = "Chưa có phiên game đang chạy";
  }

  if (sess.logs && sess.logs.length) {
    const box = $("consoleBox");
    const nearBottom = box.scrollHeight - box.scrollTop - box.clientHeight < 60;
    box.textContent = sess.logs.join("\n");
    if (nearBottom) box.scrollTop = box.scrollHeight;
  }

  if (running && !LOG_TIMER) {
    LOG_TIMER = setInterval(pollLogs, 1000);
  } else if (!running && LOG_TIMER) {
    clearInterval(LOG_TIMER);
    LOG_TIMER = null;
  }

  if (WAS_GAME_RUNNING && !running) {
    UPDATE_PROMPTED_SIG = "";
    const delay = sess.post_session_running ? 1400 : 700;
    setTimeout(() => refreshState(null, { justExitedGame: true }).catch(() => {}), delay);
  }
  WAS_GAME_RUNNING = running;
}

let _POLL_TICK = 0;
async function pollLogs() {
  _POLL_TICK += 1;
  // Throttle background WebView2 polling while window is minimized/hidden (Lunar HIDE style)
  if (document.hidden && _POLL_TICK % 4 !== 0) return;
  try {
    const sess = await api("/api/logs");
    renderSession(sess);
  } catch (_) {}
}

async function launchGame(dryRun = false, updateAction = "") {
  const edition = APP_STATE?.settings?.client_edition === "badlion" ? "badlion" : "nova";
  const qjsVal = $("quickJoinInput") ? $("quickJoinInput").value.trim() : (APP_STATE?.settings?.quick_join_server || "");
  const payload = {
    username: $("dockUsername").value.trim() || "NovaPlayer",
    client_edition: edition,
    quick_join_server: qjsVal,
    dry_run: dryRun,
  };
  if (updateAction) {
    payload.update_action = updateAction;
  }
  if (edition === "badlion") {
    payload.badlion_release = $("dockVersionSelect").value || "v3.0.0";
  } else {
    const chosenVer = $("dockVersionSelect") ? $("dockVersionSelect").value : "";
    if (!chosenVer) {
      showToast("Chưa chọn phiên bản Minecraft! Hãy chọn phiên bản hoặc chuyển thư mục Game bên trái.", "err");
      return;
    }
    payload.selected_version = chosenVer;
  }

  try {
    const res = await api("/api/launch", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(payload),
    });
    if (res.needs_update_confirm) {
      openUpdateConfirmModal({
        pending: res.pending_updates,
        launchMode: true,
        targetMc: res.target_mc,
      });
      return;
    }
    if (res.downloading) {
      AUTO_LAUNCH_AFTER_DL = true;
      APP_STATE.badlion2 = res.badlion2;
      updateBadlionDownloadUi(res.badlion2);
      showToast(`Đang tải Badlion ${res.tag || "2.0.0"} (~286 MB), xong sẽ tự khởi chạy!`);
      pollBadlion2Download();
      return;
    }
    if (dryRun) {
      $("consoleBox").textContent =
        `[DRY-RUN OK] ${res.spec.version_id} (${res.spec.loader} ${res.spec.mc_version})\n` +
        `Java: ${res.spec.java.path} (Java ${res.spec.java.major}) | dGPU: ${res.spec.prefer_dgpu ? "ON (RTX/High-Perf)" : "Default"}\n` +
        `MainClass: ${res.spec.main_class} | RAM: ${res.spec.effective_ram_mb || APP_STATE.settings.ram_mb} MB (${res.spec.jvm_preset || "nova_g1gc"})\n` +
        `QuickPlay: ${res.spec.quick_join_server || "(Menu chính)"} | Classpath: ${res.spec.classpath_count} jars | Missing: ${res.spec.missing_libs.length}\n` +
        `UUID: ${res.spec.uuid} | AssetIndex: ${res.spec.asset_index}`;
      showToast(`Dry-run thành công: ${res.spec.effective_ram_mb}MB, ${res.spec.classpath_count} jars!`);
    } else {
      showToast(`Đã khởi chạy ${res.version_id} (PID ${res.pid})`);
      pollLogs();
    }
    api("/api/accounts").then(syncAccountResponse).catch(() => {});
  } catch (e) {
    showToast(e.message, "err");
  }
}

function bindEvents() {
  document.querySelectorAll(".nav-item").forEach((b) => {
    b.addEventListener("click", () => switchTab(b.dataset.tab));
  });

  document.querySelectorAll(".edition-btn").forEach((btn) => {
    btn.addEventListener("click", () => selectClientEdition(btn.dataset.edition));
  });

  $("heroDownloadBadlionBtn").addEventListener("click", () => {
    AUTO_LAUNCH_AFTER_DL = false;
    startBadlionDownload(APP_STATE?.settings?.badlion_release || "v3.0.0");
  });

  $("badlionBoostRamBtn").addEventListener("click", async () => {
    try {
      await api("/api/settings", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ ram_mb: 3584 }),
      });
      showToast("Đã đặt RAM thành 3584 MB (khuyên dùng cho Badlion 2.0.0)!");
      refreshState();
    } catch (e) {
      showToast(e.message, "err");
    }
  });

  $("gameDirSelect").addEventListener("change", async (e) => {
    try {
      await api("/api/settings", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ game_dir: e.target.value }),
      });
      await refreshState(e.target.value);
      showToast("Đã chuyển thư mục GameDir!");
    } catch (err) {
      showToast(err.message, "err");
    }
  });

  $("dockVersionSelect").addEventListener("change", (e) => {
    if (APP_STATE?.settings?.client_edition === "badlion") {
      selectBadlionRelease(e.target.value);
    } else {
      selectVersion(e.target.value);
    }
  });
  $("onlyNovaTargets").addEventListener("change", renderVersions);
  $("refreshStateBtn").addEventListener("click", () => refreshState());
  $("heroLaunchBtn").addEventListener("click", () => launchGame(false));
  $("dockLaunchBtn").addEventListener("click", () => launchGame(false));
  $("heroDryRunBtn").addEventListener("click", () => launchGame(true));

  $("dockStopBtn").addEventListener("click", async () => {
    try {
      await api("/api/stop", { method: "POST" });
      showToast("Đã gửi lệnh dừng Minecraft.");
      setTimeout(pollLogs, 600);
    } catch (e) {
      showToast(e.message, "err");
    }
  });

  const syncAll = async () => {
    try {
      const res = await api("/api/mods/sync", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ mc_version: "all" }),
      });
      showToast(res.deferred ? res.logs.join(" | ") : `Đã đồng bộ ${res.logs.length} bản NovaClient!`, res.deferred ? "err" : "ok");
      await refreshState();
      if ($("tab-mods").classList.contains("active")) loadModsTab();
    } catch (e) {
      showToast(e.message, "err");
    }
  };
  $("syncAllQuickBtn").addEventListener("click", syncAll);
  $("syncAllModsBtn").addEventListener("click", syncAll);

  $("updateBannerInspectBtn")?.addEventListener("click", () => openUpdateConfirmModal({ launchMode: false }));
  $("updateBannerApplyBtn")?.addEventListener("click", () => openUpdateConfirmModal({ launchMode: false }));
  $("updateModalLaterBtn")?.addEventListener("click", () => closeUpdateConfirmModal());
  $("updateModalSkipBtn")?.addEventListener("click", () => {
    closeUpdateConfirmModal();
    launchGame(false, "skip");
  });
  $("updateModalConfirmBtn")?.addEventListener("click", async () => {
    const launchMode = UPDATE_MODAL_LAUNCH_MODE;
    closeUpdateConfirmModal();
    if (launchMode) {
      await launchGame(false, "apply");
    } else {
      await applyConfirmedUpdates({ includeLauncher: true });
    }
  });

  $("modFolderSelect").addEventListener("change", (e) => {
    SELECTED_MOD_FOLDER = e.target.value;
    loadModsTab();
  });

  $("organizeModsBtn").addEventListener("click", async () => {
    try {
      const res = await api("/api/mods/organize", { method: "POST" });
      showToast(res.logs.length ? `Đã phân loại ${res.logs.length} file!` : "Tất cả mod đã nằm đúng thư mục.");
      loadModsTab();
      refreshState();
    } catch (e) {
      showToast(e.message, "err");
    }
  });

  $("uploadModBtn").addEventListener("click", () => $("modUploadInput").click());
  $("modUploadInput").addEventListener("change", async (e) => {
    const file = e.target.files[0];
    if (!file) return;
    const fd = new FormData();
    fd.append("file", file);
    fd.append("folder", SELECTED_MOD_FOLDER);
    fd.append("mode", "auto");
    try {
      const res = await api("/api/mods/upload", { method: "POST", body: fd });
      showToast(res.message);
      loadModsTab();
    } catch (err) {
      showToast(err.message, "err");
    }
    e.target.value = "";
  });

  document.querySelectorAll(".preset-card").forEach((c) => {
    c.addEventListener("click", async () => {
      try {
        await api("/api/profiles/apply", {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({ preset: c.dataset.preset }),
        });
        showToast(`Đã bật preset ${c.dataset.preset}`);
        refreshState();
      } catch (e) {
        showToast(e.message, "err");
      }
    });
  });

  if ($("heroApplyV2Btn")) {
    $("heroApplyV2Btn").addEventListener("click", async () => {
      try {
        await api("/api/profiles/apply", {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({ preset: "NOVA_V2" }),
        });
        showToast("Đã kích hoạt Preset Nova v2 Đột Phá (1000+ FPS)!");
        refreshState();
      } catch (e) {
        showToast(e.message, "err");
      }
    });
  }

  $("hardwareProfileBtn").addEventListener("click", async () => {
    try {
      const res = await api("/api/profiles/hardware", { method: "POST" });
      const msg = res.mc_running
        ? `Đã tạo "${res.active_profile}" (${res.specs.gpu_name}, RAM ${res.recommended_ram_mb} MB). Mở Menu NovaClient (Right Ctrl -> Cấu Hình) để Áp Dụng ngay hoặc tắt game rồi bấm lại để ghi optionsof.txt.`
        : `Đã tạo & áp dụng "${res.active_profile}" + OptiFine + RAM ${res.recommended_ram_mb} MB!`;
      showToast(msg);
      refreshState();
    } catch (err) {
      showToast(err.message, "err");
    }
  });

  $("importProfileBtn").addEventListener("click", () => $("profileImportInput").click());
  $("profileImportInput").addEventListener("change", async (e) => {
    const file = e.target.files[0];
    if (!file) return;
    const fd = new FormData();
    fd.append("file", file);
    try {
      const res = await api("/api/profiles/import", { method: "POST", body: fd });
      showToast(`Đã nhập profile: ${res.name}`);
      refreshState();
    } catch (err) {
      showToast(err.message, "err");
    }
    e.target.value = "";
  });

  $("setRamRange").addEventListener("input", (e) => {
    $("setRamValue").textContent = `${e.target.value} MB`;
  });

  $("saveSettingsBtn").addEventListener("click", async () => {
    try {
      const payload = {
        username: $("setUsername").value.trim() || "NovaPlayer",
        ram_mb: Number($("setRamRange").value),
        jvm_preset: $("setJvmPreset").value,
        java_override: $("setJavaOverride").value,
        width: Number($("setWidth").value || 1280),
        height: Number($("setHeight").value || 720),
        custom_jvm_args: $("setCustomJvm").value,
        prefer_dgpu: $("setPreferDgpu") ? $("setPreferDgpu").checked : true,
        auto_cluster_jvm: $("setAutoClusterJvm") ? $("setAutoClusterJvm").checked : true,
        confirm_updates_before_apply: $("setConfirmUpdates") ? $("setConfirmUpdates").checked : true,
        auto_sync_nova: $("setAutoSync").checked,
        auto_post_optimize: $("setAutoPostOptimize").checked,
        allow_download: $("setAllowDownload").checked,
      };
      await api("/api/settings", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify(payload),
      });
      showToast("Đã lưu cấu hình Launcher & Cluster!");
      refreshState();
    } catch (e) {
      showToast(e.message, "err");
    }
  });

  $("genPolicyOnlyBtn").addEventListener("click", () => generateBadlionPreview(false));
  $("genAndSaveTestBtn").addEventListener("click", () => generateBadlionPreview(true));
  $("clearPolicyBtn").addEventListener("click", async () => {
    try {
      const res = await api("/api/badlion/clear", { method: "POST" });
      APP_STATE.badlion_policy = res.live_policy;
      renderBadlionSection();
      showToast("Đã xóa trạng thái server policy.");
    } catch (e) {
      showToast(e.message, "err");
    }
  });
  $("copyPolicyJsonBtn").addEventListener("click", async () => {
    try {
      await navigator.clipboard.writeText($("badlionJsonPreview").textContent);
      showToast("Đã copy config.json vào clipboard!");
    } catch (e) {
      showToast(e.message || "Không thể sao chép vào clipboard.", "err");
    }
  });

  const openFolder = (kind) => api("/api/open-folder", {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ kind }),
  }).catch((e) => showToast(e.message, "err"));
  $("openGameDirBtn").addEventListener("click", () => openFolder("game"));
  $("openModsDirBtn").addEventListener("click", () => openFolder("mods"));
  $("openPacksDirBtn").addEventListener("click", () => openFolder("resourcepacks"));
  $("openProfilesDirBtn").addEventListener("click", () => openFolder("profiles"));
  $("openEditionsDirBtn").addEventListener("click", () => openFolder("editions"));
  $("openScreenshotsDirBtn")?.addEventListener("click", () => openFolder("screenshots"));
  $("refreshScreenshotsBtn")?.addEventListener("click", () => loadScreenshotsTab());

  const saveQuickServer = async (val) => {
    try {
      const res = await api("/api/settings", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ quick_join_server: String(val || "").trim() }),
      });
      APP_STATE.settings = res.settings;
      if ($("quickJoinInput")) $("quickJoinInput").value = res.settings.quick_join_server || "";
      document.querySelectorAll("[data-quick-server]").forEach((chip) => {
        chip.classList.toggle("active", (chip.dataset.quickServer || "") === (res.settings.quick_join_server || ""));
      });
      showToast(
        res.settings.quick_join_server
          ? `Quick Play: Sẽ vào thẳng server ${res.settings.quick_join_server}`
          : "Quick Play: Đã đặt về mở Menu chính Minecraft"
      );
    } catch (e) {
      showToast(e.message, "err");
    }
  };
  document.querySelectorAll("[data-quick-server]").forEach((chip) => {
    chip.addEventListener("click", () => saveQuickServer(chip.dataset.quickServer));
  });
  $("saveQuickJoinBtn")?.addEventListener("click", () => saveQuickServer($("quickJoinInput")?.value || ""));
  $("quickJoinInput")?.addEventListener("keydown", (e) => {
    if (e.key === "Enter") {
      e.preventDefault();
      saveQuickServer($("quickJoinInput").value);
    }
  });

  $("copyRedactedLogBtn")?.addEventListener("click", async () => {
    try {
      const res = await api("/api/logs/export-redacted", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({}),
      });
      await navigator.clipboard.writeText(res.redacted_log || "");
      showToast(`Đã copy ${res.line_count} dòng log đã ẩn thông tin nhạy cảm (User/Token/UUID/IP)!`);
    } catch (e) {
      showToast(e.message || "Không thể copy log đã ẩn danh.", "err");
    }
  });
  $("runPostOptimizeBtn").addEventListener("click", async () => {
    try {
      const res = await api("/api/post-session/run", { method: "POST" });
      APP_STATE.post_session = res.report;
      renderPostSessionSummary(res.report);
      const actCount = res.report?.optimization?.actions?.length || 0;
      showToast(actCount ? `Đã đọc log & áp dụng ${actCount} tối ưu!` : "Đã đọc log phiên gần nhất — cấu hình đang tối ưu sẵn.");
      refreshState();
    } catch (e) {
      showToast(e.message, "err");
    }
  });
  $("clearConsoleHintBtn").addEventListener("click", () => {
    const box = $("consoleBox");
    box.scrollTop = box.scrollHeight;
  });

  // Account Combobox & Management (Legacy + Nova history)
  $("dockAccountToggleBtn").addEventListener("click", (e) => {
    e.stopPropagation();
    const isHidden = $("accountPopover").classList.contains("hidden");
    setAccountPopoverOpen(isHidden);
  });

  $("dockUsername").addEventListener("input", (e) => {
    $("setUsername").value = e.target.value;
    applyAccountAvatar($("dockAccountAvatar"), e.target.value);
  });

  $("dockUsername").addEventListener("keydown", (e) => {
    if (e.key === "Enter") {
      e.preventDefault();
      selectAccount($("dockUsername").value);
    }
  });

  $("popoverAddAccountBtn").addEventListener("click", () => addAccount($("popoverNewUsername").value, $("popoverNewUsername")));
  $("popoverNewUsername").addEventListener("keydown", (e) => {
    if (e.key === "Enter") {
      e.preventDefault();
      addAccount($("popoverNewUsername").value, $("popoverNewUsername"));
    }
  });

  $("addAccountBtn").addEventListener("click", () => addAccount($("newAccountInput").value, $("newAccountInput")));
  $("newAccountInput").addEventListener("keydown", (e) => {
    if (e.key === "Enter") {
      e.preventDefault();
      addAccount($("newAccountInput").value, $("newAccountInput"));
    }
  });
  $("heroQuickAddBtn")?.addEventListener("click", () => addAccount($("heroQuickAddInput").value, $("heroQuickAddInput")));
  $("heroQuickAddInput")?.addEventListener("keydown", (e) => {
    if (e.key === "Enter") {
      e.preventDefault();
      addAccount($("heroQuickAddInput").value, $("heroQuickAddInput"));
    }
  });

  $("popoverRescanLegacyBtn").addEventListener("click", rescanLegacyAccounts);
  $("rescanLegacyAccountsBtn").addEventListener("click", rescanLegacyAccounts);
  $("popoverManageAccountsBtn").addEventListener("click", () => {
    setAccountPopoverOpen(false);
    switchTab("settings");
  });

  $("uiMenuScaleRange")?.addEventListener("input", updateUiScaleBadges);
  $("uiHotbarScaleRange")?.addEventListener("input", updateUiScaleBadges);
  $("uiInventoryScaleRange")?.addEventListener("input", updateUiScaleBadges);
  $("uiShopScaleRange")?.addEventListener("input", updateUiScaleBadges);
  $("uiChatScaleRange")?.addEventListener("input", updateUiScaleBadges);
  document.querySelectorAll(".ui-scale-preset-btn").forEach((btn) => {
    btn.addEventListener("click", async () => {
      if ($("uiScaleEnabled")) $("uiScaleEnabled").checked = true;
      if ($("uiMenuScaleRange")) $("uiMenuScaleRange").value = btn.dataset.menu || "1.25";
      if ($("uiHotbarScaleRange")) $("uiHotbarScaleRange").value = btn.dataset.hotbar || "1.50";
      if ($("uiInventoryScaleRange")) $("uiInventoryScaleRange").value = btn.dataset.inventory || "1.50";
      if ($("uiShopScaleRange")) $("uiShopScaleRange").value = btn.dataset.shop || "1.50";
      if ($("uiChatScaleRange")) $("uiChatScaleRange").value = btn.dataset.chat || "1.25";
      updateUiScaleBadges();
      await saveUiScaleConfig();
    });
  });
  $("saveUiScaleBtn")?.addEventListener("click", () => saveUiScaleConfig());

  document.addEventListener("click", (e) => {
    const wrap = $("dockAccountWrap");
    if (wrap && !wrap.contains(e.target)) {
      setAccountPopoverOpen(false);
    }
  });

  document.addEventListener("keydown", (e) => {
    if (e.key === "Escape") setAccountPopoverOpen(false);
  });
}

const COSMETIC_THEMES_CATALOG = [
  {
    id: "long_vuong_eastern",
    title: "Long Vương (Rồng Phương Đông)",
    subtitle: "Mũ Lưỡng Long • Thanh Long Chi Dực • Tiểu Thanh Long • Thần Binh • Pháp Trận • Long Bào Hải Triều",
    img: "/static/cosmetics/theme_long_vuong.png",
    badge: "FLAGSHIP 6 MÓN",
    items: {
      cosmetic_headgear: { enabled: true, style: "Mũ Lưỡng Long", color: -15095858 },
      cosmetic_wings: { enabled: true, style: "Thanh Long Chi Dực", color: -1 },
      cosmetic_pet: { enabled: true, style: "Tiểu Thanh Long", color: -15095858 },
      cosmetic_bodywear: { enabled: true, style: "Thần Binh Long Vương", color: -15095858 },
      cosmetic_aura: { enabled: true, style: "Long Vương Pháp Trận", color: -8980481 },
      cosmetic_cape: { enabled: true, style: "Long Bào Hải Triều", primary: -16035988, secondary: -740326 }
    }
  },
  {
    id: "tinh_van_ngan_ha",
    title: "Tinh Vân Ngân Hà (Lunar Multiverse)",
    subtitle: "Cánh Tinh Vân 6 Khớp • Vương Miện Tinh Vân • Đuôi Ngân Hà • Cáo Ngân Hà • Tinh Vân Xoắn Ốc • Wavey Cape",
    img: "/static/cosmetics/theme_tinh_van.png",
    badge: "LUNAR NEBULA",
    items: {
      cosmetic_headgear: { enabled: true, style: "Vương Miện Tinh Vân", color: -5745161 },
      cosmetic_wings: { enabled: true, style: "Tinh Vân Ngân Hà", color: -1 },
      cosmetic_pet: { enabled: true, style: "Cáo Ngân Hà", color: -13058568 },
      cosmetic_bodywear: { enabled: true, style: "Đuôi Tinh Vân", color: -7643914 },
      cosmetic_aura: { enabled: true, style: "Tinh Vân Xoắn Ốc", color: -4160260 },
      cosmetic_cape: { enabled: true, style: "Tinh Vân Vũ Trụ", primary: -12908700, secondary: -15817239 },
      cosmetic_halo: { enabled: true, style: "Vòng Sao", color: -13058568 }
    }
  },
  {
    id: "anh_dao_sakura",
    title: "Anh Đào Huyền Vũ (Japanese Sakura)",
    subtitle: "Cánh Cành Anh Đào 3D • Vương Miện Hoa Sakura • Song Kiếm Katana • Tinh Linh Mochi • Wavey Cape",
    img: "/static/cosmetics/theme_sakura_emperor.png",
    badge: "LUNAR SAKURA",
    items: {
      cosmetic_headgear: { enabled: true, style: "Mặt Nạ Anh Đào", color: -757066 },
      cosmetic_wings: { enabled: true, style: "Anh Đào Sakura", color: -1 },
      cosmetic_pet: { enabled: true, style: "Tinh Linh Sakura", color: -415532 },
      cosmetic_bodywear: { enabled: true, style: "Song Kiếm Anh Đào", color: -757066 },
      cosmetic_aura: { enabled: true, style: "Hoa Anh Đào", color: -757066 },
      cosmetic_cape: { enabled: true, style: "Anh Đào Huyền Vũ", primary: -8185789, secondary: -274456 }
    }
  },
  {
    id: "han_bang_de_vuong",
    title: "Hàn Băng Đế Vương (Ice King)",
    subtitle: "Cánh Lưỡi Băng Tinh 6 Khớp • Vương Miện Băng Vương • Đại Kiếm Băng Giá • Băng Long Con • Băng Cực Quang",
    img: "/static/cosmetics/theme_bang_vuong.png",
    badge: "LUNAR FROST",
    items: {
      cosmetic_headgear: { enabled: true, style: "Vương Miện Băng Vương", color: -13058568 },
      cosmetic_wings: { enabled: true, style: "Hàn Băng Đế Vương", color: -1 },
      cosmetic_pet: { enabled: true, style: "Băng Long Con", color: -8530948 },
      cosmetic_bodywear: { enabled: true, style: "Đại Kiếm Băng Giá", color: -13058568 },
      cosmetic_aura: { enabled: true, style: "Băng Cực Quang", color: -13058568 },
      cosmetic_cape: { enabled: true, style: "Hàn Băng Cực Quang", primary: -15971730, secondary: -8530948 }
    }
  },
  {
    id: "huyet_nguyet_ac_ma",
    title: "Huyết Nguyệt Tử Thần (Blood Moon)",
    subtitle: "Cánh Huyết Nguyệt Hắc Cốt • Sừng Huyết Nguyệt • Song Đao Huyết Nguyệt • Dơi Huyết • Pháp Trận Huyết",
    img: "/static/cosmetics/theme_huyet_nguyet.png",
    badge: "LUNAR BLOODMOON",
    items: {
      cosmetic_headgear: { enabled: true, style: "Sừng Huyết Nguyệt", color: -1096636 },
      cosmetic_wings: { enabled: true, style: "Huyết Nguyệt Ác Ma", color: -1 },
      cosmetic_pet: { enabled: true, style: "Dơi Huyết Nguyệt", color: -1096636 },
      cosmetic_bodywear: { enabled: true, style: "Song Đao Huyết Nguyệt", color: -2349530 },
      cosmetic_aura: { enabled: true, style: "Huyết Nguyệt Trận", color: -1096636 },
      cosmetic_cape: { enabled: true, style: "Huyết Nguyệt Tử Thần", primary: -12252662, secondary: -1096636 }
    }
  },
  {
    id: "ho_diep_tinh_linh",
    title: "Hồ Điệp Tinh Linh (Butterfly Fairy)",
    subtitle: "Cánh Bướm Pha Lê 4 Thùy • Anten Hồ Điệp • Cung Tinh Linh • Bướm Phát Quang • Vũ Điệu Hồ Điệp",
    img: "/static/cosmetics/theme_ho_diep.png",
    badge: "LUNAR MONARCH",
    items: {
      cosmetic_headgear: { enabled: true, style: "Anten Hồ Điệp", color: -13773633 },
      cosmetic_wings: { enabled: true, style: "Hồ Điệp Tinh Linh", color: -1 },
      cosmetic_pet: { enabled: true, style: "Bướm Tinh Linh", color: -4160260 },
      cosmetic_bodywear: { enabled: true, style: "Cung Tinh Linh", color: -13773633 },
      cosmetic_aura: { enabled: true, style: "Vũ Điệu Hồ Điệp", color: -13773633 },
      cosmetic_cape: { enabled: true, style: "Hồ Điệp Tinh Linh", primary: -15638951, secondary: -4160260 }
    }
  },
  {
    id: "hoa_long",
    title: "Hỏa Long Đế Vương",
    subtitle: "Cánh Thần Long 6 Khớp • Sừng Long Vương • Đuôi Rồng 10 Đốt • Rồng Con • Long Khí • Long Bào",
    img: "/static/cosmetics/theme_hoa_long.png",
    badge: "ĐỎ HOÀNG KIM",
    items: {
      cosmetic_headgear: { enabled: true, style: "Sừng Long Vương", color: -2349530 },
      cosmetic_wings: { enabled: true, style: "Thần Long", color: -1 },
      cosmetic_pet: { enabled: true, style: "Rồng Con", color: -2349530 },
      cosmetic_bodywear: { enabled: true, style: "Đuôi Rồng 3D", color: -2349530 },
      cosmetic_aura: { enabled: true, style: "Long Khí", color: -1096636 },
      cosmetic_cape: { enabled: true, style: "Long Bào", primary: -8446691, secondary: -340971 }
    }
  },
  {
    id: "rong_bang",
    title: "Băng Long (Ice Dragon)",
    subtitle: "Cánh Rồng Băng Móng Vuốt Vàng • Sừng Băng Long • Đuôi Rồng Băng • Rồng Con Băng",
    img: "/static/cosmetics/theme_rong_bang.png",
    badge: "BĂNG GIÁ",
    items: {
      cosmetic_headgear: { enabled: true, style: "Sừng Long Vương", color: -13058568 },
      cosmetic_wings: { enabled: true, style: "Pha Lê", color: -1 },
      cosmetic_pet: { enabled: true, style: "Rồng Con", color: -13058568 },
      cosmetic_bodywear: { enabled: true, style: "Đuôi Rồng 3D", color: -16612153 },
      cosmetic_aura: { enabled: true, style: "Long Khí", color: -13058568 },
      cosmetic_cape: { enabled: false, style: "Long Bào" }
    }
  },
  {
    id: "cuu_vi_ho",
    title: "Cửu Vĩ Hồ (Kitsune Sakura)",
    subtitle: "Cánh Sakura 2025 • Tai Hồ Ly & Mặt Nạ • Cửu Vĩ 7 Đuôi + Hồ Hỏa • Hồ Ly Con • Hoa Anh Đào",
    img: "/static/cosmetics/theme_cuu_vi_ho.png",
    badge: "SAKURA",
    items: {
      cosmetic_headgear: { enabled: true, style: "Tai Hồ Ly", color: -757066 },
      cosmetic_wings: { enabled: true, style: "Thiên Thần", color: -1 },
      cosmetic_pet: { enabled: true, style: "Hồ Ly Con", color: -757066 },
      cosmetic_bodywear: { enabled: true, style: "Cửu Vĩ 3D", color: -757066 },
      cosmetic_aura: { enabled: true, style: "Hoa Anh Đào", color: -13058568 },
      cosmetic_cape: { enabled: false, style: "Chuyển Sắc" }
    }
  },
  {
    id: "tu_than",
    title: "Tử Thần Hắc Ám (Shadow Reaper)",
    subtitle: "Cánh Ác Quỷ Huyết Dực • Sừng Ác Quỷ • Lưỡi Hái Tử Thần + Xích • Hồn Ma • Đầu Lâu",
    img: "/static/cosmetics/theme_tu_than.png",
    badge: "DARK PVP",
    items: {
      cosmetic_headgear: { enabled: true, style: "Sừng Ác Quỷ", color: -2349530 },
      cosmetic_wings: { enabled: true, style: "Ác Quỷ", color: -1 },
      cosmetic_pet: { enabled: true, style: "Hồn Ma", color: -1096636 },
      cosmetic_bodywear: { enabled: true, style: "Lưỡi Hái Tử Thần", color: -2349530 },
      cosmetic_aura: { enabled: true, style: "Đầu Lâu", color: -1096636 },
      cosmetic_cape: { enabled: false, style: "Huy Hiệu Kiếm" }
    }
  },
  {
    id: "thien_su",
    title: "Thiên Sứ Tối Cao (Seraphim)",
    subtitle: "Cánh Thiên Thần 2025 • Vương Miện Hoàng Gia • Thánh Kiếm Excalibur • Tiểu Thiên Thần",
    img: "/static/cosmetics/theme_thien_su.png",
    badge: "ROYAL GOLD",
    items: {
      cosmetic_headgear: { enabled: true, style: "Vương Miện", color: -340971 },
      cosmetic_wings: { enabled: true, style: "Thiên Thần", color: -1 },
      cosmetic_pet: { enabled: true, style: "Tiểu Thiên Thần", color: -340971 },
      cosmetic_bodywear: { enabled: true, style: "Thánh Kiếm", color: -340971 },
      cosmetic_aura: { enabled: true, style: "Lấp Lánh", color: -340971 },
      cosmetic_halo: { enabled: true, style: "Vòng Kép", color: -340971 }
    }
  },
  {
    id: "mecha",
    title: "Chiến Giáp Thiên Hà (Cyber Mecha)",
    subtitle: "Cánh Giáp Vàng Valhalla 6 Lưỡi Năng Lượng • Kính Cyber HUD • Động Cơ Phản Lực • Drone",
    img: "/static/cosmetics/theme_mecha.png",
    badge: "VALHALLA",
    items: {
      cosmetic_headgear: { enabled: true, style: "Kính Cyber", color: -13058568 },
      cosmetic_wings: { enabled: true, style: "ZickZack", color: -1 },
      cosmetic_pet: { enabled: true, style: "Drone Cyber", color: -13058568 },
      cosmetic_bodywear: { enabled: true, style: "Động Cơ Mecha", color: -13058568 },
      cosmetic_aura: { enabled: true, style: "Cầu Vồng", color: -13058568 },
      cosmetic_cape: { enabled: false, style: "Ngân Hà" }
    }
  }
];

const COSMETIC_ITEMS_CATALOG = [
  {
    moduleId: "cosmetic_headgear",
    categoryTitle: "1. Mũ & Đầu 3D (Headgear — 11 Mẫu Chủ Lực)",
    items: [
      { style: "Mũ Lưỡng Long", desc: "Mũ giáp vương miện Á Đông ngậm ngọc #76F7FF, sừng hươu vàng, râu rồng & bờm 2 đốt", img: "/static/cosmetics/item_mu_luong_long.png" },
      { style: "Vương Miện Tinh Vân", desc: "Kim quan sao băng kết hợp 3 tinh thể ngân hà lơ lửng phát sáng", img: "/static/cosmetics/theme_tinh_van.png" },
      { style: "Mặt Nạ Anh Đào", desc: "Vòng hoa anh đào 8 bông nở rộ kèm trâm vàng Kanzashi", img: "/static/cosmetics/theme_sakura_emperor.png" },
      { style: "Vương Miện Băng Vương", desc: "Vương miện băng hà 5 tháp tinh thể băng nhọn lấp lánh", img: "/static/cosmetics/theme_bang_vuong.png" },
      { style: "Sừng Huyết Nguyệt", desc: "Cặp sừng hắc cốt nâng vầng trăng máu đỏ thẫm giữa trán", img: "/static/cosmetics/theme_huyet_nguyet.png" },
      { style: "Anten Hồ Điệp", desc: "Tiara vàng ngọc lục bảo kèm 2 râu bướm phát quang uyển chuyển", img: "/static/cosmetics/theme_ho_diep.png" },
      { style: "Sừng Long Vương", desc: "Kim quan trán đính Long Châu + cặp sừng rồng phân nhánh 5 đốt", img: "/static/cosmetics/theme_hoa_long.png" },
      { style: "Tai Hồ Ly", desc: "Tai hồ ly lông hồng phấn/trắng cử động + mặt nạ Kitsune nghiêng", img: "/static/cosmetics/theme_cuu_vi_ho.png" },
      { style: "Kính Cyber", desc: "Kính HUD Hologram xanh băng phát sáng & ăng-ten Valkyrie", img: "/static/cosmetics/theme_mecha.png" },
      { style: "Vương Miện", desc: "Vương miện vàng hoàng gia 8 đỉnh khảm đá quý 3D", img: "/static/cosmetics/theme_thien_su.png" },
      { style: "Sừng Ác Quỷ", desc: "Sừng ác quỷ 3 đốt uốn cong huyết ngọc", img: "/static/cosmetics/theme_tu_than.png" }
    ]
  },
  {
    moduleId: "cosmetic_wings",
    categoryTitle: "2. Cánh 3D Đa Khớp Lunar & Nova (13 Mẫu Voxel 6 Khớp)",
    items: [
      { style: "Thanh Long Chi Dực", desc: "Cánh vây lụa rồng phương Đông xanh ngọc #19A7CE, sống vàng kim & mây lành 3D", img: "/static/cosmetics/item_thanh_long_chi_duc.png" },
      { style: "Tinh Vân Ngân Hà", desc: "Cánh Multiverse Galaxy tím-lam sao băng kèm vòng thiên văn vàng & bụi sao", img: "/static/cosmetics/wing_tinh_van.png" },
      { style: "Anh Đào Sakura", desc: "Cánh cành bonsai anh đào cổ thụ đan xen chùm hoa Sakura hồng phấn rơi nhẹ", img: "/static/cosmetics/wing_sakura.png" },
      { style: "Hàn Băng Đế Vương", desc: "Cánh Ice King khung bạc bạch kim & 6 lưỡi đao băng tinh thể sắc lạnh", img: "/static/cosmetics/wing_bang_vuong.png" },
      { style: "Huyết Nguyệt Ác Ma", desc: "Cánh hắc cốt gân dung nham đỏ rực & màng dơi huyết nguyệt", img: "/static/cosmetics/wing_huyet_nguyet.png" },
      { style: "Hồ Điệp Tinh Linh", desc: "Cánh bướm Monarch 4 thùy khung nhung vàng & ô kính màu phát quang", img: "/static/cosmetics/wing_ho_diep.png" },
      { style: "Thần Long", desc: "Cánh Long Vương hắc-kim 6 khớp, sừng rồng vàng đôi & màng lửa 6 tầng", img: "/static/cosmetics/wing_than_long.png" },
      { style: "Thiên Thần", desc: "Angel Wings 2025 hồng phấn/trắng ngọc trai 3 lớp lông vũ cong chữ U", img: "/static/cosmetics/wing_thien_than.png" },
      { style: "Pha Lê", desc: "Cánh Rồng Băng khung xanh cổ vịt, đai khớp & móng vuốt sừng vàng 3D", img: "/static/cosmetics/wing_pha_le.png" },
      { style: "Ác Quỷ", desc: "Demon Bat Wings sải rộng, gai sừng đỉnh cánh & màng dơi huyết ngọc", img: "/static/cosmetics/wing_ac_quy.png" },
      { style: "Rồng Lửa", desc: "Cánh khung xương rồng đỏ 3D gồm 3 lưỡi hái xương lớn gập/mở ôm thân", img: "/static/cosmetics/wing_rong_lua.png" },
      { style: "Nguyên Tố", desc: "Cánh Phượng Hoàng lửa vàng-cam-đỏ kèm tàn lửa 3D bay lên", img: "/static/cosmetics/wing_nguyen_to.png" },
      { style: "ZickZack", desc: "Cánh Chiến Giáp Vàng Valhalla & 6 lưỡi kiếm năng lượng pha lê", img: "/static/cosmetics/wing_zickzack.png" }
    ]
  },
  {
    moduleId: "cosmetic_pet",
    categoryTitle: "3. Thú Cưng Bay 3D (Floating 3D Pets)",
    items: [
      { style: "Tiểu Thanh Long", desc: "Rồng phương Đông thân dài 7 đốt uốn chữ S, bờm vàng, 4 chân & cưỡi mây trắng", img: "/static/cosmetics/item_tieu_thanh_long.png" },
      { style: "Cáo Ngân Hà", desc: "Hồ ly vũ trụ tím thẫm kèm 3 đuôi tinh vân lam-tím phát sáng", img: "/static/cosmetics/theme_tinh_van.png" },
      { style: "Tinh Linh Sakura", desc: "Tinh linh mochi hồng phấn đội mũ hoa anh đào 5 cánh xoay nhẹ", img: "/static/cosmetics/theme_sakura_emperor.png" },
      { style: "Băng Long Con", desc: "Tiểu Băng Long sải cánh pha lê tuyết lạnh bay cạnh vai", img: "/static/cosmetics/theme_bang_vuong.png" },
      { style: "Dơi Huyết Nguyệt", desc: "Dơi ma cà rồng giáp hắc ám mắt hồng ngọc phát sáng", img: "/static/cosmetics/theme_huyet_nguyet.png" },
      { style: "Bướm Tinh Linh", desc: "Bướm thần 4 cánh ngọc lục bảo - tím biếc đập cánh uyển chuyển", img: "/static/cosmetics/theme_ho_diep.png" },
      { style: "Rồng Con", desc: "Tiểu Hỏa Long có cánh vỗ 2 khớp, hàm cử động & ngọc Long Châu", img: "/static/cosmetics/theme_hoa_long.png" },
      { style: "Hồ Ly Con", desc: "Tiểu Hồ Ly 3 đuôi vẫy mềm mại & tai cử động", img: "/static/cosmetics/theme_cuu_vi_ho.png" },
      { style: "Tiểu Thiên Thần", desc: "Tinh linh Seraphim 4 cánh lông vũ & vòng hào quang vàng", img: "/static/cosmetics/theme_thien_su.png" },
      { style: "Hồn Ma", desc: "Linh hồn ma trơi mắt đỏ phát sáng", img: "/static/cosmetics/theme_tu_than.png" },
      { style: "Drone Cyber", desc: "Drone chiến đấu 4 cánh quạt xoay tốc độ cao", img: "/static/cosmetics/theme_mecha.png" }
    ]
  },
  {
    moduleId: "cosmetic_bodywear",
    categoryTitle: "4. Trang Bị Lưng 3D (Back Weapons & Tails)",
    items: [
      { style: "Thần Binh Long Vương", desc: "Long Thương 45° lưỡi rồng ngọc bích phát sáng + Khiên Tròn Lý/Trần & 3 tua vải đỏ", img: "/static/cosmetics/item_than_binh_long_vuong.png" },
      { style: "Đuôi Tinh Vân", desc: "Galaxy Tail 8 đốt bụi sao uốn sóng kèm vòng nhẫn thiên văn vàng", img: "/static/cosmetics/theme_tinh_van.png" },
      { style: "Song Kiếm Anh Đào", desc: "Cặp Katana hồng thẫm đan chéo lưng kèm chắn kiếm vàng Tsuba", img: "/static/cosmetics/theme_sakura_emperor.png" },
      { style: "Đại Kiếm Băng Giá", desc: "Frost Greatsword tinh thể băng khổng lồ kèm 2 mảnh băng bay hộ vệ", img: "/static/cosmetics/theme_bang_vuong.png" },
      { style: "Song Đao Huyết Nguyệt", desc: "Cặp chiến đao đỏ thẫm đan chéo tỏa sát khí Huyết Nguyệt", img: "/static/cosmetics/theme_huyet_nguyet.png" },
      { style: "Cung Tinh Linh", desc: "Cung thần Elven khảm ngọc lục bảo kèm dây cung ánh sáng", img: "/static/cosmetics/theme_ho_diep.png" },
      { style: "Đuôi Rồng 3D", desc: "3 vây gai sống lưng + Đuôi Rồng 10 đốt xương động học uốn chữ S", img: "/static/cosmetics/theme_hoa_long.png" },
      { style: "Cửu Vĩ 3D", desc: "7 đuôi hồ ly 5 đốt xếp quạt uốn sóng + 2 cầu lửa Hồ Hỏa xanh băng", img: "/static/cosmetics/theme_cuu_vi_ho.png" },
      { style: "Lưỡi Hái Tử Thần", desc: "Lưỡi hái huyết thép khổng lồ đeo chéo lưng kèm dây xích linh hồn đung đưa", img: "/static/cosmetics/theme_tu_than.png" },
      { style: "Thánh Kiếm", desc: "Thánh kiếm Excalibur vàng lơ lửng sau lưng kèm 2 lưỡi kiếm hộ vệ", img: "/static/cosmetics/theme_thien_su.png" },
      { style: "Động Cơ Mecha", desc: "Lõi phản ứng lượng tử xoay 360° & 2 ống phóng phản lực plasma xanh băng", img: "/static/cosmetics/theme_mecha.png" }
    ]
  },
  {
    moduleId: "cosmetic_aura",
    categoryTitle: "5. Hào Quang & Pháp Trận 3D (3D Auras)",
    items: [
      { style: "Long Vương Pháp Trận", desc: "Vòng cổ tự vàng xoay 360°/8s, sóng thủy triều xoay ngược 6s, mây lành & ngọc nước", img: "/static/cosmetics/item_long_vuong_phap_tran.png" },
      { style: "Tinh Vân Xoắn Ốc", desc: "2 nhánh thiên hà xoắn ốc 16 ngôi sao 3D & 2 tiểu hành tinh có vành đai", img: "/static/cosmetics/theme_tinh_van.png" },
      { style: "Băng Cực Quang", desc: "Vòng cổ ngữ băng giá kèm 8 cột tinh thể băng nhô lên xoay tròn", img: "/static/cosmetics/theme_bang_vuong.png" },
      { style: "Huyết Nguyệt Trận", desc: "Pháp trận hắc-huyết xoay ngược kèm 8 tinh thể huyết hồn bay lên", img: "/static/cosmetics/theme_huyet_nguyet.png" },
      { style: "Vũ Điệu Hồ Điệp", desc: "6 chú bướm 3D vỗ cánh lượn vòng xoắn ốc quanh người chơi", img: "/static/cosmetics/theme_ho_diep.png" },
      { style: "Long Khí", desc: "Rồng linh khí 24 đốt cuộn xoắn ốc 3D quanh người & Long Ấn", img: "/static/cosmetics/theme_hoa_long.png" },
      { style: "Hoa Anh Đào", desc: "12 cánh hoa anh đào 3D rơi xoáy tròn & 4 đèn lồng Hồ Hỏa", img: "/static/cosmetics/theme_cuu_vi_ho.png" },
      { style: "Đầu Lâu", desc: "4 đầu lâu 3D cử động xương hàm & lửa linh hồn", img: "/static/cosmetics/theme_tu_than.png" }
    ]
  },
  {
    moduleId: "cosmetic_cape",
    categoryTitle: "6. Áo Choàng Sóng Lụa 2D Vật Lý (Wavey Capes 12x4)",
    items: [
      { style: "Long Bào Hải Triều", desc: "Áo choàng xanh lam thẫm #0B4F6C, khóa ngọc tròn, thêu Song Long, sóng Thủy Ba & xẻ tà đôi", img: "/static/cosmetics/item_long_bao_hai_trieu.png" },
      { style: "Tinh Vân Vũ Trụ", desc: "Wavey Cape dải ngân hà tím-lam đính 3 cụm tinh thể sao băng lấp lánh", img: "/static/cosmetics/theme_tinh_van.png" },
      { style: "Anh Đào Huyền Vũ", desc: "Wavey Cape lụa hồng thẫm xẻ tà đôi thêu hoa Sakura 5 cánh nhụy vàng", img: "/static/cosmetics/theme_sakura_emperor.png" },
      { style: "Hàn Băng Cực Quang", desc: "Wavey Cape băng hà xanh lam kèm dải nhũ băng 3D rủ dưới chân tà áo", img: "/static/cosmetics/theme_bang_vuong.png" },
      { style: "Huyết Nguyệt Tử Thần", desc: "Wavey Cape giáp vai sừng quỷ hắc-huyết & viền răng cưa ma giới", img: "/static/cosmetics/theme_huyet_nguyet.png" },
      { style: "Hồ Điệp Tinh Linh", desc: "Wavey Cape ngọc lục bảo chuyển sắc tím viền chỉ vàng tinh linh", img: "/static/cosmetics/theme_ho_diep.png" },
      { style: "Long Bào", desc: "Áo choàng giáp vai vảy rồng sừng vàng & huân chương Long Vương đỏ-vàng", img: "/static/cosmetics/theme_hoa_long.png" }
    ]
  }
];

function renderCosmeticsTab() {
  const themesEl = $("cosmeticThemesGrid");
  const itemsEl = $("cosmeticItemsContainer");
  if (!themesEl || !itemsEl || !APP_STATE) return;

  const active = APP_STATE.active_cosmetics || {};

  themesEl.innerHTML = COSMETIC_THEMES_CATALOG.map((th) => {
    const isMatched = Object.entries(th.items).every(([cid, spec]) => {
      if (!spec.enabled) return true;
      return active[cid] && active[cid].enabled && active[cid].style === spec.style;
    });
    return `
      <div class="cosm-theme-card ${isMatched ? "active" : ""}" data-theme-id="${escapeHtml(th.id)}">
        <div class="cosm-theme-thumb-wrap">
          <img src="${escapeHtml(th.img)}" alt="${escapeHtml(th.title)}" class="cosm-theme-thumb" loading="lazy" />
          <span class="cosm-theme-badge">${escapeHtml(isMatched ? "ĐANG TRANG BỊ" : th.badge)}</span>
        </div>
        <div class="cosm-theme-body">
          <div class="cosm-theme-title">${escapeHtml(th.title)}</div>
          <div class="cosm-theme-sub">${escapeHtml(th.subtitle)}</div>
          <button class="${isMatched ? "btn-primary" : "btn-secondary"} btn-sm cosm-equip-theme-btn" type="button">
            ${isMatched ? "✓ Đang Mặc Trọn Bộ" : "Trang Bị Trọn Bộ 3D"}
          </button>
        </div>
      </div>
    `;
  }).join("");

  themesEl.querySelectorAll(".cosm-theme-card").forEach((card) => {
    card.addEventListener("click", async () => {
      const th = COSMETIC_THEMES_CATALOG.find((x) => x.id === card.dataset.themeId);
      if (!th) return;
      try {
        const res = await api("/api/cosmetics/equip", {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({ items: th.items })
        });
        APP_STATE.active_cosmetics = res.active_cosmetics;
        renderCosmeticsTab();
        showToast(`Đã trang bị trọn bộ chủ đề: ${th.title}!`);
      } catch (e) {
        showToast(e.message, "err");
      }
    });
  });

  itemsEl.innerHTML = COSMETIC_ITEMS_CATALOG.map((cat) => {
    const curMod = active[cat.moduleId] || { enabled: false, style: "" };
    const cardsHtml = cat.items.map((it) => {
      const isOn = curMod.enabled && curMod.style === it.style;
      return `
        <div class="cosm-item-card ${isOn ? "active" : ""}" data-mod="${escapeHtml(cat.moduleId)}" data-style="${escapeHtml(it.style)}">
          <div class="cosm-item-img-wrap">
            <img src="${escapeHtml(it.img)}" alt="${escapeHtml(it.style)}" class="cosm-item-img" loading="lazy" />
            <span class="cosm-item-status ${isOn ? "on" : ""}">${isOn ? "ĐANG MẶC" : "XEM & MẶC"}</span>
          </div>
          <div class="cosm-item-info">
            <div class="cosm-item-name">${escapeHtml(it.style)}</div>
            <div class="cosm-item-desc">${escapeHtml(it.desc)}</div>
          </div>
        </div>
      `;
    }).join("");
    return `
      <div class="cosm-cat-block">
        <div class="cosm-cat-header">
          <span class="cosm-cat-title">${escapeHtml(cat.categoryTitle)}</span>
          <span class="mono-caption">${curMod.enabled ? `Đang bật: ${escapeHtml(curMod.style)}` : "Đang tắt"}</span>
        </div>
        <div class="cosm-items-grid">${cardsHtml}</div>
      </div>
    `;
  }).join("");

  itemsEl.querySelectorAll(".cosm-item-card").forEach((card) => {
    card.addEventListener("click", async () => {
      const moduleId = card.dataset.mod;
      const style = card.dataset.style;
      try {
        const res = await api("/api/cosmetics/equip", {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({ module_id: moduleId, style, enabled: true, toggle: true })
        });
        APP_STATE.active_cosmetics = res.active_cosmetics;
        renderCosmeticsTab();
        const nowOn = res.active_cosmetics[moduleId]?.enabled;
        showToast(nowOn ? `Đã trang bị: ${style}` : `Đã tháo: ${style}`);
      } catch (e) {
        showToast(e.message, "err");
      }
    });
  });
}

async function loadScreenshotsTab() {
  const grid = $("screenshotsGrid");
  if (!grid) return;
  grid.innerHTML = `<div class="subtext">Đang tải thư viện ảnh chụp F2...</div>`;
  try {
    const res = await api("/api/screenshots");
    if ($("navScreenshotsBadge")) {
      $("navScreenshotsBadge").textContent = res.count > 0 ? `(${res.count})` : "";
    }
    if (!res.screenshots.length) {
      grid.innerHTML = `<div class="subtext">Chưa có ảnh chụp màn hình nào trong <span class="mono">${escapeHtml(res.screenshots_dir)}</span>. Nhấn <strong>F2</strong> trong game để chụp ảnh!</div>`;
      return;
    }
    grid.innerHTML = res.screenshots.map((s) => `
      <div class="shot-card">
        <a class="shot-thumb-wrap" href="${escapeHtml(s.url)}" target="_blank" rel="noopener" title="Bấm để mở ảnh gốc">
          <img src="${escapeHtml(s.url)}" alt="${escapeHtml(s.name)}" class="shot-thumb" loading="lazy" />
        </a>
        <div class="shot-body">
          <div class="shot-name" title="${escapeHtml(s.name)}">${escapeHtml(s.name)}</div>
          <div class="mono-caption">${escapeHtml(s.display_time)} • ${s.size_kb} KB</div>
          <div class="shot-actions">
            <button type="button" class="btn-primary btn-sm shot-copy-btn" data-shot="${escapeHtml(s.name)}">Copy Ảnh</button>
            <button type="button" class="btn-danger btn-sm shot-del-btn" data-shot="${escapeHtml(s.name)}">Xóa</button>
          </div>
        </div>
      </div>
    `).join("");

    grid.querySelectorAll(".shot-copy-btn").forEach((btn) => {
      btn.addEventListener("click", async () => {
        try {
          const cp = await api("/api/screenshots/copy", {
            method: "POST",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify({ name: btn.dataset.shot }),
          });
          showToast(
            cp.copied
              ? `Đã copy ảnh "${cp.name}" vào Clipboard — bấm Ctrl+V vào Discord/Zalo ngay!`
              : `Đường dẫn ảnh: ${cp.path}`
          );
        } catch (e) {
          showToast(e.message, "err");
        }
      });
    });

    grid.querySelectorAll(".shot-del-btn").forEach((btn) => {
      btn.addEventListener("click", async () => {
        if (!confirm(`Xóa ảnh chụp màn hình "${btn.dataset.shot}"?`)) return;
        try {
          await api("/api/screenshots/delete", {
            method: "POST",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify({ name: btn.dataset.shot }),
          });
          showToast(`Đã xóa ${btn.dataset.shot}`);
          loadScreenshotsTab();
        } catch (e) {
          showToast(e.message, "err");
        }
      });
    });
  } catch (e) {
    grid.innerHTML = `<div class="subtext">Lỗi tải ảnh chụp màn hình: ${escapeHtml(e.message)}</div>`;
  }
}

function formatScaleLabel(val) {
  const pct = Math.round(Number(val || 1) * 100);
  const diff = pct - 100;
  if (diff > 0) return `${pct}% (+${diff}%)`;
  if (diff < 0) return `${pct}% (${diff}%)`;
  return `${pct}% (Gốc)`;
}

function updateUiScaleBadges() {
  const mn = $("uiMenuScaleRange")?.value || 1.25;
  const hb = $("uiHotbarScaleRange")?.value || 1.50;
  const inv = $("uiInventoryScaleRange")?.value || 1.50;
  const shp = $("uiShopScaleRange")?.value || 1.50;
  const cht = $("uiChatScaleRange")?.value || 1.25;
  if ($("uiMenuScaleBadge")) $("uiMenuScaleBadge").textContent = formatScaleLabel(mn);
  if ($("uiHotbarScaleBadge")) $("uiHotbarScaleBadge").textContent = formatScaleLabel(hb);
  if ($("uiInventoryScaleBadge")) $("uiInventoryScaleBadge").textContent = formatScaleLabel(inv);
  if ($("uiShopScaleBadge")) $("uiShopScaleBadge").textContent = formatScaleLabel(shp);
  if ($("uiChatScaleBadge")) $("uiChatScaleBadge").textContent = formatScaleLabel(cht);
  document.querySelectorAll(".ui-scale-preset-btn").forEach((btn) => {
    const match = Math.abs(Number(btn.dataset.menu) - Number(mn)) < 0.01
      && Math.abs(Number(btn.dataset.hotbar) - Number(hb)) < 0.01
      && Math.abs(Number(btn.dataset.inventory) - Number(inv)) < 0.01
      && Math.abs(Number(btn.dataset.shop) - Number(shp)) < 0.01
      && (btn.dataset.chat == null || Math.abs(Number(btn.dataset.chat) - Number(cht)) < 0.01);
    btn.classList.toggle("active", match);
  });
}

function renderUiScaleTab() {
  const cfg = APP_STATE?.ui_scale || {
    enabled: true,
    menu_scale: 1.25,
    hotbar_scale: 1.50,
    inventory_scale: 1.50,
    shop_scale: 1.50,
    chat_scale: 1.25,
    scale_status_bars: true,
  };
  if ($("uiScaleEnabled")) $("uiScaleEnabled").checked = cfg.enabled !== false;
  if ($("uiMenuScaleRange")) $("uiMenuScaleRange").value = Number(cfg.menu_scale ?? 1.25).toFixed(2);
  if ($("uiHotbarScaleRange")) $("uiHotbarScaleRange").value = Number(cfg.hotbar_scale ?? 1.50).toFixed(2);
  if ($("uiInventoryScaleRange")) $("uiInventoryScaleRange").value = Number(cfg.inventory_scale ?? 1.50).toFixed(2);
  if ($("uiShopScaleRange")) $("uiShopScaleRange").value = Number(cfg.shop_scale ?? 1.50).toFixed(2);
  if ($("uiChatScaleRange")) $("uiChatScaleRange").value = Number(cfg.chat_scale ?? 1.25).toFixed(2);
  if ($("uiScaleStatusBars")) $("uiScaleStatusBars").checked = cfg.scale_status_bars !== false;
  updateUiScaleBadges();
}

async function saveUiScaleConfig() {
  try {
    const payload = {
      enabled: $("uiScaleEnabled")?.checked ?? true,
      menu_scale: parseFloat($("uiMenuScaleRange")?.value || "1.25"),
      hotbar_scale: parseFloat($("uiHotbarScaleRange")?.value || "1.50"),
      inventory_scale: parseFloat($("uiInventoryScaleRange")?.value || "1.50"),
      shop_scale: parseFloat($("uiShopScaleRange")?.value || "1.50"),
      chat_scale: parseFloat($("uiChatScaleRange")?.value || "1.25"),
      scale_status_bars: $("uiScaleStatusBars")?.checked ?? true,
    };
    const res = await api("/api/ui-scale", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(payload),
    });
    APP_STATE.ui_scale = res.ui_scale;
    renderUiScaleTab();
    showToast(`Đã lưu Chỉnh Giao Diện: Menu ${formatScaleLabel(res.ui_scale.menu_scale)} • Hotbar ${formatScaleLabel(res.ui_scale.hotbar_scale)} • Túi ${formatScaleLabel(res.ui_scale.inventory_scale)} • Shop ${formatScaleLabel(res.ui_scale.shop_scale)}`);
  } catch (e) {
    showToast(e.message, "err");
  }
}

window.addEventListener("DOMContentLoaded", () => {
  bindEvents();
  refreshState().catch((e) => showToast(e.message, "err"));
});
