import React, { useEffect, useState } from 'react';
import { useParams } from 'react-router-dom';
import { Card, Badge, Button } from '../components/ui';
import { getRun, listRunFeeds, JobRunFeedRow, JobRunRow } from '../lib/api';
import { useToast } from '../lib/toast';

export function RunDetails() {
  const { runId } = useParams();
  const toast = useToast();
  const [run, setRun] = useState<JobRunRow | null>(null);
  const [feeds, setFeeds] = useState<JobRunFeedRow[]>([]);
  const [loading, setLoading] = useState(false);

  async function refresh() {
    if (!runId) return;
    setLoading(true);
    try {
      setRun(await getRun(runId));
      setFeeds(await listRunFeeds(runId));
    } catch (e: any) {
      toast.push({ title: 'Failed to load run details', message: e?.response?.data?.message || e?.message });
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => { refresh(); }, [runId]);

  return (
    <div className="vstack">
      <Card title="Run details" actions={<Button onClick={refresh} disabled={loading}>{loading ? 'Refreshing…' : 'Refresh'}</Button>}>
        {!run ? <div className="muted">Loading…</div> : (
          <div className="grid2">
            <div className="vstack"><div className="muted">Run ID</div><code>{run.id}</code></div>
            <div className="vstack"><div className="muted">Status</div><div><Badge status={run.status} /></div></div>
            <div className="vstack"><div className="muted">As-of</div><code>{run.as_of_date}</code></div>
            <div className="vstack"><div className="muted">Started / Finished</div><div className="muted">{run.started_at} → {run.finished_at ?? '-'}</div></div>
            {run.error_message ? (
              <div className="vstack" style={{ gridColumn: '1 / -1' }}>
                <div className="muted">Error</div>
                <code style={{ whiteSpace: 'pre-wrap' }}>{run.error_message}</code>
              </div>
            ) : null}
          </div>
        )}
      </Card>

      <Card title="Per-feed status">
        <table className="table" aria-label="run feeds">
          <thead>
            <tr>
              <th>Feed</th>
              <th>Status</th>
              <th>File</th>
              <th>Staged</th>
              <th>Snapshot</th>
              <th>Delta</th>
              <th>Error</th>
            </tr>
          </thead>
          <tbody>
            {feeds.map(f => (
              <tr key={f.feed_name}>
                <td><code>{f.feed_name}</code></td>
                <td><Badge status={f.status} /></td>
                <td className="muted">{f.source_file ?? '-'}</td>
                <td className="muted">{f.staged_rows ?? 0}</td>
                <td className="muted">{f.snapshot_rows ?? 0}</td>
                <td className="muted">{f.delta_rows ?? 0}</td>
                <td className="muted" style={{ maxWidth: 360, whiteSpace: 'pre-wrap' }}>{f.error_message ?? ''}</td>
              </tr>
            ))}
            {feeds.length === 0 ? <tr><td colSpan={7} className="muted">No feed rows.</td></tr> : null}
          </tbody>
        </table>
      </Card>
    </div>
  );
}
