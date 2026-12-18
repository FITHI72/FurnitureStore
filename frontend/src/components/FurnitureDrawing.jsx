// Чертёж товара «вид спереди» по реальным габаритам (в сантиметрах).
// В каталоге все товары нарисованы в одном масштабе, поэтому стул выглядит
// маленьким рядом с диваном, а шкаф — высоким. В карточке товара добавляются
// размерные линии, как на техническом чертеже.

const PALETTE = [
  ['графит', '#4A4F53'], ['изумруд', '#2E7D63'], ['горчич', '#D9A62E'], ['бежев', '#D8C3A5'],
  ['молоч', '#EEE6D8'], ['светло-сер', '#C9CDCC'], ['сер', '#9AA1A3'], ['коричн', '#7A5236'],
  ['натурал', '#C9A26B'], ['пудров', '#E2B8B1'], ['сонома', '#D2B48C'], ['венге', '#4B3A2F'],
  ['слонов', '#EDE3CC'], ['орех', '#7B5134'], ['мрамор', '#E6E6E2'], ['чёрн', '#2D2F31'],
  ['дуб', '#B98E5A'], ['бел', '#F3F3F0'],
]

const colorOf = (name = '') => {
  const lower = name.toLowerCase()
  const hit = PALETTE.find(([key]) => lower.includes(key))
  return hit ? hit[1] : '#B7B1A6'
}

// Светлые цвета рисуем с более заметным контуром.
const isLight = (hex) => {
  const n = parseInt(hex.slice(1), 16)
  const [r, g, b] = [(n >> 16) & 255, (n >> 8) & 255, n & 255]
  return 0.299 * r + 0.587 * g + 0.114 * b > 190
}

const INK = '#1E2A2B'

// ---------------------------------------------------------------- силуэты по категориям
// Каждая функция рисует предмет в прямоугольнике 0..W × 0..H, пол — на y = H.

function Box({ x, y, w, h, r = 2, fill, opacity }) {
  return <rect x={x} y={y} width={Math.max(w, 0.1)} height={Math.max(h, 0.1)} rx={r} fill={fill} opacity={opacity} />
}

function Legs({ W, H, h, inset, width = 4, fill }) {
  return (
    <>
      <Box x={inset} y={H - h} w={width} h={h} r={1} fill={fill} />
      <Box x={W - inset - width} y={H - h} w={width} h={h} r={1} fill={fill} />
    </>
  )
}

function Sofa({ W, H, fill, dark, cushions }) {
  const leg = 8
  const arm = Math.max(12, W * 0.08)
  const seatY = H * 0.5
  const n = cushions ?? (W > 200 ? 3 : W > 120 ? 2 : 1)
  const seatW = W - 2 * arm
  return (
    <>
      <Box x={arm * 0.5} y={0} w={W - arm} h={H * 0.62} r={8} fill={fill} />
      <Box x={0} y={H * 0.34} w={arm} h={H - leg - H * 0.34} r={7} fill={fill} />
      <Box x={W - arm} y={H * 0.34} w={arm} h={H - leg - H * 0.34} r={7} fill={fill} />
      <Box x={arm} y={seatY} w={seatW} h={H - leg - seatY} r={4} fill={fill} />
      {Array.from({ length: n - 1 }, (_, i) => (
        <line key={i} x1={arm + (seatW / n) * (i + 1)} x2={arm + (seatW / n) * (i + 1)} y1={seatY + 2}
              y2={H - leg - 3} stroke={dark} strokeWidth="1" vectorEffect="non-scaling-stroke" />
      ))}
      <Legs W={W} H={H} h={leg} inset={arm * 0.35} width={5} fill={INK} />
    </>
  )
}

function Rocker({ W, H, fill }) {
  return (
    <>
      <Box x={W * 0.18} y={0} w={W * 0.64} h={H * 0.55} r={10} fill={fill} />
      <Box x={W * 0.1} y={H * 0.5} w={W * 0.8} h={H * 0.12} r={4} fill={fill} />
      <path d={`M ${W * 0.02} ${H - 10} Q ${W * 0.5} ${H + 6} ${W * 0.98} ${H - 10}`} fill="none" stroke={INK}
            strokeWidth="2.2" vectorEffect="non-scaling-stroke" />
      <line x1={W * 0.25} x2={W * 0.3} y1={H * 0.62} y2={H - 4} stroke={INK} strokeWidth="2"
            vectorEffect="non-scaling-stroke" />
      <line x1={W * 0.75} x2={W * 0.7} y1={H * 0.62} y2={H - 4} stroke={INK} strokeWidth="2"
            vectorEffect="non-scaling-stroke" />
    </>
  )
}

