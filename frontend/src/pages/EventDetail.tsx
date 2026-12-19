import { useEffect, useState } from "react";
import { Link, useParams } from "react-router-dom";
import { api, type EventDetail } from "../api";
import { useAuth } from "../auth";

export function EventDetailPage() {
  const { id } = useParams();
  const { accessToken } = useAuth();
  const [event, setEvent] = useState<EventDetail | null>(null);
  const [error, setError] = useState<string | null>(null);

  async function load() {
    setEvent(await api<EventDetail>(`/api/v1/events/${id}`, { token: accessToken }));
  }

  useEffect(() => {
    load().catch((err) => setError(err.message));
  }, [id, accessToken]);

  async function replay() {
    await api(`/api/v1/events/${id}/replay`, {
      method: "POST",
      token: accessToken,
      idempotencyKey: crypto.randomUUID(),
      body: JSON.stringify({}),
    });
    await load();
  }

  if (!event) {
    return error ? <p className="error">{error}</p> : <p className="muted">Loading…</p>;
  }

  return (
    <>
      <p>
        <Link to="/events">← Events</Link>
      </p>
      <h2>{event.eventType}</h2>
      <p className="muted">{event.id}</p>
      <div className="card">
        <h3>Delivery history</h3>
        <table>
          <thead>
            <tr>
              <th>Endpoint</th>
              <th>Status</th>
              <th>Gen</th>
              <th>Attempts</th>
              <th>HTTP</th>
              <th>Error</th>
            </tr>
          </thead>
          <tbody>
            {event.deliveries.map((row) => (
              <tr key={`${row.endpointId}-${row.replayGeneration}`}>
                <td>{row.endpointId}</td>
                <td className="status">{row.status}</td>
                <td>{row.replayGeneration}</td>
                <td>{row.attemptCount}</td>
                <td>{row.lastHttpStatus ?? "—"}</td>
                <td>{row.lastErrorCode ?? "—"}</td>
              </tr>
            ))}
          </tbody>
        </table>
        <button type="button" className="secondary" onClick={replay}>
          Replay
        </button>
      </div>
    </>
  );
}
