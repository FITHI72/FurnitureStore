// Касса: оформление заказа по шагам бизнес-процесса из BPMN-модели.
import { useEffect, useMemo, useState } from 'react'
import { get, post } from '../api.js'
import FurnitureDrawing from '../components/FurnitureDrawing.jsx'
import { Empty, ErrorNote, QtyStepper, Spinner } from '../components/ui.jsx'
import { useLoad, useToast } from '../components/hooks.js'
import { date, dateTime, money, PAYMENT_METHOD, plural } from '../format.js'

const STEPS = ['Подборка', 'Покупатель', 'Получение', 'Оплата', 'Доставка']

function Steps({ current, hasDelivery }) {
  return (
    <ol className="steps">
      {STEPS.filter((s) => s !== 'Доставка' || hasDelivery).map((s, i) => (
        <li key={s} className={i < current ? 'is-done' : i === current ? 'is-current' : ''}
            aria-current={i === current ? 'step' : undefined}>
          <span>{i + 1}</span>{s}
        </li>
      ))}
    </ol>
  )
}

const AVAILABILITY_TEXT = {
  in_stock: () => 'есть в наличии',
  partial: (r) => `есть ${r.requested - r.missing} из ${r.requested}, остальное под заказ до ${date(r.expected_date)}`,
  absent: (r) => `под заказ до ${date(r.expected_date)}`,
}

// ---------------------------------------------------------------- шаг 1: подборка

function SelectionStep({ onLoaded }) {
  const open = useLoad(() => get('/selections?status=open'), [])
  const [code, setCode] = useState('')
  const [error, setError] = useState(null)

  const load = async (value) => {
    setError(null)
    const normalized = value.trim().toUpperCase().replace(/^П?-?/, '').replace(/^P-?/, '')
    try {
      const sel = await get(`/selections/${encodeURIComponent(`П-${normalized.padStart(4, '0')}`)}`)
      if (sel.status === 'converted') throw new Error(`Подборка ${sel.code} уже оформлена в заказ.`)
      if (sel.status === 'cancelled') throw new Error(`Подборка ${sel.code} отменена консультантом.`)
      onLoaded(sel)
    } catch (e) {
      setError(e)
    }
  }

  return (
    <section className="step-body">
      <form className="code-form" onSubmit={(e) => { e.preventDefault(); load(code) }}>
        <label className="field field-code">
          <span>Номер подборки, который назвал покупатель</span>
          <div className="code-input">
            <b>П-</b>
            <input inputMode="numeric" value={code} onChange={(e) => setCode(e.target.value)} placeholder="0047"
                   autoFocus />
          </div>
        </label>
        <button className="btn btn-primary" disabled={!code.trim()}>Открыть</button>
      </form>
      <ErrorNote error={error} />
      <h3>Открытые подборки</h3>
      {open.loading && <Spinner />}
      {open.data?.length === 0 && <Empty title="Открытых подборок нет">Консультанты ещё не передали покупателей на кассу.</Empty>}
      <div className="selection-list">
        {open.data?.map((s) => (
          <button key={s.id} className="selection-card" onClick={() => load(s.code)}>
            <strong>{s.code}</strong>
            <span>{s.positions} {plural(Number(s.positions), 'позиция', 'позиции', 'позиций')} · {money(s.subtotal)}</span>
            <small>{s.consultant}, {dateTime(s.created_at)}</small>
          </button>
        ))}
      </div>
    </section>
  )
}

// ---------------------------------------------------------------- шаг 2: покупатель

