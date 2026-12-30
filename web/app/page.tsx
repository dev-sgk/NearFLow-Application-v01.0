"use client";

import React, { useCallback, useEffect, useState } from "react";
import {
  LogOut,
  Minus,
  Package,
  Plus,
  RefreshCw,
  Search,
  ShoppingBag,
  Store,
  Truck,
  User,
} from "lucide-react";
import {
  clearSession,
  loadSession,
  nerzoApi,
  setSessionChangeListener,
  StoredSession,
} from "@/lib/api";
import { AppRole, ShopSnapshotDto } from "@/lib/types";
import { NerzoLogo } from "@/components/NerzoLogo";
import { AuthModal } from "@/components/AuthModal";
import { CartDrawer } from "@/components/CartDrawer";
import { OwnerPortal } from "@/components/OwnerPortal";

type ViewTab = "shop" | "orders" | "owner";

function emojiFor(categoryId: string, name: string) {
  const s = `${categoryId} ${name}`.toLowerCase();
  if (s.includes("water") || s.includes("can")) return "💧";
  if (s.includes("rice")) return "🍚";
  if (s.includes("dal") || s.includes("pulse")) return "🫘";
  if (s.includes("oil")) return "🫒";
  return "🛒";
}

export default function HomePage() {
  const [tab, setTab] = useState<ViewTab>("shop");
  const [shopCode, setShopCode] = useState("NERZO");
  const [shopInput, setShopInput] = useState("NERZO");
  const [session, setSession] = useState<StoredSession | null>(null);
  const [snapshot, setSnapshot] = useState<ShopSnapshotDto | null>(null);
  const [loading, setLoading] = useState(true);
  const [selectedCat, setSelectedCat] = useState("ALL");
  const [query, setQuery] = useState("");
  const [cart, setCart] = useState<Record<string, number>>({});
  const [authOpen, setAuthOpen] = useState(false);
  const [authDefaultRole, setAuthDefaultRole] = useState<AppRole>("CUSTOMER");
  const [cartOpen, setCartOpen] = useState(false);
  const [toast, setToast] = useState<string | null>(null);

  const toastTimerRef = React.useRef<ReturnType<typeof setTimeout> | null>(null);
  const showToast = useCallback((msg: string) => {
    setToast(msg);
    if (toastTimerRef.current) clearTimeout(toastTimerRef.current);
    toastTimerRef.current = setTimeout(() => setToast(null), 3200);
  }, []);

  const fetchShop = useCallback(
    async (code: string, activeSession?: StoredSession | null) => {
      const clean = code.trim().toUpperCase() || "NERZO";
      setLoading(true);
      try {
        const tokenForShop =
          activeSession && activeSession.shopCode.toUpperCase() === clean
            ? activeSession.accessToken
            : null;
        const snap = await nerzoApi.getSnapshot(clean, tokenForShop);
        setSnapshot(snap);
        setShopCode(clean);
        setShopInput(clean);
      } catch (e) {
        showToast(e instanceof Error ? e.message : "Failed to load shop");
      } finally {
        setLoading(false);
      }
    },
    [showToast]
  );

  useEffect(() => {
    setSessionChangeListener((next) => setSession(next));
    const saved = loadSession();
    setSession(saved);
    const initialCode = saved?.shopCode || "NERZO";
    fetchShop(initialCode, saved);
    return () => setSessionChangeListener(null);
  }, [fetchShop]);

  const categories = snapshot?.categories || [];
  const products = (snapshot?.products || []).filter((p) => {
    const matchCat = selectedCat === "ALL" || p.categoryId === selectedCat;
    const q = query.trim().toLowerCase();
    const matchQ =
      !q ||
      p.name.en.toLowerCase().includes(q) ||
      p.unit.en.toLowerCase().includes(q);
    return matchCat && matchQ;
  });

  const cartCount = Object.values(cart).reduce((s, q) => s + q, 0);
  const cartTotal = Object.entries(cart).reduce((s, [pid, q]) => {
    const p = snapshot?.products.find((x) => x.id === pid);
    return s + (p ? p.priceInr * q : 0);
  }, 0);

  function updateQty(productId: string, delta: number) {
    setCart((prev) => {
      const next = (prev[productId] || 0) + delta;
      const copy = { ...prev };
      if (next <= 0) delete copy[productId];
      else copy[productId] = next;
      return copy;
    });
  }

  async function handleCheckoutSubmit(payload: {
    address: string;
    slot: string;
    paymentMode: string;
  }) {
    if (!session || !snapshot) {
      setCartOpen(false);
      setAuthDefaultRole("CUSTOMER");
      setAuthOpen(true);
      return;
    }
    const items = Object.entries(cart)
      .map(([pid, qty]) => {
        const p = snapshot.products.find((x) => x.id === pid);
        return p
          ? {
              productId: p.id,
              productName: p.name,
              unitPriceInr: p.priceInr,
              quantity: qty,
            }
          : null;
      })
      .filter((x) => x !== null);

    const updated = await nerzoApi.placeOrder(shopCode, session.accessToken, {
      customerId: snapshot.activeCustomerId || "cust_me",
      items,
      paymentMode: payload.paymentMode,
      slotEn: payload.slot,
      slotTa: payload.slot,
      deliveryAddress: payload.address,
    });
    setSnapshot(updated);
    setCart({});
    setCartOpen(false);
    setTab("orders");
    showToast("Order placed successfully!");
  }

  async function handleLogout() {
    if (session) {
      try {
        await nerzoApi.logout(session.accessToken, session.refreshToken);
      } catch {
        // Ignore network errors during logout
      }
    }
    clearSession();
    setSession(null);
    setCart({});
    setSelectedCat("ALL");
    setQuery("");
    showToast("Signed out securely");
    await fetchShop(shopCode, null);
  }

  const activeCustomer = snapshot?.customers.find(
    (c) => c.id === snapshot.activeCustomerId
  );

  return (
    <div className="min-h-screen pb-28">
      {/* Header */}
      <header className="nerzo-hero-gradient sticky top-0 z-30 text-white shadow-lg">
        <div className="mx-auto max-w-6xl px-4 py-3.5 sm:px-6">
          <div className="flex flex-wrap items-center justify-between gap-3">
            <button
              onClick={() => setTab("shop")}
              className="flex items-center gap-2.5 text-left"
            >
              <NerzoLogo size={40} />
              <div>
                <div className="text-xl font-extrabold leading-none tracking-tight">
                  Nerzo
                </div>
                <div className="mt-0.5 text-[11px] font-semibold text-blue-100">
                  {snapshot?.shop.name.en || "Fast Local Essentials"}
                </div>
              </div>
            </button>

            <div className="flex items-center gap-2">
              {session ? (
                <>
                  <span className="hidden rounded-full bg-white/15 px-3 py-1.5 text-xs font-bold sm:inline-flex sm:items-center sm:gap-1.5">
                    {session.role === "OWNER" ? (
                      <Store className="h-3.5 w-3.5 text-nerzo-volt" />
                    ) : (
                      <User className="h-3.5 w-3.5 text-nerzo-volt" />
                    )}
                    {session.role} • {session.phone.slice(-4)}
                  </span>
                  <button
                    onClick={handleLogout}
                    className="inline-flex items-center gap-1.5 rounded-full border border-white/25 bg-white/15 px-3 py-1.5 text-xs font-bold hover:bg-white/25"
                  >
                    <LogOut className="h-3.5 w-3.5" />
                    Sign Out
                  </button>
                </>
              ) : (
                <button
                  onClick={() => {
                    setAuthDefaultRole("CUSTOMER");
                    setAuthOpen(true);
                  }}
                  className="rounded-full bg-nerzo-volt px-4 py-2 text-xs font-extrabold text-nerzo-deep shadow-sm hover:opacity-95"
                >
                  Login / Sign Up
                </button>
              )}
            </div>
          </div>

          <nav className="mt-3 flex gap-2 overflow-x-auto no-scrollbar">
            {[
              { id: "shop", label: "Storefront", icon: ShoppingBag },
              { id: "orders", label: "My Orders", icon: Package },
              { id: "owner", label: "Owner Portal", icon: Store },
            ].map(({ id, label, icon: Icon }) => (
              <button
                key={id}
                onClick={() => setTab(id as ViewTab)}
                className={`inline-flex shrink-0 items-center gap-1.5 rounded-full px-4 py-1.5 text-xs font-extrabold transition ${
                  tab === id
                    ? "bg-white text-nerzo-deep shadow-sm"
                    : "bg-white/15 text-blue-100 hover:bg-white/25"
                }`}
              >
                <Icon className="h-3.5 w-3.5" />
                {label}
              </button>
            ))}
          </nav>
        </div>
      </header>

      <main className="mx-auto max-w-6xl px-4 pt-6 sm:px-6">
        {tab === "shop" && (
          <div className="space-y-6">
            {/* Hero */}
            <div className="nerzo-hero-gradient flex flex-wrap items-center justify-between gap-5 rounded-3xl p-6 text-white shadow-card sm:p-8">
              <div className="max-w-xl">
                <span className="inline-flex items-center gap-1 rounded-full bg-nerzo-volt px-3 py-1 text-[11px] font-extrabold text-nerzo-deep">
                  <Truck className="h-3 w-3" /> FAST LOCAL DELIVERY
                </span>
                <h1 className="mt-3 text-3xl font-extrabold leading-tight sm:text-4xl">
                  {snapshot?.shop.name.en || "Your Needs. Our Flow."}
                </h1>
                <p className="mt-2 text-sm text-blue-100">
                  Fresh water cans, rice, dal, cooking oil, and daily home
                  essentials — straight from your trusted neighbourhood shop.
                </p>
              </div>
              <form
                onSubmit={(e) => {
                  e.preventDefault();
                  fetchShop(shopInput, session);
                }}
                className="flex w-full gap-2 sm:w-auto"
              >
                <input
                  value={shopInput}
                  onChange={(e) => setShopInput(e.target.value.toUpperCase())}
                  placeholder="Shop code (NERZO)"
                  className="w-full rounded-xl bg-white px-3.5 py-2.5 text-sm font-bold uppercase text-nerzo-ink outline-none sm:w-44"
                />
                <button
                  type="submit"
                  className="shrink-0 rounded-xl bg-nerzo-volt px-4 py-2.5 text-sm font-extrabold text-nerzo-deep hover:opacity-95"
                >
                  Open
                </button>
              </form>
            </div>

            {/* Search & Categories */}
            <div className="flex flex-wrap items-center gap-3">
              <div className="flex flex-1 items-center gap-2 rounded-2xl border border-nerzo-stroke bg-white px-4 py-2.5 shadow-sm focus-within:border-nerzo-royal">
                <Search className="h-4 w-4 text-nerzo-subtle" />
                <input
                  value={query}
                  onChange={(e) => setQuery(e.target.value)}
                  placeholder="Search water cans, rice, dal, oil…"
                  className="w-full text-sm outline-none"
                />
              </div>
              <button
                onClick={() => fetchShop(shopCode, session)}
                className="inline-flex items-center gap-1.5 rounded-2xl border border-nerzo-stroke bg-white px-4 py-2.5 text-sm font-bold text-nerzo-deep hover:bg-nerzo-soft"
              >
                <RefreshCw
                  className={`h-4 w-4 ${loading ? "animate-spin" : ""}`}
                />
                Refresh
              </button>
            </div>

            <div className="flex gap-2 overflow-x-auto pb-1 no-scrollbar">
              {[{ id: "ALL", name: { en: "All", ta: "அனைத்தும்" } }, ...categories].map(
                (c) => (
                  <button
                    key={c.id}
                    onClick={() => setSelectedCat(c.id)}
                    className={`shrink-0 rounded-full border px-4 py-1.5 text-xs font-extrabold transition ${
                      selectedCat === c.id
                        ? "border-nerzo-royal bg-nerzo-soft text-nerzo-deep"
                        : "border-nerzo-stroke bg-white text-nerzo-muted hover:text-nerzo-ink"
                    }`}
                  >
                    {c.name.en}
                  </button>
                )
              )}
            </div>

            {/* Product Grid */}
            {loading && !snapshot ? (
              <div className="grid grid-cols-2 gap-4 md:grid-cols-3 lg:grid-cols-4">
                {[1, 2, 3, 4].map((n) => (
                  <div
                    key={n}
                    className="h-48 animate-pulse rounded-2xl border border-nerzo-stroke bg-white"
                  />
                ))}
              </div>
            ) : products.length === 0 ? (
              <div className="rounded-2xl border border-nerzo-stroke bg-white p-12 text-center text-sm text-nerzo-muted">
                No products match your filter in{" "}
                <strong className="text-nerzo-deep">{shopCode}</strong>.
              </div>
            ) : (
              <div className="grid grid-cols-2 gap-4 md:grid-cols-3 lg:grid-cols-4">
                {products.map((p) => {
                  const qty = cart[p.id] || 0;
                  return (
                    <div
                      key={p.id}
                      className="flex flex-col rounded-2xl border border-nerzo-stroke bg-white p-4 shadow-card transition hover:-translate-y-0.5 hover:shadow-lg"
                    >
                      <div className="mb-3 flex h-14 w-14 items-center justify-center rounded-2xl bg-nerzo-soft text-3xl">
                        {emojiFor(p.categoryId, p.name.en)}
                      </div>
                      <h3 className="text-sm font-extrabold text-nerzo-ink sm:text-base">
                        {p.name.en}
                      </h3>
                      <p className="text-xs text-nerzo-muted">
                        {p.unit.en} • Stock: {p.stockCount}
                      </p>
                      <div className="mt-auto flex items-center justify-between pt-4">
                        <span className="text-lg font-extrabold text-nerzo-deep">
                          ₹{p.priceInr}
                        </span>
                        {!p.isAvailable ? (
                          <span className="rounded-full bg-amber-100 px-2.5 py-1 text-[10px] font-bold text-amber-800">
                            Out of stock
                          </span>
                        ) : qty > 0 ? (
                          <div className="flex items-center gap-2 rounded-xl bg-nerzo-deep px-2 py-1 text-white">
                            <button
                              onClick={() => updateQty(p.id, -1)}
                              className="text-nerzo-volt"
                            >
                              <Minus className="h-3.5 w-3.5" />
                            </button>
                            <span className="min-w-[14px] text-center text-xs font-extrabold">
                              {qty}
                            </span>
                            <button
                              onClick={() => updateQty(p.id, 1)}
                              className="text-nerzo-volt"
                            >
                              <Plus className="h-3.5 w-3.5" />
                            </button>
                          </div>
                        ) : (
                          <button
                            onClick={() => updateQty(p.id, 1)}
                            className="rounded-xl bg-nerzo-soft px-3 py-1.5 text-xs font-extrabold text-nerzo-deep hover:bg-blue-100"
                          >
                            ADD +
                          </button>
                        )}
                      </div>
                    </div>
                  );
                })}
              </div>
            )}
          </div>
        )}

        {tab === "orders" && (
          <div className="space-y-4">
            <div className="flex items-center justify-between">
              <h2 className="text-2xl font-extrabold text-nerzo-ink">
                My Orders
              </h2>
              <button
                onClick={() => fetchShop(shopCode, session)}
                className="inline-flex items-center gap-1.5 rounded-xl border border-nerzo-stroke bg-white px-4 py-2 text-xs font-bold text-nerzo-deep"
              >
                <RefreshCw className="h-3.5 w-3.5" /> Refresh
              </button>
            </div>
            {!session ? (
              <div className="rounded-2xl border border-nerzo-stroke bg-white p-10 text-center">
                <p className="mb-4 text-sm text-nerzo-muted">
                  Sign in to track your orders, empty cans, and monthly ledger.
                </p>
                <button
                  onClick={() => {
                    setAuthDefaultRole("CUSTOMER");
                    setAuthOpen(true);
                  }}
                  className="rounded-xl bg-nerzo-deep px-5 py-2.5 text-sm font-extrabold text-white"
                >
                  Login / Sign Up
                </button>
              </div>
            ) : (snapshot?.orders || []).length === 0 ? (
              <div className="rounded-2xl border border-nerzo-stroke bg-white p-10 text-center text-sm text-nerzo-muted">
                No orders yet — head to Storefront to place your first order!
              </div>
            ) : (
              <div className="space-y-3">
                {snapshot?.orders.map((o) => (
                  <div
                    key={o.id}
                    className="rounded-2xl border border-nerzo-stroke bg-white p-5 shadow-card"
                  >
                    <div className="flex flex-wrap items-center justify-between gap-2">
                      <span className="font-extrabold text-nerzo-ink">
                        {o.orderNumber} • ₹{o.totalInr}
                      </span>
                      <span className="rounded-full bg-nerzo-soft px-3 py-0.5 text-xs font-extrabold text-nerzo-deep">
                        {o.status}
                      </span>
                    </div>
                    <p className="mt-1 text-sm text-nerzo-muted">
                      {o.items
                        .map((i) => `${i.quantity}× ${i.productName.en}`)
                        .join(", ")}
                    </p>
                    <p className="mt-1 text-xs text-nerzo-subtle">
                      {o.paymentMode} • {o.slotLabel.en} •{" "}
                      {o.address || "No address"}
                    </p>
                  </div>
                ))}
              </div>
            )}
          </div>
        )}

        {tab === "owner" && (
          <OwnerPortal
            snapshot={snapshot}
            session={session}
            shopCode={shopCode}
            onRequireOwnerAuth={() => {
              setAuthDefaultRole("OWNER");
              setAuthOpen(true);
            }}
            onRefresh={() => fetchShop(shopCode, session)}
            onToast={showToast}
          />
        )}
      </main>

      {/* Floating Cart Bar */}
      {tab === "shop" && cartCount > 0 && (
        <div className="fixed bottom-5 left-4 right-4 z-40 mx-auto flex max-w-2xl items-center justify-between rounded-2xl bg-nerzo-deep px-5 py-3.5 text-white shadow-float">
          <div>
            <div className="text-sm font-extrabold">
              {cartCount} item(s) • ₹{cartTotal}
            </div>
            <div className="text-[11px] text-blue-100">
              Free express doorstep delivery
            </div>
          </div>
          <button
            onClick={() => {
              if (!session) {
                setAuthDefaultRole("CUSTOMER");
                setAuthOpen(true);
                showToast("Please log in to complete checkout");
              } else {
                setCartOpen(true);
              }
            }}
            className="rounded-xl bg-nerzo-volt px-4 py-2 text-xs font-extrabold text-nerzo-deep hover:opacity-95"
          >
            Checkout →
          </button>
        </div>
      )}

      <AuthModal
        open={authOpen}
        defaultRole={authDefaultRole}
        currentShopCode={shopCode}
        onClose={() => setAuthOpen(false)}
        onSuccess={async (newSession) => {
          setSession(newSession);
          setAuthOpen(false);
          if (newSession.role === "OWNER") setTab("owner");
          showToast(`Welcome to Nerzo (${newSession.role})!`);
          await fetchShop(newSession.shopCode, newSession);
        }}
      />

      <CartDrawer
        open={cartOpen}
        products={snapshot?.products || []}
        cart={cart}
        defaultAddress={activeCustomer?.address || ""}
        onUpdateQty={updateQty}
        onClose={() => setCartOpen(false)}
        onSubmitOrder={handleCheckoutSubmit}
      />

      {toast && (
        <div className="fixed left-1/2 top-5 z-50 -translate-x-1/2 rounded-full bg-nerzo-ink px-5 py-2.5 text-xs font-extrabold text-white shadow-xl">
          {toast}
        </div>
      )}
    </div>
  );
}
