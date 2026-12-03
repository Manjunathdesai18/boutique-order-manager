/* =====================================================================
   Boutique & Tailoring Order Manager - front end
   Vanilla JS, no build step. All shop branding now comes from the
   /api/settings endpoint instead of hardcoded constants.
   ===================================================================== */

const STATUS_OPTIONS = ["RECEIVED", "CUTTING", "STITCHING", "READY", "DELIVERED"];
const PAYMENT_MODES = ["CASH", "UPI", "CARD", "BANK_TRANSFER"];
const GARMENT_PRESETS = [
    "Designer Silk Blouse", "Lining Blouse", "Salwar Suit", "Anarkali Kurti",
    "Bridal Lehenga Choli", "Gown", "Saree Fall & Pico", "Alteration"
];

const state = {
    currentView: "dashboard",
    user: { username: "", fullName: "", role: "STAFF" },
    settings: null,
    customersCache: [],
    tailorsCache: [],
    ordersCache: [],
    orderLookup: new Map(),
    inventoryCache: [],
    orderStatusFilter: "ALL",
    orderSearch: "",
    orderQuickFilter: "",
    ordersPage: 0,
    ordersSize: 10,
    ordersTotalPages: 0,
    ordersTotalElements: 0,
    customersPage: 0,
    customersSize: 12,
    customersTotalPages: 0,
    customersTotalElements: 0,
    customerSearch: "",
    activeOrder: null
};

let monthlyChartInstance = null;

/* ------------------------------------------------------------------ */
/* Bootstrap                                                          */
/* ------------------------------------------------------------------ */

document.addEventListener("DOMContentLoaded", () => {
    bindEvents();
    loadPublicBranding();
    checkAuthAndInit();
});

function bindEvents() {
    document.getElementById("login-form").addEventListener("submit", handleLogin);
    document.getElementById("logout-btn").addEventListener("click", handleLogout);
    document.getElementById("chart-range").addEventListener("change", loadMonthlyChart);

    document.querySelectorAll(".nav-btn").forEach(button => {
        button.addEventListener("click", () => switchView(button.dataset.view));
    });

    document.getElementById("sidebar-new-order-btn").addEventListener("click", () => openOrderModal());
    document.getElementById("sidebar-new-customer-btn").addEventListener("click", () => openCustomerModal());

    document.querySelectorAll("#status-tabs .tab-btn").forEach(tab => {
        tab.addEventListener("click", () => {
            document.querySelectorAll("#status-tabs .tab-btn").forEach(item => item.classList.remove("active"));
            tab.classList.add("active");
            state.orderStatusFilter = tab.dataset.status;
            state.ordersPage = 0;
            loadOrders();
        });
    });

    document.getElementById("order-quick-filter").addEventListener("change", event => {
        state.orderQuickFilter = event.target.value;
        state.ordersPage = 0;
        loadOrders();
    });

    document.getElementById("order-search").addEventListener("input", debounce(event => {
        state.orderSearch = event.target.value;
        state.ordersPage = 0;
        loadOrders();
    }, 280));

    document.getElementById("customer-search").addEventListener("input", debounce(event => {
        state.customerSearch = event.target.value;
        state.customersPage = 0;
        loadCustomers();
    }, 280));

    document.getElementById("inventory-search").addEventListener("input", debounce(loadInventory, 250));
    document.getElementById("inventory-category").addEventListener("change", loadInventory);
    document.getElementById("inventory-low-stock").addEventListener("change", loadInventory);

    document.getElementById("order-customer-filter").addEventListener("input", event => {
        populateCustomerSelect(event.target.value);
    });

    document.getElementById("order-form").addEventListener("submit", handleCreateOrder);
    document.getElementById("order-items-container").addEventListener("input", handleOrderItemInput);
    document.getElementById("order-items-container").addEventListener("change", handleOrderItemChange);

    document.getElementById("customer-form").addEventListener("submit", handleSaveCustomer);
    document.getElementById("payment-form").addEventListener("submit", handleRecordPayment);
    document.getElementById("settings-form").addEventListener("submit", handleSaveSettings);
    document.getElementById("password-form").addEventListener("submit", handleChangePassword);
    document.getElementById("tailor-form").addEventListener("submit", handleSaveTailor);
    document.getElementById("inventory-form").addEventListener("submit", handleSaveInventory);
    document.getElementById("stock-form").addEventListener("submit", handleStockAdjustment);
    document.getElementById("user-form").addEventListener("submit", handleCreateUser);

    document.querySelectorAll(".modal-backdrop").forEach(backdrop => {
        backdrop.addEventListener("click", event => {
            if (event.target === backdrop) backdrop.classList.add("hidden");
        });
    });
}

async function loadPublicBranding() {
    try {
        const response = await fetch("/api/public/branding");
        if (!response.ok) return;
        const branding = await response.json();
        document.getElementById("login-shop-name").textContent = branding.shopName || "Boutique Manager";
        document.getElementById("login-shop-tagline").textContent = branding.shopTagline || "Sign in to continue";
    } catch {
        /* The hardcoded fallback in the HTML is perfectly fine here. */
    }
}

/* ------------------------------------------------------------------ */
/* Authentication                                                     */
/* ------------------------------------------------------------------ */

async function checkAuthAndInit() {
    try {
        const response = await fetch("/api/auth/me");
        const data = await response.json();
        if (data.authenticated) {
            applyUser(data);
            await loadSettings();
            hideLoginScreen();
            switchView("dashboard");
            refreshShopOrderBadge();
        } else {
            showLoginScreen();
        }
    } catch {
        showLoginScreen();
    }
}

async function handleLogin(event) {
    event.preventDefault();
    const errorElement = document.getElementById("login-error");
    errorElement.classList.add("hidden");

    const username = document.getElementById("login-username").value.trim();
    const password = document.getElementById("login-password").value;

    try {
        const response = await fetch("/api/auth/login", {
            method: "POST",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify({ username, password })
        });
        const data = await response.json();
        if (!response.ok) {
            throw new Error(data.message || "Invalid credentials");
        }

        document.getElementById("login-form").reset();
        applyUser(data);
        await loadSettings();
        hideLoginScreen();
        showToast(`Welcome back, ${data.fullName || data.username}`, "success");
        switchView("dashboard");
        refreshShopOrderBadge();
    } catch (error) {
        errorElement.textContent = error.message;
        errorElement.classList.remove("hidden");
    }
}

async function handleLogout() {
    await fetch("/api/auth/logout", { method: "POST" });
    state.user = { username: "", fullName: "", role: "STAFF" };
    showLoginScreen();
    showToast("Logged out", "success");
}

function applyUser(data) {
    state.user = {
        username: data.username || "",
        fullName: data.fullName || data.username || "User",
        role: data.role || "STAFF"
    };
    document.getElementById("logged-in-user").textContent =
        state.user.fullName + (state.user.username ? ` · ${state.user.username}` : "");
    document.getElementById("logged-in-role").textContent = state.user.role;
    document.getElementById("users-card").classList.toggle("hidden", state.user.role !== "OWNER");
}

function isOwner() {
    return state.user.role === "OWNER";
}

function showLoginScreen() {
    document.getElementById("login-screen").classList.remove("hidden");
    document.getElementById("login-username").focus();
}

function hideLoginScreen() {
    document.getElementById("login-screen").classList.add("hidden");
}

/* ------------------------------------------------------------------ */
/* API helpers                                                        */
/* ------------------------------------------------------------------ */

async function apiRequest(url, options = {}) {
    const config = {
        headers: { "Content-Type": "application/json" },
        ...options
    };
    const response = await fetch(url, config);

    if (response.status === 401 && !url.startsWith("/api/auth/")) {
        showLoginScreen();
        throw new Error("Session expired. Please sign in again.");
    }
    if (response.status === 204) return null;

    const data = await response.json().catch(() => ({}));
    if (!response.ok) {
        throw new Error(data.message || `Request failed (${response.status})`);
    }
    return data;
}

async function apiUpload(url, formData) {
    const response = await fetch(url, { method: "POST", body: formData });
    if (response.status === 401) {
        showLoginScreen();
        throw new Error("Session expired. Please sign in again.");
    }
    const data = await response.json().catch(() => ({}));
    if (!response.ok) {
        throw new Error(data.message || `Upload failed (${response.status})`);
    }
    return data;
}

/* ------------------------------------------------------------------ */
/* Settings & branding                                                */
/* ------------------------------------------------------------------ */

async function loadSettings() {
    try {
        state.settings = await apiRequest("/api/settings");
        applyBranding();
        fillSettingsForm();
    } catch (error) {
        showToast(error.message, "error");
    }
}

function applyBranding() {
    if (!state.settings) return;
    const name = state.settings.shopName || "Boutique Manager";
    // The sidebar is the fixed Airaa admin shell; the editable shop name is
    // surfaced in the document title and on the Storefront/Settings screens.
    document.getElementById("sidebar-shop-name").textContent = "Airaa Studio";
    document.getElementById("sidebar-shop-tagline").textContent = "Admin Console";
    document.title = name + " · Airaa Studio";
}

function fillSettingsForm() {
    if (!state.settings) return;
    const settings = state.settings;
    document.getElementById("set-shop-name").value = settings.shopName || "";
    document.getElementById("set-tagline").value = settings.shopTagline || "";
    document.getElementById("set-phone").value = settings.shopPhone || "";
    document.getElementById("set-whatsapp-code").value = settings.whatsappCountryCode || "91";
    document.getElementById("set-address").value = settings.shopAddress || "";
    document.getElementById("set-gst").value = settings.gstPercent ?? 0;
    document.getElementById("set-gstin").value = settings.gstin || "";
    document.getElementById("set-upi-id").value = settings.upiId || "";
    document.getElementById("set-upi-name").value = settings.upiPayeeName || "";
    document.getElementById("set-razorpay-key").value = settings.razorpayKeyId || "";
    document.getElementById("set-razorpay-secret").value = "";
    const status = document.getElementById("razorpay-status");
    if (status) {
        const configured = !!settings.razorpayConfigured;
        status.textContent = configured ? "Card payments enabled" : "Not configured";
        status.classList.toggle("ok", configured);
    }

    document.getElementById("set-otp-enabled").checked = !!settings.otpEnabled;
    document.getElementById("set-sms-provider").value = settings.smsProvider || "NONE";
    document.getElementById("set-sms-sender").value = settings.smsSenderId || "";
    document.getElementById("set-sms-key").value = "";
    document.getElementById("set-sms-secret").value = "";
    document.getElementById("set-sms-template").value = settings.smsTemplateId || "";
    const otpStatus = document.getElementById("otp-status");
    if (otpStatus) {
        const smsReady = !!settings.smsConfigured;
        const otpOn = !!settings.otpEnabled;
        otpStatus.textContent = !otpOn ? "Off" : (smsReady ? "OTP active" : "Needs SMS setup");
        otpStatus.classList.toggle("ok", otpOn && smsReady);
        otpStatus.classList.toggle("warn", otpOn && !smsReady);
    }

    document.getElementById("set-email-enabled").checked = !!settings.emailNotificationsEnabled;
    document.getElementById("set-smtp-host").value = settings.smtpHost || "";
    document.getElementById("set-smtp-port").value = settings.smtpPort || 587;
    document.getElementById("set-smtp-username").value = settings.smtpUsername || "";
    document.getElementById("set-smtp-password").value = "";
    document.getElementById("set-smtp-security").value = settings.smtpSecurity || "STARTTLS";
    document.getElementById("set-email-from").value = settings.emailFromAddress || "";
    document.getElementById("set-email-from-name").value = settings.emailFromName || "";
    document.getElementById("set-owner-email").value = settings.ownerEmail || "";
    const emailStatus = document.getElementById("email-status");
    if (emailStatus) {
        const emailOn = !!settings.emailNotificationsEnabled;
        const emailReady = !!settings.emailConfigured;
        emailStatus.textContent = !emailOn ? "Off" : (emailReady ? "Email active" : "Needs SMTP setup");
        emailStatus.classList.toggle("ok", emailOn && emailReady);
        emailStatus.classList.toggle("warn", emailOn && !emailReady);
    }
}

async function handleSaveSettings(event) {
    event.preventDefault();
    const payload = {
        shopName: document.getElementById("set-shop-name").value.trim(),
        shopTagline: document.getElementById("set-tagline").value.trim(),
        shopPhone: document.getElementById("set-phone").value.trim(),
        shopAddress: document.getElementById("set-address").value.trim(),
        whatsappCountryCode: document.getElementById("set-whatsapp-code").value.trim() || "91",
        gstPercent: Number(document.getElementById("set-gst").value || 0),
        gstin: document.getElementById("set-gstin").value.trim(),
        upiId: document.getElementById("set-upi-id").value.trim(),
        upiPayeeName: document.getElementById("set-upi-name").value.trim(),
        razorpayKeyId: document.getElementById("set-razorpay-key").value.trim(),
        razorpayKeySecret: document.getElementById("set-razorpay-secret").value.trim(),
        otpEnabled: document.getElementById("set-otp-enabled").checked,
        smsProvider: document.getElementById("set-sms-provider").value,
        smsApiKey: document.getElementById("set-sms-key").value.trim(),
        smsApiSecret: document.getElementById("set-sms-secret").value.trim(),
        smsSenderId: document.getElementById("set-sms-sender").value.trim(),
        smsTemplateId: document.getElementById("set-sms-template").value.trim(),
        emailNotificationsEnabled: document.getElementById("set-email-enabled").checked,
        smtpHost: document.getElementById("set-smtp-host").value.trim(),
        smtpPort: Number(document.getElementById("set-smtp-port").value || 587),
        smtpUsername: document.getElementById("set-smtp-username").value.trim(),
        smtpPassword: document.getElementById("set-smtp-password").value,
        smtpSecurity: document.getElementById("set-smtp-security").value,
        emailFromAddress: document.getElementById("set-email-from").value.trim(),
        emailFromName: document.getElementById("set-email-from-name").value.trim(),
        ownerEmail: document.getElementById("set-owner-email").value.trim(),
        updatedAt: null
    };
    try {
        state.settings = await apiRequest("/api/settings", {
            method: "PUT",
            body: JSON.stringify(payload)
        });
        applyBranding();
        fillSettingsForm();
        loadNotifications();
        showToast("Boutique settings saved", "success");
    } catch (error) {
        showToast(error.message, "error");
    }
}

async function loadNotifications() {
    const tbody = document.getElementById("notifications-tbody");
    if (!tbody) return;
    try {
        const page = await apiRequest("/api/admin/store/notifications?page=0&size=20");
        const rows = page.content || [];
        if (!rows.length) {
            tbody.innerHTML = `<tr><td colspan="6" class="empty-cell">No emails queued yet. Place a test order after saving your SMTP settings.</td></tr>`;
            return;
        }
        tbody.innerHTML = rows.map(n => {
            const tone = n.status === "SENT" ? "ok" : (n.status === "FAILED" ? "warn" : "");
            const queued = n.createdAt ? new Date(n.createdAt).toLocaleString("en-IN", { dateStyle: "medium", timeStyle: "short" }) : "";
            const error = n.lastError ? `<div class="muted small">${escapeHtml(n.lastError)}</div>` : "";
            const retry = (n.status === "FAILED" || n.status === "SKIPPED")
                ? `<button class="btn btn-sm btn-outline" type="button" onclick="retryNotification(${n.id})">Retry</button>`
                : "";
            return `<tr>
                <td data-label="Queued">${escapeHtml(queued)}</td>
                <td data-label="To">${escapeHtml(n.recipient || "")}</td>
                <td data-label="Subject">${escapeHtml(n.subject || "")}${error}</td>
                <td data-label="Order">${escapeHtml(n.relatedOrder || "")}</td>
                <td data-label="Status"><span class="setup-pill ${tone}">${escapeHtml(n.status || "")}</span></td>
                <td data-label="Actions">${retry}</td>
            </tr>`;
        }).join("");
    } catch (error) {
        tbody.innerHTML = `<tr><td colspan="6" class="empty-cell">${escapeHtml(error.message)}</td></tr>`;
    }
}