function CustomerStep({ customer, onChange }) {
  const [phone, setPhone] = useState('')
  const [found, setFound] = useState(null)
  const [creating, setCreating] = useState(false)
  const [form, setForm] = useState({ full_name: '', email: '' })
  const [error, setError] = useState(null)

  const digits = phone.replace(/\D/g, '')
  useEffect(() => {
    if (digits.length < 3) return undefined
    const t = setTimeout(() => get(`/customers?phone=${digits}`).then(setFound).catch(setError), 250)
    return () => clearTimeout(t)
  }, [digits])
  // результаты поиска показываются, только пока введено хотя бы 3 цифры
  const shown = digits.length >= 3 ? found : null

  const pick = async (id) => onChange(await get(`/customers/${id}`))

  const create = async (e) => {
    e.preventDefault()
    setError(null)
    try {
      onChange(await post('/customers', { ...form, phone }))
      setCreating(false)
    } catch (err) {
      setError(err)
    }
  }

  if (customer) {
    return (
      <section className="step-body">
        <div className="customer-card">
          <div>
            <strong>{customer.full_name}</strong>
            <span>{customer.phone}</span>
          </div>
          <div className="loyalty">
            <span>Карта: {customer.loyalty.level ?? 'нет'}{Number(customer.loyalty.discount_percent) > 0
              ? `, скидка ${Number(customer.loyalty.discount_percent)} %` : ''}</span>
            <small>Покупок на {money(customer.total_spent)}
              {customer.loyalty.next_level ? `, до уровня «${customer.loyalty.next_level}» — ${money(customer.loyalty.to_next_level)}` : ''}
            </small>
          </div>
          <button className="btn btn-quiet" onClick={() => onChange(null)}>Другой покупатель</button>
        </div>
      </section>
    )
  }

  return (
    <section className="step-body">
      <label className="field">
        <span>Телефон покупателя</span>
        <input type="tel" value={phone} onChange={(e) => setPhone(e.target.value)} placeholder="+7 900 000-00-00"
               autoFocus />
      </label>
      <ErrorNote error={error} />
      {shown?.length > 0 && (
        <ul className="pick-list">
          {shown.map((c) => (
            <li key={c.id}>
              <button onClick={() => pick(c.id)}>
                <strong>{c.full_name}</strong><span>{c.phone}</span><small>покупок на {money(c.total_spent)}</small>
              </button>
            </li>
          ))}
        </ul>
      )}
      {shown?.length === 0 && !creating && (
        <div className="note">
          Покупателя с таким телефоном нет.
          <button className="btn btn-quiet" onClick={() => setCreating(true)}>Добавить покупателя</button>
        </div>
      )}
      {creating && (
        <form className="inline-form" onSubmit={create}>
          <label className="field"><span>ФИО</span>
            <input value={form.full_name} onChange={(e) => setForm({ ...form, full_name: e.target.value })} required />
          </label>
          <label className="field"><span>Эл. почта, если есть</span>
            <input type="email" value={form.email} onChange={(e) => setForm({ ...form, email: e.target.value })} />
          </label>
          <button className="btn btn-primary">Сохранить покупателя</button>
        </form>
      )}
    </section>
  )
}

// ---------------------------------------------------------------- шаг 3: получение

function ReceiveStep({ delivery, setDelivery, needsAssembly }) {
  const zones = useLoad(() => get('/delivery/zones'), [])
  const set = (patch) => setDelivery({ ...delivery, ...patch })
  return (
    <section className="step-body">
      <div className="segmented segmented-large" role="radiogroup" aria-label="Способ получения">
        <button role="radio" aria-checked={!delivery.enabled} onClick={() => set({ enabled: false })}>
          Самовывоз со склада
        </button>
        <button role="radio" aria-checked={delivery.enabled} onClick={() => set({ enabled: true })}>
          Доставка
        </button>
      </div>
      {delivery.enabled && (
        <div className="delivery-form">
          <label className="field field-wide"><span>Адрес</span>
            <input value={delivery.address} onChange={(e) => set({ address: e.target.value })}
                   placeholder="г. Москва, ул. …, д. …, кв. …" />
          </label>
          <label className="field"><span>Зона доставки</span>
            <select value={delivery.zone_id} onChange={(e) => set({ zone_id: Number(e.target.value) })}>
              {zones.data?.map((z) => <option key={z.id} value={z.id}>{z.name} — {money(z.base_cost)}</option>)}
            </select>
          </label>
          <label className="field field-short"><span>Этаж</span>
            <input type="number" min="1" value={delivery.floor}
                   onChange={(e) => set({ floor: Math.max(1, Number(e.target.value) || 1) })} />
          </label>
          <label className="toggle">
            <input type="checkbox" checked={delivery.has_elevator} onChange={(e) => set({ has_elevator: e.target.checked })} />
            <span>Есть грузовой лифт</span>
          </label>
          <label className="toggle">
            <input type="checkbox" checked={delivery.need_assembly} disabled={!needsAssembly}
                   onChange={(e) => set({ need_assembly: e.target.checked })} />
            <span>{needsAssembly ? 'Нужна сборка' : 'Сборка не требуется'}</span>
          </label>
        </div>
      )}
    </section>
  )
}

