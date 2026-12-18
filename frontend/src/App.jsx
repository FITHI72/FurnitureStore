// Корневой компонент: вход сотрудника и выбор рабочего места по роли.
import { useEffect, useState } from 'react'
import { get, setToken } from './api.js'
import BackendSwitch from './components/BackendSwitch.jsx'
import Login from './Login.jsx'
import Tablet from './tablet/Tablet.jsx'
import Cashier from './cashier/Cashier.jsx'
import { Spinner } from './components/ui.jsx'

const ROLE_TITLE = { consultant: 'Консультант', cashier: 'Кассир', admin: 'Администратор' }

export function BrandMark() {
  return (
    <svg className="brand-mark" viewBox="0 0 32 32" aria-hidden="true">
      <rect width="32" height="32" rx="8" />
      <path d="M7 19h18v4H7zM9 13h14v6H9zM8.5 23v3M23.5 23v3" />
    </svg>
  )
}

export default function App() {
  const [user, setUser] = useState(null)
  const [checking, setChecking] = useState(true)
  const [backendKey, setBackendKey] = useState(0)
  // администратор может переключаться между кассой и каталогом
  const [workspace, setWorkspace] = useState(null)

  useEffect(() => {
    get('/auth/me')
      .then(setUser)
      .catch(() => setToken(null))
      .finally(() => setChecking(false))
  }, [])

  const logout = () => {
    setToken(null)
    setUser(null)
    setWorkspace(null)
  }

  if (checking) return <div className="center-screen"><Spinner /></div>
  if (!user) return <Login onLogin={setUser} />

  const place = workspace ?? (user.role === 'consultant' ? 'tablet' : 'cashier')

  return (
    <div className={`app app-${place}`}>
      <header className="topbar">
        <div className="brand">
          <BrandMark />
          <div>
            <strong>Мебельный квартал</strong>
            <span>{place === 'tablet' ? 'Каталог' : 'Касса'}</span>
          </div>
        </div>
        {user.role === 'admin' && (
          <div className="segmented" role="tablist" aria-label="Рабочее место">
            <button role="tab" aria-selected={place === 'cashier'} onClick={() => setWorkspace('cashier')}>Касса</button>
            <button role="tab" aria-selected={place === 'tablet'} onClick={() => setWorkspace('tablet')}>Каталог</button>
          </div>
        )}
        <div className="topbar-right">
          <BackendSwitch onChange={() => setBackendKey((k) => k + 1)} />
          <div className="whoami">
            <span>{user.full_name}</span>
            <small>{ROLE_TITLE[user.role]}</small>
          </div>
          <button className="btn btn-quiet" onClick={logout}>Выйти</button>
        </div>
      </header>
      {/* при смене сервера экран перезагружает данные уже с нового сервера */}
      <main className="workspace" key={`${place}-${backendKey}`}>
        {place === 'tablet' ? <Tablet user={user} /> : <Cashier user={user} />}
      </main>
    </div>
  )
}