async function retryNotification(id) {
    try {
        await apiRequest(`/api/admin/store/notifications/${id}/retry`, { method: "POST" });
        showToast("Email queued for retry", "success");
        loadNotifications();
    } catch (error) {
        showToast(error.message, "error");
    }
}

async function sendTestEmail() {
    const fallback = state.settings?.ownerEmail || state.settings?.emailFromAddress || "";
    const to = prompt("Send a test email to:", fallback);
    if (to === null) return;
    try {
        const result = await apiRequest("/api/admin/store/notifications/test", {
            method: "POST",
            body: JSON.stringify({ to: to.trim() })
        });
        showToast(result.message || "Test email sent", "success");
    } catch (error) {
        showToast(error.message, "error");
    }
}

async function handleChangePassword(event) {
    event.preventDefault();
    const currentPassword = document.getElementById("pwd-current").value;
    const newPassword = document.getElementById("pwd-new").value;
    const confirmPassword = document.getElementById("pwd-confirm").value;

    if (newPassword !== confirmPassword) {
        showToast("New password and confirmation do not match", "error");
        return;
    }
    try {
        await apiRequest("/api/auth/change-password", {
            method: "POST",
            body: JSON.stringify({ currentPassword, newPassword })
        });
        document.getElementById("password-form").reset();
        showToast("Password updated", "success");
    } catch (error) {
        showToast(error.message, "error");
    }
}

/* ------------------------------------------------------------------ */
/* View routing                                                       */
/* ------------------------------------------------------------------ */

function switchView(viewName) {
    state.currentView = viewName;
    document.querySelectorAll(".view").forEach(view => view.classList.remove("active"));
    const target = document.getElementById(`${viewName}-view`);
    if (target) target.classList.add("active");

    document.querySelectorAll(".nav-btn").forEach(button => {
        button.classList.toggle("active", button.dataset.view === viewName);
    });

    if (viewName === "dashboard") loadDashboard();
    if (viewName === "orders") loadOrders();
    if (viewName === "shop-orders") loadShopOrders();
    if (viewName === "customers") loadCustomers();
    if (viewName === "tailors") loadTailors();
    if (viewName === "inventory") loadInventory();
    if (viewName === "storefront") loadStorefront();
    if (viewName === "settings") {
        loadSettings();
        loadNotifications();
        if (isOwner()) loadUsers();
    }
}

function refreshCurrentView() {
    if (state.currentView === "dashboard") loadDashboard();
    if (state.currentView === "orders") loadOrders();
    if (state.currentView === "shop-orders") loadShopOrders();
    if (state.currentView === "customers") loadCustomers();
    if (state.currentView === "tailors") loadTailors();
    if (state.currentView === "inventory") loadInventory();
    if (state.currentView === "settings" && isOwner()) loadUsers();
    if (state.currentView === "settings") loadNotifications();
}

/* ------------------------------------------------------------------ */
/* Dashboard                                                          */
/* ------------------------------------------------------------------ */

async function loadDashboard() {
    try {
        const months = document.getElementById("chart-range")?.value || 6;
        const [summary, urgentPage, monthlyData] = await Promise.all([
            apiRequest("/api/dashboard/summary"),
            apiRequest("/api/orders?filter=urgent&size=8"),
            apiRequest(`/api/dashboard/monthly?months=${months}`)
        ]);

        document.getElementById("kpi-active").textContent = summary.activeOrders;
        document.getElementById("kpi-due-today").textContent = summary.dueToday;
        document.getElementById("kpi-overdue").textContent = summary.overdueOrders;
        document.getElementById("kpi-ready").textContent = summary.readyForPickup;
        document.getElementById("kpi-trials").textContent = summary.trialDueNext3Days ?? 0;
        document.getElementById("kpi-balance").textContent = formatCurrency(summary.totalPendingBalance);

        apiRequest("/api/admin/store/orders?page=0&size=1").then(page => {
            const el = document.getElementById("kpi-online-orders");
            if (el) el.textContent = page.totalElements ?? 0;
        }).catch(() => {});

        renderMonthlyChart(monthlyData);
        renderUrgentTable(urgentPage.content || []);
    } catch (error) {
        showToast(error.message, "error");
    }
}

async function loadMonthlyChart() {
    try {
        const months = document.getElementById("chart-range").value;
        const monthlyData = await apiRequest(`/api/dashboard/monthly?months=${months}`);
        renderMonthlyChart(monthlyData);
    } catch (error) {
        showToast(error.message, "error");
    }
}

function renderMonthlyChart(data) {
    const canvas = document.getElementById("monthly-chart");
    if (!canvas || typeof Chart === "undefined") return;

    if (monthlyChartInstance) monthlyChartInstance.destroy();

    monthlyChartInstance = new Chart(canvas, {
        type: "bar",
        data: {
            labels: data.map(item => item.month),
            datasets: [
                {
                    label: "Collected (₹)",
                    data: data.map(item => item.totalCollected),
                    backgroundColor: "rgba(5, 150, 105, 0.8)",
                    borderRadius: 6,
                    stack: "revenue",
                    yAxisID: "y"
                },
                {
                    label: "Pending Balance (₹)",
                    data: data.map(item => item.pendingBalance),
                    backgroundColor: "rgba(217, 119, 6, 0.75)",
                    borderRadius: 6,
                    stack: "revenue",
                    yAxisID: "y"
                },
                {
                    label: "Orders",
                    type: "line",
                    data: data.map(item => item.orderCount),
                    borderColor: "#881337",
                    backgroundColor: "#881337",
                    borderWidth: 2.5,
                    tension: 0.3,
                    pointRadius: 4,
                    yAxisID: "y1"
                }
            ]
        },
        options: {
            responsive: true,
            maintainAspectRatio: false,
            interaction: { mode: "index", intersect: false },
            plugins: {
                legend: { position: "bottom" },
                tooltip: {
                    callbacks: {
                        label(context) {
                            if (context.dataset.yAxisID === "y1") {
                                return `${context.dataset.label}: ${context.parsed.y}`;
                            }
                            return `${context.dataset.label}: ${formatCurrency(context.parsed.y)}`;
                        }
                    }
                }
            },
            scales: {
                x: { stacked: true },
                y: { stacked: true, beginAtZero: true, title: { display: true, text: "Revenue (₹)" } },
                y1: {
                    position: "right",
                    beginAtZero: true,
                    grid: { drawOnChartArea: false },
                    ticks: { precision: 0 },
                    title: { display: true, text: "Orders" }
                }
            }
        }
    });
}

function renderUrgentTable(orders) {
    const tbody = document.getElementById("urgent-orders-tbody");
    if (!orders.length) {
        tbody.innerHTML = `<tr><td colspan="7" class="empty-cell">No overdue or upcoming deliveries in the next 3 days.</td></tr>`;
        return;
    }
    orders.forEach(order => state.orderLookup.set(order.id, order));

    tbody.innerHTML = orders.map(order => `
        <tr class="${order.overdue ? "row-overdue" : ""}">
            <td data-label="Order"><strong>${escapeHtml(order.orderNumber)}</strong></td>
            <td data-label="Customer">
                <strong>${escapeHtml(order.customerName)}</strong>
                <span class="meta-text">${escapeHtml(order.customerPhone)}</span>
            </td>
            <td data-label="Garments">${garmentSummaryHtml(order)}</td>
            <td data-label="Fit / Delivery">
                ${order.trialDate ? `<span class="meta-text">Fit: <strong>${formatDate(order.trialDate)}</strong></span>` : ""}
                ${formatDate(order.deliveryDate)}
                ${order.overdue ? `<br><span class="badge-overdue">OVERDUE</span>` : ""}
            </td>
            <td data-label="Balance">${balanceBadge(order)}</td>
            <td data-label="Status">${buildStatusSelect(order)}</td>
            <td data-label="Actions">
                <div class="action-group">
                    <button class="btn btn-sm btn-outline" onclick="openOrderDetail(${order.id})">Open</button>
                    <button class="btn btn-sm btn-whatsapp" onclick="sendWhatsAppReminder(${order.id})">💬</button>
                    ${order.balanceAmount > 0 ? `<button class="btn btn-sm btn-outline" onclick="openPaymentModal(${order.id})">₹ Pay</button>` : ""}
                </div>
            </td>
        </tr>
    `).join("");
}

/* ------------------------------------------------------------------ */
/* Orders list                                                        */
/* ------------------------------------------------------------------ */

async function loadOrders() {
    try {
        const params = orderQueryParams();
        params.append("page", state.ordersPage);
        params.append("size", state.ordersSize);

        const page = await apiRequest(`/api/orders?${params.toString()}`);
        state.ordersCache = page.content || [];
        state.ordersTotalPages = page.totalPages;
        state.ordersTotalElements = page.totalElements;
        if (state.ordersPage >= page.totalPages && page.totalPages > 0) {
            state.ordersPage = page.totalPages - 1;
            return loadOrders();
        }
        renderOrdersTable(state.ordersCache);
        renderOrdersPagination(page);
    } catch (error) {
        showToast(error.message, "error");
    }
}

function orderQueryParams() {
    const params = new URLSearchParams();
    if (state.orderStatusFilter !== "ALL") params.append("status", state.orderStatusFilter);
    if (state.orderSearch.trim()) params.append("search", state.orderSearch.trim());
    if (state.orderQuickFilter) params.append("filter", state.orderQuickFilter);
    return params;
}

function renderOrdersTable(orders) {
    const tbody = document.getElementById("orders-tbody");
    if (!orders.length) {
        tbody.innerHTML = `<tr><td colspan="7" class="empty-cell">No matching orders found. Create a new order slip to get started.</td></tr>`;
        return;
    }
    orders.forEach(order => state.orderLookup.set(order.id, order));

    tbody.innerHTML = orders.map(order => `
        <tr class="${order.overdue ? "row-overdue" : ""}">
            <td data-label="Order">
                <button class="link-button" onclick="openOrderDetail(${order.id})"><strong>${escapeHtml(order.orderNumber)}</strong></button>
                <span class="meta-text">Booked: ${formatDate(order.orderDate)}</span>
            </td>
            <td data-label="Customer">
                <strong>${escapeHtml(order.customerName)}</strong>
                <span class="meta-text">${escapeHtml(order.customerPhone)}</span>
            </td>
            <td data-label="Garments">${garmentSummaryHtml(order)}</td>
            <td data-label="Fit / Delivery">
                ${order.trialDate ? `<span class="meta-text">Fit: <strong>${formatDate(order.trialDate)}</strong></span>` : ""}
                ${formatDate(order.deliveryDate)}
                ${order.overdue ? `<br><span class="badge-overdue">OVERDUE</span>` : ""}
            </td>
            <td data-label="Total / Paid / Balance">
                <div>Total: <strong>${formatCurrency(order.totalPrice)}</strong></div>
                <span class="meta-text">Paid: ${formatCurrency(order.advancePaid)}</span>
                <div>${balanceBadge(order)}</div>
            </td>
            <td data-label="Status">${buildStatusSelect(order)}</td>
            <td data-label="Actions">
                <div class="action-group">
                    <button class="btn btn-sm btn-outline" onclick="openOrderDetail(${order.id})">Open</button>
                    <button class="btn btn-sm btn-whatsapp" onclick="sendWhatsAppReminder(${order.id})">💬</button>
                    ${order.balanceAmount > 0 ? `<button class="btn btn-sm btn-outline" onclick="openPaymentModal(${order.id})">₹ Pay</button>` : ""}
                    <button class="btn btn-sm btn-outline" onclick="openReceiptModal(${order.id})">🖨</button>
                    <button class="btn btn-sm btn-danger" onclick="deleteOrder(${order.id})">Delete</button>
                </div>
            </td>
        </tr>
    `).join("");
}

function renderOrdersPagination(page) {
    const container = document.getElementById("orders-pagination");
    const from = page.totalElements === 0 ? 0 : page.page * page.size + 1;
    const to = Math.min(page.totalElements, (page.page + 1) * page.size);
    container.innerHTML = `
        <span class="pagination-info">Showing ${from}–${to} of ${page.totalElements} orders</span>
        <div class="pagination-actions">
            <label class="meta-text">Rows
                <select class="range-select" onchange="changeOrderPageSize(this.value)">
                    <option value="10" ${state.ordersSize === 10 ? "selected" : ""}>10</option>
                    <option value="20" ${state.ordersSize === 20 ? "selected" : ""}>20</option>
                    <option value="50" ${state.ordersSize === 50 ? "selected" : ""}>50</option>
                </select>
            </label>
            <button class="btn btn-sm btn-outline" ${page.page === 0 ? "disabled" : ""} onclick="changeOrdersPage(-1)">Previous</button>
            <span class="meta-text">Page ${page.totalPages === 0 ? 0 : page.page + 1} of ${page.totalPages}</span>
            <button class="btn btn-sm btn-outline" ${page.last ? "disabled" : ""} onclick="changeOrdersPage(1)">Next</button>
        </div>
    `;
}

function changeOrdersPage(delta) {
    state.ordersPage = Math.max(0, state.ordersPage + delta);
    loadOrders();
}

function changeOrderPageSize(value) {
    state.ordersSize = Number(value);
    state.ordersPage = 0;
    loadOrders();
}

async function exportOrdersCsv() {
    try {
        const params = orderQueryParams();
        const response = await fetch(`/api/orders/export?${params.toString()}`);
        if (response.status === 401) {
            showLoginScreen();
            throw new Error("Session expired. Please sign in again.");
        }
        if (!response.ok) throw new Error("Failed to export orders CSV");

        const blob = await response.blob();
        const url = window.URL.createObjectURL(blob);
        const link = document.createElement("a");
        link.href = url;
        link.download = `boutique-orders-${new Date().toISOString().split("T")[0]}.csv`;
        document.body.appendChild(link);
        link.click();
        link.remove();
        window.URL.revokeObjectURL(url);
        showToast("Orders exported to CSV", "success");
    } catch (error) {
        showToast(error.message, "error");
    }
}

function buildStatusSelect(order) {
    const options = STATUS_OPTIONS.map(status =>
        `<option value="${status}" ${order.status === status ? "selected" : ""}>${status}</option>`
    ).join("");
    return `<select class="status-select status-${order.status}" onchange="updateOrderStatus(${order.id}, this.value)">${options}</select>`;
}

async function updateOrderStatus(orderId, newStatus) {
    try {
        await apiRequest(`/api/orders/${orderId}/status`, {
            method: "PATCH",
            body: JSON.stringify({ status: newStatus })
        });
        showToast(`Order status updated to ${newStatus}`, "success");
        if (state.activeOrder && state.activeOrder.id === orderId) await refreshOrderDetail(orderId);
        refreshCurrentView();
    } catch (error) {
        showToast(error.message, "error");
        refreshCurrentView();
    }
}

function garmentSummaryHtml(order) {
    if (order.items && order.items.length) {
        return order.items.map(item => `
            <div class="garment-line">
                <span>${item.quantity} × ${escapeHtml(item.garmentType)}</span>
                <span class="mini-status status-${item.status}">${item.status}</span>
                ${item.tailorName ? `<span class="meta-text">✂ ${escapeHtml(item.tailorName)}</span>` : ""}
            </div>
        `).join("");
    }
    return `<strong>${escapeHtml(order.garmentType || "Tailoring Order")}</strong>`;
}

