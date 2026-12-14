<script setup>
import { ref, onMounted } from 'vue'
import { getNotificationSettings, saveNotificationSettings } from '../api'
const enabled = ref(true)
const loading = ref(false)
const ready = ref(false)
const saved = ref(false)
const error = ref(false)
async function load() {
  if (loading.value) return
  loading.value = true; error.value = false
  try { enabled.value = (await getNotificationSettings()).data.reviewPublishEnabled; ready.value = true }
  catch { error.value = true } finally { loading.value = false }
}
async function save() {
  if (loading.value || !ready.value) return
  loading.value = true; error.value = false; saved.value = false
  try { await saveNotificationSettings({ reviewPublishEnabled: enabled.value }); saved.value = true }
  catch { error.value = true } finally { loading.value = false }
}
onMounted(load)
</script>
<template>
  <section class="settings">
    <h2>通知设置</h2>
    <p>关闭后仍可查看关注动态、历史通知，其他互动通知不受影响。</p>
    <el-checkbox v-model="enabled" :disabled="loading || !ready" @change="saved=false">关注的人发布影评时通知我</el-checkbox>
    <p>已进入发送流程的通知仍可能送达；重新开启不会补发已跳过的通知。</p>
    <el-button :loading="loading" :disabled="!ready" @click="save">保存</el-button>
    <p v-if="saved" role="status">设置已保存</p>
    <p v-if="error" role="alert">操作失败，请重试。<el-button v-if="!ready" @click="load">重新加载</el-button></p>
  </section>
</template>
<style scoped>.settings { max-width: 680px; margin: auto; padding: 40px 24px; display: grid; gap: 20px; }</style>