// ---------------------------------------------------------------- шаг 4: оплата

function PaymentStep({ order, onPaid }) {
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState(null)
  const pay = async (kind, method) => {
    setBusy(true)
    setError(null)
    try {
      onPaid(await post(`/orders/${order.id}/payments`, { kind, method }))
    } catch (e) {
      setError(e)
    } finally {
      setBusy(false)
    }
  }
  return (
    <section className="step-body">
      <p className="lead">Заказ <strong>{order.number}</strong> оформлен, товар зарезервирован. Как покупатель платит?</p>
      <ErrorNote error={error} />
      <div className="pay-grid">
        <div className="pay-option">
          <h3>Вся сумма · {money(order.total)}</h3>
          <div className="pay-buttons">
            {['card', 'cash', 'installment'].map((m) => (
              <button key={m} className="btn btn-primary" disabled={busy} onClick={() => pay('full', m)}>
                {PAYMENT_METHOD[m]}
              </button>
            ))}
          </div>
        </div>
        <div className="pay-option">
          <h3>Предоплата 50 % · {money(order.total / 2)}</h3>
          <p className="muted">Остаток покупатель оплатит при получении.</p>
          <div className="pay-buttons">
            {['card', 'cash'].map((m) => (
              <button key={m} className="btn btn-ghost" disabled={busy} onClick={() => pay('prepayment', m)}>
                {PAYMENT_METHOD[m]}
              </button>
            ))}
          </div>
        </div>
      </div>
    </section>
  )
}

// ---------------------------------------------------------------- шаг 5: доставка

function DeliveryStep({ order, onScheduled }) {
  const slots = useLoad(() => get(`/delivery/slots?order_id=${order.id}`), [order.id])
  const [error, setError] = useState(null)
  const choose = async (slot) => {
    setError(null)
    try {
      onScheduled(await post(`/orders/${order.id}/delivery/schedule`, { date: slot.date }))
    } catch (e) {
      setError(e)
    }
  }
  return (
    <section className="step-body">
      {slots.data && <p className="lead">Объём груза {Number(slots.data.volume_m3)} м³. Ближайшие свободные даты:</p>}
      {slots.loading && <Spinner />}
      <ErrorNote error={slots.error || error} />
      <div className="slot-list">
        {slots.data?.slots.map((s) => (
          <button key={`${s.date}-${s.crew_id}`} className="slot" onClick={() => choose(s)}>
            <strong>{date(s.date)}</strong>
            <span>{s.crew}</span>
            <small>свободно ещё {s.orders_left} {plural(s.orders_left, 'заказ', 'заказа', 'заказов')}</small>
          </button>
        ))}
      </div>
      {slots.data?.slots.length === 0 && <Empty title="Свободных дат нет">Заказ не помещается ни в одну бригаду.</Empty>}
    </section>
  )
}

// ---------------------------------------------------------------- чек (правая колонка)