function balanceBadge(order) {
    return order.balanceAmount > 0
        ? `<span class="badge-due">Bal: ${formatCurrency(order.balanceAmount)}</span>`
        : `<span class="badge-paid">Fully Paid</span>`;
}

async function deleteOrder(orderId) {
    const order = state.orderLookup.get(orderId);
    const label = order ? order.orderNumber : `#${orderId}`;
    if (!confirm(`Delete order ${label}? This cannot be undone.`)) return;
    try {
        await apiRequest(`/api/orders/${orderId}`, { method: "DELETE" });
        showToast(`Order ${label} deleted`, "success");
        refreshCurrentView();
    } catch (error) {
        showToast(error.message, "error");
    }
}

/* ------------------------------------------------------------------ */
/* New order modal (multi-item)                                       */
/* ------------------------------------------------------------------ */

async function openOrderModal(preselectedCustomerId = null) {
    try {
        const [customersPage, tailors] = await Promise.all([
            apiRequest("/api/customers?size=100"),
            apiRequest("/api/tailors")
        ]);
        state.customersCache = customersPage.content || [];
        state.tailorsCache = tailors;

        document.getElementById("order-form").reset();
        document.getElementById("order-customer-filter").value = "";
        document.getElementById("order-items-container").innerHTML = "";
        populateCustomerSelect("", preselectedCustomerId);
        addOrderItemRow();
        addOrderItemRow();

        const today = new Date();
        const trial = new Date(today);
        trial.setDate(trial.getDate() + 3);
        const delivery = new Date(today);
        delivery.setDate(delivery.getDate() + 7);
        document.getElementById("order-trial-date").value = toISODate(trial);
        document.getElementById("order-delivery-date").value = toISODate(delivery);
        document.getElementById("order-advance").value = 0;
        recalculateOrderTotals();
        openModal("order-modal");
    } catch (error) {
        showToast("Failed to prepare the order form: " + error.message, "error");
    }
}

function populateCustomerSelect(filterText = "", selectedId = null) {
    const select = document.getElementById("order-customer-id");
    const query = String(filterText || "").trim().toLowerCase();
    const filtered = state.customersCache.filter(customer =>
        customer.name.toLowerCase().includes(query) || customer.phone.includes(query)
    );

    if (!filtered.length) {
        select.innerHTML = `<option value="">No matching customers found</option>`;
        return;
    }
    select.innerHTML = `<option value="">-- Select Customer --</option>` + filtered.map(customer =>
        `<option value="${customer.id}" ${Number(selectedId) === customer.id ? "selected" : ""}>${escapeHtml(customer.name)} (${escapeHtml(customer.phone)})</option>`
    ).join("");
}

function addOrderItemRow(item = {}) {
    const container = document.getElementById("order-items-container");
    const row = document.createElement("div");
    row.className = "order-item-row";

    const tailorOptions = [`<option value="">Unassigned</option>`]
        .concat(state.tailorsCache
            .filter(tailor => tailor.active)
            .map(tailor => `<option value="${tailor.id}" ${Number(item.tailorId) === tailor.id ? "selected" : ""}>${escapeHtml(tailor.name)}</option>`))
        .join("");

    row.innerHTML = `
        <div class="form-group item-garment-group">
            <label>Garment *</label>
            <input type="text" class="item-garment" list="garment-presets" placeholder="e.g., Silk Blouse" value="${escapeHtml(item.garmentType || "")}" required>
        </div>
        <div class="form-group">
            <label>Qty *</label>
            <input type="number" class="item-qty" min="1" value="${item.quantity || 1}" required>
        </div>
        <div class="form-group">
            <label>Unit ₹ *</label>
            <input type="number" class="item-price" min="0.01" step="0.01" value="${item.unitPrice || ""}" required>
        </div>
        <div class="form-group">
            <label>Tailor</label>
            <select class="item-tailor">${tailorOptions}</select>
        </div>
        <div class="form-group">
            <label>Wage ₹/pc</label>
            <input type="number" class="item-wage" min="0" step="0.01" value="${item.tailorWage || ""}" placeholder="Piece rate">
        </div>
        <div class="form-group item-fabric-group">
            <label>Fabric / Note</label>
            <input type="text" class="item-fabric" value="${escapeHtml(item.fabricDetails || "")}" placeholder="Fabric, colour, design note">
        </div>
        <button type="button" class="btn btn-sm btn-danger remove-item-btn" onclick="removeOrderItemRow(this)">✕</button>
    `;
    container.appendChild(row);
    recalculateOrderTotals();
}

function removeOrderItemRow(button) {
    const rows = document.querySelectorAll("#order-items-container .order-item-row");
    if (rows.length <= 1) {
        showToast("An order needs at least one garment item", "error");
        return;
    }
    button.closest(".order-item-row").remove();
    recalculateOrderTotals();
}

function handleOrderItemInput() {
    recalculateOrderTotals();
}

function handleOrderItemChange(event) {
    if (event.target.classList.contains("item-tailor")) {
        const row = event.target.closest(".order-item-row");
        const tailorId = Number(event.target.value);
        const tailor = state.tailorsCache.find(candidate => candidate.id === tailorId);
        const wageInput = row.querySelector(".item-wage");
        if (tailor && wageInput && !wageInput.value) {
            wageInput.value = tailor.defaultPieceRate ?? 0;
        }
    }
    recalculateOrderTotals();
}

function recalculateOrderTotals() {
    let subtotal = 0;
    document.querySelectorAll("#order-items-container .order-item-row").forEach(row => {
        const qty = Number(row.querySelector(".item-qty").value || 0);
        const price = Number(row.querySelector(".item-price").value || 0);
        subtotal += qty * price;
    });

    const gstPercent = Number(state.settings?.gstPercent || 0);
    const gstAmount = roundMoney(subtotal * gstPercent / 100);
    const total = roundMoney(subtotal + gstAmount);

    document.getElementById("order-subtotal").textContent = formatCurrency(subtotal);
    document.getElementById("order-gst-percent").textContent = gstPercent;
    document.getElementById("order-gst-amount").textContent = formatCurrency(gstAmount);
    document.getElementById("order-total-display").textContent = formatCurrency(total);

    const advanceInput = document.getElementById("order-advance");
    if (Number(advanceInput.value || 0) > total) {
        advanceInput.value = total;
    }
}

async function handleCreateOrder(event) {
    event.preventDefault();

    const customerId = Number(document.getElementById("order-customer-id").value);
    if (!customerId) {
        showToast("Please select a customer", "error");
        return;
    }

    const items = [];
    let invalidRow = false;
    document.querySelectorAll("#order-items-container .order-item-row").forEach(row => {
        const garmentType = row.querySelector(".item-garment").value.trim();
        const quantity = Number(row.querySelector(".item-qty").value || 1);
        const unitPrice = Number(row.querySelector(".item-price").value || 0);
        if (!garmentType || unitPrice <= 0) {
            invalidRow = true;
            return;
        }
        items.push({
            garmentType,
            quantity,
            unitPrice,
            fabricDetails: row.querySelector(".item-fabric").value.trim(),
            designNotes: "",
            tailorId: row.querySelector(".item-tailor").value
                ? Number(row.querySelector(".item-tailor").value)
                : null,
            tailorWage: row.querySelector(".item-wage").value
                ? Number(row.querySelector(".item-wage").value)
                : null
        });
    });

    if (invalidRow || !items.length) {
        showToast("Each garment needs a name and a unit price", "error");
        return;
    }

    const trialDate = document.getElementById("order-trial-date").value || null;
    const deliveryDate = document.getElementById("order-delivery-date").value;
    if (trialDate && deliveryDate && trialDate > deliveryDate) {
        showToast("Trial date must be on or before the delivery date", "error");
        return;
    }

    const payload = {
        customerId,
        fabricDetails: document.getElementById("order-fabric").value.trim(),
        designNotes: document.getElementById("order-notes").value.trim(),
        trialDate,
        deliveryDate,
        items,
        advancePaid: Number(document.getElementById("order-advance").value || 0),
        advancePaymentMode: document.getElementById("order-advance-mode").value,
        advanceReference: document.getElementById("order-advance-ref").value.trim() || null,
        advanceNote: null
    };

    try {
        const created = await apiRequest("/api/orders", {
            method: "POST",
            body: JSON.stringify(payload)
        });
        closeModal("order-modal");
        showToast(`Order ${created.orderNumber} created`, "success");
        refreshCurrentView();
        if (state.currentView === "orders") openOrderDetail(created.id);
    } catch (error) {
        showToast(error.message, "error");
    }
}

/* ------------------------------------------------------------------ */
/* Order detail (items, photos, ledger, QR)                           */
/* ------------------------------------------------------------------ */

async function openOrderDetail(orderId) {
    try {
        const order = await apiRequest(`/api/orders/${orderId}`);
        state.activeOrder = order;
        renderOrderDetail(order);
        openModal("order-detail-modal");
    } catch (error) {
        showToast(error.message, "error");
    }
}

async function refreshOrderDetail(orderId) {
    try {
        const order = await apiRequest(`/api/orders/${orderId}`);
        state.activeOrder = order;
        renderOrderDetail(order);
    } catch (error) {
        showToast(error.message, "error");
    }
}

function renderOrderDetail(order) {
    document.getElementById("order-detail-title").textContent =
        `${order.orderNumber} · ${order.customerName}`;

    const itemsRows = order.items.length
        ? order.items.map(item => `
            <tr>
                <td>
                    <strong>${escapeHtml(item.garmentType)}</strong>
                    ${item.fabricDetails ? `<span class="meta-text">${escapeHtml(item.fabricDetails)}</span>` : ""}
                </td>
                <td>${item.quantity}</td>
                <td>${formatCurrency(item.unitPrice)}</td>
                <td>${formatCurrency(item.lineTotal)}</td>
                <td>
                    <select class="status-select status-${item.status}" onchange="updateItemStatus(${order.id}, ${item.id}, this.value)">
                        ${STATUS_OPTIONS.map(status => `<option value="${status}" ${item.status === status ? "selected" : ""}>${status}</option>`).join("")}
                    </select>
                </td>
                <td>
                    <select id="item-tailor-${item.id}" class="status-select">
                        <option value="">Unassigned</option>
                        ${state.tailorsCache.filter(tailor => tailor.active).map(tailor =>
                            `<option value="${tailor.id}" ${item.tailorId === tailor.id ? "selected" : ""}>${escapeHtml(tailor.name)}</option>`).join("")}
                    </select>
                    <input id="item-wage-${item.id}" class="wage-input" type="number" min="0" step="0.01"
                           value="${item.tailorWage ?? 0}" title="Piece rate for this garment">
                    <button class="btn btn-sm btn-outline" onclick="saveItemAssignment(${order.id}, ${item.id})">Save</button>
                </td>
            </tr>
        `).join("")
        : `<tr><td colspan="6" class="empty-cell">No garment line items on this order.</td></tr>`;

    const paymentRows = order.payments.length
        ? order.payments.map(payment => `
            <tr>
                <td>${formatDateTime(payment.paidAt)}</td>
                <td><span class="mode-pill">${payment.paymentMode}</span></td>
                <td>${formatCurrency(payment.amount)}</td>
                <td>${escapeHtml(payment.referenceNumber || "—")}</td>
                <td>${escapeHtml(payment.note || "—")}</td>
            </tr>
        `).join("")
        : `<tr><td colspan="5" class="empty-cell">No payments recorded yet.</td></tr>`;

    const photosHtml = order.photos.length
        ? order.photos.map(photo => `
            <figure class="photo-card">
                <img src="${photo.url}" alt="${escapeHtml(photo.caption || photo.fileName)}">
                <figcaption>
                    <span>${escapeHtml(photo.caption || photo.fileName)}</span>
                    <button class="btn btn-sm btn-danger" onclick="deleteOrderPhoto(${order.id}, ${photo.id})">Remove</button>
                </figcaption>
            </figure>
        `).join("")
        : `<p class="meta-text">No design reference photos attached yet.</p>`;

    const snapshot = order.measurementSnapshot;
    const snapshotHtml = snapshot
        ? `<div class="detail-meas-grid">
                ${measurementBoxes(snapshot).map(box => `
                    <div class="detail-meas-box"><span>${box.label}</span><strong>${box.value}</strong></div>
                `).join("")}
           </div>
           ${snapshot.notes ? `<p class="meta-text">Fit note: ${escapeHtml(snapshot.notes)}</p>` : ""}
           <p class="meta-text">Frozen on ${formatDateTime(snapshot.updatedAt)}</p>`
        : `<p class="meta-text">No measurement snapshot captured for this order.</p>`;

    const qrHtml = order.upiQrDataUri
        ? `<div class="upi-qr-box">
                <img src="${order.upiQrDataUri}" alt="UPI payment QR code">
                <div>
                    <strong>Scan to pay ${formatCurrency(order.balanceAmount)}</strong>
                    <span class="meta-text">UPI ID: ${escapeHtml(state.settings?.upiId || "")}</span>
                </div>
           </div>`
        : `<p class="meta-text">Configure a UPI ID in Settings to show a payment QR on receipts.</p>`;

    document.getElementById("order-detail-body").innerHTML = `
        <div class="detail-summary">
            <div>
                <span class="meta-text">Customer</span>
                <strong>${escapeHtml(order.customerName)}</strong>
                <span class="meta-text">📞 ${escapeHtml(order.customerPhone)}</span>
            </div>
            <div>
                <span class="meta-text">Booking</span>
                <strong>${formatDate(order.orderDate)}</strong>
            </div>
            <div>
                <span class="meta-text">Total / Paid / Balance</span>
                <strong>${formatCurrency(order.totalPrice)}</strong>
                <span class="meta-text">Paid ${formatCurrency(order.advancePaid)} · ${balanceBadge(order)}</span>
            </div>
            <div class="detail-actions">
                <button class="btn btn-sm btn-outline" onclick="openReceiptModal(${order.id})">🖨 Receipt</button>
                <button class="btn btn-sm btn-whatsapp" onclick="sendWhatsAppReminder(${order.id})">💬 WhatsApp</button>
                ${order.balanceAmount > 0 ? `<button class="btn btn-sm btn-primary" onclick="openPaymentModal(${order.id})">₹ Record Payment</button>` : ""}
            </div>
        </div>

        <h4 class="section-divider">Schedule &amp; Slip Notes</h4>
        <div class="form-row">
            <div class="form-group">
                <label>Trial / Fitting Date</label>
                <input type="date" id="od-trial" value="${order.trialDate || ""}">
            </div>
            <div class="form-group">
                <label>Delivery Date</label>
                <input type="date" id="od-delivery" value="${order.deliveryDate || ""}">
            </div>
        </div>
        <div class="form-row">
            <div class="form-group">
                <label>Fabric / Material</label>
                <input type="text" id="od-fabric" value="${escapeHtml(order.fabricDetails || "")}">
            </div>
            <div class="form-group">
                <label>Design Notes</label>
                <input type="text" id="od-notes" value="${escapeHtml(order.designNotes || "")}">
            </div>
        </div>
        <button class="btn btn-sm btn-outline" onclick="saveOrderDates(${order.id})">Save Slip Details</button>

        <h4 class="section-divider">Garment Line Items</h4>
        <div class="table-wrap">
            <table>
                <thead>
                    <tr><th>Garment</th><th>Qty</th><th>Rate</th><th>Line Total</th><th>Stitching Status</th><th>Tailor / Wage</th></tr>
                </thead>
                <tbody>${itemsRows}</tbody>
            </table>
        </div>

        <h4 class="section-divider">Payment Ledger</h4>
        <div class="table-wrap">
            <table>
                <thead><tr><th>Date</th><th>Mode</th><th>Amount</th><th>Reference</th><th>Note</th></tr></thead>
                <tbody>${paymentRows}</tbody>
            </table>
        </div>

        <div class="totals-panel compact">
            <div class="totals-row"><span>Subtotal</span><span>${formatCurrency(order.subtotalAmount)}</span></div>
            <div class="totals-row"><span>GST (${order.gstPercent ?? 0}%)</span><span>${formatCurrency(order.gstAmount)}</span></div>
            <div class="totals-row"><span>Total</span><strong>${formatCurrency(order.totalPrice)}</strong></div>
            <div class="totals-row"><span>Paid</span><span>${formatCurrency(order.advancePaid)}</span></div>
            <div class="totals-row total"><span>Balance Due</span><strong>${formatCurrency(order.balanceAmount)}</strong></div>
        </div>
        ${qrHtml}

        <h4 class="section-divider">Measurement Snapshot (this order)</h4>
        ${snapshotHtml}

        <h4 class="section-divider">Design Reference Photos</h4>
        <div class="photo-grid">${photosHtml}</div>
        <div class="photo-upload">
            <input type="file" id="order-photo-file" accept="image/*">
            <input type="text" id="order-photo-caption" placeholder="Caption e.g., neck design, sleeve pattern">
            <button class="btn btn-sm btn-primary" onclick="uploadOrderPhoto(${order.id})">Upload Photo</button>
        </div>
    `;
}

