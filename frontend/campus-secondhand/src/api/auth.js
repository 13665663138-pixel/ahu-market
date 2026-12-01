import { clearSession } from '../utils/authSession'
import { API_BASE } from './base'
const BASE = `${API_BASE}/auth`

async function request(path, options = {}) {
  try {
    const res = await fetch(`${BASE}${path}`, {
      headers: { 'Content-Type': 'application/json' },
      ...options,
    })
    const data = await res.json().catch(() => ({ message: '服务器返回非JSON' }))
    if (!res.ok) {
      const err = new Error(data?.message || `HTTP ${res.status}`)
      err.response = data
      throw err
    }

    if (!data || typeof data.code !== 'number') {
      const err = new Error('服务器返回格式异常，请检查后端连接')
      err.response = { message: err.message }
      throw err
    }

    if (data && typeof data.code === 'number') {
      if (data.code !== 200) {
        const err = new Error(data.message || '请求未成功')
        err.response = data
        throw err
      } else {
        // 后端返回的结构是 { code: 200, message: '成功', data: {...} }
        // 所以直接返回data.data部分
        return data.data
      }
    }

    return data
  } catch (e) {
    if (e.response) throw e
    const err = new Error('网络连接失败，请检查后端是否启动')
    err.cause = e
    throw err
  }
}

export async function login({ username, password }) {
  return await request('/login', { method: 'POST', body: JSON.stringify({ username, password }) })
}

export async function register({ username, email, password, confirmPassword }) {
  return await request('/register', { method: 'POST', body: JSON.stringify({ username, email, password, confirmPassword }) })
}

export async function forgotPassword({ email }) {
  const body = new URLSearchParams()
  body.append('email', email)
  return await request('/forgot-password', { method: 'POST', headers: { 'Content-Type': 'application/x-www-form-urlencoded' }, body })
}

export async function resetPassword({ token, password, confirmPassword }) {
  return await request('/reset-password', {
    method: 'POST', body: JSON.stringify({ token, password, confirmPassword }),
  })
}

export async function logout() {
  clearSession()
}

export default { login, register, forgotPassword, resetPassword, logout }
