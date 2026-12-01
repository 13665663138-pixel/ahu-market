<script setup>
import { ref } from 'vue'
import { submitReport } from '../api/report'
const props = defineProps({ productId: { type: Number, required: true } })
const open = ref(false)
const reason = ref('misleading')
const details = ref('')
const busy = ref(false)
const error = ref('')
const sent = ref(false)
async function submit() {
  if (busy.value || sent.value) return
  error.value = ''
  if (details.value.trim().length < 5) { error.value = '请填写至少5个字符的具体说明'; return }
  busy.value = true
  try {
    await submitReport(props.productId, reason.value, details.value.trim())
    sent.value = true; open.value = false; details.value = ''
  } catch (e) { error.value = e.message }
  finally { busy.value = false }
}
</script>
<template>
  <section class="report-section">
    <p v-if="sent" role="status">举报已提交，管理员处理后可在“我的举报”查看结果。</p>
    <button v-else type="button" @click="open = !open">举报此商品</button>
    <router-link to="/reports">我的举报</router-link>
    <form v-if="open && !sent" @submit.prevent="submit">
      <label>举报原因<select v-model="reason" :disabled="busy">
        <option value="misleading">商品信息不实</option><option value="fraud">疑似欺诈</option>
        <option value="prohibited">疑似违规物品</option><option value="other">其他问题</option>
      </select></label>
      <label>具体说明（5至500个字符）
        <textarea v-model="details" maxlength="500" rows="4" :disabled="busy" placeholder="请描述问题，不要填写密码或其他敏感信息" />
      </label>
      <p v-if="error" role="alert">{{ error }}</p>
      <button type="submit" :disabled="busy">{{ busy ? '提交中…' : '提交举报' }}</button>
    </form>
  </section>
</template>
<style scoped>
.report-section { margin-top: 20px; color: #cbd5e1; line-height: 1.6; }
button, select, textarea { font: inherit; padding: 8px 12px; border: 1px solid #94a3b8; border-radius: 6px; }
button { cursor: pointer; } button:disabled { cursor: wait; opacity: .6; }
a { color: #6ee7b7; margin-left: 16px; } label { display: block; margin: 12px 0; }
textarea, select { display: block; width: 100%; box-sizing: border-box; margin-top: 6px; color: #1e293b; background: #fff; }
[role=alert] { color: #fda4af; }
</style>
