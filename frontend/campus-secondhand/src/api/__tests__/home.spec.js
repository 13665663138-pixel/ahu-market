import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import Home from '../../views/Home.vue'
import DashboardCard from '../../components/DashboardCard.vue'
import { getHomeSummary } from '../home'

const { get, push, startPolling, stopPolling, redirectToLogin } = vi.hoisted(() => ({
  get: vi.fn(), push: vi.fn(), startPolling: vi.fn(), stopPolling: vi.fn(), redirectToLogin: vi.fn(),
}))
vi.mock('../client', () => ({ default: { get } }))
vi.mock('../../utils/authSession', () => ({ clearSession: vi.fn(), redirectToLogin }))
vi.mock('vue-router', () => ({ useRouter: () => ({ push }) }))
vi.mock('../../stores/notification', () => ({ useNotificationStore: () => ({ unreadCount: 0, startPolling, stopPolling }) }))
vi.mock('../product', () => ({ getProductPage: vi.fn().mockResolvedValue({ code: 200, data: { items: [], total: 0 } }) }))
vi.mock('../auth', () => ({ logout: vi.fn() }))

const summary = { availableProducts: 23, tradingProducts: 2, completedOrders: 9,
  myAvailableProducts: 4, myOngoingOrders: 3, myCompletedOrders: 1, unreadMessages: 5 }

describe('首页真实统计', () => {
  let wrapper
  beforeEach(() => {
    vi.clearAllMocks()
    localStorage.clear()
    sessionStorage.clear()
    get.mockResolvedValue({ data: { code: 200, data: summary } })
  })
  afterEach(() => { wrapper?.unmount(); wrapper = undefined })
  const render = () => mount(Home, { global: { stubs: {
    RecentItems: true, Recommendations: true,
    'el-card': { template: '<div><slot /></div>' }, 'el-icon': { template: '<span><slot /></span>' },
  } } })

  it('使用临时登录凭证，并从当前API根路径请求统计', async () => {
    sessionStorage.setItem('token', 'temporary-token')
    expect(await getHomeSummary()).toEqual(summary)
    expect(get).toHaveBeenCalledWith('/api/home/summary', { headers: { Authorization: 'Bearer temporary-token' } })
  })

  it('统计返回结构异常时拒绝用缺失值或假零替代', async () => {
    get.mockResolvedValue({ data: { code: 200, data: { ...summary, unreadMessages: null } } })
    await expect(getHomeSummary()).rejects.toThrow('返回格式异常')
  })

  it('登录失效时清理会话并提示重新登录', async () => {
    get.mockResolvedValue({ data: { code: 401, message: '请重新登录' } })
    await expect(getHomeSummary()).rejects.toThrow('请重新登录')
    expect(redirectToLogin).toHaveBeenCalledOnce()
  })

  it('异步加载后标题和卡片都更新，移除示例活动', async () => {
    wrapper = render()
    expect(wrapper.findAll('.hero-stats .stat-value').map(w => w.text())).toEqual(['—', '—', '—'])
    await flushPromises()
    expect(wrapper.findAll('.hero-stats .stat-value').map(w => w.text())).toEqual(['23', '2', '9'])
    expect(wrapper.findAllComponents(DashboardCard).map(w => w.find('.value').text())).toEqual(['4', '3', '5', '1'])
    expect(wrapper.text()).toContain('暂无活动与公告')
    expect(wrapper.text()).not.toContain('积分')
    expect(wrapper.text()).not.toContain('活跃用户')
    await wrapper.findAllComponents(DashboardCard)[1].trigger('click')
    expect(push).toHaveBeenCalledWith('/profile?tab=orders')
  })

  it('加载失败明确显示占位及重试，重试成功显示真实零', async () => {
    get.mockRejectedValueOnce(new Error('offline')).mockResolvedValueOnce({ data: { code: 200,
      data: Object.fromEntries(Object.keys(summary).map(key => [key, 0])) } })
    wrapper = render()
    await flushPromises()
    expect(wrapper.text()).toContain('统计暂时无法加载')
    expect(wrapper.findAll('.hero-stats .stat-value').map(w => w.text())).toEqual(['—', '—', '—'])
    await wrapper.get('.summary-status button').trigger('click')
    await flushPromises()
    expect(wrapper.findAll('.hero-stats .stat-value').map(w => w.text())).toEqual(['0', '0', '0'])
    expect(wrapper.findAllComponents(DashboardCard).map(w => w.find('.value').text())).toEqual(['0', '0', '0', '0'])
  })
})
