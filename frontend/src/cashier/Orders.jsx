// Заказы: поиск, карточка заказа и действия по его жизненному циклу.
import { useState } from 'react'
import { get, post } from '../api.js'
import { Drawer, Empty, ErrorNote, Spinner, StatusBadge } from '../components/ui.jsx'
import { useLoad, useToast } from '../components/hooks.js'
import { date, dateTime, DELIVERY_STATUS, money, ORDER_STATUS, PAYMENT_KIND, PAYMENT_METHOD, SUPPLY_STATUS }
  from '../format.js'

function OrderDetail({ orderId, onClose, onChanged }) {
  const toast = useToast()
  const order = useLoad(() => get(`/orders/${orderId}`), [orderId])
  const [error, setError] = useState(null)
  const [busy, setBusy] = useState(false)
  const o = order.data

  const act = async (path, body, message) => {
    setBusy(true)
    setError(null)
    try {
      await post(`/orders/${orderId}${path}`, body)
      toast(message)
      order.reload()
      onChanged()
    } catch (e) {
      setError(e)
    } finally {
      setBusy(false)
    }
  }

  const due = o ? Number(o.due) : 0
  const actions = o && [
    o.status === 'reserved' && ['/payments', { kind: 'full', method: 'card' }, 'Оплатить картой', 'Оплата принята', true],
    o.status === 'reserved' && ['/payments', { kind: 'prepayment', method: 'card' }, 'Предоплата 50 %', 'Предоплата принята'],
    ['partially_paid', 'awaiting_supply', 'shipped'].includes(o.status) && due > 0 &&
      ['/payments', { kind: 'balance', method: 'card' }, `Принять остаток ${money(due)}`, 'Остаток оплачен', true],
    o.delivery && !o.delivery.scheduled_date && !['cancelled', 'completed'].includes(o.status) &&
      ['/delivery/schedule', {}, 'Назначить ближайшую доставку', 'Доставка назначена'],
    ['paid', 'partially_paid'].includes(o.status) && ['/ship', {}, 'Отгрузить со склада', 'Заказ отгружен', true],
    o.status === 'shipped' && due <= 0 && ['/complete', {}, o.delivery ? 'Доставлен, акт подписан' : 'Выдан покупателю',
      'Заказ выполнен', true],
    ['reserved', 'partially_paid', 'paid', 'awaiting_supply'].includes(o.status) &&
      ['/cancel', {}, 'Отменить заказ', 'Заказ отменён'],
  ].filter(Boolean)

  return (
    <Drawer title={o ? `Заказ ${o.number}` : 'Заказ'} onClose={onClose} wide
            footer={actions?.length > 0 && (
              <div className="action-row">
                {actions.map(([path, body, label, message, primary]) => (
                  <button key={label} disabled={busy}
                          className={`btn ${primary ? 'btn-primary' : path === '/cancel' ? 'btn-danger' : 'btn-ghost'}`}
                          onClick={() => act(path, body, message)}>{label}</button>
                ))}
              </div>
            )}>
      {order.loading && !o && <Spinner />}
      <ErrorNote error={order.error || error} />
      {o && (
        <div className="order-detail">
          <div className="detail-head">
            <StatusBadge status={o.status} />
            <span>{dateTime(o.created_at)}</span>
            <span>кассир {o.cashier}</span>
            {o.selection_code && <span>подборка {o.selection_code}</span>}
          </div>
          <p className="detail-customer"><strong>{o.customer}</strong> {o.customer_phone}</p>

          <table className="table">
            <thead><tr><th>Товар</th><th>Кол-во</th><th>Сумма</th><th>Откуда</th></tr></thead>
            <tbody>
              {o.items.map((i) => (
                <tr key={i.id}>
                  <td>{i.name}<small>{i.sku}</small></td>
                  <td>{i.quantity}</td>
                  <td>{money(i.sum)}</td>
                  <td>{i.warehouse ?? <span className="avail avail-absent">ждёт поставку</span>}</td>
                </tr>
              ))}
            </tbody>
          </table>

          <dl className="receipt-sum">
            <dt>Товары</dt><dd>{money(o.subtotal)}</dd>
            {Number(o.discount_amount) > 0 && <><dt>{o.discount_source}</dt><dd>−{money(o.discount_amount)}</dd></>}
            {Number(o.delivery_cost) > 0 && <><dt>Доставка</dt><dd>{money(o.delivery_cost)}</dd></>}
            {Number(o.assembly_cost) > 0 && <><dt>Сборка</dt><dd>{money(o.assembly_cost)}</dd></>}
            <dt className="receipt-total">Итого</dt><dd className="receipt-total">{money(o.total)}</dd>
            <dt>Оплачено</dt><dd>{money(o.paid_total)}</dd>
            {due > 0 && <><dt>К оплате</dt><dd>{money(due)}</dd></>}
          </dl>

          {o.payments.length > 0 && (
            <>
              <h3>Платежи</h3>
              <ul className="plain-list">
                {o.payments.map((p) => (
                  <li key={p.id}>{dateTime(p.paid_at)} — {PAYMENT_KIND[p.kind]}, {PAYMENT_METHOD[p.method].toLowerCase()},
                    {' '}{money(p.amount)}</li>
                ))}
              </ul>
            </>
          )}
          {o.delivery && (
            <>
              <h3>Доставка</h3>
              <p>{o.delivery.address}, {o.delivery.floor} этаж{o.delivery.has_elevator ? ', есть лифт' : ', без лифта'}
                {o.delivery.need_assembly ? ', со сборкой' : ''}.<br />
                {o.delivery.scheduled_date
                  ? `${date(o.delivery.scheduled_date)}, ${o.delivery.crew} — ${DELIVERY_STATUS[o.delivery.status].toLowerCase()}`
                  : 'Дата ещё не назначена.'}
              </p>
            </>
          )}
          {o.supply_requests.length > 0 && (
            <>
              <h3>Заявки поставщику</h3>
              <ul className="plain-list">
                {o.supply_requests.map((s) => (
                  <li key={s.id}>{s.sku} × {s.quantity}, {s.supplier}: {SUPPLY_STATUS[s.status].toLowerCase()},
                    ожидается {date(s.expected_date)}</li>
                ))}
              </ul>
            </>
          )}
        </div>
      )}
    </Drawer>
  )
}

