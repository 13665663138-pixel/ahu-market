import { redirectToLogin } from '../utils/authSession'
import { API_BASE } from './base'
const BASE = API_BASE

async function request(path, options = {}) {
  const token = localStorage.getItem('token') || sessionStorage.getItem('token')
  if (!token) throw new Error('请先登录')

  let res
  try {
    res = await fetch(`${BASE}${path}`, {
      ...options,
      headers: {
        'Content-Type': 'application/json',
        ...options.headers,
        Authorization: `Bearer ${token}`,
      },
    })
  } catch (cause) {
    throw new Error('网络连接失败，请检查后端是否启动', { cause })
  }

  let data
  try {
    data = await res.json()
  } catch {
    if (res.status === 401) redirectToLogin()
    throw new Error('订单服务暂时不可用，请稍后重试')
  }
  if (res.status === 401 || data?.code === 401) redirectToLogin()
  if (!res.ok || !data || data.code !== 200) {
    throw new Error(data?.message || `订单操作失败（HTTP ${res.status}）`)
  }
  return data
}

export function getOrderList() {
  return request('/orders/my')
}

export function confirmOrder(orderId) {
  return request(`/orders/${orderId}/confirm`, { method: 'PUT' })
}

export function deliverOrder(orderId) {
  return request(`/orders/${orderId}/deliver`, { method: 'PUT' })
}

export function cancelOrder(orderId) {
  return request(`/orders/${orderId}/cancel`, { method: 'PUT' })
}

export function createOrder(productId) {
  return request('/orders', {
    method: 'POST',
    body: JSON.stringify({ productId }),
  })
}
