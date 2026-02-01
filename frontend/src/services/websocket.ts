import { io, type Socket } from 'socket.io-client'
import type { ChatRequest, ChatResponse, WebSocketMessage } from '@/types'

class WebSocketService {
  private socket: Socket | null = null
  private reconnectAttempts = 0
  private maxReconnectAttempts = 5
  private reconnectDelay = 1000

  connect(): Promise<void> {
    return new Promise((resolve, reject) => {
      try {
        this.socket = io('ws://localhost:8080', {
          transports: ['websocket'],
          autoConnect: true,
          reconnection: true,
          reconnectionAttempts: this.maxReconnectAttempts,
          reconnectionDelay: this.reconnectDelay
        })

        this.socket.on('connect', () => {
          console.log('WebSocket connected')
          this.reconnectAttempts = 0
          resolve()
        })

        this.socket.on('disconnect', (reason) => {
          console.log('WebSocket disconnected:', reason)
        })

        this.socket.on('connect_error', (error) => {
          console.error('WebSocket connection error:', error)
          this.reconnectAttempts++
          
          if (this.reconnectAttempts >= this.maxReconnectAttempts) {
            reject(new Error('WebSocket连接失败，请检查服务器状态'))
          }
        })

        this.socket.on('reconnect', (attemptNumber) => {
          console.log(`WebSocket reconnected after ${attemptNumber} attempts`)
        })

        this.socket.on('reconnect_failed', () => {
          console.error('WebSocket reconnection failed')
          reject(new Error('WebSocket重连失败'))
        })

      } catch (error) {
        reject(error)
      }
    })
  }

  disconnect(): void {
    if (this.socket) {
      this.socket.disconnect()
      this.socket = null
    }
  }

  isConnected(): boolean {
    return this.socket?.connected || false
  }

  // 发送聊天请求
  sendChatRequest(request: ChatRequest): void {
    if (!this.socket || !this.socket.connected) {
      throw new Error('WebSocket未连接')
    }

    this.socket.emit('chat_request', request)
  }

  // 监听聊天响应
  onChatResponse(callback: (response: ChatResponse) => void): void {
    if (!this.socket) return

    this.socket.on('chat_response', callback)
  }

  // 监听流式响应
  onStreamResponse(callback: (chunk: string) => void): void {
    if (!this.socket) return

    this.socket.on('stream_chunk', callback)
  }

  // 监听响应完成
  onResponseComplete(callback: (response: ChatResponse) => void): void {
    if (!this.socket) return

    this.socket.on('response_complete', callback)
  }

  // 监听错误
  onError(callback: (error: any) => void): void {
    if (!this.socket) return

    this.socket.on('error', callback)
    this.socket.on('chat_error', callback)
  }

  // 移除所有监听器
  removeAllListeners(): void {
    if (!this.socket) return

    this.socket.removeAllListeners('chat_response')
    this.socket.removeAllListeners('stream_chunk')
    this.socket.removeAllListeners('response_complete')
    this.socket.removeAllListeners('error')
    this.socket.removeAllListeners('chat_error')
  }

  // 监听连接状态变化
  onConnectionChange(callback: (connected: boolean) => void): void {
    if (!this.socket) return

    this.socket.on('connect', () => callback(true))
    this.socket.on('disconnect', () => callback(false))
  }
}

export const webSocketService = new WebSocketService()
export default webSocketService