function Bench({ W, H, fill }) {
  return (
    <>
      <Box x={0} y={0} w={W} h={H - 10} r={6} fill={fill} />
      <Legs W={W} H={H} h={10} inset={4} width={4} fill={INK} />
    </>
  )
}

function Bed({ W, H, fill, bunk }) {
  if (bunk) {
    const tier = (y) => (
      <>
        <Box x={4} y={y} w={W - 8} h={14} r={2} fill={fill} />
        <Box x={8} y={y - 9} w={W - 16} h={9} r={3} fill="#F7F5F0" />
      </>
    )
    return (
      <>
        <Box x={0} y={0} w={6} h={H} r={1} fill={fill} />
        <Box x={W - 6} y={0} w={6} h={H} r={1} fill={fill} />
        {tier(H * 0.42)}
        {tier(H - 22)}
        {[0.2, 0.32, 0.5, 0.65, 0.8].map((k) => (
          <line key={k} x1={W * 0.7} x2={W * 0.92} y1={H * k} y2={H * k} stroke={INK} strokeWidth="1.2"
                vectorEffect="non-scaling-stroke" />
        ))}
      </>
    )
  }
  const frameY = H * 0.6
  return (
    <>
      <Box x={0} y={0} w={W} h={frameY} r={10} fill={fill} />
      <Box x={W * 0.03} y={frameY - 16} w={W * 0.94} h={18} r={5} fill="#F7F5F0" />
      <Box x={0} y={frameY} w={W} h={H - frameY - 8} r={3} fill={fill} />
      <Legs W={W} H={H} h={8} inset={6} width={5} fill={INK} />
    </>
  )
}

function Mattress({ W, H, fill }) {
  const lines = Math.max(2, Math.round(W / 25))
  return (
    <>
      <Box x={0} y={0} w={W} h={H} r={Math.min(6, H / 3)} fill={fill === '#F3F3F0' ? '#F7F6F2' : fill} />
      {Array.from({ length: lines - 1 }, (_, i) => (
        <circle key={i} cx={(W / lines) * (i + 1)} cy={H / 2} r={Math.min(1.6, H / 8)} fill={INK} opacity="0.45" />
      ))}
    </>
  )
}

function Wardrobe({ W, H, fill, dark, name }) {
  const plinth = 8
  const doors = Math.max(1, Math.round(W / 60))
  const mirror = /зеркал/i.test(name)
  const open = /гардероб/i.test(name)
  const dw = W / doors
  if (open) {
    return (
      <>
        <Box x={0} y={0} w={4} h={H} r={1} fill={fill} />
        <Box x={W - 4} y={0} w={4} h={H} r={1} fill={fill} />
        <Box x={W / 2 - 2} y={0} w={4} h={H} r={1} fill={fill} />
        <line x1={6} x2={W / 2 - 4} y1={H * 0.18} y2={H * 0.18} stroke={INK} strokeWidth="1.4"
              vectorEffect="non-scaling-stroke" />
        {[0.45, 0.62, 0.8].map((k) => (
          <Box key={k} x={W / 2 + 2} y={H * k} w={W / 2 - 6} h={3} r={1} fill={fill} />
        ))}
      </>
    )
  }
  return (
    <>
      <Box x={0} y={0} w={W} h={H - plinth} r={2} fill={fill} />
      <Box x={2} y={H - plinth} w={W - 4} h={plinth} r={1} fill={dark} />
      {Array.from({ length: doors }, (_, i) => (
        <g key={i}>
          {mirror && i % 2 === 1 && (
            <Box x={i * dw + 5} y={6} w={dw - 10} h={H - plinth - 12} r={2} fill="#DCE7EA" />
          )}
          {i > 0 && (
            <line x1={i * dw} x2={i * dw} y1={2} y2={H - plinth - 2} stroke={dark} strokeWidth="1"
                  vectorEffect="non-scaling-stroke" />
          )}
          <Box x={i * dw + (i % 2 ? 4 : dw - 7)} y={(H - plinth) * 0.45} w={3} h={18} r={1} fill={INK} />
        </g>
      ))}
    </>
  )
}

