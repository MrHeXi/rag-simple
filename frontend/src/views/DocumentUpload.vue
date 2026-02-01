<template>
  <div class="document-upload-page">
    <PageHeader
      title="文档上传"
      description="上传PDF或DOCX文档到知识库，系统将自动解析并建立索引"
      icon="Upload"
    >
      <template #actions>
        <el-button 
          type="primary" 
          @click="triggerFileSelect"
          :loading="uploading"
          :disabled="uploading"
        >
          <el-icon><Plus /></el-icon>
          选择文件
        </el-button>
      </template>
    </PageHeader>

    <!-- 文件上传区域 -->
    <div class="upload-section">
      <el-card class="upload-card">
        <div 
          class="upload-area"
          :class="{ 'drag-over': dragOver, 'uploading': uploading }"
          @drop="handleDrop"
          @dragover="handleDragOver"
          @dragenter="handleDragEnter"
          @dragleave="handleDragLeave"
          @click="triggerFileSelect"
        >
          <input
            ref="fileInput"
            type="file"
            accept=".pdf,.docx"
            multiple
            @change="handleFileSelect"
            style="display: none"
          />
          
          <div v-if="!uploading" class="upload-content">
            <el-icon :size="64" class="upload-icon">
              <Upload />
            </el-icon>
            <h3>拖拽文件到此处或点击选择</h3>
            <p class="upload-tips">
              支持PDF和DOCX格式，单个文件最大50MB
            </p>
          </div>

          <div v-else class="uploading-content">
            <el-icon :size="48" class="uploading-icon">
              <Loading />
            </el-icon>
            <h3>正在上传文件...</h3>
            <el-progress 
              :percentage="uploadProgress" 
              :stroke-width="8"
              class="upload-progress"
            />
            <p class="upload-filename">{{ currentUploadFile?.name }}</p>
          </div>
        </div>
      </el-card>
    </div>

    <!-- 文档列表 -->
    <div class="documents-section">
      <el-card>
        <template #header>
          <div class="card-header">
            <span class="header-title">
              <el-icon><Document /></el-icon>
              已上传文档 ({{ documentStore.documentCount }})
            </span>
            <el-button 
              v-if="documentStore.documentCount > 0"
              type="danger" 
              text 
              @click="handleClearAll"
            >
              <el-icon><Delete /></el-icon>
              清空全部
            </el-button>
          </div>
        </template>

        <div v-if="documentStore.documentCount === 0" class="empty-state">
          <el-empty description="暂无上传的文档" />
        </div>

        <div v-else class="documents-list">
          <div 
            v-for="document in documentStore.documents" 
            :key="document.id"
            class="document-item"
          >
            <div class="document-info">
              <div class="document-icon">
                <el-icon :size="24">
                  <component :is="getDocumentIcon(document.contentType)" />
                </el-icon>
              </div>
              
              <div class="document-details">
                <div class="document-name">{{ document.filename }}</div>
                <div class="document-meta">
                  <span class="file-size">{{ formatFileSize(document.fileSize) }}</span>
                  <span class="upload-time">{{ formatUploadTime(document.uploadTime) }}</span>
                  <span class="chunk-count" v-if="document.totalChunks > 0">
                    {{ document.totalChunks }} 个片段
                  </span>
                </div>
              </div>
            </div>

            <div class="document-status">
              <el-tag 
                :type="getStatusType(document.status)"
                :effect="document.status === 'PROCESSING' ? 'plain' : 'light'"
              >
                <el-icon v-if="document.status === 'PROCESSING'" class="rotating">
                  <Loading />
                </el-icon>
                {{ getStatusText(document.status) }}
              </el-tag>
            </div>

            <div class="document-actions">
              <el-button 
                type="primary" 
                text 
                @click="viewDocument(document)"
                :disabled="document.status !== 'COMPLETED'"
              >
                <el-icon><View /></el-icon>
                查看
              </el-button>
              <el-button 
                type="danger" 
                text 
                @click="deleteDocument(document)"
              >
                <el-icon><Delete /></el-icon>
                删除
              </el-button>
            </div>
          </div>
        </div>
      </el-card>
    </div>

    <!-- 文档详情对话框 -->
    <el-dialog
      v-model="showDocumentDetail"
      :title="selectedDocument?.filename"
      width="60%"
      :before-close="closeDocumentDetail"
    >
      <div v-if="selectedDocument" class="document-detail">
        <el-descriptions :column="2" border>
          <el-descriptions-item label="文件名">
            {{ selectedDocument.filename }}
          </el-descriptions-item>
          <el-descriptions-item label="文件大小">
            {{ formatFileSize(selectedDocument.fileSize) }}
          </el-descriptions-item>
          <el-descriptions-item label="文件类型">
            {{ selectedDocument.contentType }}
          </el-descriptions-item>
          <el-descriptions-item label="上传时间">
            {{ formatUploadTime(selectedDocument.uploadTime) }}
          </el-descriptions-item>
          <el-descriptions-item label="处理状态">
            <el-tag :type="getStatusType(selectedDocument.status)">
              {{ getStatusText(selectedDocument.status) }}
            </el-tag>
          </el-descriptions-item>
          <el-descriptions-item label="文档片段">
            {{ selectedDocument.totalChunks }} 个
          </el-descriptions-item>
        </el-descriptions>
      </div>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted, onUnmounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { 
  Upload, Plus, Document, Delete, View, Loading 
} from '@element-plus/icons-vue'
import PageHeader from '@/components/Layout/PageHeader.vue'
import { useDocumentStore } from '@/stores'
import { documentService } from '@/services/document'
import { formatFileSize, formatTime } from '@/utils'
import type { DocumentMetadata } from '@/types'

