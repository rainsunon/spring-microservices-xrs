import React, { useEffect, useState } from 'react';
import { Card, Button, Input, Select } from '../components/ui';
import {downloadDelta, FeedDto, listFeeds} from '../lib/api';
import { useToast } from '../lib/toast';

function yyyymmdd(iso: string) {
  return iso.replaceAll('-', '');
}

export function DeltaExport() {
  const toast = useToast();
  const [asOf, setAsOf] = useState('2026-01-22');
  const [feed, setFeed] = useState('LOAN_MASTER');
  const [feeds, setFeeds] = useState<FeedDto[]>([]);
  const [loading, setLoading] = useState(false);

  useEffect(() => {
    listFeeds().then(fds => {
      const names = fds.map(x => x.name);
      setFeeds(fds);
      if (names.length && !names.includes(feed)) {
        setFeed(names[0]);
      }
    }).catch(() => {});
  }, []);

  async function onDownload() {
    setLoading(true);
    try {
      const blob = await downloadDelta(asOf, feed);
      const url = window.URL.createObjectURL(blob);
      const a = document.createElement('a');
      a.href = url;
      a.download = `delta_${feed}_${yyyymmdd(asOf)}.csv`;
      a.click();
      window.URL.revokeObjectURL(url);
      toast.push({ title: 'Delta downloaded', message: `${feed} / ${asOf}` });
    } catch (e: any) {
      toast.push({ title: 'Delta download failed', message: e?.response?.data?.message || e?.message });
    } finally {
      setLoading(false);
    }
  }

  return (
    <div className="vstack">
      <Card title="Delta export">
        <div className="grid2">
          <div className="vstack">
            <label>As-of date</label>
            <Input value={asOf} onChange={e => setAsOf(e.target.value)} placeholder="YYYY-MM-DD" />
          </div>
          <div className="vstack">
            <label>Feed</label>
            {feeds.length ? (
              <Select value={feed} onChange={e => setFeed(e.target.value)}>
                {feeds.map((f) => (
                    <option key={f.name} value={f.name}>
                      {f.name}
                    </option>
                ))}
              </Select>
            ) : (
              <Input value={feed} onChange={e => setFeed(e.target.value)} />
            )}
          </div>
        </div>
        <div style={{ marginTop: 12 }} className="hstack">
          <Button onClick={onDownload} disabled={loading}>{loading ? 'Downloading…' : 'Download CSV'}</Button>
        </div>
      </Card>

      <Card title="Notes">
        <div className="muted">
          This calls <code>GET /api/delta?asOf=YYYY-MM-DD&amp;feed=FEED</code> and saves the returned CSV.
        </div>
      </Card>
    </div>
  );
}
