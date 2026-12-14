<script setup>
import { ref, onMounted, onUnmounted } from 'vue'
import { getPublishTasks, getPublishTask, getDispatchStatus } from '../../api'
const rows=ref([]), summary=ref(null), detail=ref(null), status=ref('PENDING')
const next=ref(null), more=ref(false), loading=ref(false), error=ref(false)
let timer, generation=0
async function load(reset=true) {
  if (loading.value || (!reset && !more.value)) return
  const request=++generation
  loading.value=true; error.value=false
  try {
    const [tasks, state]=await Promise.all([
      getPublishTasks({status:status.value,afterId:reset?0:next.value,limit:20}), getDispatchStatus()])
    if (request!==generation) return
    rows.value=reset?tasks.data.list:[...rows.value,...tasks.data.list]
    next.value=tasks.data.nextCursor; more.value=tasks.data.hasMore; summary.value=state.data
  } catch { if(request===generation) error.value=true }
  finally { if(request===generation) loading.value=false }
}
async function inspect(id) {
  try { detail.value=(await getPublishTask(id)).data } catch { error.value=true }
}
async function refreshSummary() {
  if(loading.value) return
  const current=generation
  try { const res=await getDispatchStatus(); if(current===generation) summary.value=res.data }
  catch { if(current===generation) error.value=true }
}
onMounted(()=>{load();timer=setInterval(refreshSummary,30000)})
onUnmounted(()=>{generation++;clearInterval(timer)})
</script>
<template>
  <section>
    <h2>社区分发诊断</h2>
    <p>只读诊断。DONE 表示通知已生成，不代表用户已读；关系游标不是完成百分比。</p>
    <div v-if="summary">
      待处理任务 {{summary.pendingTasks}} · 到期任务 {{summary.dueTasks}} · 待发送 {{summary.pendingOutbox}}
      · 失败待恢复 {{summary.readyFailures}} · 非法消息 {{summary.invalidFailures}}
      <p>最老任务 {{summary.oldestPendingAt || '无'}}；采样时间 {{summary.sampledAt}}</p>
    </div>
    <el-select v-model="status" :disabled="loading" @change="load()">
      <el-option v-for="state in ['PENDING','DONE','CANCELLED']" :key="state" :value="state" :label="state" />
    </el-select>
    <el-button :loading="loading" @click="load()">刷新</el-button>
    <p v-if="error" role="alert">加载失败，请重试。</p>
    <el-table :data="rows">
      <el-table-column prop="id" label="任务" />
      <el-table-column prop="reviewId" label="影评" />
      <el-table-column prop="status" label="状态" />
      <el-table-column prop="attempts" label="连续失败" />
      <el-table-column prop="nextAttemptAt" label="下次处理" />
      <el-table-column label="详情"><template #default="scope"><el-button @click="inspect(scope.row.id)">查看</el-button></template></el-table-column>
    </el-table>
    <p v-if="!rows.length && !loading">暂无任务</p>
    <el-button v-if="more" :disabled="loading" @click="load(false)">加载更多</el-button>
    <el-dialog :model-value="!!detail" title="分发进度" @close="detail=null"><pre>{{JSON.stringify(detail,null,2)}}</pre></el-dialog>
  </section>
</template>
