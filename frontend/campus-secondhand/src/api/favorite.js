import client from './client'
import { redirectToLogin } from '../utils/authSession'
async function request(method, url, data) {
  const token = localStorage.getItem('token') || sessionStorage.getItem('token')
  try {
    const response = await client.request({ method, url, data, timeout: 10000,
      headers: { Authorization: token ? `Bearer ${token}` : '' } })
    if (response.data?.code === 401) redirectToLogin()
    if (response.data?.code !== 200) throw new Error(response.data?.message || '收藏操作未成功')
    return response.data.data
  } catch (e) { if (e.response?.status === 401) redirectToLogin(); throw new Error(e.message || '收藏请求失败') }
}
export const getMyFavorites = () => request('get', '/api/favorites/my')
export const addFavorite = productId => request('post', '/api/favorites', { productId })
export const deleteFavorite = id => request('delete', `/api/favorites/${id}`)
