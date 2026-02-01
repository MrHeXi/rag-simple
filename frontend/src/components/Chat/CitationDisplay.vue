<template>
  <div class="citation-display">
    <div class="citation-header">
      <el-icon class="citation-icon">
        <Link />
      </el-icon>
      <span class="citation-title">参考来源 ({{ citations.length }})</span>
    </div>

    <div class="citations-list">
      <div 
        v-for="(citation, index) in citations" 
        :key="citation.chunkId"
        class="citation-item"
        @click="showCitationDetail(citation)"
      >
        <div class="citation-number">{{ index + 1 }}</div>
        <div class="citation-content">
          <div class="citation-document">
            <el-icon class="document-icon">
              <Document />
            </el-icon>
            <span class="document-name">{{ citation.documentName }}</span>
          </div>
          <div class="citation-preview">
            {{ truncateContent(citation.content) }}
          </div>
          <div class="citation-meta">
            <span class="relevance-score">
              相关度: {{ formatRelevanceScore(citation.relevanceScore) }}
            </span>
            <span class="position-info">
              位置: {{ citation.startPosition }}-{{ citation.endPosition }}
            </span>
          </div>
        </div>
        <div class="citation-actions">
          <el-button 
            type="primary" 
            text 
            size="small"
            @click.stop="copyCitation(citation)"
          >
            <el-icon><CopyDocument /></el-icon>
          </el-button>
          <el-button 
            type="primary" 
            text 
            size="small"
            @click.stop="showCitationDetail(citation)"
          >
            <el-icon><View /></el-icon>
          </el-button>
        </div>
      </div>
    </div>

    <!-- 引用详情对话框 -->
    <el-dialog
      v-model="showDetailDialog"
      :title="selectedCitation?.documentName"
      width="70%"
      :before-close="closeDetailDialog"
    >
      <div v-if="selectedCitation" class="citation-detail">
        <el-descriptions :column="2" border class="citation-info">
          <el-descriptions-item label="文档名称">
            {{ selectedCitation.documentName }}
          </el-descriptions-item>
          <el-descriptions-item label="相关度评分">
            <el-tag :type="getRelevanceType(selectedCitation.relevanceScore)">
              {{ formatRelevanceScore(selectedCitation.relevanceScore) }}
            </el-tag>
          </el-descriptions-item>
          <el-descriptions-item label="文档位置">
            {{ selectedCitation.startPosition }} - {{ selectedCitation.endPosition }}
          </el-descriptions-item>
          <el-descriptions-item label="片段ID">
            <el-tag size="small">{{ selectedCitation.chunkId }}</el-tag>
          </el-descriptions-item>
        </el-descriptions>

        <div class="citation-full-content">
          <h4>完整内容</h4>
          <div class="content-box">
            <p class="content-text">{{ selectedCitation.content }}</p>
          </div>
        </div>

        <div class="citation-actions-bar">
          <el-button 
            type="primary" 
            @click="copyCitation(selectedCitation)"
          >
            <el-icon><CopyDocument /></el-icon>
            复制内容
          </el-button>
          <el-button 
            @click="highlightInDocument(selectedCitation)"
            :disabled="true"
          >
            <el-icon><Position /></el-icon>
            在文档中定位
          </el-button>
        </div>
      </div>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { ElMessage } from 'element-plus'
import { 
  Link, Document, CopyDocument, View, Position 
} from '@element-plus/icons-vue'
import { copyToClipboard, truncateText } from '@/utils'
import type { Citation } from '@/types'

interface Props {
  citations: Citation[]
}

defineProps<Props>()

// 组件状态
const showDetailDialog = ref(false)
const selectedCitation = ref<Citation | null>(null)

// 显示引用详情
const showCitationDetail = (citation: Citation) => {
  selectedCitation.value = citation
  showDetailDialog.value = true
}

