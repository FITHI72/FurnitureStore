// Общие хуки: загрузка данных с сервера и показ уведомлений.
import { createContext, useCallback, useContext, useEffect, useState } from 'react'

export function useLoad(loader, deps) {
  const [version, setVersion] = useState(0)
  const key = JSON.stringify([...deps, version])
  // результат запоминается вместе с ключом запроса: пока ключ не совпал, идёт загрузка
  const [state, setState] = useState({ key: null, data: null, error: null })
  useEffect(() => {
    let alive = true
    loader()
      .then((data) => alive && setState({ key, data, error: null }))
      .catch((error) => alive && setState({ key, data: null, error }))
    return () => {
      alive = false
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [key])
  const reload = useCallback(() => setVersion((v) => v + 1), [])
  const loading = state.key !== key
  return { data: state.data, error: loading ? null : state.error, loading, reload }
}

export const ToastContext = createContext(() => {})

export const useToast = () => useContext(ToastContext)
