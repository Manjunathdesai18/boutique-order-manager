/* Airaa customer portal — ROLE_CUSTOMER only. */
const STAGES = ["RECEIVED", "CUTTING", "STITCHING", "READY", "DELIVERED"];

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

function stepper(status) {
    const idx = STAGES.indexOf(status);
    return `<div class="stepper">${STAGES.map((s, i) => `
        <div class="step ${i < idx ? "done" : ""} ${i === idx ? "current done" : ""}">
            <div class="dot">${i < idx || i === idx ? "✓" : i + 1}</div><div>${s}</div>
        </div>`).join("")}</div>`;
}

function statusPill(s) { return `<span class="status-pill">${esc(s)}</span>`; }

async function loadTailoring() {
    const el = $("tab-tailoring");
    try {
        const data = await api("/api/customer/tailoring-orders?page=0&size=50");
        if (!data.content.length) { el.innerHTML = `<div class="card muted">No tailoring orders yet. <a href="/#track">Track an order</a> or book custom stitching.</div>`; return; }
        el.innerHTML = data.content.map(o => `
            <div class="card">
                <div style="display:flex;justify-content:space-between;gap:10px;flex-wrap:wrap;align-items:center">
                    <h3>${esc(o.orderNumber)}</h3>${statusPill(o.status)}
                </div>
                <div class="kv">
                    <div><b>Garment</b>${esc(o.garmentType)}</div>
                    <div><b>Order date</b>${esc(o.orderDate || "—")}</div>
                    <div><b>Trial / fitting</b>${esc(o.trialDate || "—")}</div>
                    <div><b>Delivery</b>${esc(o.deliveryDate || "—")}</div>
                    <div><b>Total</b>${money(o.totalPrice)}</div>
                    <div><b>Paid</b>${money(o.advancePaid)}</div>
                    <div><b>Balance</b>${money(o.balanceAmount)}</div>
                </div>
                ${stepper(o.status)}
                ${itemsTable(o.items)}
                ${paymentsTable(o.payments)}
                ${upiQrBlock(o)}
                ${measurementBlock(o.measurementSnapshot)}
            </div>`).join("");
    } catch (e) { el.innerHTML = `<div class="card" style="color:var(--danger)">${esc(e.message)}</div>`; }
}

function itemsTable(items) {
    if (!items || !items.length) return "";
    return `<table><thead><tr><th>Garment</th><th>Qty</th><th>Price</th><th>Status</th><th>Tailor</th></tr></thead><tbody>
        ${items.map(i => `<tr><td>${esc(i.garmentType)}</td><td>${i.quantity}</td><td>${money(i.lineTotal)}</td><td>${statusPill(i.status)}</td><td>${esc(i.tailorName || "—")}</td></tr>`).join("")}
    </tbody></table>`;
}

function paymentsTable(payments) {
    if (!payments || !payments.length) return `<p class="muted small" style="margin-top:10px">No payments recorded yet.</p>`;
    return `<h4 style="margin:14px 0 6px;font-size:13px">Payment ledger</h4><table><thead><tr><th>Date</th><th>Amount</th><th>Mode</th><th>Note</th></tr></thead><tbody>
        ${payments.map(p => `<tr><td>${esc((p.paidAt || "").replace("T", " ").slice(0, 16))}</td><td>${money(p.amount)}</td><td>${esc(p.paymentMode)}</td><td>${esc(p.note || p.referenceNumber || "")}</td></tr>`).join("")}
    </tbody></table>`;
}

function upiQrBlock(o) {
    if (!o.upiQrDataUri || !(o.balanceAmount > 0)) return "";
    return `<div class="upi-qr"><b>Pay remaining balance ${money(o.balanceAmount)}</b><br><img src="${o.upiQrDataUri}" alt="UPI QR"><div class="small muted">Scan to pay via UPI</div></div>`;
}

function measurementBlock(m) {
    if (!m) return "";
    const fields = [["Bust", m.bust], ["Waist", m.waist], ["Hip", m.hip], ["Shoulder", m.shoulder], ["Sleeve", m.sleeveLength], ["Armhole", m.armhole], ["Blouse", m.blouseLength], ["Kurti", m.kurtiLength], ["Front neck", m.frontNeckDepth], ["Back neck", m.backNeckDepth], ["Apex", m.apexPoint], ["Blouse waist", m.blouseWaist], ["Waist–knee", m.waistToKnee], ["Salwar", m.salwarLength], ["Palazzo", m.palazzoLength], ["Bottom round", m.bottomRound], ["Lehenga", m.lehengaLength]];
    const present = fields.filter(f => f[1] != null);
    if (!present.length) return "";
    return `<details style="margin-top:10px"><summary class="small muted">Measurement snapshot (frozen for this order)</summary>
        <div class="meas-grid" style="margin-top:8px">${present.map(f => `<div><b style="font-size:11px;color:var(--muted)">${f[0]}</b>${f[1]}"</div>`).join("")}</div></details>`;
}

