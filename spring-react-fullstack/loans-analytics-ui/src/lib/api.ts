import axios from 'axios';

export const API_BASE_URL = import.meta.env.VITE_API_BASE_URL || 'http://localhost:8080';
console.log('API URL :: ', import.meta.env.VITE_API_BASE_URL);
export const http = axios.create({
  baseURL: API_BASE_URL,
  timeout: 30_000,
});

export type FeedName = string;
export type FeedDto = { name: string };

export type JobRunRow = {
  id: string;
  as_of_date: string;
  status: string;
  started_at: string;
  finished_at?: string | null;
  error_message?: string | null;
};

export type JobRunFeedRow = {
  feed_name: string;
  status: string;
  source_file?: string | null;
  staged_rows?: number | null;
  snapshot_rows?: number | null;
  delta_rows?: number | null;
  started_at?: string | null;
  finished_at?: string | null;
  error_message?: string | null;
};

export async function listFeeds(): Promise<FeedDto[]> {
  const r = await http.get<FeedDto[]>('/api/admin/feeds');
  return r.data;
}

export async function ingest(asOf: string, feedsCsv?: string): Promise<{ runId: string }> {
  const params: any = { asOf };
  if (feedsCsv && feedsCsv.trim().length > 0) params.feeds = feedsCsv;
  const r = await http.post('/api/admin/ingest', null, { params });
  return r.data;
}

export async function listRuns(limit = 50, from?: string, to?: string): Promise<JobRunRow[]> {
  const params: any = { limit };
  if (from) params.from = from;
  if (to) params.to = to;
  const r = await http.get('/api/admin/runs', { params });
  return r.data;
}

export async function getRun(runId: string): Promise<JobRunRow> {
  const r = await http.get(`/api/admin/runs/${runId}`);
  return r.data;
}

export async function listRunFeeds(runId: string): Promise<JobRunFeedRow[]> {
  const r = await http.get(`/api/admin/runs/${runId}/feeds`);
  return r.data;
}

export async function downloadDelta(asOf: string, feed: string): Promise<Blob> {
  const r = await http.get('/api/delta', {
    params: { asOf, feed },
    responseType: 'blob',
  });
  return r.data;
}