function measurementBoxes(measurement) {
    return [
        { label: "Bust", value: measurement.bust },
        { label: "Waist", value: measurement.waist },
        { label: "Hip", value: measurement.hip },
        { label: "Shoulder", value: measurement.shoulder },
        { label: "Sleeve", value: measurement.sleeveLength },
        { label: "Armhole", value: measurement.armhole },
        { label: "Blouse Len", value: measurement.blouseLength },
        { label: "Kurti Len", value: measurement.kurtiLength },
        { label: "Front Neck", value: measurement.frontNeckDepth },
        { label: "Back Neck", value: measurement.backNeckDepth },
        { label: "Apex / Dart", value: measurement.apexPoint },
        { label: "Blouse Waist", value: measurement.blouseWaist },
        { label: "Waist→Knee", value: measurement.waistToKnee },
        { label: "Salwar Len", value: measurement.salwarLength },
        { label: "Palazzo Len", value: measurement.palazzoLength },
        { label: "Bottom Round", value: measurement.bottomRound },
        { label: "Lehenga Len", value: measurement.lehengaLength }
    ].map(box => ({
        label: box.label,
        value: box.value != null ? `${box.value}"` : "—"
    }));
}

async function updateItemStatus(orderId, itemId, status) {
    try {
        await apiRequest(`/api/orders/${orderId}/items/${itemId}/status`, {
            method: "PATCH",
            body: JSON.stringify({ status })
        });
        showToast(`Garment moved to ${status}`, "success");
        await refreshOrderDetail(orderId);
        refreshCurrentView();
    } catch (error) {
        showToast(error.message, "error");
        refreshOrderDetail(orderId);
    }
}

async function saveItemAssignment(orderId, itemId) {
    const tailorId = document.getElementById(`item-tailor-${itemId}`).value;
    const wage = document.getElementById(`item-wage-${itemId}`).value;
    try {
        await apiRequest(`/api/orders/${orderId}/items/${itemId}/tailor`, {
            method: "PATCH",
            body: JSON.stringify({
                tailorId: tailorId ? Number(tailorId) : null,
                tailorWage: wage === "" ? null : Number(wage)
            })
        });
        showToast("Tailor assignment saved", "success");
        await refreshOrderDetail(orderId);
        if (state.currentView === "tailors") loadTailors();
    } catch (error) {
        showToast(error.message, "error");
    }
}

async function saveOrderDates(orderId) {
    const payload = {
        trialDate: document.getElementById("od-trial").value || null,
        deliveryDate: document.getElementById("od-delivery").value || null,
        fabricDetails: document.getElementById("od-fabric").value.trim(),
        designNotes: document.getElementById("od-notes").value.trim()
    };
    try {
        await apiRequest(`/api/orders/${orderId}`, {
            method: "PATCH",
            body: JSON.stringify(payload)
        });
        showToast("Order slip details saved", "success");
        await refreshOrderDetail(orderId);
        refreshCurrentView();
    } catch (error) {
        showToast(error.message, "error");
    }
}

async function uploadOrderPhoto(orderId) {
    const fileInput = document.getElementById("order-photo-file");
    const caption = document.getElementById("order-photo-caption").value.trim();
    if (!fileInput.files.length) {
        showToast("Choose an image to upload", "error");
        return;
    }
    const formData = new FormData();
    formData.append("file", fileInput.files[0]);
    if (caption) formData.append("caption", caption);

    try {
        await apiUpload(`/api/orders/${orderId}/photos`, formData);
        showToast("Design reference photo added", "success");
        await refreshOrderDetail(orderId);
    } catch (error) {
        showToast(error.message, "error");
    }
}

async function deleteOrderPhoto(orderId, photoId) {
    if (!confirm("Remove this reference photo?")) return;
    try {
        await apiRequest(`/api/orders/${orderId}/photos/${photoId}`, { method: "DELETE" });
        showToast("Photo removed", "success");
        await refreshOrderDetail(orderId);
    } catch (error) {
        showToast(error.message, "error");
    }
}

/* ------------------------------------------------------------------ */
/* Payments & receipts                                                */
/* ------------------------------------------------------------------ */

async function openPaymentModal(orderId) {
    try {
        const order = await apiRequest(`/api/orders/${orderId}`);
        document.getElementById("payment-order-id").value = order.id;
        document.getElementById("payment-order-info").innerHTML = `
            <strong>${escapeHtml(order.orderNumber)}</strong> — ${escapeHtml(order.customerName)}<br>
            Total: ${formatCurrency(order.totalPrice)} | Paid: ${formatCurrency(order.advancePaid)} |
            <strong>Balance Due: ${formatCurrency(order.balanceAmount)}</strong>
        `;
        const amountInput = document.getElementById("payment-amount");
        amountInput.value = order.balanceAmount;
        amountInput.max = order.balanceAmount;
        document.getElementById("payment-mode").value = "CASH";
        document.getElementById("payment-reference").value = "";
        document.getElementById("payment-note").value = "";
        openModal("payment-modal");
    } catch (error) {
        showToast(error.message, "error");
    }
}

async function handleRecordPayment(event) {
    event.preventDefault();
    const orderId = document.getElementById("payment-order-id").value;
    const payload = {
        amount: Number(document.getElementById("payment-amount").value),
        paymentMode: document.getElementById("payment-mode").value,
        referenceNumber: document.getElementById("payment-reference").value.trim() || null,
        note: document.getElementById("payment-note").value.trim() || null
    };
    try {
        await apiRequest(`/api/orders/${orderId}/payment`, {
            method: "PATCH",
            body: JSON.stringify(payload)
        });
        closeModal("payment-modal");
        showToast("Payment added to the ledger", "success");
        if (state.activeOrder && state.activeOrder.id === Number(orderId)) await refreshOrderDetail(Number(orderId));
        refreshCurrentView();
    } catch (error) {
        showToast(error.message, "error");
    }
}

async function openReceiptModal(orderId) {
    try {
        const order = await apiRequest(`/api/orders/${orderId}`);
        const settings = state.settings || {};
        const itemRows = order.items.length
            ? order.items.map(item => `
                <tr>
                    <td>${escapeHtml(item.garmentType)}</td>
                    <td class="text-center">${item.quantity}</td>
                    <td class="text-right">${formatCurrency(item.unitPrice)}</td>
                    <td class="text-right">${formatCurrency(item.lineTotal)}</td>
                </tr>
            `).join("")
            : `<tr><td>${escapeHtml(order.garmentType)}</td><td class="text-center">1</td><td class="text-right">${formatCurrency(order.totalPrice)}</td><td class="text-right">${formatCurrency(order.totalPrice)}</td></tr>`;

        const paymentRows = order.payments.length
            ? order.payments.map(payment => `
                <div class="receipt-row small">
                    <span>${formatDateTime(payment.paidAt)} · ${payment.paymentMode}</span>
                    <span>${formatCurrency(payment.amount)}</span>
                </div>
            `).join("")
            : `<div class="receipt-row small"><span>No payments yet</span><span>—</span></div>`;

        document.getElementById("receipt-print-area").innerHTML = `
            <div class="receipt-header">
                <h2>${escapeHtml(settings.shopName || "Boutique & Tailoring Studio")}</h2>
                <p>${escapeHtml(settings.shopTagline || "Custom Women's Stitching")}</p>
                ${settings.shopPhone ? `<p>📞 ${escapeHtml(settings.shopPhone)}</p>` : ""}
                ${settings.shopAddress ? `<p>${escapeHtml(settings.shopAddress)}</p>` : ""}
                ${settings.gstin ? `<p class="meta-text">GSTIN: ${escapeHtml(settings.gstin)}</p>` : ""}
            </div>
            <div class="receipt-row"><span>Order No:</span><strong>${escapeHtml(order.orderNumber)}</strong></div>
            <div class="receipt-row"><span>Booking Date:</span><span>${formatDate(order.orderDate)}</span></div>
            ${order.trialDate ? `<div class="receipt-row"><span>Trial / Fitting:</span><strong>${formatDate(order.trialDate)}</strong></div>` : ""}
            <div class="receipt-row"><span>Delivery Date:</span><strong>${formatDate(order.deliveryDate)}</strong></div>
            <div class="receipt-divider"></div>
            <div class="receipt-row"><span>Customer:</span><strong>${escapeHtml(order.customerName)}</strong></div>
            <div class="receipt-row"><span>Phone:</span><span>${escapeHtml(order.customerPhone)}</span></div>
            <div class="receipt-divider"></div>
            <table class="receipt-items">
                <thead><tr><th>Garment</th><th>Qty</th><th>Rate</th><th>Amount</th></tr></thead>
                <tbody>${itemRows}</tbody>
            </table>
            ${order.fabricDetails ? `<div class="receipt-row small"><span>Fabric:</span><span>${escapeHtml(order.fabricDetails)}</span></div>` : ""}
            ${order.designNotes ? `<div class="receipt-row small"><span>Design:</span><span>${escapeHtml(order.designNotes)}</span></div>` : ""}
            <div class="receipt-divider"></div>
            <div class="receipt-row"><span>Subtotal:</span><span>${formatCurrency(order.subtotalAmount)}</span></div>
            <div class="receipt-row"><span>GST (${order.gstPercent ?? 0}%):</span><span>${formatCurrency(order.gstAmount)}</span></div>
            <div class="receipt-row receipt-total"><span>Total:</span><span>${formatCurrency(order.totalPrice)}</span></div>
            <div class="receipt-row"><span>Paid:</span><span>${formatCurrency(order.advancePaid)}</span></div>
            <div class="receipt-row receipt-total"><span>Balance Due:</span><span>${formatCurrency(order.balanceAmount)}</span></div>
            <div class="receipt-divider"></div>
            <div class="receipt-payments"><strong>Payment history</strong>${paymentRows}</div>
            ${order.upiQrDataUri ? `
                <div class="receipt-qr">
                    <img src="${order.upiQrDataUri}" alt="Scan to pay the balance">
                    <div>
                        <strong>Scan &amp; pay ${formatCurrency(order.balanceAmount)}</strong>
                        <span class="meta-text">UPI: ${escapeHtml(settings.upiId || "")}</span>
                    </div>
                </div>
            ` : ""}
            <div class="receipt-divider"></div>
            <p class="receipt-footer">Please bring this slip at the time of delivery. Thank you for choosing us!</p>
        `;
        openModal("receipt-modal");
    } catch (error) {
        showToast(error.message, "error");
    }
}

function sendWhatsAppReminder(orderId) {
    const order = state.orderLookup.get(orderId) || (state.activeOrder?.id === orderId ? state.activeOrder : null);
    if (!order) {
        showToast("Order details unavailable. Please refresh.", "error");
        return;
    }
    const countryCode = state.settings?.whatsappCountryCode || "91";
    const shopName = state.settings?.shopName || "Boutique & Tailoring Studio";
    const cleanPhone = String(order.customerPhone || "").replace(/\D/g, "");
    const fullPhone = cleanPhone.length === 10 ? `${countryCode}${cleanPhone}` : cleanPhone;

    let statusLine;
    if (order.status === "READY") {
        statusLine = `Your order *${order.orderNumber}* is *READY for pickup*!`;
    } else if (order.status === "DELIVERED") {
        statusLine = `Thank you for collecting order *${order.orderNumber}*.`;
    } else {
        statusLine = `A quick update on your order *${order.orderNumber}*.`;
    }
    const itemsSummary = order.items && order.items.length
        ? order.items.map(item => `${item.quantity} × ${item.garmentType}`).join(", ")
        : order.garmentType;

    const message = [
        `Namaste ${order.customerName},`,
        "",
        statusLine,
        order.trialDate ? `Trial / Fitting: *${formatDate(order.trialDate)}*` : null,
        `Delivery Date: *${formatDate(order.deliveryDate)}*`,
        `Garments: ${itemsSummary}`,
        `Current Stage: *${order.status}*`,
        order.balanceAmount > 0
            ? `Balance Due: *${formatCurrency(order.balanceAmount)}*`
            : "Payment Status: *Fully Paid*",
        "",
        `— ${shopName}`
    ].filter(line => line !== null).join("\n");

    window.open(`https://wa.me/${fullPhone}?text=${encodeURIComponent(message)}`,
        "_blank", "noopener,noreferrer");
}

/* ------------------------------------------------------------------ */
/* Customers                                                          */
/* ------------------------------------------------------------------ */

async function loadCustomers() {
    try {
        const params = new URLSearchParams();
        if (state.customerSearch.trim()) params.append("search", state.customerSearch.trim());
        params.append("page", state.customersPage);
        params.append("size", state.customersSize);

        const page = await apiRequest(`/api/customers?${params.toString()}`);
        state.customersCache = page.content || [];
        state.customersTotalPages = page.totalPages;
        state.customersTotalElements = page.totalElements;
        if (state.customersPage >= page.totalPages && page.totalPages > 0) {
            state.customersPage = page.totalPages - 1;
            return loadCustomers();
        }
        renderCustomersGrid(state.customersCache);
        renderCustomersPagination(page);
    } catch (error) {
        showToast(error.message, "error");
    }
}

function renderCustomersGrid(customers) {
    const grid = document.getElementById("customers-grid");
    if (!customers.length) {
        grid.innerHTML = `<div class="empty-state">No customers found. Click "+ Add Customer" to create one.</div>`;
        return;
    }

    grid.innerHTML = customers.map(customer => {
        const measurement = customer.measurement || {};
        const chips = [
            measurement.bust ? `Bust ${measurement.bust}"` : null,
            measurement.waist ? `Waist ${measurement.waist}"` : null,
            measurement.shoulder ? `Shoulder ${measurement.shoulder}"` : null,
            measurement.blouseLength ? `Blouse ${measurement.blouseLength}"` : null,
            measurement.frontNeckDepth ? `Front neck ${measurement.frontNeckDepth}"` : null,
            measurement.lehengaLength ? `Lehenga ${measurement.lehengaLength}"` : null
        ].filter(Boolean);

        return `
            <div class="customer-card">
                <div class="customer-card-top">
                    <div>
                        <h4 onclick="openCustomerDetail(${customer.id})">${escapeHtml(customer.name)}</h4>
                        <span class="meta-text">📞 ${escapeHtml(customer.phone)}</span>
                        ${customer.address ? `<span class="meta-text">📍 ${escapeHtml(customer.address)}</span>` : ""}
                    </div>
                    <button class="btn btn-sm btn-primary" onclick="openOrderModal(${customer.id})">+ Order</button>
                </div>
                <div class="meas-chips">
                    ${chips.length
                        ? chips.map(chip => `<span class="meas-chip">${escapeHtml(chip)}</span>`).join("")
                        : `<span class="meta-text">No measurements saved yet</span>`}
                </div>
                <div class="customer-card-footer">
                    <button class="btn btn-sm btn-outline" onclick="openCustomerDetail(${customer.id})">View Card</button>
                    <div class="action-group">
                        <button class="btn btn-sm btn-outline" onclick="openCustomerModal(${customer.id})">Edit</button>
                        <button class="btn btn-sm btn-danger" onclick="deleteCustomer(${customer.id})">Delete</button>
                    </div>
                </div>
            </div>
        `;
    }).join("");
}

