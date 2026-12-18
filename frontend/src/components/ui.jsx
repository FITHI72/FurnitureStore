// Общие элементы интерфейса: панели, окна, статусы, уведомления, поля.
import { useCallback, useEffect, useRef, useState } from 'react'
import { ToastContext } from './hooks.js'
import { ORDER_STATUS } from '../format.js'

// ---------------------------------------------------------------- уведомления

export function ToastProvider({ children }) {
  const [toasts, setToasts] = useState([])
  const push = useCallback((text, kind = 'ok') => {
    const id = Math.random()
    setToasts((t) => [...t, { id, text, kind }])
    setTimeout(() => setToasts((t) => t.filter((x) => x.id !== id)), 4200)
  }, [])
  return (
    <ToastContext.Provider value={push}>
      {children}
      <div className="toasts" role="status" aria-live="polite">
        {toasts.map((t) => <div key={t.id} className={`toast toast-${t.kind}`}>{t.text}</div>)}
      </div>
    </ToastContext.Provider>
  )
}

// ---------------------------------------------------------------- панели и окна

function useEscape(onClose) {
  useEffect(() => {
    const handler = (e) => e.key === 'Escape' && onClose()
    window.addEventListener('keydown', handler)
    return () => window.removeEventListener('keydown', handler)
  }, [onClose])
}

export function Drawer({ title, onClose, children, footer, wide }) {
  useEscape(onClose)
  const ref = useRef(null)
  useEffect(() => ref.current?.focus(), [])
  return (
    <div className="overlay" onMouseDown={(e) => e.target === e.currentTarget && onClose()}>
      <aside className={`drawer ${wide ? 'drawer-wide' : ''}`} role="dialog" aria-modal="true" aria-label={title}
             tabIndex={-1} ref={ref}>
        <header className="drawer-head">
          <h2>{title}</h2>
          <button className="icon-btn" onClick={onClose} aria-label="Закрыть">✕</button>
        </header>
        <div className="drawer-body">{children}</div>
        {footer && <footer className="drawer-foot">{footer}</footer>}
      </aside>
    </div>
  )
}

export function Modal({ onClose, children, label }) {
  useEscape(onClose)
  return (
    <div className="overlay overlay-center" onMouseDown={(e) => e.target === e.currentTarget && onClose()}>
      <div className="modal" role="dialog" aria-modal="true" aria-label={label}>{children}</div>
    </div>
  )
}

// ---------------------------------------------------------------- мелкие элементы

const STATUS_TONE = {
  reserved: 'warn', partially_paid: 'warn', paid: 'ok', awaiting_supply: 'alert',
  shipped: 'info', completed: 'done', cancelled: 'muted', new: 'muted',
}

export function StatusBadge({ status, label }) {
  return <span className={`badge badge-${STATUS_TONE[status] ?? 'muted'}`}>{label ?? ORDER_STATUS[status] ?? status}</span>
}

export function QtyStepper({ value, onChange, min = 1, max = 99, label = 'Количество' }) {
  return (
    <div className="qty" role="group" aria-label={label}>
      <button type="button" onClick={() => onChange(Math.max(min, value - 1))} disabled={value <= min}
              aria-label="Меньше">−</button>
      <output>{value}</output>
      <button type="button" onClick={() => onChange(Math.min(max, value + 1))} disabled={value >= max}
              aria-label="Больше">+</button>
    </div>
  )
}

export function ErrorNote({ error, onRetry }) {
  if (!error) return null
  return (
    <div className="note note-error" role="alert">
      <span>{error.message}</span>
      {onRetry && <button className="btn btn-quiet" onClick={onRetry}>Повторить</button>}
    </div>
  )
}

export function Empty({ title, children }) {
  return (
    <div className="empty">
      <p className="empty-title">{title}</p>
      {children && <p className="empty-text">{children}</p>}
    </div>
  )
}

export function Spinner({ label = 'Загрузка' }) {
  return <div className="spinner" role="status" aria-label={label} />
}