function Dresser({ W, H, fill, dark, name }) {
  const leg = 8
  const fromName = Number((name.match(/(\d)\s*ящик/) || [])[1])
  const n = fromName || Math.max(2, Math.round((H - leg) / 22))
  const dh = (H - leg - 4) / n
  return (
    <>
      <Box x={0} y={0} w={W} h={H - leg} r={2} fill={fill} />
      {Array.from({ length: n }, (_, i) => (
        <g key={i}>
          <rect x={3} y={2 + i * dh + 1.5} width={W - 6} height={dh - 3} rx={1.5} fill="none" stroke={dark}
                strokeWidth="1" vectorEffect="non-scaling-stroke" />
          <Box x={W / 2 - 6} y={2 + i * dh + dh / 2 - 1} w={12} h={2.4} r={1} fill={INK} />
        </g>
      ))}
      <Legs W={W} H={H} h={leg} inset={4} width={4} fill={INK} />
    </>
  )
}

function Table({ W, H, fill, name }) {
  const top = 4
  const desk = /письмен|компьют/i.test(name)
  const coffee = /журнал/i.test(name)
  return (
    <>
      <Box x={0} y={0} w={W} h={top} r={1.5} fill={fill} />
      {desk ? (
        <>
          <Box x={3} y={top} w={4} h={H - top} r={1} fill={fill} />
          <Box x={W - W * 0.32} y={top} w={W * 0.32 - 3} h={H - top} r={1.5} fill={fill} />
          {[0.25, 0.55].map((k) => (
            <Box key={k} x={W - W * 0.16 - 5} y={top + (H - top) * k} w={10} h={2.4} r={1} fill={INK} />
          ))}
        </>
      ) : (
        <>
          <Legs W={W} H={H} h={H - top} inset={W * 0.06} width={4} fill={coffee ? INK : fill} />
          {coffee && <Box x={W * 0.06} y={H * 0.68} w={W * 0.88} h={3} r={1} fill={fill} opacity="0.85" />}
        </>
      )}
    </>
  )
}

function Chair({ W, H, fill, name }) {
  const bar = /барн/i.test(name)
  const seatY = bar ? H * 0.68 : H * 0.52
  return (
    <>
      <Box x={W * 0.1} y={0} w={W * 0.8} h={bar ? H * 0.28 : H * 0.42} r={bar ? 3 : 6} fill={fill} />
      {!bar && <Box x={W * 0.18} y={H * 0.4} w={W * 0.1} h={seatY - H * 0.4} r={1} fill={fill} />}
      {bar && <Box x={W * 0.2} y={H * 0.27} w={2.4} h={seatY - H * 0.27} r={1} fill={INK} />}
      {bar && <Box x={W * 0.8 - 2.4} y={H * 0.27} w={2.4} h={seatY - H * 0.27} r={1} fill={INK} />}
      <Box x={0} y={seatY} w={W} h={5} r={2} fill={fill} />
      <Legs W={W} H={H} h={H - seatY - 5} inset={W * 0.08} width={2.6} fill={INK} />
      {bar && <line x1={W * 0.12} x2={W * 0.88} y1={H * 0.88} y2={H * 0.88} stroke={INK} strokeWidth="1.4"
                    vectorEffect="non-scaling-stroke" />}
    </>
  )
}

function Storage({ W, H, fill, dark, name }) {
  const rack = /стеллаж/i.test(name)
  if (rack) {
    const shelves = Math.max(3, Math.round(H / 36))
    return (
      <>
        <Box x={0} y={0} w={4} h={H} r={1} fill={fill} />
        <Box x={W - 4} y={0} w={4} h={H} r={1} fill={fill} />
        {Array.from({ length: shelves + 1 }, (_, i) => (
          <Box key={i} x={0} y={Math.min(i * (H / shelves), H - 3)} w={W} h={3} r={1} fill={fill} />
        ))}
      </>
    )
  }
  const leg = 6
  const cells = W > 120 ? 3 : 1
  return (
    <>
      <Box x={0} y={0} w={W} h={H - leg} r={2} fill={fill} />
      {Array.from({ length: cells }, (_, i) => (
        <rect key={i} x={3 + (i * (W - 6)) / cells + 1.5} y={4} width={(W - 6) / cells - 3} height={H - leg - 8}
              rx={1.5} fill="none" stroke={dark} strokeWidth="1" vectorEffect="non-scaling-stroke" />
      ))}
      <Legs W={W} H={H} h={leg} inset={4} width={4} fill={INK} />
    </>
  )
}

