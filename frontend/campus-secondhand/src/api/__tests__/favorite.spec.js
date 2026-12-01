import { beforeEach, describe, expect, it, vi } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import ProductDetail from '../../views/ProductDetail.vue'
const { request, getProductDetail, getMyFavorites } = vi.hoisted(()=>({request:vi.fn(),getProductDetail:vi.fn(),getMyFavorites:vi.fn()}))
vi.mock('../client',()=>({default:{request}}))
vi.mock('../product',()=>({getProductDetail}))
vi.mock('../user',()=>({getProfile:vi.fn(),getUserById:vi.fn().mockResolvedValue({code:200,data:{username:'seller'}})}))
vi.mock('../order',()=>({createOrder:vi.fn()}))
vi.mock('vue-router',()=>({useRouter:()=>({push:vi.fn(),back:vi.fn()}),useRoute:()=>({params:{id:'10'}})}))
describe('详情页收藏持久化',()=>{
  beforeEach(()=>{vi.clearAllMocks();localStorage.clear();sessionStorage.clear();getProductDetail.mockResolvedValue({code:200,data:{id:10,userId:2,title:'Book',price:10,status:0}})})
  const render=()=>mount(ProductDetail,{global:{stubs:{ProductReportForm:true,RouterLink:true}}})
  it('从服务器加载收藏状态，取消收藏请求成功后才改变按钮',async()=>{
    request.mockResolvedValueOnce({data:{code:200,data:[{id:7,productId:10}]}}).mockResolvedValueOnce({data:{code:200,data:null}})
    const w=render();await flushPromises();expect(w.get('.favorite').text()).toBe('已收藏')
    await w.get('.favorite').trigger('click');await flushPromises()
    expect(request.mock.calls[1][0]).toMatchObject({method:'delete',url:'/api/favorites/7'})
    expect(w.get('.favorite').text()).toBe('收藏');w.unmount()
  })
  it('保存失败保留未收藏状态，并显示错误',async()=>{
    request.mockResolvedValueOnce({data:{code:200,data:[]}}).mockResolvedValueOnce({data:{code:500,message:'保存失败'}})
    const w=render();await flushPromises();await w.get('.favorite').trigger('click');await flushPromises()
    expect(w.get('.favorite').text()).toBe('收藏');expect(w.text()).toContain('保存失败');w.unmount()
  })
})
