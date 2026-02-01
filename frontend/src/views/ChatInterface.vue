<template>
  <div class="chat-interface-page">
    <PageHeader
      title="智能问答"
      description="基于已上传的文档进行智能问答，获得准确的答案和来源引用"
      icon="ChatDotRound"
    >
      <template #actions>
        <el-button 
          type="danger" 
          text 
          @click="clearChat"
          :disabled="chatStore.messageCount === 0"
        >
          <el-icon><Delete /></el-icon>
          清空对话
        </el-button>
      </template>
    </PageHeader>

    <div class="chat-container">
      <!-- 连接状态提示 -->
      <el-alert
        v-if="!isWebSocketConnected"
        title="WebSocket连接断开"
        description="正在尝试重新连接，部分功能可能受影响"
        type="warning"
        :closable="false"
        class="connection-alert"
      />

      <!-- 聊天区域 -->
      <el-card class="chat-card">
        <!-- 消息列表 -->
        <div class="messages-container" ref="messagesContainer">
          <div v-if="chatStore.messageCount === 0" class="empty-chat">
            <el-icon :size="64" class="empty-icon">
              <ChatDotRound />
            </el-icon>
            <h3>开始您的智能问答</h3>
            <p>基于已上传的文档，我可以为您提供准确的答案和来源引用</p>
            <div class="suggested-questions">
              <h4>建议问题：</h4>
              <div class="question-chips">
                <el-tag 
                  v-for="question in suggestedQuestions" 
                  :key="question"
                  class="question-chip"
                  @click="askSuggestedQuestion(question)"
                  :disabled="chatStore.isGenerating"
                >
                  {{ question }}
                </el-tag>
              </div>
            </div>
          </div>

          <div v-else class="messages-list">
            <div 
              v-for="message in chatStore.messages" 
              :key="message.id"
              class="message-item"
              :class="{ 'user-message': message.type === 'user', 'assistant-message': message.type === 'assistant' }"
            >
              <div class="message-avatar">
                <el-avatar :size="32">
                  <el-icon v-if="message.type === 'user'">
                    <User />
                  </el-icon>
                  <el-icon v-else>
                    <Avatar />
                  </el-icon>
                </el-avatar>
              </div>

              <div class="message-content">
                <div class="message-header">
                  <span class="message-sender">
                    {{ message.type === 'user' ? '您' : 'AI助手' }}
                  </span>
                  <span class="message-time">
                    {{ formatMessageTime(message.timestamp) }}
                  </span>
                </div>

                <div class="message-body">
                  <div class="message-text" v-html="formatMessageContent(message.content)"></div>
                  
                  <!-- 来源引用 -->
                  <CitationDisplay 
                    v-if="message.type === 'assistant' && message.citations.length > 0"
                    :citations="message.citations"
                    class="message-citations"
                  />
                </div>

                <!-- 消息操作 -->
                <div class="message-actions" v-if="message.type === 'assistant'">
                  <el-button 
                    type="primary" 
                    text 
                    size="small"
                    @click="copyMessage(message.content)"
                  >
                    <el-icon><CopyDocument /></el-icon>
                    复制
                  </el-button>
                  <el-button 
                    type="primary" 
                    text 
                    size="small"
                    @click="regenerateResponse(message)"
                    :disabled="chatStore.isGenerating"
                  >
                    <el-icon><Refresh /></el-icon>
                    重新生成
                  </el-button>
                </div>
              </div>
            </div>

            <!-- 正在生成指示器 -->
            <div v-if="chatStore.isGenerating" class="generating-indicator">
              <div class="message-avatar">
                <el-avatar :size="32">
                  <el-icon>
                    <Avatar />
                  </el-icon>
                </el-avatar>
              </div>
              <div class="generating-content">
                <div class="generating-dots">
                  <span></span>
                  <span></span>
                  <span></span>
                </div>
                <span class="generating-text">AI正在思考中...</span>
              </div>
            </div>
          </div>
        </div>

        <!-- 输入区域 -->
        <div class="input-area">
          <div class="input-container">
            <el-input
              v-model="currentQuestion"
              type="textarea"
              :rows="3"
              placeholder="请输入您的问题..."
              :disabled="chatStore.isGenerating"
              @keydown.enter.ctrl="handleSendQuestion"
              @keydown.enter.meta="handleSendQuestion"
              class="question-input"
              resize="none"
            />
            <div class="input-actions">
              <div class="input-tips">
                <span>Ctrl + Enter 发送</span>
              </div>
              <el-button 
                type="primary" 
                @click="handleSendQuestion"
                :loading="chatStore.isGenerating"
                :disabled="!currentQuestion.trim() || chatStore.isGenerating"
              >
                <el-icon><Position /></el-icon>
                发送
              </el-button>
            </div>
          </div>
        </div>
      </el-card>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted, onUnmounted, nextTick, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { 
  ChatDotRound, Delete, User, Avatar, Position, 
  CopyDocument, Refresh 
} from '@element-plus/icons-vue'
import PageHeader from '@/components/Layout/PageHeader.vue'
import CitationDisplay from '@/components/Chat/CitationDisplay.vue'
import { useChatStore, useDocumentStore } from '@/stores'
import { chatService } from '@/services/chat'
import { copyToClipboard, formatTime } from '@/utils'
import type { ChatMessage } from '@/types'

