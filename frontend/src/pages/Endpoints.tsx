import { FormEvent, useEffect, useState } from "react";
import { Link } from "react-router-dom";
import { api, type Endpoint } from "../api";
import { useAuth } from "../auth";

export function EndpointsPage() {
  const { accessToken } = useAuth();
  const [items, setItems] = useState<Endpoint[]>([]);
  const [url, setUrl] = useState("https://httpbin.org/post");
  const [description, setDescription] = useState("demo");
  const [eventTypes, setEventTypes] = useState("order.created");
  const [secret, setSecret] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

  async function load() {
    const page = await api<{ items: Endpoint[] }>("/api/v1/endpoints", { token: accessToken });
    setItems(page.items);
  }

  useEffect(() => {
    load().catch((err) => setError(err.message));
  }, [accessToken]);

  async function onCreate(event: FormEvent) {
    event.preventDefault();
    setError(null);
    try {
      const created = await api<Endpoint>("/api/v1/endpoints", {
        method: "POST",
        token: accessToken,
        body: JSON.stringify({
          url,
          description,
          timeoutMs: 5000,
          maxRetries: 3,
          eventTypes: eventTypes.split(",").map((value) => value.trim()).filter(Boolean),
        }),
      });
      setSecret(created.signingSecret || null);
      await load();
    } catch (err) {
      setError(err instanceof Error ? err.message : "Create failed");
    }
  }

  return (
    <>
      <h2>Endpoints</h2>
      <form className="card form-card form-stack" onSubmit={onCreate}>
        <div className="row">
          <label>
            HTTPS URL
            <input value={url} onChange={(e) => setUrl(e.target.value)} required />
          </label>
          <label>
            Description
            <input value={description} onChange={(e) => setDescription(e.target.value)} />
          </label>
          <label>
            Event types
            <input value={eventTypes} onChange={(e) => setEventTypes(e.target.value)} />
          </label>
        </div>
        <button type="submit">Create endpoint</button>
      </form>
      {secret && (
        <p className="secret">
          Signing secret (shown once): <code>{secret}</code>
        </p>
      )}
      {error && <p className="error">{error}</p>}
      <table>
        <thead>
          <tr>
            <th>URL</th>
            <th>Status</th>
            <th>Versions</th>
          </tr>
        </thead>
        <tbody>
          {items.map((item) => (
            <tr key={item.id}>
              <td>
                <Link to={`/endpoints/${item.id}`}>{item.url}</Link>
              </td>
              <td className="status">{item.status}</td>
              <td>
                cfg {item.configVersion} / secret {item.secretVersion} / sub {item.subscriptionVersion}
              </td>
            </tr>
          ))}
        </tbody>
      </table>
    </>
  );
}
