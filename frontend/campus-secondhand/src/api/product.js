import { redirectToLogin } from '../utils/authSession'
import { API_BASE } from './base'
const BASE = API_BASE

async function request(path, options = {}) {
  const token = localStorage.getItem('token') || sessionStorage.getItem('token')
  try {
    const res = await fetch(`${BASE}${path}`, {
      headers: { 
        'Content-Type': 'application/json',
        'Authorization': token ? `Bearer ${token}` : ''
      },
      ...options,
    })
    const data = await res.json().catch(() => ({ message: '服务器返回非JSON' }))
    if (res.status === 401 || data?.code === 401) redirectToLogin()
    if (!res.ok) {
      const err = new Error(data?.message || `HTTP ${res.status}`)
      err.response = data
      throw err
    }
    if (data && typeof data.code === 'number' && data.code !== 200) {
      const err = new Error(data.message || '请求未成功')
      err.response = data
      throw err
    }
    return data
  } catch (e) {
    if (e.response) throw e
    const err = new Error('网络连接失败，请检查后端是否启动')
    err.cause = e
    throw err
  }
}

export async function getProductList() {
  return await request('/products/list')
}

export async function getProductPage(params = {}) {
  const query = new URLSearchParams(Object.entries(params).filter(([, value]) => value !== undefined && value !== null && value !== ''))
  return await request(`/products/page?${query}`)
}

export async function getMyProducts() {
  return await request('/products/my')
}

export async function getProductsByCategory(category) {
  return await request(`/products/category/${encodeURIComponent(category)}`)
}

export async function searchProducts(keyword) {
  return await request(`/products/search?keyword=${encodeURIComponent(keyword)}`)
}

export async function getProductDetail(id) {
  return await request(`/products/${id}`)
}

export async function createProduct(params) {
  return await request('/products/create', {
    method: 'POST',
    body: JSON.stringify(params)
  })
}

export async function updateProduct(id, params) {
  return await request(`/products/${id}`, {
    method: 'PUT',
    body: JSON.stringify(params)
  })
}

export async function deleteProduct(id) {
  return await request(`/products/delete/${id}`, {
    method: 'DELETE'
  })
}

export async function markAsSold(id) {
  return await request(`/products/sold/${id}`, {
    method: 'PUT'
  })
}

export default { 
  getProductList, 
  getMyProducts, 
  getProductsByCategory, 
  searchProducts, 
  getProductDetail,
  createProduct,
  updateProduct,
  deleteProduct,
  markAsSold
}
