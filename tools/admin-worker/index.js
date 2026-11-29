const KEY = typeof ADMIN_KEY !== "undefined" ? ADMIN_KEY : "";
const WINDOW = 40;
const EV_LABEL = {
  app_open: "打开应用", activation_open: "打开激活页", activate_try: "尝试激活",
  activate_ok: "激活成功", activate_denied: "激活被拒", activate_offline: "激活核验失败",
  activate: "激活", agreement_accept: "同意协议", agreement_accepted: "已同意",
  agreement_declined: "拒绝协议", agreement_revoke: "撤回同意", agreement_revoked: "已撤回",
  open_agreement: "阅读协议", slim_done: "瘦身完成", slim_failed: "瘦身失败",
  restore_done: "还原完成", restore_failed: "还原失败", purge_done: "清空暂存区",
  purge_failed: "清空失败", launch_check_ok: "启动核验通过", launch_check_revoked: "启动核验被撤",
  launch_check_offline: "启动核验离线", launch_check_local_test: "本地测试"
};
const esc = (s) => String(s == null ? "" : s).replace(/[&<>"']/g, c => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c]));

async function listKeys() {
  const names = [];
  let cursor;
  for (let i = 0; i < 1; i++) {
    const res = await EVENTS.list({ prefix: "ev:", limit: 1000, cursor });
    for (const k of res.keys) names.push(k.name);
    if (res.list_complete) break;
    cursor = res.cursor;
  }
  return names.sort();
}

async function readValues(names) {
  const out = [];
  for (let i = 0; i < names.length; i += 25) {
    const chunk = names.slice(i, i + 25);
    const got = await Promise.all(chunk.map(async (n) => {
      try { const raw = await EVENTS.get(n); return raw ? { key: n, ...JSON.parse(raw) } : null; } catch (e) { return null; }
    }));
    for (const g of got) if (g && typeof g === "object") out.push(g);
  }
  return out;
}

function fmtTs(v, key) {
  if (v.ts) return String(v.ts).replace("T", " ").slice(0, 19);
  const m = key.match(/^ev:(\d{4})(\d{2})(\d{2})(\d{2})(\d{2})/);
  return m ? `${m[1]}-${m[2]}-${m[3]} ${m[4]}:${m[5]}` : key;
}

function hhmmNow() {
  return new Date(Date.now() + 8 * 3600 * 1000).toISOString().replace("T", " ").slice(0, 19);
}

function within24(key) {
  const m = key.match(/^ev:(\d{4})(\d{2})(\d{2})(\d{2})(\d{2})/);
  if (!m) return false;
  const t = Date.parse(`${m[1]}-${m[2]}-${m[3]}T${m[4]}:${m[5]}:00+08:00`);
  return Number.isFinite(t) && Date.now() - 86400000 <= t;
}

function render(app, names, rows) {
  const total = names.length;
  const last24 = names.filter(within24).length;
  const recent = names.slice(-WINDOW).reverse();
  const sessions = new Map();
  for (const r of rows) {
    const s = r.session || r.key.slice(3, 11);
    const cur = sessions.get(s) || { session: s, first: r, last: r, count: 0, device: r.device, version: r.versionName, name: r.coolapkName || r.coolapkUid || "", androidId: r.androidId || "", model: r.model || "" };
    cur.count++;
    if (r.key < cur.first.key) cur.first = r;
    if (r.key >= cur.last.key) { cur.last = r; cur.device = r.device || cur.device; cur.version = r.versionName || cur.version; cur.name = r.coolapkName || r.coolapkUid || cur.name; cur.model = r.model || cur.model; }
    sessions.set(s, cur);
  }
  const list = [...sessions.values()].sort((a, b) => a.last.key < b.last.key ? 1 : -1);
  const devices = new Set(list.map(s => s.androidId || s.device));
  const versions = {};
  for (const r of rows) { const v = r.versionName || "?"; versions[v] = (versions[v] || 0) + 1; }
  const versionStr = Object.entries(versions).sort((a, b) => b[1] - a[1]).map(([v, c]) => `${esc(v)} <span class="muted">×${c}</span>`).join(" · ") || "—";
  const events = {};
  for (const r of rows) { const e = r.event || "?"; events[e] = (events[e] || 0) + 1; }
  const evStr = Object.entries(events).sort((a, b) => b[1] - a[1]).map(([e, c]) => `${esc(EV_LABEL[e] || e)} <span class="muted">×${c}</span>`).join(" · ") || "—";
  const sessRows = list.slice(0, 60).map(s => `<tr><td><b>${esc(fmtTs(s.last, s.last.key))}</b><div class="muted">${esc(s.device || "-")}${s.model && !String(s.device || "").includes(s.model) ? " · " + esc(s.model) : ""}</div></td>
    <td>${esc(s.version || "-")}<div class="muted">${esc(s.name || "未填")}</div></td>
    <td>${esc(EV_LABEL[s.last.event] || s.last.event || "-")}<div class="muted">共 ${s.count} 条</div></td></tr>`).join("");
  const evRows = rows.slice(-60).reverse().map(r => `<tr><td class="muted">${esc(fmtTs(r, r.key))}</td><td>${esc(EV_LABEL[r.event] || r.event || "-")}</td>
    <td class="muted">${esc(r.versionName || "-")} · ${esc(r.session || "")}</td></tr>`).join("");
  const tabs = [["all", "全部"], ["DemuLightAlbum", "Demu轻册"], ["ghost", "Demu提权"]].map(([k, label]) => {
    const on = (k === "all" && !app) || k === app;
    return `<a class="tab${on ? " on" : ""}" href="?k=${KEY}&app=${k}">${label}</a>`;
  }).join("");
  return `<!doctype html><html lang="zh-CN"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1,viewport-fit=cover"><meta name="robots" content="noindex">
<title>Demu轻册 · 后台</title><style>
*{box-sizing:border-box;-webkit-tap-highlight-color:transparent}
:root{--bg:#f4f5f8;--card:#fff;--text:#111114;--sub:#6b6b74;--line:#ebebf0;--blue:#3482ff}
@media(prefers-color-scheme:dark){:root{--bg:#0f0f12;--card:#1a1a1f;--text:#f2f2f5;--sub:#9b9ba6;--line:#2a2a33;--blue:#4a8dff}}
body{margin:0;background:var(--bg);color:var(--text);font-family:-apple-system,BlinkMacSystemFont,"PingFang SC","MiSans",Roboto,sans-serif;padding:0 16px 40px;line-height:1.5}
.wrap{max-width:720px;margin:0 auto}
h1{font-size:30px;font-weight:800;margin:34px 0 4px;letter-spacing:-.5px}
.sub{color:var(--sub);font-size:13px;margin-bottom:18px}
.tabs{display:flex;gap:8px;margin:0 0 14px}
.tab{flex:1;text-align:center;padding:10px 0;border-radius:14px;background:var(--card);color:var(--sub);text-decoration:none;font-size:14px}
.tab.on{background:var(--blue);color:#fff;font-weight:600}
.card{background:var(--card);border-radius:22px;padding:18px;margin:12px 0;box-shadow:0 2px 12px rgba(17,17,20,.05)}
.grid{display:grid;grid-template-columns:repeat(2,1fr);gap:12px}
.kpi{padding:14px;border-radius:16px;background:rgba(52,130,255,.08)}
.kpi b{display:block;font-size:26px;font-weight:800;letter-spacing:-.5px}
.kpi span{font-size:12px;color:var(--sub)}
h2{font-size:16px;margin:0 0 10px;font-weight:700}
table{width:100%;border-collapse:collapse;font-size:13px}
td{padding:9px 0;border-bottom:1px solid var(--line);vertical-align:top}
tr:last-child td{border-bottom:0}
.muted{color:var(--sub);font-size:12px;font-weight:400}
.note{font-size:12px;color:var(--sub);margin-top:8px;line-height:1.7}
</style></head><body><div class="wrap">
<h1>Demu轻册 · 后台</h1><div class="sub">直读 Cloudflare KV · 刷新即最新 · ${esc(hhmmNow())}（北京时间）</div>
<div class="tabs">${tabs}</div>
<div class="card"><div class="grid">
<div class="kpi"><b>${devices.size}</b><span>设备数（近 ${Math.min(WINDOW, total)} 条内）</span></div>
<div class="kpi"><b>${list.length}</b><span>使用会话（同上）</span></div>
<div class="kpi"><b>${last24}</b><span>近 24 小时事件</span></div>
<div class="kpi"><b>${total}</b><span>窗口内事件</span></div>
</div><div class="note">版本分布（近 ${Math.min(WINDOW, total)} 条）：${versionStr}<br>动作分布：${evStr}</div></div>
<div class="card"><h2>最近会话</h2><table>${sessRows || '<tr><td class="muted">暂无记录</td></tr>'}</table></div>
<div class="card"><h2>最近事件</h2><table>${evRows || '<tr><td class="muted">暂无记录</td></tr>'}</table></div>
<div class="note">数据来自设备即时上报，不做后台采集，仅用于激活核对与使用统计。</div>
</div></body></html>`;
}

addEventListener("fetch", (event) => event.respondWith(handle(event.request).catch(e => new Response("ERR " + (e && e.stack || e), { status: 500, headers: { "content-type": "text/plain;charset=utf-8" } }))));

async function handle(req) {
  const url = new URL(req.url);
  const cookie = (req.headers.get("Cookie") || "").match(/k=([^;]+)/);
  const k = url.searchParams.get("k") || (cookie ? cookie[1] : "");
  if (k !== KEY) {
    return new Response(`<!doctype html><meta name="viewport" content="width=device-width,initial-scale=1"><body style="font-family:-apple-system,sans-serif;padding:40px 20px"><h2>需要口令</h2><form><input name="k" placeholder="访问口令" style="padding:12px;font-size:16px;border-radius:12px;border:1px solid #ddd;width:100%;max-width:320px"><button style="margin-top:12px;padding:12px 20px;font-size:16px;border:0;border-radius:12px;background:#3482ff;color:#fff">进入</button></form></body>`, { status: 401, headers: { "content-type": "text/html;charset=utf-8", "x-robots-tag": "noindex" } });
  }
  if (url.searchParams.get("diag") === "1") {
    const t0 = Date.now();
    const one = await EVENTS.get("user:4112338");
    const ls = await EVENTS.list({ prefix: "ev:", limit: 100 });
    return new Response(JSON.stringify({ ok: true, ms: Date.now() - t0, one: one ? one.slice(0, 80) : null, keys: ls.keys.length, complete: ls.list_complete }), { headers: { "content-type": "application/json" } });
  }
  const all = await listKeys();
  const app = url.searchParams.get("app") || "";
  let names = all;
  let rows = [];
  if (app === "DemuLightAlbum" || app === "ghost") {
    const recentNames = all.slice(-150);
    const vals = await readValues(recentNames);
    rows = app === "DemuLightAlbum" ? vals.filter(r => r.app === "DemuLightAlbum") : vals.filter(r => !r.app);
    const matched = new Set(rows.map(r => r.key));
    names = all.filter(n => matched.has(n)) .length ? recentNames.filter(n => matched.has(n)) : [];
    if (app === "ghost") names = recentNames.filter(n => !vals.find(v => v.key === n && v.app));
    names = app === "DemuLightAlbum" ? recentNames.filter(n => rows.some(r => r.key === n)) : recentNames.filter(n => { const v = vals.find(x => x.key === n); return v ? !v.app : true; });
  } else {
    const recentNames = all.slice(-150);
    rows = await readValues(recentNames);
    names = all;
  }
  if (url.searchParams.get("format") === "json") {
    return Response.json({ ok: true, app: app || "all", events: names.length, recent: rows.slice(-60).reverse() }, { headers: { "x-robots-tag": "noindex" } });
  }
  return new Response(render(app, names, rows), { headers: { "content-type": "text/html;charset=utf-8", "x-robots-tag": "noindex", "cache-control": "no-store", "set-cookie": `k=${KEY}; Path=/; Max-Age=31536000; HttpOnly; SameSite=Lax` } });
}
