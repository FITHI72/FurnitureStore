// Форматирование денег, дат и статусов для интерфейса.

const rub = new Intl.NumberFormat('ru-RU', { maximumFractionDigits: 2, minimumFractionDigits: 0 })

export const money = (value) => `${rub.format(Number(value ?? 0))} ₽`

export const date = (value) => {
  if (!value) return '—'
  const d = new Date(String(value).length === 10 ? `${value}T00:00:00` : value)
  return d.toLocaleDateString('ru-RU', { day: 'numeric', month: 'long' })
}

export const dateTime = (value) => {
  if (!value) return '—'
  return new Date(value).toLocaleString('ru-RU', { day: 'numeric', month: 'short', hour: '2-digit', minute: '2-digit' })
}

export const isoDate = (d) => {
  const local = new Date(d.getTime() - d.getTimezoneOffset() * 60000)
  return local.toISOString().slice(0, 10)
}

export const dims = (p) => `${p.width_cm} × ${p.depth_cm} × ${p.height_cm} см`

export const ORDER_STATUS = {
  new: 'Новый',
  reserved: 'Ожидает оплаты',
  partially_paid: 'Предоплата',
  paid: 'Оплачен',
  awaiting_supply: 'Ждёт поставку',
  shipped: 'Отгружен',
  completed: 'Выполнен',
  cancelled: 'Отменён',
}

export const DELIVERY_STATUS = {
  planned: 'Запланирована',
  in_progress: 'В пути',
  delivered: 'Доставлена',
  cancelled: 'Отменена',
}

export const SUPPLY_STATUS = { created: 'Создана', sent: 'Отправлена', received: 'Получена', cancelled: 'Отменена' }

export const PAYMENT_KIND = { full: 'Полная оплата', prepayment: 'Предоплата 50 %', balance: 'Остаток' }
export const PAYMENT_METHOD = { card: 'Карта', cash: 'Наличные', installment: 'Рассрочка' }

export const plural = (n, one, few, many) => {
  const m10 = n % 10
  const m100 = n % 100
  if (m10 === 1 && m100 !== 11) return one
  if (m10 >= 2 && m10 <= 4 && (m100 < 12 || m100 > 14)) return few
  return many
}
