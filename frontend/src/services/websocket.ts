import { Client, type IMessage } from '@stomp/stompjs'
import SockJS from 'sockjs-client'
import type { ChatRequest, ChatResponse } from '@/types'

class WebSocketService {
  private client: Client | null = null
  private reconnectAttempts = 0
  private maxReconnectAttempts = 5
  private reconnectDelay = 1000
  private sessionId: string | null = null

  connect(): Promise<void> {
    return new Promise((resolve, reject) => {
      try {
        this.client = new Client({
          webSocketFactory: () => new SockJS('/api/ws'),
          connectHeaders: {},
          debug: (str) => {
            console.log('STOMP Debug:', str)
          },
          reconnectDelay: this.reconnectDelay,
          heartbeatIncoming: 4000,
          heartbeatOutgoing: 4000,
        })

        this.client.onConnect = (frame) => {
          console.log('WebSocket connected:', frame)
          this.reconnectAttempts = 0
          this.sessionId = frame.headers['session'] || null
          resolve()
        }

        this.client.onDisconnect = (frame) => {
          console.log('WebSocket disconnected:', frame)
          this.sessionId = null
        }

        this.client.onStompError = (frame) => {
          console.error('STOMP error:', frame)
          this.reconnectAttempts++
          
          if (this.reconnectAttempts >= this.maxReconnectAttempts) {
            reject(new Error('WebSocket连接失败，请检查服务器状态'))
          }
        }

        this.client.onWebSocketError = (error) => {
          console.error('WebSocket error:', error)
          reject(new Error('WebSocket连接错误'))
        }

        this.client.activate()

      } catch (error) {
        reject(error)
      }
    })
  }

  disconnect(): void {
    if (this.client) {
      this.client.deactivate()
      this.client = null
      this.sessionId = null
    }
  }

  isConnected(): boolean {
    return this.client?.connected || false
  }

  // 发送聊天请求
  sendChatRequest(request: ChatRequest): void {
    if (!this.client || !this.client.connected) {
      throw new Error('WebSocket未连接')
    }

    // 添加会话ID
    const requestWithSession = {
      ...request,
      sessionId: this.sessionId || request.sessionId
    }

    this.client.publish({
      destination: '/app/chat/ask',
      body: JSON.stringify(requestWithSession)
    })
  }

  // 监听聊天响应
  onChatResponse(callback: (response: ChatResponse) => void): void {
    if (!this.client) return

    this.client.subscribe('/topic/chat/response', (message: IMessage) => {
      try {
        const response: ChatResponse = JSON.parse(message.body)
        callback(response)
      } catch (error) {
        console.error('Error parsing chat response:', error)
      }
    })
  }

  // 监听流式响应
  onStreamResponse(callback: (chunk: string) => void): void {
    if (!this.client) return

    this.client.subscribe('/topic/chat/stream', (message: IMessage) => {
      try {
        const data = JSON.parse(message.body)
        callback(data.chunk || data.content || message.body)
      } catch (error) {
        // 如果不是JSON，直接作为文本处理
        callback(message.body)
      }
    })
  }

  // 监听响应完成
  onResponseComplete(callback: (response: ChatResponse) => void): void {
    if (!this.client) return

    this.client.subscribe('/topic/chat/complete', (message: IMessage) => {
      try {
        const response: ChatResponse = JSON.parse(message.body)
        callback(response)
      } catch (error) {
        console.error('Error parsing completion response:', error)
      }
    })
  }

  // 监听错误
  onError(callback: (error: any) => void): void {
    if (!this.client) return

    this.client.subscribe('/topic/chat/error', (message: IMessage) => {
      try {
        const error = JSON.parse(message.body)
        callback(error)
      } catch (parseError) {
        callback({ message: message.body })
      }
    })
  }

  // 监听文档处理状态
  onDocumentStatus(callback: (status: any) => void): void {
    if (!this.client) return

    this.client.subscribe('/topic/document/status', (message: IMessage) => {
      try {
        const status = JSON.parse(message.body)
        callback(status)
      } catch (error) {
        console.error('Error parsing document status:', error)
      }
    })
  }

  // 移除所有监听器
  removeAllListeners(): void {
    if (!this.client) return

    // STOMP客户端会在断开连接时自动清理订阅
    this.client.forceDisconnect()
  }

  // 监听连接状态变化
  onConnectionChange(callback: (connected: boolean) => void): void {
    if (!this.client) return

    const originalOnConnect = this.client.onConnect
    const originalOnDisconnect = this.client.onDisconnect

    this.client.onConnect = (frame) => {
      if (originalOnConnect) originalOnConnect(frame)
      callback(true)
    }

    this.client.onDisconnect = (frame) => {
      if (originalOnDisconnect) originalOnDisconnect(frame)
      callback(false)
    }
  }

  // 获取会话ID
  getSessionId(): string | null {
    return this.sessionId
  }
}

export const webSocketService = new WebSocketService()
export default webSocketService