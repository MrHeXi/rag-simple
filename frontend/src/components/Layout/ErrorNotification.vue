<template>
  <div class="error-notification-container">
    <!-- 全局错误横幅 -->
    <el-alert
      v-if="errorStore.globalError"
      :title="errorStore.globalError.message"
      :description="errorStore.globalError.details"
      type="error"
      :closable="true"
      show-icon
      @close="handleCloseGlobalError"
      class="global-error-alert"
    >
      <template #default>
        <div class="global-error-content">
          <div class="error-message">
            <strong>{{ errorStore.globalError.message }}</strong>
            <p v-if="errorStore.globalError.details" class="error-details">
              {{ errorStore.globalError.details }}
            </p>
          </div>
          <div class="error-actions">
            <el-button 
              size="small" 
              type="primary" 
              @click="handleRetryGlobalError"
              v-if="isRetryableError(errorStore.globalError)"
            >
              重试
            </el-button>
            <el-button 
              size="small" 
              text 
              @click="showErrorDetails(errorStore.globalError)"
            >
              详情
            </el-button>
          </div>
        </div>
      </template>
    </el-alert>

    <!-- 离线状态提示 -->
    <el-alert
      v-if="errorStore.isOffline"
      title="网络连接已断开"
      description="您当前处于离线状态，部分功能可能无法使用"
      type="warning"
      :closable="false"
      show-icon
      class="offline-alert"
    >
      <template #default>
        <div class="offline-content">
          <div class="offline-message">
            <el-icon class="offline-icon"><Connection /></el-icon>
            <span>网络连接已断开</span>
          </div>
          <el-button 
            size="small" 
            type="primary" 
            @click="checkConnection"
            :loading="checkingConnection"
          >
            重新连接
          </el-button>
        </div>
      </template>
    </el-alert>

    <!-- 错误列表抽屉 -->
    <el-drawer
      v-model="showErrorDrawer"
      title="错误日志"
      direction="rtl"
      size="400px"
      class="error-drawer"
    >
      <template #header>
        <div class="drawer-header">
          <span class="drawer-title">
            <el-icon><Warning /></el-icon>
            错误日志 ({{ errorStore.activeErrors.length }})
          </span>
          <div class="drawer-actions">
            <el-button 
              size="small" 
              text 
              @click="errorStore.clearDismissedErrors"
            >
              清理已忽略
            </el-button>
            <el-button 
              size="small" 
              type="danger" 
              text 
              @click="handleClearAllErrors"
            >
              清空全部
            </el-button>
          </div>
        </div>
      </template>

      <div class="error-list">
        <div v-if="errorStore.activeErrors.length === 0" class="empty-errors">
          <el-empty description="暂无错误记录" />
        </div>

        <div 
          v-for="errorState in errorStore.activeErrors" 
          :key="errorState.id"
          class="error-item"
          :class="{ 'critical-error': isCriticalError(errorState.error) }"
        >
          <div class="error-header">
            <div class="error-type">
              <el-tag 
                :type="getErrorTagType(errorState.error)"
                size="small"
              >
                {{ errorState.error.code }}
              </el-tag>
              <span class="error-time">
                {{ formatErrorTime(errorState.timestamp) }}
              </span>
            </div>
            <el-button 
              size="small" 
              text 
              @click="errorStore.dismissError(errorState.id)"
            >
              <el-icon><Close /></el-icon>
            </el-button>
          </div>

          <div class="error-content">
            <p class="error-message">{{ errorState.error.message }}</p>
            <p v-if="errorState.error.details" class="error-details">
              {{ errorState.error.details }}
            </p>
          </div>

          <div class="error-actions">
            <el-button 
              v-if="errorState.retryable && errorState.retryCount < errorState.maxRetries"
              size="small" 
              type="primary" 
              text
              @click="handleRetryError(errorState.id)"
            >
              重试 ({{ errorState.retryCount }}/{{ errorState.maxRetries }})
            </el-button>
            <el-button 
              size="small" 
              text 
              @click="showErrorDetails(errorState.error)"
            >
              详情
            </el-button>
          </div>
        </div>
      </div>
    </el-drawer>

    <!-- 错误统计浮动按钮 -->
    <el-badge 
      v-if="errorStore.hasActiveErrors"
      :value="errorStore.activeErrors.length"
      :type="errorStore.hasCriticalErrors ? 'danger' : 'warning'"
      class="error-badge"
    >
      <el-button 
        type="danger"
        :class="{ 'critical-pulse': errorStore.hasCriticalErrors }"
        circle
        @click="showErrorDrawer = true"
        class="error-float-button"
      >
        <el-icon><Warning /></el-icon>
      </el-button>
    </el-badge>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted, onUnmounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Warning, Close, Connection } from '@element-plus/icons-vue'
