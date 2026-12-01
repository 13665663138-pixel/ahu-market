import client from './client'
import { redirectToLogin } from '../utils/authSession'
async function request(method, url, data, params) {
  const token = localStorage.getItem('token') || sessionStorage.getItem('token')
  try {
    const response = await client.request({ method, url, data, params, timeout: 10000,
      headers: { Authorization: token ? `Bearer ${token}` : '' } })
    if (response.data?.code === 401) redirectToLogin()
    if (response.data?.code !== 200) throw new Error(response.data?.message || '举报请求未成功')
    return response.data.data
  } catch (error) {
    if (error.response?.status === 401) redirectToLogin()
    throw new Error(error.message || '网络请求失败，请稍后重试')
  }
}
export const submitReport = (productId, reason, details) => request('post', `/api/products/${productId}/reports`, { reason, details })
export const getMyReports = (page = 1) => request('get', '/api/reports/my', undefined, { page, pageSize: 10 })
export const getAdminReports = (page = 1, status) => request('get', '/api/admin/reports', undefined, { page, pageSize: 10, status })
export const reviewReport = (id, action, note) => request('put', `/api/admin/reports/${id}`, { action, note })
