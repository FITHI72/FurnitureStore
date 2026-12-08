// График доставок на день по бригадам.
import { useState } from 'react'
import { get } from '../api.js'
import { Empty, ErrorNote, Spinner } from '../components/ui.jsx'
import { useLoad } from '../components/hooks.js'
import { date, DELIVERY_STATUS, isoDate } from '../format.js'

export default function Deliveries() {
  const [day, setDay] = useState(() => {
    const d = new Date()
    d.setDate(d.getDate() + 2)
    return isoDate(d)
  })
  const schedule = useLoad(() => get(`/deliveries?date=${day}`), [day])
  const crews = useLoad(() => get('/delivery/crews'), [])
  const shift = (n) => {
    const d = new Date(`${day}T00:00:00`)
    d.setDate(d.getDate() + n)
    setDay(isoDate(d))
  }
  const byCrew = Object.fromEntries((schedule.data?.crews ?? []).map((c) => [c.crew_id, c.orders]))

  return (
    <div className="page">
      <div className="page-head">
        <h1>Доставки на {date(day)}</h1>
        <div className="day-nav">
          <button className="btn btn-ghost" onClick={() => shift(-1)} aria-label="Предыдущий день">‹</button>
          <input type="date" value={day} onChange={(e) => e.target.value && setDay(e.target.value)} />
          <button className="btn btn-ghost" onClick={() => shift(1)} aria-label="Следующий день">›</button>
        </div>
      </div>
      <ErrorNote error={schedule.error || crews.error} />
      {(schedule.loading || crews.loading) && <Spinner />}
      <div className="crews">
        {crews.data?.map((c) => {
          const orders = byCrew[c.id] ?? []
          return (
            <section key={c.id} className="crew">
              <header>
                <h2>{c.name}</h2>
                <span>{orders.length} из {c.max_orders_per_day} заказов</span>
                <meter min="0" max={c.max_orders_per_day} value={orders.length} />
              </header>
              {orders.length === 0 && <Empty title="Свободна" />}
              {orders.map((o) => (
                <article key={o.order_id} className="route">
                  <strong>{o.number}</strong>
                  <p>{o.address}</p>
                  <p className="muted">
                    {o.floor} этаж, {o.has_elevator ? 'лифт' : 'без лифта'}{o.need_assembly ? ', сборка' : ''}
                  </p>
                  <p>{o.customer}, {o.phone}</p>
                  <span className="badge badge-info">{DELIVERY_STATUS[o.status]}</span>
                </article>
              ))}
            </section>
          )
        })}
      </div>
    </div>
  )
}
