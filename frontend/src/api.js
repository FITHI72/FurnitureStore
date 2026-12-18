// Клиент API. Один и тот же код работает с Python- и Java-сервером:
// выбранный сервер задаёт префикс пути (/py или /java), Vite проксирует запросы.

export const BACKENDS = {
  py: { label: 'Python', note: 'процедурная реализация, порт 8000' },
  java: { label: 'Java', note: 'ООП-реализация, порт 8080' },
}

const read = (key, fallback) => {
  try {
    return localStorage.getItem(key) ?? fallback
  } catch {
    return fallback
  }
}
const write = (key, value) => {
  try {
    if (value == null) localStorage.removeItem(key)
    else localStorage.setItem(key, value)
  } catch {
    /* хранилище недоступно — работаем без запоминания */
  }
}

let backend = read('backend', 'py')
let token = read('token', null)

export const getBackend = () => backend
export const setBackend = (value) => {
  backend = value
  write('backend', value)
}
export const setToken = (value) => {
  token = value
  write('token', value)
}

export class ApiError extends Error {
  constructor(status, code, message) {
    super(message)
    this.status = status
    this.code = code
  }
}

export async function api(path, { method = 'GET', body } = {}) {
  let response
  try {
    response = await fetch(`/${backend}/api${path}`, {
      method,
      headers: {
        ...(body !== undefined ? { 'Content-Type': 'application/json' } : {}),
        ...(token ? { Authorization: `Bearer ${token}` } : {}),
      },
      body: body !== undefined ? JSON.stringify(body) : undefined,
    })
  } catch {
    throw new ApiError(0, 'NETWORK', `Сервер ${BACKENDS[backend].label} не отвечает. Проверьте, что он запущен.`)
  }
  const text = await response.text()
  let data = null
  try {
    data = text ? JSON.parse(text) : null
  } catch {
    data = null
  }
  if (!response.ok) {
    if (response.status >= 500 && !data?.error) {
      throw new ApiError(response.status, 'NETWORK',
        `Сервер ${BACKENDS[backend].label} не отвечает. Проверьте, что он запущен.`)
    }
    throw new ApiError(response.status, data?.error?.code ?? 'ERROR', data?.error?.message ?? 'Ошибка запроса')
  }
  return data
}

export const get = (path) => api(path)
export const post = (path, body) => api(path, { method: 'POST', body: body ?? {} })
export const put = (path, body) => api(path, { method: 'PUT', body })
