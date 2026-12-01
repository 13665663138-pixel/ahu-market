import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { clearSession, readSession, redirectToLogin, saveSession, updateSessionUser } from '../authSession'

function token({ sub = '7', iss = 'ahu-market', exp = Date.now() / 1000 + 3600 } = {}) {
  return btoa('{"alg":"HS512"}') + '.' + btoa(JSON.stringify({ sub, iss, exp })) + '.test-only-signature'
}

describe('浏览器登录状态', () => {
  const user = { id: 7, username: 'student', role: 0 }

  beforeEach(() => {
    localStorage.clear()
    sessionStorage.clear()
  })

  afterEach(() => {
    vi.unstubAllGlobals()
    localStorage.clear()
    sessionStorage.clear()
  })

  it('记住我使用长期存储', () => {
    const jwt = token()
    saveSession(jwt, user, true)
    expect(localStorage.getItem('token')).toBe(jwt)
    expect(sessionStorage.getItem('token')).toBeNull()
    expect(readSession()?.user.username).toBe('student')
  })

  it('临时登录清除旧的长期登录，避免登录错账号', () => {
    saveSession(token({ sub: '9' }), { id: 9 }, true)
    const jwt = token()
    saveSession(jwt, user, false)
    expect(localStorage.getItem('token')).toBeNull()
    expect(sessionStorage.getItem('token')).toBe(jwt)
    expect(readSession()?.user.id).toBe(7)
  })

  it('退出同时清理两种存储的登录信息，并保留草稿', () => {
    saveSession(token(), user, true)
    sessionStorage.setItem('token', token())
    localStorage.setItem('username', 'student')
    localStorage.setItem('product_drafts', '[{"title":"Draft"}]')
    clearSession()
    expect(localStorage.getItem('token')).toBeNull()
    expect(sessionStorage.getItem('token')).toBeNull()
    expect(localStorage.getItem('user')).toBeNull()
    expect(localStorage.getItem('username')).toBeNull()
    expect(localStorage.getItem('product_drafts')).toContain('Draft')
  })

  it('过期凭证清理后返回未登录', () => {
    saveSession(token({ exp: Date.now() / 1000 - 1 }), user)
    expect(readSession()).toBeNull()
    expect(sessionStorage.getItem('token')).toBeNull()
  })

  it('损坏的用户缓存不会导致路由崩溃', () => {
    localStorage.setItem('token', token())
    localStorage.setItem('user', '{broken')
    expect(() => readSession()).not.toThrow()
    expect(readSession()).toBeNull()
  })

  it('旧版本凭证需要重新登录', () => {
    saveSession(token({ iss: 'other-app' }), user, true)
    expect(readSession()).toBeNull()
  })

  it('凭证和账号缓存不匹配时拒绝沿用登录状态', () => {
    saveSession(token({ sub: '9' }), user, true)
    expect(readSession()).toBeNull()
  })

  it('无效的长期缓存不遮住有效的临时登录', () => {
    sessionStorage.setItem('token', token())
    sessionStorage.setItem('user', JSON.stringify(user))
    localStorage.setItem('token', 'invalid')
    localStorage.setItem('user', '{}')
    expect(readSession()?.user.id).toBe(7)
    expect(localStorage.getItem('token')).toBeNull()
  })

  it('改用户名更新账号缓存并保持原凭证', () => {
    const jwt = token()
    saveSession(jwt, user, false)
    updateSessionUser({ username: 'new-name' })
    expect(readSession()?.user.username).toBe('new-name')
    expect(sessionStorage.getItem('token')).toBe(jwt)
  })

  it('服务器拒绝登录凭证时清理登录并返回登录页', () => {
    saveSession(token(), user, true)
    const replace = vi.fn()
    vi.stubGlobal('window', { location: { pathname: '/profile', search: '?tab=orders', hash: '', replace } })
    redirectToLogin()
    expect(readSession()).toBeNull()
    expect(replace).toHaveBeenCalledWith('/login?redirect=%2Fprofile%3Ftab%3Dorders')
  })
})
