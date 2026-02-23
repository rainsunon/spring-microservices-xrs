import React, { createContext, useCallback, useContext, useMemo, useState } from 'react';

type Toast = { id: string; title: string; message?: string };

const ToastCtx = createContext<{ push: (t: Omit<Toast,'id'>) => void } | null>(null);

export function ToastProvider({ children }: { children: React.ReactNode }) {
  const [toasts, setToasts] = useState<Toast[]>([]);

  const push = useCallback((t: Omit<Toast,'id'>) => {
    const id = String(Date.now()) + Math.random().toString(16).slice(2);
    setToasts(prev => [...prev, { id, ...t }]);
    window.setTimeout(() => setToasts(prev => prev.filter(x => x.id !== id)), 4500);
  }, []);

  const value = useMemo(() => ({ push }), [push]);

  return (
    <ToastCtx.Provider value={value}>
      {children}
      <div className="toastWrap" aria-live="polite" aria-relevant="additions">
        {toasts.map(t => (
          <div key={t.id} className="toast">
            <div className="toastTitle">{t.title}</div>
            {t.message ? <div className="muted">{t.message}</div> : null}
          </div>
        ))}
      </div>
    </ToastCtx.Provider>
  );
}

export function useToast() {
  const ctx = useContext(ToastCtx);
  if (!ctx) throw new Error('ToastProvider missing');
  return ctx;
}
