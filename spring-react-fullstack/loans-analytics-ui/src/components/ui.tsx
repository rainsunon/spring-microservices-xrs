import React from 'react';
import clsx from 'clsx';

export function Card({ title, actions, children }: { title?: string; actions?: React.ReactNode; children: React.ReactNode }) {
  return (
    <div className="card">
      <div className="cardBody">
        {(title || actions) ? (
          <div className="hstack" style={{ justifyContent: 'space-between', marginBottom: 10 }}>
            <div style={{ fontWeight: 900, fontSize: 16 }}>{title}</div>
            <div className="hstack">{actions}</div>
          </div>
        ) : null}
        {children}
      </div>
    </div>
  );
}

export function Button(props: React.ButtonHTMLAttributes<HTMLButtonElement> & { variant?: 'primary' | 'ghost' | 'danger' }) {
  const { variant = 'primary', className, ...rest } = props;
  return (
    <button className={clsx('btn', variant === 'ghost' && 'btnGhost', variant === 'danger' && 'btnDanger', className)} {...rest} />
  );
}

export function Input(props: React.InputHTMLAttributes<HTMLInputElement>) {
  return <input className="input" {...props} />;
}

export function Select(props: React.SelectHTMLAttributes<HTMLSelectElement>) {
  return <select className="select" {...props} />;
}

export function Badge({ status }: { status: string }) {
  const s = (status || '').toUpperCase();
  const cls = s.includes('SUCCESS') ? 'badgeOk' : s.includes('FAIL') ? 'badgeFail' : 'badgeWarn';
  return <span className={clsx('badge', cls)}>{s}</span>;
}
