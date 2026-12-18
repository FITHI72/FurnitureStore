// Отчёты: выручка по дням и категориям, самые продаваемые товары, ABC-анализ.
import { useState } from 'react'
import { get } from '../api.js'
import { ErrorNote, Spinner } from '../components/ui.jsx'
import { useLoad } from '../components/hooks.js'
import { date, isoDate, money } from '../format.js'

const PERIODS = [[7, '7 дней'], [30, '30 дней'], [90, '90 дней']]

function DayChart({ rows }) {
  if (rows.length === 0) return <p className="muted">За период продаж не было.</p>
  const max = Math.max(...rows.map((r) => Number(r.revenue)))
  const W = 720
  const H = 220
  const gap = 4
  const bw = Math.max(4, (W - gap * rows.length) / rows.length)
  const best = rows.find((r) => Number(r.revenue) === max)
  return (
    <figure className="chart">
      <svg viewBox={`0 0 ${W} ${H + 24}`} role="img"
           aria-label={`Выручка по дням, максимум ${money(max)} — ${date(best.date)}`}>
        <line x1="0" x2={W} y1={H} y2={H} className="chart-axis" />
        {rows.map((r, i) => {
          const h = (Number(r.revenue) / max) * (H - 18)
          const x = i * (bw + gap)
          return (
            <g key={r.date}>
              <rect x={x} y={H - h} width={bw} height={h} rx="2" className={r === best ? 'bar bar-best' : 'bar'}>
                <title>{`${date(r.date)}: ${money(r.revenue)}, заказов ${r.orders}`}</title>
              </rect>
              {(i === 0 || i === rows.length - 1 || r === best) && (
                <text x={i === 0 ? x : i === rows.length - 1 ? x + bw : x + bw / 2} y={H + 16}
                      textAnchor={i === 0 ? 'start' : i === rows.length - 1 ? 'end' : 'middle'}
                      className="chart-label">{date(r.date)}</text>
              )}
            </g>
          )
        })}
      </svg>
      <figcaption>Лучший день — {date(best.date)}: {money(best.revenue)}, {best.orders} зак.</figcaption>
    </figure>
  )
}

function CategoryBars({ rows }) {
  const max = Math.max(1, ...rows.map((r) => Number(r.revenue)))
  return (
    <ul className="hbars">
      {rows.map((r) => (
        <li key={r.category}>
          <span>{r.category}</span>
          <span className="hbar"><i style={{ width: `${(Number(r.revenue) / max) * 100}%` }} /></span>
          <strong>{money(r.revenue)}</strong>
        </li>
      ))}
    </ul>
  )
}

export default function Reports() {
  const [today] = useState(() => new Date())
  const [days, setDays] = useState(90)
  const from = new Date(today)
  from.setDate(from.getDate() - days)
  const period = `date_from=${isoDate(from)}&date_to=${isoDate(today)}`

  const byDay = useLoad(() => get(`/reports/sales?${period}&group_by=day`), [period])
  const byCategory = useLoad(() => get(`/reports/sales?${period}&group_by=category`), [period])
  const top = useLoad(() => get(`/reports/top-products?${period}&limit=8`), [period])
  const abc = useLoad(() => get(`/reports/abc?${period}`), [period])
  const error = byDay.error || byCategory.error || top.error || abc.error

  return (
    <div className="page reports">
      <div className="page-head">
        <h1>Выручка {byDay.data ? money(byDay.data.total_revenue) : ''}</h1>
        <div className="segmented" role="radiogroup" aria-label="Период">
          {PERIODS.map(([d, label]) => (
            <button key={d} role="radio" aria-checked={days === d} onClick={() => setDays(d)}>{label}</button>
          ))}
        </div>
      </div>
      <p className="muted">с {date(isoDate(from))} по {date(isoDate(today))}, по ценам на момент продажи</p>
      <ErrorNote error={error} />
      {byDay.loading && <Spinner />}
      {byDay.data && <DayChart rows={byDay.data.rows} />}

      <div className="report-columns">
        <section>
          <h2 className="section-title">По категориям</h2>
          {byCategory.data && <CategoryBars rows={byCategory.data.rows} />}
        </section>
        <section>
          <h2 className="section-title">Продаются лучше всего</h2>
          {top.data && (
            <table className="table table-numbers">
              <thead><tr><th>Товар</th><th>Шт.</th><th>Выручка</th></tr></thead>
              <tbody>
                {top.data.items.map((t) => (
                  <tr key={t.product_id}><td>{t.name}</td><td>{t.quantity}</td><td>{money(t.revenue)}</td></tr>
                ))}
              </tbody>
            </table>
          )}
        </section>
      </div>

      {abc.data && (
        <section>
          <h2 className="section-title">ABC-анализ ассортимента</h2>
          <p className="abc-summary">
            {['A', 'B', 'C'].map((c) => (
              <span key={c} className={`abc abc-${c}`}>
                <b>{c}</b> {abc.data.summary[c].count} тов. · {Number(abc.data.summary[c].share)} % выручки
              </span>
            ))}
          </p>
          <table className="table table-numbers table-abc">
            <thead><tr><th>Класс</th><th>Товар</th><th>Выручка</th><th>Доля</th><th>Накопленная доля</th></tr></thead>
            <tbody>
              {abc.data.items.map((i) => (
                <tr key={i.product_id}>
                  <td><span className={`abc abc-${i.class}`}><b>{i.class}</b></span></td>
                  <td>{i.name}<small>{i.sku}</small></td>
                  <td>{money(i.revenue)}</td>
                  <td>{Number(i.share).toFixed(2)} %</td>
                  <td>
                    <span className="cumulative"><i style={{ width: `${Number(i.cumulative_share)}%` }} /></span>
                    {Number(i.cumulative_share).toFixed(1)} %
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </section>
      )}
    </div>
  )
}
