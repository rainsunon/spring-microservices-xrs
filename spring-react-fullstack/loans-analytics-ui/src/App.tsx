import React from 'react';
import { Routes, Route } from 'react-router-dom';
import { AppShell } from './AppShell';
import { Dashboard } from './pages/Dashboard';
import { Ingest } from './pages/Ingest';
import { Runs } from './pages/Runs';
import { RunDetails } from './pages/RunDetails';
import { DeltaExport } from './pages/DeltaExport';
import { Feeds } from './pages/Feeds';

export function App() {
  return (
    <AppShell>
      <Routes>
        <Route path="/" element={<Dashboard />} />
        <Route path="/ingest" element={<Ingest />} />
        <Route path="/runs" element={<Runs />} />
        <Route path="/runs/:runId" element={<RunDetails />} />
        <Route path="/delta" element={<DeltaExport />} />
        <Route path="/feeds" element={<Feeds />} />
      </Routes>
    </AppShell>
  );
}
