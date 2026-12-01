import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import Messages from '../../views/Messages.vue'
const mocks=vi.hoisted(()=>({ received:vi.fn(),sent:vi.fn(),conversation:vi.fn(),unread:vi.fn(),send:vi.fn(),read:vi.fn(),getUser:vi.fn(),query:{},setUnread:vi.fn() }))
vi.mock('vue-router',()=>({useRouter:()=>({push:vi.fn()}),useRoute:()=>({query:mocks.query})}))
vi.mock('../../utils/authSession',()=>({clearSession:vi.fn(),readSession:()=>({user:{id:1}})}))
vi.mock('../../stores/notification',()=>({useNotificationStore:()=>({setUnreadCount:mocks.setUnread})}))
vi.mock('../user',()=>({getUserById:mocks.getUser}))
vi.mock('../message',()=>({getReceivedMessages:mocks.received,getSentMessages:mocks.sent,getConversation:mocks.conversation,getUnreadCount:mocks.unread,sendMessage:mocks.send,markAsRead:mocks.read}))
describe('消息会话流程',()=>{
  let wrapper
  beforeEach(()=>{
    vi.clearAllMocks();delete mocks.query.sellerId
    mocks.received.mockResolvedValue({code:200,data:[]});mocks.sent.mockResolvedValue({code:200,data:[]})
    mocks.unread.mockResolvedValue({code:200,data:{count:0}});mocks.conversation.mockResolvedValue({code:200,data:[]})
    mocks.getUser.mockResolvedValue({code:200,data:{id:2,username:'seller'}})
    mocks.read.mockResolvedValue({code:200});mocks.send.mockResolvedValue({code:200,data:{id:7,senderId:1,receiverId:2,content:'Hello',createdTime:'2026-11-26T12:00:00'}})
  })
  afterEach(()=>wrapper?.unmount())
  it('第一次联系卖家可创建空会话并发送，重复点击只发送一次',async()=>{
    mocks.query.sellerId='2';wrapper=mount(Messages);await flushPromises()
    expect(wrapper.find('.chat-username').text()).toBe('seller')
    await wrapper.get('input[placeholder="输入消息..."]').setValue('Hello')
    await wrapper.get('.send-btn').trigger('click');await wrapper.get('.send-btn').trigger('click');await flushPromises()
    expect(mocks.send).toHaveBeenCalledTimes(1);expect(mocks.send).toHaveBeenCalledWith({receiverId:2,content:'Hello'})
    expect(wrapper.find('.message.sent').text()).toContain('Hello');expect(wrapper.text()).not.toContain('在线')
  })
  it('只发过消息的联系人会显示在已发送页，不依赖收件箱',async()=>{
    mocks.sent.mockResolvedValue({code:200,data:[{id:7,senderId:1,receiverId:2,receiver:{username:'seller'},content:'Earlier message',createdTime:'2026-11-26T12:00:00'}]})
    wrapper=mount(Messages);await flushPromises();await wrapper.findAll('.tab-btn')[1].trigger('click')
    expect(wrapper.find('.conversation-item').text()).toContain('seller')
  })
  it('发送失败保留输入，不生成虚假消息',async()=>{
    mocks.query.sellerId='2';mocks.send.mockRejectedValue(new Error('发送失败'))
    wrapper=mount(Messages);await flushPromises();await wrapper.get('input[placeholder="输入消息..."]').setValue('Hello')
    await wrapper.get('.send-btn').trigger('click');await flushPromises()
    expect(wrapper.get('input[placeholder="输入消息..."]').element.value).toBe('Hello')
    expect(wrapper.findAll('.message')).toHaveLength(0);expect(wrapper.text()).toContain('发送失败')
  })
})