const documentStore = useDocumentStore()

// 上传相关状态
const fileInput = ref<HTMLInputElement>()
const uploading = ref(false)
const uploadProgress = ref(0)
const currentUploadFile = ref<File | null>(null)
const dragOver = ref(false)

// 文档详情对话框
const showDocumentDetail = ref(false)
const selectedDocument = ref<DocumentMetadata | null>(null)

// 轮询定时器
let statusPollingTimer: NodeJS.Timeout | null = null

onMounted(() => {
  loadDocuments()
  startStatusPolling()
})

onUnmounted(() => {
  stopStatusPolling()
})

// 加载文档列表
const loadDocuments = async () => {
  try {
    const documents = await documentService.getDocuments()
    documentStore.clearDocuments()
    documents.forEach(doc => documentStore.addDocument(doc))
  } catch (error) {
    console.error('Failed to load documents:', error)
    ElMessage.error('加载文档列表失败')
  }
}

// 开始状态轮询
const startStatusPolling = () => {
  statusPollingTimer = setInterval(async () => {
    const processingDocs = documentStore.processingDocuments
    if (processingDocs.length > 0) {
      for (const doc of processingDocs) {
        try {
          const status = await documentService.getProcessingStatus(doc.id)
          if (status !== doc.status) {
            documentStore.updateDocument(doc.id, { status })
            if (status === 'COMPLETED') {
              ElMessage.success(`文档 "${doc.filename}" 处理完成`)
            } else if (status === 'FAILED') {
              ElMessage.error(`文档 "${doc.filename}" 处理失败`)
            }
          }
        } catch (error) {
          console.error('Failed to check status:', error)
        }
      }
    }
  }, 3000) // 每3秒检查一次
}

// 停止状态轮询
const stopStatusPolling = () => {
  if (statusPollingTimer) {
    clearInterval(statusPollingTimer)
    statusPollingTimer = null
  }
}

// 触发文件选择
const triggerFileSelect = () => {
  if (!uploading.value) {
    fileInput.value?.click()
  }
}

// 处理文件选择
const handleFileSelect = (event: Event) => {
  const target = event.target as HTMLInputElement
  const files = target.files
  if (files && files.length > 0) {
    handleFiles(Array.from(files))
  }
  // 清空input值，允许重复选择同一文件
  target.value = ''
}

