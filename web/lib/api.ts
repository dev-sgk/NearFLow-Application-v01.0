import {
  AppRole,
  OrderItemDto,
  SendOtpResponse,
  ShopSnapshotDto,
  TokenPairResponse,
} from "./types";

export const API_BASE_URL = (
  process.env.NEXT_PUBLIC_API_URL ||
  "https://nearflow-application-v01-0.onrender.com"
).replace(/\/$/, "");

export interface StoredSession {
  accessToken: string;
  refreshToken: string;
  userId: string;
  role: AppRole;
  phone: string;
  shopCode: string;
}

const SESSION_KEY = "nerzo_web_session_v1";

export function loadSession(): StoredSession | null {
  if (typeof window === "undefined") return null;
  try {
    const raw = window.localStorage.getItem(SESSION_KEY);
    if (!raw) return null;
    return JSON.parse(raw) as StoredSession;
  } catch {
    return null;
  }
}

export function saveSession(session: StoredSession): void {
  if (typeof window === "undefined") return;
  window.localStorage.setItem(SESSION_KEY, JSON.stringify(session));
}

export function clearSession(): void {
  if (typeof window === "undefined") return;
  window.localStorage.removeItem(SESSION_KEY);
}

async function request<T>(
  path: string,
  options: RequestInit = {},
  token?: string | null,
  retryRefresh = true
): Promise<T> {
  const headers: Record<string, string> = {
    "Content-Type": "application/json",
    ...(options.headers as Record<string, string> | undefined),
  };
  if (token) headers.Authorization = `Bearer ${token}`;

  const res = await fetch(`${API_BASE_URL}${path}`, {
    ...options,
    headers,
    cache: "no-store",
  });

  if (res.status === 401 && retryRefresh) {
    const existing = loadSession();
    if (existing?.refreshToken) {
      const refreshed = await tryRefreshToken(existing.refreshToken);
      if (refreshed) {
        return request<T>(path, options, refreshed.accessToken, false);
      }
    }
  }

  const text = await res.text();
  let json: Record<string, unknown> | null = null;
  try {
    json = text ? (JSON.parse(text) as Record<string, unknown>) : null;
  } catch {
    json = null;
  }

  if (!res.ok) {
    const errMsg =
      (typeof json?.error === "string" && json.error) ||
      (typeof json?.message === "string" && json.message) ||
      `Request failed (${res.status})`;
    throw new Error(errMsg);
  }
  return json as T;
}

async function tryRefreshToken(
  refreshToken: string
): Promise<StoredSession | null> {
  try {
    const res = await fetch(`${API_BASE_URL}/api/v1/auth/refresh`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ refreshToken }),
    });
    if (!res.ok) {
      clearSession();
      return null;
    }
    const pair = (await res.json()) as TokenPairResponse;
    const prev = loadSession();
    const next: StoredSession = {
      accessToken: pair.accessToken,
      refreshToken: pair.refreshToken,
      userId: pair.userId,
      role: pair.role,
      phone: prev?.phone || "",
      shopCode:
        pair.shopId.replace(/^shop_/, "").toUpperCase() ||
        prev?.shopCode ||
        "NERZO",
    };
    saveSession(next);
    return next;
  } catch {
    return null;
  }
}

export const nerzoApi = {
  health: () => request<{ status: string; database: string }>("/health"),

  getSnapshot: (shopCode: string, token?: string | null) =>
    request<ShopSnapshotDto>(
      `/api/v1/shops/${encodeURIComponent(shopCode.trim().toUpperCase() || "NERZO")}/snapshot`,
      {},
      token
    ),

  sendOtp: (phone: string, shopCode: string) =>
    request<SendOtpResponse>("/api/v1/auth/otp/send", {
      method: "POST",
      body: JSON.stringify({ phone, shopCode }),
    }),

  verifyOtp: (
    phone: string,
    otp: string,
    shopCode: string,
    role: AppRole
  ) =>
    request<TokenPairResponse>("/api/v1/auth/otp/verify", {
      method: "POST",
      body: JSON.stringify({
        phone,
        otp,
        shopCode,
        role,
        deviceId: "nerzo-web",
      }),
    }),

  logout: (token: string | null, refreshToken?: string | null) =>
    request<{ status: string }>(
      "/api/v1/auth/logout",
      {
        method: "POST",
        body: JSON.stringify({ refreshToken: refreshToken || null }),
      },
      token,
      false
    ),

  placeOrder: (
    shopCode: string,
    token: string,
    payload: {
      customerId: string;
      items: OrderItemDto[];
      paymentMode: string;
      slotEn: string;
      slotTa: string;
      deliveryAddress: string;
    }
  ) =>
    request<ShopSnapshotDto>(
      `/api/v1/shops/${encodeURIComponent(shopCode)}/orders`,
      { method: "POST", body: JSON.stringify(payload) },
      token
    ),

  updateOrderStatus: (
    orderId: string,
    token: string,
    status: string,
    assignedTo?: string
  ) =>
    request<ShopSnapshotDto>(
      `/api/v1/orders/${encodeURIComponent(orderId)}/status`,
      { method: "POST", body: JSON.stringify({ status, assignedTo }) },
      token
    ),

  deliverOrder: (
    orderId: string,
    token: string,
    emptyCansReturned: number,
    cashCollectedInr: number
  ) =>
    request<ShopSnapshotDto>(
      `/api/v1/orders/${encodeURIComponent(orderId)}/deliver`,
      {
        method: "POST",
        body: JSON.stringify({ emptyCansReturned, cashCollectedInr }),
      },
      token
    ),

  saveProduct: (
    shopCode: string,
    token: string,
    payload: {
      productId?: string | null;
      categoryId: string;
      nameEn: string;
      nameTa: string;
      unitEn: string;
      unitTa: string;
      priceInr: number;
      stockCount: number;
      reorderLevel: number;
      isAvailable: boolean;
    }
  ) =>
    request<ShopSnapshotDto>(
      `/api/v1/shops/${encodeURIComponent(shopCode)}/products`,
      { method: "POST", body: JSON.stringify(payload) },
      token
    ),

  addCustomer: (
    shopCode: string,
    token: string,
    payload: {
      name: string;
      phone: string;
      areaEn: string;
      address: string;
      initialEmptyCans?: number;
    }
  ) =>
    request<ShopSnapshotDto>(
      `/api/v1/shops/${encodeURIComponent(shopCode)}/customers`,
      { method: "POST", body: JSON.stringify(payload) },
      token
    ),

  addExpense: (
    shopCode: string,
    token: string,
    payload: {
      categoryEn: string;
      categoryTa: string;
      amountInr: number;
      note: string;
    }
  ) =>
    request<ShopSnapshotDto>(
      `/api/v1/shops/${encodeURIComponent(shopCode)}/expenses`,
      { method: "POST", body: JSON.stringify(payload) },
      token
    ),
};
