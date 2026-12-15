// Doctor List BD — Core Admin Modules (no advertisement features)
async function sha256Hex(value) {
  const bytes = new TextEncoder().encode(value);
  const digest = await crypto.subtle.digest("SHA-256", bytes);
  return Array.from(new Uint8Array(digest)).map(b => b.toString(16).padStart(2, "0")).join("");
}
function generateSaltHex(byteLen = 16) {
  const bytes = new Uint8Array(byteLen);
  crypto.getRandomValues(bytes);
  return Array.from(bytes).map(b => b.toString(16).padStart(2, "0")).join("");
}
async function hashCredential(password, salt) {
  return sha256Hex(String(salt) + ":" + String(password));
}
function formatDateOnly(ms) {
  const n = Number(ms || 0);
  return n > 0 ? new Date(n).toLocaleDateString("en-GB", {year:"numeric",month:"short",day:"2-digit"}) : "—";
}
function statusBadgeHtml(status) {
  const active = String(status || "").toUpperCase() === "ACTIVE";
  return '<span class="px-2 py-0.5 rounded-full text-[10px] font-bold ' +
    (active ? "bg-emerald-100 text-emerald-800" : "bg-rose-100 text-rose-800") + '">' +
    esc(status || "UNKNOWN") + "</span>";
}
async function writeAuditLog(action, targetType, targetId, summary) {
  const actor = sessionStorage.getItem("dlbd_admin_name") || sessionStorage.getItem("dlbd_admin_id") || "Super Admin";
  const id = uid("log");
  const entry = {id, actor, action, targetType, targetId, summary, timestamp: Date.now()};
  try {
    const res = await fetch(RTDB_BASE + "/audit_logs/" + id + ".json", {
      method:"PUT", headers:{"Content-Type":"application/json"}, body:JSON.stringify(entry)
    });
    if (res.ok) {
      if (!dbState.audit_logs) dbState.audit_logs = {};
      dbState.audit_logs[id] = entry;
    }
  } catch (e) { console.warn("Audit log save failed", e); }
}
function renderAuditLogs() {
  const logs = Object.entries(dbState.audit_logs || {})
    .map(([id, l]) => ({ id, ...(l || {}) }))
    .sort((a,b) => Number(b.timestamp||0)-Number(a.timestamp||0)).slice(0,150);
  return '<section class="bg-white p-5 rounded-2xl border border-slate-200 shadow-sm">' +
    '<div class="flex flex-wrap items-center justify-between gap-2 mb-4"><div>' +
    '<h3 class="font-bold text-base mb-1">Admin Audit Logs (' + logs.length + ')</h3>' +
    '<p class="text-xs text-slate-500">Admin activity history for directory, settings and account changes.</p></div>' +
    (logs.length ? '<button type="button" onclick="clearAllAuditLogs()" class="px-3 py-1.5 rounded-lg bg-rose-50 text-rose-700 text-xs font-bold hover:bg-rose-100">Clear All Logs</button>' : '') +
    '</div>' +
    (logs.length ? '<div class="space-y-2">' + logs.map(l =>
      '<div class="p-3 rounded-xl bg-slate-50 border border-slate-200 flex flex-wrap justify-between items-center gap-2 text-xs">' +
      '<div><b class="text-sky-800">' + esc(l.action) + '</b> — ' + esc(l.summary) +
      '<span class="text-slate-400 ml-2">by ' + esc(l.actor) + '</span></div>' +
      '<div class="flex items-center gap-2"><span class="text-slate-500">' + formatDateOnly(l.timestamp) + ' ' +
      (l.timestamp ? new Date(Number(l.timestamp)).toLocaleTimeString("en-GB",{hour:"2-digit",minute:"2-digit"}) : "") + '</span>' +
      '<button type="button" onclick="deleteAuditLog(\'' + esc(l.id) + '\')" class="px-2 py-0.5 rounded bg-rose-50 text-rose-700 font-semibold hover:bg-rose-100">Delete</button></div></div>'
    ).join("") + '</div>' : '<p class="text-xs text-slate-400 py-6 text-center">No audit events recorded yet.</p>') +
    '</section>';
}
async function deleteAuditLog(id) {
  if (!confirm("Delete this audit log entry?")) return;
  await deleteNode("audit_logs", id);
}
async function clearAllAuditLogs() {
  if (!confirm("Clear ALL audit log entries?")) return;
  const res = await fetch(RTDB_BASE + "/audit_logs.json", { method: "DELETE" });
  if (res.ok) {
    dbState.audit_logs = {};
    toast("All audit logs cleared!");
    renderTab();
  }
}
const SUB_ADMIN_PERMISSIONS = [
  {key:"addDoctor",label:"Add Doctor"},{key:"editDoctor",label:"Edit Doctor"},{key:"deleteDoctor",label:"Delete Doctor"},{key:"manageDoctorInfo",label:"Manage Doctor Information"},
  {key:"addDoctorChamber",label:"Add Doctor Chamber"},{key:"editDoctorChamber",label:"Edit Doctor Chamber"},
  {key:"addHospital",label:"Add Hospital"},{key:"editHospital",label:"Edit Hospital"},{key:"manageHospitalInfo",label:"Manage Hospital Information"},
  {key:"addDiagnosticCenter",label:"Add Diagnostic Center"},{key:"editDiagnosticCenter",label:"Edit Diagnostic Center"},{key:"manageDiagnosticInfo",label:"Manage Diagnostic Information"},
  {key:"manageAds",label:"Manage Advertisements & Sliders"},
  {key:"viewDashboard",label:"View Dashboard"}
];
const TAB_PERMISSION_RULES = {
  dashboard:["viewDashboard"], blogger_visits:["viewDashboard"], doctors:["addDoctor","editDoctor","deleteDoctor","manageDoctorInfo"],
  chambers:["addDoctorChamber","editDoctorChamber","manageDoctorInfo"],
  hospitals:["addHospital","editHospital","manageHospitalInfo"],
  diagnostics:["addDiagnosticCenter","editDiagnosticCenter","manageDiagnosticInfo"],
  specialties:["manageDoctorInfo"], locations:["manageDoctorInfo","manageHospitalInfo","manageDiagnosticInfo"],
  ad_dashboard:["manageAds","viewDashboard"], ad_packages:["manageAds"], ad_advertisers:["manageAds"],
  ad_requests:["manageAds"], ad_payments:["manageAds"], ad_payment_methods:["manageAds"],
  ad_custom_slider:["manageAds"], ad_bottom_banners:["manageAds"], ad_admob:["manageAds"], ad_web_third_party:["manageAds"], ad_rotation:["manageAds"],
  ad_history:["manageAds"], ad_reports:["manageAds","viewDashboard"], ad_settings:["manageAds"]
};
function getAdminSession() {
  const role = sessionStorage.getItem("dlbd_admin_role") || "SUPER_ADMIN";
  let permissions = {};
  if (role !== "SUPER_ADMIN") { try { permissions = JSON.parse(sessionStorage.getItem("dlbd_admin_perms") || "{}") || {}; } catch (_) {} }
  return {
    role,
    uid: sessionStorage.getItem("dlbd_admin_uid") || sessionStorage.getItem("dlbd_admin_id") || "super_admin",
    name: sessionStorage.getItem("dlbd_admin_name") || sessionStorage.getItem("dlbd_admin_id") || "Super Admin",
    permissions
  };
}
function isSuperAdmin() { return getAdminSession().role === "SUPER_ADMIN"; }
function hasPermission(key) { return isSuperAdmin() || Boolean(getAdminSession().permissions[key]); }
function canAccessTab(tabKey) {
  if (isSuperAdmin()) return true;
  const required = TAB_PERMISSION_RULES[tabKey];
  return Array.isArray(required) && required.some(hasPermission);
}
function getAuditActorMeta(existing) {
  const s = getAdminSession(), now = Date.now();
  return {createdBy:existing && existing.createdBy || s.name, createdByUid:existing && existing.createdByUid || s.uid,
    createdAt:existing && existing.createdAt || now, updatedBy:s.name, updatedByUid:s.uid, updatedAt:now};
}
function applyRoleBasedSidebarVisibility() {
  const s = getAdminSession(), badge = document.getElementById("activeAdminRoleBadge");
  if (badge) badge.textContent = (s.role === "SUPER_ADMIN" ? "Super Admin: " : "Sub Admin: ") + s.name;
  document.querySelectorAll("#sidebarNav button[data-tab]").forEach(btn => btn.classList.toggle("hidden", !canAccessTab(btn.dataset.tab)));
  document.querySelectorAll("#sidebarNav .nav-group").forEach(group => {
    group.classList.toggle("hidden", group.querySelectorAll("button[data-tab]:not(.hidden)").length === 0);
  });
  if (!canAccessTab(activeTab)) {
    const first = document.querySelector("#sidebarNav button[data-tab]:not(.hidden)");
    if (first) { activeTab = first.dataset.tab; syncActiveNav(activeTab); }
  }
}
async function verifySubAdminLogin(loginInput, password) {
  const res = await fetch(RTDB_BASE + "/subAdmins.json");
  if (!res.ok) return null;
  const records = await res.json() || {}, norm = String(loginInput).trim().toLowerCase();
  for (const [id, sub] of Object.entries(records)) {
    if (!sub || !sub.salt || !sub.passwordHash) continue;
    if (![sub.email,sub.loginId].some(v => String(v || "").trim().toLowerCase() === norm)) continue;
    if (await hashCredential(password,sub.salt) !== sub.passwordHash) return {error:"Invalid Admin ID or Password."};
    if (String(sub.status || "ACTIVE").toUpperCase() !== "ACTIVE") return {error:"This Sub Admin account is inactive. Contact Super Admin."};
    return {ok:true,subAdmin:{id,...sub}};
  }
  return null;
}
let bloggerVisitSearch = "";
let bloggerVisitDeviceFilter = "ALL";
let bloggerVisitDistrictFilter = "ALL";
let bloggerVisitCountryFilter = "ALL";
let bloggerVisitSubTab = "pages";

