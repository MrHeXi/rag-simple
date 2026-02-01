import apiService from './api'
import { handleUploadError, handleApiError } from '@/utils/errorHandler'
import { retryFileUpload, retryNetworkRequest } from '@/utils/retryMechanism'
import type { DocumentMetadata, UploadResponse, ProcessingStatus } from '@/types'

class DocumentService {
  // 上传文档
  async uploadDocument(file: File, onProgress?: (progress: number) => void): Promise<UploadResponse> {
    try {
      // 验证文件
      const validation = this.validateFile(file)
      if (!validation.valid) {
        throw new Error(validation.message)
      }

      // 使用重试机制上传文件
      const response = await retryFileUpload(
        () => apiService.uploadFile('/documents/upload', file, onProgress),
        file.name
      )
      return response.data
    } catch (error) {
      // 记录上传错误
      handleUploadError(error, file.name, { showMessage: true })
      throw error
    }
  }

  // 获取文档处理状态
  async getProcessingStatus(documentId: string): Promise<ProcessingStatus> {
    try {
      const response = await retryNetworkRequest(() => 
        apiService.get(`/documents/${documentId}/status`)
      )
      return response.data.status
    } catch (error) {
      handleApiError(error, { 
        customMessage: '获取文档处理状态失败',
        showMessage: true 
      })
      throw error
    }
  }

  // 获取文档列表
  async getDocuments(): Promise<DocumentMetadata[]> {
    try {
      const response = await retryNetworkRequest(() => 
        apiService.get('/documents')
      )
      return response.data
    } catch (error) {
      handleApiError(error, { 
        customMessage: '获取文档列表失败',
        showMessage: true 
      })
      throw error
    }
  }

  // 获取文档详情
  async getDocument(documentId: string): Promise<DocumentMetadata> {
    try {
      const response = await retryNetworkRequest(() => 
        apiService.get(`/documents/${documentId}`)
      )
      return response.data
    } catch (error) {
      handleApiError(error, { 
        customMessage: '获取文档详情失败',
        showMessage: true 
      })
      throw error
    }
  }

  // 删除文档
  async deleteDocument(documentId: string): Promise<void> {
    try {
      await retryNetworkRequest(() => 
        apiService.delete(`/documents/${documentId}`)
      )
    } catch (error) {
      handleApiError(error, { 
        customMessage: '删除文档失败',
        showMessage: true 
      })
      throw error
    }
  }

  // 验证文件格式
  validateFile(file: File): { valid: boolean; message?: string } {
    const allowedTypes = ['application/pdf', 'application/vnd.openxmlformats-officedocument.wordprocessingml.document']
    const maxSize = 50 * 1024 * 1024 // 50MB

    if (!allowedTypes.includes(file.type)) {
      return {
        valid: false,
        message: '仅支持PDF和DOCX格式的文件'
      }
    }

    if (file.size > maxSize) {
      return {
        valid: false,
        message: '文件大小不能超过50MB'
      }
    }

    return { valid: true }
  }

  // 格式化文件大小
  formatFileSize(bytes: number): string {
    if (bytes === 0) return '0 B'
    
    const k = 1024
    const sizes = ['B', 'KB', 'MB', 'GB']
    const i = Math.floor(Math.log(bytes) / Math.log(k))
    
    return parseFloat((bytes / Math.pow(k, i)).toFixed(2)) + ' ' + sizes[i]
  }

  // 获取文件类型图标
  getFileIcon(contentType: string): string {
    switch (contentType) {
      case 'application/pdf':
        return 'document'
      case 'application/vnd.openxmlformats-officedocument.wordprocessingml.document':
        return 'document'
      default:
        return 'document'
    }
  }

  // 获取处理状态文本
  getStatusText(status: ProcessingStatus): string {
    switch (status) {
      case 'PENDING':
        return '等待处理'
      case 'PROCESSING':
        return '处理中'
      case 'COMPLETED':
        return '处理完成'
      case 'FAILED':
        return '处理失败'
      default:
        return '未知状态'
    }
  }

  // 获取状态颜色
  getStatusColor(status: ProcessingStatus): string {
    switch (status) {
      case 'PENDING':
        return 'warning'
      case 'PROCESSING':
        return 'primary'
      case 'COMPLETED':
        return 'success'
      case 'FAILED':
        return 'danger'
      default:
        return 'info'
    }
  }
}

export const documentService = new DocumentService()
export default documentService