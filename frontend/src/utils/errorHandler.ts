import { ElMessage, ElNotification, ElMessageBox } from 'element-plus'
import { useErrorStore } from '@/stores/error'
import type { ErrorResponse } from '@/types'

export interface ErrorHandlerOptions {
  showNotification?: boolean
  showMessage?: boolean
  persistent?: boolean
  retryable?: boolean
  maxRetries?: number
  silent?: boolean
  customMessage?: string
}

export class ErrorHandler {
  private static instance: ErrorHandler
  private errorStore = useErrorStore()

  static getInstance(): ErrorHandler {
    if (!ErrorHandler.instance) {
      ErrorHandler.instance = new ErrorHandler()
    }
    return ErrorHandler.instance
  }

  // 处理错误
  handleError(error: any, options: ErrorHandlerOptions = {}): string {
    const errorResponse = this.normalizeError(error)
    const errorId = this.errorStore.addError(errorResponse, {
      retryable: options.retryable,
      maxRetries: options.maxRetries,
      persistent: options.persistent
    })

    if (!options.silent) {
      this.displayError(errorResponse, options)
    }

    // 记录错误日志
    this.logError(errorResponse, options)

    return errorId
  }

  // 处理网络错误
  handleNetworkError(error: any, options: ErrorHandlerOptions = {}): string {
    const networkError: ErrorResponse = {
      code: 'NETWORK_ERROR',
      message: options.customMessage || '网络连接失败',
      details: this.getNetworkErrorDetails(error),
      timestamp: new Date().toISOString()
    }

    return this.handleError(networkError, {
      ...options,
      retryable: true,
      maxRetries: 3,
      showNotification: true
    })
  }

  // 处理API错误
  handleApiError(error: any, options: ErrorHandlerOptions = {}): string {
    const apiError = this.normalizeApiError(error)
    
    return this.handleError(apiError, {
      ...options,
      showMessage: true
    })
  }

  // 处理文件上传错误
  handleUploadError(error: any, filename: string, options: ErrorHandlerOptions = {}): string {
    const uploadError: ErrorResponse = {
      code: 'UPLOAD_ERROR',
      message: `文件 "${filename}" 上传失败`,
      details: this.getErrorMessage(error),
      timestamp: new Date().toISOString()
    }

    return this.handleError(uploadError, {
      ...options,
      retryable: true,
      showMessage: true
    })
  }

  // 处理WebSocket错误
  handleWebSocketError(error: any, options: ErrorHandlerOptions = {}): string {
    const wsError: ErrorResponse = {
      code: 'WEBSOCKET_ERROR',
      message: 'WebSocket连接异常',
      details: this.getErrorMessage(error),
      timestamp: new Date().toISOString()
    }

    return this.handleError(wsError, {
      ...options,
      retryable: true,
      showNotification: true
    })
  }

  // 处理验证错误
  handleValidationError(errors: Record<string, string[]>, options: ErrorHandlerOptions = {}): string {
    const validationError: ErrorResponse = {
      code: 'VALIDATION_ERROR',
      message: '输入验证失败',
      details: this.formatValidationErrors(errors),
      timestamp: new Date().toISOString()
    }

    return this.handleError(validationError, {
      ...options,
      showMessage: true
    })
  }

  // 显示重试对话框
  async showRetryDialog(errorId: string): Promise<boolean> {
    const errorState = this.errorStore.getError(errorId)
    if (!errorState || !errorState.retryable) {
      return false
    }

    try {
      await ElMessageBox.confirm(
        `操作失败：${errorState.error.message}\n\n是否重试？`,
        '操作失败',
        {
          confirmButtonText: '重试',
          cancelButtonText: '取消',
          type: 'warning',
          showClose: false
        }
      )
      
      return this.errorStore.retryError(errorId)
    } catch {
      return false
    }
  }

  // 显示错误详情对话框
  showErrorDetails(errorId: string): void {
    const errorState = this.errorStore.getError(errorId)
    if (!errorState) return

    const { error } = errorState
    
    ElMessageBox.alert(
      `
        <div style="text-align: left;">
          <p><strong>错误代码：</strong>${error.code}</p>
          <p><strong>错误信息：</strong>${error.message}</p>
          ${error.details ? `<p><strong>详细信息：</strong>${error.details}</p>` : ''}
          <p><strong>发生时间：</strong>${new Date(error.timestamp).toLocaleString()}</p>
          ${errorState.retryable ? `<p><strong>重试次数：</strong>${errorState.retryCount}/${errorState.maxRetries}</p>` : ''}
        </div>
      `,
      '错误详情',
      {
        dangerouslyUseHTMLString: true,
        confirmButtonText: '确定'
      }
    )
  }

