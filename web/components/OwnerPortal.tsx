"use client";

import React, { useState } from "react";
import {
  CheckCircle2,
  PackagePlus,
  RefreshCw,
  Store,
  Truck,
  Users,
  Wallet,
} from "lucide-react";
import { ShopSnapshotDto } from "@/lib/types";
import { nerzoApi, StoredSession } from "@/lib/api";

interface OwnerPortalProps {
  snapshot: ShopSnapshotDto | null;
  session: StoredSession | null;
  shopCode: string;
  onRequireOwnerAuth: () => void;
  onRefresh: () => Promise<void>;
  onToast: (msg: string) => void;
}

export function OwnerPortal({
  snapshot,
  session,
  shopCode,
  onRequireOwnerAuth,
  onRefresh,
  onToast,
}: OwnerPortalProps) {
  const [subTab, setSubTab] = useState<"orders" | "stock" | "customers" | "settings">("orders");
  const [busy, setBusy] = useState(false);

  // Add Product form
  const [npCat, setNpCat] = useState("cat_cans");
  const [npName, setNpName] = useState("");
  const [npUnit, setNpUnit] = useState("20L Can");
  const [npPrice, setNpPrice] = useState("40");
  const [npStock, setNpStock] = useState("50");

  // Add Customer form
  const [ncName, setNcName] = useState("");
  const [ncPhone, setNcPhone] = useState("");
  const [ncArea, setNcArea] = useState("");
  const [ncAddress, setNcAddress] = useState("");

  // Add Expense form
  const [exCat, setExCat] = useState("Fuel & Delivery");
  const [exAmt, setExAmt] = useState("");
  const [exNote, setExNote] = useState("");

  const isOwner = Boolean(session && session.role === "OWNER");

  if (!isOwner || !session) {
    return (
      <div className="mx-auto max-w-xl rounded-3xl border border-nerzo-stroke bg-white p-10 text-center shadow-card">
        <div className="mx-auto mb-4 flex h-14 w-14 items-center justify-center rounded-2xl bg-nerzo-soft text-nerzo-deep">
          <Store className="h-7 w-7" />
        </div>
        <h2 className="text-2xl font-extrabold text-nerzo-ink">
          Shop Owner Workspace
        </h2>
        <p className="mt-2 text-sm text-nerzo-muted">
          Sign in as an Owner — or launch a brand-new shop code — to manage
          products, inventory, orders, deliveries, and customers live.
        </p>
        <button
          onClick={onRequireOwnerAuth}
          className="mt-6 rounded-xl bg-gradient-to-r from-nerzo-deep to-nerzo-royal px-6 py-3 text-sm font-extrabold text-white shadow-md hover:opacity-95"
        >
          Owner Login / Sign Up
        </button>
      </div>
    );
  }

  const orders = snapshot?.orders || [];
  const products = snapshot?.products || [];
  const customers = snapshot?.customers || [];
  const expenses = snapshot?.expenses || [];
  const categories =
    snapshot?.categories && snapshot.categories.length > 0
      ? snapshot.categories
      : [
          { id: "cat_cans", name: { en: "Water Cans", ta: "தண்ணீர் கேன்" }, artType: "WATER_CANS" },
          { id: "cat_rice", name: { en: "Rice", ta: "அரிசி" }, artType: "RICE" },
          { id: "cat_dal", name: { en: "Dal & Pulses", ta: "பருப்பு" }, artType: "DAL" },
          { id: "cat_others", name: { en: "Essentials", ta: "அத்தியாவசியம்" }, artType: "OTHERS" },
        ];

  const revenue = orders
    .filter((o) => o.status !== "CANCELLED")
    .reduce((s, o) => s + o.totalInr, 0);
  const lowStockCount = products.filter((p) => p.stockCount <= p.reorderLevel).length;
  const pendingDues = customers.reduce((s, c) => s + c.outstandingBalanceInr, 0);
  const totalExpenses = expenses.reduce((s, e) => s + e.amountInr, 0);

  async function runAction(fn: () => Promise<void>, successMsg: string) {
    setBusy(true);
    try {
      await fn();
      onToast(successMsg);
      await onRefresh();
    } catch (e) {
      onToast(e instanceof Error ? e.message : "Action failed");
    } finally {
      setBusy(false);
    }
  }

  async function handleAddProduct(e: React.FormEvent) {
    e.preventDefault();
    if (!npName.trim()) return;
    const price = Number.parseInt(npPrice, 10);
    const stock = Number.parseInt(npStock, 10);
    if (!Number.isFinite(price) || price <= 0) {
      onToast("Enter a valid positive price in ₹.");
      return;
    }
    if (!Number.isFinite(stock) || stock < 0) {
      onToast("Stock quantity cannot be negative.");
      return;
    }
    await runAction(
      async () => {
        await nerzoApi.saveProduct(shopCode, session!.accessToken, {
          categoryId: npCat || categories[0].id,
          nameEn: npName.trim(),
          nameTa: npName.trim(),
          unitEn: npUnit.trim() || "1 unit",
          unitTa: npUnit.trim() || "1 unit",
          priceInr: price,
          stockCount: stock,
          reorderLevel: 10,
          isAvailable: true,
        });
        setNpName("");
      },
      "Product saved!"
    );
  }

  async function handleAddCustomer(e: React.FormEvent) {
    e.preventDefault();
    if (!ncName.trim() || !ncPhone.trim()) return;
    await runAction(
      async () => {
        await nerzoApi.addCustomer(shopCode, session!.accessToken, {
          name: ncName.trim(),
          phone: ncPhone.trim(),
          areaEn: ncArea.trim() || "Chennai",
          address: ncAddress.trim(),
        });
        setNcName("");
        setNcPhone("");
        setNcArea("");
        setNcAddress("");
      },
      "Customer added!"
    );
  }

  async function handleAddExpense(e: React.FormEvent) {
    e.preventDefault();
    const amt = Number(exAmt);
    if (!amt || amt <= 0) return;
    await runAction(
      async () => {
        await nerzoApi.addExpense(shopCode, session!.accessToken, {
          categoryEn: exCat.trim() || "General",
          categoryTa: exCat.trim() || "General",
          amountInr: amt,
          note: exNote.trim(),
        });
        setExAmt("");
        setExNote("");
      },
      "Expense recorded!"
    );
  }

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h2 className="text-2xl font-extrabold text-nerzo-ink">
            {snapshot?.shop.name.en || shopCode}{" "}
            <span className="rounded-full bg-nerzo-volt px-2.5 py-0.5 text-xs font-extrabold text-nerzo-deep">
              {snapshot?.shop.code || shopCode}
            </span>
          </h2>
          <p className="text-sm text-nerzo-muted">
            {snapshot?.shop.subscriptionPlanName} •{" "}
            {snapshot?.shop.trialDaysRemaining ?? 14} days remaining
          </p>
        </div>
        <button
          onClick={onRefresh}
          disabled={busy}
          className="inline-flex items-center gap-2 rounded-xl border border-nerzo-stroke bg-white px-4 py-2 text-sm font-bold text-nerzo-deep hover:bg-nerzo-soft"
        >
          <RefreshCw className={`h-4 w-4 ${busy ? "animate-spin" : ""}`} />
          Refresh
        </button>
      </div>

      {/* KPIs */}
      <div className="grid grid-cols-2 gap-3 md:grid-cols-5">
        {[
          { label: "Orders", value: String(orders.length) },
          { label: "Revenue", value: `₹${revenue}` },
          { label: "Products", value: String(products.length) },
          { label: "Low Stock", value: String(lowStockCount) },
          { label: "Pending Dues", value: `₹${pendingDues}` },
        ].map((kpi) => (
          <div
            key={kpi.label}
            className="rounded-2xl border border-nerzo-stroke bg-white p-4 shadow-card"
          >
            <div className="text-2xl font-extrabold text-nerzo-deep">
              {kpi.value}
            </div>
            <div className="text-xs font-bold text-nerzo-muted">{kpi.label}</div>
          </div>
        ))}
      </div>

      {/* Sub-navigation */}
      <div className="flex flex-wrap gap-2">
        {[
          { id: "orders", label: "Orders Board", icon: Truck },
          { id: "stock", label: "Products & Stock", icon: PackagePlus },
          { id: "customers", label: "Customers", icon: Users },
          { id: "settings", label: "Expenses & Shop", icon: Wallet },
        ].map(({ id, label, icon: Icon }) => (
          <button
            key={id}
            onClick={() => setSubTab(id as typeof subTab)}
            className={`inline-flex items-center gap-2 rounded-xl px-4 py-2.5 text-sm font-bold transition ${
              subTab === id
                ? "bg-nerzo-deep text-white shadow-sm"
                : "border border-nerzo-stroke bg-white text-nerzo-muted hover:text-nerzo-ink"
            }`}
          >
            <Icon className="h-4 w-4" />
            {label}
          </button>
        ))}
      </div>

      {subTab === "orders" && (
        <div className="space-y-3">
          {orders.length === 0 ? (
            <div className="rounded-2xl border border-nerzo-stroke bg-white p-10 text-center text-sm text-nerzo-muted">
              No orders in this shop yet. Share your shop code{" "}
              <strong className="text-nerzo-deep">{shopCode}</strong> with
              customers to receive orders.
            </div>
          ) : (
            orders.map((o) => (
              <div
                key={o.id}
                className="flex flex-wrap items-center justify-between gap-4 rounded-2xl border border-nerzo-stroke bg-white p-5 shadow-card"
              >
                <div>
                  <div className="flex items-center gap-2">
                    <span className="font-extrabold text-nerzo-ink">
                      {o.orderNumber}
                    </span>
                    <span className="rounded-full bg-nerzo-soft px-2.5 py-0.5 text-xs font-extrabold text-nerzo-deep">
                      {o.status}
                    </span>
                    <span className="font-extrabold text-nerzo-royal">
                      ₹{o.totalInr}
                    </span>
                  </div>
                  <div className="mt-1 text-sm text-nerzo-muted">
                    {o.items.map((i) => `${i.quantity}× ${i.productName.en}`).join(", ")}
                  </div>
                  <div className="mt-0.5 text-xs text-nerzo-subtle">
                    {o.customerName} • {o.paymentMode} • {o.slotLabel.en} •{" "}
                    {o.address || "No address"}
                  </div>
                </div>
                {o.status !== "DELIVERED" && o.status !== "CANCELLED" && (
                  <div className="flex flex-wrap gap-2">
                    {o.status === "PLACED" && (
                      <button
                        disabled={busy}
                        onClick={() =>
                          runAction(
                            async () => {
                              await nerzoApi.updateOrderStatus(
                                o.id,
                                session.accessToken,
                                "CONFIRMED"
                              );
                            },
                            "Order confirmed"
                          )
                        }
                        className="rounded-xl bg-nerzo-soft px-3.5 py-2 text-xs font-extrabold text-nerzo-deep hover:bg-blue-100"
                      >
                        Confirm
                      </button>
                    )}
                    <button
                      disabled={busy}
                      onClick={() =>
                        runAction(
                          async () => {
                            await nerzoApi.deliverOrder(
                              o.id,
                              session.accessToken,
                              0,
                              o.paymentMode === "CASH_ON_DELIVERY" ? o.totalInr : 0
                            );
                          },
                          "Marked delivered"
                        )
                      }
                      className="inline-flex items-center gap-1.5 rounded-xl bg-nerzo-deep px-3.5 py-2 text-xs font-extrabold text-white hover:opacity-95"
                    >
                      <CheckCircle2 className="h-3.5 w-3.5 text-nerzo-volt" />
                      Mark Delivered
                    </button>
                  </div>
                )}
              </div>
            ))
          )}
        </div>
      )}

      {subTab === "stock" && (
        <div className="space-y-5">
          <form
            onSubmit={handleAddProduct}
            className="rounded-2xl border border-nerzo-stroke bg-white p-5 shadow-card"
          >
            <h3 className="mb-3 text-base font-extrabold text-nerzo-ink">
              + Add Product
            </h3>
            <div className="grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-6">
              <select
                value={npCat}
                onChange={(e) => setNpCat(e.target.value)}
                className="rounded-xl border border-nerzo-stroke bg-white px-3 py-2.5 text-sm font-medium outline-none focus:border-nerzo-royal"
              >
                {categories.map((c) => (
                  <option key={c.id} value={c.id}>
                    {c.name.en}
                  </option>
                ))}
              </select>
              <input
                value={npName}
                onChange={(e) => setNpName(e.target.value)}
                placeholder="Product name"
                className="rounded-xl border border-nerzo-stroke px-3 py-2.5 text-sm outline-none focus:border-nerzo-royal lg:col-span-2"
              />
              <input
                value={npUnit}
                onChange={(e) => setNpUnit(e.target.value)}
                placeholder="Unit (20L Can)"
                className="rounded-xl border border-nerzo-stroke px-3 py-2.5 text-sm outline-none focus:border-nerzo-royal"
              />
              <input
                type="number"
                value={npPrice}
                onChange={(e) => setNpPrice(e.target.value)}
                placeholder="Price ₹"
                className="rounded-xl border border-nerzo-stroke px-3 py-2.5 text-sm outline-none focus:border-nerzo-royal"
              />
              <input
                type="number"
                value={npStock}
                onChange={(e) => setNpStock(e.target.value)}
                placeholder="Stock qty"
                className="rounded-xl border border-nerzo-stroke px-3 py-2.5 text-sm outline-none focus:border-nerzo-royal"
              />
            </div>
            <button
              type="submit"
              disabled={busy || !npName.trim()}
              className="mt-3 rounded-xl bg-gradient-to-r from-nerzo-deep to-nerzo-royal px-5 py-2.5 text-sm font-extrabold text-white disabled:opacity-50"
            >
              Save Product
            </button>
          </form>

          <div className="grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-3">
            {products.map((p) => (
              <div
                key={p.id}
                className="rounded-2xl border border-nerzo-stroke bg-white p-4 shadow-card"
              >
                <div className="flex items-start justify-between gap-2">
                  <div>
                    <div className="font-extrabold text-nerzo-ink">
                      {p.name.en}
                    </div>
                    <div className="text-xs text-nerzo-muted">
                      {p.unit.en} • Stock: {p.stockCount}
                    </div>
                  </div>
                  <div className="text-lg font-extrabold text-nerzo-deep">
                    ₹{p.priceInr}
                  </div>
                </div>
                {p.stockCount <= p.reorderLevel && (
                  <span className="mt-2 inline-block rounded-full bg-amber-100 px-2.5 py-0.5 text-[11px] font-bold text-amber-800">
                    Low Stock
                  </span>
                )}
              </div>
            ))}
          </div>
        </div>
      )}

      {subTab === "customers" && (
        <div className="space-y-5">
          <form
            onSubmit={handleAddCustomer}
            className="rounded-2xl border border-nerzo-stroke bg-white p-5 shadow-card"
          >
            <h3 className="mb-3 text-base font-extrabold">+ Add Customer</h3>
            <div className="grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-4">
              <input
                value={ncName}
                onChange={(e) => setNcName(e.target.value)}
                placeholder="Customer name"
                className="rounded-xl border border-nerzo-stroke px-3 py-2.5 text-sm outline-none focus:border-nerzo-royal"
              />
              <input
                value={ncPhone}
                onChange={(e) => setNcPhone(e.target.value)}
                placeholder="Phone (+91...)"
                className="rounded-xl border border-nerzo-stroke px-3 py-2.5 text-sm outline-none focus:border-nerzo-royal"
              />
              <input
                value={ncArea}
                onChange={(e) => setNcArea(e.target.value)}
                placeholder="Area"
                className="rounded-xl border border-nerzo-stroke px-3 py-2.5 text-sm outline-none focus:border-nerzo-royal"
              />
              <input
                value={ncAddress}
                onChange={(e) => setNcAddress(e.target.value)}
                placeholder="Address"
                className="rounded-xl border border-nerzo-stroke px-3 py-2.5 text-sm outline-none focus:border-nerzo-royal"
              />
            </div>
            <button
              type="submit"
              disabled={busy || !ncName.trim() || !ncPhone.trim()}
              className="mt-3 rounded-xl bg-nerzo-deep px-5 py-2.5 text-sm font-extrabold text-white disabled:opacity-50"
            >
              Add Customer
            </button>
          </form>

          <div className="grid grid-cols-1 gap-3 md:grid-cols-2">
            {customers.map((c) => (
              <div
                key={c.id}
                className="rounded-2xl border border-nerzo-stroke bg-white p-4 shadow-card"
              >
                <div className="flex items-center justify-between">
                  <div className="font-extrabold text-nerzo-ink">
                    {c.name || "Unnamed Customer"}
                  </div>
                  <div className="text-sm font-extrabold text-nerzo-royal">
                    Due: ₹{c.outstandingBalanceInr}
                  </div>
                </div>
                <div className="mt-1 text-xs text-nerzo-muted">
                  {c.phone || "No phone"} • Empty cans: {c.emptyCansHeld}
                </div>
              </div>
            ))}
          </div>
        </div>
      )}

      {subTab === "settings" && (
        <div className="grid grid-cols-1 gap-5 lg:grid-cols-2">
          <form
            onSubmit={handleAddExpense}
            className="rounded-2xl border border-nerzo-stroke bg-white p-5 shadow-card"
          >
            <h3 className="mb-1 text-base font-extrabold">Add Expense</h3>
            <p className="mb-3 text-xs text-nerzo-muted">
              Total expenses: ₹{totalExpenses} • Net estimate: ₹
              {revenue - totalExpenses}
            </p>
            <div className="space-y-3">
              <input
                value={exCat}
                onChange={(e) => setExCat(e.target.value)}
                placeholder="Category"
                className="w-full rounded-xl border border-nerzo-stroke px-3 py-2.5 text-sm outline-none focus:border-nerzo-royal"
              />
              <input
                type="number"
                value={exAmt}
                onChange={(e) => setExAmt(e.target.value)}
                placeholder="Amount (₹)"
                className="w-full rounded-xl border border-nerzo-stroke px-3 py-2.5 text-sm outline-none focus:border-nerzo-royal"
              />
              <input
                value={exNote}
                onChange={(e) => setExNote(e.target.value)}
                placeholder="Note"
                className="w-full rounded-xl border border-nerzo-stroke px-3 py-2.5 text-sm outline-none focus:border-nerzo-royal"
              />
              <button
                type="submit"
                disabled={busy || !exAmt}
                className="rounded-xl bg-nerzo-deep px-5 py-2.5 text-sm font-extrabold text-white disabled:opacity-50"
              >
                Record Expense
              </button>
            </div>
          </form>

          <div className="rounded-2xl border border-nerzo-stroke bg-white p-5 shadow-card">
            <h3 className="mb-2 text-base font-extrabold">
              Shop Details &amp; Invite Code
            </h3>
            <div className="space-y-2 text-sm text-nerzo-muted">
              <div>
                <strong className="text-nerzo-ink">Shop Code:</strong>{" "}
                {snapshot?.shop.code}
              </div>
              <div>
                <strong className="text-nerzo-ink">Invite Link:</strong>{" "}
                {snapshot?.shop.inviteLink}
              </div>
              <div>
                <strong className="text-nerzo-ink">Area:</strong>{" "}
                {snapshot?.shop.area.en || "Chennai"}
              </div>
              <div>
                <strong className="text-nerzo-ink">Delivery Staff:</strong>{" "}
                {(snapshot?.staffMembers || []).join(", ") || "None yet"}
              </div>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
