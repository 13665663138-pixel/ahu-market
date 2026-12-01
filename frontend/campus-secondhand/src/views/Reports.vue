<script setup>
import { onMounted, ref } from 'vue'
import { getMyReports, getAdminReports, reviewReport } from '../api/report'
const props = defineProps({ admin: { type: Boolean, default: false } })
const reports = ref([]), total = ref(0), page = ref(1), status = ref('')
const loading = ref(false), error = ref(''), target = ref(null), action = ref('dismiss'), note = ref(''), busy = ref(false)
const reasons = { misleading: '商品信息不实', fraud: '疑似欺诈', prohibited: '疑似违规物品', other: '其他问题' }
const statuses = { 0: '待处理', 1: '举报成立', 2: '已驳回' }
async function load(nextPage = page.value) {
  loading.value = true; error.value = ''
  try {
    const data = props.admin ? await getAdminReports(nextPage, status.value === '' ? undefined : Number(status.value)) : await getMyReports(nextPage)
    reports.value = data.items; total.value = data.total; page.value = nextPage
  } catch (e) { error.value = e.message }
  finally { loading.value = false }
}
function choose(report, decision) { target.value = report.id; action.value = decision; note.value = ''; error.value = '' }
async function review() {
  if (busy.value || !target.value) return
  if (note.value.trim().length < 5) { error.value = '处理说明至少5个字符'; return }
  busy.value = true
  try { await reviewReport(target.value, action.value, note.value.trim()); target.value = null; await load() }
  catch (e) { error.value = e.message }
  finally { busy.value = false }
}
onMounted(() => load())
</script>
<template>
  <main class="reports-page">
    <nav><router-link :to="admin ? '/admin' : '/profile'">返回{{ admin ? '管理后台' : '个人中心' }}</router-link></nav>
    <h1>{{ admin ? '举报处理' : '我的举报' }}</h1>
    <p>举报记录会保留；同一账号对同一件商品只能提交一次举报。</p>
    <label v-if="admin">处理状态<select v-model="status" :disabled="loading || busy" @change="load(1)">
      <option value="">全部</option><option value="0">待处理</option><option value="1">举报成立</option><option value="2">已驳回</option>
    </select></label>
    <button type="button" :disabled="loading || busy" @click="load()">刷新</button>
    <p v-if="error" role="alert">{{ error }}</p><p v-if="loading" role="status">加载中…</p>
    <p v-else-if="!error && !reports.length">暂无举报记录</p>
    <article v-for="report in reports" :key="report.id">
      <h2>{{ report.productTitle || '商品已删除' }} <small>{{ statuses[report.status] }}</small></h2>
      <p>举报编号：{{ report.id }} · 商品编号：{{ report.productId }}</p>
      <p>原因：{{ reasons[report.reason] || report.reason }}</p><p class="text">{{ report.details }}</p>
      <details v-if="admin"><summary>举报时的商品描述</summary><p class="text">{{ report.productDescription || '无描述' }}</p></details>
      <p v-if="report.reviewNote" class="text">处理说明：{{ report.reviewNote }}</p>
      <div v-if="admin && report.status === 0">
        <button :disabled="busy" @click="choose(report, 'hide')">举报成立，隐藏商品</button>
        <button :disabled="busy" @click="choose(report, 'dismiss')">驳回举报</button>
        <form v-if="target === report.id" @submit.prevent="review">
          <label>处理说明（举报人可见）<textarea v-model="note" maxlength="500" rows="3" :disabled="busy" /></label>
          <p>{{ action === 'hide' ? '隐藏商品不会删除商品或更改已有订单。' : '驳回不会改变商品状态。' }}</p>
          <button type="submit" :disabled="busy">{{ busy ? '保存中…' : '确认处理' }}</button>
          <button type="button" :disabled="busy" @click="target = null">取消</button>
        </form>
      </div>
    </article>
    <nav v-if="total > 0"><button :disabled="page <= 1 || loading || busy" @click="load(page - 1)">上一页</button>
      <span>第 {{ page }} 页，共 {{ total }} 条</span><button :disabled="page * 10 >= total || loading || busy" @click="load(page + 1)">下一页</button></nav>
  </main>
</template>
<style scoped>
.reports-page { max-width: 1000px; padding: 24px; margin: auto; color: #1e293b; background: #f8fafc; min-height: 100vh; box-sizing: border-box; }
article { padding: 20px; margin: 18px 0; background: white; border: 1px solid #cbd5e1; border-radius: 12px; }
h2 { font-size: 20px; } small { font-size: 14px; color: #047857; }
button, select, textarea { font: inherit; padding: 8px 12px; margin: 4px; border: 1px solid #94a3b8; border-radius: 6px; }
button { cursor: pointer; background: white; } button:disabled { opacity: .5; cursor: default; }
textarea { display: block; width: 100%; box-sizing: border-box; margin: 8px 0; }
.text { white-space: pre-wrap; overflow-wrap: anywhere; } [role=alert] { color: #b91c1c; }
a { color: #047857; } nav { display: flex; align-items: center; gap: 12px; flex-wrap: wrap; }
</style>
