// 文档相关类型
export interface DocumentMetadata {
  id: string
  filename: string
  contentType: string
  fileSize: number
  uploadTime: string
  status: ProcessingStatus
  checksum: string
  totalChunks: number
}

export type ProcessingStatus = 'PENDING' | 'PROCESSING' | 'COMPLETED' | 'FAILED'

export interface UploadProgress {
  documentId: string
  filename: string
  progress: number
  status: string
  message?: string
}

export interface UploadResponse {
  success: boolean
  documentId?: string
  message: string
  error?: string
}

// 问答相关类型
export interface ChatMessage {
  id: string
  type: 'user' | 'assistant'
  content: string
  timestamp: Date
  citations: Citation[]
}

export interface ChatRequest {
  question: string
  sessionId?: string
  parameters?: Record<string, any>
}

export interface ChatResponse {
  answer: string
  citations: Citation[]
  sessionId: string
  type: ResponseType
}

export type ResponseType = 'PARTIAL' | 'COMPLETE' | 'ERROR'

export interface Citation {
  documentId: string
  documentName: string
  chunkId: string
  content: string
  startPosition: number
  endPosition: number
  relevanceScore: number
}

// API响应类型
export interface ApiResponse<T = any> {
  success: boolean
  data?: T
  message?: string
  error?: string
}

// WebSocket消息类型
export interface WebSocketMessage {
  type: 'chat_response' | 'error' | 'connection_status'
  data: any
  timestamp: number
}

// 错误类型
export interface ErrorResponse {
  code: string
  message: string
  details?: string
  timestamp: string
}