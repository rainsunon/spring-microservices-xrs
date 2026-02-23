import React, { useEffect, useState } from 'react';
import { Card, Badge, Button, Input } from '../components/ui';
import { listRuns, JobRunRow } from '../lib/api';
import { useToast } from '../lib/toast';
import { Link } from 'react-router-dom';

export function Runs() {
  const toast = useToast();
  const [limit, setLimit] = useState(50);
  const [from, setFrom] = useState('');
  const [to, setTo] = useState('');
  const [runs, setRuns] = useState<JobRunRow[]>([]);
  const [loading, setLoading] = useState(false);

  async function refresh() {
    setLoading(true);
    try {
      setRuns(await listRuns(limit, from || undefined, to || undefined));
    } catch (e: any) {
      toast.push({ title: 'Failed to load runs', message: e?.response?.data?.message || e?.message });
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => { refresh(); }, []);

  return (
    <div className="vstack">
      <Card title="Runs" actions={<Button onClick={refresh} disabled={loading}>{loading ? 'Refreshing…' : 'Refresh'}</Button>}>
        <div className="grid3">
          <div className="vstack">
            <label>Limit</label>
            <Input type="number" value={limit} onChange={e => setLimit(Number(e.target.value || 50))} />
          </div>
          <div className="vstack">
            <label>From (optional)</label>
            <Input value={from} onChange={e => setFrom(e.target.value)} placeholder="YYYY-MM-DD" />
          </div>
          <div className="vstack">
            <label>To (optional)</label>
            <Input value={to} onChange={e => setTo(e.target.value)} placeholder="YYYY-MM-DD" />
          </div>
        </div>
      </Card>

      <Card title="Results">
        <table className="table" aria-label="runs table">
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
                <td><Link className="btn btnGhost" to={`/runs/${r.id}`}>Open</Link></td>
              </tr>
            ))}
            {runs.length === 0 ? <tr><td colSpan={5} className="muted">No results.</td></tr> : null}
          </tbody>
        </table>
      </Card>
    </div>
  );
}
