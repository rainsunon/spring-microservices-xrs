import React, { useEffect, useMemo, useState } from 'react';
import { Card, Button, Input } from '../components/ui';
import { ingest, listFeeds } from '../lib/api';
import { useToast } from '../lib/toast';
import { useNavigate } from 'react-router-dom';

function todayIso() {
  const d = new Date();
  const yyyy = d.getFullYear();
  const mm = String(d.getMonth()+1).padStart(2,'0');
  const dd = String(d.getDate()).padStart(2,'0');
  return `${yyyy}-${mm}-${dd}`;
}

export function Ingest() {
  const toast = useToast();
  const nav = useNavigate();
  const [asOf, setAsOf] = useState(todayIso());
  const [feeds, setFeeds] = useState<string[]>([]);
  const [feedsCsv, setFeedsCsv] = useState('LOAN_MASTER,PAYMENT_TRANSACTION');
  const [loading, setLoading] = useState(false);

  useEffect(() => { listFeeds().then(setFeeds).catch(() => {}); }, []);

  const hint = useMemo(() => feeds.length ? `Examples: ${feeds.slice(0,4).join(', ')}…` : 'Leave empty to ingest all feeds', [feeds]);

  async function runIngest() {
    setLoading(true);
    try {
      const res = await ingest(asOf, feedsCsv);
      toast.push({ title: 'Ingest started', message: `Run ID: ${res.runId}` });
      nav(`/runs/${res.runId}`);
    } catch (e: any) {
      toast.push({ title: 'Ingest failed', message: e?.response?.data?.message || e?.message });
    } finally {
      setLoading(false);
    }
  }

  return (
    <div className="vstack">
      <Card title="Ingest snapshots + generate delta">
        <div className="grid2">
          <div className="vstack">
            <label>As-of date</label>
            <Input value={asOf} onChange={e => setAsOf(e.target.value)} placeholder="YYYY-MM-DD" />
          </div>
          <div className="vstack">
            <label>Feeds (CSV)</label>
            <Input value={feedsCsv} onChange={e => setFeedsCsv(e.target.value)} placeholder="LOAN_MASTER,PAYMENT_TRANSACTION" />
            <div className="muted" style={{ fontSize: 12 }}>{hint}</div>
          </div>
        </div>
        <div style={{ marginTop: 12 }} className="hstack">
          <Button onClick={runIngest} disabled={loading}>{loading ? 'Running…' : 'Run ingest'}</Button>
          <a className="btn btnGhost" href="/runs">View runs</a>
        </div>
      </Card>

      <Card title="Data files expectation">
        <div className="muted">
          Backend expects CSV files under <code>./data</code> with a naming pattern like:
          <div style={{ marginTop: 8 }}>
            <code>loan_master_YYYYMMDD.csv</code><br/>
            <code>payment_transaction_YYYYMMDD.csv</code>
          </div>
        </div>
      </Card>
    </div>
  );
}
