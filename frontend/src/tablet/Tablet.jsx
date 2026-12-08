// Планшет консультанта: каталог, карточка товара, подборка для покупателя.
import { useEffect, useMemo, useState } from 'react'
import { get, post } from '../api.js'
import FurnitureDrawing from '../components/FurnitureDrawing.jsx'
import { Drawer, Empty, ErrorNote, Modal, QtyStepper, Spinner } from '../components/ui.jsx'
import { useLoad, useToast } from '../components/hooks.js'
import { date, dims, money, plural } from '../format.js'

const PAGE = 24
const SORTS = [
  ['popular', 'Сначала популярные'],
  ['price_asc', 'Сначала дешевле'],
  ['price_desc', 'Сначала дороже'],
  ['name', 'По названию'],
]

function useDebounced(value, ms = 300) {
  const [v, setV] = useState(value)
  useEffect(() => {
    const t = setTimeout(() => setV(value), ms)
    return () => clearTimeout(t)
  }, [value, ms])
  return v
}

function query(params) {
  const q = new URLSearchParams()
  Object.entries(params).forEach(([k, v]) => {
    if (v !== '' && v !== null && v !== undefined && v !== false) q.set(k, v)
  })
  return q.toString()
}

// ---------------------------------------------------------------- карточка товара

function ProductSheet({ productId, onClose, onAdd }) {
  const { data: p, error, loading } = useLoad(() => get(`/products/${productId}`), [productId])
  const [qty, setQty] = useState(1)
  return (
    <Drawer title={p ? p.name : 'Товар'} onClose={onClose} wide
            footer={p && (
              <div className="sheet-actions">
                <QtyStepper value={qty} onChange={setQty} />
                <button className="btn btn-primary" onClick={() => { onAdd(p, qty); onClose() }}>
                  Добавить в подборку · {money(p.price * qty)}
                </button>
              </div>
            )}>
      {loading && <Spinner />}
      <ErrorNote error={error} />
      {p && (
        <div className="sheet">
          <FurnitureDrawing product={p} mode="detail" />
          <div className="sheet-info">
            <p className="sheet-price">{money(p.price)}</p>
            <dl className="specs">
              <dt>Артикул</dt><dd>{p.sku}</dd>
              <dt>Габариты (Ш × Г × В)</dt><dd>{dims(p)}</dd>
              <dt>Материал</dt><dd>{p.material}</dd>
              <dt>Цвет</dt><dd>{p.color}</dd>
              <dt>Вес</dt><dd>{p.weight_kg} кг</dd>
              <dt>Сборка</dt><dd>{p.needs_assembly ? 'нужна, можно заказать у нас' : 'не нужна'}</dd>
            </dl>
            <p className="sheet-desc">{p.description}</p>
            <h3>Наличие</h3>
            <ul className="stock-list">
              {p.stock.map((s) => (
                <li key={s.warehouse_id}>
                  <span>{s.warehouse}</span>
                  <strong>{Math.max(s.quantity - s.reserved, 0)} шт.</strong>
                </li>
              ))}
            </ul>
            {p.available <= 0 && (
              <p className="note note-warn">
                Сейчас нет в наличии. Под заказ — около {p.lead_time_days} {plural(p.lead_time_days, 'дня', 'дней', 'дней')},
                поставщик {p.supplier}.
              </p>
            )}
          </div>
        </div>
      )}
    </Drawer>
  )
}

// ---------------------------------------------------------------- подборка

function SelectionPanel({ items, setItems, onClose, onCreated }) {
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState(null)
  const total = items.reduce((s, i) => s + i.product.price * i.quantity, 0)

  const create = async () => {
    setBusy(true)
    setError(null)
    try {
      const sel = await post('/selections', {
        items: items.map((i) => ({ product_id: i.product.id, quantity: i.quantity })),
      })
      onCreated(sel)
    } catch (e) {
      setError(e)
    } finally {
      setBusy(false)
    }
  }

  return (
    <Drawer title="Подборка покупателя" onClose={onClose}
            footer={items.length > 0 && (
              <div className="sheet-actions">
                <div className="sum"><span>Итого без скидок</span><strong>{money(total)}</strong></div>
                <button className="btn btn-primary" onClick={create} disabled={busy}>
                  {busy ? 'Сохраняем…' : 'Сформировать подборку'}
                </button>
              </div>
            )}>
      <ErrorNote error={error} />
      {items.length === 0 ? (
        <Empty title="Подборка пуста">Откройте товар в каталоге и нажмите «Добавить в подборку».</Empty>
      ) : (
        <ul className="cart">
          {items.map((i) => (
            <li key={i.product.id}>
              <FurnitureDrawing product={i.product} mode="fit" className="cart-thumb" />
              <div className="cart-name">
                <strong>{i.product.name}</strong>
                <span>{money(i.product.price)} за шт.</span>
              </div>
              <QtyStepper value={i.quantity}
                          onChange={(q) => setItems(items.map((x) => x === i ? { ...x, quantity: q } : x))} />
              <button className="icon-btn" aria-label={`Убрать ${i.product.name}`}
                      onClick={() => setItems(items.filter((x) => x !== i))}>✕</button>
            </li>
          ))}
        </ul>
      )}
    </Drawer>
  )
}