export default function Orders() {
  const [status, setStatus] = useState('')
  const [q, setQ] = useState('')
  const [openId, setOpenId] = useState(null)
  const params = new URLSearchParams({ ...(status && { status }), ...(q.trim() && { q: q.trim() }) }).toString()
  const list = useLoad(() => get(`/orders?${params}`), [params])

  return (
    <div className="page">
      <div className="page-head">
        <h1>Заказы</h1>
        <input type="search" placeholder="Номер, ФИО или телефон" value={q} onChange={(e) => setQ(e.target.value)}
               aria-label="Поиск заказа" />
        <select value={status} onChange={(e) => setStatus(e.target.value)} aria-label="Статус">
          <option value="">Все статусы</option>
          {Object.entries(ORDER_STATUS).map(([k, v]) => <option key={k} value={k}>{v}</option>)}
        </select>
      </div>
      <ErrorNote error={list.error} onRetry={list.reload} />
      {list.loading && !list.data && <Spinner />}
      {list.data?.length === 0 && <Empty title="Заказов не найдено">Измените условия поиска.</Empty>}
      {list.data?.length > 0 && (
        <table className="table table-click">
          <thead>
            <tr><th>Номер</th><th>Оформлен</th><th>Покупатель</th><th>Сумма</th><th>Оплачено</th><th>Статус</th>
              <th>Доставка</th></tr>
          </thead>
          <tbody>
            {list.data.map((o) => (
              <tr key={o.id} onClick={() => setOpenId(o.id)} tabIndex={0}
                  onKeyDown={(e) => e.key === 'Enter' && setOpenId(o.id)}>
                <td><strong>{o.number}</strong></td>
                <td>{dateTime(o.created_at)}</td>
                <td>{o.customer}<small>{o.phone}</small></td>
                <td>{money(o.total)}</td>
                <td>{Number(o.paid_total) >= Number(o.total) ? 'полностью' : money(o.paid_total)}</td>
                <td><StatusBadge status={o.status} /></td>
                <td>{o.delivery_date ? date(o.delivery_date) : '—'}</td>
              </tr>
            ))}
          </tbody>
        </table>
      )}
      {openId && <OrderDetail orderId={openId} onClose={() => setOpenId(null)} onChanged={list.reload} />}
    </div>
  )
}
