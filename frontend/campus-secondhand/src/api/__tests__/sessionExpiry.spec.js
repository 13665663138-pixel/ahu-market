import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { getProfile } from '../user'
import { getProductList, markAsSold } from '../product'
import { getUnreadCount, markAsRead, deleteMessage } from '../message'
import { getOrderList } from '../order'
import { logout } from '../auth'

describe('接口认证与退出', () => {
  let fetchMock
  let replace

  beforeEach(() => {
    localStorage.clear()
    sessionStorage.clear()
    localStorage.setItem('token', 'test-only-token')
    fetchMock = vi.fn()
    replace = vi.fn()
    vi.stubGlobal('fetch', fetchMock)
    vi.stubGlobal('window', { location: { pathname: '/profile', search: '', hash: '', replace } })
  })

  afterEach(() => {
    vi.unstubAllGlobals()
    localStorage.clear()
    sessionStorage.clear()
  })

  it.each([
    ['资料', getProfile],
    ['商品', getProductList],
    ['消息', getUnreadCount],
    ['订单', getOrderList],
  ])('%s接口的登录失效会清理缓存并跳转', async (_name, request) => {
    fetchMock.mockResolvedValue({ ok: true, status: 200, json: async () => ({ code: 401, message: '请重新登录' }) })
    await expect(request()).rejects.toThrow('请重新登录')
    expect(localStorage.getItem('token')).toBeNull()
    expect(replace).toHaveBeenCalledWith('/login?redirect=%2Fprofile')
  })

  it('订单服务返回纯文本401也会退出失效登录', async () => {
    fetchMock.mockResolvedValue({ ok: false, status: 401, json: async () => { throw new SyntaxError('not JSON') } })
    await expect(getOrderList()).rejects.toThrow('订单服务暂时不可用')
    expect(localStorage.getItem('token')).toBeNull()
    expect(replace).toHaveBeenCalledOnce()
  })

  it('权限不足保留登录并显示具体错误', async () => {
    fetchMock.mockResolvedValue({ ok: true, status: 200, json: async () => ({ code: 403, message: '只能修改自己的商品' }) })
    await expect(getProductList()).rejects.toThrow('只能修改自己的商品')
    expect(localStorage.getItem('token')).toBe('test-only-token')
    expect(replace).not.toHaveBeenCalled()
  })

  it('退出不依赖不存在的远程退出接口', async () => {
    sessionStorage.setItem('token', 'another-test-token')
    await logout()
    expect(localStorage.getItem('token')).toBeNull()
    expect(sessionStorage.getItem('token')).toBeNull()
    expect(fetchMock).not.toHaveBeenCalled()
  })

  it('消息已读、删除和商品售出地址与后端一致', async () => {
    fetchMock.mockResolvedValue({ ok: true, status: 200, json: async () => ({ code: 200 }) })
    await markAsRead(7)
    await deleteMessage(7)
    await markAsSold(10)
    expect(fetchMock).toHaveBeenCalledWith('/api/messages/read/7', expect.objectContaining({ method: 'PUT' }))
    expect(fetchMock).toHaveBeenCalledWith('/api/messages/delete/7', expect.objectContaining({ method: 'DELETE' }))
    expect(fetchMock).toHaveBeenCalledWith('/api/products/sold/10', expect.objectContaining({ method: 'PUT' }))
  })
})