const chatStore = useChatStore()
const documentStore = useDocumentStore()

// 组件状态
const currentQuestion = ref('')
const messagesContainer = ref<HTMLElement>()
const isWebSocketConnected = ref(false)

// 建议问题
const suggestedQuestions = ref([
  '这些文档主要讲了什么内容？',
  '有哪些重要的概念或定义？',
  '文档中提到了哪些关键信息？',
  '能否总结一下主要观点？'
])

onMounted(async () => {
  await initializeChat()
  setupWebSocketListeners()
})

onUnmounted(() => {
  chatService.clearWebSocketListeners()
  chatService.disconnectWebSocket()
})

// 监听消息变化，自动滚动到底部
watch(() => chatStore.messages.length, () => {
  nextTick(() => {
    scrollToBottom()
  })
})

// 初始化聊天
const initializeChat = async () => {
  try {
    // 检查是否有可用文档
    if (documentStore.completedDocuments.length === 0) {
      ElMessage.warning('请先上传并处理文档后再进行问答')
      return
    }

    // 初始化WebSocket连接
    await chatService.initializeWebSocket()
    isWebSocketConnected.value = true

    // 生成会话ID
    if (!chatStore.sessionId) {
      const sessionId = chatService.generateSessionId()
      chatStore.setSessionId(sessionId)
    }
  } catch (error) {
    console.error('Failed to initialize chat:', error)
    ElMessage.error('聊天功能初始化失败，请检查网络连接')
  }
}

// 设置WebSocket监听器
const setupWebSocketListeners = () => {
  // 监听连接状态变化
  chatService.onWebSocketConnectionChange((connected) => {
    isWebSocketConnected.value = connected
    if (connected) {
      ElMessage.success('WebSocket连接已恢复')
    } else {
      ElMessage.warning('WebSocket连接断开，正在尝试重连...')
    }
  })
}