// 关闭详情对话框
const closeDetailDialog = () => {
  showDetailDialog.value = false
  selectedCitation.value = null
}

// 复制引用内容
const copyCitation = async (citation: Citation) => {
  const content = `来源：${citation.documentName}\n内容：${citation.content}\n位置：${citation.startPosition}-${citation.endPosition}`
  const success = await copyToClipboard(content)
  
  if (success) {
    ElMessage.success('引用内容已复制到剪贴板')
  } else {
    ElMessage.error('复制失败')
  }
}

// 在文档中高亮显示（暂未实现）
const highlightInDocument = (citation: Citation) => {
  ElMessage.info('文档定位功能正在开发中')
}

// 截断内容
const truncateContent = (content: string) => {
  return truncateText(content, 100)
}

// 格式化相关度分数
const formatRelevanceScore = (score: number) => {
  return `${(score * 100).toFixed(1)}%`
}

// 获取相关度类型
const getRelevanceType = (score: number) => {
  if (score >= 0.8) return 'success'
  if (score >= 0.6) return 'warning'
  return 'info'
}
</script>

<style scoped>
.citation-display {
  margin-top: 16px;
  padding: 12px;
  background-color: rgba(64, 158, 255, 0.05);
  border: 1px solid rgba(64, 158, 255, 0.2);
  border-radius: 8px;
}

.citation-header {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 12px;
  font-size: 14px;
  font-weight: 500;
  color: #409eff;
}

.citation-icon {
  font-size: 16px;
}

.citations-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.citation-item {
  display: flex;
  align-items: flex-start;
  gap: 12px;
  padding: 12px;
  background-color: white;
  border: 1px solid #ebeef5;
  border-radius: 6px;
  cursor: pointer;
  transition: all 0.3s ease;
}

.citation-item:hover {
  border-color: #409eff;
  box-shadow: 0 2px 8px rgba(64, 158, 255, 0.1);
}

.citation-number {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 24px;
  height: 24px;
  background-color: #409eff;
  color: white;
  border-radius: 50%;
  font-size: 12px;
  font-weight: 500;
  flex-shrink: 0;
}

.citation-content {
  flex: 1;
  min-width: 0;
}

.citation-document {
  display: flex;
  align-items: center;
  gap: 6px;
  margin-bottom: 6px;
  font-size: 13px;
  font-weight: 500;
  color: #303133;
}

.document-icon {
  font-size: 14px;
  color: #409eff;
}

.document-name {
  truncate: ellipsis;
  overflow: hidden;
  white-space: nowrap;
}

.citation-preview {
  font-size: 12px;
  color: #606266;
  line-height: 1.4;
  margin-bottom: 6px;
}

.citation-meta {
  display: flex;
  gap: 12px;
  font-size: 11px;
  color: #909399;
}

.citation-actions {
  display: flex;
  gap: 4px;
  opacity: 0;
  transition: opacity 0.3s ease;
}

.citation-item:hover .citation-actions {
  opacity: 1;
}

.citation-detail {
  padding: 16px 0;
}

.citation-info {
  margin-bottom: 20px;
}

.citation-full-content h4 {
  margin: 0 0 12px;
  font-size: 16px;
  color: #303133;
}

.content-box {
  padding: 16px;
  background-color: #f5f7fa;
  border-radius: 6px;
  border-left: 4px solid #409eff;
}

.content-text {
  margin: 0;
  line-height: 1.6;
  color: #606266;
  white-space: pre-wrap;
}

.citation-actions-bar {
  margin-top: 20px;
  display: flex;
  gap: 12px;
  justify-content: flex-end;
}

@media (max-width: 768px) {
  .citation-item {
    flex-direction: column;
    gap: 8px;
  }

  .citation-actions {
    opacity: 1;
    align-self: flex-end;
  }

  .citation-meta {
    flex-direction: column;
    gap: 4px;
  }

  .citation-actions-bar {
    flex-direction: column;
  }
}
</style>