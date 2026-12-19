export const API_BASE = import.meta.env.VITE_API_BASE || "http://localhost:8080";

export class ApiError extends Error {
  status: number;
  constructor(status: number, message: string) {
    super(message);
    this.status = status;
  }
}

function correlationId(): string {
  return crypto.randomUUID();
}

export async function api<T>(
  path: string,
  options: RequestInit & { token?: string | null; idempotencyKey?: string } = {},
): Promise<T> {
  const headers = new Headers(options.headers);
  headers.set("Accept", "application/json");
  headers.set("X-Correlation-Id", correlationId());
  if (options.body && !(options.body instanceof FormData)) {
    headers.set("Content-Type", "application/json");
  }
  if (options.token) {
    headers.set("Authorization", `Bearer ${options.token}`);
  }
  if (options.idempotencyKey) {
    headers.set("Idempotency-Key", options.idempotencyKey);
  }
  const response = await fetch(`${API_BASE}${path}`, { ...options, headers });
  if (response.status === 204) {
    return undefined as T;
  }
  const text = await response.text();
  const data = text ? JSON.parse(text) : null;
  if (!response.ok) {
    throw new ApiError(response.status, data?.detail || data?.title || response.statusText);
  }
  return data as T;
}

export type TokenResponse = {
  accessToken: string;
  refreshToken: string;
  tokenType: string;
  expiresIn: number;
};

export type MeResponse = {
  userId: string;
  tenantId: string;
  tenantSlug: string;
  email: string;
  role: string;
};

export type Endpoint = {
  id: string;
  url: string;
  description: string | null;
  status: string;
  timeoutMs: number;
  maxRetries: number;
  configVersion: number;
  secretVersion: number;
  subscriptionVersion: number;
  signingSecret?: string;
};

export type EventSummary = {
  id: string;
  eventType: string;
  source: string | null;
  createdAt: string;
};

export type DeliveryStatus = {
  endpointId: string;
  replayGeneration: number;
  status: string;
  attemptCount: number;
  lastHttpStatus: number | null;
  lastErrorCode: string | null;
};

export type EventDetail = EventSummary & {
  payload: Record<string, unknown>;
  deliveries: DeliveryStatus[];
};

export type Overview = {
  from: string;
  to: string;
  successCount: number;
  failedCount: number;
  exhaustedCount: number;
  successRate: number;
  averageLatencyMs: number | null;
};

export type TimeseriesPoint = {
  day: string;
  successCount: number;
  failedCount: number;
  exhaustedCount: number;
  averageLatencyMs: number | null;
};

export type EndpointStats = {
  endpointId: string;
  successCount: number;
  failedCount: number;
  exhaustedCount: number;
  successRate: number;
  averageLatencyMs: number | null;
};
