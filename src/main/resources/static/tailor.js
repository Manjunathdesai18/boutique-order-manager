/* Airaa tailor (karigar) portal — ROLE_TAILOR only. */
let currentFilter = "active";

function $(id) { return document.getElementById(id); }
function esc(s) { return String(s ?? "").replace(/[&<>"']/g, c => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c])); }
function money(n) { return "₹" + Number(n || 0).toLocaleString("en-IN", { maximumFractionDigits: 2 }); }

async function api(path, options = {}) {
    const res = await fetch(path, { headers: { "Content-Type": "application/json" }, ...options });
    const text = await res.text(); let data = null;
    try { data = text ? JSON.parse(text) : null; } catch {}
    if (!res.ok) { const e = new Error(data?.message || `Request failed (${res.status})`); e.status = res.status; throw e; }
    return data;
}

const MEAS = [["Bust","bust"],["Waist","waist"],["Hip","hip"],["Shoulder","shoulder"],["Sleeve","sleeveLength"],["Armhole","armhole"],["Blouse","blouseLength"],["Kurti","kurtiLength"],["Front neck","frontNeckDepth"],["Back neck","backNeckDepth"],["Apex","apexPoint"],["Blouse waist","blouseWaist"],["Waist–knee","waistToKnee"],["Salwar","salwarLength"],["Palazzo","palazzoLength"],["Bottom round","bottomRound"],["Lehenga","lehengaLength"]];

function measurementBlock(m) {
    if (!m) return `<p class="muted small">No measurement snapshot.</p>`;
    const present = MEAS.filter(([, k]) => m[k] != null);
    if (!present.length) return `<p class="muted small">No measurements recorded.</p>`;
    return `<div class="meas-grid">${present.map(([l, k]) => `<div><b style="font-size:11px;color:var(--muted)">${l}</b>${m[k]}"</div>`).join("")}</div>${m.notes ? `<p class="small muted">Notes: ${esc(m.notes)}</p>` : ""}`;
}

function assignmentCard(a) {
    const nextButtons = [];
    if (a.status === "RECEIVED") nextButtons.push(["CUTTING", "Start Cutting"]);
    if (a.status === "CUTTING") nextButtons.push(["STITCHING", "Start Stitching"], ["READY", "Mark Ready"]);
    if (a.status === "STITCHING") nextButtons.push(["READY", "Mark Ready"]);
    return `
    <div class="card" data-item="${a.itemId}">
        <div style="display:flex;justify-content:space-between;gap:10px;flex-wrap:wrap;align-items:center">
            <h3>${esc(a.garmentType)} <span class="muted small">×${a.quantity}</span></h3><span class="status-pill">${esc(a.status)}</span>
        </div>
        <div class="kv">
            <div><b>Order</b>${esc(a.orderNumber || "—")}</div>
            <div><b>Customer</b>${esc(a.customerName || "—")}</div>
            <div><b>Order date</b>${esc(a.orderDate || "—")}</div>
            <div><b>Trial / fitting</b>${esc(a.trialDate || "—")}</div>
            <div><b>Delivery</b>${esc(a.deliveryDate || "—")}${a.overdue ? ' <span style="color:var(--danger)">overdue</span>' : ""}</div>
            <div><b>Piece-rate wage</b>${money(a.wageTotal)}</div>
        </div>
        ${a.designNotes ? `<p class="small"><b>Design notes:</b> ${esc(a.designNotes)}</p>` : ""}
        ${a.fabricDetails ? `<p class="small"><b>Fabric:</b> ${esc(a.fabricDetails)}</p>` : ""}

        <h4 style="margin:14px 0 6px;font-size:13px">Measurement snapshot (frozen for this order)</h4>
        ${measurementBlock(a.measurementSnapshot)}

        ${a.photos && a.photos.length ? `<h4 style="margin:14px 0 6px;font-size:13px">Design reference photos</h4><div class="photo-strip">${a.photos.map(p => `<img src="${esc(p.url)}" alt="${esc(p.caption || "")}" title="${esc(p.caption || "")}" onclick="window.open('${esc(p.url)}','_blank')">`).join("")}</div>` : ""}

        ${nextButtons.length ? `<div style="margin-top:14px;display:flex;gap:8px;flex-wrap:wrap">${nextButtons.map(([s, label]) => `<button class="btn btn-dark" data-set-status="${s}" data-item="${a.itemId}">${label}</button>`).join("")}</div>` : `<p class="muted small" style="margin-top:12px">Completed${a.completedAt ? " · " + esc(a.completedAt.replace("T", " ").slice(0, 16)) : ""}</p>`}
    </div>`;
}

async function loadAssignments() {
    try {
        const list = await api(`/api/tailor/assignments?filter=${currentFilter}`);
        const el = $("assignments");
        el.innerHTML = list.length ? list.map(assignmentCard).join("") : `<div class="card muted">No assignments in this view.</div>`;
        el.querySelectorAll("[data-set-status]").forEach(b => b.addEventListener("click", () => setStatus(b.dataset.item, b.dataset.setStatus)));
    } catch (e) { $("assignments").innerHTML = `<div class="card" style="color:var(--danger)">${esc(e.message)}</div>`; }
}

async function setStatus(itemId, status) {
    try { await api(`/api/tailor/items/${itemId}/status`, { method: "PATCH", body: JSON.stringify({ status }) }); await loadAssignments(); await loadEarnings(); }
    catch (e) { alert(e.message); }
}

async function loadEarnings() {
    try {
        const e = await api("/api/tailor/earnings");
        const capPct = e.dailyCapacity > 0 ? Math.min(100, Math.round(100 * e.capacityUsedToday / e.dailyCapacity)) : 0;
        $("kpis").innerHTML = `
            <div class="kpi"><div class="num">${e.activeCount}</div><div class="lbl">Active pieces</div></div>
            <div class="kpi"><div class="num">${e.dueTodayCount}</div><div class="lbl">Due today</div></div>
            <div class="kpi"><div class="num">${e.completedCount}</div><div class="lbl">Completed</div></div>
            <div class="kpi"><div class="num">${money(e.earnedToday)}</div><div class="lbl">Earned today</div></div>
            <div class="kpi"><div class="num">${money(e.earnedThisWeek)}</div><div class="lbl">This week</div></div>
            <div class="kpi"><div class="num">${money(e.earnedThisMonth)}</div><div class="lbl">This month</div></div>
            <div class="kpi"><div class="num">${money(e.totalEarned)}</div><div class="lbl">Total earned</div></div>
            <div class="kpi"><div class="num">${money(e.pendingWages)}</div><div class="lbl">Pending wages</div></div>
            <div class="kpi"><div class="num">${e.capacityUsedToday}/${e.dailyCapacity}</div><div class="lbl">Capacity today</div><div class="capacity"><span style="width:${capPct}%"></span></div></div>`;
        $("profile-line").textContent = `${e.tailorName} · piece-rate ${money(e.defaultPieceRate)}/piece · capacity ${e.dailyCapacity}/day`;
    } catch {}
}

async function init() {
    let me = null;
    try { me = await api("/api/auth/me"); } catch {}
    if (!me || !me.authenticated || me.role !== "TAILOR") { $("gate").classList.remove("hidden"); return; }
    $("portal").classList.remove("hidden");
    $("welcome").textContent = `Welcome, ${me.fullName || me.username}`;
    document.querySelectorAll(".tabs .pill").forEach(p => p.addEventListener("click", () => {
        currentFilter = p.dataset.filter;
        document.querySelectorAll(".tabs .pill").forEach(x => x.classList.toggle("active", x === p));
        loadAssignments();
    }));
    $("logout-btn").addEventListener("click", async () => { await api("/api/auth/logout", { method: "POST" }); location.href = "/"; });
    await loadEarnings();
    await loadAssignments();
}

document.addEventListener("DOMContentLoaded", init);