// 发送问题
const handleSendQuestion = async () => {
  const question = currentQuestion.value.trim()
  if (!question || chatStore.isGenerating) return

  // 检查是否有可用文档
  if (documentStore.completedDocuments.length === 0) {
    ElMessage.warning('请先上传并处理文档后再进行问答')
    return
  }

  // 添加用户消息
  chatStore.addUserMessage(question)
  chatStore.setCurrentQuestion(question)
  chatStore.setGenerating(true)

  // 清空输入框
  currentQuestion.value = ''

  // 添加空的助手消息用于流式更新
  const assistantMessage = chatStore.addAssistantMessage()

  try {
    // 发送问题并处理流式响应
    await chatService.askQuestionStream(
      question,
      chatStore.sessionId || undefined,
      {
        onChunk: (chunk: string) => {
          // 追加内容到最后一条消息
          chatStore.appendToLastMessage(chunk)
        },
        onComplete: (response) => {
          // 更新最终响应和引用
          chatStore.updateLastMessage({
            content: response.answer,
            citations: response.citations
          })
          chatStore.setGenerating(false)
        },
        onError: (error) => {
          console.error('Chat error:', error)
          chatStore.updateLastMessage({
            content: '抱歉，生成回答时出现错误，请稍后重试。'
          })
          chatStore.setGenerating(false)
          ElMessage.error('生成回答失败')
        }
      }
    )
  } catch (error) {
    console.error('Failed to send question:', error)
    chatStore.updateLastMessage({
      content: '抱歉，发送问题时出现错误，请检查网络连接后重试。'
    })
    chatStore.setGenerating(false)
    ElMessage.error('发送问题失败')
  }
}

// 发送建议问题
const askSuggestedQuestion = (question: string) => {
  if (chatStore.isGenerating) return
  currentQuestion.value = question
  handleSendQuestion()
}

// 清空对话
const clearChat = async () => {
  try {
    await ElMessageBox.confirm(
      '确定要清空所有对话记录吗？此操作不可撤销。',
      '确认清空',
      {
        confirmButtonText: '清空',
        cancelButtonText: '取消',
        type: 'warning'
      }
    )

    chatStore.clearMessages()
    ElMessage.success('对话记录已清空')
  } catch (error) {
    // 用户取消操作
  }
}

// 复制消息
const copyMessage = async (content: string) => {
  const success = await copyToClipboard(content)
  if (success) {
    ElMessage.success('内容已复制到剪贴板')
  } else {
    ElMessage.error('复制失败')
  }
}

// 重新生成回答
const regenerateResponse = async (message: ChatMessage) => {
  if (chatStore.isGenerating) return

  // 找到对应的用户问题
  const messageIndex = chatStore.messages.findIndex(m => m.id === message.id)
  if (messageIndex === -1) return

  const userMessage = chatStore.messages[messageIndex - 1]
  if (!userMessage || userMessage.type !== 'user') return

  // 重新发送问题
  chatStore.setGenerating(true)
  
  // 清空当前回答
  chatStore.updateLastMessage({ content: '', citations: [] })

  try {
    await chatService.askQuestionStream(
      userMessage.content,
      chatStore.sessionId || undefined,
      {
        onChunk: (chunk: string) => {
          chatStore.appendToLastMessage(chunk)
        },
        onComplete: (response) => {
          chatStore.updateLastMessage({
            content: response.answer,
            citations: response.citations
          })
          chatStore.setGenerating(false)
        },
        onError: (error) => {
          console.error('Regenerate error:', error)
          chatStore.updateLastMessage({
            content: '抱歉，重新生成回答时出现错误，请稍后重试。'
          })
          chatStore.setGenerating(false)
          ElMessage.error('重新生成失败')
        }
      }
    )
  } catch (error) {
    console.error('Failed to regenerate:', error)
    chatStore.setGenerating(false)
    ElMessage.error('重新生成失败')
  }
}

// 格式化消息时间
const formatMessageTime = (timestamp: Date) => {
  return formatTime(timestamp)
}

// 格式化消息内容（支持简单的markdown）
const formatMessageContent = (content: string) => {
  return content
    .replace(/\*\*(.*?)\*\*/g, '<strong>$1</strong>')
    .replace(/\*(.*?)\*/g, '<em>$1</em>')
    .replace(/`(.*?)`/g, '<code>$1</code>')
    .replace(/\n/g, '<br>')
}

// 滚动到底部
const scrollToBottom = () => {
  if (messagesContainer.value) {
    messagesContainer.value.scrollTop = messagesContainer.value.scrollHeight
  }
}
</script>

