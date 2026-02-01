import apiService from './api'
import webSocketService from './websocket'
import { handleWebSocketError, handleApiError } from '@/utils/errorHandler'
import { retryWebSocketConnection, retryNetworkRequest } from '@/utils/retryMechanism'
import type { ChatRequest, ChatResponse } from '@/types'

class ChatService {
  private isWebSocketConnected = false

  // 初始化WebSocket连接
  async initializeWebSocket(): Promise<void> {
    try {
      await retryWebSocketConnection(async () => {
        await webSocketService.connect()
        this.isWebSocketConnected = true
      })
    } catch (error) {
      handleWebSocketError(error, { 
        customMessage: 'WebSocket连接失败',
        showNotification: true 
      })
      this.isWebSocketConnected = false
      throw error
    }
  }

  // 断开WebSocket连接
  disconnectWebSocket(): void {
    try {
      webSocketService.disconnect()
      this.isWebSocketConnected = false
    } catch (error) {
      handleWebSocketError(error, { silent: true })
    }
  }

  // 发送问题（使用WebSocket进行流式响应）
  async askQuestionStream(
    question: string,
    sessionId?: string,
    callbacks?: {
      onChunk?: (chunk: string) => void
      onComplete?: (response: ChatResponse) => void
      onError?: (error: any) => void
    }
  ): Promise<void> {
    try {
      if (!this.isWebSocketConnected) {
        await this.initializeWebSocket()
      }

      const request: ChatRequest = {
        question,
        sessionId,
        parameters: {}
      }

      // 设置监听器
      if (callbacks?.onChunk) {
        webSocketService.onStreamResponse(callbacks.onChunk)
      }

      if (callbacks?.onComplete) {
        webSocketService.onResponseComplete(callbacks.onComplete)
      }

      if (callbacks?.onError) {
        webSocketService.onError((error) => {
          handleWebSocketError(error, { 
            customMessage: '流式问答过程中发生错误',
            showMessage: true 
          })
          callbacks.onError?.(error)
        })
      }

      // 发送请求
      webSocketService.sendChatRequest(request)
    } catch (error) {
      handleWebSocketError(error, { 
        customMessage: '发送问题失败',
        showMessage: true 
      })
      callbacks?.onError?.(error)
      throw error
    }
  }

  // 发送问题（使用HTTP请求，非流式）
  async askQuestion(question: string, sessionId?: string): Promise<ChatResponse> {
    try {
      const request: ChatRequest = {
        question,
        sessionId,
        parameters: {}
      }

      const response = await retryNetworkRequest(() => 
        apiService.post('/chat/ask', request)
      )
      return response.data
    } catch (error) {
      handleApiError(error, { 
        customMessage: '发送问题失败',
        showMessage: true 
      })
      throw error
    }
  }

  // 获取聊天历史
  async getChatHistory(sessionId: string): Promise<ChatResponse[]> {
    try {
      const response = await retryNetworkRequest(() => 
        apiService.get(`/chat/history/${sessionId}`)
      )
      return response.data
    } catch (error) {
      handleApiError(error, { 
        customMessage: '获取聊天历史失败',
        showMessage: true 
      })
      throw error
    }
  }

  // 创建新的聊天会话
  async createSession(): Promise<string> {
    try {
      const response = await retryNetworkRequest(() => 
        apiService.post('/chat/session')
      )
      return response.data.sessionId
    } catch (error) {
      handleApiError(error, { 
        customMessage: '创建聊天会话失败',
        showMessage: true 
      })
      throw error
    }
  }

  // 删除聊天会话
  async deleteSession(sessionId: string): Promise<void> {
    try {
      await retryNetworkRequest(() => 
        apiService.delete(`/chat/session/${sessionId}`)
      )
    } catch (error) {
      handleApiError(error, { 
        customMessage: '删除聊天会话失败',
        showMessage: true 
      })
      throw error
    }
  }

  // 清理WebSocket监听器
  clearWebSocketListeners(): void {
    webSocketService.removeAllListeners()
  }

  // 检查WebSocket连接状态
  isWebSocketReady(): boolean {
    return this.isWebSocketConnected && webSocketService.isConnected()
  }

  // 监听WebSocket连接状态变化
  onWebSocketConnectionChange(callback: (connected: boolean) => void): void {
    webSocketService.onConnectionChange((connected) => {
      this.isWebSocketConnected = connected
      callback(connected)
    })
  }

  // 格式化时间戳
  formatTimestamp(timestamp: Date | string): string {
    const date = typeof timestamp === 'string' ? new Date(timestamp) : timestamp
    const now = new Date()
    const diff = now.getTime() - date.getTime()

    // 小于1分钟
    if (diff < 60000) {
      return '刚刚'
    }

    // 小于1小时
    if (diff < 3600000) {
      const minutes = Math.floor(diff / 60000)
      return `${minutes}分钟前`
    }

    // 小于24小时
    if (diff < 86400000) {
      const hours = Math.floor(diff / 3600000)
      return `${hours}小时前`
    }

    // 超过24小时，显示具体时间
    return date.toLocaleString('zh-CN', {
      month: 'short',
      day: 'numeric',
      hour: '2-digit',
      minute: '2-digit'
    })
  }

  // 生成会话ID
  generateSessionId(): string {
    return `session_${Date.now()}_${Math.random().toString(36).substr(2, 9)}`
  }
}

export const chatService = new ChatService()
export default chatService