function getBdAnalyticsDateKeys() {
  const bdNow = new Date(Date.now() + 6 * 60 * 60 * 1000);
  const y = bdNow.getUTCFullYear();
  const m = String(bdNow.getUTCMonth() + 1).padStart(2, "0");
  const d = String(bdNow.getUTCDate()).padStart(2, "0");
  return { todayKey: y + "-" + m + "-" + d, monthKey: y + "-" + m };
}

function safeAnalyticsHttpUrl(url) {
  const raw = String(url || "").trim();
  return /^https?:\/\//i.test(raw) ? raw : "";
}

function formatDateTimeShort(ms) {
  const n = Number(ms || 0);
  if (!n || Number.isNaN(n)) return "—";
  const d = new Date(n);
  return d.toLocaleDateString("en-GB", { year: "numeric", month: "short", day: "2-digit" }) + " " +
    d.toLocaleTimeString("en-GB", { hour: "2-digit", minute: "2-digit" });
}

function collectWebVisitorAnalytics() {
  const web = (dbState.ad_analytics && dbState.ad_analytics.web_visitors) || {};
  const { todayKey, monthKey } = getBdAnalyticsDateKeys();
  const now = Date.now();
  let onlineCount = 0;
  if (web.online && typeof web.online === "object") {
    for (const entry of Object.values(web.online)) {
      const ts = typeof entry === "number" ? entry : Number(entry && entry.ts || 0);
      if (!ts || now - ts < 15 * 60 * 1000) onlineCount += 1;
    }
  }
  const todayCount = Number((web.daily && web.daily[todayKey]) || 0);
  const monthCount = Number((web.monthly && web.monthly[monthKey]) || 0);
  const allTimeCount = Number(web.allTime || 0);

  const recentVisits = Object.entries(web.recent_visits || {})
    .map(([id, v]) => ({ id, ...(v || {}) }))
    .filter(v => v && (v.path || v.url || v.title))
    .sort((a, b) => Number(b.timestamp || 0) - Number(a.timestamp || 0));

  const pages = Object.entries(web.pages || {})
    .map(([key, p]) => ({ key, ...(p || {}) }))
    .filter(p => p && (p.path || p.url || p.title))
    .sort((a, b) => Number(b.views || 0) - Number(a.views || 0) || Number(b.lastVisitedAt || 0) - Number(a.lastVisitedAt || 0));

  let mobileViews = Number((web.devices && web.devices.mobile) || 0);
  let desktopViews = Number((web.devices && web.devices.desktop) || 0);
  if (!mobileViews && !desktopViews && pages.length) {
    for (const p of pages) {
      mobileViews += Number(p.mobileViews || 0);
      desktopViews += Number(p.desktopViews || 0);
    }
  }

  let countries = Object.entries(web.countries || {})
    .map(([key, c]) => ({
      key,
      name: String((c && c.name) || key || "Unknown"),
      code: String((c && c.code) || "").toUpperCase(),
      views: Number((c && c.views) || 0),
      lastVisitedAt: Number((c && c.lastVisitedAt) || 0)
    }))
    .filter(c => c.views > 0)
    .sort((a, b) => b.views - a.views);

  let districts = Object.entries(web.districts || {})
    .map(([key, d]) => ({
      key,
      name: String((d && d.name) || key || "Unknown"),
      country: String((d && d.country) || ""),
      views: Number((d && d.views) || 0),
      lastVisitedAt: Number((d && d.lastVisitedAt) || 0)
    }))
    .filter(d => d.views > 0)
    .sort((a, b) => b.views - a.views);

  if (!countries.length && recentVisits.length) {
    const cMap = new Map();
    for (const rv of recentVisits) {
      const cname = String(rv.country || "Unknown");
      const cur = cMap.get(cname) || { key: cname.toLowerCase(), name: cname, code: rv.countryCode || "", views: 0, lastVisitedAt: 0 };
      cur.views += 1;
      cur.lastVisitedAt = Math.max(cur.lastVisitedAt, Number(rv.timestamp || 0));
      cMap.set(cname, cur);
    }
    countries = Array.from(cMap.values()).sort((a, b) => b.views - a.views);
  }
  if (!districts.length && recentVisits.length) {
    const dMap = new Map();
    for (const rv of recentVisits) {
      const dname = String(rv.district || rv.pageDistrict || "Unknown");
      const cur = dMap.get(dname) || { key: dname.toLowerCase(), name: dname, country: rv.country || "", views: 0, lastVisitedAt: 0 };
      cur.views += 1;
      cur.lastVisitedAt = Math.max(cur.lastVisitedAt, Number(rv.timestamp || 0));
      dMap.set(dname, cur);
    }
    districts = Array.from(dMap.values()).sort((a, b) => b.views - a.views);
  }

  let devicesList = Object.entries(web.devices_list || {})
    .map(([key, dv]) => ({
      key,
      deviceType: String((dv && dv.deviceType) || "Desktop"),
      deviceModel: String((dv && dv.deviceModel) || (dv && dv.deviceType) || "Unknown"),
      deviceName: String((dv && dv.deviceName) || (dv && dv.deviceModel) || "Unknown Device"),
      osInfo: String((dv && dv.osInfo) || ""),
      browser: String((dv && dv.browser) || ""),
      screenSize: String((dv && dv.screenSize) || ""),
      visitorGmail: String((dv && dv.visitorGmail) || "").trim(),
      visitorName: String((dv && dv.visitorName) || "").trim(),
      country: String((dv && dv.country) || "Unknown"),
      countryCode: String((dv && dv.countryCode) || "").toUpperCase(),
      district: String((dv && dv.district) || "Unknown"),
      lastPath: String((dv && dv.lastPath) || "/"),
      lastUrl: String((dv && dv.lastUrl) || ""),
      lastTitle: String((dv && dv.lastTitle) || ""),
      views: Number((dv && dv.views) || 0),
      firstSeenAt: Number((dv && dv.firstSeenAt) || 0),
      lastVisitedAt: Number((dv && dv.lastVisitedAt) || 0)
    }))
    .filter(dv => dv.views > 0 || dv.deviceModel || dv.deviceName)
    .sort((a, b) => Number(b.lastVisitedAt || 0) - Number(a.lastVisitedAt || 0) || Number(b.views || 0) - Number(a.views || 0));

  if (!devicesList.length && recentVisits.length) {
    const devMap = new Map();
    for (const rv of recentVisits) {
      const dType = String(rv.device || "Desktop");
      const dModel = String(rv.deviceModel || dType);
      const dName = String(rv.deviceName || dModel);
      const gmail = String(rv.visitorGmail || "").trim();
      const mapKey = [dType, dModel, gmail || "guest"].join("|").toLowerCase();
      const existing = devMap.get(mapKey);
      const ts = Number(rv.timestamp || 0);
      if (!existing) {
        devMap.set(mapKey, {
          key: mapKey,
          deviceType: dType,
          deviceModel: dModel,
          deviceName: dName,
          osInfo: String(rv.osInfo || ""),
          browser: String(rv.browser || ""),
          screenSize: "",
          visitorGmail: gmail,
          visitorName: String(rv.visitorName || ""),
          country: String(rv.country || "Unknown"),
          countryCode: String(rv.countryCode || "").toUpperCase(),
          district: String(rv.district || rv.pageDistrict || "Unknown"),
          lastPath: String(rv.path || "/"),
          lastUrl: String(rv.url || ""),
          lastTitle: String(rv.title || ""),
          views: 1,
          firstSeenAt: ts,
          lastVisitedAt: ts
        });
      } else {
        existing.views += 1;
        if (ts > existing.lastVisitedAt) {
          existing.lastVisitedAt = ts;
          existing.lastPath = String(rv.path || existing.lastPath);
          existing.lastUrl = String(rv.url || existing.lastUrl);
          existing.lastTitle = String(rv.title || existing.lastTitle);
          existing.district = String(rv.district || rv.pageDistrict || existing.district);
          existing.country = String(rv.country || existing.country);
        }
        if (ts > 0 && (!existing.firstSeenAt || ts < existing.firstSeenAt)) existing.firstSeenAt = ts;
      }
    }
    devicesList = Array.from(devMap.values()).sort((a, b) => b.lastVisitedAt - a.lastVisitedAt);
  }

  return {
    onlineCount,
    todayCount,
    monthCount,
    allTimeCount,
    mobileViews,
    desktopViews,
    totalTrackedPageViews: mobileViews + desktopViews,
    countries,
    districts,
    pages,
    recentVisits,
    devicesList
  };
}

