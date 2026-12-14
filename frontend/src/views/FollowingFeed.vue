<script setup>
import { ref, onMounted, onUnmounted } from 'vue'
import { getFollowingReviews } from '../api'
import ReviewCard from '../components/ReviewCard.vue'

const reviews = ref([])
const loading = ref(false)
const hasMore = ref(false)
const nextCursor = ref(null)
const error = ref(false)
const failedReset = ref(false)
const newActivity = ref(false)
function signalActivity() { newActivity.value = true }
let generation = 0

async function load(reset = false) {
  if (!reset && (loading.value || !hasMore.value)) return
  const requestId = reset ? ++generation : generation
  loading.value = true
  error.value = false
  try {
    const res = await getFollowingReviews(reset ? null : nextCursor.value)
    if (requestId !== generation) return
    const rows = res.data?.list ?? []
    const merged = reset ? rows : [...reviews.value, ...rows]
    reviews.value = [...new Map(merged.map(row => [String(row.id), row])).values()]
    nextCursor.value = res.data?.nextCursor ?? null
    hasMore.value = !!res.data?.hasMore && !!nextCursor.value
    if (reset) newActivity.value = false
  } catch {
    if (requestId === generation) {
      error.value = true
      failedReset.value = reset
    }
  } finally {
    if (requestId === generation) loading.value = false
  }
}

onMounted(() => { load(true); window.addEventListener('notifications-updated', signalActivity) })
onUnmounted(() => { generation++; window.removeEventListener('notifications-updated', signalActivity) })
</script>

<template>
  <section class="following-feed">
    <div class="feed-heading">
      <div><h2>关注动态</h2><p>你关注的作者发布的最新影评</p></div>
      <el-button :disabled="loading" @click="load(true)">刷新</el-button>
    </div>
    <p v-if="!reviews.length && !loading && !error">暂无动态，关注喜欢的作者后再来看看。</p>
    <ReviewCard v-for="review in reviews" :key="review.id" :review="review" />
    <el-button v-if="newActivity" :disabled="loading" @click="load(true)">有新通知，刷新动态</el-button>
    <p v-if="loading" role="status">加载中...</p>
    <div v-else-if="error" role="alert">
      加载失败，请重试。<el-button @click="load(failedReset)">重试</el-button>
      <el-button v-if="reviews.length" @click="load(true)">重新加载</el-button>
    </div>
    <el-button v-else-if="hasMore" @click="load()">加载更多</el-button>
    <p v-else-if="reviews.length">已经到底了</p>
  </section>
</template>

<style scoped>
.following-feed { max-width: 680px; margin: auto; padding: 32px 24px; display: flex; flex-direction: column; gap: 20px; }
.feed-heading { display: flex; align-items: center; justify-content: space-between; }
.feed-heading h2 { color: #f5af19; margin: 0; }
.feed-heading p { color: #999; }
</style>
