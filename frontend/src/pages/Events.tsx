import { FormEvent, useEffect, useState } from "react";
import { Link } from "react-router-dom";
import { api, type EventSummary } from "../api";
import { useAuth } from "../auth";

export function EventsPage() {
  const { accessToken } = useAuth();
  const [items, setItems] = useState<EventSummary[]>([]);
  const [eventType, setEventType] = useState("order.created");
  const [payload, setPayload] = useState('{"orderId":"demo-1"}');
  const [error, setError] = useState<string | null>(null);

  async function load() {
    const page = await api<{ items: EventSummary[] }>("/api/v1/events", { token: accessToken });
    setItems(page.items);
  }

  useEffect(() => {
    load().catch((err) => setError(err.message));
  }, [accessToken]);

  async function publish(event: FormEvent) {
    event.preventDefault();
    setError(null);
    try {
      await api("/api/v1/events", {
        method: "POST",
        token: accessToken,
        idempotencyKey: crypto.randomUUID(),
        body: JSON.stringify({ eventType, payload: JSON.parse(payload), source: "dashboard" }),
      });
      await load();
    } catch (err) {
      setError(err instanceof Error ? err.message : "Publish failed");
    }
  }

  return (
    <>
      <h2>Events</h2>
      <form className="card form-card form-stack" onSubmit={publish}>
        <div className="row">
          <label>
            Event type
            <input value={eventType} onChange={(e) => setEventType(e.target.value)} required />
          </label>
        </div>
        <label>
          Payload JSON
          <textarea rows={5} value={payload} onChange={(e) => setPayload(e.target.value)} />
        </label>
        <button type="submit">Publish</button>
      </form>
      {error && <p className="error">{error}</p>}
      <table>
        <thead>
          <tr>
            <th>Type</th>
            <th>Created</th>
            <th></th>
          </tr>
        </thead>
        <tbody>
          {items.map((item) => (
            <tr key={item.id}>
              <td>{item.eventType}</td>
              <td>{new Date(item.createdAt).toLocaleString()}</td>
              <td>
                <Link to={`/events/${item.id}`}>Open</Link>
              </td>
            </tr>
          ))}
        </tbody>
      </table>
    </>
  );
}
