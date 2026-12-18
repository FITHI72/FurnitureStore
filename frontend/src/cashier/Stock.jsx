// Склад: заявки поставщикам и остатки товаров.
import { useState } from 'react'
import { get, post } from '../api.js'
import { Empty, ErrorNote, Spinner } from '../components/ui.jsx'
import { useLoad, useToast } from '../components/hooks.js'
import { date, SUPPLY_STATUS } from '../format.js'

export default function Stock() {
  const toast = useToast()
  const [low, setLow] = useState(false)
  const [q, setQ] = useState('')
  const requests = useLoad(() => get('/supply-requests?status=sent'), [])
  const stock = useLoad(() => get(`/stock${low ? '?low=true' : ''}`), [low])
  const [error, setError] = useState(null)

  const receive = async (r) => {
    setError(null)
    try {
      await post(`/supply-requests/${r.id}/receive`)
      toast(`${r.sku} × ${r.quantity} принят на склад`)
      requests.reload()
      stock.reload()
    } catch (e) {
      setError(e)
    }
  }

  const rows = (stock.data ?? []).filter((s) => !q.trim() ||
    `${s.sku} ${s.name}`.toLowerCase().includes(q.trim().toLowerCase()))

  return (
    <div className="page">
      <h1>Склад</h1>
      <h2 className="section-title">Ожидаем от поставщиков</h2>
      <ErrorNote error={requests.error || error} />
      {requests.loading && <Spinner />}
      {requests.data?.length === 0 && <Empty title="Все поставки получены" />}
      {requests.data?.length > 0 && (
        <table className="table">
          <thead><tr><th>Товар</th><th>Кол-во</th><th>Поставщик</th><th>Для заказа</th><th>Ожидается</th><th /></tr></thead>
          <tbody>
            {requests.data.map((r) => (
              <tr key={r.id}>
                <td>{r.name}<small>{r.sku}</small></td>
                <td>{r.quantity}</td>
                <td>{r.supplier}</td>
                <td>{r.order_number ?? '—'}</td>
                <td>{date(r.expected_date)}<small>{SUPPLY_STATUS[r.status]}</small></td>
                <td><button className="btn btn-ghost" onClick={() => receive(r)}>Принять на склад</button></td>
              </tr>
            ))}
          </tbody>
        </table>
      )}

      <div className="page-head page-head-sub">
        <h2 className="section-title">Остатки</h2>
        <input type="search" placeholder="Артикул или название" value={q} onChange={(e) => setQ(e.target.value)}
               aria-label="Поиск по остаткам" />
        <label className="toggle">
          <input type="checkbox" checked={low} onChange={(e) => setLow(e.target.checked)} />
          <span>Только заканчивающиеся</span>
        </label>
      </div>
      <ErrorNote error={stock.error} />
      {stock.data && (
        <table className="table table-numbers">
          <thead><tr><th>Товар</th><th>В зале</th><th>На складе</th><th>В резерве</th><th>Свободно</th></tr></thead>
          <tbody>
            {rows.map((s) => (
              <tr key={s.product_id} className={s.available < 2 ? 'row-low' : ''}>
                <td>{s.name}<small>{s.sku}</small></td>
                <td>{s.showroom}</td><td>{s.warehouse}</td><td>{s.reserved}</td><td><strong>{s.available}</strong></td>
              </tr>
            ))}
          </tbody>
        </table>
      )}
    </div>
  )
}