let bloggerDeviceSearch = "";
let bloggerDeviceTypeFilter = "ALL";
let bloggerDeviceGmailFilter = "ALL";

function onBloggerDeviceSearchInput(val, inputId) {
  bloggerDeviceSearch = val || "";
  renderTab();
  const inp = document.getElementById(inputId);
  if (inp) {
    inp.focus();
    const len = inp.value.length;
    try { inp.setSelectionRange(len, len); } catch (_) {}
  }
}

function resetBloggerDeviceFilters() {
  bloggerDeviceSearch = "";
  bloggerDeviceTypeFilter = "ALL";
  bloggerDeviceGmailFilter = "ALL";
  renderTab();
}

function formatDeviceGmailCell(gmail, name) {
  if (gmail) {
    return '<div class="font-semibold text-emerald-700 break-all">' + esc(gmail) + '</div>' +
      (name ? '<div class="text-[10px] text-slate-500">' + esc(name) + '</div>' : '');
  }
  return '<span class="inline-block px-2 py-0.5 rounded-full text-[10px] font-semibold bg-slate-100 text-slate-500" title="Browsers block silent Gmail reading unless the visitor signs in with Google">Not signed in</span>';
}

function renderVisitedDevicesSection(analytics, options = {}) {
  const compact = Boolean(options.compact);
  const inputId = compact ? "bloggerDeviceSearchInput_dash" : "bloggerDeviceSearchInput_full";
  const q = bloggerDeviceSearch.trim().toLowerCase();
  const hasFilters = Boolean(q || bloggerDeviceTypeFilter !== "ALL" || bloggerDeviceGmailFilter !== "ALL");
  const allDevices = analytics.devicesList || [];
  const signedInCount = allDevices.filter(d => Boolean(d.visitorGmail)).length;

  const filtered = allDevices.filter(d => {
    if (bloggerDeviceTypeFilter !== "ALL" && d.deviceType !== bloggerDeviceTypeFilter) return false;
    if (bloggerDeviceGmailFilter === "SIGNED_IN" && !d.visitorGmail) return false;
    if (bloggerDeviceGmailFilter === "GUEST" && d.visitorGmail) return false;
    if (q) {
      const hay = [d.deviceName, d.deviceModel, d.visitorGmail, d.visitorName, d.osInfo, d.browser, d.district, d.country, d.lastPath, d.lastTitle].join(" ").toLowerCase();
      if (!hay.includes(q)) return false;
    }
    return true;
  });

  const shown = compact ? filtered.slice(0, 12) : filtered.slice(0, 250);

  const tableHtml = shown.length
    ? '<div class="overflow-x-auto"><table class="w-full text-xs text-left"><thead><tr class="bg-slate-50 text-slate-600">' +
      '<th class="p-3">Phone / Device Name</th><th class="p-3">Phone Model</th><th class="p-3">Phone Gmail</th>' +
      '<th class="p-3">OS / Browser</th><th class="p-3">District / Country</th><th class="p-3">Last Page Visited</th>' +
      '<th class="p-3 text-right">Views</th><th class="p-3">Last Seen</th></tr></thead><tbody>' +
      shown.map(d => {
        const isMob = d.deviceType === "Mobile";
        const href = safeAnalyticsHttpUrl(d.lastUrl);
        return '<tr class="border-t border-slate-100 hover:bg-slate-50/70">' +
          '<td class="p-3 whitespace-nowrap"><div class="font-bold text-slate-900">' + esc(d.deviceName || "Unknown Device") + '</div>' +
          '<span class="inline-block mt-0.5 px-2 py-0.5 rounded-full text-[10px] font-bold ' + (isMob ? 'bg-sky-100 text-sky-800' : 'bg-teal-100 text-teal-800') + '">' + esc(d.deviceType || "Desktop") + '</span></td>' +
          '<td class="p-3 whitespace-nowrap font-mono font-semibold text-slate-800">' + esc(d.deviceModel || "—") + (d.screenSize ? '<div class="text-[10px] text-slate-400 font-sans">' + esc(d.screenSize) + '</div>' : '') + '</td>' +
          '<td class="p-3 min-w-[160px]">' + formatDeviceGmailCell(d.visitorGmail, d.visitorName) + '</td>' +
          '<td class="p-3 whitespace-nowrap"><div class="font-semibold text-slate-800">' + esc(d.osInfo || "—") + '</div><div class="text-[10px] text-slate-500">' + esc(d.browser || "—") + '</div></td>' +
          '<td class="p-3 whitespace-nowrap"><div class="font-semibold text-slate-800">' + esc(d.district || "Unknown") + '</div><div class="text-[10px] text-slate-400">' + (d.countryCode ? esc(d.countryCode) + ' • ' : '') + esc(d.country || "Unknown") + '</div></td>' +
          '<td class="p-3 max-w-xs"><div class="font-semibold text-slate-800 truncate">' + esc(d.lastTitle || d.lastPath || "/") + '</div>' +
          (href ? '<a href="' + esc(href) + '" target="_blank" rel="noopener noreferrer" class="text-[11px] text-sky-700 hover:underline break-all">' + esc(d.lastPath || href) + '</a>' : '<div class="text-[11px] text-slate-500 font-mono truncate">' + esc(d.lastPath || "/") + '</div>') +
          '</td>' +
          '<td class="p-3 text-right font-extrabold text-slate-900 whitespace-nowrap">' + Number(d.views || 0).toLocaleString() + '</td>' +
          '<td class="p-3 whitespace-nowrap text-slate-500">' + esc(formatDateTimeShort(d.lastVisitedAt)) + '</td></tr>';
      }).join("") +
      '</tbody></table></div>'
    : '<div class="py-8 text-center text-xs text-slate-400">No visitor devices recorded yet. Re-upload the updated Blogger XML theme and visit a page to capture device model &amp; name.</div>';

  return '<div class="bg-white border border-slate-200 rounded-2xl p-5 shadow-sm">' +
    '<div class="flex flex-wrap items-center justify-between gap-3 mb-3">' +
    '<div><h4 class="font-bold text-base text-slate-900">Visited Devices List (' + allDevices.length + ' devices)</h4>' +
    '<p class="text-xs text-slate-500">Phone / Device Name, Phone Model &amp; Signed-in Gmail (note: browsers restrict silent Gmail access unless a visitor signs in with Google).</p></div>' +
    '<div class="flex flex-wrap items-center gap-2">' +
    '<span class="px-2.5 py-1 rounded-full text-[11px] font-bold bg-emerald-50 text-emerald-700">Signed-in Gmail: ' + signedInCount + '</span>' +
    (compact ? '<button type="button" onclick="switchTab(\'blogger_visits\')" class="px-3 py-1.5 rounded-xl text-xs font-bold bg-slate-900 text-white">All Devices &rarr;</button>' : '') +
    '</div></div>' +
    '<div class="grid grid-cols-1 md:grid-cols-3 gap-2.5 mb-4">' +
    '<input id="' + inputId + '" type="search" class="input text-xs" placeholder="Search phone model, name, Gmail, district..." value="' + esc(bloggerDeviceSearch) + '" oninput="onBloggerDeviceSearchInput(this.value, \'' + inputId + '\')" />' +
    '<select class="input text-xs" onchange="bloggerDeviceTypeFilter=this.value;renderTab()">' +
    '<option value="ALL"' + (bloggerDeviceTypeFilter === "ALL" ? ' selected' : '') + '>All Device Types (Mobile &amp; Desktop)</option>' +
    '<option value="Mobile"' + (bloggerDeviceTypeFilter === "Mobile" ? ' selected' : '') + '>Mobile Only</option>' +
    '<option value="Desktop"' + (bloggerDeviceTypeFilter === "Desktop" ? ' selected' : '') + '>Desktop Only</option></select>' +
    '<div class="flex gap-2"><select class="input text-xs flex-1" onchange="bloggerDeviceGmailFilter=this.value;renderTab()">' +
    '<option value="ALL"' + (bloggerDeviceGmailFilter === "ALL" ? ' selected' : '') + '>All Visitors (Gmail &amp; Guest)</option>' +
    '<option value="SIGNED_IN"' + (bloggerDeviceGmailFilter === "SIGNED_IN" ? ' selected' : '') + '>Signed-in Gmail Only</option>' +
    '<option value="GUEST"' + (bloggerDeviceGmailFilter === "GUEST" ? ' selected' : '') + '>Guest (Not Signed In)</option></select>' +
    (hasFilters ? '<button type="button" onclick="resetBloggerDeviceFilters()" class="px-3 py-2 rounded-xl bg-slate-100 text-slate-700 text-xs font-bold whitespace-nowrap">Reset</button>' : '') +
    '</div></div>' +
    tableHtml +
    '</div>';
}