function SelectionCode({ selection, onDone }) {
  return (
    <Modal onClose={onDone} label="Подборка сформирована">
      <div className="code-card">
        <p>Назовите этот номер на кассе</p>
        <div className="code-number">{selection.code}</div>
        <p className="muted">
          {selection.items.length} {plural(selection.items.length, 'позиция', 'позиции', 'позиций')} на сумму {money(selection.subtotal)}
        </p>
        <button className="btn btn-primary btn-block" onClick={onDone}>Новый покупатель</button>
      </div>
    </Modal>
  )
}

// ---------------------------------------------------------------- каталог

export default function Tablet() {
  const toast = useToast()
  const categories = useLoad(() => get('/categories'), [])
  const filterValues = useLoad(() => get('/filters'), [])
  const promotions = useLoad(() => get('/promotions?active=true'), [])

  const [category, setCategory] = useState(null)
  const [text, setText] = useState('')
  const [sort, setSort] = useState('popular')
  const [price, setPrice] = useState({ min: '', max: '' })
  const [niche, setNiche] = useState({ w: '', d: '', h: '' })
  const [material, setMaterial] = useState('')
  const [color, setColor] = useState('')
  const [inStock, setInStock] = useState(false)

  const [openId, setOpenId] = useState(null)
  const [cart, setCart] = useState([])
  const [cartOpen, setCartOpen] = useState(false)
  const [created, setCreated] = useState(null)

  const params = useDebounced({
    q: text.trim(), category_id: category ?? '', sort, price_min: price.min, price_max: price.max,
    max_width: niche.w, max_depth: niche.d, max_height: niche.h, material, color, in_stock: inStock,
  })
  const key = JSON.stringify(params)
  // при смене фильтров список снова начинается с первой страницы
  const [paging, setPaging] = useState({ key, pages: 1 })
  const pages = paging.key === key ? paging.pages : 1
  const setPages = (n) => setPaging({ key, pages: n })

  const list = useLoad(() => get(`/products?${query({ ...params, page: 1, page_size: PAGE * pages })}`), [key, pages])

  const filtersActive = price.min || price.max || niche.w || niche.d || niche.h || material || color || inStock
  const reset = () => {
    setPrice({ min: '', max: '' })
    setNiche({ w: '', d: '', h: '' })
    setMaterial('')
    setColor('')
    setInStock(false)
  }

  const add = (product, quantity) => {
    setCart((items) => {
      const found = items.find((i) => i.product.id === product.id)
      if (found) return items.map((i) => i === found ? { ...i, quantity: i.quantity + quantity } : i)
      return [...items, { product, quantity }]
    })
    toast(`«${product.name}» в подборке`)
  }

  const count = cart.reduce((s, i) => s + i.quantity, 0)
  const total = cart.reduce((s, i) => s + i.product.price * i.quantity, 0)
  const items = list.data?.items ?? []
  const categoryName = useMemo(
    () => categories.data?.find((c) => c.id === category)?.name ?? 'Весь каталог', [categories.data, category])

  return (
    <div className="tablet">
      <nav className="rail" aria-label="Категории">
        <button className={category === null ? 'is-active' : ''} onClick={() => setCategory(null)}>
          Весь каталог <span>{categories.data?.reduce((s, c) => s + Number(c.product_count), 0) ?? ''}</span>
        </button>
        {categories.data?.map((c) => (
          <button key={c.id} className={category === c.id ? 'is-active' : ''} onClick={() => setCategory(c.id)}>
            {c.name} <span>{c.product_count}</span>
          </button>
        ))}
        {promotions.data?.length > 0 && (
          <div className="promo-list">
            <h3>Акции сегодня</h3>
            {promotions.data.map((p) => (
              <p key={p.id}>
                <strong>−{Number(p.discount_percent)} %</strong> {p.name}
                <small>{p.type === 'set' ? `от ${p.min_items} предметов` : p.category}, до {date(p.ends_at)}</small>
              </p>
            ))}
          </div>
        )}
      </nav>

      <section className="catalog">
        <div className="catalog-head">
          <h1>{categoryName}</h1>
          <input className="search" type="search" placeholder="Название или артикул" value={text}
                 onChange={(e) => setText(e.target.value)} aria-label="Поиск по каталогу" />
          <select value={sort} onChange={(e) => setSort(e.target.value)} aria-label="Сортировка">
            {SORTS.map(([v, t]) => <option key={v} value={v}>{t}</option>)}
          </select>
        </div>

        <div className="filters">
          <div className="filter-group niche">
            <span className="filter-label">Должно поместиться, см</span>
            <div className="filter-inputs">
            <input inputMode="numeric" placeholder="ширина" value={niche.w}
                   onChange={(e) => setNiche({ ...niche, w: e.target.value.replace(/\D/g, '') })} />
            <span>×</span>
            <input inputMode="numeric" placeholder="глубина" value={niche.d}
                   onChange={(e) => setNiche({ ...niche, d: e.target.value.replace(/\D/g, '') })} />
            <span>×</span>
            <input inputMode="numeric" placeholder="высота" value={niche.h}
                   onChange={(e) => setNiche({ ...niche, h: e.target.value.replace(/\D/g, '') })} />
            </div>
          </div>
          <div className="filter-group price">
            <span className="filter-label">Цена, ₽</span>
            <div className="filter-inputs">
            <input inputMode="numeric" placeholder="от" value={price.min}
                   onChange={(e) => setPrice({ ...price, min: e.target.value.replace(/\D/g, '') })} />
            <span>—</span>
            <input inputMode="numeric" placeholder="до" value={price.max}
                   onChange={(e) => setPrice({ ...price, max: e.target.value.replace(/\D/g, '') })} />
            </div>
          </div>
          <select value={material} onChange={(e) => setMaterial(e.target.value)} aria-label="Материал">
            <option value="">Любой материал</option>
            {filterValues.data?.materials.map((m) => <option key={m}>{m}</option>)}
          </select>
          <select value={color} onChange={(e) => setColor(e.target.value)} aria-label="Цвет">
            <option value="">Любой цвет</option>
            {filterValues.data?.colors.map((c) => <option key={c}>{c}</option>)}
          </select>
          <label className="toggle">
            <input type="checkbox" checked={inStock} onChange={(e) => setInStock(e.target.checked)} />
            <span>Только в наличии</span>
          </label>
          {filtersActive && <button className="btn btn-quiet" onClick={reset}>Сбросить фильтры</button>}
        </div>

        <ErrorNote error={list.error} onRetry={list.reload} />
        {list.data && (
          <p className="found">
            {list.data.total} {plural(list.data.total, 'товар', 'товара', 'товаров')}
            {niche.w || niche.d || niche.h ? ' поместятся в заданные размеры' : ''}
          </p>
        )}
        {!list.loading && items.length === 0 && !list.error && (
          <Empty title="Ничего не нашлось">Ослабьте фильтры или поищите в другой категории.</Empty>
        )}
        <div className="grid">
          {items.map((p) => (
            <button key={p.id} className="tile" onClick={() => setOpenId(p.id)}>
              <FurnitureDrawing product={p} />
              <span className="tile-name">{p.name}</span>
              <span className="tile-dims">{dims(p)}</span>
              <span className="tile-bottom">
                <strong>{money(p.price)}</strong>
                <span className={p.available > 0 ? 'stock-yes' : 'stock-no'}>
                  {p.available > 0 ? `в наличии ${p.available}` : 'под заказ'}
                </span>
              </span>
            </button>
          ))}
        </div>
        {list.loading && <Spinner />}
        {list.data && items.length < list.data.total && !list.loading && (
          <button className="btn btn-block btn-ghost" onClick={() => setPages(pages + 1)}>Показать ещё</button>
        )}
      </section>

      {count > 0 && (
        <button className="cart-bar" onClick={() => setCartOpen(true)}>
          <span>Подборка: {count} {plural(count, 'предмет', 'предмета', 'предметов')}</span>
          <strong>{money(total)}</strong>
        </button>
      )}

      {openId && <ProductSheet productId={openId} onClose={() => setOpenId(null)} onAdd={add} />}
      {cartOpen && (
        <SelectionPanel items={cart} setItems={setCart} onClose={() => setCartOpen(false)}
                        onCreated={(sel) => { setCartOpen(false); setCreated(sel) }} />
      )}
      {created && <SelectionCode selection={created} onDone={() => { setCreated(null); setCart([]) }} />}
    </div>
  )
}
