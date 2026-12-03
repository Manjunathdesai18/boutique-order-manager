/* ============================================================
   Airaa storefront — vanilla JS, no frameworks.
   Public browsing + bag + checkout + login + wishlist sync.
   ============================================================ */

const LS_CART = "airaa_cart_v1";
const LS_WISH = "airaa_wish_v1";

const state = {
    settings: { gstPercent: 0, whatsappCountryCode: "91", upiId: "", upiPayeeName: "Airaa", shopPhone: "" },
    categories: [],
    heroBanners: [],
    products: [],
    page: 0,
    totalPages: 0,
    category: "",
    search: "",
    sort: "newest",
    cart: load(LS_CART, []),
    wishlist: load(LS_WISH, []),     // product ids (guest)
    serverWishlist: [],              // product ids when logged-in customer
    user: null,
    heroIndex: 0,
    heroTimer: null,
    heroPaused: false,
    productDetail: null,
    detailSize: "",
    detailQty: 1,
    paymentOptions: null,
    lastOrder: null,
};

// ---------------- helpers ----------------
function load(key, fallback) { try { return JSON.parse(localStorage.getItem(key)) ?? fallback; } catch { return fallback; } }
function save(key, value) { localStorage.setItem(key, JSON.stringify(value)); }
function $(id) { return document.getElementById(id); }
function esc(s) { return String(s ?? "").replace(/[&<>"']/g, c => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c])); }
function money(n) { return "₹" + Number(n || 0).toLocaleString("en-IN", { maximumFractionDigits: 2 }); }
function slugify(s) { return String(s || "").toLowerCase().replace(/[^a-z0-9]+/g, "-").replace(/^-+|-+$/g, ""); }

let toastTimer = null;
function toast(msg) {
    const t = $("toast");
    t.textContent = msg; t.classList.add("show");
    clearTimeout(toastTimer); toastTimer = setTimeout(() => t.classList.remove("show"), 2400);
}

async function api(path, options = {}) {
    const res = await fetch(path, { headers: { "Content-Type": "application/json" }, ...options });
    const text = await res.text();
    let data = null;
    try { data = text ? JSON.parse(text) : null; } catch { data = null; }
    if (!res.ok) { const err = new Error(data?.message || `Request failed (${res.status})`); err.status = res.status; throw err; }
    return data;
}

// ---------------- wishlist ----------------
function wishlistIds() {
    return state.user && state.user.role === "CUSTOMER" ? state.serverWishlist : state.wishlist;
}
function isWished(id) { return wishlistIds().map(Number).includes(Number(id)); }

async function toggleWishlist(productId) {
    productId = Number(productId);
    if (state.user && state.user.role === "CUSTOMER") {
        try {
            if (isWished(productId)) { await api(`/api/customer/wishlist/${productId}`, { method: "DELETE" }); state.serverWishlist = state.serverWishlist.filter(x => Number(x) !== productId); }
            else { await api(`/api/customer/wishlist/${productId}`, { method: "POST" }); state.serverWishlist.push(productId); }
        } catch (e) { toast(e.message); }
    } else {
        if (isWished(productId)) state.wishlist = state.wishlist.filter(x => Number(x) !== productId);
        else state.wishlist.push(productId);
        save(LS_WISH, state.wishlist);
    }
    renderWishlistCount();
    renderGrid();
    if (state.productDetail) openProduct(state.productDetail.id);
}

async function loadServerWishlist() {
    if (state.user && state.user.role === "CUSTOMER") {
        try { const list = await api("/api/customer/wishlist"); state.serverWishlist = list.map(p => Number(p.id)); }
        catch { state.serverWishlist = []; }
    }
}

// sync guest (localStorage) wishlist to server on login
async function syncWishlistOnLogin() {
    if (!state.user || state.user.role !== "CUSTOMER") return;
    const guest = [...state.wishlist];
    for (const id of guest) { try { await api(`/api/customer/wishlist/${id}`, { method: "POST" }); } catch {} }
    state.wishlist = []; save(LS_WISH, []);
    await loadServerWishlist();
}

function renderWishlistCount() {
    const n = wishlistIds().length;
    const el = $("wishlist-count");
    el.textContent = n; el.classList.toggle("hidden", n === 0);
}

// ---------------- cart ----------------
function saveCart() { save(LS_CART, state.cart); renderCartCount(); }
function renderCartCount() {
    const n = state.cart.reduce((a, i) => a + i.quantity, 0);
    const el = $("cart-count");
    el.textContent = n; el.classList.toggle("hidden", n === 0);
}
function cartKey(productId, size) { return productId + "::" + (size || ""); }

function addToCart(product, size, qty) {
    qty = Math.max(1, qty || 1);
    const key = cartKey(product.id, size);
    const existing = state.cart.find(i => i.key === key);
    const inCart = existing ? existing.quantity : 0;
    if (inCart + qty > (product.stockQuantity ?? 0)) { toast(`Only ${product.stockQuantity} in stock`); return; }
    if (existing) existing.quantity += qty;
    else state.cart.push({
        key, productId: product.id, name: product.name, price: product.sellingPrice,
        image: product.primaryImageUrl, size: size || "", quantity: qty, stock: product.stockQuantity,
    });
    saveCart(); renderBag(); toast("Added to bag");
}

function updateCartQty(key, delta) {
    const item = state.cart.find(i => i.key === key);
    if (!item) return;
    item.quantity += delta;
    if (item.quantity > (item.stock ?? 999)) item.quantity = item.stock;
    if (item.quantity <= 0) state.cart = state.cart.filter(i => i.key !== key);
    saveCart(); renderBag(); renderCheckoutSummary();
}
function removeCartItem(key) { state.cart = state.cart.filter(i => i.key !== key); saveCart(); renderBag(); renderCheckoutSummary(); }

// ---------------- totals ----------------
function cartSubtotal() { return state.cart.reduce((a, i) => a + i.price * i.quantity, 0); }
function gstPercent() { return Number(state.settings.gstPercent || 0); }
function cartGst() { return +(cartSubtotal() * gstPercent() / 100).toFixed(2); }
function cartTotal() { return +(cartSubtotal() + cartGst()).toFixed(2); }

// ---------------- render: categories ----------------
function renderCategoryStrip() {
    const strip = $("category-strip");
    const items = [{ name: "All", slug: "", imageUrl: "/assets/cat-all.svg" }, ...state.categories];
    strip.innerHTML = items.map(c => `
        <button class="cat-item ${state.category === c.slug ? "active" : ""}" data-cat="${esc(c.slug)}">
            <span class="cat-circle"><img src="${esc(c.imageUrl || "/assets/cat-sarees.svg")}" alt="${esc(c.name)}" onerror="this.src='/assets/cat-sarees.svg'"></span>
            <span class="cat-label">${esc(c.name)}</span>
        </button>`).join("");
    strip.querySelectorAll("[data-cat]").forEach(b => b.addEventListener("click", () => setCategory(b.dataset.cat)));

    // drawer categories
    const drawerCats = $("drawer-categories");
    drawerCats.innerHTML = state.categories.map(c => `<a href="#products" class="drawer-link" data-drawer-cat="${esc(c.slug)}">${esc(c.name)}</a>`).join("");
    drawerCats.querySelectorAll("[data-drawer-cat]").forEach(a => a.addEventListener("click", () => { setCategory(a.dataset.drawerCat); closeDrawer(); }));

    // pills
    const pills = $("category-pills");
    pills.innerHTML = items.map(c => `<button class="pill ${state.category === c.slug ? "active" : ""}" data-pill="${esc(c.slug)}">${esc(c.name)}</button>`).join("");
    pills.querySelectorAll("[data-pill]").forEach(b => b.addEventListener("click", () => setCategory(b.dataset.pill)));
}

function setCategory(slug) {
    state.category = slug || "";
    state.page = 0;
    renderCategoryStrip();
    loadProducts(true);
    document.getElementById("products").scrollIntoView({ behavior: "smooth" });
}

// ---------------- render: hero ----------------
function renderHero() {
    const frame = $("hero-frame");
    const banners = state.heroBanners.length ? state.heroBanners : [{ mediaType: "IMAGE", mediaUrl: "/assets/hero-airaa.svg", titleCaption: "Festive Silk Sarees", linkCategorySlug: "sarees" }];
    const video = banners.find(b => b.mediaType === "VIDEO");

    if (video) {
        frame.innerHTML = `
            <video id="hero-video" muted loop playsinline autoplay src="${esc(video.mediaUrl)}"></video>
            <button class="hero-control" id="hero-play" aria-label="Play/pause">⏸</button>
            ${captionHtml(video)}`;
        const vid = $("hero-video");
        const btn = $("hero-play");
        btn.addEventListener("click", () => {
            if (vid.paused) { vid.play(); btn.textContent = "⏸"; } else { vid.pause(); btn.textContent = "▶"; }
        });
        wireCaption(video);
        return;
    }

    // multi-slide image carousel
    frame.innerHTML = banners.map((b, i) => `
        <div class="hero-slide ${i === 0 ? "active" : ""}" data-slide="${i}">
            <img src="${esc(b.mediaUrl)}" alt="${esc(b.titleCaption || "Airaa")}" onerror="this.src='/assets/hero-airaa.svg'">
        </div>`).join("")
        + `<button class="hero-control" id="hero-play" aria-label="Play/pause">${state.heroPaused ? "▶" : "⏸"}</button>`
        + captionHtml(banners[0]);
    const btn = $("hero-play");
    btn.addEventListener("click", () => { state.heroPaused = !state.heroPaused; btn.textContent = state.heroPaused ? "▶" : "⏸"; });
    wireCaption(banners[0]);

    clearInterval(state.heroTimer);
    if (banners.length > 1) {
        state.heroTimer = setInterval(() => { if (!state.heroPaused) nextSlide(banners); }, 4500);
    }
    renderSlideCaption(banners);
}
function captionHtml(b) {
    return `<div class="hero-caption" id="hero-caption"><span>${esc(b.titleCaption || "Festive Silk Sarees")}</span>${b.linkCategorySlug ? `<a class="cta" href="#products" data-hero-cat="${esc(b.linkCategorySlug)}">Shop</a>` : ""}</div>`;
}
function wireCaption(b) { const a = document.querySelector("[data-hero-cat]"); if (a) a.addEventListener("click", e => { e.preventDefault(); setCategory(b.linkCategorySlug); }); }
function nextSlide(banners) {
    state.heroIndex = (state.heroIndex + 1) % banners.length;
    document.querySelectorAll(".hero-slide").forEach((s, i) => s.classList.toggle("active", i === state.heroIndex));
    renderSlideCaption(banners);
}
function renderSlideCaption(banners) {
    const b = banners[state.heroIndex] || banners[0];
    const cap = $("hero-caption");
    if (cap && b) { cap.querySelector("span").textContent = b.titleCaption || "Festive Silk Sarees"; }
}

// ---------------- render: products ----------------
function productCard(p) {
    const off = p.mrp > p.sellingPrice ? Math.round((1 - p.sellingPrice / p.mrp) * 100) : 0;
    const stockBadge = p.soldOut ? `<span class="badge-stock soldout">Sold Out</span>`
        : p.lowStock ? `<span class="badge-stock">Only ${p.stockQuantity} left</span>` : "";
    const img = p.primaryImageUrl || "/assets/prod-saree-kanjivaram.svg";
    return `
    <article class="product-card" data-pid="${p.id}">
        <div class="pcard-img" data-open="${p.id}">
            <img src="${esc(img)}" alt="${esc(p.name)}" loading="lazy" onerror="this.src='/assets/prod-saree-kanjivaram.svg'">
            <button class="wish-btn ${isWished(p.id) ? "active" : ""}" data-wish="${p.id}" aria-label="Wishlist">${isWished(p.id) ? "♥" : "♡"}</button>
            ${p.categoryName ? `<span class="badge-cat">${esc(p.categoryName)}</span>` : ""}
            ${stockBadge}
        </div>
        <div class="pcard-body">
            <div class="pcard-title" data-open="${p.id}">${esc(p.name)}</div>
            <div class="pcard-price">
                <span class="price">${money(p.sellingPrice)}</span>
                ${p.mrp > p.sellingPrice ? `<span class="price-mrp">${money(p.mrp)}</span><span class="price-off">${off}% off</span>` : ""}
            </div>
            <button class="btn btn-dark pcard-add" data-add="${p.id}" ${p.soldOut ? "disabled" : ""}>${p.soldOut ? "Sold Out" : "Add to Bag"}</button>
        </div>
    </article>`;
}

function renderGrid() {
    const grid = $("product-grid");
    grid.innerHTML = state.products.map(productCard).join("");
    grid.querySelectorAll("[data-open]").forEach(el => el.addEventListener("click", () => openProduct(Number(el.dataset.open))));
    grid.querySelectorAll("[data-wish]").forEach(el => el.addEventListener("click", e => { e.stopPropagation(); toggleWishlist(Number(el.dataset.wish)); }));
    grid.querySelectorAll("[data-add]").forEach(el => el.addEventListener("click", e => { e.stopPropagation(); const p = state.products.find(x => x.id === Number(el.dataset.add)); quickAdd(p); }));
}

function quickAdd(p) {
    if (!p) return;
    const sizes = p.availableSizes || [];
    if (sizes.length > 1) { openProduct(p.id); return; } // need size selection
    addToCart(p, sizes[0] || "", 1);
}

// ---------------- products loading ----------------
async function loadProducts(reset) {
    if (reset) { state.page = 0; state.products = []; }
    const params = new URLSearchParams({ page: state.page, size: 12, sort: state.sort });
    if (state.category) params.set("category", state.category);
    if (state.search) params.set("search", state.search);
    try {
        const data = await api(`/api/store/products?${params}`);
        state.products = reset ? data.content : [...state.products, ...data.content];
        state.totalPages = data.totalPages;
        renderGrid();
        $("load-more").classList.toggle("hidden", data.last || state.totalPages <= 1);
        $("grid-msg").textContent = state.products.length ? "" : "No products found.";
    } catch (e) { $("grid-msg").textContent = e.message; }
}

// ---------------- product detail modal ----------------
async function openProduct(id) {
    try {
        const p = await api(`/api/store/products/${id}`);
        state.productDetail = p;
        state.detailSize = (p.availableSizes || [])[0] || "";
        state.detailQty = 1;
        renderProductDetail();
        $("product-modal-overlay").classList.remove("hidden");
    } catch (e) { toast(e.message); }
}

function renderProductDetail() {
    const p = state.productDetail;
    const images = (p.images && p.images.length) ? p.images.map(i => i.imageUrl) : [p.primaryImageUrl || "/assets/prod-saree-kanjivaram.svg"];
    const sizes = p.availableSizes || [];
    const off = p.mrp > p.sellingPrice ? Math.round((1 - p.sellingPrice / p.mrp) * 100) : 0;
    const wa = whatsappUrl(p);
    $("product-detail").innerHTML = `
        <div class="gallery">
            <div class="gallery-main"><img id="gallery-main-img" src="${esc(images[0])}" alt="${esc(p.name)}"></div>
            <div class="gallery-thumbs">${images.map((u, i) => `<img src="${esc(u)}" class="${i === 0 ? "active" : ""}" data-thumb="${i}" alt="">`).join("")}</div>
        </div>
        <div class="pd-info">
            <div class="muted small">${esc(p.categoryName || "")}</div>
            <h3 class="pd-title">${esc(p.name)}</h3>
            <div class="pcard-price"><span class="price">${money(p.sellingPrice)}</span>${p.mrp > p.sellingPrice ? `<span class="price-mrp">${money(p.mrp)}</span><span class="price-off">${off}% off</span>` : ""}</div>
            <div class="muted small">${p.soldOut ? "Sold Out" : p.lowStock ? `Only ${p.stockQuantity} left` : `${p.stockQuantity} in stock`}</div>
            <div class="pd-section"><h4>Description</h4><p class="small">${esc(p.description || "—")}</p></div>
            ${p.fabricDetails ? `<div class="pd-section"><h4>Fabric &amp; care</h4><p class="small">${esc(p.fabricDetails)}</p></div>` : ""}
            ${sizes.length ? `<div class="pd-section"><h4>Size</h4><div class="size-row">${sizes.map(s => `<button class="size-chip ${s === state.detailSize ? "active" : ""}" data-size="${esc(s)}">${esc(s)}</button>`).join("")}</div></div>` : ""}
            <div class="qty-row">
                <button type="button" id="qty-dec">−</button><input id="detail-qty" value="${state.detailQty}" readonly><button type="button" id="qty-inc">+</button>
            </div>
            <div class="pd-actions">
                <button class="btn btn-dark" id="detail-add" ${p.soldOut ? "disabled" : ""}>Add to Bag</button>
                <a class="btn btn-outline" href="${esc(wa)}" target="_blank" rel="noopener">Enquire / Order on WhatsApp</a>
                <button class="btn btn-outline" id="detail-wish">${isWished(p.id) ? "♥ Wishlisted" : "♡ Wishlist"}</button>
            </div>
        </div>`;
    document.querySelectorAll("[data-thumb]").forEach(t => t.addEventListener("click", () => {
        $("gallery-main-img").src = images[Number(t.dataset.thumb)];
        document.querySelectorAll("[data-thumb]").forEach(x => x.classList.remove("active")); t.classList.add("active");
    }));
    document.querySelectorAll("[data-size]").forEach(b => b.addEventListener("click", () => { state.detailSize = b.dataset.size; renderProductDetail(); }));
    $("qty-dec").addEventListener("click", () => { state.detailQty = Math.max(1, state.detailQty - 1); renderProductDetail(); });
    $("qty-inc").addEventListener("click", () => { state.detailQty = Math.min(p.stockQuantity || 99, state.detailQty + 1); renderProductDetail(); });
    $("detail-add").addEventListener("click", () => { addToCart(p, state.detailSize, state.detailQty); closeModal("product-modal-overlay"); openBag(); });
    $("detail-wish").addEventListener("click", () => toggleWishlist(p.id));
}

function whatsappUrl(p) {
    const cc = (state.settings.whatsappCountryCode || "91").replace(/\D/g, "") || "91";
    const phone = (state.settings.shopPhone || "").replace(/\D/g, "");
    const msg = `Hi Airaa! I'm interested in "${p.name}" (${money(p.sellingPrice)}). Link: ${location.origin}/#products`;
    return `https://wa.me/${cc}${phone}?text=${encodeURIComponent(msg)}`;
}

// ---------------- bag ----------------
function renderBag() {
    const items = $("bag-items");
    if (!state.cart.length) { items.innerHTML = `<p class="muted" style="padding:24px;text-align:center">Your bag is empty.</p>`; }
    else items.innerHTML = state.cart.map(i => `
        <div class="bag-item">
            <img src="${esc(i.image || "/assets/prod-saree-kanjivaram.svg")}" alt="" onerror="this.src='/assets/prod-saree-kanjivaram.svg'">
            <div style="flex:1">
                <div class="bi-title">${esc(i.name)}</div>
                <div class="bi-sub">${i.size ? `Size: ${esc(i.size)} · ` : ""}${money(i.price)}</div>
                <div class="qty-row">
                    <button data-dec="${esc(i.key)}">−</button><span>${i.quantity}</span><button data-inc="${esc(i.key)}">+</button>
                    <button class="btn-outline" style="margin-left:auto;font-size:12px;padding:6px 10px" data-rm="${esc(i.key)}">Remove</button>
                </div>
            </div>
            <div class="price">${money(i.price * i.quantity)}</div>
        </div>`).join("");
    items.querySelectorAll("[data-dec]").forEach(b => b.addEventListener("click", () => updateCartQty(b.dataset.dec, -1)));
    items.querySelectorAll("[data-inc]").forEach(b => b.addEventListener("click", () => updateCartQty(b.dataset.inc, 1)));
    items.querySelectorAll("[data-rm]").forEach(b => b.addEventListener("click", () => removeCartItem(b.dataset.rm)));

    const gstLine = gstPercent() > 0 ? `<div class="totals-line"><span>GST ${gstPercent()}%</span><span>${money(cartGst())}</span></div>` : "";
    $("bag-footer").innerHTML = `
        <div class="totals-line"><span>Subtotal</span><span>${money(cartSubtotal())}</span></div>
        ${gstLine}
        <div class="totals-line total"><span>Total</span><span>${money(cartTotal())}</span></div>
        <button class="btn btn-dark btn-block" id="checkout-btn" style="margin-top:10px" ${state.cart.length ? "" : "disabled"}>Checkout</button>`;
    $("checkout-btn").addEventListener("click", openCheckout);
}

function openBag() { renderBag(); $("bag-drawer").classList.add("open"); $("bag-overlay").classList.add("open"); }
function closeBag() { $("bag-drawer").classList.remove("open"); $("bag-overlay").classList.remove("open"); }

// ---------------- checkout ----------------
async function loadPaymentOptions() {
    try {
        state.paymentOptions = await api("/api/store/payment-options");
    } catch {
        state.paymentOptions = {
            upi: { available: false, upiId: state.settings?.upiId || "", payeeName: state.settings?.upiPayeeName || "Airaa" },
            card: { available: false, provider: "RAZORPAY", keyId: null },
            codAvailable: true,
        };
    }
    renderPaymentOptions();
}

function paymentRadio(mode) {
    return document.querySelector(`input[name="paymentMode"][value="${mode}"]`);
}

function renderPaymentOptions() {
    const opts = state.paymentOptions || {};
    const upi = opts.upi || { available: false };
    const card = opts.card || { available: false };
    const upiRadio = paymentRadio("UPI");
    const cardRadio = paymentRadio("CARD");
    const codRadio = paymentRadio("COD");
    if (upiRadio) upiRadio.disabled = !upi.available;
    if (cardRadio) cardRadio.disabled = !card.available;
    if (codRadio) codRadio.disabled = opts.codAvailable === false;

    document.querySelectorAll("[data-pay-option]").forEach(label => {
        const radio = label.querySelector('input[type="radio"]');
        label.classList.toggle("disabled", !!radio?.disabled);
    });
    const upiNote = $("pay-note-upi");
    const cardNote = $("pay-note-card");
    if (upiNote) upiNote.textContent = upi.available ? "Available" : "Not set up";
    if (cardNote) cardNote.textContent = card.available ? "Available" : "Not enabled";

    const checked = document.querySelector('input[name="paymentMode"]:checked');
    if (!checked || checked.disabled) {
        const firstOpen = [upiRadio, cardRadio, codRadio].find(r => r && !r.disabled);
        if (firstOpen) firstOpen.checked = true;
    }
    updatePaymentUi();
}

function updatePaymentUi() {
    const mode = document.querySelector('input[name="paymentMode"]:checked')?.value || "COD";
    const hint = $("payment-hint");
    const preview = $("checkout-payment-preview");
    const note = $("checkout-note");
    const btn = $("place-order-btn");
    if (!hint || !preview || !btn) return;
    preview.classList.add("hidden");
    preview.innerHTML = "";
    hint.textContent = "";
    note.textContent = "";

    if (mode === "UPI") {
        const upi = state.paymentOptions?.upi || {};
        if (upi.available) {
            hint.textContent = "Place the order, scan the QR with any UPI app, then enter the UTR reference so we can verify your payment.";
            preview.classList.remove("hidden");
            preview.innerHTML = `
                <div class="pay-preview-row"><span>Paying to</span><strong>${esc(upi.payeeName || "Airaa")}</strong></div>
                <div class="pay-preview-row"><span>UPI ID</span><code>${esc(upi.upiId || "")}</code></div>
                <div class="pay-preview-row"><span>Amount</span><strong>${money(cartTotal())}</strong></div>`;
            btn.textContent = "Place order & pay by UPI";
            note.textContent = "The QR with the exact amount and order number appears on the next screen.";
        } else {
            hint.textContent = "UPI collection is not set up right now. Please choose pay at store, or ask the studio to add a UPI ID.";
            btn.textContent = "Place order";
        }
    } else if (mode === "CARD") {
        const card = state.paymentOptions?.card || {};
        if (card.available) {
            hint.textContent = "After placing the order, you'll pay in Razorpay's secure checkout. Card details never touch this site.";
            btn.textContent = "Place order & pay by card";
            note.textContent = "Razorpay supports credit cards, debit cards, and RuPay.";
        } else {
            hint.textContent = "Online card payment isn't enabled yet. Choose pay at store to pay by cash or card machine.";
            btn.textContent = "Place order";
        }
    } else {
        hint.textContent = "Reserve now and pay by cash or card at the studio, or when your order is delivered.";
        btn.textContent = "Place order";
    }
    renderCheckoutSummary();
}

async function openCheckout() {
    if (!state.cart.length) { toast("Your bag is empty"); return; }
    closeBag();
    $("checkout-overlay").classList.remove("hidden");
    $("checkout-success").classList.add("hidden");
    $("checkout-form").classList.remove("hidden");
    if (!state.paymentOptions) await loadPaymentOptions();
    else renderPaymentOptions();
    renderCheckoutSummary();
    // prefill if logged-in customer
    if (state.user) { const form = $("checkout-form"); if (form.customerName && !form.customerName.value) form.customerName.value = state.user.fullName || ""; }
    updatePaymentUi();
}

function renderCheckoutSummary() {
    const gstLine = gstPercent() > 0 ? `<div class="totals-line"><span>GST ${gstPercent()}%</span><span>${money(cartGst())}</span></div>` : "";
    $("checkout-summary").innerHTML = `
        <div class="totals-line"><span>Items (${state.cart.reduce((a, i) => a + i.quantity, 0)})</span><span>${money(cartSubtotal())}</span></div>
        ${gstLine}
        <div class="totals-line total"><span>Total</span><span>${money(cartTotal())}</span></div>`;
}

function paymentLabel(mode) {
    if (mode === "UPI") return "Pay via UPI";
    if (mode === "CARD") return "Pay by card";
    return "Pay at store / on delivery";
}

function upiDeepLink(order) {
    const upi = state.paymentOptions?.upi;
    if (!upi?.upiId) return "";
    const enc = encodeURIComponent;
    return `upi://pay?pa=${enc(upi.upiId)}&pn=${enc(upi.payeeName || "Airaa")}`
        + `&am=${Number(order.totalAmount || 0).toFixed(2)}&cu=INR&tn=${enc("Airaa order " + order.orderNumber)}`;
}

function renderCheckoutSuccess(order) {
    const s = $("checkout-success");
    s.innerHTML = `
        <div class="checkout-success-mark">✓</div>
        <h3>Order placed</h3>
        <div class="order-no">${esc(order.orderNumber)}</div>
        <p class="muted">Total ${money(order.totalAmount)} · ${paymentLabel(order.paymentMode)}</p>
        ${order.paymentMode === "UPI" ? upiPaymentHtml(order)
            : order.paymentMode === "CARD" ? cardPaymentHtml(order)
            : `<div class="pay-panel"><p>Pay ${money(order.totalAmount)} at pickup or when your order is delivered. We'll keep it reserved for you.</p></div>`}
        <p class="small muted">Keep your order number to track status.</p>
        ${order.customerEmail && state.settings?.emailConfigured ? `<p class="small muted">Order updates will be emailed to ${esc(order.customerEmail)}.</p>` : ""}
        <button class="btn btn-outline" type="button" onclick="closeModal('checkout-overlay')">Continue shopping</button>`;

    if (order.paymentMode === "UPI") {
        const copy = $("copy-upi-btn");
        if (copy) copy.addEventListener("click", async () => {
            try { await navigator.clipboard.writeText(state.paymentOptions?.upi?.upiId || ""); toast("UPI ID copied"); }
            catch { toast("Could not copy the UPI ID"); }
        });
        const form = $("upi-ref-form");
        if (form) form.addEventListener("submit", event => submitUpiReference(event, order));
    }
    if (order.paymentMode === "CARD") {
        const pay = $("pay-card-btn");
        if (pay) pay.addEventListener("click", () => payWithRazorpay(order));
    }
}

function upiPaymentHtml(order) {
    const upi = state.paymentOptions?.upi || {};
    const deepLink = upiDeepLink(order);
    return `<div class="pay-panel" id="upi-pay-panel">
        <div class="pay-panel-head">
            <div><span class="eyebrow">Complete payment</span><h4>Scan &amp; pay ${money(order.totalAmount)}</h4></div>
            <span class="setup-pill ok">UPI</span>
        </div>
        ${order.upiQrDataUri
            ? `<div class="checkout-qr"><img src="${order.upiQrDataUri}" alt="UPI QR code"><div class="small">Scan with any UPI app</div></div>`
            : `<p class="small">Use the UPI ID below, pay ${money(order.totalAmount)}, then submit the reference.</p>`}
        <div class="upi-id-row">
            <span>UPI ID</span>
            <code>${esc(upi.upiId || "Not configured")}</code>
            ${upi.upiId ? `<button type="button" class="btn btn-sm btn-outline" id="copy-upi-btn">Copy</button>` : ""}
        </div>
        ${deepLink ? `<a class="btn btn-dark btn-block" href="${esc(deepLink)}">Open UPI app</a>` : ""}
        <p class="small muted">After paying, enter the UTR / reference number from your payment app. We'll verify it before marking the order paid.</p>
        <form id="upi-ref-form" class="upi-ref-form">
            <label for="upi-reference">UTR / reference number</label>
            <div class="upi-ref-row">
                <input id="upi-reference" name="reference" autocomplete="off" placeholder="e.g. 123456789012" required minlength="6" maxlength="40">
                <button class="btn btn-dark" type="submit" id="upi-ref-submit">I've paid</button>
            </div>
            <p class="small pay-error hidden" id="upi-ref-error"></p>
        </form>
        <p class="small muted" id="upi-ref-status"></p>
    </div>`;
}

function cardPaymentHtml(order) {
    const card = state.paymentOptions?.card || {};
    if (!card.available) {
        return `<div class="pay-panel"><p>Online card payment isn't enabled. Please contact the studio or choose pay at store.</p></div>`;
    }
    return `<div class="pay-panel" id="card-pay-panel">
        <div class="pay-panel-head">
            <div><span class="eyebrow">Complete payment</span><h4>Pay ${money(order.totalAmount)} by card</h4></div>
            <span class="setup-pill ok">Secure</span>
        </div>
        <p class="small">Your order is reserved. Complete the payment in Razorpay's secure window — Airaa never sees your card details.</p>
        <button class="btn btn-dark btn-block" type="button" id="pay-card-btn">Pay ${money(order.totalAmount)} by card</button>
        <p class="small muted" id="card-pay-status"></p>
    </div>`;
}

async function submitUpiReference(event, order) {
    event.preventDefault();
    const input = $("upi-reference");
    const error = $("upi-ref-error");
    const submit = $("upi-ref-submit");
    const status = $("upi-ref-status");
    const ref = input.value.trim();
    error.classList.add("hidden");
    if (!/^[A-Za-z0-9-]{6,40}$/.test(ref)) {
        error.textContent = "Enter the UTR / reference number from your payment app (letters and numbers, 6–40 characters).";
        error.classList.remove("hidden");
        return;
    }
    submit.disabled = true; submit.textContent = "Submitting…";
    try {
        const updated = await api(`/api/store/orders/${encodeURIComponent(order.orderNumber)}/payment-reference`, {
            method: "POST",
            body: JSON.stringify({ customerPhone: order.customerPhone, reference: ref }),
        });
        state.lastOrder = updated;
        $("upi-pay-panel").innerHTML = `<div class="pay-result">
            <div class="pay-result-mark">✓</div>
            <h4>Payment submitted</h4>
            <p>Reference <b>${esc(updated.paymentReference || ref)}</b> received. We'll verify it in the studio and update your order.</p>
            <p class="small muted">Order ${esc(updated.orderNumber)} · ${money(updated.totalAmount)}</p>
        </div>`;
    } catch (errorResponse) {
        error.textContent = errorResponse.message;
        error.classList.remove("hidden");
        submit.disabled = false; submit.textContent = "I've paid";
        if (status) status.textContent = "";
    }
}

function loadRazorpayScript() {
    if (window.Razorpay) return Promise.resolve();
    return new Promise((resolve, reject) => {
        const script = document.createElement("script");
        script.src = "https://checkout.razorpay.com/v1/checkout.js";
        script.async = true;
        script.onload = () => resolve();
        script.onerror = () => reject(new Error("Could not load the secure card checkout. Check your connection and try again."));
        document.head.appendChild(script);
    });
}

async function payWithRazorpay(order) {
    const button = $("pay-card-btn");
    const status = $("card-pay-status");
    if (!button) return;
    button.disabled = true;
    button.textContent = "Opening secure checkout…";
    if (status) status.textContent = "";
    try {
        await loadRazorpayScript();
        const data = await api("/api/store/payments/razorpay/create", {
            method: "POST",
            body: JSON.stringify({ orderNumber: order.orderNumber, customerPhone: order.customerPhone }),
        });
        const rzp = new window.Razorpay({
            key: data.keyId,
            amount: data.amountPaise,
            currency: data.currency,
            name: "Airaa",
            description: data.description,
            order_id: data.gatewayOrderId,
            prefill: { name: order.customerName, contact: order.customerPhone },
            theme: { color: "#8a1c3f" },
            handler: async response => {
                try {
                    if (status) status.textContent = "Verifying payment…";
                    const updated = await api("/api/store/payments/razorpay/verify", {
                        method: "POST",
                        body: JSON.stringify({
                            orderNumber: order.orderNumber,
                            customerPhone: order.customerPhone,
                            razorpayOrderId: response.razorpay_order_id,
                            razorpayPaymentId: response.razorpay_payment_id,
                            razorpaySignature: response.razorpay_signature,
                        }),
                    });
                    state.lastOrder = updated;
                    $("card-pay-panel").innerHTML = `<div class="pay-result">
                        <div class="pay-result-mark">✓</div>
                        <h4>Payment successful</h4>
                        <p>${money(updated.totalAmount)} paid for ${esc(updated.orderNumber)}.</p>
                        <p class="small muted">Payment id: ${esc(updated.paymentReference || response.razorpay_payment_id)}</p>
                    </div>`;
                } catch (error) {
                    if (status) status.textContent = error.message;
                    button.disabled = false;
                    button.textContent = "Retry card payment";
                }
            },
            modal: {
                ondismiss: () => {
                    if (status) status.textContent = "Card payment was cancelled. You can retry below.";
                    button.disabled = false;
                    button.textContent = `Pay ${money(order.totalAmount)} by card`;
                },
            },
        });
        rzp.on("payment.failed", resp => {
            if (status) status.textContent = resp.error?.description || "Payment failed. Please try again.";
            button.disabled = false;
            button.textContent = "Retry card payment";
        });
        rzp.open();
    } catch (error) {
        if (status) status.textContent = error.message;
        button.disabled = false;
        button.textContent = "Retry card payment";
    }
}

async function submitCheckout(e) {
    e.preventDefault();
    const form = e.target;
    const btn = $("place-order-btn");
    const mode = document.querySelector('input[name="paymentMode"]:checked')?.value || "COD";
    const selected = paymentRadio(mode);
    if (!selected || selected.disabled) {
        toast("That payment method isn't available. Please choose another.");
        return;
    }
    btn.disabled = true; btn.textContent = "Placing order…";
    const payload = {
        customerName: form.customerName.value.trim(),
        customerPhone: form.customerPhone.value.trim(),
        customerEmail: form.customerEmail ? form.customerEmail.value.trim() : "",
        deliveryType: form.deliveryType.value,
        shippingAddress: form.shippingAddress ? form.shippingAddress.value.trim() : "",
        paymentMode: mode,
        items: state.cart.map(i => ({ productId: i.productId, selectedSize: i.size || null, quantity: i.quantity })),
    };
    try {
        const order = await api("/api/store/checkout", { method: "POST", body: JSON.stringify(payload) });
        state.lastOrder = order;
        state.cart = []; saveCart(); renderBag();
        form.classList.add("hidden");
        $("checkout-payment-preview").classList.add("hidden");
        const s = $("checkout-success");
        s.classList.remove("hidden");
        renderCheckoutSuccess(order);
        await loadProducts(true); // reflect stock
    } catch (err) {
        toast(err.message);
    } finally {
        btn.disabled = false;
        if (state.paymentOptions) updatePaymentUi();
        else btn.textContent = "Place order";
    }
}

// ---------------- track tailoring ----------------
async function trackTailoring(e) {
    e.preventDefault();
    const orderNumber = $("track-order").value.trim();
    const phone = $("track-phone").value.trim();
    const out = $("track-result");
    try {
        const data = await api(`/api/store/track-tailoring?orderNumber=${encodeURIComponent(orderNumber)}&phone=${encodeURIComponent(phone)}`);
        const stages = ["RECEIVED", "CUTTING", "STITCHING", "READY", "DELIVERED"];
        const idx = stages.indexOf(data.status);
        out.classList.remove("hidden");
        out.innerHTML = `
            <div><b>${esc(data.orderNumber)}</b> · ${esc(data.customerName || "")}</div>
            <div class="muted small">Status: <b>${esc(data.status)}</b>${data.trialDate ? ` · Trial: ${esc(data.trialDate)}` : ""}${data.deliveryDate ? ` · Delivery: ${esc(data.deliveryDate)}` : ""}</div>
            <div class="pill-row" style="margin-top:8px">${stages.map((s, i) => `<span class="pill ${i <= idx ? "active" : ""}">${s}</span>`).join("")}</div>
            ${data.items.length ? `<ul class="small" style="margin:8px 0 0;padding-left:18px">${data.items.map(i => `<li>${esc(i.garmentType)} ×${i.quantity} — ${esc(i.status)}</li>`).join("")}</ul>` : ""}`;
    } catch (err) { out.classList.remove("hidden"); out.innerHTML = `<span style="color:var(--danger)">${esc(err.message)}</span>`; }
}

// ---------------- auth ----------------
function openAuth(tab) {
    $("auth-overlay").classList.remove("hidden");
    $("auth-tabs").classList.remove("hidden");
    $("reset-form").classList.add("hidden");
    document.querySelectorAll(".auth-tab").forEach(t => t.classList.toggle("active", t.dataset.auth === tab));
    $("login-form").classList.toggle("hidden", tab !== "login");
    $("register-form").classList.toggle("hidden", tab !== "register");
    $("auth-title").textContent = tab === "register" ? "Create account" : "Login";
    applyAuthOptions();
}

function openPasswordReset() {
    $("auth-overlay").classList.remove("hidden");
    $("auth-tabs").classList.add("hidden");
    $("login-form").classList.add("hidden");
    $("register-form").classList.add("hidden");
    $("reset-form").classList.remove("hidden");
    $("auth-title").textContent = "Reset password";
    $("reset-otp-note").textContent = "";
    $("reset-form").reset();
}

function applyAuthOptions() {
    const required = !!state.settings?.otpRequired;
    const field = $("register-otp-field");
    if (field) field.classList.toggle("hidden", !required);
    const forgot = $("forgot-password-btn");
    if (forgot) forgot.classList.toggle("hidden", !required);
}

function startOtpCooldown(button, seconds = 60) {
    let remaining = seconds;
    button.disabled = true;
    button.textContent = `Resend in ${remaining}s`;
    const timer = setInterval(() => {
        remaining -= 1;
        if (remaining <= 0) {
            clearInterval(timer);
            button.disabled = false;
            button.textContent = "Send OTP";
        } else {
            button.textContent = `Resend in ${remaining}s`;
        }
    }, 1000);
}

async function sendOtp(phone, purpose, button, note) {
    if (!/^[0-9]{10}$/.test(phone)) {
        toast("Enter a 10-digit phone number first.");
        return;
    }
    button.disabled = true;
    button.textContent = "Sending…";
    try {
        const result = await api("/api/auth/otp/request", {
            method: "POST",
            body: JSON.stringify({ phone, purpose })
        });
        note.textContent = result.message || "OTP sent.";
        if (result.devCode) {
            note.textContent += ` Development code: ${result.devCode}`;
            const otpInput = button.closest("form")?.querySelector('input[name="otp"]');
            if (otpInput) otpInput.value = result.devCode;
        }
        startOtpCooldown(button, 60);
    } catch (err) {
        button.disabled = false;
        button.textContent = "Send OTP";
        toast(err.message);
    }
}

function routeAfterLogin(user) {
    // single login routes each role to its dedicated portal
    if (user.role === "CUSTOMER") { location.href = "/customer.html"; return; }
    if (user.role === "TAILOR") { location.href = "/tailor.html"; return; }
    if (user.role === "OWNER" || user.role === "STAFF") { location.href = "/admin.html"; return; }
}

async function refreshMe() { try { state.user = await api("/api/auth/me"); if (!state.user.authenticated) state.user = null; } catch { state.user = null; } }

// ---------------- drawers/modals ----------------
function openDrawer() { $("drawer").classList.add("open"); $("drawer-overlay").classList.add("open"); }
function closeDrawer() { $("drawer").classList.remove("open"); $("drawer-overlay").classList.remove("open"); }
function closeModal(id) { $(id).classList.add("hidden"); }

// ---------------- init ----------------
async function init() {
    renderCartCount(); renderWishlistCount();

    // drawer + modal wiring
    $("menu-btn").addEventListener("click", openDrawer);
    $("drawer-close").addEventListener("click", closeDrawer);
    $("drawer-overlay").addEventListener("click", closeDrawer);
    $("bag-btn").addEventListener("click", openBag);
    $("bag-close").addEventListener("click", closeBag);
    $("bag-overlay").addEventListener("click", closeBag);
    $("account-btn").addEventListener("click", async () => {
        await refreshMe();
        if (state.user) { routeAfterLogin(state.user); if (state.user.role === "CUSTOMER") { toast(`Signed in as ${state.user.fullName}`); } }
        else openAuth("login");
    });
    $("wishlist-btn").addEventListener("click", async () => {
        await loadServerWishlist(); renderWishlistCount();
        // show wishlist by filtering grid to wished items
        if (!isWishedListShown()) { showWishlist(); }
    });
    document.querySelectorAll("[data-close]").forEach(b => b.addEventListener("click", () => closeModal(b.dataset.close)));
    document.querySelectorAll(".modal-overlay").forEach(o => o.addEventListener("click", e => { if (e.target === o) o.classList.add("hidden"); }));
    document.querySelectorAll(".auth-tab").forEach(t => t.addEventListener("click", () => openAuth(t.dataset.auth)));
    document.querySelectorAll(".drawer-link").forEach(a => a.addEventListener("click", closeDrawer));
    document.querySelectorAll("[data-drawer-cat]").forEach(a => a.addEventListener("click", () => { setCategory(a.dataset.drawerCat || ""); closeDrawer(); }));
    document.querySelectorAll("[data-nav-cat]").forEach(a => a.addEventListener("click", () => setCategory(a.dataset.navCat === "new" ? "" : (a.dataset.navCat || ""))));

    // search
    let searchTimer = null;
    $("search-input").addEventListener("input", () => { clearTimeout(searchTimer); searchTimer = setTimeout(() => { state.search = $("search-input").value.trim(); loadProducts(true); }, 250); });
    $("search-input").addEventListener("keydown", e => { if (e.key === "Enter") { e.preventDefault(); state.search = $("search-input").value.trim(); loadProducts(true); } });
    $("search-btn").addEventListener("click", () => { state.search = $("search-input").value.trim(); loadProducts(true); });
    $("sort-select").addEventListener("change", () => { state.sort = $("sort-select").value; loadProducts(true); });
    $("load-more").addEventListener("click", () => { state.page++; loadProducts(false); });

    // track + checkout + auth
    $("track-form").addEventListener("submit", trackTailoring);
    $("track-login-btn").addEventListener("click", () => openAuth("login"));
    $("checkout-form").addEventListener("submit", submitCheckout);
    $("delivery-type").addEventListener("change", () => $("address-field").classList.toggle("hidden", $("delivery-type").value !== "DELIVERY"));
    document.querySelectorAll('input[name="paymentMode"]').forEach(r => r.addEventListener("change", updatePaymentUi));
    $("login-form").addEventListener("submit", async e => {
        e.preventDefault();
        try {
            const user = await api("/api/auth/login", { method: "POST", body: JSON.stringify({ username: e.target.username.value, password: e.target.password.value }) });
            closeModal("auth-overlay"); state.user = user;
            await syncWishlistOnLogin(); renderWishlistCount();
            routeAfterLogin(user);
            toast(`Welcome, ${user.fullName || user.username}`);
        } catch (err) { toast(err.message); }
    });
    $("forgot-password-btn").addEventListener("click", openPasswordReset);
    $("reset-back-btn").addEventListener("click", () => openAuth("login"));
    $("register-otp-btn").addEventListener("click", () => {
        sendOtp($("register-form").phone.value.trim(), "REGISTER",
            $("register-otp-btn"), $("register-otp-note"));
    });
    $("reset-otp-btn").addEventListener("click", () => {
        const phone = $("reset-form").phone.value.trim();
        sendOtp(phone, "RESET_PASSWORD", $("reset-otp-btn"), $("reset-otp-note"));
    });
    $("register-form").addEventListener("submit", async e => {
        e.preventDefault();
        try {
            const payload = {
                name: e.target.name.value,
                phone: e.target.phone.value.trim(),
                password: e.target.password.value
            };
            if (state.settings?.otpRequired) payload.otp = e.target.otp.value.trim();
            const user = await api("/api/auth/register-customer", { method: "POST", body: JSON.stringify(payload) });
            closeModal("auth-overlay"); state.user = user;
            await syncWishlistOnLogin(); renderWishlistCount();
            routeAfterLogin(user);
        } catch (err) { toast(err.message); }
    });
    $("reset-form").addEventListener("submit", async e => {
        e.preventDefault();
        const form = e.target;
        const phone = form.phone.value.trim();
        try {
            const result = await api("/api/auth/password-reset/confirm", {
                method: "POST",
                body: JSON.stringify({
                    phone,
                    otp: form.otp.value.trim(),
                    newPassword: form.newPassword.value
                })
            });
            toast(result.message || "Password updated. Please log in.");
            form.reset();
            openAuth("login");
            $("login-form").username.value = phone;
        } catch (err) { toast(err.message); }
    });

    // data
    try { state.settings = await api("/api/store/settings"); } catch {}
    applyAuthOptions();
    await loadPaymentOptions();
    try { const home = await api("/api/store/home"); applyHome(home); } catch (e) { console.error(e); }
    await refreshMe();
    await loadServerWishlist();
    renderWishlistCount();
    await loadProducts(true);
}

function applyHome(home) {
    state.settings = state.settings || {};
    const b = home.branding || {};
    if (b.gstPercent != null) state.settings.gstPercent = b.gstPercent;
    state.settings.whatsappCountryCode = b.whatsappCountryCode || "91";
    state.settings.upiId = b.upiId || "";
    state.settings.upiPayeeName = b.upiPayeeName || "Airaa";
    state.settings.shopPhone = b.shopPhone || "";
    $("brand-subtitle").textContent = b.subtitle || "By Airaa Designs";
    $("footer-tagline").textContent = b.shopTagline || "Finest Indian ethnic wear & bespoke tailoring.";
    const info = $("footer-info");
    info.innerHTML = [b.shopPhone ? `☎ ${esc(b.shopPhone)}` : "", b.shopAddress ? `📍 ${esc(b.shopAddress)}` : ""].filter(Boolean).join(" · ");
    state.categories = home.categories || [];
    state.heroBanners = home.heroBanners || [];
    renderCategoryStrip();
    renderHero();
}

// simple wishlist panel toggle
let wishlistShown = false;
function isWishedListShown() { return wishlistShown; }
async function showWishlist() {
    wishlistShown = !wishlistShown;
    if (wishlistShown) {
        const ids = wishlistIds();
        const products = [];
        for (const id of ids) { try { products.push(await api(`/api/store/products/${id}`)); } catch {} }
        state.products = products; renderGrid();
        $("grid-msg").textContent = products.length ? "" : "Your wishlist is empty.";
        document.getElementById("products").scrollIntoView({ behavior: "smooth" });
    } else { loadProducts(true); }
}

// expose for inline handlers
window.closeModal = closeModal;

document.addEventListener("DOMContentLoaded", init);
