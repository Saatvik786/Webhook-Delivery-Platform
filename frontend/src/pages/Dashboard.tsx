import { useEffect, useState } from "react";
import { api, type Overview } from "../api";
import { useAuth } from "../auth";

export function DashboardPage() {
  const { accessToken, me } = useAuth();
  const [overview, setOverview] = useState<Overview | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    api<Overview>("/api/v1/analytics/overview", { token: accessToken })
      .then(setOverview)
      .catch((err) => setError(err.message));
  }, [accessToken]);

  return (
    <>
      <h2>Overview</h2>
      <p className="muted">
        Signed in as <strong>{me?.email}</strong> · Tenant: <strong>{me?.tenantSlug}</strong>
      </p>
      <p className="muted">
        The dashboard communicates with Auth, Webhook Management, Event, and Analytics services through the API
        Gateway. Delivery and Notification workers remain internal services and are not exposed through the Gateway.
      </p>
      {error && <p className="error">{error}</p>}
      {overview && (
        <div className="row">
          <div className="card">
            <div className="muted">Success</div>
            <strong>{overview.successCount}</strong>
          </div>
          <div className="card">
            <div className="muted">Failed retries</div>
            <strong>{overview.failedCount}</strong>
          </div>
          <div className="card">
            <div className="muted">Exhausted</div>
            <strong>{overview.exhaustedCount}</strong>
          </div>
          <div className="card">
            <div className="muted">Success rate</div>
            <strong>{Math.round(overview.successRate * 100)}%</strong>
          </div>
          <div className="card">
            <div className="muted">Avg latency</div>
            <strong>{overview.averageLatencyMs == null ? "—" : `${Math.round(overview.averageLatencyMs)} ms`}</strong>
          </div>
        </div>
      )}
    </>
  );
}
