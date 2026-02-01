import { defineStore } from 'pinia'
import { ref, computed } from 'vue'
import type { DocumentMetadata, UploadProgress } from '@/types'

export const useDocumentStore = defineStore('document', () => {
  const documents = ref<DocumentMetadata[]>([])
  const uploadProgress = ref<UploadProgress | null>(null)
  const currentDocument = ref<DocumentMetadata | null>(null)

  const documentCount = computed(() => documents.value.length)
  const processingDocuments = computed(() => 
    documents.value.filter(doc => doc.status === 'PROCESSING')
  )
  const completedDocuments = computed(() => 
    documents.value.filter(doc => doc.status === 'COMPLETED')
  )

  const addDocument = (document: DocumentMetadata) => {
    documents.value.push(document)
  }

  const updateDocument = (id: string, updates: Partial<DocumentMetadata>) => {
    const index = documents.value.findIndex(doc => doc.id === id)
    if (index !== -1) {
      documents.value[index] = { ...documents.value[index], ...updates }
    }
  }

  const removeDocument = (id: string) => {
    const index = documents.value.findIndex(doc => doc.id === id)
    if (index !== -1) {
      documents.value.splice(index, 1)
    }
  }

  const setUploadProgress = (progress: UploadProgress | null) => {
    uploadProgress.value = progress
  }

  const setCurrentDocument = (document: DocumentMetadata | null) => {
    currentDocument.value = document
  }

  const clearDocuments = () => {
    documents.value = []
  }

  return {
    documents,
    uploadProgress,
    currentDocument,
    documentCount,
    processingDocuments,
    completedDocuments,
    addDocument,
    updateDocument,
    removeDocument,
    setUploadProgress,
    setCurrentDocument,
    clearDocuments
  }
})