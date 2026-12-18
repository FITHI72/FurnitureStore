// Рабочее место кассира: разделы слева, содержимое справа.
import { useState } from 'react'
import Checkout from './Checkout.jsx'
import Orders from './Orders.jsx'
import Deliveries from './Deliveries.jsx'
import Stock from './Stock.jsx'
import Reports from './Reports.jsx'

const SECTIONS = [
  ['checkout', 'Касса', Checkout],
  ['orders', 'Заказы', Orders],
  ['deliveries', 'Доставки', Deliveries],
  ['stock', 'Склад', Stock],
  ['reports', 'Отчёты', Reports],
]

export default function Cashier() {
  const [section, setSection] = useState('checkout')
  const Current = SECTIONS.find(([key]) => key === section)[2]
  return (
    <div className="cashier">
      <nav className="sidenav" aria-label="Разделы">
        {SECTIONS.map(([key, title]) => (
          <button key={key} className={section === key ? 'is-active' : ''} aria-current={section === key ? 'page' : undefined}
                  onClick={() => setSection(key)}>{title}</button>
        ))}
      </nav>
      <div className="cashier-content"><Current /></div>
    </div>
  )
}
