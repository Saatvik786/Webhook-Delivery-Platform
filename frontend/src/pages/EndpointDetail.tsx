import { FormEvent, useEffect, useState } from "react";
import { Link, useParams } from "react-router-dom";
import { api, type Endpoint } from "../api";
import { useAuth } from "../auth";

export function EndpointDetailPage() {
  const { id } = useParams();
  const { accessToken } = useAuth();
  const [endpoint, setEndpoint] = useState<Endpoint | null>(null);
  const [eventTypes, setEventTypes] = useState("");
  const [secret, setSecret] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

  async function load() {
    const row = await api<Endpoint>(`/api/v1/endpoints/${id}`, { token: accessToken });
    setEndpoint(row);
    const subs = await api<{ eventTypes: string[] }>(`/api/v1/endpoints/${id}/subscriptions`, { token: accessToken });
    setEventTypes(subs.eventTypes.join(", "));
  }

  useEffect(() => {
    load().catch((err) => setError(err.message));
  }, [id, accessToken]);

  async function saveSubs(event: FormEvent) {
    event.preventDefault();
    await api(`/api/v1/endpoints/${id}/subscriptions`, {
      method: "PUT",
      token: accessToken,
      body: JSON.stringify({
        eventTypes: eventTypes.split(",").map((value) => value.trim()).filter(Boolean),
      }),
    });
    await load();
  }

  async function rotate() {
    const rotated = await api<{ signingSecret: string }>(`/api/v1/endpoints/${id}/rotate-secret`, {
      method: "POST",
      token: accessToken,
    });
    setSecret(rotated.signingSecret);
    await load();
  }

  if (!endpoint) {
    return error ? <p className="error">{error}</p> : <p className="muted">Loading…</p>;
  }

  return (
    <>
      <p>
        <Link to="/endpoints">← Endpoints</Link>
      </p>
      <h2>{endpoint.description || endpoint.url}</h2>
      <p className="muted">{endpoint.url}</p>
      <form className="card" onSubmit={saveSubs}>
        <label>
          Subscriptions
          <input value={eventTypes} onChange={(e) => setEventTypes(e.target.value)} />
        </label>
        <div className="row">
          <button type="submit">Save subscriptions</button>
          <button type="button" className="secondary" onClick={rotate}>
            Rotate secret
          </button>
        </div>
      </form>
      {secret && (
        <p className="secret">
          New signing secret (shown once): <code>{secret}</code>
        </p>
      )}
    </>
  );
}