function Receipt({ items, quote, order, quoteError }) {
  const shown = order ?? quote
  return (
    <aside className="receipt" aria-label="Чек">
      <h2>{order ? `Заказ ${order.number}` : 'Расчёт'}</h2>
      {items.length === 0 && <p className="muted">Откройте подборку, чтобы увидеть сумму.</p>}
      <ul className="receipt-lines">
        {items.map((i) => (
          <li key={i.product_id}>
            <span>{i.name}{i.quantity > 1 ? ` × ${i.quantity}` : ''}</span>
            <span>{money(i.price * i.quantity)}</span>
          </li>
        ))}
      </ul>
      <ErrorNote error={quoteError} />
      {shown && (
        <dl className="receipt-sum">
          <dt>Товары</dt><dd>{money(shown.subtotal)}</dd>
          {quote?.discounts?.filter((d) => d.source !== quote.discount?.source).map((d) => (
            <div key={d.source} className="receipt-skipped">
              <dt>{d.source}</dt><dd><s>−{money(d.amount)}</s></dd>
            </div>
          ))}
          {(order ? Number(order.discount_amount) > 0 : quote?.discount) && (
            <>
              <dt>{order ? order.discount_source : quote.discount.source}</dt>
              <dd>−{money(order ? order.discount_amount : quote.discount.amount)}</dd>
            </>
          )}
          {Number(shown.delivery_cost) > 0 && <><dt>Доставка и подъём</dt><dd>{money(shown.delivery_cost)}</dd></>}
          {Number(shown.assembly_cost) > 0 && <><dt>Сборка</dt><dd>{money(shown.assembly_cost)}</dd></>}
          <dt className="receipt-total">Итого</dt><dd className="receipt-total">{money(shown.total)}</dd>
          {order && <><dt>Оплачено</dt><dd>{money(order.paid_total)}</dd></>}
        </dl>
      )}
      {quote?.discounts?.length > 1 && !order && (
        <p className="receipt-hint">Скидки не суммируются — применена наибольшая.</p>
      )}
    </aside>
  )
}

// ---------------------------------------------------------------- касса целиком

const EMPTY_DELIVERY = { enabled: false, address: '', zone_id: 1, floor: 1, has_elevator: true, need_assembly: false }

