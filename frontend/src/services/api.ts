import axios, { type AxiosInstance, type AxiosRequestConfig, type AxiosResponse } from 'axios'
import type { ApiResponse, ErrorResponse } from '@/types'
import { handleApiError, handleNetworkError } from '@/utils/errorHandler'
import { retryNetworkRequest } from '@/utils/retryMechanism'

class ApiService {
  private client: AxiosInstance

  constructor() {
    this.client = axios.create({
      baseURL: '/api',
      timeout: 30000,
      headers: {
        'Content-Type': 'application/json'
      }
    })

    this.setupInterceptors()
  }

  private setupInterceptors() {
    // 请求拦截器
    this.client.interceptors.request.use(
      (config) => {
        console.log(`API Request: ${config.method?.toUpperCase()} ${config.url}`)
        return config
      },
      (error) => {
        console.error('API Request Error:', error)
        handleApiError(error, { silent: true })
        return Promise.reject(error)
      }
    )

    // 响应拦截器
    this.client.interceptors.response.use(
      (response: AxiosResponse) => {
        console.log(`API Response: ${response.status} ${response.config.url}`)
        return response
      },
      (error) => {
        console.error('API Response Error:', error)
        
        if (error.response) {
          // 服务器返回错误状态码
          const errorResponse: ErrorResponse = {
            code: `HTTP_${error.response.status}`,
            message: error.response.data?.message || this.getHttpErrorMessage(error.response.status),
            details: error.response.data?.details || error.message,
            timestamp: new Date().toISOString()
          }
          
          // 记录API错误但不显示消息（由调用方处理）
          handleApiError(errorResponse, { silent: true })
          return Promise.reject(errorResponse)
        } else if (error.request) {
          // 网络错误
          const networkError: ErrorResponse = {
            code: 'NETWORK_ERROR',
            message: '网络连接失败，请检查网络设置',
            details: this.getNetworkErrorDetails(error),
            timestamp: new Date().toISOString()
          }
          
          // 记录网络错误
          handleNetworkError(networkError, { silent: true })
          return Promise.reject(networkError)
        } else {
          // 其他错误
          const unknownError: ErrorResponse = {
            code: 'UNKNOWN_ERROR',
            message: error.message || '未知错误',
            timestamp: new Date().toISOString()
          }
          
          handleApiError(unknownError, { silent: true })
          return Promise.reject(unknownError)
        }
      }
    )
  }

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

  // GET请求
  async get<T = any>(url: string, config?: AxiosRequestConfig): Promise<ApiResponse<T>> {
    return retryNetworkRequest(async () => {
      const response = await this.client.get(url, config)
      return response.data
    })
  }

  // POST请求
  async post<T = any>(url: string, data?: any, config?: AxiosRequestConfig): Promise<ApiResponse<T>> {
    return retryNetworkRequest(async () => {
      const response = await this.client.post(url, data, config)
      return response.data
    })
  }

  // PUT请求
  async put<T = any>(url: string, data?: any, config?: AxiosRequestConfig): Promise<ApiResponse<T>> {
    return retryNetworkRequest(async () => {
      const response = await this.client.put(url, data, config)
      return response.data
    })
  }

  // DELETE请求
  async delete<T = any>(url: string, config?: AxiosRequestConfig): Promise<ApiResponse<T>> {
    return retryNetworkRequest(async () => {
      const response = await this.client.delete(url, config)
      return response.data
    })
  }

  // 文件上传（带重试机制）
  async uploadFile(url: string, file: File, onProgress?: (progress: number) => void): Promise<ApiResponse> {
    const formData = new FormData()
    formData.append('file', file)

    const config: AxiosRequestConfig = {
      headers: {
        'Content-Type': 'multipart/form-data'
      },
      onUploadProgress: (progressEvent) => {
        if (progressEvent.total && onProgress) {
          const progress = Math.round((progressEvent.loaded * 100) / progressEvent.total)
          onProgress(progress)
        }
      }
    }

    // 文件上传使用专门的重试机制
    return retryNetworkRequest(async () => {
      const response = await this.client.post(url, formData, config)
      return response.data
    }, {
      maxRetries: 2, // 文件上传重试次数较少
      retryCondition: (error) => {
        // 文件格式错误不重试
        if (error.code === 'INVALID_FILE_FORMAT' || error.code === 'FILE_TOO_LARGE') {
          return false
        }
        return true
      }
    })
  }

  // 获取原始axios实例（用于特殊需求）
  getClient(): AxiosInstance {
    return this.client
  }
}

export const apiService = new ApiService()
export default apiService