import { useErrorStore } from '@/stores/error'
import { errorHandler } from '@/utils/errorHandler'
import type { ErrorResponse } from '@/types'

const errorStore = useErrorStore()

// 组件状态
const showErrorDrawer = ref(false)
const checkingConnection = ref(false)

// 网络状态监听
let onlineHandler: () => void
let offlineHandler: () => void

onMounted(() => {
  setupNetworkListeners()
  checkInitialConnectionStatus()
})

onUnmounted(() => {
  cleanupNetworkListeners()
})

// 设置网络状态监听
const setupNetworkListeners = () => {
  onlineHandler = () => {
    errorStore.setOfflineStatus(false)
    ElMessage.success('网络连接已恢复')
  }

  offlineHandler = () => {
    errorStore.setOfflineStatus(true)
  }

  window.addEventListener('online', onlineHandler)
  window.addEventListener('offline', offlineHandler)
}

// 清理网络状态监听
const cleanupNetworkListeners = () => {
  if (onlineHandler) {
    window.removeEventListener('online', onlineHandler)
  }
  if (offlineHandler) {
    window.removeEventListener('offline', offlineHandler)
  }
}

// 检查初始连接状态
const checkInitialConnectionStatus = () => {
  if (!navigator.onLine) {
    errorStore.setOfflineStatus(true)
  }
}

// 检查网络连接
const checkConnection = async () => {
  checkingConnection.value = true
  
  try {
    // 尝试发送一个简单的网络请求来检查连接
    const response = await fetch('/api/health', {
      method: 'GET',
      cache: 'no-cache'
    })
    
    if (response.ok) {
      errorStore.setOfflineStatus(false)
      ElMessage.success('网络连接正常')
    } else {
      throw new Error('服务器响应异常')
    }
  } catch (error) {
    ElMessage.error('网络连接检查失败')
  } finally {
    checkingConnection.value = false
  }
}

// 关闭全局错误
const handleCloseGlobalError = () => {
  errorStore.setGlobalError(null)
}

// 重试全局错误
const handleRetryGlobalError = () => {
  // 这里可以根据具体的错误类型实现重试逻辑
  ElMessage.info('正在重试...')
  
  // 示例：重新加载页面
  setTimeout(() => {
    window.location.reload()
  }, 1000)
}

// 重试特定错误
const handleRetryError = async (errorId: string) => {
  const canRetry = errorStore.retryError(errorId)
  
  if (canRetry) {
    ElMessage.info('正在重试...')
    // 这里可以根据错误类型实现具体的重试逻辑
    // 例如：重新发送请求、重新连接WebSocket等
  } else {
    ElMessage.warning('已达到最大重试次数')
  }
}

// 清空所有错误
const handleClearAllErrors = async () => {
  try {
    await ElMessageBox.confirm(
      '确定要清空所有错误记录吗？',
      '确认清空',
      {
        confirmButtonText: '清空',
        cancelButtonText: '取消',
        type: 'warning'
      }
    )
    
    errorHandler.clearAllErrors()
    showErrorDrawer.value = false
  } catch {
    // 用户取消
  }
}

// 显示错误详情
const showErrorDetails = (error: ErrorResponse) => {
  ElMessageBox.alert(
    `
      <div style="text-align: left; line-height: 1.6;">
        <p><strong>错误代码：</strong>${error.code}</p>
        <p><strong>错误信息：</strong>${error.message}</p>
        ${error.details ? `<p><strong>详细信息：</strong>${error.details}</p>` : ''}
        <p><strong>发生时间：</strong>${new Date(error.timestamp).toLocaleString()}</p>
      </div>
    `,
    '错误详情',
    {
      dangerouslyUseHTMLString: true,
      confirmButtonText: '确定'
    }
  )
}

// 判断是否为可重试错误
const isRetryableError = (error: ErrorResponse): boolean => {
  const retryableCodes = [
    'NETWORK_ERROR',
    'NETWORK_OFFLINE',
    'WEBSOCKET_ERROR',
    'UPLOAD_ERROR',
    'HTTP_408',
    'HTTP_429',
    'HTTP_502',
    'HTTP_503',
    'HTTP_504'
  ]
  
  return retryableCodes.some(code => error.code.includes(code))
}

