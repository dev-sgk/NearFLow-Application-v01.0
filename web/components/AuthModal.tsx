"use client";

import React, { useState } from "react";
import { ArrowRight, CheckCircle2, Store, User, X } from "lucide-react";
import { AppRole } from "@/lib/types";
import { nerzoApi, saveSession, StoredSession } from "@/lib/api";
import { NerzoLogo } from "./NerzoLogo";

interface AuthModalProps {
  open: boolean;
  defaultRole?: AppRole;
  currentShopCode: string;
  onClose: () => void;
  onSuccess: (session: StoredSession) => void;
}

export function AuthModal({
  open,
  defaultRole = "CUSTOMER",
  currentShopCode,
  onClose,
  onSuccess,
}: AuthModalProps) {
  const [role, setRole] = useState<AppRole>(
    defaultRole === "OWNER" ? "OWNER" : "CUSTOMER"
  );
  const [phone, setPhone] = useState("");
  const [shopCode, setShopCode] = useState(
    defaultRole === "CUSTOMER" ? currentShopCode : ""
  );
  const [otp, setOtp] = useState("");
  const [devOtp, setDevOtp] = useState<string | null>(null);
  const [activeShopCode, setActiveShopCode] = useState("");
  const [otpSent, setOtpSent] = useState(false);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  React.useEffect(() => {
    if (open) {
      const nextRole = defaultRole === "OWNER" ? "OWNER" : "CUSTOMER";
      setRole(nextRole);
      setPhone("");
      setShopCode(nextRole === "CUSTOMER" ? currentShopCode : "");
      setOtp("");
      setDevOtp(null);
      setActiveShopCode("");
      setOtpSent(false);
      setError(null);
    }
  }, [open, defaultRole, currentShopCode]);

  React.useEffect(() => {
    if (!open) return;
    const onKey = (e: KeyboardEvent) => {
      if (e.key === "Escape") onClose();
    };
    window.addEventListener("keydown", onKey);
    return () => window.removeEventListener("keydown", onKey);
  }, [open, onClose]);

  if (!open) return null;

  const digits = phone.replace(/\D/g, "").slice(-10);

  async function handleSubmit(e: React.FormEvent) {
    e.preventDefault();
    setError(null);
    if (!/^[6-9]\d{9}$/.test(digits)) {
      setError("Enter a valid 10-digit Indian mobile number.");
      return;
    }

    const cleanTyped = shopCode
      .trim()
      .toUpperCase()
      .replace(/[^A-Z0-9_-]/g, "");
    const targetShop =
      otpSent && activeShopCode
        ? activeShopCode
        : cleanTyped || (role === "OWNER" ? `NERZO${digits.slice(-4)}` : currentShopCode);

    setLoading(true);
    try {
      if (!otpSent) {
        const res = await nerzoApi.sendOtp(digits, targetShop);
        setActiveShopCode(targetShop);
        setDevOtp(res.devOtpPreview || null);
        setOtpSent(true);
      } else {
        if (otp.trim().length !== 6) {
          setError("Please enter the 6-digit OTP.");
          setLoading(false);
          return;
        }
        const pair = await nerzoApi.verifyOtp(digits, otp.trim(), targetShop, role);
        const session: StoredSession = {
          accessToken: pair.accessToken,
          refreshToken: pair.refreshToken,
          userId: pair.userId,
          role: pair.role,
          phone: `+91${digits}`,
          shopCode:
            pair.shopId.replace(/^shop_/, "").toUpperCase() || targetShop,
        };
        saveSession(session);
        onSuccess(session);
      }
    } catch (err) {
      setError(err instanceof Error ? err.message : "Authentication failed");
    } finally {
      setLoading(false);
    }
  }

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center bg-nerzo-ink/60 p-4 backdrop-blur-sm"
      role="dialog"
      aria-modal="true"
      aria-label="Login or Sign Up"
    >
      <div className="w-full max-w-md overflow-hidden rounded-3xl bg-white shadow-2xl">
        <div className="nerzo-hero-gradient p-6 text-white">
          <div className="flex items-start justify-between">
            <div className="flex items-center gap-3">
              <NerzoLogo size={42} />
              <div>
                <h2 className="text-xl font-extrabold tracking-tight">
                  {role === "OWNER" ? "Shop Owner Portal" : "Welcome to Nerzo"}
                </h2>
                <p className="text-xs text-blue-100">
                  {role === "OWNER"
                    ? "Sign in or launch a brand-new shop in seconds"
                    : "Fast local water cans & daily essentials"}
                </p>
              </div>
            </div>
            <button
              onClick={onClose}
              className="rounded-full bg-white/15 p-1.5 text-white hover:bg-white/25"
              aria-label="Close"
            >
              <X className="h-5 w-5" />
            </button>
          </div>
        </div>

        <form onSubmit={handleSubmit} className="space-y-4 p-6">
          <div className="grid grid-cols-2 gap-2 rounded-2xl bg-nerzo-canvas p-1">
            {(["CUSTOMER", "OWNER"] as AppRole[]).map((r) => (
              <button
                key={r}
                type="button"
                disabled={loading}
                onClick={() => {
                  setRole(r);
                  setOtpSent(false);
                  setDevOtp(null);
                  setOtp("");
                  setError(null);
                  setShopCode(r === "CUSTOMER" ? currentShopCode : "");
                }}
                className={`flex items-center justify-center gap-2 rounded-xl py-2.5 text-sm font-bold transition ${
                  role === r
                    ? "bg-nerzo-deep text-white shadow-sm"
                    : "text-nerzo-muted hover:text-nerzo-ink"
                }`}
              >
                {r === "CUSTOMER" ? (
                  <User className="h-4 w-4" />
                ) : (
                  <Store className="h-4 w-4" />
                )}
                {r === "CUSTOMER" ? "Customer" : "Owner"}
              </button>
            ))}
          </div>

          <div className="space-y-3">
            <div>
              <label className="mb-1 block text-xs font-bold text-nerzo-muted">
                Mobile Number
              </label>
              <div className="flex items-center rounded-xl border border-nerzo-stroke bg-white px-3 focus-within:border-nerzo-royal">
                <span className="pr-2 text-sm font-bold text-nerzo-deep">
                  +91
                </span>
                <input
                  value={phone}
                  onChange={(e) => setPhone(e.target.value)}
                  placeholder="9876543210"
                  maxLength={13}
                  disabled={otpSent}
                  className="w-full py-2.5 text-sm font-medium outline-none disabled:opacity-60"
                />
              </div>
            </div>

            <div>
              <label className="mb-1 block text-xs font-bold text-nerzo-muted">
                {role === "OWNER"
                  ? "Shop Code (optional for new shop)"
                  : "Shop Code"}
              </label>
              <input
                value={shopCode}
                onChange={(e) => setShopCode(e.target.value.toUpperCase())}
                placeholder={role === "OWNER" ? "e.g. RAVI20" : currentShopCode}
                disabled={otpSent}
                className="w-full rounded-xl border border-nerzo-stroke px-3 py-2.5 text-sm font-medium uppercase outline-none focus:border-nerzo-royal disabled:opacity-60"
              />
            </div>

            {otpSent && devOtp && (
              <button
                type="button"
                onClick={() => setOtp(devOtp)}
                className="flex w-full items-center justify-between rounded-xl border border-nerzo-royal/30 bg-nerzo-volt/30 px-3.5 py-2.5 text-left text-xs font-bold text-nerzo-deep"
              >
                <span>Dev OTP: {devOtp} (tap to fill)</span>
                <span className="text-nerzo-muted">Shop: {activeShopCode}</span>
              </button>
            )}

            {otpSent && (
              <div>
                <div className="mb-1 flex items-center justify-between">
                  <label className="text-xs font-bold text-nerzo-muted">
                    6-Digit OTP
                  </label>
                  <button
                    type="button"
                    onClick={() => {
                      setOtpSent(false);
                      setOtp("");
                      setDevOtp(null);
                    }}
                    className="text-xs font-bold text-nerzo-royal hover:underline"
                  >
                    Change number
                  </button>
                </div>
                <input
                  value={otp}
                  onChange={(e) =>
                    setOtp(e.target.value.replace(/\D/g, "").slice(0, 6))
                  }
                  placeholder="Enter 6-digit OTP"
                  className="w-full rounded-xl border border-nerzo-stroke px-3 py-2.5 text-center text-lg font-extrabold tracking-[0.4em] outline-none focus:border-nerzo-royal"
                />
              </div>
            )}
          </div>

          {error && (
            <p className="rounded-xl bg-red-50 px-3 py-2 text-xs font-semibold text-red-700">
              {error}
            </p>
          )}

          <button
            type="submit"
            disabled={loading}
            className="flex w-full items-center justify-center gap-2 rounded-xl bg-gradient-to-r from-nerzo-deep to-nerzo-royal py-3 text-sm font-extrabold text-white shadow-md transition hover:opacity-95 disabled:opacity-60"
          >
            {otpSent && <CheckCircle2 className="h-4 w-4 text-nerzo-volt" />}
            {loading
              ? "Please wait…"
              : otpSent
              ? "Verify OTP & Continue"
              : "Send OTP"}
            <ArrowRight className="h-4 w-4 text-nerzo-volt" />
          </button>
        </form>
      </div>
    </div>
  );
}
