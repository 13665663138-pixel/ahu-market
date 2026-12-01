<script setup>
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import auth from '../api/auth'
import { clearSession } from '../utils/authSession'

const router = useRouter()
const form = reactive({ password: '', confirmPassword: '' })
const token = ref('')
const loading = ref(false)
const completed = ref(false)
const formRef = ref(null)
const rules = {
  password: [{ validator: (_rule, value, done) => {
    if (!value || value.trim().length === 0 || value.length < 6 || new TextEncoder().encode(value).length > 72) {
      done(new Error('密码至少6位，且UTF-8长度不能超过72字节'))
    } else done()
  }, trigger: 'blur' }],
  confirmPassword: [{ validator: (_rule, value, done) => {
    if (!value || value !== form.password) done(new Error('两次输入的密码不一致'))
    else done()
  }, trigger: 'blur' }],
}

onMounted(() => {
  const candidate = new URLSearchParams(window.location.hash.slice(1)).get('token') || ''
  // Keep the link secret only in component memory, never in browser storage.
  if (candidate.length <= 2048 && /^[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+$/.test(candidate)) {
    token.value = candidate
  }
  // Router replacement also clears its copy of the secret from browser history state.
  void router.replace(window.location.pathname + window.location.search)
})

async function submit() {
  if (!token.value || loading.value || completed.value
      || !(await formRef.value?.validate().catch(() => false))) return
  loading.value = true
  try {
    await auth.resetPassword({ token: token.value, ...form })
    clearSession()
    token.value = ''
    form.password = ''
    form.confirmPassword = ''
    completed.value = true
    ElMessage.success('密码已修改，请使用新密码登录')
    await router.replace('/login')
  } catch (err) {
    ElMessage.error(err.message || '修改失败，请稍后重试')
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <main class="password-page">
    <section class="password-card">
      <h1>设置新密码</h1>
      <p>链接在15分钟内有效。修改成功后，请重新登录。</p>
      <el-alert v-if="!token && !completed" title="链接缺失或格式不正确，请重新申请重置邮件。"
        type="warning" :closable="false" show-icon />
      <el-form v-else-if="!completed" ref="formRef" :model="form" :rules="rules"
        label-position="top" @submit.prevent="submit">
        <el-form-item label="新密码" prop="password">
          <el-input v-model="form.password" type="password" show-password autocomplete="new-password"
            placeholder="请输入至少6位的新密码" :disabled="loading" />
        </el-form-item>
        <el-form-item label="确认新密码" prop="confirmPassword">
          <el-input v-model="form.confirmPassword" type="password" show-password autocomplete="new-password"
            placeholder="请再次输入新密码" :disabled="loading" />
        </el-form-item>
        <el-button type="primary" native-type="submit" :loading="loading">确认修改密码</el-button>
      </el-form>
      <nav><router-link to="/forgot">重新申请链接</router-link><router-link to="/login">返回登录</router-link></nav>
    </section>
  </main>
</template>

<style scoped>
.password-page { min-height: 100vh; display: grid; place-items: center; padding: 24px;
  box-sizing: border-box; background: linear-gradient(135deg, #171630, #233f58); }
.password-card { width: min(100%, 420px); padding: 32px; box-sizing: border-box;
  border-radius: 20px; background: white; color: #243044; box-shadow: 0 16px 60px #0003; }
h1 { margin: 0 0 16px; font-size: 26px; }
p { color: #637083; line-height: 1.7; margin-bottom: 24px; }
.el-button { width: 100%; margin-top: 8px; }
nav { display: flex; justify-content: space-between; margin-top: 24px; gap: 16px; }
a { color: #087f69; text-decoration: none; }
</style>