function filterBloggerDistrict(districtName) {
  bloggerVisitDistrictFilter = districtName || "ALL";
  if (activeTab === "dashboard") {
    activeTab = "blogger_visits";
    if (typeof syncActiveNav === "function") syncActiveNav("blogger_visits");
  }
  renderTab();
}

function filterBloggerCountry(countryName) {
  bloggerVisitCountryFilter = countryName || "ALL";
  if (activeTab === "dashboard") {
    activeTab = "blogger_visits";
    if (typeof syncActiveNav === "function") syncActiveNav("blogger_visits");
  }
  renderTab();
}

function resetBloggerVisitFilters() {
  bloggerVisitSearch = "";
  bloggerVisitDeviceFilter = "ALL";
  bloggerVisitDistrictFilter = "ALL";
  bloggerVisitCountryFilter = "ALL";
  renderTab();
}

function onBloggerVisitSearchInput(val, inputId) {
  bloggerVisitSearch = val || "";
  renderTab();
  const inp = document.getElementById(inputId);
  if (inp) {
    inp.focus();
    const len = inp.value.length;
    try { inp.setSelectionRange(len, len); } catch (_) {}
  }
}

async function refreshBloggerVisitAnalytics() {
  if (typeof loadAllData === "function") {
    await loadAllData();
    toast("Blogger visitor analytics refreshed!");
  }
}

async function clearBloggerVisitAnalytics() {
  if (!isSuperAdmin()) return alert("Only Super Admin can clear Blogger visit logs.");
  if (!confirm("Clear tracked Blogger page visits, device list, district, country, and device breakdown?")) return;
  const base = RTDB_BASE + "/ad_analytics/web_visitors";
  const nodes = ["pages", "recent_visits", "districts", "countries", "devices", "devices_list"];
  await Promise.all(nodes.map(n => fetch(base + "/" + n + ".json", { method: "DELETE" }).catch(() => {})));
  if (dbState.ad_analytics && dbState.ad_analytics.web_visitors) {
    nodes.forEach(n => { delete dbState.ad_analytics.web_visitors[n]; });
  }
  await writeAuditLog("CLEAR_BLOGGER_VISITS", "ANALYTICS", "web_visitors", "Cleared Blogger page visit & geo/device analytics");
  toast("Blogger page visit & device logs cleared!");
  renderTab();
}

