// Переключатель сервера: Python (процедурная реализация) или Java (ООП).
import { useEffect, useState } from 'react'
import { BACKENDS, getBackend, setBackend } from '../api.js'

async function ping(key) {
  try {
    const r = await fetch(`/${key}/api/health`)
    return r.ok
  } catch {
    return false
  }
}

export default function BackendSwitch({ onChange }) {
  const [current, setCurrent] = useState(getBackend())
  const [alive, setAlive] = useState({})

  useEffect(() => {
    let stop = false
    const check = async () => {
      const entries = await Promise.all(Object.keys(BACKENDS).map(async (k) => [k, await ping(k)]))
      if (!stop) setAlive(Object.fromEntries(entries))
    }
    check()
    const timer = setInterval(check, 10000)
    return () => {
      stop = true
      clearInterval(timer)
    }
  }, [])

  const choose = (key) => {
    setBackend(key)
    setCurrent(key)
    onChange?.(key)
  }

  return (
    <div className="backend-switch" role="radiogroup" aria-label="Сервер">
      {Object.entries(BACKENDS).map(([key, b]) => (
        <button key={key} role="radio" aria-checked={current === key} title={b.note}
                className={current === key ? 'is-active' : ''} onClick={() => choose(key)}>
          <span className={`dot ${alive[key] ? 'dot-on' : alive[key] === false ? 'dot-off' : ''}`} />
          {b.label}
        </button>
      ))}
    </div>
  )
}
