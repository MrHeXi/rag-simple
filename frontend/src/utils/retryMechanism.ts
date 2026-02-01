import { ElMessage } from 'element-plus'

export interface RetryOptions {
  maxRetries?: number
  delay?: number
  backoff?: 'linear' | 'exponential'
  maxDelay?: number
  retryCondition?: (error: any) => boolean
  onRetry?: (attempt: number, error: any) => void
  onMaxRetriesReached?: (error: any) => void
}

export interface RetryState {
  attempt: number
  maxRetries: number
  lastError: any
  isRetrying: boolean
}

export class RetryMechanism {
  private static defaultOptions: Required<RetryOptions> = {
    maxRetries: 3,
    delay: 1000,
    backoff: 'exponential',
    maxDelay: 10000,
    retryCondition: (error: any) => true,
    onRetry: () => {},
    onMaxRetriesReached: () => {}
  }

  // 执行带重试的异步操作
  static async execute<T>(
    operation: () => Promise<T>,
    options: RetryOptions = {}
  ): Promise<T> {
    const config = { ...this.defaultOptions, ...options }
    let lastError: any

    for (let attempt = 1; attempt <= config.maxRetries + 1; attempt++) {
      try {
        return await operation()
      } catch (error) {
        lastError = error

        // 如果是最后一次尝试，抛出错误
        if (attempt > config.maxRetries) {
          config.onMaxRetriesReached(error)
          throw error
        }

        // 检查是否应该重试
        if (!config.retryCondition(error)) {
          throw error
        }

        // 调用重试回调
        config.onRetry(attempt, error)

        // 计算延迟时间
        const delay = this.calculateDelay(attempt, config.delay, config.backoff, config.maxDelay)
        
        // 等待后重试
        await this.sleep(delay)
      }
    }

    throw lastError
  }

  // 创建可重试的函数
  static createRetryableFunction<T extends any[], R>(
    fn: (...args: T) => Promise<R>,
    options: RetryOptions = {}
  ): (...args: T) => Promise<R> {
    return (...args: T) => {
      return this.execute(() => fn(...args), options)
    }
  }

  // 网络请求重试包装器
  static async retryNetworkRequest<T>(
    requestFn: () => Promise<T>,
    options: Partial<RetryOptions> = {}
  ): Promise<T> {
    const networkRetryOptions: RetryOptions = {
      maxRetries: 3,
      delay: 1000,
      backoff: 'exponential',
      retryCondition: (error) => this.isRetryableNetworkError(error),
      onRetry: (attempt, error) => {
        console.log(`网络请求重试 ${attempt}/${options.maxRetries || 3}:`, error.message)
      },
      onMaxRetriesReached: (error) => {
        ElMessage.error('网络请求失败，请检查网络连接')
      },
      ...options
    }

    return this.execute(requestFn, networkRetryOptions)
  }

  // 文件上传重试包装器
  static async retryFileUpload<T>(
    uploadFn: () => Promise<T>,
    filename: string,
    options: Partial<RetryOptions> = {}
  ): Promise<T> {
    const uploadRetryOptions: RetryOptions = {
      maxRetries: 2,
      delay: 2000,
      backoff: 'linear',
      retryCondition: (error) => this.isRetryableUploadError(error),
      onRetry: (attempt, error) => {
        ElMessage.warning(`文件 "${filename}" 上传失败，正在重试 (${attempt}/${options.maxRetries || 2})`)
      },
      onMaxRetriesReached: (error) => {
        ElMessage.error(`文件 "${filename}" 上传失败，请稍后重试`)
      },
      ...options
    }

    return this.execute(uploadFn, uploadRetryOptions)
  }

  // WebSocket连接重试包装器
  static async retryWebSocketConnection<T>(
    connectFn: () => Promise<T>,
    options: Partial<RetryOptions> = {}
  ): Promise<T> {
    const wsRetryOptions: RetryOptions = {
      maxRetries: 5,
      delay: 2000,
      backoff: 'exponential',
      maxDelay: 30000,
      retryCondition: (error) => this.isRetryableWebSocketError(error),
      onRetry: (attempt, error) => {
        console.log(`WebSocket连接重试 ${attempt}/${options.maxRetries || 5}`)
      },
      onMaxRetriesReached: (error) => {
        ElMessage.error('WebSocket连接失败，请刷新页面重试')
      },
      ...options
    }

    return this.execute(connectFn, wsRetryOptions)
  }

  // 判断是否为可重试的网络错误
  private static isRetryableNetworkError(error: any): boolean {
    // 网络连接错误
    if (error.code === 'NETWORK_ERROR' || error.code === 'ECONNABORTED') {
      return true
    }

    // HTTP状态码错误
    if (error.response?.status) {
      const status = error.response.status
      // 5xx服务器错误和部分4xx错误可以重试
      return status >= 500 || status === 408 || status === 429
    }

    // 超时错误
    if (error.message?.includes('timeout')) {
      return true
    }

    return false
  }

  // 判断是否为可重试的上传错误
  private static isRetryableUploadError(error: any): boolean {
    // 网络错误可以重试
    if (this.isRetryableNetworkError(error)) {
      return true
    }

    // 文件大小错误不重试
    if (error.code === 'FILE_TOO_LARGE') {
      return false
    }

    // 文件格式错误不重试
    if (error.code === 'INVALID_FILE_FORMAT') {
      return false
    }

    return true
  }

  // 判断是否为可重试的WebSocket错误
  private static isRetryableWebSocketError(error: any): boolean {
    // 连接被拒绝可以重试
    if (error.code === 'CONNECTION_REFUSED') {
      return true
    }

    // 网络错误可以重试
    if (error.code === 'NETWORK_ERROR') {
      return true
    }

    // 认证错误不重试
    if (error.code === 'AUTHENTICATION_FAILED') {
      return false
    }

    return true
  }

  // 计算延迟时间
  private static calculateDelay(
    attempt: number,
    baseDelay: number,
    backoff: 'linear' | 'exponential',
    maxDelay: number
  ): number {
    let delay: number

    if (backoff === 'exponential') {
      delay = baseDelay * Math.pow(2, attempt - 1)
    } else {
      delay = baseDelay * attempt
    }

    // 添加随机抖动，避免雷群效应
    const jitter = Math.random() * 0.1 * delay
    delay += jitter

    return Math.min(delay, maxDelay)
  }

  // 睡眠函数
  private static sleep(ms: number): Promise<void> {
    return new Promise(resolve => setTimeout(resolve, ms))
  }
}

// 导出便捷方法
export const retryNetworkRequest = RetryMechanism.retryNetworkRequest.bind(RetryMechanism)
export const retryFileUpload = RetryMechanism.retryFileUpload.bind(RetryMechanism)
export const retryWebSocketConnection = RetryMechanism.retryWebSocketConnection.bind(RetryMechanism)
export const createRetryableFunction = RetryMechanism.createRetryableFunction.bind(RetryMechanism)

// 创建常用的重试函数
export const retryableApiCall = <T>(apiCall: () => Promise<T>) =>
  retryNetworkRequest(apiCall, { maxRetries: 3 })

export const retryableUpload = <T>(uploadCall: () => Promise<T>, filename: string) =>
  retryFileUpload(uploadCall, filename, { maxRetries: 2 })

export const retryableWebSocket = <T>(wsCall: () => Promise<T>) =>
  retryWebSocketConnection(wsCall, { maxRetries: 5 })