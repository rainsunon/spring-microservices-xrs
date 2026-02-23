import React, { useEffect, useState } from 'react';
import { Card, Badge, Button } from '../components/ui';
import { listRuns, JobRunRow } from '../lib/api';
import { useToast } from '../lib/toast';
import { Link } from 'react-router-dom';

export function Dashboard() {
  const toast = useToast();
  const [runs, setRuns] = useState<JobRunRow[]>([]);
  const [loading, setLoading] = useState(false);

  async function refresh() {
    setLoading(true);
    try {
      const r = await listRuns(10);
      setRuns(r);
    } catch (e: any) {
      toast.push({ title: 'Failed to load runs', message: e?.message });
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => { refresh(); }, []);

  return (
    <div className="vstack">
      <Card title="Quick actions" actions={<Button onClick={refresh} disabled={loading}>{loading ? 'Refreshing…' : 'Refresh'}</Button>}>
        <div className="grid2">
          <div className="card" style={{ padding: 14, borderRadius: 14, border: '1px solid var(--border)', background: 'rgba(15,23,48,0.6)' }}>
            <div style={{ fontWeight: 900 }}>Run ingest</div>
            <div className="muted" style={{ marginTop: 6 }}>Load daily CSV files and generate delta events.</div>
            <div style={{ marginTop: 10 }}>
              <Link className="btn" to="/ingest">Open ingest form</Link>
            </div>
          </div>

          <div className="card" style={{ padding: 14, borderRadius: 14, border: '1px solid var(--border)', background: 'rgba(15,23,48,0.6)' }}>
            <div style={{ fontWeight: 900 }}>Export delta</div>
            <div className="muted" style={{ marginTop: 6 }}>Download CSV delta for a given asOf date + feed.</div>
            <div style={{ marginTop: 10 }}>
              <Link className="btn" to="/delta">Open export</Link>
            </div>
          </div>
        </div>
      </Card>

      <Card title="Recent runs">
        <table className="table" aria-label="recent runs">
          <thead>
            <tr>
              <th>As of</th>
              <th>Status</th>
              <th>Started</th>
              <th>Finished</th>
              <th></th>
            </tr>
          </thead>
          <tbody>
            {runs.map(r => (
              <tr key={r.id}>
                <td><code>{r.as_of_date}</code></td>
                <td><Badge status={r.status} /></td>
                <td className="muted">{r.started_at}</td>
                <td className="muted">{r.finished_at ?? '-'}</td>
                <td><Link className="btn btnGhost" to={`/runs/${r.id}`}>Details</Link></td>
              </tr>
            ))}
            {runs.length === 0 ? (
              <tr><td colSpan={5} className="muted">No runs yet.</td></tr>
            ) : null}
          </tbody>
        </table>
      </Card>
    </div>
  );
}
