const sessionKeys = ['token', 'user', 'username', 'avatar', 'bio', 'location']

export function clearSession() {
  for (const storage of [localStorage, sessionStorage]) {
    for (const key of sessionKeys) storage.removeItem(key)
  }
  sessionStorage.removeItem('justLoggedIn')
}

export function saveSession(token, user, remember = false) {
  clearSession()
  const storage = remember ? localStorage : sessionStorage
  storage.setItem('token', token)
  storage.setItem('user', JSON.stringify(user))
}

function readTokenPayload(token) {
  try {
    const parts = token.split('.')
    if (parts.length !== 3) return null
    const payload = JSON.parse(atob(parts[1].replace(/-/g, '+').replace(/_/g, '/')))
    if (payload.iss !== 'ahu-market' || typeof payload.exp !== 'number'
      || !Number.isFinite(payload.exp) || payload.exp * 1000 <= Date.now()
      || typeof payload.sub !== 'string' || !/^[1-9]\d*$/.test(payload.sub)) return null
    return payload
  } catch {
    return null
  }
}

export function readSession() {
  for (const storage of [localStorage, sessionStorage]) {
    const token = storage.getItem('token')
    if (!token) continue
    try {
      const user = JSON.parse(storage.getItem('user') || 'null')
      const payload = readTokenPayload(token)
      // 页面用到期时间决定是否跳转，账号身份和权限仍由后端验证。
      if (payload && user && typeof user === 'object' && !Array.isArray(user)
        && String(user.id) === payload.sub) {
        return { token, user, storage }
      }
    } catch { /* 损坏的浏览器缓存按退出状态处理。 */ }
    storage.removeItem('token')
    storage.removeItem('user')
  }
  return null
}

export function updateSessionUser(profile) {
  const session = readSession()
  if (session) {
    session.storage.setItem('user', JSON.stringify({ ...session.user, ...profile }))
  }
}

export function redirectToLogin() {
  clearSession()
  if (window.location.pathname !== '/login') {
    const current = window.location.pathname + window.location.search + window.location.hash
    window.location.replace('/login?redirect=' + encodeURIComponent(current))
  }
}
