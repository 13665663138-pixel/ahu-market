import { beforeEach, describe, expect, it, vi } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import Products from '../../views/Products.vue'
const { getPage, query }=vi.hoisted(()=>({getPage:vi.fn(),query:{search:'needle',category:'books'}}))
vi.mock('../product',()=>({getProductPage:getPage}))
vi.mock('vue-router',()=>({useRouter:()=>({push:vi.fn()}),useRoute:()=>({query,fullPath:'/products?search=needle&category=books'})}))
vi.mock('../../utils/authSession',()=>({clearSession:vi.fn()}))
describe('商品分页与搜索',()=>{
  beforeEach(()=>{vi.clearAllMocks();localStorage.clear();getPage.mockResolvedValue({code:200,data:{items:[{id:1,title:'Test book',price:5,category:'books',condition:'good',status:0}],total:13}})})
  it('将搜索与分类交给服务器，并可请求下一页',async()=>{
    const w=mount(Products);await flushPromises()
    expect(getPage).toHaveBeenCalledWith(expect.objectContaining({page:1,pageSize:12,keyword:'needle',category:'books'}))
    expect(w.findAll('.product-card')).toHaveLength(1);expect(w.text()).toContain('📚 教材书籍');expect(w.text()).toContain('良好')
    await w.findAll('.product-pagination button')[1].trigger('click');await flushPromises()
    expect(getPage).toHaveBeenLastCalledWith(expect.objectContaining({page:2}));w.unmount()
  })
  it('请求失败显示错误，不伪装成空列表',async()=>{
    getPage.mockRejectedValue(new Error('服务器不可用'))
    const w=mount(Products);await flushPromises();expect(w.text()).toContain('服务器不可用')
    expect(w.find('.empty-container').exists()).toBe(false);w.unmount()
  })
})
