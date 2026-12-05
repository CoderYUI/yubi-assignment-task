// Replace with your live Render URL before deploying to Vercel:
// e.g. "https://yubi-bond-pricing.onrender.com/api/v1"
const API_BASE_URL = "http://localhost:8080/api/v1";

let activeBondId = null;
let lastCleanPrice = null;

const el = (id) => document.getElementById(id);

// Theme switching (Warm Light / Matte Charcoal Dark)
const root = document.documentElement;
const savedTheme = localStorage.getItem("theme");
const systemPrefersDark = window.matchMedia("(prefers-color-scheme: dark)").matches;
root.dataset.theme = savedTheme || (systemPrefersDark ? "dark" : "light");

el("theme-toggle").addEventListener("click", () => {
    const nextTheme = root.dataset.theme === "dark" ? "light" : "dark";
    root.dataset.theme = nextTheme;
    localStorage.setItem("theme", nextTheme);
});

function showError(msg) {
    const toast = el("error-toast");
    toast.textContent = msg;
    toast.classList.remove("hidden");
    setTimeout(() => toast.classList.add("hidden"), 5000);
}

async function apiFetch(path, options = {}) {
    const res = await fetch(`${API_BASE_URL}${path}`, {
        headers: { "Content-Type": "application/json" },
        ...options
    });
    const data = await res.json().catch(() => ({}));
    if (!res.ok) {
        throw new Error(data.message || `HTTP ${res.status}`);
    }
    return data;
}

async function checkHealth() {
    const badge = el("api-status");
    try {
        const data = await apiFetch("/health");
        badge.textContent = `API: ${data.status}`;
        badge.className = "ui-status ui-status-success ui-status-live";
    } catch {
        badge.textContent = "API: Offline";
        badge.className = "ui-status ui-status-danger";
    }
}

el("bond-form").addEventListener("submit", async (e) => {
    e.preventDefault();
    try {
        const payload = {
            issueDate: el("issueDate").value,
            maturityDate: el("maturityDate").value,
            faceValue: parseFloat(el("faceValue").value),
            couponRate: parseFloat(el("couponRate").value),
            frequency: el("frequency").value,
            dayCount: el("dayCount").value
        };
        const bond = await apiFetch("/bonds", {
            method: "POST",
            body: JSON.stringify(payload)
        });

        activeBondId = bond.id;
        el("active-bond-id").textContent = bond.id;
        el("settlementDate").value = bond.issueDate;

        const info = el("bond-created-info");
        info.textContent = `Created Bond ${bond.id} (${bond.frequency}, ${bond.dayCount})`;
        info.classList.remove("hidden");

        el("price-btn").disabled = false;
        el("solve-yield-btn").disabled = false;
        el("elasticity-btn").disabled = false;

        await loadCashFlows(bond.id);
    } catch (err) {
        showError(err.message);
    }
});

async function loadCashFlows(bondId) {
    const flows = await apiFetch(`/bonds/${bondId}/cashflows`);
    el("cf-count").textContent = `${flows.length} cash flows`;
    el("cashflows-body").innerHTML = flows.map((cf, idx) => `
        <tr>
            <td>${idx + 1}</td>
            <td>${cf.date}</td>
            <td>${cf.type}</td>
            <td>${Number(cf.amount).toFixed(2)}</td>
        </tr>
    `).join("");
}

el("price-btn").addEventListener("click", async () => {
    if (!activeBondId) return;
    try {
        const y = parseFloat(el("yieldInput").value);
        const settlementDate = el("settlementDate").value || null;

        const priceRes = await apiFetch(`/bonds/${activeBondId}/price`, {
            method: "POST",
            body: JSON.stringify({ yield: y, settlementDate })
        });

        lastCleanPrice = priceRes.cleanPrice;
        el("clean-price").textContent = Number(priceRes.cleanPrice).toFixed(4);
        el("dirty-price").textContent = Number(priceRes.dirtyPrice).toFixed(4);
        el("accrued-interest").textContent = Number(priceRes.accruedInterest).toFixed(4);
        el("marketPriceInput").value = Number(priceRes.cleanPrice).toFixed(4);

        const qs = settlementDate ? `?yield=${y}&settlementDate=${settlementDate}` : `?yield=${y}`;
        const riskRes = await apiFetch(`/bonds/${activeBondId}/risk${qs}`);
        el("mac-duration").textContent = Number(riskRes.macaulayDuration).toFixed(4);
        el("mod-duration").textContent = Number(riskRes.modifiedDuration).toFixed(4);
        el("convexity").textContent = Number(riskRes.convexity).toFixed(4);

        const scenarios = [
            { label: "Yield - 1%", y: Math.max(0.0001, y - 0.01) },
            { label: "Base Yield", y },
            { label: "Yield + 1%", y: y + 0.01 }
        ];
        const rows = await Promise.all(scenarios.map(async (s) => {
            const r = await apiFetch(`/bonds/${activeBondId}/price`, {
                method: "POST",
                body: JSON.stringify({ yield: s.y, settlementDate })
            });
            return `<tr><td>${s.label}</td><td>${(s.y * 100).toFixed(2)}%</td><td>${Number(r.cleanPrice).toFixed(4)}</td></tr>`;
        }));
        el("sensitivity-body").innerHTML = rows.join("");
    } catch (err) {
        showError(err.message);
    }
});

el("solve-yield-btn").addEventListener("click", async () => {
    if (!activeBondId) return;
    try {
        const marketPrice = parseFloat(el("marketPriceInput").value);
        const settlementDate = el("settlementDate").value || null;
        const res = await apiFetch(`/bonds/${activeBondId}/yield`, {
            method: "POST",
            body: JSON.stringify({ marketPrice, settlementDate })
        });
        const box = el("yield-solver-result");
        box.textContent = `Solved YTM: ${(res.yield * 100).toFixed(4)}% (${res.iterations} iterations)`;
        box.classList.remove("hidden");
    } catch (err) {
        showError(err.message);
    }
});

el("elasticity-btn").addEventListener("click", async () => {
    if (!activeBondId) return;
    try {
        const orderSize = parseFloat(el("orderSize").value);
        const availableLiquidity = parseFloat(el("availableLiquidity").value);
        const res = await apiFetch(`/bonds/${activeBondId}/elasticity`, {
            method: "POST",
            body: JSON.stringify({ basePrice: lastCleanPrice, orderSize, availableLiquidity })
        });
        const box = el("elasticity-result");
        box.textContent = `Adjusted Price: ${Number(res.adjustedPrice).toFixed(4)} (Impact: ${(res.elasticityFactor * 100).toFixed(4)}%)`;
        box.classList.remove("hidden");
    } catch (err) {
        showError(err.message);
    }
});

checkHealth();