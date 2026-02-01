import { defineStore } from 'pinia'
import { ref, computed } from 'vue'
import type { ErrorResponse } from '@/types'

export interface ErrorState {
  id: string
  error: ErrorResponse
  timestamp: Date
  dismissed: boolean
  retryable: boolean
  retryCount: number
  maxRetries: number
}

export const useErrorStore = defineStore('error', () => {
  const errors = ref<ErrorState[]>([])
  const globalError = ref<ErrorResponse | null>(null)
  const isOffline = ref(false)

  // 计算属性
  const activeErrors = computed(() => 
    errors.value.filter(e => !e.dismissed)
  )

  const criticalErrors = computed(() =>
    activeErrors.value.filter(e => 
      e.error.code.includes('CRITICAL') || 
      e.error.code.includes('FATAL') ||
      e.error.code === 'NETWORK_ERROR'
    )
  )

  const hasActiveErrors = computed(() => activeErrors.value.length > 0)
  const hasCriticalErrors = computed(() => criticalErrors.value.length > 0)

  // 添加错误
  const addError = (error: ErrorResponse, options: {
    retryable?: boolean
    maxRetries?: number
    persistent?: boolean
  } = {}) => {
    const errorState: ErrorState = {
      id: generateErrorId(),
      error,
      timestamp: new Date(),
      dismissed: false,
      retryable: options.retryable ?? false,
      retryCount: 0,
      maxRetries: options.maxRetries ?? 3
    }

    errors.value.push(errorState)

    // 如果是持久性错误，设置为全局错误
    if (options.persistent) {
      globalError.value = error
    }

    // 自动清理非关键错误（5分钟后）
    if (!isCriticalError(error)) {
      setTimeout(() => {
        dismissError(errorState.id)
      }, 5 * 60 * 1000)
    }

    return errorState.id
  }

  // 设置全局错误
  const setGlobalError = (error: ErrorResponse | null) => {
    globalError.value = error
  }

  // 忽略错误
  const dismissError = (errorId: string) => {
    const errorIndex = errors.value.findIndex(e => e.id === errorId)
    if (errorIndex !== -1) {
      errors.value[errorIndex].dismissed = true
    }
  }

  // 清除所有错误
  const clearAllErrors = () => {
    errors.value = []
    globalError.value = null
  }

  // 清除已忽略的错误
  const clearDismissedErrors = () => {
    errors.value = errors.value.filter(e => !e.dismissed)
  }

  // 重试错误
  const retryError = (errorId: string): boolean => {
    const error = errors.value.find(e => e.id === errorId)
    if (!error || !error.retryable || error.retryCount >= error.maxRetries) {
      return false
    }

    error.retryCount++
    return true
  }

  // 设置离线状态
  const setOfflineStatus = (offline: boolean) => {
    isOffline.value = offline
    
    if (offline) {
      addError({
        code: 'NETWORK_OFFLINE',
        message: '网络连接已断开',
        details: '请检查网络连接后重试',
        timestamp: new Date().toISOString()
      }, { persistent: true })
    } else {
      // 清除网络相关错误
      errors.value = errors.value.filter(e => 
        !e.error.code.includes('NETWORK')
      )
      if (globalError.value?.code.includes('NETWORK')) {
        globalError.value = null
      }
    }
  }

  // 获取错误详情
  const getError = (errorId: string): ErrorState | undefined => {
    return errors.value.find(e => e.id === errorId)
  }

  // 获取错误统计
  const getErrorStats = () => {
    return {
      total: errors.value.length,
      active: activeErrors.value.length,
      critical: criticalErrors.value.length,
      dismissed: errors.value.filter(e => e.dismissed).length
    }
  }

  return {
    // 状态
    errors,
    globalError,
    isOffline,
    
    // 计算属性
    activeErrors,
    criticalErrors,
    hasActiveErrors,
    hasCriticalErrors,
    
    // 方法
    addError,
    setGlobalError,
    dismissError,
    clearAllErrors,
    clearDismissedErrors,
    retryError,
    setOfflineStatus,
    getError,
    getErrorStats
  }
})

// 工具函数
function generateErrorId(): string {
  return `error_${Date.now()}_${Math.random().toString(36).substr(2, 9)}`
}

function isCriticalError(error: ErrorResponse): boolean {
  const criticalCodes = [
    'CRITICAL',
    'FATAL',
    'NETWORK_ERROR',
    'NETWORK_OFFLINE',
    'AUTHENTICATION_FAILED',
    'PERMISSION_DENIED'
  ]
  
  return criticalCodes.some(code => error.code.includes(code))
}