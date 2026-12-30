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
const REQUEST_TIMEOUT_MS = 35_000;

let refreshInFlight: Promise<StoredSession | null> | null = null;
let sessionListener: ((session: StoredSession | null) => void) | null = null;

export function setSessionChangeListener(
  fn: ((session: StoredSession | null) => void) | null
): void {
  sessionListener = fn;
}

export function loadSession(): StoredSession | null {
  if (typeof window === "undefined") return null;
  try {
    const raw = window.localStorage.getItem(SESSION_KEY);
    if (!raw) return null;
    const parsed = JSON.parse(raw) as Partial<StoredSession>;
    if (
      typeof parsed?.accessToken !== "string" ||
      typeof parsed?.refreshToken !== "string" ||
      typeof parsed?.userId !== "string" ||
      typeof parsed?.role !== "string" ||
      typeof parsed?.shopCode !== "string"
    ) {
      return null;
    }
    return {
      accessToken: parsed.accessToken,
      refreshToken: parsed.refreshToken,
      userId: parsed.userId,
      role: parsed.role as AppRole,
      phone: typeof parsed.phone === "string" ? parsed.phone : "",
      shopCode: parsed.shopCode,
    };
  } catch {
    return null;
  }
}

export function saveSession(session: StoredSession): void {
  if (typeof window === "undefined") return;
  window.localStorage.setItem(SESSION_KEY, JSON.stringify(session));
  sessionListener?.(session);
}

export function clearSession(): void {
  if (typeof window === "undefined") return;
  window.localStorage.removeItem(SESSION_KEY);
  sessionListener?.(null);
}

async function request<T>(
  path: string,
  options: RequestInit = {},
  token?: string | null,
  retryRefresh = Boolean(token)
): Promise<T> {
  const method = (options.method || "GET").toUpperCase();
  const headers: Record<string, string> = {
    ...(options.body ? { "Content-Type": "application/json" } : {}),
    ...(options.headers as Record<string, string> | undefined),
  };
  if (token) headers.Authorization = `Bearer ${token}`;

  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), REQUEST_TIMEOUT_MS);
  let res: Response;
  try {
    res = await fetch(`${API_BASE_URL}${path}`, {
      ...options,
      method,
      headers,
      cache: "no-store",
      signal: controller.signal,
    });
  } finally {
    clearTimeout(timer);
  }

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
  if (refreshInFlight) return refreshInFlight;
  refreshInFlight = (async () => {
    try {
      const res = await fetch(`${API_BASE_URL}/api/v1/auth/refresh`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ refreshToken }),
      });
      if (!res.ok) {
        if (res.status === 401 || res.status === 403) {
          clearSession();
        }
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
    } finally {
      refreshInFlight = null;
    }
  })();
  return refreshInFlight;
}

export const nerzoApi = {
  health: () => request<{ status: string; database: string }>("/health"),

  getSnapshot: (shopCode: string, token?: string | null) =>
    request<ShopSnapshotDto>(
      `/api/v1/shops/${encodeURIComponent(shopCode.trim().toUpperCase() || "NERZO")}/snapshot`,
      {},
      token,
      false
    ),

  sendOtp: (phone: string, shopCode: string) =>
    request<SendOtpResponse>(
      "/api/v1/auth/otp/send",
      {
        method: "POST",
        body: JSON.stringify({ phone, shopCode }),
      },
      null,
      false
    ),

  verifyOtp: (
    phone: string,
    otp: string,
    shopCode: string,
    role: AppRole
  ) =>
    request<TokenPairResponse>(
      "/api/v1/auth/otp/verify",
      {
        method: "POST",
        body: JSON.stringify({
          phone,
          otp,
          shopCode,
          role,
          deviceId: "nerzo-web",
        }),
      },
      null,
      false
    ),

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
      { method: "PATCH", body: JSON.stringify({ status, assignedTo }) },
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