// 处理拖拽
const handleDragOver = (event: DragEvent) => {
  event.preventDefault()
  dragOver.value = true
}

const handleDragEnter = (event: DragEvent) => {
  event.preventDefault()
  dragOver.value = true
}

const handleDragLeave = (event: DragEvent) => {
  event.preventDefault()
  // 只有当离开整个拖拽区域时才设置为false
  const rect = (event.currentTarget as HTMLElement).getBoundingClientRect()
  const x = event.clientX
  const y = event.clientY
  
  if (x < rect.left || x > rect.right || y < rect.top || y > rect.bottom) {
    dragOver.value = false
  }
}

const handleDrop = (event: DragEvent) => {
  event.preventDefault()
  dragOver.value = false
  
  const files = event.dataTransfer?.files
  if (files && files.length > 0) {
    handleFiles(Array.from(files))
  }
}

// 处理文件上传
const handleFiles = async (files: File[]) => {
  if (uploading.value) return

  // 验证文件
  const validFiles: File[] = []
  for (const file of files) {
    const validation = documentService.validateFile(file)
    if (validation.valid) {
      validFiles.push(file)
    } else {
      ElMessage.error(`文件 "${file.name}": ${validation.message}`)
    }
  }

  if (validFiles.length === 0) return

  // 逐个上传文件
  for (const file of validFiles) {
    await uploadSingleFile(file)
  }
}

// 上传单个文件
const uploadSingleFile = async (file: File) => {
  uploading.value = true
  uploadProgress.value = 0
  currentUploadFile.value = file

  try {
    const response = await documentService.uploadFile(file, (progress) => {
      uploadProgress.value = progress
    })

    if (response.success && response.documentId) {
      ElMessage.success(`文件 "${file.name}" 上传成功`)
      
      // 添加到文档列表
      const newDocument: DocumentMetadata = {
        id: response.documentId,
        filename: file.name,
        contentType: file.type,
        fileSize: file.size,
        uploadTime: new Date().toISOString(),
        status: 'PENDING',
        checksum: '',
        totalChunks: 0
      }
      documentStore.addDocument(newDocument)
    } else {
      throw new Error(response.message || '上传失败')
    }
  } catch (error: any) {
    console.error('Upload failed:', error)
    ElMessage.error(`文件 "${file.name}" 上传失败: ${error.message || '未知错误'}`)
  } finally {
    uploading.value = false
    uploadProgress.value = 0
    currentUploadFile.value = null
  }
}

// 查看文档详情
const viewDocument = (document: DocumentMetadata) => {
  selectedDocument.value = document
  showDocumentDetail.value = true
}

// 关闭文档详情
const closeDocumentDetail = () => {
  showDocumentDetail.value = false
  selectedDocument.value = null
}

// 删除文档
const deleteDocument = async (document: DocumentMetadata) => {
  try {
    await ElMessageBox.confirm(
      `确定要删除文档 "${document.filename}" 吗？此操作不可撤销。`,
      '确认删除',
      {
        confirmButtonText: '删除',
        cancelButtonText: '取消',
        type: 'warning'
      }
    )

    await documentService.deleteDocument(document.id)
    documentStore.removeDocument(document.id)
    ElMessage.success('文档删除成功')
  } catch (error: any) {
    if (error !== 'cancel') {
      console.error('Delete failed:', error)
      ElMessage.error('删除文档失败')
    }
  }
}

// 清空所有文档
const handleClearAll = async () => {
  try {
    await ElMessageBox.confirm(
      '确定要删除所有文档吗？此操作不可撤销。',
      '确认清空',
      {
        confirmButtonText: '清空',
        cancelButtonText: '取消',
        type: 'warning'
      }
    )

    const documents = [...documentStore.documents]
    for (const doc of documents) {
      try {
        await documentService.deleteDocument(doc.id)
        documentStore.removeDocument(doc.id)
      } catch (error) {
        console.error(`Failed to delete document ${doc.id}:`, error)
      }
    }
    
    ElMessage.success('所有文档已清空')
  } catch (error) {
    if (error !== 'cancel') {
      console.error('Clear all failed:', error)
      ElMessage.error('清空文档失败')
    }
  }
}