function renderCustomersPagination(page) {
    const container = document.getElementById("customers-pagination");
    const from = page.totalElements === 0 ? 0 : page.page * page.size + 1;
    const to = Math.min(page.totalElements, (page.page + 1) * page.size);
    container.innerHTML = `
        <span class="pagination-info">Showing ${from}–${to} of ${page.totalElements} customers</span>
        <div class="pagination-actions">
            <button class="btn btn-sm btn-outline" ${page.page === 0 ? "disabled" : ""} onclick="changeCustomersPage(-1)">Previous</button>
            <span class="meta-text">Page ${page.totalPages === 0 ? 0 : page.page + 1} of ${page.totalPages}</span>
            <button class="btn btn-sm btn-outline" ${page.last ? "disabled" : ""} onclick="changeCustomersPage(1)">Next</button>
        </div>
    `;
}

function changeCustomersPage(delta) {
    state.customersPage = Math.max(0, state.customersPage + delta);
    loadCustomers();
}

const MEASUREMENT_FIELDS = [
    ["m-bust", "bust"], ["m-waist", "waist"], ["m-hip", "hip"], ["m-shoulder", "shoulder"],
    ["m-sleeve", "sleeveLength"], ["m-armhole", "armhole"], ["m-blouse", "blouseLength"],
    ["m-kurti", "kurtiLength"], ["m-front-neck", "frontNeckDepth"], ["m-back-neck", "backNeckDepth"],
    ["m-apex", "apexPoint"], ["m-blouse-waist", "blouseWaist"], ["m-waist-knee", "waistToKnee"],
    ["m-salwar", "salwarLength"], ["m-palazzo", "palazzoLength"], ["m-bottom-round", "bottomRound"],
    ["m-lehenga", "lehengaLength"]
];

async function openCustomerModal(customerId = null) {
    const form = document.getElementById("customer-form");
    form.reset();
    document.getElementById("customer-id").value = "";

    if (customerId) {
        try {
            const customer = await apiRequest(`/api/customers/${customerId}`);
            document.getElementById("customer-modal-title").textContent = "Edit Customer & Measurements";
            document.getElementById("customer-id").value = customer.id;
            document.getElementById("cust-name").value = customer.name || "";
            document.getElementById("cust-phone").value = customer.phone || "";
            document.getElementById("cust-address").value = customer.address || "";

            const measurement = customer.measurement || {};
            MEASUREMENT_FIELDS.forEach(([inputId, field]) => {
                document.getElementById(inputId).value = measurement[field] ?? "";
            });
            document.getElementById("m-notes").value = measurement.notes || "";
        } catch (error) {
            showToast(error.message, "error");
            return;
        }
    } else {
        document.getElementById("customer-modal-title").textContent = "Add New Customer";
    }
    openModal("customer-modal");
}

async function handleSaveCustomer(event) {
    event.preventDefault();
    const id = document.getElementById("customer-id").value;
    const measurement = { notes: document.getElementById("m-notes").value.trim() };
    MEASUREMENT_FIELDS.forEach(([inputId, field]) => {
        measurement[field] = parseOptionalNumber(inputId);
    });

    const payload = {
        name: document.getElementById("cust-name").value.trim(),
        phone: document.getElementById("cust-phone").value.trim(),
        address: document.getElementById("cust-address").value.trim(),
        measurement
    };

    try {
        const url = id ? `/api/customers/${id}` : "/api/customers";
        await apiRequest(url, { method: id ? "PUT" : "POST", body: JSON.stringify(payload) });
        closeModal("customer-modal");
        showToast(id ? "Customer updated" : "Customer added", "success");
        if (state.currentView === "customers") loadCustomers();
        if (state.currentView === "dashboard") loadDashboard();
    } catch (error) {
        showToast(error.message, "error");
    }
}

async function openCustomerDetail(customerId) {
    try {
        const customer = await apiRequest(`/api/customers/${customerId}`);
        const measurement = customer.measurement || {};
        document.getElementById("detail-cust-name").textContent = `${customer.name} (${customer.phone})`;

        const ordersHtml = customer.orders && customer.orders.length
            ? `<table>
                <thead><tr><th>Order #</th><th>Garments</th><th>Fit / Delivery</th><th>Status</th><th>Balance</th></tr></thead>
                <tbody>
                    ${customer.orders.map(order => `
                        <tr>
                            <td><button class="link-button" onclick="closeModal('customer-detail-modal'); openOrderDetail(${order.id})"><strong>${escapeHtml(order.orderNumber)}</strong></button></td>
                            <td>${garmentSummaryHtml(order)}</td>
                            <td>${order.trialDate ? `Fit ${formatDate(order.trialDate)}<br>` : ""}${formatDate(order.deliveryDate)}</td>
                            <td>${order.status}</td>
                            <td>${order.balanceAmount > 0 ? formatCurrency(order.balanceAmount) : "Paid"}</td>
                        </tr>
                    `).join("")}
                </tbody>
               </table>`
            : `<p class="meta-text">No orders placed yet for this customer.</p>`;

        const historyHtml = customer.measurementHistory && customer.measurementHistory.length
            ? customer.measurementHistory.map(entry => `
                <div class="history-row">
                    <span class="history-date">${formatDateTime(entry.updatedAt)}</span>
                    <span>Bust ${entry.bust ?? "—"} · Waist ${entry.waist ?? "—"} · Hip ${entry.hip ?? "—"} · Shoulder ${entry.shoulder ?? "—"} · Blouse ${entry.blouseLength ?? "—"}</span>
                </div>
            `).join("")
            : `<p class="meta-text">No earlier fittings archived yet.</p>`;

        document.getElementById("customer-detail-body").innerHTML = `
            <p class="meta-text">Address: ${escapeHtml(customer.address || "Not provided")}</p>
            <h4 class="section-divider">Saved Measurement Card (inches)</h4>
            <div class="detail-meas-grid">
                ${measurementBoxes(measurement).map(box => `
                    <div class="detail-meas-box"><span>${box.label}</span><strong>${box.value}</strong></div>
                `).join("")}
            </div>
            ${measurement.notes ? `<p><strong>Fit Notes:</strong> ${escapeHtml(measurement.notes)}</p>` : ""}

            <h4 class="section-divider">Measurement History (${customer.measurementHistory?.length || 0})</h4>
            <div class="history-list">${historyHtml}</div>

            <h4 class="section-divider">Order History (${customer.orders ? customer.orders.length : 0})</h4>
            <div class="table-wrap">${ordersHtml}</div>

            <div class="modal-footer inline-footer">
                <button class="btn btn-outline" onclick="closeModal('customer-detail-modal'); openCustomerModal(${customer.id})">Edit Measurements</button>
                <button class="btn btn-primary" onclick="closeModal('customer-detail-modal'); openOrderModal(${customer.id})">+ New Order</button>
            </div>
        `;
        openModal("customer-detail-modal");
    } catch (error) {
        showToast(error.message, "error");
    }
}

async function deleteCustomer(customerId) {
    const customer = state.customersCache.find(item => item.id === customerId);
    const label = customer ? customer.name : `customer #${customerId}`;
    if (!confirm(`Delete customer "${label}"? Customers with active orders cannot be deleted.`)) return;
    try {
        await apiRequest(`/api/customers/${customerId}`, { method: "DELETE" });
        showToast(`Customer "${label}" deleted`, "success");
        loadCustomers();
    } catch (error) {
        showToast(error.message, "error");
    }
}

/* ------------------------------------------------------------------ */
/* Tailors                                                            */
/* ------------------------------------------------------------------ */

async function loadTailors() {
    try {
        state.tailorsCache = await apiRequest("/api/tailors");
        renderTailorGrid(state.tailorsCache);
    } catch (error) {
        showToast(error.message, "error");
    }
}

function renderTailorGrid(tailors) {
    const grid = document.getElementById("tailor-grid");
    if (!tailors.length) {
        grid.innerHTML = `<div class="empty-state">No tailors added yet. Click "+ Add Tailor" to create one.</div>`;
        return;
    }

    grid.innerHTML = tailors.map(tailor => {
        const util = tailor.dailyCapacity > 0
            ? Math.min(100, Math.round((tailor.activeItemsCount / tailor.dailyCapacity) * 100))
            : 0;
        return `
            <div class="customer-card tailor-card">
                <div class="customer-card-top">
                    <div>
                        <h4>${escapeHtml(tailor.name)}</h4>
                        <span class="meta-text">${escapeHtml(tailor.specialty || "All-round tailoring")}</span>
                        ${tailor.phone ? `<span class="meta-text">📞 ${escapeHtml(tailor.phone)}</span>` : ""}
                    </div>
                    <span class="status-pill ${tailor.active ? "pill-active" : "pill-inactive"}">${tailor.active ? "Active" : "Inactive"}</span>
                </div>

                <div class="workload-block">
                    <div class="totals-row"><span>Active pieces</span><strong>${tailor.activeItemsCount} / ${tailor.dailyCapacity} daily capacity</strong></div>
                    <div class="capacity-bar"><div style="width:${util}%"></div></div>
                    <div class="totals-row"><span>Due today</span><span>${tailor.dueTodayItemsCount} pieces</span></div>
                    <div class="totals-row"><span>Completed pieces</span><span>${tailor.completedItemsCount}</span></div>
                    <div class="totals-row"><span>Earned wages</span><strong>${formatCurrency(tailor.earnedWages)}</strong></div>
                    <div class="totals-row"><span>Pending wages</span><span>${formatCurrency(tailor.pendingWages)}</span></div>
                </div>

                <div class="customer-card-footer">
                    <span class="meta-text">Default rate ${formatCurrency(tailor.defaultPieceRate)} / piece</span>
                    <div class="action-group">
                        <button class="btn btn-sm btn-outline" onclick="openTailorModal(${tailor.id})">Edit</button>
                        ${isOwner() ? `<button class="btn btn-sm btn-danger" onclick="deleteTailor(${tailor.id})">Delete</button>` : ""}
                    </div>
                </div>
            </div>
        `;
    }).join("");
}

function openTailorModal(tailorId = null) {
    document.getElementById("tailor-form").reset();
    document.getElementById("tailor-id").value = "";
    document.getElementById("tailor-capacity").value = 3;
    document.getElementById("tailor-rate").value = 0;
    document.getElementById("tailor-active").checked = true;
    document.getElementById("tailor-modal-title").textContent = tailorId ? "Edit Tailor" : "Add Tailor";

    if (tailorId) {
        const tailor = state.tailorsCache.find(item => item.id === tailorId);
        if (tailor) {
            document.getElementById("tailor-id").value = tailor.id;
            document.getElementById("tailor-name").value = tailor.name || "";
            document.getElementById("tailor-phone").value = tailor.phone || "";
            document.getElementById("tailor-specialty").value = tailor.specialty || "";
            document.getElementById("tailor-capacity").value = tailor.dailyCapacity || 3;
            document.getElementById("tailor-rate").value = tailor.defaultPieceRate ?? 0;
            document.getElementById("tailor-active").checked = Boolean(tailor.active);
        }
    }
    openModal("tailor-modal");
}

async function handleSaveTailor(event) {
    event.preventDefault();
    const id = document.getElementById("tailor-id").value;
    const payload = {
        name: document.getElementById("tailor-name").value.trim(),
        phone: document.getElementById("tailor-phone").value.trim(),
        specialty: document.getElementById("tailor-specialty").value.trim(),
        dailyCapacity: Number(document.getElementById("tailor-capacity").value || 1),
        defaultPieceRate: Number(document.getElementById("tailor-rate").value || 0),
        active: document.getElementById("tailor-active").checked
    };
    try {
        await apiRequest(id ? `/api/tailors/${id}` : "/api/tailors", {
            method: id ? "PUT" : "POST",
            body: JSON.stringify(payload)
        });
        closeModal("tailor-modal");
        showToast(id ? "Tailor updated" : "Tailor added", "success");
        loadTailors();
    } catch (error) {
        showToast(error.message, "error");
    }
}

async function deleteTailor(tailorId) {
    const tailor = state.tailorsCache.find(item => item.id === tailorId);
    if (!confirm(`Delete tailor "${tailor?.name || tailorId}"? Tailors with active garments cannot be deleted.`)) return;
    try {
        await apiRequest(`/api/tailors/${tailorId}`, { method: "DELETE" });
        showToast("Tailor deleted", "success");
        loadTailors();
    } catch (error) {
        showToast(error.message, "error");
    }
}

/* ------------------------------------------------------------------ */
/* Inventory                                                          */
/* ------------------------------------------------------------------ */

async function loadInventory() {
    try {
        const params = new URLSearchParams();
        const search = document.getElementById("inventory-search").value.trim();
        const category = document.getElementById("inventory-category").value;
        const lowStock = document.getElementById("inventory-low-stock").checked;
        if (search) params.append("search", search);
        if (category && category !== "ALL") params.append("category", category);
        if (lowStock) params.append("lowStock", "true");

        state.inventoryCache = await apiRequest(`/api/inventory?${params.toString()}`);
        renderInventoryTable(state.inventoryCache);
    } catch (error) {
        showToast(error.message, "error");
    }
}

function renderInventoryTable(items) {
    const tbody = document.getElementById("inventory-tbody");
    if (!items.length) {
        tbody.innerHTML = `<tr><td colspan="8" class="empty-cell">No stock items match this filter.</td></tr>`;
        return;
    }
    tbody.innerHTML = items.map(item => `
        <tr class="${item.lowStock ? "row-low-stock" : ""}">
            <td data-label="SKU"><strong>${escapeHtml(item.sku)}</strong></td>
            <td data-label="Item">
                <strong>${escapeHtml(item.name)}</strong>
                ${item.lowStock ? `<span class="badge-overdue">LOW STOCK</span>` : ""}
            </td>
            <td data-label="Category"><span class="mode-pill">${formatCategory(item.category)}</span></td>
            <td data-label="Stock"><strong>${item.quantityInStock}</strong> ${escapeHtml(item.unit)}</td>
            <td data-label="Reorder">${item.reorderLevel}</td>
            <td data-label="Cost / Sell">${formatCurrency(item.unitCost)} / ${formatCurrency(item.sellingPrice)}</td>
            <td data-label="Supplier">${escapeHtml(item.supplierName || "—")}</td>
            <td data-label="Actions">
                <div class="action-group">
                    <button class="btn btn-sm btn-outline" onclick="openStockModal(${item.id})">Adjust</button>
                    <button class="btn btn-sm btn-outline" onclick="openStockHistory(${item.id})">History</button>
                    <button class="btn btn-sm btn-outline" onclick="openInventoryModal(${item.id})">Edit</button>
                    ${isOwner() ? `<button class="btn btn-sm btn-danger" onclick="deleteInventoryItem(${item.id})">Delete</button>` : ""}
                </div>
            </td>
        </tr>
    `).join("");
}