async function loadShop() {
    const el = $("tab-shop");
    try {
        const list = await api("/api/customer/shop-orders");
        if (!list.length) { el.innerHTML = `<div class="card muted">No online shop orders yet. <a href="/#products">Browse the collection</a>.</div>`; return; }
        el.innerHTML = list.map(o => `
            <div class="card">
                <div style="display:flex;justify-content:space-between;gap:10px;flex-wrap:wrap;align-items:center">
                    <h3>${esc(o.orderNumber)}</h3><div>${statusPill(o.orderStatus)} ${statusPill(o.paymentStatus)}</div>
                </div>
                <div class="kv">
                    <div><b>Placed</b>${esc((o.createdAt || "").replace("T", " ").slice(0, 16))}</div>
                    <div><b>Delivery</b>${esc(o.deliveryType)}</div>
                    <div><b>Payment</b>${esc(o.paymentMode)} · ${esc(o.paymentStatus)}</div>
                    <div><b>Total</b>${money(o.totalAmount)}</div>
                    ${o.paymentReference ? `<div><b>Payment ref</b>${esc(o.paymentReference)}</div>` : ""}
                    ${o.paidAt ? `<div><b>Paid on</b>${esc((o.paidAt || "").replace("T", " ").slice(0, 16))}</div>` : ""}
                </div>
                <table><thead><tr><th>Product</th><th>Size</th><th>Qty</th><th>Price</th></tr></thead><tbody>
                    ${(o.items || []).map(i => `<tr><td>${esc(i.productName)}</td><td>${esc(i.selectedSize || "—")}</td><td>${i.quantity}</td><td>${money(i.lineTotal)}</td></tr>`).join("")}
                </tbody></table>
            </div>`).join("");
    } catch (e) { el.innerHTML = `<div class="card" style="color:var(--danger)">${esc(e.message)}</div>`; }
}

async function loadMeasurements() {
    const el = $("tab-measurements");
    try {
        const m = await api("/api/customer/measurements");
        if (!m) { el.innerHTML = `<div class="card muted">No saved measurements yet.</div>`; return; }
        el.innerHTML = `<div class="card"><h3>Saved measurement card</h3><div class="muted small">Read-only · updated ${esc((m.updatedAt || "").replace("T", " ").slice(0, 16))}</div>${measurementBlock(m) || '<p class="muted">No fields recorded.</p>'}</div>`;
    } catch (e) { el.innerHTML = `<div class="card" style="color:var(--danger)">${esc(e.message)}</div>`; }
}

async function loadWishlist() {
    const el = $("tab-wishlist");
    try {
        const list = await api("/api/customer/wishlist");
        if (!list.length) { el.innerHTML = `<div class="card muted">Your wishlist is empty. <a href="/#products">Browse</a>.</div>`; return; }
        el.innerHTML = `<div class="product-grid">${list.map(p => `
            <div class="product-card"><div class="pcard-img"><img src="${esc(p.primaryImageUrl || "/assets/prod-saree-kanjivaram.svg")}" alt=""></div>
            <div class="pcard-body"><div class="pcard-title">${esc(p.name)}</div><div class="price">${money(p.sellingPrice)}</div>
            <button class="btn btn-outline" data-rm-wish="${p.id}">Remove</button></div></div>`).join("")}</div>`;
        el.querySelectorAll("[data-rm-wish]").forEach(b => b.addEventListener("click", async () => { await api(`/api/customer/wishlist/${b.dataset.rmWish}`, { method: "DELETE" }); loadWishlist(); }));
    } catch (e) { el.innerHTML = `<div class="card" style="color:var(--danger)">${esc(e.message)}</div>`; }
}

function switchTab(name) {
    document.querySelectorAll(".tabs .pill").forEach(p => p.classList.toggle("active", p.dataset.tab === name));
    $("tab-tailoring").classList.toggle("hidden", name !== "tailoring");
    $("tab-shop").classList.toggle("hidden", name !== "shop");
    $("tab-measurements").classList.toggle("hidden", name !== "measurements");
    $("tab-wishlist").classList.toggle("hidden", name !== "wishlist");
}

async function init() {
    let me = null;
    try { me = await api("/api/auth/me"); } catch {}
    if (!me || !me.authenticated || me.role !== "CUSTOMER") { $("gate").classList.remove("hidden"); return; }
    $("portal").classList.remove("hidden");
    $("welcome").textContent = `Welcome, ${me.fullName || me.username}`;
    $("profile-line").textContent = `Signed in as ${me.username}`;

    document.querySelectorAll(".tabs .pill").forEach(p => p.addEventListener("click", () => { switchTab(p.dataset.tab); if (p.dataset.tab === "shop") loadShop(); if (p.dataset.tab === "measurements") loadMeasurements(); if (p.dataset.tab === "wishlist") loadWishlist(); }));
    $("logout-btn").addEventListener("click", async () => { await api("/api/auth/logout", { method: "POST" }); location.href = "/"; });

    await loadTailoring();
}

document.addEventListener("DOMContentLoaded", init);
