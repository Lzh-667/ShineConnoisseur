import request from '../utils/request'

export const getNotificationSettings = () => request({ url: '/users/me/notification-settings', method: 'get' })
export const saveNotificationSettings = data => request({ url: '/users/me/notification-settings', method: 'put', data })
export const getPublishTasks = params => request({ url: '/admins/community/publish-tasks', method: 'get', params })
export const getPublishTask = id => request({ url: `/admins/community/publish-tasks/${id}`, method: 'get' })
export const getDispatchStatus = () => request({ url: '/admins/community/dispatch-status', method: 'get' })

/** 当前登录用户的关注动态，游标由上一页响应提供。 */
export function getFollowingReviews(cursor) {
  return request({ url: '/community/following', method: 'get', params: { cursor: cursor || undefined } })
}

// ========== 用户认证 ==========

/** 发送登录验证码 */
export function sendLoginCode(phone) {
  return request({ url: '/users/code', method: 'post', params: { phone } })
}

/** 验证码登录 */
export function loginByCode(data) {
  return request({ url: '/users/login/code', method: 'post', data })
}

/** 密码登录 */
export function loginByPassword(data) {
  return request({ url: '/users/login/password', method: 'post', data })
}

/** 发送注册验证码 */
export function sendRegisterCode(phone) {
  return request({ url: '/users/registerCode', method: 'post', params: { phone } })
}

/** 注册 */
export function register(data) {
  return request({ url: '/users/register', method: 'post', data })
}

/** 获取用户信息 */
export function getUserInfo(id) {
  return request({ url: `/users/info/${id}`, method: 'get' })
}

/** 获取当前用户信息 */
export function getCurrentUser() {
  return request({ url: '/users/me', method: 'get' })
}

/** 登出 */
export function logout() {
  return request({ url: '/users/logout', method: 'post' })
}

/** 修改个人资料 */
export function updateProfile(data) {
  return request({ url: '/users/profile', method: 'put', data })
}

/** 修改密码 */
export function updatePassword(data) {
  return request({ url: '/users/password', method: 'put', data })
}

/** 发送重置密码验证码 */
export function sendResetCode(phone) {
  return request({ url: '/users/resetCode', method: 'post', params: { phone } })
}

/** 重置密码 */
export function resetPassword(data) {
  return request({ url: '/users/resetPassword', method: 'post', data })
}

// ========== 影评 ==========

/** 搜索影评（ES 全文搜索） */
export function searchReviews(keyword, current = 1, spoiler) {
  const params = { keyword, current }
  if (spoiler !== undefined && spoiler !== null) params.spoiler = spoiler
  return request({ url: '/reviews/search', method: 'get', params })
}

/** 热门影评（滚动分页） */
export function getHotReviews(current = 1) {
  return request({ url: '/reviews/hot', method: 'get', params: { current } })
}

/** 电影下的影评列表 */
export function getMovieReviews(movieId, current = 1) {
  return request({ url: `/reviews/movie/${movieId}`, method: 'get', params: { current } })
}

/** 我的影评 */
export function getMyReviews(cursor = null) {
  return request({ url: '/reviews/scroll/my', method: 'get', params: { cursor } })
}

/** 某用户的影评 */
export function getUserReviews(userId, cursor = null) {
  return request({ url: `/reviews/scroll/user/${userId}`, method: 'get', params: { cursor } })
}

/** 影评详情 */
export function getReviewDetail(reviewId) {
  return request({ url: `/reviews/${reviewId}`, method: 'get' })
}

/** 点赞/取消点赞影评 */
export function likeReview(reviewId) {
  return request({ url: `/reviews/like/${reviewId}`, method: 'post' })
}

/** 删除影评 */
export function deleteReview(reviewId) {
  return request({ url: `/reviews/${reviewId}`, method: 'delete' })
}

/** 修改影评 */
export function updateReview(reviewId, data) {
  return request({ url: `/reviews/${reviewId}`, method: 'put', data })
}

/** 发布影评 */
export function publishReview(movieId, data) {
  return request({ url: `/reviews/publish/${movieId}`, method: 'post', data })
}

/** 发布评论 */
export function publishComment(reviewId, data) {
  return request({ url: `/reviewComments/publish/${reviewId}`, method: 'post', data })
}

// ========== 评论 ==========

/** 我的评论 */
export function getMyComments(cursor = null) {
  return request({ url: '/reviewComments/scroll/my', method: 'get', params: { cursor } })
}

/** 根评论列表 */
export function getRootComments(reviewId, cursor = null) {
  return request({ url: `/reviewComments/scroll/root/${reviewId}`, method: 'get', params: { cursor } })
}

/** 子回复列表 */
export function getChildComments(rootId, cursor = null) {
  return request({ url: `/reviewComments/scroll/children/${rootId}`, method: 'get', params: { cursor } })
}

/** 点赞/取消点赞评论 */
export function likeComment(commentId) {
  return request({ url: `/reviewComments/like/${commentId}`, method: 'post' })
}

