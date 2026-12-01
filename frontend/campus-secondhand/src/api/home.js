import client from './client'
import { redirectToLogin } from '../utils/authSession'

const fields = ['availableProducts', 'tradingProducts', 'completedOrders', 'myAvailableProducts',
  'myOngoingOrders', 'myCompletedOrders', 'unreadMessages']

export async function getHomeSummary() {
  const token = localStorage.getItem('token') || sessionStorage.getItem('token')
  try {
    const { data } = await client.get('/api/home/summary', {
      headers: { Authorization: token ? `Bearer ${token}` : '' },
    })
    if (data?.code === 401) redirectToLogin()
    if (data?.code !== 200) throw new Error(data?.message || '首页统计暂时无法加载')
    if (!data.data || fields.some(field => !Number.isSafeInteger(data.data[field]) || data.data[field] < 0)) {
      throw new Error('首页统计返回格式异常')
    }
    return data.data
  } catch (error) {
    if (error.response?.status === 401) redirectToLogin()
    throw new Error(error.message || '首页统计暂时无法加载')
  }
}
