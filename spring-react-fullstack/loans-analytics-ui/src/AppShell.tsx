import React from 'react';
import { NavLink } from 'react-router-dom';
import { API_BASE_URL } from './lib/api';

const linkStyle = ({ isActive }: any) => ({
  display: 'block',
  padding: '10px 12px',
  borderRadius: 12,
  border: '1px solid var(--border)',
  background: isActive ? 'rgba(90,167,255,0.14)' : 'transparent',
});

export function AppShell({ children }: { children: React.ReactNode }) {
  return (
    <div className="container">
      <aside>
        <div style={{ fontWeight: 1000, fontSize: 16, margin: '8px 8px 12px' }}>Loans Analytics</div>
        <div className="vstack">
          <NavLink to="/" style={linkStyle} end>Dashboard</NavLink>
          <NavLink to="/ingest" style={linkStyle} data-testid="nav-ingest">Ingest</NavLink>
          <NavLink to="/runs" style={linkStyle} data-testid="nav-runs">Runs</NavLink>
          <NavLink to="/delta" style={linkStyle}>Delta export</NavLink>
          <NavLink to="/feeds" style={linkStyle}>Feeds</NavLink>
        </div>
        <div style={{ marginTop: 16 }} className="muted">
          API: <code>{API_BASE_URL}</code>
        </div>
      </aside>

      <header>
        <div className="hstack" style={{ gap: 12 }}>
          <div style={{ fontWeight: 1000 }}>Admin UI</div>
          <div className="muted">Ingest snapshots → generate deltas</div>
        </div>
        <div className="muted" style={{ fontSize: 12 }}>React 19 + TypeScript</div>
      </header>

      <main>{children}</main>

      <footer>
        <div>© {new Date().getFullYear()} Loans Analytics</div>
        <div className="muted">Built profound</div>
      </footer>
    </div>
  );
}
