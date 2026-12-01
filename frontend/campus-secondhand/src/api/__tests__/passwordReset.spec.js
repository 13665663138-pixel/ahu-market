import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import ElementPlus, { ElMessage } from 'element-plus'
import SetNewPassword from '../../views/SetNewPassword.vue'
import ResetPassword from '../../views/ResetPassword.vue'
import { forgotPassword, resetPassword } from '../auth'

const { replace } = vi.hoisted(() => ({ replace: vi.fn() }))
vi.mock('vue-router', async (original) => ({ ...(await original()), useRouter: () => ({ replace }) }))

describe('找回密码流程', () => {
  let wrapper
  beforeEach(() => {
    vi.clearAllMocks()
    vi.spyOn(ElMessage, 'success').mockImplementation(() => {})
    vi.spyOn(ElMessage, 'error').mockImplementation(() => {})
    localStorage.clear()
    sessionStorage.clear()
    window.history.replaceState({}, '', '/reset-password#token=header.payload.signature')
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue({ ok: true, json: async () => ({ code: 200, data: null }) }))
  })
  afterEach(() => {
    wrapper?.unmount()
    wrapper = undefined
    vi.unstubAllGlobals()
    vi.restoreAllMocks()
    window.history.replaceState({}, '', '/')
  })
  const render = (component = SetNewPassword) => mount(component, {
    global: { plugins: [ElementPlus], stubs: { RouterLink: true } },
  })

  it('发送重置邮件使用注册邮箱，保留服务器统一提示', async () => {
    fetch.mockResolvedValue({ ok: true, json: async () => ({ code: 200, data: { message: '如果邮箱已注册，将发送邮件' } }) })
    expect((await forgotPassword({ email: 'student@example.invalid' })).message).toContain('如果邮箱已注册')
    const [url, options] = fetch.mock.calls[0]
    expect(url).toBe('/api/auth/forgot-password')
    expect(options.body.get('email')).toBe('student@example.invalid')
  })

  it('修改密码将链接凭证和两次密码放入请求体', async () => {
    await resetPassword({ token: 'header.payload.signature', password: 'new-pass', confirmPassword: 'new-pass' })
    expect(fetch.mock.calls[0][0]).toBe('/api/auth/reset-password')
    expect(JSON.parse(fetch.mock.calls[0][1].body)).toEqual({
      token: 'header.payload.signature', password: 'new-pass', confirmPassword: 'new-pass',
    })
  })

  it.each([null, '<html>代理失败</html>', { message: 'not-an-api-response' }])('异常响应不能显示成发送成功：%s', async (data) => {
    fetch.mockResolvedValue({ ok: true, json: async () => data })
    await expect(forgotPassword({ email: 'student@example.invalid' })).rejects.toThrow('返回格式异常')
  })

  it('业务错误保留链接过期提示', async () => {
    fetch.mockResolvedValue({ ok: true, json: async () => ({ code: 400, message: '链接已过期' }) })
    await expect(resetPassword({ token: 'expired', password: 'new-pass', confirmPassword: 'new-pass' }))
      .rejects.toThrow('链接已过期')
  })

  it('链接凭证从地址栏移除，也不会写入浏览器存储', async () => {
    wrapper = render()
    await flushPromises()
    expect(replace).toHaveBeenCalledWith('/reset-password')
    expect(localStorage.length).toBe(0)
    expect(sessionStorage.length).toBe(0)
    expect(wrapper.findAll('input')).toHaveLength(2)
  })

  it('缺失链接时不显示改密表单，也不发送请求', async () => {
    window.history.replaceState({}, '', '/reset-password')
    wrapper = render()
    await flushPromises()
    expect(wrapper.text()).toContain('链接缺失或格式不正确')
    expect(wrapper.find('form').exists()).toBe(false)
    expect(fetch).not.toHaveBeenCalled()
  })

  it('两次密码不一致时不会请求后端', async () => {
    wrapper = render()
    await flushPromises()
    await wrapper.findAll('input')[0].setValue('new-password')
    await wrapper.findAll('input')[1].setValue('different')
    await wrapper.get('form').trigger('submit')
    await flushPromises()
    expect(wrapper.findAll('.el-form-item.is-error')).toHaveLength(1)
    expect(fetch).not.toHaveBeenCalled()
  })

  it('成功改密清理旧登录并返回登录页，保留草稿', async () => {
    localStorage.setItem('token', 'old-session')
    sessionStorage.setItem('token', 'another-old-session')
    localStorage.setItem('product_drafts', 'keep-draft')
    wrapper = render()
    await flushPromises()
    await wrapper.findAll('input')[0].setValue('new-password')
    await wrapper.findAll('input')[1].setValue('new-password')
    await wrapper.get('form').trigger('submit')
    await flushPromises()
    expect(fetch).toHaveBeenCalledTimes(1)
    expect(localStorage.getItem('token')).toBeNull()
    expect(sessionStorage.getItem('token')).toBeNull()
    expect(localStorage.getItem('product_drafts')).toBe('keep-draft')
    expect(replace).toHaveBeenCalledWith('/login')
  })

  it('请求失败保留表单并显示后端真实错误', async () => {
    fetch.mockResolvedValue({ ok: true, json: async () => ({ code: 400, message: '链接已过期，请重新申请' }) })
    wrapper = render()
    await flushPromises()
    await wrapper.findAll('input')[0].setValue('new-password')
    await wrapper.findAll('input')[1].setValue('new-password')
    await wrapper.get('form').trigger('submit')
    await flushPromises()
    expect(ElMessage.error).toHaveBeenCalledWith('链接已过期，请重新申请')
    expect(replace).not.toHaveBeenCalledWith('/login')
    expect(wrapper.find('form').exists()).toBe(true)
  })

  it('发送邮件页面校验邮箱，未配置邮件时不会提示成功', async () => {
    fetch.mockResolvedValue({ ok: true, json: async () => ({ code: 503, message: '找回密码邮件尚未启用' }) })
    wrapper = render(ResetPassword)
    await flushPromises()
    await wrapper.get('input').setValue('bad-email')
    await wrapper.get('.submit-btn').trigger('click')
    await flushPromises()
    expect(fetch).not.toHaveBeenCalled()
    await wrapper.get('input').setValue('student@example.invalid')
    await wrapper.get('.submit-btn').trigger('click')
    await flushPromises()
    expect(ElMessage.error).toHaveBeenCalledWith('找回密码邮件尚未启用')
    expect(ElMessage.success).not.toHaveBeenCalled()
  })
})