/** 删除评论 */
export function deleteComment(commentId) {
  return request({ url: `/reviewComments/${commentId}`, method: 'delete' })
}

/** 查询评论所属影评（消息跳转用） */
export function getCommentTarget(commentId) {
  return request({ url: `/reviewComments/${commentId}/target`, method: 'get' })
}

// ========== 消息通知 ==========

/** 消息列表 */
export function getMessages(current = 1, type) {
  const params = { current }
  if (type !== undefined && type !== null && type !== '') params.type = type
  return request({ url: '/messages/list', method: 'get', params })
}

/** 未读消息数 */
export function getUnreadCount() {
  return request({ url: '/messages/unread/count', method: 'get' })
}

/** 标记单条已读 */
export function markMessageRead(id) {
  return request({ url: `/messages/read/${id}`, method: 'put' })
}

/** 全部已读 */
export function markAllMessagesRead() {
  return request({ url: '/messages/read/all', method: 'put' })
}

// ========== 关注 ==========

/** 粉丝列表 */
export function getFollowerList(current = 1) {
  return request({ url: '/follows/list/follower', method: 'get', params: { current } })
}

/** 关注列表 */
export function getFollowingList(current = 1) {
  return request({ url: '/follows/list/following', method: 'get', params: { current } })
}

/** 关注/取关 */
export function toggleFollow(userId, isFollow) {
  return request({ url: `/follows/${userId}/${isFollow}`, method: 'post' })
}

/** 是否已关注 */
export function isFollowing(userId) {
  return request({ url: `/follows/or/not/${userId}`, method: 'get' })
}

// ========== 电影 ==========

/** 搜索电影（ES 全文搜索） */
export function searchMovies(keyword, current = 1, genre, region) {
  return request({ url: '/movies/search', method: 'get', params: { keyword, current, genre, region } })
}

/** 热门电影 */
export function getHotMovies(current = 1) {
  return request({ url: '/movies/hot', method: 'get', params: { current } })
}

/** 电影列表 */
export function getMovieList(params) {
  return request({ url: '/movies/list', method: 'get', params })
}

/** 电影详情 */
export function getMovieDetail(movieId) {
  return request({ url: `/movies/${movieId}`, method: 'get' })
}

/** 是否已收藏 */
export function checkFavorite(movieId) {
  return request({ url: `/movies/or/not/${movieId}`, method: 'get' })
}

/** 收藏/取消收藏 */
export function toggleFavorite(movieId, isFavorite) {
  return request({ url: `/movies/favorite/${movieId}/${isFavorite}`, method: 'post' })
}

/** 收藏电影列表 */
export function getFavoriteMovies(current = 1) {
  return request({ url: '/movies/favorite', method: 'get', params: { current } })
}

// ========== VIP 与支付 ==========

/** 查询在售 VIP 套餐 */
export function getVipProducts() {
  return request({ url: '/vips/products', method: 'get' })
}

/** 查询当前用户的 VIP 状态 */
export function getMyVip() {
  return request({ url: '/vips/me', method: 'get' })
}

export function getVipRecommendations() {
  return request({ url: '/vips/recommendations', method: 'get' })
}

/** 创建支付订单；同一个 key 重试时由后端返回同一订单 */
export function createPaymentOrder(productId, paymentMethod, idempotencyKey) {
  return request({
    url: '/payments/orders',
    method: 'post',
    params: { productId, paymentMethod },
    headers: { 'Idempotency-Key': idempotencyKey },
  })
}

/** 获取支付宝电脑网站支付表单 */
export function startAlipay(orderNo) {
  return request({ url: '/payments/alipay', method: 'post', params: { orderNo } })
}

/** 获取微信 Native 支付二维码内容 */
export function startWechatPay(orderNo) {
  return request({ url: '/payments/wechat', method: 'post', params: { orderNo } })
}

/** 查询支付订单 */
export function getPaymentOrder(orderNo) {
  return request({ url: '/payments/show', method: 'get', params: { orderNo } })
}

/** 取消未支付订单 */
export function cancelPaymentOrder(orderNo) {
  return request({ url: '/payments/delete', method: 'delete', params: { orderNo } })
}

export function getRecentPaymentOrders() {
  return request({ url: '/payments/orders/recent', method: 'get' })
}

export function getRefundQuota() {
  return request({ url: '/payments/refunds/quota', method: 'get' })
}

export function requestPaymentRefund(orderNo) {
  return request({ url: `/payments/orders/${encodeURIComponent(orderNo)}/refund`, method: 'post' })
}

// ========== 文件上传 ==========

/** 上传头像 */
export function uploadAvatar(file) {
  const formData = new FormData()
  formData.append('file', file)
  return request({ url: '/upload/avatar', method: 'post', data: formData, headers: { 'Content-Type': 'multipart/form-data' } })
}

/** 上传海报 */
export function uploadPoster(file) {
  const formData = new FormData()
  formData.append('file', file)
  return request({ url: '/admins/upload/poster', method: 'post', data: formData, headers: { 'Content-Type': 'multipart/form-data' } })
}
