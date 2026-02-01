import axios, { type AxiosInstance, type AxiosRequestConfig, type AxiosResponse } from 'axios'
import type { ApiResponse, ErrorResponse } from '@/types'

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
            code: error.response.status.toString(),
            message: error.response.data?.message || error.message,
            details: error.response.data?.details,
            timestamp: new Date().toISOString()
          }
          return Promise.reject(errorResponse)
        } else if (error.request) {
          // 网络错误
          const networkError: ErrorResponse = {
            code: 'NETWORK_ERROR',
            message: '网络连接失败，请检查网络设置',
            timestamp: new Date().toISOString()
          }
          return Promise.reject(networkError)
        } else {
          // 其他错误
          const unknownError: ErrorResponse = {
            code: 'UNKNOWN_ERROR',
            message: error.message || '未知错误',
            timestamp: new Date().toISOString()
          }
          return Promise.reject(unknownError)
        }
      }
    )
  }

  // GET请求
  async get<T = any>(url: string, config?: AxiosRequestConfig): Promise<ApiResponse<T>> {
    const response = await this.client.get(url, config)
    return response.data
  }

  // POST请求
  async post<T = any>(url: string, data?: any, config?: AxiosRequestConfig): Promise<ApiResponse<T>> {
    const response = await this.client.post(url, data, config)
    return response.data
  }

  // PUT请求
  async put<T = any>(url: string, data?: any, config?: AxiosRequestConfig): Promise<ApiResponse<T>> {
    const response = await this.client.put(url, data, config)
    return response.data
  }

  // DELETE请求
  async delete<T = any>(url: string, config?: AxiosRequestConfig): Promise<ApiResponse<T>> {
    const response = await this.client.delete(url, config)
    return response.data
  }

  // 文件上传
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

    const response = await this.client.post(url, formData, config)
    return response.data
  }

  // 获取原始axios实例（用于特殊需求）
  getClient(): AxiosInstance {
    return this.client
  }
}

export const apiService = new ApiService()
export default apiService