function formatCategory(category) {
    return String(category || "").replace(/_/g, " ").toLowerCase().replace(/\b\w/g, char => char.toUpperCase());
}

function openInventoryModal(itemId = null) {
    document.getElementById("inventory-form").reset();
    document.getElementById("inventory-id").value = "";
    document.getElementById("inventory-modal-title").textContent = itemId ? "Edit Stock Item" : "Add Stock Item";
    document.getElementById("inv-quantity").value = 0;
    document.getElementById("inv-reorder").value = 5;
    document.getElementById("inv-cost").value = 0;
    document.getElementById("inv-selling").value = 0;

    if (itemId) {
        const item = state.inventoryCache.find(entry => entry.id === itemId);
        if (item) {
            document.getElementById("inventory-id").value = item.id;
            document.getElementById("inv-sku").value = item.sku || "";
            document.getElementById("inv-name").value = item.name || "";
            document.getElementById("inv-category").value = item.category || "FABRIC";
            document.getElementById("inv-unit").value = item.unit || "";
            document.getElementById("inv-supplier").value = item.supplierName || "";
            document.getElementById("inv-quantity").value = item.quantityInStock ?? 0;
            document.getElementById("inv-reorder").value = item.reorderLevel ?? 5;
            document.getElementById("inv-cost").value = item.unitCost ?? 0;
            document.getElementById("inv-selling").value = item.sellingPrice ?? 0;
        }
    }
    openModal("inventory-modal");
}

async function handleSaveInventory(event) {
    event.preventDefault();
    const id = document.getElementById("inventory-id").value;
    const payload = {
        sku: document.getElementById("inv-sku").value.trim(),
        name: document.getElementById("inv-name").value.trim(),
        category: document.getElementById("inv-category").value,
        unit: document.getElementById("inv-unit").value.trim(),
        quantityInStock: Number(document.getElementById("inv-quantity").value || 0),
        reorderLevel: Number(document.getElementById("inv-reorder").value || 0),
        unitCost: Number(document.getElementById("inv-cost").value || 0),
        sellingPrice: Number(document.getElementById("inv-selling").value || 0),
        supplierName: document.getElementById("inv-supplier").value.trim()
    };
    try {
        await apiRequest(id ? `/api/inventory/${id}` : "/api/inventory", {
            method: id ? "PUT" : "POST",
            body: JSON.stringify(payload)
        });
        closeModal("inventory-modal");
        showToast(id ? "Stock item updated" : "Stock item added", "success");
        loadInventory();
    } catch (error) {
        showToast(error.message, "error");
    }
}

function openStockModal(itemId) {
    const item = state.inventoryCache.find(entry => entry.id === itemId);
    if (!item) return;
    document.getElementById("stock-form").reset();
    document.getElementById("stock-item-id").value = item.id;
    document.getElementById("stock-item-info").innerHTML =
        `<strong>${escapeHtml(item.name)}</strong> (${escapeHtml(item.sku)})<br>
         Current stock: <strong>${item.quantityInStock} ${escapeHtml(item.unit)}</strong>`;
    document.getElementById("stock-type").value = "IN";
    openModal("stock-modal");
}

async function handleStockAdjustment(event) {
    event.preventDefault();
    const itemId = document.getElementById("stock-item-id").value;
    const payload = {
        quantity: Number(document.getElementById("stock-quantity").value),
        movementType: document.getElementById("stock-type").value,
        reason: document.getElementById("stock-reason").value.trim()
    };
    try {
        await apiRequest(`/api/inventory/${itemId}/adjust`, {
            method: "POST",
            body: JSON.stringify(payload)
        });
        closeModal("stock-modal");
        showToast("Stock movement saved", "success");
        loadInventory();
    } catch (error) {
        showToast(error.message, "error");
    }
}

async function openStockHistory(itemId) {
    const item = state.inventoryCache.find(entry => entry.id === itemId);
    try {
        const movements = await apiRequest(`/api/inventory/${itemId}/movements`);
        document.getElementById("stock-history-title").textContent =
            `Stock Movements · ${item?.name || "Item"}`;
        document.getElementById("stock-history-body").innerHTML = movements.length
            ? `<div class="table-wrap"><table>
                    <thead><tr><th>Date</th><th>Type</th><th>Change</th><th>Reason</th></tr></thead>
                    <tbody>${movements.map(movement => `
                        <tr>
                            <td>${formatDateTime(movement.createdAt)}</td>
                            <td><span class="mode-pill">${movement.movementType}</span></td>
                            <td class="${movement.changeQuantity < 0 ? "text-danger" : "text-success"}">${movement.changeQuantity > 0 ? "+" : ""}${movement.changeQuantity}</td>
                            <td>${escapeHtml(movement.reason || "—")}</td>
                        </tr>
                    `).join("")}</tbody>
               </table></div>`
            : `<p class="meta-text">No stock movements recorded yet.</p>`;
        openModal("stock-history-modal");
    } catch (error) {
        showToast(error.message, "error");
    }
}

async function deleteInventoryItem(itemId) {
    const item = state.inventoryCache.find(entry => entry.id === itemId);
    if (!confirm(`Delete stock item "${item?.name || itemId}"?`)) return;
    try {
        await apiRequest(`/api/inventory/${itemId}`, { method: "DELETE" });
        showToast("Stock item deleted", "success");
        loadInventory();
    } catch (error) {
        showToast(error.message, "error");
    }
}

/* ------------------------------------------------------------------ */
/* Users                                                              */
/* ------------------------------------------------------------------ */

async function loadUsers() {
    try {
        const users = await apiRequest("/api/users");
        renderUsersTable(users);
    } catch (error) {
        showToast(error.message, "error");
    }
}

function renderUsersTable(users) {
    const tbody = document.getElementById("users-tbody");
    if (!users.length) {
        tbody.innerHTML = `<tr><td colspan="6" class="empty-cell">No users found.</td></tr>`;
        return;
    }
    tbody.innerHTML = users.map(user => `
        <tr>
            <td><strong>${escapeHtml(user.fullName)}</strong>${user.username === state.user.username ? ` <span class="mode-pill">you</span>` : ""}</td>
            <td>${escapeHtml(user.username)}</td>
            <td>
                <select class="status-select" onchange="updateUser(${user.id}, 'role', this.value)">
                    ${["OWNER", "STAFF", "TAILOR", "CUSTOMER"].map(role =>
                        `<option value="${role}" ${user.role === role ? "selected" : ""}>${role}</option>`).join("")}
                </select>
            </td>
            <td>
                <span class="status-pill ${user.active ? "pill-active" : "pill-inactive"}">${user.active ? "Active" : "Disabled"}</span>
            </td>
            <td>${formatDateTime(user.createdAt)}</td>
            <td>
                <button class="btn btn-sm btn-outline" onclick="resetUserPassword(${user.id})" style="margin-right:4px">Reset pwd</button>
                <button class="btn btn-sm ${user.active ? "btn-danger" : "btn-outline"}"
                        onclick="updateUser(${user.id}, 'active', ${!user.active})">
                    ${user.active ? "Disable" : "Enable"}
                </button>
            </td>
        </tr>
    `).join("");
}


async function resetUserPassword(userId) {
    const pwd = prompt("Set a new password (min 6 characters):");
    if (!pwd) return;
    try { await apiRequest(`/api/users/${userId}/reset-password`, { method: "POST", body: JSON.stringify({ password: pwd }) }); showToast("Password reset", "success"); }
    catch (e) { showToast(e.message, "error"); }
}
async function updateUser(userId, field, value) {
    const payload = {};
    payload[field] = value;
    try {
        await apiRequest(`/api/users/${userId}`, {
            method: "PATCH",
            body: JSON.stringify(payload)
        });
        showToast("User updated", "success");
        loadUsers();
    } catch (error) {
        showToast(error.message, "error");
        loadUsers();
    }
}

async function openUserModal() {
    document.getElementById("user-form").reset();
    document.getElementById("user-role").value = "STAFF";
    try {
        const tailors = await apiRequest("/api/tailors");
        const sel = document.getElementById("user-tailor");
        if (sel) sel.innerHTML = `<option value="">- none -</option>` + tailors.map(t => `<option value="${t.id}">${escapeHtml(t.name)}</option>`).join("");
    } catch {}
    openModal("user-modal");
}

async function handleCreateUser(event) {
    event.preventDefault();
    const payload = {
        username: document.getElementById("user-username").value.trim(),
        fullName: document.getElementById("user-fullname").value.trim(),
        password: document.getElementById("user-password").value,
        role: document.getElementById("user-role").value,
        tailorId: (document.getElementById("user-tailor")?.value || null) ? Number(document.getElementById("user-tailor").value) : null
    };
    try {
        await apiRequest("/api/users", { method: "POST", body: JSON.stringify(payload) });
        closeModal("user-modal");
        showToast("User account created", "success");
        loadUsers();
    } catch (error) {
        showToast(error.message, "error");
    }
}

/* ------------------------------------------------------------------ */
/* Utilities                                                          */
/* ------------------------------------------------------------------ */

function openModal(id) {
    document.getElementById(id).classList.remove("hidden");
}

function closeModal(id) {
    document.getElementById(id).classList.add("hidden");
}

function parseOptionalNumber(inputId) {
    const raw = document.getElementById(inputId).value.trim();
    return raw === "" ? null : Number(raw);
}

function roundMoney(value) {
    return Math.round(Number(value || 0) * 100) / 100;
}

function formatCurrency(value) {
    return "₹" + Number(value || 0).toLocaleString("en-IN", { maximumFractionDigits: 2 });
}

function formatDate(isoDate) {
    if (!isoDate) return "—";
    const [year, month, day] = String(isoDate).split("-");
    if (!year || !month || !day) return isoDate;
    return `${day}-${month}-${year}`;
}

function formatDateTime(value) {
    if (!value) return "—";
    const date = new Date(value);
    if (Number.isNaN(date.getTime())) return value;
    return date.toLocaleString("en-IN", {
        day: "2-digit", month: "short", year: "numeric",
        hour: "2-digit", minute: "2-digit"
    });
}

function toISODate(date) {
    const offsetMs = date.getTimezoneOffset() * 60000;
    return new Date(date.getTime() - offsetMs).toISOString().split("T")[0];
}

