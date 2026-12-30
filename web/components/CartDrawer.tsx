"use client";

import React, { useState } from "react";
import { Clock, MapPin, Minus, Plus, ShoppingBag, Wallet, X } from "lucide-react";
import { ProductDto } from "@/lib/types";

interface CartDrawerProps {
  open: boolean;
  products: ProductDto[];
  cart: Record<string, number>;
  defaultAddress: string;
  onUpdateQty: (productId: string, delta: number) => void;
  onClose: () => void;
  onSubmitOrder: (payload: {
    address: string;
    slot: string;
    paymentMode: string;
  }) => Promise<void>;
}

export function CartDrawer({
  open,
  products,
  cart,
  defaultAddress,
  onUpdateQty,
  onClose,
  onSubmitOrder,
}: CartDrawerProps) {
  const [address, setAddress] = useState(defaultAddress);
  const [slot, setSlot] = useState("Morning 7–9 AM");
  const [paymentMode, setPaymentMode] = useState("CASH_ON_DELIVERY");
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);

  React.useEffect(() => {
    if (open) {
      setAddress(defaultAddress || "");
      setError(null);
    }
  }, [open, defaultAddress]);

  if (!open) return null;

  const items = Object.entries(cart)
    .map(([pid, qty]) => {
      const p = products.find((x) => x.id === pid);
      return p ? { product: p, qty } : null;
    })
    .filter((x): x is { product: ProductDto; qty: number } => x !== null);

  const subtotal = items.reduce((s, i) => s + i.product.priceInr * i.qty, 0);

  async function handlePlace() {
    setError(null);
    if (!address.trim()) {
      setError("Please enter your delivery address.");
      return;
    }
    setSubmitting(true);
    try {
      await onSubmitOrder({
        address: address.trim(),
        slot,
        paymentMode,
      });
    } catch (e) {
      setError(e instanceof Error ? e.message : "Could not place order");
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <div className="fixed inset-0 z-50 flex justify-end bg-nerzo-ink/55 backdrop-blur-sm">
      <div className="flex h-full w-full max-w-md flex-col bg-nerzo-canvas shadow-2xl">
        <div className="flex items-center justify-between border-b border-nerzo-stroke bg-white px-5 py-4">
          <div className="flex items-center gap-2">
            <ShoppingBag className="h-5 w-5 text-nerzo-deep" />
            <h2 className="text-lg font-extrabold">Confirm Order</h2>
          </div>
          <button
            onClick={onClose}
            className="rounded-full bg-nerzo-soft p-1.5 text-nerzo-deep hover:bg-blue-100"
          >
            <X className="h-5 w-5" />
          </button>
        </div>

        <div className="flex-1 space-y-4 overflow-y-auto p-5">
          <div className="rounded-2xl bg-gradient-to-r from-nerzo-deep to-nerzo-royal px-4 py-3 text-white">
            <div className="text-xs font-extrabold tracking-wide text-nerzo-volt">
              FREE EXPRESS DELIVERY
            </div>
            <div className="text-sm font-semibold">Arriving in 15–30 mins</div>
          </div>

          <div className="rounded-2xl border border-nerzo-stroke bg-white p-4">
            <h3 className="mb-3 text-xs font-extrabold uppercase tracking-wider text-nerzo-muted">
              Items ({items.reduce((s, i) => s + i.qty, 0)})
            </h3>
            <div className="space-y-3">
              {items.map(({ product, qty }) => (
                <div key={product.id} className="flex items-center justify-between gap-2">
                  <div>
                    <div className="text-sm font-bold">{product.name.en}</div>
                    <div className="text-xs text-nerzo-muted">
                      {product.unit.en} • ₹{product.priceInr}
                    </div>
                  </div>
                  <div className="flex items-center gap-2 rounded-lg bg-nerzo-deep px-2 py-1 text-white">
                    <button
                      disabled={submitting}
                      onClick={() => onUpdateQty(product.id, -1)}
                      aria-label={`Decrease ${product.name.en}`}
                      className="text-nerzo-volt disabled:opacity-40"
                    >
                      <Minus className="h-3.5 w-3.5" />
                    </button>
                    <span className="min-w-[16px] text-center text-xs font-extrabold">
                      {qty}
                    </span>
                    <button
                      disabled={submitting}
                      onClick={() => onUpdateQty(product.id, 1)}
                      aria-label={`Increase ${product.name.en}`}
                      className="text-nerzo-volt disabled:opacity-40"
                    >
                      <Plus className="h-3.5 w-3.5" />
                    </button>
                  </div>
                </div>
              ))}
            </div>
          </div>

          <div className="space-y-3 rounded-2xl border border-nerzo-stroke bg-white p-4">
            <label className="flex items-center gap-1.5 text-xs font-extrabold text-nerzo-muted">
              <MapPin className="h-3.5 w-3.5 text-nerzo-royal" /> Delivery Address
            </label>
            <textarea
              value={address}
              onChange={(e) => setAddress(e.target.value)}
              rows={2}
              placeholder="Flat / House no, Street, Area"
              className="w-full rounded-xl border border-nerzo-stroke px-3 py-2 text-sm outline-none focus:border-nerzo-royal"
            />

            <label className="flex items-center gap-1.5 text-xs font-extrabold text-nerzo-muted">
              <Clock className="h-3.5 w-3.5 text-nerzo-royal" /> Delivery Slot
            </label>
            <select
              value={slot}
              onChange={(e) => setSlot(e.target.value)}
              className="w-full rounded-xl border border-nerzo-stroke bg-white px-3 py-2 text-sm font-medium outline-none focus:border-nerzo-royal"
            >
              <option>Morning 7–9 AM</option>
              <option>Morning 9–11 AM</option>
              <option>Evening 5–7 PM</option>
            </select>

            <label className="flex items-center gap-1.5 text-xs font-extrabold text-nerzo-muted">
              <Wallet className="h-3.5 w-3.5 text-nerzo-royal" /> Payment Method
            </label>
            <select
              value={paymentMode}
              onChange={(e) => setPaymentMode(e.target.value)}
              className="w-full rounded-xl border border-nerzo-stroke bg-white px-3 py-2 text-sm font-medium outline-none focus:border-nerzo-royal"
            >
              <option value="CASH_ON_DELIVERY">Cash / UPI on Delivery</option>
              <option value="MONTH_END_CREDIT">Month-End Credit Ledger</option>
            </select>
          </div>

          <div className="space-y-2 rounded-2xl border border-nerzo-stroke bg-white p-4 text-sm">
            <div className="flex justify-between text-nerzo-muted">
              <span>Item Total</span>
              <span className="font-semibold text-nerzo-ink">₹{subtotal}</span>
            </div>
            <div className="flex justify-between text-nerzo-muted">
              <span>Delivery Fee</span>
              <span className="font-extrabold text-emerald-600">FREE</span>
            </div>
            <div className="flex justify-between border-t border-nerzo-stroke pt-2 text-base font-extrabold text-nerzo-deep">
              <span>To Pay</span>
              <span>₹{subtotal}</span>
            </div>
          </div>

          {error && (
            <p className="rounded-xl bg-red-50 px-3 py-2 text-xs font-semibold text-red-700">
              {error}
            </p>
          )}
        </div>

        <div className="border-t border-nerzo-stroke bg-white p-4">
          <button
            onClick={handlePlace}
            disabled={submitting || items.length === 0}
            className="w-full rounded-xl bg-gradient-to-r from-nerzo-deep to-nerzo-royal py-3.5 text-sm font-extrabold text-white shadow-lg transition hover:opacity-95 disabled:opacity-60"
          >
            {submitting ? "Placing Order…" : `Place Order • ₹${subtotal}`}
          </button>
        </div>
      </div>
    </div>
  );
}