// 判断是否为关键错误
const isCriticalError = (error: ErrorResponse): boolean => {
  const criticalCodes = [
    'CRITICAL',
    'FATAL',
    'NETWORK_OFFLINE',
    'AUTHENTICATION_FAILED',
    'PERMISSION_DENIED'
  ]
  
  return criticalCodes.some(code => error.code.includes(code))
}

// 获取错误标签类型
const getErrorTagType = (error: ErrorResponse) => {
  if (isCriticalError(error)) return 'danger'
  if (error.code.includes('WARNING')) return 'warning'
  return 'info'
}

// 格式化错误时间
const formatErrorTime = (timestamp: Date): string => {
  const now = new Date()
  const diff = now.getTime() - timestamp.getTime()
  
  if (diff < 60000) { // 1分钟内
    return '刚刚'
  } else if (diff < 3600000) { // 1小时内
    return `${Math.floor(diff / 60000)}分钟前`
  } else if (diff < 86400000) { // 24小时内
    return `${Math.floor(diff / 3600000)}小时前`
  } else {
    return timestamp.toLocaleDateString()
  }
}
</script>

<style scoped>
.error-notification-container {
  position: relative;
}

.global-error-alert {
  margin-bottom: 16px;
  border-radius: 8px;
}

.global-error-content {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 16px;
}

.error-message {
  flex: 1;
}

.error-details {
  margin: 4px 0 0;
  font-size: 14px;
  color: #909399;
}

.error-actions {
  display: flex;
  gap: 8px;
  flex-shrink: 0;
}

.offline-alert {
  margin-bottom: 16px;
  border-radius: 8px;
}

.offline-content {
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.offline-message {
  display: flex;
  align-items: center;
  gap: 8px;
}

.offline-icon {
  color: #e6a23c;
}

.error-drawer {
  z-index: 3000;
}

.drawer-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  width: 100%;
}

.drawer-title {
  display: flex;
  align-items: center;
  gap: 8px;
  font-weight: 600;
}

.drawer-actions {
  display: flex;
  gap: 8px;
}

.error-list {
  display: flex;
  flex-direction: column;
  gap: 12px;
  padding: 16px 0;
}

.empty-errors {
  padding: 40px 0;
  text-align: center;
}

.error-item {
  padding: 16px;
  border: 1px solid #ebeef5;
  border-radius: 8px;
  background-color: #fafafa;
  transition: all 0.3s ease;
}

.error-item:hover {
  border-color: #c0c4cc;
}

.critical-error {
  border-color: #f56c6c;
  background-color: #fef0f0;
}

.error-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 8px;
}

.error-type {
  display: flex;
  align-items: center;
  gap: 8px;
}

.error-time {
  font-size: 12px;
  color: #909399;
}

.error-content {
  margin-bottom: 12px;
}

.error-content .error-message {
  font-weight: 500;
  color: #303133;
  margin-bottom: 4px;
}

.error-content .error-details {
  font-size: 12px;
  color: #606266;
  line-height: 1.4;
}

.error-actions {
  display: flex;
  gap: 8px;
}

.error-badge {
  position: fixed;
  bottom: 24px;
  right: 24px;
  z-index: 2000;
}

.error-float-button {
  width: 56px;
  height: 56px;
  box-shadow: 0 4px 12px rgba(0, 0, 0, 0.15);
}

.critical-pulse {
  animation: pulse 2s infinite;
}

@keyframes pulse {
  0% {
    box-shadow: 0 0 0 0 rgba(245, 108, 108, 0.7);
  }
  70% {
    box-shadow: 0 0 0 10px rgba(245, 108, 108, 0);
  }
  100% {
    box-shadow: 0 0 0 0 rgba(245, 108, 108, 0);
  }
}

@media (max-width: 768px) {
  .global-error-content {
    flex-direction: column;
    align-items: stretch;
    gap: 12px;
  }

  .error-actions {
    justify-content: flex-end;
  }

  .offline-content {
    flex-direction: column;
    gap: 12px;
    align-items: stretch;
  }

  .error-badge {
    bottom: 16px;
    right: 16px;
  }

  .error-float-button {
    width: 48px;
    height: 48px;
  }
}
</style>