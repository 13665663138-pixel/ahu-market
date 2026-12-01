import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { cancelOrder, confirmOrder, createOrder, deliverOrder, getOrderList } from '../order'

describe('订单接口真实反馈', () => {
  let fetchMock

  beforeEach(() => {
    localStorage.clear()
    sessionStorage.clear()
    localStorage.setItem('token', 'test-only-token')
    fetchMock = vi.fn()
    vi.stubGlobal('fetch', fetchMock)
  })

  afterEach(() => {
    vi.unstubAllGlobals()
    localStorage.clear()
    sessionStorage.clear()
  })

  it('未登录时拒绝请求，不返回模拟订单', async () => {
    localStorage.clear()
    await expect(getOrderList()).rejects.toThrow('请先登录')
    expect(fetchMock).not.toHaveBeenCalled()
  })

  it('网络错误保留失败状态', async () => {
    fetchMock.mockRejectedValue(new TypeError('Failed to fetch'))
    await expect(getOrderList()).rejects.toThrow('网络连接失败')
  })

  it('后端业务错误显示原始原因', async () => {
    fetchMock.mockResolvedValue({ ok: true, json: async () => ({ code: 403, message: '无权操作此订单' }) })
    await expect(cancelOrder(7)).rejects.toThrow('无权操作此订单')
  })

  it('取消和确认失败都不能返回成功', async () => {
    fetchMock.mockResolvedValue({ ok: false, status: 500, json: async () => ({ message: '服务器内部错误' }) })
    await expect(cancelOrder(7)).rejects.toThrow('服务器内部错误')
    await expect(confirmOrder(7)).rejects.toThrow('服务器内部错误')
  })

  it('纯文本和空响应给出服务不可用提示', async () => {
    fetchMock.mockResolvedValue({ ok: false, json: async () => { throw new SyntaxError('invalid JSON') } })
    await expect(getOrderList()).rejects.toThrow('订单服务暂时不可用')
    fetchMock.mockResolvedValue({ ok: true, status: 200, json: async () => null })
    await expect(getOrderList()).rejects.toThrow('订单操作失败')
  })

  it('只返回后端给出的真实订单列表', async () => {
    const response = { code: 200, data: [] }
    fetchMock.mockResolvedValue({ ok: true, json: async () => response })
    await expect(getOrderList()).resolves.toEqual(response)
    expect(fetchMock).toHaveBeenCalledWith('/api/orders/my', expect.objectContaining({
      headers: expect.objectContaining({ Authorization: 'Bearer test-only-token' }),
    }))
  })

  it('创建订单只提交商品ID', async () => {
    fetchMock.mockResolvedValue({ ok: true, json: async () => ({ code: 200, data: { id: 7 } }) })
    await createOrder(10)
    expect(fetchMock).toHaveBeenCalledWith('/api/orders', expect.objectContaining({
      method: 'POST', body: JSON.stringify({ productId: 10 }),
    }))
  })

  it('交付与收货使用对应接口', async () => {
    fetchMock.mockResolvedValue({ ok: true, json: async () => ({ code: 200 }) })
    await deliverOrder(7)
    await confirmOrder(7)
    expect(fetchMock).toHaveBeenCalledWith('/api/orders/7/deliver', expect.objectContaining({ method: 'PUT' }))
    expect(fetchMock).toHaveBeenCalledWith('/api/orders/7/confirm', expect.objectContaining({ method: 'PUT' }))
  })
})
