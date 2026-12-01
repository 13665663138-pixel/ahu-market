import { beforeEach, describe, expect, it, vi } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import ProductReportForm from '../../components/ProductReportForm.vue'
import Reports from '../../views/Reports.vue'
import { getMyReports } from '../report'
const { request, redirectToLogin } = vi.hoisted(() => ({ request: vi.fn(), redirectToLogin: vi.fn() }))
vi.mock('../client', () => ({ default: { request } }))
vi.mock('../../utils/authSession', () => ({ redirectToLogin }))
describe('举报界面与权限错误', () => {
  beforeEach(() => { vi.clearAllMocks(); localStorage.clear(); sessionStorage.clear() })
  it('表单只提交商品与说明，不接受举报人身份输入', async () => {
    request.mockResolvedValue({ data: { code: 200, data: { id: 7 } } })
    const w=mount(ProductReportForm,{props:{productId:10},global:{stubs:{RouterLink:true}}})
    await w.get('button').trigger('click'); await w.get('textarea').setValue('This listing is misleading')
    await w.get('form').trigger('submit'); await flushPromises()
    expect(request.mock.calls[0][0].data).toEqual({reason:'misleading',details:'This listing is misleading'})
    expect(w.text()).toContain('举报已提交'); w.unmount()
  })
  it('后端失败不显示提交成功，并保留说明以供重试', async () => {
    request.mockResolvedValue({data:{code:503,message:'举报功能尚未启用'}})
    const w=mount(ProductReportForm,{props:{productId:10},global:{stubs:{RouterLink:true}}})
    await w.get('button').trigger('click'); await w.get('textarea').setValue('Detailed report')
    await w.get('form').trigger('submit');await flushPromises()
    expect(w.text()).toContain('举报功能尚未启用');expect(w.text()).not.toContain('举报已提交')
    expect(w.get('textarea').element.value).toBe('Detailed report');w.unmount()
  })
  it('普通用户页面只请求自己的记录，并将不可信内容作为文本显示',async()=>{
    request.mockResolvedValue({data:{code:200,data:{items:[{id:1,productTitle:'Book',status:0,details:'<img src=x onerror=alert(1)>'}],total:1}}})
    const w=mount(Reports,{global:{stubs:{RouterLink:true}}});await flushPromises()
    expect(request.mock.calls[0][0].url).toBe('/api/reports/my');expect(w.find('img').exists()).toBe(false)
    expect(w.text()).toContain('<img');expect(w.text()).not.toContain('确认处理');w.unmount()
  })
  it('登录过期调用统一登录清理',async()=>{
    request.mockResolvedValue({data:{code:401,message:'请重新登录'}})
    await expect(getMyReports()).rejects.toThrow('请重新登录');expect(redirectToLogin).toHaveBeenCalledOnce()
  })
})