export default function Checkout() {
  const toast = useToast()
  const [selection, setSelection] = useState(null)
  const [items, setItems] = useState([])
  const [products, setProducts] = useState({})
  const [availability, setAvailability] = useState(null)
  const [customer, setCustomer] = useState(null)
  const [delivery, setDelivery] = useState(EMPTY_DELIVERY)
  const [quote, setQuote] = useState(null)
  const [quoteError, setQuoteError] = useState(null)
  const [order, setOrder] = useState(null)
  const [paid, setPaid] = useState(false)
  const [scheduled, setScheduled] = useState(null)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState(null)

  const reset = () => {
    setSelection(null); setItems([]); setAvailability(null); setCustomer(null); setDelivery(EMPTY_DELIVERY)
    setQuote(null); setOrder(null); setPaid(false); setScheduled(null); setError(null)
  }

  const loadSelection = async (sel) => {
    setSelection(sel)
    setItems(sel.items.map((i) => ({ ...i })))
    const cards = await Promise.all(sel.items.map((i) => get(`/products/${i.product_id}`)))
    setProducts(Object.fromEntries(cards.map((c) => [c.id, c])))
  }

  const lines = useMemo(() => items.map((i) => ({ product_id: i.product_id, quantity: i.quantity })), [items])
  const needsAssembly = items.some((i) => products[i.product_id]?.needs_assembly)
  const deliveryBody = delivery.enabled
    ? { zone_id: delivery.zone_id, floor: delivery.floor, has_elevator: delivery.has_elevator,
        need_assembly: delivery.need_assembly && needsAssembly, address: delivery.address }
    : undefined

  // наличие и расчёт пересчитываются при каждом изменении заказа
  useEffect(() => {
    if (order || lines.length === 0) return undefined
    let alive = true
    const t = setTimeout(async () => {
      try {
        const [a, q] = await Promise.all([
          post('/availability', { items: lines }),
          post('/pricing/quote', { items: lines, customer_id: customer?.id, delivery: deliveryBody,
                                   assembly: Boolean(deliveryBody?.need_assembly) }),
        ])
        if (alive) { setAvailability(a); setQuote(q); setQuoteError(null) }
      } catch (e) {
        if (alive) setQuoteError(e)
      }
    }, 200)
    return () => { alive = false; clearTimeout(t) }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [JSON.stringify(lines), customer?.id, JSON.stringify(deliveryBody), order])

  const step = !selection ? 0 : !order ? (customer ? 2 : 1) : !paid ? 3 : 4

  const createOrder = async () => {
    setBusy(true)
    setError(null)
    try {
      const created = await post('/orders', { selection_code: selection.code, customer_id: customer.id,
                                              items: lines, delivery: deliveryBody })
      setOrder(created)
      toast(`Заказ ${created.number} оформлен`)
    } catch (e) {
      setError(e)
    } finally {
      setBusy(false)
    }
  }

  const afterPayment = async (result) => {
    setPaid(true)
    setOrder(await get(`/orders/${order.id}`))
    toast(result.order_status === 'awaiting_supply' ? 'Оплата принята. Часть товара ждёт поставку' : 'Оплата принята')
  }

  const canOrder = customer && items.length > 0 && (!delivery.enabled || delivery.address.trim().length > 5)
  const finished = paid && (!order?.delivery || scheduled)

  return (
    <div className="checkout">
      <div className="checkout-main">
        <Steps current={finished ? 5 : step} hasDelivery={delivery.enabled} />

        {step === 0 && <SelectionStep onLoaded={loadSelection} />}

        {selection && !order && (
          <section className="step-body">
            <div className="selection-head">
              <h2>Подборка {selection.code}</h2>
              <span className="muted">собрал(а) {selection.consultant}</span>
              <button className="btn btn-quiet" onClick={reset}>Другая подборка</button>
            </div>
            <ul className="order-lines">
              {items.map((i) => {
                const a = availability?.items.find((r) => r.product_id === i.product_id)
                const p = products[i.product_id]
                return (
                  <li key={i.product_id}>
                    {p ? <FurnitureDrawing product={p} mode="fit" className="line-thumb" /> : <span className="line-thumb" />}
                    <div>
                      <strong>{i.name}</strong>
                      {a && <span className={`avail avail-${a.status}`}>{AVAILABILITY_TEXT[a.status](a)}</span>}
                    </div>
                    <QtyStepper value={i.quantity}
                                onChange={(q) => setItems(items.map((x) => x === i ? { ...x, quantity: q } : x))} />
                    <span className="line-sum">{money(i.price * i.quantity)}</span>
                  </li>
                )
              })}
            </ul>
          </section>
        )}

        {selection && !order && <CustomerStep customer={customer} onChange={setCustomer} />}
        {customer && !order && (
          <ReceiveStep delivery={delivery} setDelivery={setDelivery} needsAssembly={needsAssembly} />
        )}
        {customer && !order && (
          <div className="step-actions">
            <ErrorNote error={error} />
            <button className="btn btn-primary btn-large" disabled={!canOrder || busy} onClick={createOrder}>
              {busy ? 'Оформляем…' : `Оформить заказ на ${money(quote?.total ?? 0)}`}
            </button>
            {delivery.enabled && delivery.address.trim().length <= 5 && <p className="muted">Укажите адрес доставки.</p>}
          </div>
        )}

        {order && !paid && <PaymentStep order={order} onPaid={afterPayment} />}
        {order && paid && order.delivery && !scheduled && (
          <DeliveryStep order={order} onScheduled={(d) => { setScheduled(d); toast('Доставка назначена') }} />
        )}

        {finished && (
          <section className="step-body done">
            <h2>Готово</h2>
            <p className="lead">
              Заказ {order.number}: {order.status === 'awaiting_supply' ? 'ждёт поставку' : 'оплачен'}
              {scheduled ? `, доставка ${date(scheduled.scheduled_date)}, ${scheduled.crew}` : ', самовывоз со склада'}.
            </p>
            <button className="btn btn-primary" onClick={reset}>Следующий покупатель</button>
          </section>
        )}
      </div>
      <Receipt items={items} quote={order ? null : quote} order={order} quoteError={quoteError} />
    </div>
  )
}
