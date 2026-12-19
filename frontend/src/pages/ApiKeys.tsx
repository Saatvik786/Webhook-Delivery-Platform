import { FormEvent, useEffect, useState } from "react";
import { api } from "../api";
import { useAuth } from "../auth";

type ApiKey = { id: string; name: string; prefix: string; createdAt: string };

export function ApiKeysPage() {
  const { accessToken } = useAuth();
  const [items, setItems] = useState<ApiKey[]>([]);
  const [name, setName] = useState("dashboard");
  const [rawKey, setRawKey] = useState<string | null>(null);

  async function load() {
    const page = await api<{ items?: ApiKey[] } | ApiKey[]>("/api/v1/api-keys", { token: accessToken });
    setItems(Array.isArray(page) ? page : page.items || []);
  }

  useEffect(() => {
    load().catch(() => undefined);
  }, [accessToken]);

  async function create(event: FormEvent) {
    event.preventDefault();
    const created = await api<{ key: string }>("/api/v1/api-keys", {
      method: "POST",
      token: accessToken,
      body: JSON.stringify({ name, scopes: "events:write" }),
    });
    setRawKey(created.key);
    await load();
  }

  return (
    <>
      <h2>API keys</h2>
      <p className="muted">Raw keys are shown once. The Gateway hashes them and Auth issues the JWT.</p>
      <form className="card form-card row align-end" onSubmit={create}>
        <label>
          Name
          <input value={name} onChange={(e) => setName(e.target.value)} />
        </label>
        <button type="submit">Create</button>
      </form>
      {rawKey && (
        <p className="secret">
          Raw key (once): <code>{rawKey}</code>
        </p>
      )}
      <table>
        <thead>
          <tr>
            <th>Name</th>
            <th>Prefix</th>
          </tr>
        </thead>
        <tbody>
          {items.map((item) => (
            <tr key={item.id}>
              <td>{item.name}</td>
              <td>{item.prefix}</td>
            </tr>
          ))}
        </tbody>
      </table>
    </>
  );
}
