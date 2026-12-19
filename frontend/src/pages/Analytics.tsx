import { useEffect, useState } from "react";
import { api, type EndpointStats, type Overview, type TimeseriesPoint } from "../api";
import { useAuth } from "../auth";

export function AnalyticsPage() {
  const { accessToken } = useAuth();
  const [overview, setOverview] = useState<Overview | null>(null);
  const [points, setPoints] = useState<TimeseriesPoint[]>([]);
  const [endpoints, setEndpoints] = useState<EndpointStats[]>([]);

  useEffect(() => {
    Promise.all([
      api<Overview>("/api/v1/analytics/overview", { token: accessToken }),
      api<{ points: TimeseriesPoint[] }>("/api/v1/analytics/timeseries", { token: accessToken }),
      api<{ items: EndpointStats[] }>("/api/v1/analytics/endpoints", { token: accessToken }),
    ]).then(([nextOverview, series, list]) => {
      setOverview(nextOverview);
      setPoints(series.points);
      setEndpoints(list.items);
    });
  }, [accessToken]);

  const max = Math.max(1, ...points.map((p) => p.successCount + p.failedCount + p.exhaustedCount));

  return (
    <>
      <h2>Analytics</h2>
      <p className="muted">Redacted facts only: status, latency, HTTP status, error code. No payloads or secrets.</p>
      {overview && (
        <p>
          {overview.from} → {overview.to} · success rate {Math.round(overview.successRate * 100)}%
        </p>
      )}
      <div className="card">
        <div className="bars">
          {points.map((point) => (
            <div key={point.day} title={point.day} style={{ flex: 1, display: "flex", gap: 2, alignItems: "flex-end" }}>
              <div className="bar" style={{ height: `${(point.successCount / max) * 100}%` }} />
              <div className="bar failed" style={{ height: `${(point.failedCount / max) * 100}%` }} />
              <div className="bar exhausted" style={{ height: `${(point.exhaustedCount / max) * 100}%` }} />
            </div>
          ))}
        </div>
      </div>
      <table>
        <thead>
          <tr>
            <th>Endpoint</th>
            <th>Success</th>
            <th>Failed</th>
            <th>Exhausted</th>
            <th>Avg latency</th>
          </tr>
        </thead>
        <tbody>
          {endpoints.map((row) => (
            <tr key={row.endpointId}>
              <td>{row.endpointId}</td>
              <td>{row.successCount}</td>
              <td>{row.failedCount}</td>
              <td>{row.exhaustedCount}</td>
              <td>{row.averageLatencyMs == null ? "—" : Math.round(row.averageLatencyMs)}</td>
            </tr>
          ))}
        </tbody>
      </table>
    </>
  );
}
