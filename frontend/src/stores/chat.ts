import { defineStore } from 'pinia'
import { ref, computed } from 'vue'
import type { ChatMessage, Citation } from '@/types'

export const useChatStore = defineStore('chat', () => {
  const messages = ref<ChatMessage[]>([])
  const currentQuestion = ref('')
  const isGenerating = ref(false)
  const sessionId = ref<string | null>(null)

  const messageCount = computed(() => messages.value.length)
  const lastMessage = computed(() => 
    messages.value.length > 0 ? messages.value[messages.value.length - 1] : null
  )

  const addMessage = (message: ChatMessage) => {
    messages.value.push(message)
  }

  const updateLastMessage = (updates: Partial<ChatMessage>) => {
    if (messages.value.length > 0) {
      const lastIndex = messages.value.length - 1
      messages.value[lastIndex] = { ...messages.value[lastIndex], ...updates }
    }
  }

  const appendToLastMessage = (content: string) => {
    if (messages.value.length > 0) {
      const lastIndex = messages.value.length - 1
      const lastMessage = messages.value[lastIndex]
      if (lastMessage.type === 'assistant') {
        lastMessage.content += content
      }
    }
  }

  const setCurrentQuestion = (question: string) => {
    currentQuestion.value = question
  }

  const setGenerating = (generating: boolean) => {
    isGenerating.value = generating
  }

  const setSessionId = (id: string) => {
    sessionId.value = id
  }

  const clearMessages = () => {
    messages.value = []
  }

  const addUserMessage = (content: string) => {
    const message: ChatMessage = {
      id: Date.now().toString(),
      type: 'user',
      content,
      timestamp: new Date(),
      citations: []
    }
    addMessage(message)
    return message
  }

  const addAssistantMessage = (content: string = '', citations: Citation[] = []) => {
    const message: ChatMessage = {
      id: Date.now().toString(),
      type: 'assistant',
      content,
      timestamp: new Date(),
      citations
    }
    addMessage(message)
    return message
  }

  return {
    messages,
    currentQuestion,
    isGenerating,
    sessionId,
    messageCount,
    lastMessage,
    addMessage,
    updateLastMessage,
    appendToLastMessage,
    setCurrentQuestion,
    setGenerating,
    setSessionId,
    clearMessages,
    addUserMessage,
    addAssistantMessage
  }
})