import { beforeEach, afterEach, describe, expect, it, vi } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import { reactive } from 'vue'
import PostProduct from '../../views/PostProduct.vue'
const mocks=vi.hoisted(()=>({create:vi.fn(),update:vi.fn(),detail:vi.fn(),query:{id:'10'},push:vi.fn()}))
vi.mock('../product',()=>({createProduct:mocks.create,updateProduct:mocks.update,getProductDetail:mocks.detail}))
vi.mock('vue-router',()=>({useRouter:()=>({push:mocks.push}),useRoute:()=>({query:mocks.query})}))
vi.mock('../../utils/authSession',()=>({clearSession:vi.fn(),readSession:()=>({user:{id:1}})}))
describe('编辑商品与发布分开',()=>{
  let wrapper
  beforeEach(()=>{vi.clearAllMocks();localStorage.clear();mocks.query=reactive({id:'10'});mocks.detail.mockResolvedValue({code:200,data:{id:10,userId:1,title:'Old book',description:'Description',category:'books',condition:'good',price:10,images:'["/sample/a.png"]',status:0}});mocks.update.mockResolvedValue({code:200,data:{id:10}})})
  afterEach(()=>wrapper?.unmount())
  const render=()=>mount(PostProduct,{global:{stubs:{RouterLink:true}}})
  it('读取原商品并调用修改接口，保留图片，不重复创建',async()=>{
    wrapper=render();await flushPromises();expect(wrapper.text()).toContain('编辑商品')
    expect(wrapper.get('input[type=text]').element.value).toBe('Old book')
    await wrapper.get('input[type=text]').setValue('Updated book');await wrapper.get('form').trigger('submit');await flushPromises()
    expect(mocks.update).toHaveBeenCalledWith(10,expect.objectContaining({title:'Updated book',images:'["/sample/a.png"]'}))
    expect(mocks.create).not.toHaveBeenCalled();expect(wrapper.text()).toContain('保存成功')
  })
  it('不属于当前用户的商品不能进入编辑，也不能退回新发布',async()=>{
    mocks.detail.mockResolvedValue({code:200,data:{id:10,userId:2,title:'Other book'}})
    wrapper=render();await flushPromises();expect(wrapper.text()).toContain('只能编辑自己发布的商品')
    expect(wrapper.find('form').exists()).toBe(false);expect(mocks.create).not.toHaveBeenCalled()
  })
  it('无效编号不能误触发创建商品',async()=>{
    mocks.query.id='invalid';wrapper=render();await flushPromises()
    expect(wrapper.text()).toContain('商品编号无效');expect(mocks.create).not.toHaveBeenCalled();expect(mocks.detail).not.toHaveBeenCalled()
  })
  it('从编辑切换到新发布时清空原商品，避免重复发布旧内容',async()=>{
    wrapper=render();await flushPromises()
    expect(wrapper.get('select').element.value).toBe('books')
    delete mocks.query.id;await flushPromises()
    expect(wrapper.text()).toContain('发布闲置');expect(wrapper.get('input[type=text]').element.value).toBe('')
    expect(mocks.create).not.toHaveBeenCalled();expect(mocks.update).not.toHaveBeenCalled()
  })
})
