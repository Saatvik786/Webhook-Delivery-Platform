import { useCallback, useEffect, useRef, useState } from "react";
import { API_BASE } from "./api";

/**
 * "Start demo" screen for the free cloud demo (enabled with VITE_DEMO_WAKE=true).
 *
 * The backend runs on free instances that sleep after 15 minutes without traffic and take a few
 * minutes to start. Nothing is woken until the visitor clicks the button, so crawlers and link
 * previews do not use up the free hours. Every check goes through the API Gateway: its six
 * /health/* routes (status only).
 */
export const WAKE_ENABLED = import.meta.env.VITE_DEMO_WAKE === "true";

type Check = { key: string; label: string; path: string };

/**
 * Every check is a Gateway route, so any answer also proves the Gateway itself is up (the
 * Gateway's own actuator endpoints are not covered by its CORS rules).
 */
const CHECKS: Check[] = [
  { key: "auth", label: "Auth service", path: "/health/auth" },
  { key: "webhook", label: "Webhook service", path: "/health/webhook" },
  { key: "event", label: "Event service", path: "/health/event" },
  { key: "analytics", label: "Analytics service", path: "/health/analytics" },
  { key: "delivery", label: "Delivery worker", path: "/health/delivery" },
  { key: "notification", label: "Notification worker", path: "/health/notification" },
];

const LAST_SEEN_KEY = "demoBackendLastSeen";
/** Services sleep after 15 idle minutes; treat the backend as awake for 12. */
const AWAKE_FOR_MS = 12 * 60 * 1000;
const ROUND_INTERVAL_MS = 5000;
const PROBE_TIMEOUT_MS = 15000;
const GIVE_UP_AFTER_MS = 8 * 60 * 1000;
/** While the visitor is active, keep all services awake. */
const HEARTBEAT_MS = 5 * 60 * 1000;
/** Stop keeping services awake after this long without any interaction. */
const IDLE_STOP_MS = 30 * 60 * 1000;

async function probe(path: string, timeoutMs: number): Promise<boolean> {
  const controller = new AbortController();
  const timer = window.setTimeout(() => controller.abort(), timeoutMs);
  try {
    const response = await fetch(`${API_BASE}${path}`, {
      headers: { Accept: "application/json" },
      cache: "no-store",
      signal: controller.signal,
    });
    // A platform "waking up" page is HTML, not JSON: not ready yet.
    const json = (response.headers.get("Content-Type") || "").includes("json");
    return response.ok && json;
  } catch {
    return false;
  } finally {
    window.clearTimeout(timer);
  }
}

function recentlyAwake(): boolean {
  const lastSeen = Number(sessionStorage.getItem(LAST_SEEN_KEY) || 0);
  return Date.now() - lastSeen < AWAKE_FOR_MS;
}

function markAwake() {
  sessionStorage.setItem(LAST_SEEN_KEY, String(Date.now()));
}

type Phase = "idle" | "waking" | "ready" | "failed";

export function WakeGate({ children }: { children: React.ReactNode }) {
  const [phase, setPhase] = useState<Phase>(() => (!WAKE_ENABLED || recentlyAwake() ? "ready" : "idle"));
  const [ready, setReady] = useState<Record<string, boolean>>({});
  const [elapsed, setElapsed] = useState(0);
  const cancelled = useRef(false);

  const start = useCallback(async () => {
    cancelled.current = false;
    setPhase("waking");
    setReady({});
    const startedAt = Date.now();
    const done: Record<string, boolean> = {};
    while (!cancelled.current) {
      const pending = CHECKS.filter((c) => !done[c.key]);
      // All pending services are called together so they start in parallel; each row updates as
      // soon as its own service answers.
      await Promise.all(
        pending.map(async (c) => {
          if (await probe(c.path, PROBE_TIMEOUT_MS)) {
            done[c.key] = true;
            setReady({ ...done });
          }
        }),
      );
      setElapsed(Math.round((Date.now() - startedAt) / 1000));
      if (CHECKS.every((c) => done[c.key])) {
        markAwake();
        setPhase("ready");
        return;
      }
      if (Date.now() - startedAt > GIVE_UP_AFTER_MS) {
        setPhase("failed");
        return;
      }
      await new Promise((resolve) => window.setTimeout(resolve, ROUND_INTERVAL_MS));
    }
  }, []);

  useEffect(() => () => {
    cancelled.current = true;
  }, []);

  useEffect(() => {
    if (phase !== "waking") return;
    const startedAt = Date.now() - elapsed * 1000;
    const timer = window.setInterval(() => setElapsed(Math.round((Date.now() - startedAt) / 1000)), 1000);
    return () => window.clearInterval(timer);
  }, [phase]);

  useHeartbeat(WAKE_ENABLED && phase === "ready");

  if (phase === "ready") {
    return <>{children}</>;
  }

  const gatewayUp = CHECKS.some((c) => ready[c.key]);
  const rows = [{ key: "gateway", label: "API gateway" }, ...CHECKS];
  const isReady = (key: string) => (key === "gateway" ? gatewayUp : Boolean(ready[key]));
  const readyCount = rows.filter((r) => isReady(r.key)).length;
  return (
    <div className="auth card wake">
      <h2>Webhook Delivery Platform: live demo</h2>
      <p className="muted">
        This demo runs on free cloud hosting. Its seven backend services sleep when nobody is using
        them, and starting them takes about <strong>3–4 minutes</strong>.
      </p>
      {phase === "idle" && (
        <button type="button" onClick={start}>
          Start demo backend
        </button>
      )}
      {phase !== "idle" && (
        <>
          <p>
            {phase === "waking" ? "Starting services" : "Some services did not start"}: {readyCount}/
            {rows.length} ready
            {phase === "waking" && <span className="muted"> ({elapsed}s)</span>}
          </p>
          <ul className="wake-list">
            {rows.map((r) => (
              <li key={r.key} className={isReady(r.key) ? "ok" : "muted"}>
                {isReady(r.key) ? "✓" : "…"} {r.label}
              </li>
            ))}
          </ul>
          {phase === "failed" && (
            <>
              <p className="error">The free hosting may be over its monthly allowance, or still starting.</p>
              <button type="button" onClick={start}>
                Try again
              </button>
            </>
          )}
        </>
      )}
    </div>
  );
}

/**
 * While the visitor interacts with the dashboard, call every service through the Gateway every
 * 5 minutes so none of them (in particular the RabbitMQ workers) falls asleep mid-demo. Stops after
 * 30 minutes without interaction, so an abandoned tab does not keep the backend running.
 */
function useHeartbeat(enabled: boolean) {
  useEffect(() => {
    if (!enabled) return;
    let lastActivity = Date.now();
    const onActivity = () => {
      lastActivity = Date.now();
    };
    const events = ["pointerdown", "keydown", "scroll"] as const;
    events.forEach((e) => window.addEventListener(e, onActivity, { passive: true }));
    const timer = window.setInterval(async () => {
      if (document.visibilityState !== "visible" || Date.now() - lastActivity > IDLE_STOP_MS) {
        return;
      }
      const results = await Promise.all(CHECKS.map((c) => probe(c.path, PROBE_TIMEOUT_MS)));
      if (results.every(Boolean)) markAwake();
    }, HEARTBEAT_MS);
    return () => {
      window.clearInterval(timer);
      events.forEach((e) => window.removeEventListener(e, onActivity));
    };
  }, [enabled]);
}