function renderWebVisitorBreakdownCards(analytics, compact = false) {
  const totalDev = analytics.mobileViews + analytics.desktopViews;
  const mobilePct = totalDev > 0 ? Math.round((analytics.mobileViews / totalDev) * 100) : 0;
  const desktopPct = totalDev > 0 ? Math.max(0, 100 - mobilePct) : 0;
  const districtLimit = compact ? 8 : 30;
  const countryLimit = compact ? 8 : 25;
  const totalDistViews = analytics.districts.reduce((s, d) => s + d.views, 0) || 1;
  const totalCountryViews = analytics.countries.reduce((s, c) => s + c.views, 0) || 1;

  const deviceCard = '<div class="bg-white border border-slate-200 rounded-2xl p-4 shadow-sm flex flex-col justify-between">' +
    '<div><div class="flex items-center justify-between gap-2 mb-3">' +
    '<h4 class="font-bold text-sm text-slate-900">Mobile &amp; Desktop View</h4>' +
    '<span class="px-2 py-0.5 rounded-full text-[10px] font-bold bg-sky-50 text-sky-700">' + totalDev.toLocaleString() + ' views</span></div>' +
    (totalDev > 0
      ? '<div class="w-full h-3 rounded-full bg-slate-100 overflow-hidden flex mb-4">' +
        '<div style="width:' + mobilePct + '%" class="bg-sky-500 h-full" title="Mobile ' + mobilePct + '%"></div>' +
        '<div style="width:' + desktopPct + '%" class="bg-teal-500 h-full" title="Desktop ' + desktopPct + '%"></div></div>' +
        '<div class="space-y-2.5">' +
        '<div class="flex items-center justify-between p-2.5 rounded-xl bg-slate-50 border border-slate-100">' +
        '<div class="flex items-center gap-2"><span class="w-2.5 h-2.5 rounded-full bg-sky-500"></span><span class="text-xs font-bold text-slate-800">Mobile</span></div>' +
        '<div class="text-right"><div class="text-sm font-extrabold text-slate-900">' + analytics.mobileViews.toLocaleString() + '</div>' +
        '<div class="text-[10px] text-slate-500">' + mobilePct + '% of traffic</div></div></div>' +
        '<div class="flex items-center justify-between p-2.5 rounded-xl bg-slate-50 border border-slate-100">' +
        '<div class="flex items-center gap-2"><span class="w-2.5 h-2.5 rounded-full bg-teal-500"></span><span class="text-xs font-bold text-slate-800">Desktop</span></div>' +
        '<div class="text-right"><div class="text-sm font-extrabold text-slate-900">' + analytics.desktopViews.toLocaleString() + '</div>' +
        '<div class="text-[10px] text-slate-500">' + desktopPct + '% of traffic</div></div></div></div>'
      : '<div class="py-8 text-center text-xs text-slate-400">No Mobile/Desktop page views tracked yet.</div>') +
    '</div></div>';

  const districtRows = analytics.districts.slice(0, districtLimit);
  const districtCard = '<div class="bg-white border border-slate-200 rounded-2xl p-4 shadow-sm">' +
    '<div class="flex items-center justify-between gap-2 mb-3">' +
    '<h4 class="font-bold text-sm text-slate-900">District-wise View (' + analytics.districts.length + ')</h4>' +
    '<span class="px-2 py-0.5 rounded-full text-[10px] font-bold bg-emerald-50 text-emerald-700">জেলা অনুযায়ী</span></div>' +
    (districtRows.length
      ? '<div class="space-y-2 max-h-64 overflow-y-auto pr-1">' + districtRows.map(d => {
          const pct = Math.max(2, Math.round((d.views / totalDistViews) * 100));
          return '<button type="button" onclick="filterBloggerDistrict(\'' + esc(d.name).replace(/'/g, "\\'") + '\')" class="w-full text-left p-2 rounded-xl hover:bg-slate-50 border border-transparent hover:border-slate-200 transition">' +
            '<div class="flex items-center justify-between text-xs mb-1">' +
            '<span class="font-bold text-slate-800 truncate">' + esc(d.name) + (d.country ? ' <span class="font-normal text-[10px] text-slate-400">(' + esc(d.country) + ')</span>' : '') + '</span>' +
            '<span class="font-extrabold text-sky-700 whitespace-nowrap ml-2">' + d.views.toLocaleString() + '</span></div>' +
            '<div class="w-full h-1.5 rounded-full bg-slate-100 overflow-hidden"><div style="width:' + pct + '%" class="h-full bg-emerald-500 rounded-full"></div></div></button>';
        }).join("") + '</div>'
      : '<div class="py-8 text-center text-xs text-slate-400">No district views recorded yet.</div>') +
    '</div>';

  const countryRows = analytics.countries.slice(0, countryLimit);
  const countryCard = '<div class="bg-white border border-slate-200 rounded-2xl p-4 shadow-sm">' +
    '<div class="flex items-center justify-between gap-2 mb-3">' +
    '<h4 class="font-bold text-sm text-slate-900">Country-wise View (' + analytics.countries.length + ')</h4>' +
    '<span class="px-2 py-0.5 rounded-full text-[10px] font-bold bg-indigo-50 text-indigo-700">দেশ অনুযায়ী</span></div>' +
    (countryRows.length
      ? '<div class="space-y-2 max-h-64 overflow-y-auto pr-1">' + countryRows.map(c => {
          const pct = Math.max(2, Math.round((c.views / totalCountryViews) * 100));
          return '<button type="button" onclick="filterBloggerCountry(\'' + esc(c.name).replace(/'/g, "\\'") + '\')" class="w-full text-left p-2 rounded-xl hover:bg-slate-50 border border-transparent hover:border-slate-200 transition">' +
            '<div class="flex items-center justify-between text-xs mb-1">' +
            '<span class="font-bold text-slate-800 truncate">' + (c.code ? '<span class="inline-block px-1.5 py-0.5 rounded bg-slate-100 text-[10px] font-mono mr-1.5">' + esc(c.code) + '</span>' : '') + esc(c.name) + '</span>' +
            '<span class="font-extrabold text-indigo-700 whitespace-nowrap ml-2">' + c.views.toLocaleString() + '</span></div>' +
            '<div class="w-full h-1.5 rounded-full bg-slate-100 overflow-hidden"><div style="width:' + pct + '%" class="h-full bg-indigo-500 rounded-full"></div></div></button>';
        }).join("") + '</div>'
      : '<div class="py-8 text-center text-xs text-slate-400">No country views recorded yet.</div>') +
    '</div>';

  return '<div class="grid grid-cols-1 lg:grid-cols-3 gap-4">' + deviceCard + districtCard + countryCard + '</div>';
}

function renderVisitedBloggerPagesSection(analytics, options = {}) {
  const compact = Boolean(options.compact);
  const inputId = compact ? "bloggerVisitSearchInput_dash" : "bloggerVisitSearchInput_full";
  const q = bloggerVisitSearch.trim().toLowerCase();
  const hasFilters = Boolean(q || bloggerVisitDeviceFilter !== "ALL" || bloggerVisitDistrictFilter !== "ALL" || bloggerVisitCountryFilter !== "ALL");

  const filteredPages = analytics.pages.filter(p => {
    if (bloggerVisitDeviceFilter === "Mobile" && Number(p.mobileViews || 0) <= 0) return false;
    if (bloggerVisitDeviceFilter === "Desktop" && Number(p.desktopViews || 0) <= 0) return false;
    if (bloggerVisitDistrictFilter !== "ALL" && p.lastDistrict !== bloggerVisitDistrictFilter && p.pageDistrict !== bloggerVisitDistrictFilter) return false;
    if (bloggerVisitCountryFilter !== "ALL" && p.lastCountry !== bloggerVisitCountryFilter) return false;
    if (q) {
      const hay = [p.title, p.path, p.url, p.pageType, p.pageDistrict, p.lastDistrict, p.lastCountry, p.lastDeviceName, p.lastDeviceModel].join(" ").toLowerCase();
      if (!hay.includes(q)) return false;
    }
    return true;
  });

  const filteredRecent = analytics.recentVisits.filter(v => {
    if (bloggerVisitDeviceFilter !== "ALL" && v.device !== bloggerVisitDeviceFilter) return false;
    if (bloggerVisitDistrictFilter !== "ALL" && v.district !== bloggerVisitDistrictFilter && v.pageDistrict !== bloggerVisitDistrictFilter) return false;
    if (bloggerVisitCountryFilter !== "ALL" && v.country !== bloggerVisitCountryFilter) return false;
    if (q) {
      const hay = [v.title, v.path, v.url, v.pageType, v.pageDistrict, v.district, v.country, v.device, v.deviceModel, v.deviceName, v.visitorGmail, v.visitorName].join(" ").toLowerCase();
      if (!hay.includes(q)) return false;
    }
    return true;
  });

  const shownPages = compact ? filteredPages.slice(0, 10) : filteredPages.slice(0, 200);
  const shownRecent = compact ? filteredRecent.slice(0, 12) : filteredRecent.slice(0, 250);

  const districtOptions = ['<option value="ALL">All Districts</option>'].concat(
    analytics.districts.map(d => '<option value="' + esc(d.name) + '"' + (bloggerVisitDistrictFilter === d.name ? ' selected' : '') + '>' + esc(d.name) + ' (' + d.views + ')</option>')
  ).join("");
  const countryOptions = ['<option value="ALL">All Countries</option>'].concat(
    analytics.countries.map(c => '<option value="' + esc(c.name) + '"' + (bloggerVisitCountryFilter === c.name ? ' selected' : '') + '>' + esc(c.name) + ' (' + c.views + ')</option>')
  ).join("");

  const pagesTable = shownPages.length
    ? '<div class="overflow-x-auto"><table class="w-full text-xs text-left"><thead><tr class="bg-slate-50 text-slate-600">' +
      '<th class="p-3">Visited Blogger Page</th><th class="p-3">Type</th><th class="p-3">District / Country</th>' +
      '<th class="p-3">Mobile / Desktop</th><th class="p-3 text-right">Total Views</th><th class="p-3">Last Visit</th></tr></thead><tbody>' +
      shownPages.map(p => {
        const href = safeAnalyticsHttpUrl(p.url);
        const distLabel = p.lastDistrict || p.pageDistrict || "Unknown";
        const countryLabel = p.lastCountry || "—";
        return '<tr class="border-t border-slate-100 hover:bg-slate-50/70">' +
          '<td class="p-3 max-w-sm"><div class="font-bold text-slate-900 truncate">' + esc(p.title || p.path || "Home") + '</div>' +
          (href
            ? '<a href="' + esc(href) + '" target="_blank" rel="noopener noreferrer" class="text-[11px] text-sky-700 hover:underline break-all">' + esc(href) + '</a>'
            : '<div class="text-[11px] text-slate-500 font-mono break-all">' + esc(p.path || "/") + '</div>') +
          '</td>' +
          '<td class="p-3 whitespace-nowrap"><span class="px-2 py-0.5 rounded-full text-[10px] font-bold bg-sky-50 text-sky-700">' + esc(p.pageType || "Page") + '</span></td>' +
          '<td class="p-3 whitespace-nowrap"><div class="font-semibold text-slate-800">' + esc(distLabel) + '</div><div class="text-[10px] text-slate-400">' + esc(countryLabel) + '</div></td>' +
          '<td class="p-3 whitespace-nowrap"><span class="text-sky-700 font-semibold">M: ' + Number(p.mobileViews || 0).toLocaleString() + '</span> <span class="text-slate-300">|</span> <span class="text-teal-700 font-semibold">D: ' + Number(p.desktopViews || 0).toLocaleString() + '</span></td>' +
          '<td class="p-3 text-right font-extrabold text-slate-900 whitespace-nowrap">' + Number(p.views || 0).toLocaleString() + '</td>' +
          '<td class="p-3 whitespace-nowrap text-slate-500">' + esc(formatDateTimeShort(p.lastVisitedAt)) + '</td></tr>';
      }).join("") +
      '</tbody></table></div>'
    : '<div class="py-8 text-center text-xs text-slate-400">No visited Blogger pages match the selected filter yet.</div>';

  const recentTable = shownRecent.length
    ? '<div class="overflow-x-auto"><table class="w-full text-xs text-left"><thead><tr class="bg-slate-50 text-slate-600">' +
      '<th class="p-3">Page Visited</th><th class="p-3">Phone Name &amp; Model</th><th class="p-3">Phone Gmail</th><th class="p-3">District</th><th class="p-3">Country</th><th class="p-3">Visited At</th></tr></thead><tbody>' +
      shownRecent.map(v => {
        const href = safeAnalyticsHttpUrl(v.url);
        const isMob = v.device === "Mobile";
        return '<tr class="border-t border-slate-100 hover:bg-slate-50/70">' +
          '<td class="p-3 max-w-sm"><div class="font-bold text-slate-900 truncate">' + esc(v.title || v.path || "Page") + ' <span class="ml-1 px-1.5 py-0.5 rounded bg-slate-100 text-[10px] font-semibold text-slate-600">' + esc(v.pageType || "Page") + '</span></div>' +
          (href
            ? '<a href="' + esc(href) + '" target="_blank" rel="noopener noreferrer" class="text-[11px] text-sky-700 hover:underline break-all">' + esc(href) + '</a>'
            : '<div class="text-[11px] text-slate-500 font-mono break-all">' + esc(v.path || "/") + '</div>') +
          '</td>' +
          '<td class="p-3 whitespace-nowrap"><div class="font-bold text-slate-900">' + esc(v.deviceName || v.device || "Desktop") + '</div>' +
          '<div class="flex items-center gap-1.5 mt-0.5"><span class="px-1.5 py-0.5 rounded-full text-[10px] font-bold ' + (isMob ? 'bg-sky-100 text-sky-800' : 'bg-teal-100 text-teal-800') + '">' + esc(v.device || "Desktop") + '</span>' +
          (v.deviceModel ? '<span class="font-mono text-[10px] text-slate-500">' + esc(v.deviceModel) + '</span>' : '') + '</div></td>' +
          '<td class="p-3 whitespace-nowrap">' + formatDeviceGmailCell(v.visitorGmail, v.visitorName) + '</td>' +
          '<td class="p-3 whitespace-nowrap font-semibold text-slate-800">' + esc(v.district || v.pageDistrict || "Unknown") + '</td>' +
          '<td class="p-3 whitespace-nowrap text-slate-700">' + (v.countryCode ? '<span class="font-mono text-[10px] text-slate-400 mr-1">' + esc(v.countryCode) + '</span>' : '') + esc(v.country || "Unknown") + '</td>' +
          '<td class="p-3 whitespace-nowrap text-slate-500">' + esc(formatDateTimeShort(v.timestamp)) + '</td></tr>';
      }).join("") +
      '</tbody></table></div>'
    : '<div class="py-8 text-center text-xs text-slate-400">No recent Blogger page visits match the selected filter yet.</div>';

  return '<div class="bg-white border border-slate-200 rounded-2xl p-5 shadow-sm">' +
    '<div class="flex flex-wrap items-center justify-between gap-3 mb-4">' +
    '<div><h4 class="font-bold text-base text-slate-900">Visited Blogger Pages List (' + analytics.pages.length + ' pages)</h4>' +
    '<p class="text-xs text-slate-500">Live record of Blogger pages visited with URL, district, country, and device breakdown.</p></div>' +
    '<div class="flex flex-wrap items-center gap-2">' +
    '<button type="button" onclick="bloggerVisitSubTab=\'pages\';renderTab()" class="px-3 py-1.5 rounded-xl text-xs font-bold ' + (bloggerVisitSubTab === "pages" ? 'bg-sky-600 text-white' : 'bg-slate-100 text-slate-700') + '">Top Pages (' + filteredPages.length + ')</button>' +
    '<button type="button" onclick="bloggerVisitSubTab=\'recent\';renderTab()" class="px-3 py-1.5 rounded-xl text-xs font-bold ' + (bloggerVisitSubTab === "recent" ? 'bg-sky-600 text-white' : 'bg-slate-100 text-slate-700') + '">Recent Visits (' + filteredRecent.length + ')</button>' +
    (compact ? '<button type="button" onclick="switchTab(\'blogger_visits\')" class="px-3 py-1.5 rounded-xl text-xs font-bold bg-slate-900 text-white">Full Report &rarr;</button>' : '') +
    '</div></div>' +
    '<div class="grid grid-cols-1 md:grid-cols-4 gap-2.5 mb-4">' +
    '<input id="' + inputId + '" type="search" class="input text-xs" placeholder="Search URL, page title, model, Gmail, district..." value="' + esc(bloggerVisitSearch) + '" oninput="onBloggerVisitSearchInput(this.value, \'' + inputId + '\')" />' +
    '<select class="input text-xs" onchange="bloggerVisitDeviceFilter=this.value;renderTab()">' +
    '<option value="ALL"' + (bloggerVisitDeviceFilter === "ALL" ? ' selected' : '') + '>All Devices (Mobile &amp; Desktop)</option>' +
    '<option value="Mobile"' + (bloggerVisitDeviceFilter === "Mobile" ? ' selected' : '') + '>Mobile Only</option>' +
    '<option value="Desktop"' + (bloggerVisitDeviceFilter === "Desktop" ? ' selected' : '') + '>Desktop Only</option></select>' +
    '<select class="input text-xs" onchange="bloggerVisitDistrictFilter=this.value;renderTab()">' + districtOptions + '</select>' +
    '<div class="flex gap-2"><select class="input text-xs flex-1" onchange="bloggerVisitCountryFilter=this.value;renderTab()">' + countryOptions + '</select>' +
    (hasFilters ? '<button type="button" onclick="resetBloggerVisitFilters()" class="px-3 py-2 rounded-xl bg-slate-100 text-slate-700 text-xs font-bold whitespace-nowrap">Reset</button>' : '') +
    '</div></div>' +
    (bloggerVisitSubTab === "recent" ? recentTable : pagesTable) +
    '</div>';
}

function renderBloggerVisitsPage() {
  const analytics = collectWebVisitorAnalytics();
  const kpis = [
    ["Live Online", Math.max(analytics.onlineCount, 0), "Active on Blogger", "text-emerald-700"],
    ["Today Visits", analytics.todayCount, "BD Date Counter", "text-sky-700"],
    ["This Month", analytics.monthCount, "Monthly Visitors", "text-indigo-700"],
    ["All-Time Visits", analytics.allTimeCount, "Total Web Sessions", "text-slate-900"],
    ["Mobile Views", analytics.mobileViews, "Smartphone & Tablet", "text-sky-700"],
    ["Desktop Views", analytics.desktopViews, "PC & Laptop", "text-teal-700"]
  ];
  return '<div class="space-y-5">' +
    '<div class="rounded-2xl bg-gradient-to-r from-slate-900 to-sky-800 text-white p-5 flex flex-wrap items-center justify-between gap-3">' +
    '<div><h3 class="text-lg font-bold">Blogger Page Visits &amp; Device Analytics</h3>' +
    '<p class="text-xs text-sky-100 mt-1">Visited devices (Phone Model, Phone Name, Gmail), visited pages, District-wise &amp; Country-wise traffic.</p></div>' +
    '<div class="flex flex-wrap gap-2">' +
    '<button type="button" onclick="refreshBloggerVisitAnalytics()" class="px-3.5 py-2 rounded-xl bg-white text-slate-900 text-xs font-bold hover:bg-sky-50">Refresh Live Data</button>' +
    (isSuperAdmin() ? '<button type="button" onclick="clearBloggerVisitAnalytics()" class="px-3.5 py-2 rounded-xl bg-rose-600 text-white text-xs font-bold hover:bg-rose-700">Clear Visit Logs</button>' : '') +
    '</div></div>' +
    '<div class="grid grid-cols-2 md:grid-cols-3 lg:grid-cols-6 gap-3">' + kpis.map(k =>
      '<div class="bg-white border border-slate-200 rounded-2xl p-4 shadow-sm">' +
      '<div class="text-[11px] font-semibold text-slate-500">' + k[0] + '</div>' +
      '<div class="text-2xl font-extrabold mt-1 ' + k[3] + '">' + Number(k[1] || 0).toLocaleString() + '</div>' +
      '<div class="text-[10px] text-slate-400 mt-0.5">' + k[2] + '</div></div>'
    ).join("") + '</div>' +
    renderWebVisitorBreakdownCards(analytics, false) +
    renderVisitedDevicesSection(analytics, { compact: false }) +
    renderVisitedBloggerPagesSection(analytics, { compact: false }) +
    '</div>';
}

function renderDashboard() {
  const doctors = Object.keys(dbState.doctors || {}).length;
  const chambers = Object.keys(dbState.chambers || {}).length;
  const hospitals = Object.keys(dbState.hospitals || {}).length;
  const diagnostics = Object.keys(dbState.diagnostic_centers || {}).length;
  const specialties = Object.keys(dbState.specialties || {}).length;
  const cards = [
    ["Doctors",doctors,"doctors"],["Chambers & Schedules",chambers,"chambers"],
    ["Hospitals",hospitals,"hospitals"],["Diagnostic Centers",diagnostics,"diagnostics"],
    ["Specialties",specialties,"specialties"]
  ];
  const analytics = collectWebVisitorAnalytics();
  return '<div class="space-y-5"><div class="rounded-2xl bg-gradient-to-r from-slate-900 to-sky-800 text-white p-6 flex flex-wrap items-center justify-between gap-3">' +
    '<div><h3 class="text-xl font-bold">Doctor List BD — Admin Dashboard</h3><p class="text-sm text-sky-100 mt-1">Directory, Blogger traffic analytics, visited devices &amp; user management overview.</p></div>' +
    '<div class="flex flex-wrap gap-2">' +
    '<button type="button" onclick="refreshBloggerVisitAnalytics()" class="px-3.5 py-2 rounded-xl bg-white/15 hover:bg-white/25 text-white text-xs font-bold">Refresh Analytics</button>' +
    '<button type="button" onclick="switchTab(\'blogger_visits\')" class="px-3.5 py-2 rounded-xl bg-white text-slate-900 text-xs font-bold">Blogger Page Visits</button></div></div>' +
    '<div class="grid grid-cols-2 lg:grid-cols-5 gap-3">' + cards.map(c =>
      '<button type="button" onclick="switchTab(\'' + c[2] + '\')" class="text-left bg-white border border-slate-200 rounded-2xl p-4 shadow-sm hover:border-sky-300">' +
      '<div class="text-xs text-slate-500">' + c[0] + '</div><div class="text-2xl font-extrabold text-slate-900 mt-1">' + c[1].toLocaleString() + '</div></button>'
    ).join("") + '</div>' +
    '<div class="grid grid-cols-2 md:grid-cols-4 gap-3">' +
    '<div class="bg-white border border-slate-200 rounded-2xl p-4 shadow-sm"><div class="text-xs text-slate-500">Blogger Online Now</div><div class="text-2xl font-extrabold text-emerald-700 mt-1">' + analytics.onlineCount.toLocaleString() + '</div></div>' +
    '<div class="bg-white border border-slate-200 rounded-2xl p-4 shadow-sm"><div class="text-xs text-slate-500">Blogger Today Visits</div><div class="text-2xl font-extrabold text-sky-700 mt-1">' + analytics.todayCount.toLocaleString() + '</div></div>' +
    '<div class="bg-white border border-slate-200 rounded-2xl p-4 shadow-sm"><div class="text-xs text-slate-500">Blogger Month Visits</div><div class="text-2xl font-extrabold text-indigo-700 mt-1">' + analytics.monthCount.toLocaleString() + '</div></div>' +
    '<div class="bg-white border border-slate-200 rounded-2xl p-4 shadow-sm"><div class="text-xs text-slate-500">Blogger All-Time Visits</div><div class="text-2xl font-extrabold text-slate-900 mt-1">' + analytics.allTimeCount.toLocaleString() + '</div></div>' +
    '</div>' +
    renderWebVisitorBreakdownCards(analytics, true) +
    renderVisitedDevicesSection(analytics, { compact: true }) +
    renderVisitedBloggerPagesSection(analytics, { compact: true }) +
    '<div class="flex flex-wrap gap-2">' +
    '<button type="button" onclick="switchTab(\'ad_dashboard\')" class="px-4 py-2 rounded-xl bg-sky-600 text-white text-xs font-bold">Advertisement Dashboard</button>' +
    '<button type="button" onclick="switchTab(\'audit_logs\')" class="px-4 py-2 rounded-xl bg-slate-800 text-white text-xs font-bold">Audit Logs</button></div></div>';
}
let visitorSearchText = "";
function renderVisitorsUsers() {
  const users = rootState.users || {}, visitors = rootState.visitors || {}, merged = new Map();
  for (const [id,u] of Object.entries(users)) merged.set(id,{...(u||{}),uid:(u&&u.uid)||id});
  for (const [id,v] of Object.entries(visitors)) merged.set(id,{...(merged.get(id)||{}),...(v||{}),uid:(v&&v.uid)||id});
  const q = visitorSearchText.trim().toLowerCase();
  const rows = Array.from(merged.values()).filter(u => [u.uid,u.name,u.email,u.phone,u.role,u.status].some(v => String(v||"").toLowerCase().includes(q)))
    .sort((a,b) => Number(b.lastLoginAt||b.updatedAt||b.createdAt||0)-Number(a.lastLoginAt||a.updatedAt||a.createdAt||0));
  const editU = editing.visitorUser || null;
  return '<div class="space-y-5">' +
    '<div class="bg-white p-5 rounded-2xl border border-slate-200 shadow-sm">' +
    '<h3 class="font-bold text-base mb-3">' + (editU ? "Edit Visitor / User" : "Add Visitor / User") + '</h3>' +
    '<form onsubmit="submitVisitorUser(event)" class="grid grid-cols-1 md:grid-cols-3 gap-3">' +
    '<input type="hidden" id="vu_uid" value="' + esc(editU && editU.uid || "") + '" />' +
    '<input id="vu_name" required class="input" placeholder="Full Name *" value="' + esc(editU && editU.name || "") + '" />' +
    '<input id="vu_email" type="email" class="input" placeholder="Email Address" value="' + esc(editU && editU.email || "") + '" />' +
    '<input id="vu_phone" class="input" placeholder="Mobile Number" value="' + esc(editU && editU.phone || "") + '" />' +
    '<select id="vu_role" class="input">' +
    '<option value="visitor" ' + (!editU || editU.role==="visitor" ? "selected" : "") + '>Visitor</option>' +
    '<option value="user" ' + (editU && editU.role==="user" ? "selected" : "") + '>User</option>' +
    '<option value="advertiser" ' + (editU && editU.role==="advertiser" ? "selected" : "") + '>Advertiser</option>' +
    '</select>' +
    '<select id="vu_status" class="input">' +
    '<option value="ACTIVE" ' + (!editU || editU.status==="ACTIVE" ? "selected" : "") + '>ACTIVE</option>' +
    '<option value="INACTIVE" ' + (editU && editU.status==="INACTIVE" ? "selected" : "") + '>INACTIVE</option>' +
    '</select>' +
    '<div class="flex gap-2">' +
    '<button type="submit" class="flex-1 py-2.5 px-4 rounded-xl bg-sky-600 text-white text-xs font-bold">' + (editU ? "Update User" : "Add User") + '</button>' +
    (editU ? '<button type="button" onclick="editing={};renderTab()" class="px-3 py-2.5 rounded-xl bg-slate-100 text-xs font-semibold">Cancel</button>' : '') +
    '</div></form></div>' +
    '<div class="bg-white p-5 rounded-2xl border border-slate-200 shadow-sm">' +
    '<div class="flex flex-wrap items-center justify-between gap-3 mb-4"><div><h3 class="font-bold text-base">Visitors &amp; Users (' + rows.length + ')</h3>' +
    '<p class="text-xs text-slate-500">Add, edit, or delete visitor/user records stored in Firebase.</p></div>' +
    '<input class="input max-w-xs" placeholder="Search name, email, phone or UID" value="' + esc(visitorSearchText) + '" oninput="visitorSearchText=this.value;renderTab()" /></div>' +
    (rows.length ? '<div class="overflow-x-auto"><table class="w-full text-xs text-left"><thead><tr class="bg-slate-50 text-slate-600"><th class="p-3">User</th><th class="p-3">Email / Phone</th><th class="p-3">Role</th><th class="p-3">Status</th><th class="p-3">Created</th><th class="p-3">Actions</th></tr></thead><tbody>' +
      rows.map(u => '<tr class="border-t border-slate-100"><td class="p-3"><div class="font-bold">' + esc(u.name||"—") + '</div><div class="text-[10px] text-slate-400 font-mono">' + esc(u.uid) + '</div></td>' +
      '<td class="p-3"><div>' + esc(u.email||"—") + '</div><div class="text-[10px] text-slate-400">' + esc(u.phone||"") + '</div></td>' +
      '<td class="p-3">' + esc(u.role||"visitor") + '</td><td class="p-3">' + statusBadgeHtml(u.status||"ACTIVE") +
      '</td><td class="p-3 whitespace-nowrap">' + formatDateOnly(u.createdAt) + '</td>' +
      '<td class="p-3 whitespace-nowrap space-x-1">' +
      '<button type="button" onclick="editVisitorUser(\'' + esc(u.uid) + '\')" class="px-2.5 py-1 rounded-lg bg-sky-50 text-sky-700 font-semibold">Edit</button>' +
      '<button type="button" onclick="deleteVisitorUser(\'' + esc(u.uid) + '\')" class="px-2.5 py-1 rounded-lg bg-rose-50 text-rose-700 font-semibold">Delete</button>' +
      '</td></tr>').join("") +
      '</tbody></table></div>' : '<div class="text-center py-10 text-xs text-slate-400">No visitor accounts found.</div>') + '</div></div>';
}
async function submitVisitorUser(e) {
  e.preventDefault();
  const id = (document.getElementById("vu_uid")?.value || "").trim() || uid("usr");
  const existing = (rootState.visitors && rootState.visitors[id]) || (rootState.users && rootState.users[id]) || {};
  const now = Date.now();
  const payload = {
    ...existing,
    uid: id,
    name: document.getElementById("vu_name").value.trim(),
    email: document.getElementById("vu_email").value.trim(),
    phone: document.getElementById("vu_phone").value.trim(),
    role: document.getElementById("vu_role").value || "visitor",
    status: document.getElementById("vu_status").value || "ACTIVE",
    createdAt: existing.createdAt || now,
    updatedAt: now
  };
  await fetch(RTDB_ROOT + "/visitors/" + id + ".json", { method: "PUT", headers: {"Content-Type":"application/json"}, body: JSON.stringify(payload) });
  await fetch(RTDB_ROOT + "/users/" + id + ".json", { method: "PUT", headers: {"Content-Type":"application/json"}, body: JSON.stringify(payload) });
  if (!rootState.visitors) rootState.visitors = {};
  if (!rootState.users) rootState.users = {};
  rootState.visitors[id] = payload;
  rootState.users[id] = payload;
  editing = {};
  await writeAuditLog("SAVE_VISITOR_USER", "USER", id, "Saved user " + payload.name);
  toast("User saved!");
  renderTab();
}
function editVisitorUser(uidKey) {
  const merged = { ...((rootState.users || {})[uidKey] || {}), ...((rootState.visitors || {})[uidKey] || {}), uid: uidKey };
  editing = { visitorUser: merged };
  renderTab();
  window.scrollTo({ top: 0, behavior: "smooth" });
}
async function deleteVisitorUser(uidKey) {
  if (!confirm("Delete user account " + uidKey + "?")) return;
  await fetch(RTDB_ROOT + "/visitors/" + uidKey + ".json", { method: "DELETE" });
  await fetch(RTDB_ROOT + "/users/" + uidKey + ".json", { method: "DELETE" });
  if (rootState.visitors) delete rootState.visitors[uidKey];
  if (rootState.users) delete rootState.users[uidKey];
  await writeAuditLog("DELETE_VISITOR_USER", "USER", uidKey, "Deleted user " + uidKey);
  toast("User deleted!");
  renderTab();
}
function renderSubAdmins() {
  if (!isSuperAdmin()) return '<div class="p-6 rounded-2xl bg-rose-50 text-rose-700 text-sm font-bold">Only Super Admin can manage Sub Admins.</div>';
  const records = Object.entries(dbState.subAdmins || {}).map(([id,s]) => ({id,...s})).sort((a,b)=>Number(b.createdAt||0)-Number(a.createdAt||0));
  const edit = editing.subAdmin || null, perms = edit && edit.permissions || {};
  return '<div class="grid grid-cols-1 xl:grid-cols-12 gap-5"><div class="xl:col-span-5 bg-white p-5 rounded-2xl border border-slate-200">' +
    '<h3 class="font-bold mb-3">' + (edit ? "Edit Sub Admin" : "Create Sub Admin") + '</h3><form onsubmit="submitSubAdmin(event)" class="space-y-3">' +
    '<input type="hidden" id="sa_id" value="' + esc(edit && edit.id || "") + '"/>' +
    '<input id="sa_name" required class="input" placeholder="Full Name" value="' + esc(edit && edit.name || "") + '"/>' +
    '<input id="sa_email" required type="email" class="input" placeholder="Email / Login ID" value="' + esc(edit && edit.email || "") + '"/>' +
    '<input id="sa_phone" class="input" placeholder="Phone (optional)" value="' + esc(edit && edit.phone || "") + '"/>' +
    '<input id="sa_pass" type="password" class="input" minlength="8" ' + (edit ? "" : "required") + ' placeholder="' + (edit ? "New password (leave blank to keep)" : "Password (minimum 8 characters)") + '"/>' +
    '<select id="sa_status" class="input"><option value="ACTIVE" ' + (!edit || edit.status==="ACTIVE" ? "selected" : "") + '>ACTIVE</option><option value="INACTIVE" ' + (edit && edit.status==="INACTIVE" ? "selected" : "") + '>INACTIVE</option></select>' +
    '<div class="border rounded-xl p-3"><div class="flex justify-between text-xs font-bold mb-2"><span>Permissions</span><span><button type="button" onclick="toggleAllSubAdminPerms(true)">Select All</button> / <button type="button" onclick="toggleAllSubAdminPerms(false)">Clear</button></span></div>' +
    '<div class="grid grid-cols-1 sm:grid-cols-2 gap-2">' + SUB_ADMIN_PERMISSIONS.map(p =>
      '<label class="text-xs flex gap-2 items-center"><input type="checkbox" name="sa_perm_cb" value="' + p.key + '" ' + (perms[p.key] ? "checked" : "") + '/>' + esc(p.label) + '</label>'
    ).join("") + '</div></div><button class="w-full py-2.5 rounded-xl bg-sky-600 text-white text-xs font-bold" type="submit">' +
    (edit ? "Update Sub Admin" : "Create Sub Admin") + '</button>' +
    (edit ? '<button type="button" onclick="editing={};renderTab()" class="w-full text-xs text-slate-500">Cancel</button>' : '') +
    '</form></div><div class="xl:col-span-7 bg-white p-5 rounded-2xl border border-slate-200"><h3 class="font-bold mb-3">Sub Admin Accounts (' + records.length + ')</h3>' +
    (records.length ? '<div class="space-y-3">' + records.map(s => '<div class="border rounded-xl p-3"><div class="flex justify-between gap-2"><div><b>' + esc(s.name) + '</b> ' + statusBadgeHtml(s.status||"ACTIVE") +
      '<div class="text-xs text-slate-500">' + esc(s.email) + ' ' + esc(s.phone||"") + '</div><div class="text-[10px] text-slate-400">Created ' + formatDateOnly(s.createdAt) + '</div></div>' +
      '<div class="flex gap-1"><button onclick="editSubAdmin(\'' + esc(s.id) + '\')" class="text-xs text-sky-700">Edit</button><button onclick="toggleSubAdminStatus(\'' + esc(s.id) + '\')" class="text-xs text-amber-700">Toggle</button><button onclick="deleteSubAdmin(\'' + esc(s.id) + '\')" class="text-xs text-rose-700">Delete</button></div></div>' +
      '<div class="text-[10px] text-slate-500 mt-2">' + SUB_ADMIN_PERMISSIONS.filter(p=>s.permissions&&s.permissions[p.key]).map(p=>esc(p.label)).join(" • ") + '</div></div>').join("") + '</div>' :
      '<p class="text-xs text-slate-400 py-8 text-center">No Sub Admin accounts yet.</p>') + '</div></div>';
}
function toggleAllSubAdminPerms(checked) {
  document.querySelectorAll('input[name="sa_perm_cb"]').forEach(cb => cb.checked = checked);
}
async function submitSubAdmin(e) {
  e.preventDefault();
  if (!isSuperAdmin()) return alert("Only Super Admin can manage Sub Admins.");
  const id = document.getElementById("sa_id").value || uid("sub");
  const old = dbState.subAdmins && dbState.subAdmins[id] || null;
  const name = document.getElementById("sa_name").value.trim(), email = document.getElementById("sa_email").value.trim();
  const phone = document.getElementById("sa_phone").value.trim(), pass = document.getElementById("sa_pass").value;
  const status = document.getElementById("sa_status").value || "ACTIVE";
  if (!name || !email) return alert("Name and email are required.");
  if ((!old && pass.length < 8) || (pass && pass.length < 8)) return alert("Password must be at least 8 characters.");
  let salt = old && old.salt || "", passwordHash = old && old.passwordHash || "";
  if (pass) { salt = generateSaltHex(16); passwordHash = await hashCredential(pass,salt); }
  const permissions = {};
  SUB_ADMIN_PERMISSIONS.forEach(p => permissions[p.key] = false);
  document.querySelectorAll('input[name="sa_perm_cb"]:checked').forEach(cb => permissions[cb.value] = true);
  const payload = {id,name,email,loginId:email.toLowerCase(),phone,role:"SUB_ADMIN",status,salt,passwordHash,permissions,...getAuditActorMeta(old)};
  editing = {};
  await saveNode("subAdmins",id,payload);
  await writeAuditLog("SAVE_SUB_ADMIN","SUB_ADMIN",id,"Saved Sub Admin " + name);
}
function editSubAdmin(id) {
  const s = dbState.subAdmins && dbState.subAdmins[id]; if (!s) return;
  editing = {subAdmin:{id,...s}}; renderTab();
}
async function toggleSubAdminStatus(id) {
  if (!isSuperAdmin()) return;
  const s = dbState.subAdmins && dbState.subAdmins[id]; if (!s) return;
  const status = String(s.status||"ACTIVE").toUpperCase()==="ACTIVE" ? "INACTIVE" : "ACTIVE";
  await saveNode("subAdmins",id,{...s,status,updatedAt:Date.now()});
  await writeAuditLog("TOGGLE_SUB_ADMIN","SUB_ADMIN",id,"Set " + s.name + " to " + status);
}
async function deleteSubAdmin(id) {
  if (!isSuperAdmin()) return;
  const s = dbState.subAdmins && dbState.subAdmins[id];
  if (!confirm('Delete Sub Admin "' + (s && s.name || id) + '"?')) return;
  await deleteNode("subAdmins",id);
  await writeAuditLog("DELETE_SUB_ADMIN","SUB_ADMIN",id,"Deleted Sub Admin " + (s && s.name || id));
}