  // 清除所有错误
  clearAllErrors(): void {
    this.errorStore.clearAllErrors()
    ElMessage.success('所有错误已清除')
  }

  // 私有方法：标准化错误
  private normalizeError(error: any): ErrorResponse {
    if (error && typeof error === 'object' && error.code && error.message) {
      return error as ErrorResponse
    }

    if (error instanceof Error) {
      return {
        code: 'UNKNOWN_ERROR',
        message: error.message,
        timestamp: new Date().toISOString()
      }
    }

    if (typeof error === 'string') {
      return {
        code: 'UNKNOWN_ERROR',
        message: error,
        timestamp: new Date().toISOString()
      }
    }

    return {
      code: 'UNKNOWN_ERROR',
      message: '未知错误',
      details: JSON.stringify(error),
      timestamp: new Date().toISOString()
    }
  }

  // 私有方法：标准化API错误
  private normalizeApiError(error: any): ErrorResponse {
    if (error.response) {
      // HTTP错误响应
      const status = error.response.status
      const data = error.response.data

      return {
        code: `HTTP_${status}`,
        message: data?.message || this.getHttpErrorMessage(status),
        details: data?.details || error.message,
        timestamp: new Date().toISOString()
      }
    }

    if (error.request) {
      // 网络错误
      return {
        code: 'NETWORK_ERROR',
        message: '网络请求失败',
        details: '请检查网络连接',
        timestamp: new Date().toISOString()
      }
    }

    return this.normalizeError(error)
  }

  // 私有方法：显示错误
  private displayError(error: ErrorResponse, options: ErrorHandlerOptions): void {
    const message = options.customMessage || error.message

    if (options.showNotification) {
      ElNotification({
        title: '错误',
        message,
        type: 'error',
        duration: 5000,
        showClose: true
      })
    } else if (options.showMessage !== false) {
      ElMessage.error(message)
    }
  }

  // 私有方法：记录错误日志
  private logError(error: ErrorResponse, options: ErrorHandlerOptions): void {
    console.error('Error handled:', {
      error,
      options,
      timestamp: new Date().toISOString(),
      userAgent: navigator.userAgent,
      url: window.location.href
    })
  }

  // 私有方法：获取网络错误详情
  private getNetworkErrorDetails(error: any): string {
    if (!navigator.onLine) {
      return '设备已离线，请检查网络连接'
    }

    if (error.code === 'ECONNABORTED') {
      return '请求超时，请稍后重试'
    }

    if (error.code === 'ENOTFOUND') {
      return '无法连接到服务器'
    }

    return '网络连接异常，请检查网络设置'
  }

  // 私有方法：获取HTTP错误信息
  private getHttpErrorMessage(status: number): string {
    const messages: Record<number, string> = {
      400: '请求参数错误',
      401: '身份验证失败',
      403: '权限不足',
      404: '请求的资源不存在',
      408: '请求超时',
      409: '请求冲突',
      413: '请求体过大',
      422: '请求参数验证失败',
      429: '请求过于频繁',
      500: '服务器内部错误',
      502: '网关错误',
      503: '服务不可用',
      504: '网关超时'
    }

    return messages[status] || `HTTP错误 ${status}`
  }

  // 私有方法：获取错误信息
  private getErrorMessage(error: any): string {
    if (error?.message) return error.message
    if (typeof error === 'string') return error
    return '未知错误'
  }

  // 私有方法：格式化验证错误
  private formatValidationErrors(errors: Record<string, string[]>): string {
    const messages: string[] = []
    
    for (const [field, fieldErrors] of Object.entries(errors)) {
      messages.push(`${field}: ${fieldErrors.join(', ')}`)
    }
    
    return messages.join('\n')
  }
}

// 导出单例实例
export const errorHandler = ErrorHandler.getInstance()

// 导出便捷方法
export const handleError = (error: any, options?: ErrorHandlerOptions) => 
  errorHandler.handleError(error, options)

export const handleNetworkError = (error: any, options?: ErrorHandlerOptions) => 
  errorHandler.handleNetworkError(error, options)

export const handleApiError = (error: any, options?: ErrorHandlerOptions) => 
  errorHandler.handleApiError(error, options)

export const handleUploadError = (error: any, filename: string, options?: ErrorHandlerOptions) => 
  errorHandler.handleUploadError(error, filename, options)

export const handleWebSocketError = (error: any, options?: ErrorHandlerOptions) => 
  errorHandler.handleWebSocketError(error, options)

export const handleValidationError = (errors: Record<string, string[]>, options?: ErrorHandlerOptions) => 
  errorHandler.handleValidationError(errors, options)