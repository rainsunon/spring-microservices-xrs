import React, { useEffect, useState } from 'react';
import { Card, Button } from '../components/ui';
import {FeedDto, listFeeds} from '../lib/api';
import { useToast } from '../lib/toast';

export function Feeds() {
  const toast = useToast();
  const [feeds, setFeeds] = useState<FeedDto[]>([]);
  const [loading, setLoading] = useState(false);

  async function refresh() {
    setLoading(true);
    try {
      setFeeds(await listFeeds());
    } catch (e: any) {
      toast.push({ title: 'Failed to load feeds', message: e?.message });
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => { refresh(); }, []);

  return (
    <div className="vstack">
      <Card title="Feeds" actions={<Button onClick={refresh} disabled={loading}>{loading ? 'Refreshing…' : 'Refresh'}</Button>}>
        <div className="muted">These are the feeds supported by the backend. Use them in the ingest and delta export forms.</div>
      </Card>

      <Card title="Feed list">
        <table className="table" aria-label="feeds list">
          <thead><tr><th>Feed</th></tr></thead>
          <tbody>
            {feeds.map((f, i) => <tr key={f.name}><td><code>{f.name}</code></td></tr>)}
            {feeds.length === 0 ? <tr><td className="muted">No feeds returned.</td></tr> : null}
          </tbody>
        </table>
      </Card>
    </div>
  );
}