<style scoped>
.chat-interface-page {
  max-width: 1200px;
  margin: 0 auto;
}

.connection-alert {
  margin-bottom: 16px;
}

.chat-container {
  display: flex;
  justify-content: center;
}

.chat-card {
  width: 100%;
  max-width: 900px;
  height: calc(100vh - 200px);
  display: flex;
  flex-direction: column;
}

.messages-container {
  flex: 1;
  overflow-y: auto;
  padding: 16px;
  min-height: 400px;
}

.empty-chat {
  text-align: center;
  padding: 60px 20px;
  color: #606266;
}

.empty-icon {
  color: #c0c4cc;
  margin-bottom: 20px;
}

.empty-chat h3 {
  margin: 20px 0 10px;
  font-size: 20px;
}

.empty-chat p {
  margin-bottom: 30px;
  color: #909399;
}

.suggested-questions {
  max-width: 500px;
  margin: 0 auto;
}

.suggested-questions h4 {
  margin-bottom: 16px;
  color: #606266;
  font-size: 14px;
}

.question-chips {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  justify-content: center;
}

.question-chip {
  cursor: pointer;
  transition: all 0.3s ease;
}

.question-chip:hover {
  background-color: #409eff;
  color: white;
}

.messages-list {
  display: flex;
  flex-direction: column;
  gap: 24px;
}

.message-item {
  display: flex;
  gap: 12px;
  align-items: flex-start;
}

.user-message {
  flex-direction: row-reverse;
}

.user-message .message-content {
  text-align: right;
}

.message-avatar {
  flex-shrink: 0;
}

.message-content {
  flex: 1;
  max-width: calc(100% - 50px);
}

.message-header {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 8px;
  font-size: 12px;
  color: #909399;
}

.user-message .message-header {
  justify-content: flex-end;
}

.message-sender {
  font-weight: 500;
}

.message-body {
  background-color: #f5f7fa;
  padding: 12px 16px;
  border-radius: 12px;
  margin-bottom: 8px;
}

.user-message .message-body {
  background-color: #409eff;
  color: white;
}

.message-text {
  line-height: 1.6;
  word-wrap: break-word;
}

.message-citations {
  margin-top: 12px;
}

.message-actions {
  display: flex;
  gap: 8px;
  opacity: 0;
  transition: opacity 0.3s ease;
}

.message-item:hover .message-actions {
  opacity: 1;
}

.user-message .message-actions {
  justify-content: flex-end;
}

.generating-indicator {
  display: flex;
  gap: 12px;
  align-items: center;
}

.generating-content {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 12px 16px;
  background-color: #f5f7fa;
  border-radius: 12px;
}

.generating-dots {
  display: flex;
  gap: 4px;
}

.generating-dots span {
  width: 6px;
  height: 6px;
  background-color: #409eff;
  border-radius: 50%;
  animation: bounce 1.4s ease-in-out infinite both;
}

.generating-dots span:nth-child(1) { animation-delay: -0.32s; }
.generating-dots span:nth-child(2) { animation-delay: -0.16s; }

.generating-text {
  font-size: 14px;
  color: #606266;
}

.input-area {
  border-top: 1px solid #ebeef5;
  padding: 16px;
}

.input-container {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.question-input {
  resize: none;
}

.input-actions {
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.input-tips {
  font-size: 12px;
  color: #909399;
}

@keyframes bounce {
  0%, 80%, 100% {
    transform: scale(0);
  }
  40% {
    transform: scale(1);
  }
}

@media (max-width: 768px) {
  .chat-card {
    height: calc(100vh - 160px);
  }

  .message-item {
    gap: 8px;
  }

  .message-content {
    max-width: calc(100% - 40px);
  }

  .input-actions {
    flex-direction: column;
    gap: 8px;
    align-items: stretch;
  }

  .question-chips {
    justify-content: flex-start;
  }
}
</style>