// 获取文档图标
const getDocumentIcon = (contentType: string) => {
  return documentService.getFileIcon(contentType)
}

// 获取状态类型
const getStatusType = (status: string) => {
  return documentService.getStatusColor(status as any)
}

// 获取状态文本
const getStatusText = (status: string) => {
  return documentService.getStatusText(status as any)
}

// 格式化上传时间
const formatUploadTime = (time: string) => {
  return formatTime(new Date(time))
}
</script>

<style scoped>
.document-upload-page {
  max-width: 1200px;
  margin: 0 auto;
}

.upload-section {
  margin-bottom: 24px;
}

.upload-card {
  border: 2px dashed #dcdfe6;
  transition: all 0.3s ease;
}

.upload-area {
  padding: 40px 20px;
  text-align: center;
  cursor: pointer;
  transition: all 0.3s ease;
  min-height: 200px;
  display: flex;
  align-items: center;
  justify-content: center;
}

.upload-area:hover {
  border-color: #409eff;
  background-color: #f5f7fa;
}

.upload-area.drag-over {
  border-color: #409eff;
  background-color: #ecf5ff;
}

.upload-area.uploading {
  cursor: not-allowed;
}

.upload-content {
  color: #606266;
}

.upload-icon {
  color: #c0c4cc;
  margin-bottom: 16px;
}

.upload-content h3 {
  margin: 16px 0 8px;
  font-size: 18px;
  font-weight: 500;
}

.upload-tips {
  margin: 0;
  font-size: 14px;
  color: #909399;
}

.uploading-content {
  color: #409eff;
}

.uploading-icon {
  margin-bottom: 16px;
  animation: rotate 2s linear infinite;
}

.uploading-content h3 {
  margin: 16px 0;
  font-size: 18px;
  font-weight: 500;
}

.upload-progress {
  width: 300px;
  margin: 16px auto;
}

.upload-filename {
  margin: 8px 0 0;
  font-size: 14px;
  color: #909399;
}

.documents-section {
  margin-top: 24px;
}

.card-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.header-title {
  display: flex;
  align-items: center;
  gap: 8px;
  font-weight: 600;
}

.empty-state {
  padding: 40px 0;
}

.documents-list {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.document-item {
  display: flex;
  align-items: center;
  padding: 16px;
  border: 1px solid #ebeef5;
  border-radius: 8px;
  transition: all 0.3s ease;
}

.document-item:hover {
  border-color: #409eff;
  box-shadow: 0 2px 8px rgba(64, 158, 255, 0.1);
}

.document-info {
  display: flex;
  align-items: center;
  flex: 1;
  gap: 12px;
}

.document-icon {
  color: #409eff;
}

.document-details {
  flex: 1;
}

.document-name {
  font-weight: 500;
  color: #303133;
  margin-bottom: 4px;
}

.document-meta {
  display: flex;
  gap: 16px;
  font-size: 12px;
  color: #909399;
}

.document-status {
  margin: 0 16px;
}

.document-actions {
  display: flex;
  gap: 8px;
}

.document-detail {
  padding: 16px 0;
}

.rotating {
  animation: rotate 2s linear infinite;
}

@keyframes rotate {
  from {
    transform: rotate(0deg);
  }
  to {
    transform: rotate(360deg);
  }
}

@media (max-width: 768px) {
  .document-item {
    flex-direction: column;
    align-items: flex-start;
    gap: 12px;
  }

  .document-info {
    width: 100%;
  }

  .document-status,
  .document-actions {
    width: 100%;
    justify-content: flex-end;
  }

  .upload-progress {
    width: 100%;
  }
}
</style>