function Shape({ product, fill, dark }) {
  const props = { W: product.width_cm, H: product.height_cm, fill, dark, name: product.name }
  const category = product.category ?? ''
  if (category.startsWith('Диван')) return <Sofa {...props} />
  if (category.startsWith('Кресл')) {
    if (/качалк/i.test(product.name)) return <Rocker {...props} />
    if (/пуф|банкет/i.test(product.name)) return <Bench {...props} />
    return <Sofa {...props} cushions={1} />
  }
  if (category.startsWith('Кроват')) return <Bed {...props} bunk={/двухъярус/i.test(product.name)} />
  if (category.startsWith('Матрас')) return <Mattress {...props} />
  if (category.startsWith('Шкаф')) return <Wardrobe {...props} />
  if (category.startsWith('Комод')) return <Dresser {...props} />
  if (category.startsWith('Стол')) return <Table {...props} />
  if (category.startsWith('Стул')) return <Chair {...props} />
  return <Storage {...props} />
}

// ---------------------------------------------------------------- компонент

// Общий масштаб каталога: «сцена» 300 × 250 см.
const SCENE_W = 300
const SCENE_H = 250

export default function FurnitureDrawing({ product, mode = 'catalog', className = '' }) {
  const W = product.width_cm
  const H = product.height_cm
  const fill = colorOf(product.color)
  const dark = isLight(fill) ? '#8A8F8C' : 'rgba(0,0,0,0.35)'
  const outline = isLight(fill) ? '#6F7571' : INK

  const body = (
    <g stroke={outline} strokeWidth="1" strokeLinejoin="round" style={{ vectorEffect: 'non-scaling-stroke' }}>
      <Shape product={product} fill={fill} dark={dark} />
    </g>
  )

  if (mode === 'catalog') {
    const x = (SCENE_W - W) / 2
    const floor = SCENE_H - 6
    return (
      <svg className={`drawing ${className}`} viewBox={`0 0 ${SCENE_W} ${SCENE_H}`} role="img"
           aria-label={`${product.name}, ${W} на ${H} сантиметров`}>
        <line x1="0" x2={SCENE_W} y1={floor} y2={floor} className="drawing-floor" />
        <g transform={`translate(${x} ${floor - H})`}>{body}</g>
      </svg>
    )
  }

  // Миниатюра: предмет целиком, без общего масштаба и размеров.
  if (mode === 'fit') {
    const m = Math.max(W, H) * 0.08
    return (
      <svg className={`drawing ${className}`} viewBox={`${-m} ${-m} ${W + 2 * m} ${H + 2 * m}`} role="img"
           aria-label={product.name}>
        {body}
      </svg>
    )
  }

  // Карточка товара: масштаб по предмету + размерные линии ширины и высоты.
  const pad = Math.max(W, H) * 0.16
  const vb = `${-pad * 1.6} ${-pad * 0.6} ${W + pad * 2.4} ${H + pad * 2}`
  const tick = pad * 0.18
  const font = Math.max(W, H) * 0.055
  const yDim = H + pad * 0.75
  const xDim = -pad * 0.75
  return (
    <svg className={`drawing drawing-detail ${className}`} viewBox={vb} role="img"
         aria-label={`${product.name}, ширина ${W}, высота ${H} сантиметров`}>
      <line x1={-pad} x2={W + pad * 0.6} y1={H} y2={H} className="drawing-floor" />
      {body}
      <g className="dimension">
        <line x1={0} x2={W} y1={yDim} y2={yDim} />
        <line x1={0} x2={0} y1={yDim - tick} y2={yDim + tick} />
        <line x1={W} x2={W} y1={yDim - tick} y2={yDim + tick} />
        <text x={W / 2} y={yDim + font * 1.25} fontSize={font} textAnchor="middle">{W} см</text>
        <line x1={xDim} x2={xDim} y1={0} y2={H} />
        <line x1={xDim - tick} x2={xDim + tick} y1={0} y2={0} />
        <line x1={xDim - tick} x2={xDim + tick} y1={H} y2={H} />
        <text x={xDim - font * 0.55} y={H / 2} fontSize={font} textAnchor="middle"
              transform={`rotate(-90 ${xDim - font * 0.55} ${H / 2})`}>{H} см</text>
      </g>
    </svg>
  )
}
