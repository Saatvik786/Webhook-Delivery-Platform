import { FormEvent, useState } from "react";
import { Link, useNavigate } from "react-router-dom";
import { ApiError } from "../api";
import { useAuth } from "../auth";

export function RegisterPage() {
  const { register } = useAuth();
  const navigate = useNavigate();
  const [tenantName, setTenantName] = useState("");
  const [tenantSlug, setTenantSlug] = useState("");
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [error, setError] = useState<string | null>(null);

  async function onSubmit(event: FormEvent) {
    event.preventDefault();
    setError(null);
    try {
      await register(tenantName, tenantSlug, email, password);
      navigate("/");
    } catch (err) {
      setError(err instanceof ApiError ? err.message : "Registration failed");
    }
  }

  return (
    <div className="auth card">
      <h2>Create tenant</h2>
      <p className="muted">Registration publishes tenant.created so Notification can email this contact.</p>
      <form onSubmit={onSubmit}>
        <label>
          Tenant name
          <input value={tenantName} onChange={(e) => setTenantName(e.target.value)} required />
        </label>
        <label>
          Tenant slug
          <input value={tenantSlug} onChange={(e) => setTenantSlug(e.target.value)} required />
        </label>
        <label>
          Admin email
          <input type="email" value={email} onChange={(e) => setEmail(e.target.value)} required />
        </label>
        <label>
          Password
          <input type="password" minLength={8} value={password} onChange={(e) => setPassword(e.target.value)} required />
        </label>
        {error && <p className="error">{error}</p>}
        <div className="row" style={{ marginTop: "1rem" }}>
          <button type="submit">Register</button>
          <Link to="/login">Back to login</Link>
        </div>
      </form>
    </div>
  );
}