function escapeHtml(value) {
    return String(value ?? "")
        .replace(/&/g, "&amp;")
        .replace(/</g, "&lt;")
        .replace(/>/g, "&gt;")
        .replace(/"/g, "&quot;")
        .replace(/'/g, "&#039;");
}

function debounce(fn, delay) {
    let timer;
    return (...args) => {
        clearTimeout(timer);
        timer = setTimeout(() => fn(...args), delay);
    };
}

function showToast(message, type = "success") {
    const container = document.getElementById("toast-container");
    const toast = document.createElement("div");
    toast.className = `toast toast-${type}`;
    toast.textContent = message;
    container.appendChild(toast);
    setTimeout(() => toast.remove(), 4000);
}

/* ================================================================== */
/* Storefront CMS (Airaa)                                             */
/* ================================================================== */
let stTab = "products";
let stData = { products: [], categories: [], banners: [], orders: [] };

async function loadStorefront() {
    document.querySelectorAll("[data-stab]").forEach(b => {
        b.onclick = () => { stTab = b.dataset.stab; renderStorefront(); };
    });
    try {
        const [products, categories, banners] = await Promise.all([
            apiFetch("/api/admin/store/products"),
            apiFetch("/api/admin/store/categories"),
            apiFetch("/api/admin/store/banners"),
        ]);
        stData.products = products || [];
        stData.categories = categories || [];
        stData.banners = banners || [];
    } catch (e) { showToast(e.message, "error"); }
    renderStorefront();
}

function renderStorefront() {
    document.querySelectorAll("[data-stab]").forEach(b => b.classList.toggle("active", b.dataset.stab === stTab));
    document.getElementById("st-products").classList.toggle("hidden", stTab !== "products");
    document.getElementById("st-categories").classList.toggle("hidden", stTab !== "categories");
    document.getElementById("st-banners").classList.toggle("hidden", stTab !== "banners");
    if (stTab === "products") renderStProducts();
    if (stTab === "categories") renderStCategories();
    if (stTab === "banners") renderStBanners();
}

function stEsc(s) { return escapeHtml(String(s ?? "")); }
function stIcon(name) {
    const icons = {
        edit: '<svg viewBox="0 0 24 24"><path d="M4 20h4L18.5 9.5a2.1 2.1 0 0 0-4-4L4 16v4z"/><path d="M13.5 6.5l4 4"/></svg>',
        image: '<svg viewBox="0 0 24 24"><rect x="3" y="4" width="18" height="16" rx="2.5"/><circle cx="8.5" cy="9.5" r="1.6"/><path d="M21 15.5l-5-5-8 8.5"/></svg>',
        trash: '<svg viewBox="0 0 24 24"><path d="M4 7h16"/><path d="M9.5 7V4.5h5V7"/><path d="M6.5 7l1 13h9l1-13"/><path d="M10 11v5M14 11v5"/></svg>',
        up: '<svg viewBox="0 0 24 24"><path d="M12 19V5"/><path d="M5.5 11.5L12 5l6.5 6.5"/></svg>',
        down: '<svg viewBox="0 0 24 24"><path d="M12 5v14"/><path d="M5.5 12.5L12 19l6.5-6.5"/></svg>',
        film: '<svg viewBox="0 0 24 24"><rect x="3" y="4" width="18" height="16" rx="2.5"/><path d="M7 4v16M17 4v16M3 9h4M3 15h4M17 9h4M17 15h4"/></svg>',
        power: '<svg viewBox="0 0 24 24"><path d="M12 3v9"/><path d="M6.4 6.4a8 8 0 1 0 11.2 0"/></svg>',
        check: '<svg viewBox="0 0 24 24"><path d="M4.5 12.5l5 5L20 6.5"/></svg>',
        chat: '<svg viewBox="0 0 24 24"><path d="M21 11.5a8.4 8.4 0 0 1-12.4 7.4L3.5 20.5l1.7-5A8.4 8.4 0 1 1 21 11.5z"/><path d="M8.6 9.2c.5 2.4 2.4 4.3 4.8 4.8l1.2-1.4 1.9.8-.6 1.9c-2.7.2-6.2-2.4-7-5.2l1.7-.8z"/></svg>'
    };
    return icons[name] || "";
}
function stMoney(n) { return "₹" + Number(n || 0).toLocaleString("en-IN", { maximumFractionDigits: 2 }); }

/* ---------------- Products ---------------- */
function renderStProducts() {
    const el = document.getElementById("st-products");
    const catOptions = stData.categories.map(c => `<option value="${c.id}">${stEsc(c.name)}</option>`).join("");
    el.innerHTML = `
        <div class="section-header"><h3>Products Catalog</h3><button class="btn btn-primary" id="st-add-product">+ Add Product</button></div>
        <div class="st-form card" id="st-product-form" style="display:none;margin-bottom:16px">
            <input type="hidden" id="st-p-id">
            <div class="settings-grid">
                <div class="field"><label>Name *</label><input id="st-p-name"></div>
                <div class="field"><label>SKU</label><input id="st-p-sku"></div>
                <div class="field"><label>Category</label><select id="st-p-cat"><option value="">—</option>${catOptions}</select></div>
                <div class="field"><label>MRP</label><input type="number" id="st-p-mrp" min="0" step="0.01"></div>
                <div class="field"><label>Selling price</label><input type="number" id="st-p-price" min="0" step="0.01"></div>
                <div class="field"><label>Stock quantity</label><input type="number" id="st-p-stock" min="0"></div>
                <div class="field"><label>Sizes (comma)</label><input id="st-p-sizes" placeholder="S,M,L,XL"></div>
                <div class="field full"><label>Fabric details</label><input id="st-p-fabric"></div>
                <div class="field full"><label>Tags</label><input id="st-p-tags"></div>
                <div class="field full"><label>Description</label><textarea id="st-p-desc" rows="2"></textarea></div>
                <div class="field"><label><input type="checkbox" id="st-p-featured"> Featured</label></div>
                <div class="field"><label><input type="checkbox" id="st-p-active" checked> Active</label></div>
            </div>
            <div class="modal-footer">
                <button class="btn btn-outline" id="st-p-cancel">Cancel</button>
                <button class="btn btn-primary" id="st-p-save">Save Product</button>
            </div>
        </div>
        <div class="table-wrap"><table>
            <thead><tr><th>Product</th><th>Category</th><th>Price</th><th>Stock</th><th>Status</th><th class="col-actions">Actions</th></tr></thead>
            <tbody>${stData.products.map(p => `<tr>
                <td><div class="st-prod-cell">
                    ${p.primaryImageUrl ? `<img class="st-thumb" src="${stEsc(p.primaryImageUrl)}" alt="" onerror="this.style.visibility='hidden'">` : `<span class="st-thumb st-thumb-empty"></span>`}
                    <div class="st-prod-meta"><strong>${stEsc(p.name)}</strong><span>${stEsc(p.sku || "—")}</span></div>
                </div></td>
                <td>${stEsc(p.categoryName || "—")}</td>
                <td class="st-price">${stMoney(p.sellingPrice)}</td>
                <td>${p.stockQuantity}</td>
                <td>${p.active ? `<span class="pill-active">Active</span>` : `<span class="pill-inactive">Hidden</span>`}</td>
                <td class="row-actions">
                    <button class="btn btn-sm btn-outline icon-btn" data-st-edit="${p.id}" title="Edit product" aria-label="Edit product">${stIcon("edit")}</button>
                    <label class="btn btn-sm btn-outline icon-btn" title="Upload images" aria-label="Upload images">${stIcon("image")}<input type="file" accept=".jpg,.jpeg,.png,.webp" multiple hidden data-st-img="${p.id}"></label>
                    <button class="btn btn-sm btn-outline btn-danger icon-btn" data-st-del="${p.id}" title="Delete product" aria-label="Delete product">${stIcon("trash")}</button>
                </td></tr>`).join("") || `<tr><td colspan="6" class="empty-cell">No products yet.</td></tr>`}</tbody>
        </table></div>`;

    document.getElementById("st-add-product").addEventListener("click", () => openStProduct(null));
    document.getElementById("st-p-cancel").addEventListener("click", () => document.getElementById("st-product-form").style.display = "none");
    document.getElementById("st-p-save").addEventListener("click", saveStProduct);
    el.querySelectorAll("[data-st-edit]").forEach(b => b.addEventListener("click", () => openStProduct(Number(b.dataset.stEdit))));
    el.querySelectorAll("[data-st-del]").forEach(b => b.addEventListener("click", () => delStProduct(Number(b.dataset.stDel))));
    el.querySelectorAll("[data-st-img]").forEach(inp => inp.addEventListener("change", e => uploadStImages(Number(inp.dataset.stImg), e.target.files)));
}

function openStProduct(id) {
    const form = document.getElementById("st-product-form");
    const p = id ? stData.products.find(x => x.id === id) : null;
    document.getElementById("st-p-id").value = id || "";
    document.getElementById("st-p-name").value = p?.name || "";
    document.getElementById("st-p-sku").value = p?.sku || "";
    document.getElementById("st-p-cat").value = p?.categoryId || "";
    document.getElementById("st-p-mrp").value = p?.mrp ?? "";
    document.getElementById("st-p-price").value = p?.sellingPrice ?? "";
    document.getElementById("st-p-stock").value = p?.stockQuantity ?? 0;
    document.getElementById("st-p-sizes").value = (p?.availableSizes || []).join(",");
    document.getElementById("st-p-fabric").value = p?.fabricDetails || "";
    document.getElementById("st-p-tags").value = p?.tags || "";
    document.getElementById("st-p-desc").value = p?.description || "";
    document.getElementById("st-p-featured").checked = !!p?.featured;
    document.getElementById("st-p-active").checked = p ? !!p.active : true;
    form.style.display = "block";
    const ib = document.getElementById("st-images"); if (ib) ib.remove();
    if (id) loadStProductImages(id);
}

async function saveStProduct() {
    const id = document.getElementById("st-p-id").value;
    const body = {
        name: document.getElementById("st-p-name").value.trim(),
        sku: document.getElementById("st-p-sku").value.trim() || null,
        categoryId: document.getElementById("st-p-cat").value ? Number(document.getElementById("st-p-cat").value) : null,
        mrp: Number(document.getElementById("st-p-mrp").value) || 0,
        sellingPrice: Number(document.getElementById("st-p-price").value) || 0,
        stockQuantity: Number(document.getElementById("st-p-stock").value) || 0,
        availableSizes: document.getElementById("st-p-sizes").value.trim(),
        fabricDetails: document.getElementById("st-p-fabric").value.trim(),
        tags: document.getElementById("st-p-tags").value.trim(),
        description: document.getElementById("st-p-desc").value.trim(),
        featured: document.getElementById("st-p-featured").checked,
        active: document.getElementById("st-p-active").checked,
    };
    if (!body.name) { showToast("Product name required", "error"); return; }
    try {
        await apiFetch(id ? `/api/admin/store/products/${id}` : "/api/admin/store/products", { method: id ? "PUT" : "POST", body: JSON.stringify(body) });
        showToast("Product saved");
        await loadStorefront();
    } catch (e) { showToast(e.message, "error"); }
}

async function uploadStImages(id, files) {
    if (!files || !files.length) return;
    const fd = new FormData();
    [...files].forEach(f => fd.append("files", f));
    try {
        const res = await fetch(`/api/admin/store/products/${id}/images`, { method: "POST", body: fd });
        if (!res.ok) throw new Error((await res.json()).message || "Upload failed");
        showToast("Images uploaded"); await loadStorefront(); const id2=document.getElementById("st-p-id").value; if (id2) loadStProductImages(Number(id2));
    } catch (e) { showToast(e.message, "error"); }
}

async function delStProduct(id) {
    if (!confirm("Delete this product?")) return;
    try { await apiFetch(`/api/admin/store/products/${id}`, { method: "DELETE" }); showToast("Product deleted"); await loadStorefront(); }
    catch (e) { showToast(e.message, "error"); }
}

/* ---------------- Categories ---------------- */
function renderStCategories() {
    const el = document.getElementById("st-categories");
    el.innerHTML = `
        <div class="section-header"><h3>Circular Categories</h3></div>
        <div class="settings-grid" style="margin-bottom:16px">
            <div class="field"><label>Name</label><input id="st-c-name"></div>
            <div class="field"><label>Slug</label><input id="st-c-slug" placeholder="auto"></div>
            <div class="field"><label>Order</label><input type="number" id="st-c-order" value="0"></div>
        </div>
        <button class="btn btn-primary" id="st-c-add" style="margin-bottom:16px">Add Category</button>
        <div class="table-wrap"><table><thead><tr><th>Category</th><th>Slug</th><th>Order</th><th>Status</th><th class="col-actions">Actions</th></tr></thead><tbody>
            ${stData.categories.map(c => `<tr>
                <td><div class="st-prod-cell">
                    ${c.imageUrl ? `<img class="st-thumb st-thumb-round" src="${stEsc(c.imageUrl)}" alt="" onerror="this.style.visibility='hidden'">` : `<span class="st-thumb st-thumb-round st-thumb-empty"></span>`}
                    <strong>${stEsc(c.name)}</strong>
                </div></td>
                <td>${stEsc(c.slug)}</td><td>${c.displayOrder}</td>
                <td>${c.active ? `<span class="pill-active">Active</span>` : `<span class="pill-inactive">Hidden</span>`}</td>
                <td class="row-actions">
                    <button class="btn btn-sm btn-outline icon-btn" data-st-cup="${c.id}" title="Move up" aria-label="Move up">${stIcon("up")}</button>
                    <button class="btn btn-sm btn-outline icon-btn" data-st-cdown="${c.id}" title="Move down" aria-label="Move down">${stIcon("down")}</button>
                    <label class="btn btn-sm btn-outline icon-btn" title="Upload category photo" aria-label="Upload category photo">${stIcon("image")}<input type="file" accept=".jpg,.jpeg,.png,.webp" hidden data-st-cimg="${c.id}"></label>
                    <button class="btn btn-sm btn-outline btn-danger icon-btn" data-st-cdel="${c.id}" title="Delete category" aria-label="Delete category">${stIcon("trash")}</button>
                </td></tr>`).join("") || `<tr><td colspan="5" class="empty-cell">No categories yet.</td></tr>`}</tbody></table></div>`;
    document.getElementById("st-c-add").addEventListener("click", async () => {
        const name = document.getElementById("st-c-name").value.trim();
        if (!name) return;
        await apiFetch("/api/admin/store/categories", { method: "POST", body: JSON.stringify({ name, slug: document.getElementById("st-c-slug").value.trim() || null, displayOrder: Number(document.getElementById("st-c-order").value) || 0 }) });
        showToast("Category added"); await loadStorefront();
    });
    el.querySelectorAll("[data-st-cdel]").forEach(b => b.addEventListener("click", async () => { if (!confirm("Delete category?")) return; await apiFetch(`/api/admin/store/categories/${b.dataset.stCdel}`, { method: "DELETE" }); await loadStorefront(); }));
    el.querySelectorAll("[data-st-cup]").forEach(b => b.addEventListener("click", () => moveStCategory(Number(b.dataset.stCup), -1)));
    el.querySelectorAll("[data-st-cdown]").forEach(b => b.addEventListener("click", () => moveStCategory(Number(b.dataset.stCdown), 1)));
    el.querySelectorAll("[data-st-cimg]").forEach(inp => inp.addEventListener("change", async e => {
        const fd = new FormData(); fd.append("file", e.target.files[0]);
        const res = await fetch(`/api/admin/store/categories/${inp.dataset.stCimg}/image`, { method: "POST", body: fd });
        if (!res.ok) showToast("Upload failed", "error"); await loadStorefront();
    }));
}

async function moveStCategory(id, direction) {
    const list = [...stData.categories].sort((a, b) => (a.displayOrder - b.displayOrder) || (a.id - b.id));
    const index = list.findIndex(c => c.id === id);
    const swap = index + direction;
    if (index < 0 || swap < 0 || swap >= list.length) return;
    const current = list[index];
    const other = list[swap];
    const currentOrder = current.displayOrder;
    const otherOrder = other.displayOrder === currentOrder ? currentOrder + direction : other.displayOrder;
    const body = (c, order) => ({ name: c.name, slug: c.slug, displayOrder: order, active: c.active });
    try {
        await apiFetch(`/api/admin/store/categories/${current.id}`, { method: "PUT", body: JSON.stringify(body(current, otherOrder)) });
        await apiFetch(`/api/admin/store/categories/${other.id}`, { method: "PUT", body: JSON.stringify(body(other, currentOrder)) });
        await loadStorefront();
    } catch (e) { showToast(e.message, "error"); }
}

/* ---------------- Banners ---------------- */
function renderStBanners() {
    const el = document.getElementById("st-banners");
    el.innerHTML = `
        <div class="section-header"><h3>Hero Banner / Reel</h3></div>
        <div class="settings-grid" style="margin-bottom:16px">
            <div class="field"><label>Caption</label><input id="st-b-caption" placeholder="Festive Silk Sarees"></div>
            <div class="field"><label>Link category slug</label><input id="st-b-link" placeholder="sarees"></div>
            <div class="field"><label>Order</label><input type="number" id="st-b-order" value="0"></div>
        </div>
        <button class="btn btn-primary" id="st-b-add" style="margin-bottom:16px">Add Banner</button>
        <div class="table-wrap"><table><thead><tr><th>Banner</th><th>Type</th><th>Link</th><th>Status</th><th class="col-actions">Actions</th></tr></thead><tbody>
            ${stData.banners.map(b => `<tr>
                <td><div class="st-prod-cell">
                    ${b.mediaUrl ? (b.mediaType === "VIDEO" ? `<video class="st-thumb" src="${stEsc(b.mediaUrl)}" muted></video>` : `<img class="st-thumb" src="${stEsc(b.mediaUrl)}" alt="" onerror="this.style.visibility='hidden'">`) : `<span class="st-thumb st-thumb-empty"></span>`}
                    <strong>${stEsc(b.titleCaption || "Untitled banner")}</strong>
                </div></td>
                <td><span class="mode-pill">${stEsc(b.mediaType)}</span></td>
                <td>${stEsc(b.linkCategorySlug || "—")}</td>
                <td>${b.active ? `<span class="pill-active">Live</span>` : `<span class="pill-inactive">Off</span>`}</td>
                <td class="row-actions">
                    <label class="btn btn-sm btn-outline icon-btn" title="Upload image or reel" aria-label="Upload media">${stIcon("image")}<input type="file" accept=".jpg,.jpeg,.png,.webp,.mp4,.webm" hidden data-st-bimg="${b.id}"></label>
                    <button class="btn btn-sm btn-outline icon-btn" data-st-btoggle="${b.id}" title="Toggle visibility" aria-label="Toggle visibility">${stIcon("power")}</button>
                    <button class="btn btn-sm btn-outline btn-danger icon-btn" data-st-bdel="${b.id}" title="Delete banner" aria-label="Delete banner">${stIcon("trash")}</button>
                </td></tr>`).join("") || `<tr><td colspan="5" class="empty-cell">No banners yet.</td></tr>`}</tbody></table></div>`;
    document.getElementById("st-b-add").addEventListener("click", async () => {
        await apiFetch("/api/admin/store/banners", { method: "POST", body: JSON.stringify({ titleCaption: document.getElementById("st-b-caption").value.trim(), linkCategorySlug: document.getElementById("st-b-link").value.trim() || null, displayOrder: Number(document.getElementById("st-b-order").value) || 0, active: true }) });
        showToast("Banner added"); await loadStorefront();
    });
    el.querySelectorAll("[data-st-btoggle]").forEach(b => b.addEventListener("click", async () => { await apiFetch(`/api/admin/store/banners/${b.dataset.stBtoggle}/toggle`, { method: "PATCH" }); await loadStorefront(); }));
    el.querySelectorAll("[data-st-bdel]").forEach(b => b.addEventListener("click", async () => { if (!confirm("Delete banner?")) return; await apiFetch(`/api/admin/store/banners/${b.dataset.stBdel}`, { method: "DELETE" }); await loadStorefront(); }));
    el.querySelectorAll("[data-st-bimg]").forEach(inp => inp.addEventListener("change", async e => {
        const fd = new FormData(); fd.append("file", e.target.files[0]);
        const res = await fetch(`/api/admin/store/banners/${inp.dataset.stBimg}/media`, { method: "POST", body: fd });
        if (!res.ok) showToast("Upload failed", "error"); await loadStorefront();
    }));
}

/* ---------------- Online shop orders ---------------- */
function shopPaymentText(status) {
    if (status === "PAID") return "Paid";
    if (status === "AWAITING_VERIFICATION") return "Awaiting verification";
    return "Payment pending";
}

function shopPaymentTone(status) {
    if (status === "PAID") return "text-success";
    if (status === "AWAITING_VERIFICATION") return "text-warn";
    return "text-danger";
}

function shopOrderItemsHtml(order) {
    const items = order.items || [];
    if (!items.length) return `<span class="muted small">No line items</span>`;
    return items.map(i => `<div class="shop-order-item">${stEsc(i.productName)}${i.selectedSize ? ` <span class="muted">(${stEsc(i.selectedSize)})</span>` : ""} <span class="muted">× ${i.quantity}</span></div>`).join("");
}

function shopOrderDate(value) {
    return stEsc((value || "").replace("T", " ").slice(0, 16));
}

async function loadShopOrders() {
    const tbody = document.getElementById("shop-orders-tbody");
    if (!tbody) return;
    tbody.innerHTML = `<tr><td colspan="7" class="empty-cell">Loading online orders...</td></tr>`;
    try {
        const page = await apiFetch("/api/admin/store/orders?page=0&size=100");
        stData.orders = (page && page.content) || [];
        renderShopOrders();
        updateShopOrderBadge();
    } catch (error) {
        tbody.innerHTML = `<tr><td colspan="7" class="empty-cell">${stEsc(error.message)}</td></tr>`;
    }
}

function renderShopOrders() {
    const orders = stData.orders || [];
    const verifyCount = orders.filter(o => o.paymentStatus === "AWAITING_VERIFICATION").length;
    const unpaidCount = orders.filter(o => o.paymentStatus !== "PAID").length;
    const openCount = orders.filter(o => !["DELIVERED", "CANCELLED"].includes(o.orderStatus)).length;

    const stats = document.getElementById("shop-order-stats");
    if (stats) {
        stats.innerHTML = `
            <div class="shop-stat"><span>Total orders</span><strong>${orders.length}</strong></div>
            <div class="shop-stat ${verifyCount ? "warn" : ""}"><span>Awaiting verification</span><strong>${verifyCount}</strong></div>
            <div class="shop-stat ${unpaidCount ? "danger" : ""}"><span>Unpaid</span><strong>${unpaidCount}</strong></div>
            <div class="shop-stat"><span>To fulfil</span><strong>${openCount}</strong></div>`;
    }

    const setup = document.getElementById("shop-orders-setup");
    if (setup) {
        const upiMissing = !state.settings?.upiId;
        const cardMissing = !state.settings?.razorpayConfigured;
        if (upiMissing || cardMissing) {
            const parts = [];
            if (upiMissing) parts.push("<strong>UPI is off.</strong> Add your UPI ID so customers can scan and pay.");
            if (cardMissing) parts.push("<strong>Online cards are optional.</strong> Add Razorpay keys to accept card payments.");
            setup.innerHTML = `<div class="setup-copy"><span class="setup-title">Payment setup</span><span>${parts.join(" ")}</span></div><button class="btn btn-sm btn-outline" onclick="switchView('settings')">Open Settings</button>`;
            setup.classList.remove("hidden");
        } else {
            setup.classList.add("hidden");
        }
    }

    const statuses = ["PLACED", "CONFIRMED", "PACKED", "SHIPPED", "DELIVERED", "CANCELLED"];
    const tbody = document.getElementById("shop-orders-tbody");
    if (!tbody) return;
    const updated = document.getElementById("shop-orders-updated");
    if (updated) updated.textContent = `Updated ${new Date().toLocaleTimeString("en-IN", { hour: "2-digit", minute: "2-digit" })}`;

    tbody.innerHTML = orders.map(o => {
        const paymentRef = o.paymentReference
            ? `<div class="pay-ref" title="Payment reference">Ref: ${stEsc(o.paymentReference)}</div>`
            : "";
        const submitted = o.paymentSubmittedAt
            ? `<div class="muted small">Submitted ${shopOrderDate(o.paymentSubmittedAt)}</div>`
            : "";
        const address = o.deliveryType === "DELIVERY" && o.shippingAddress
            ? `<div class="muted small addr" title="${stEsc(o.shippingAddress)}">${stEsc(o.shippingAddress)}</div>`
            : `<div class="muted small">Store pickup</div>`;
        return `<tr>
            <td data-label="Order">
                <button class="link-btn" data-shop-view="${o.id}">${stEsc(o.orderNumber)}</button>
                <div class="muted small">${shopOrderDate(o.createdAt)}</div>
                <span class="mode-pill">${stEsc(o.deliveryType)}</span>
            </td>
            <td data-label="Customer">
                <strong>${stEsc(o.customerName)}</strong>
                <div class="muted small">${stEsc(o.customerPhone)}</div>
                ${address}
            </td>
            <td data-label="Items" class="shop-items-cell">${shopOrderItemsHtml(o)}</td>
            <td data-label="Payment">
                <span class="mode-pill">${stEsc(o.paymentMode)}</span>
                <div class="small ${shopPaymentTone(o.paymentStatus)}">${shopPaymentText(o.paymentStatus)}</div>
                ${paymentRef}${submitted}
            </td>
            <td data-label="Total" class="st-price">${stMoney(o.totalAmount)}</td>
            <td data-label="Fulfilment">
                <select class="status-select status-${stEsc(o.orderStatus)} shop-order-status" data-shop-status="${o.id}">
                    ${statuses.map(s => `<option value="${s}" ${s === o.orderStatus ? "selected" : ""}>${s}</option>`).join("")}
                </select>
            </td>
            <td data-label="Actions" class="row-actions shop-row-actions">
                <button class="btn btn-sm btn-outline" data-shop-view="${o.id}">View</button>
                ${o.paymentStatus !== "PAID" ? `<button class="btn btn-sm btn-outline" data-shop-paid="${o.id}">Mark paid</button>` : ""}
                <a class="btn btn-sm btn-outline icon-btn" target="_blank" rel="noopener" title="Message on WhatsApp" aria-label="Message on WhatsApp" href="https://wa.me/${stEsc((state.settings?.whatsappCountryCode || "91").replace(/\D/g, ""))}${stEsc((o.customerPhone || "").replace(/\D/g, ""))}?text=${encodeURIComponent("Hi, update on your Airaa order " + o.orderNumber + ": " + o.orderStatus)}">${stIcon("chat")}</a>
            </td>
        </tr>`;
    }).join("") || `<tr><td colspan="7" class="empty-cell">No online orders yet. New storefront checkouts appear here automatically. Press Refresh after placing one.</td></tr>`;

    tbody.querySelectorAll("[data-shop-view]").forEach(btn => {
        btn.addEventListener("click", () => openShopOrderDetail(Number(btn.dataset.shopView)));
    });
    tbody.querySelectorAll("[data-shop-paid]").forEach(btn => {
        btn.addEventListener("click", () => setShopOrderPayment(Number(btn.dataset.shopPaid), "PAID"));
    });
    tbody.querySelectorAll("[data-shop-status]").forEach(select => {
        select.addEventListener("change", async () => {
            try {
                await apiFetch(`/api/admin/store/orders/${select.dataset.shopStatus}/status`, {
                    method: "PATCH", body: JSON.stringify({ status: select.value })
                });
                showToast("Order status updated", "success");
            } catch (error) {
                showToast(error.message, "error");
            }
            await loadShopOrders();
        });
    });
}

async function setShopOrderPayment(orderId, status) {
    try {
        await apiFetch(`/api/admin/store/orders/${orderId}/payment-status`, {
            method: "PATCH", body: JSON.stringify({ paymentStatus: status })
        });
        showToast(status === "PAID" ? "Payment marked as received" : "Payment status updated", "success");
    } catch (error) {
        showToast(error.message, "error");
    }
    await loadShopOrders();
    if (state.currentView === "shop-orders") {
        const open = document.getElementById("shop-order-modal");
        if (open && !open.classList.contains("hidden")) openShopOrderDetail(orderId);
    }
}

function openShopOrderDetail(orderId) {
    const order = (stData.orders || []).find(o => Number(o.id) === Number(orderId));
    if (!order) { showToast("Order not found. Refresh and try again.", "error"); return; }
    const detail = document.getElementById("shop-order-detail");
    const items = order.items || [];
    const rows = items.map(i => `<tr>
        <td>${stEsc(i.productName)}${i.selectedSize ? `<div class="muted small">Size ${stEsc(i.selectedSize)}</div>` : ""}</td>
        <td class="text-right">${i.quantity}</td>
        <td class="text-right">${stMoney(i.unitPrice)}</td>
        <td class="text-right">${stMoney(i.lineTotal)}</td>
    </tr>`).join("");
    const gst = Number(order.gstPercent || 0) > 0
        ? `<div class="totals-line"><span>GST ${order.gstPercent}%</span><span>${stMoney(order.gstAmount)}</span></div>` : "";
    const payActions = order.paymentStatus === "PAID"
        ? `<span class="setup-pill ok">Payment received</span>`
        : `<button class="btn btn-sm btn-primary" data-detail-paid="${order.id}">Mark payment received</button>`;
    detail.innerHTML = `
        <div class="shop-detail-head">
            <div>
                <span class="eyebrow">Storefront order</span>
                <h3>${stEsc(order.orderNumber)}</h3>
                <p class="muted small">Placed ${shopOrderDate(order.createdAt)}</p>
            </div>
            <div class="shop-detail-badges">
                <span class="status-pill">${stEsc(order.orderStatus)}</span>
                <span class="setup-pill ${order.paymentStatus === "PAID" ? "ok" : ""}">${shopPaymentText(order.paymentStatus)}</span>
            </div>
        </div>
        <div class="detail-summary">
            <div><b>Customer</b>${stEsc(order.customerName)}<div class="muted small">${stEsc(order.customerPhone)}</div></div>
            <div><b>Delivery</b>${stEsc(order.deliveryType)}<div class="muted small">${order.shippingAddress ? stEsc(order.shippingAddress) : "Store pickup"}</div></div>
            <div><b>Payment method</b>${stEsc(order.paymentMode)}<div class="muted small">${order.paymentGateway ? stEsc(order.paymentGateway) : "No gateway"}</div></div>
            <div><b>Payment reference</b>${order.paymentReference ? stEsc(order.paymentReference) : "—"}${order.paymentSubmittedAt ? `<div class="muted small">Submitted ${shopOrderDate(order.paymentSubmittedAt)}</div>` : ""}</div>
        </div>
        <div class="table-wrap" style="margin-top:16px">
            <table>
                <thead><tr><th>Item</th><th class="text-right">Qty</th><th class="text-right">Price</th><th class="text-right">Line total</th></tr></thead>
                <tbody>${rows || `<tr><td colspan="4" class="empty-cell">No items</td></tr>`}</tbody>
            </table>
        </div>
        <div class="shop-totals">
            <div class="totals-line"><span>Subtotal</span><span>${stMoney(order.subtotalAmount)}</span></div>
            ${gst}
            <div class="totals-line total"><span>Total</span><span>${stMoney(order.totalAmount)}</span></div>
        </div>
        <div class="shop-pay-actions">
            ${payActions}
            ${order.paymentStatus === "AWAITING_VERIFICATION" ? `<span class="text-warn small">Customer submitted a UPI reference. Verify it in your UPI app before marking paid.</span>` : ""}
        </div>
        <div class="modal-footer">
            <button class="btn btn-outline" onclick="closeModal('shop-order-modal')">Close</button>
            <a class="btn btn-outline" target="_blank" rel="noopener" href="https://wa.me/${stEsc((state.settings?.whatsappCountryCode || "91").replace(/\D/g, ""))}${stEsc((order.customerPhone || "").replace(/\D/g, ""))}?text=${encodeURIComponent("Hi, update on your Airaa order " + order.orderNumber + ": " + order.orderStatus)}">WhatsApp customer</a>
        </div>`;
    detail.querySelectorAll("[data-detail-paid]").forEach(btn => {
        btn.addEventListener("click", () => setShopOrderPayment(Number(btn.dataset.detailPaid), "PAID"));
    });
    document.getElementById("shop-order-modal").classList.remove("hidden");
}

function updateShopOrderBadge() {
    const orders = stData.orders || [];
    const actionable = orders.filter(o => o.orderStatus !== "CANCELLED"
        && (o.paymentStatus !== "PAID" || !["DELIVERED", "CANCELLED"].includes(o.orderStatus))).length;
    const badge = document.getElementById("online-orders-badge");
    if (!badge) return;
    badge.textContent = actionable;
    badge.classList.toggle("hidden", actionable === 0);
}

async function refreshShopOrderBadge() {
    if (!state.user || !state.user.username) return;
    try {
        const page = await apiFetch("/api/admin/store/orders?page=0&size=100");
        stData.orders = (page && page.content) || [];
        updateShopOrderBadge();
        if (state.currentView === "shop-orders") renderShopOrders();
    } catch {
        /* the badge is a convenience; never block the dashboard on it */
    }
}

/* alias used by the Storefront CMS section */
async function apiFetch(url, options = {}) { return apiRequest(url, options); }

/* ---- product image manager (drag-and-drop, primary, delete) ---- */
async function loadStProductImages(id) {
    let box = document.getElementById("st-images");
    if (!box) {
        box = document.createElement("div");
        box.id = "st-images";
        box.style.marginTop = "10px";
        document.getElementById("st-product-form").appendChild(box);
    }
    const drop = `<div id="st-drop" class="st-drop" style="border:2px dashed var(--border,#ccc);border-radius:8px;padding:14px;text-align:center;margin-top:8px;cursor:pointer">Drag & drop images here, or click to choose (.jpg/.jpeg/.png/.webp, 5MB)</div>`;
    let list = "";
    try {
        const p = await apiFetch(`/api/admin/store/products/${id}`);
        list = `<div style="display:flex;gap:8px;flex-wrap:wrap;margin-top:8px">${(p.images || []).map(i => `
            <div style="text-align:center;font-size:11px">
                <img src="${stEsc(i.imageUrl)}" style="width:70px;height:70px;object-fit:cover;border-radius:6px;border:${i.primary ? "2px solid var(--primary,#333)" : "1px solid #ddd"}" onerror="this.style.display='none'"><br>
                ${i.primary ? "<b>Primary</b>" : `<button class="btn btn-sm btn-outline" data-set-primary="${i.id}">Set primary</button>`}
                <button class="btn btn-sm btn-outline btn-danger icon-btn" data-del-img="${i.id}" title="Remove image" aria-label="Remove image">${stIcon("trash")}</button>
            </div>`).join("")}</div>`;
    } catch {}
    box.innerHTML = `<h4 style="margin:12px 0 4px">Product images</h4>${list}${drop}`;
    const dropzone = document.getElementById("st-drop");
    const pick = () => { const inp = document.createElement("input"); inp.type = "file"; inp.multiple = true; inp.accept = ".jpg,.jpeg,.png,.webp"; inp.onchange = e => uploadStImages(id, e.target.files); inp.click(); };
    dropzone.addEventListener("click", pick);
    dropzone.addEventListener("dragover", e => { e.preventDefault(); dropzone.style.background = "#f3f4f6"; });
    dropzone.addEventListener("dragleave", () => dropzone.style.background = "");
    dropzone.addEventListener("drop", e => { e.preventDefault(); dropzone.style.background = ""; uploadStImages(id, e.dataTransfer.files); });
    box.querySelectorAll("[data-set-primary]").forEach(b => b.addEventListener("click", async () => { await apiFetch(`/api/admin/store/products/${id}/images/${b.dataset.setPrimary}/primary`, { method: "POST" }); loadStProductImages(id); loadStorefront(); }));
    box.querySelectorAll("[data-del-img]").forEach(b => b.addEventListener("click", async () => { await apiFetch(`/api/admin/store/products/${id}/images/${b.dataset.delImg}`, { method: "DELETE" }); loadStProductImages(id); loadStorefront(); }));
}
