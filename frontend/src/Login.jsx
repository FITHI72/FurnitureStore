// Вход сотрудника. Для показа есть быстрые кнопки с тестовыми учётными записями.
import { useState } from 'react'
import { post, setToken } from './api.js'
import BackendSwitch from './components/BackendSwitch.jsx'
import FurnitureDrawing from './components/FurnitureDrawing.jsx'
import { BrandMark } from './App.jsx'

const DEMO = [
  { login: 'consultant1', title: 'Консультант', hint: 'каталог на планшете' },
  { login: 'cashier1', title: 'Кассир', hint: 'касса, заказы, доставки' },
  { login: 'admin', title: 'Администратор', hint: 'всё, включая отчёты' },
]

// Небольшая «витрина» из товаров каталога для левой панели.
const SHOWCASE = [
  { name: 'Шкаф', category: 'Шкафы', width_cm: 90, depth_cm: 55, height_cm: 210, color: 'Дуб сонома' },
  { name: 'Диван', category: 'Диваны', width_cm: 230, depth_cm: 95, height_cm: 80, color: 'Изумрудный' },
  { name: 'Кресло', category: 'Кресла и пуфы', width_cm: 80, depth_cm: 85, height_cm: 95, color: 'Горчичный' },
]

export default function Login({ onLogin }) {
  const [login, setLogin] = useState('')
  const [password, setPassword] = useState('')
  const [error, setError] = useState(null)
  const [busy, setBusy] = useState(false)

  const submit = async (user, pass) => {
    setBusy(true)
    setError(null)
    try {
      const result = await post('/auth/login', { login: user, password: pass })
      setToken(result.token)
      onLogin({ id: result.employee.id, role: result.employee.role, full_name: result.employee.full_name })
    } catch (e) {
      setError(e.message)
    } finally {
      setBusy(false)
    }
  }

  return (
    <div className="login">
      <section className="login-showcase" aria-hidden="true">
        <div className="brand brand-light">
          <BrandMark />
          <div>
            <strong>Мебельный квартал</strong>
            <span>ТЦ «Мебельный квартал», 2 этаж, павильон 214</span>
          </div>
        </div>
        <div className="showcase-room">
          {SHOWCASE.map((p) => (
            <FurnitureDrawing key={p.name} product={p} className={`showcase-item showcase-${p.category[0]}`} />
          ))}
        </div>
        <p className="showcase-caption">Подбор мебели с покупателем, касса, доставка и сборка — в одной системе.</p>
      </section>

      <section className="login-panel">
        <form className="login-form" onSubmit={(e) => { e.preventDefault(); submit(login, password) }}>
          <h1>Вход для сотрудников</h1>
          <label className="field">
            <span>Логин</span>
            <input value={login} onChange={(e) => setLogin(e.target.value)} autoComplete="username" required />
          </label>
          <label className="field">
            <span>Пароль</span>
            <input type="password" value={password} onChange={(e) => setPassword(e.target.value)}
                   autoComplete="current-password" required />
          </label>
          {error && <p className="note note-error" role="alert">{error}</p>}
          <button className="btn btn-primary btn-block" disabled={busy}>{busy ? 'Входим…' : 'Войти'}</button>
        </form>

        <div className="demo">
          <p>Тестовые учётные записи, пароль 1234:</p>
          <div className="demo-list">
            {DEMO.map((d) => (
              <button key={d.login} className="demo-btn" disabled={busy} onClick={() => submit(d.login, '1234')}>
                <strong>{d.title}</strong>
                <span>{d.hint}</span>
              </button>
            ))}
          </div>
        </div>

        <div className="login-backend">
          <span>Сервер</span>
          <BackendSwitch />
        </div>
      </section>
    </div>
  )
}
