import { NavLink, Navigate, Route, Routes } from "react-router-dom";
import { useAuth } from "./auth";
import { AnalyticsPage } from "./pages/Analytics";
import { ApiKeysPage } from "./pages/ApiKeys";
import { DashboardPage } from "./pages/Dashboard";
import { EndpointDetailPage } from "./pages/EndpointDetail";
import { EndpointsPage } from "./pages/Endpoints";
import { EventDetailPage } from "./pages/EventDetail";
import { EventsPage } from "./pages/Events";
import { LoginPage } from "./pages/Login";
import { RegisterPage } from "./pages/Register";

function Protected({ children }: { children: React.ReactNode }) {
  const { accessToken } = useAuth();
  if (!accessToken) {
    return <Navigate to="/login" replace />;
  }
  return <>{children}</>;
}

function Layout({ children }: { children: React.ReactNode }) {
  const { me, logout } = useAuth();
  return (
    <div className="shell">
      <aside className="nav">
        <h1>Webhook Platform</h1>
        <div className="nav-links">
          <NavLink to="/">Overview</NavLink>
          <NavLink to="/endpoints">Endpoints</NavLink>
          <NavLink to="/events">Events</NavLink>
          <NavLink to="/analytics">Analytics</NavLink>
          <NavLink to="/api-keys">API keys</NavLink>
        </div>
        <div className="nav-footer">
          <p className="muted">{me?.tenantSlug}</p>
          <button className="secondary" type="button" onClick={logout}>
            Sign out
          </button>
        </div>
      </aside>
      <main className="main">{children}</main>
    </div>
  );
}

export function App() {
  return (
    <Routes>
      <Route path="/login" element={<LoginPage />} />
      <Route path="/register" element={<RegisterPage />} />
      <Route
        path="/*"
        element={
          <Protected>
            <Layout>
              <Routes>
                <Route path="/" element={<DashboardPage />} />
                <Route path="/endpoints" element={<EndpointsPage />} />
                <Route path="/endpoints/:id" element={<EndpointDetailPage />} />
                <Route path="/events" element={<EventsPage />} />
                <Route path="/events/:id" element={<EventDetailPage />} />
                <Route path="/analytics" element={<AnalyticsPage />} />
                <Route path="/api-keys" element={<ApiKeysPage />} />
              </Routes>
            </Layout>
          </Protected>
        }
      />
    </Routes>
  );
}
