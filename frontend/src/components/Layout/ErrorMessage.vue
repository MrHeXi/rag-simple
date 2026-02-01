<template>
  <div class="error-container">
    <el-alert
      :title="title"
      :description="description"
      :type="type"
      :closable="closable"
      :show-icon="showIcon"
      :center="center"
      @close="handleClose"
    >
      <template #default v-if="$slots.default">
        <slot></slot>
      </template>
    </el-alert>
    
    <div v-if="showRetry" class="error-actions">
      <el-button type="primary" @click="handleRetry">
        <el-icon><Refresh /></el-icon>
        重试
      </el-button>
    </div>
  </div>
</template>

<script setup lang="ts">
import { Refresh } from '@element-plus/icons-vue'

interface Props {
  title?: string
  description?: string
  type?: 'success' | 'warning' | 'info' | 'error'
  closable?: boolean
  showIcon?: boolean
  center?: boolean
  showRetry?: boolean
}

interface Emits {
  (e: 'close'): void
  (e: 'retry'): void
}

withDefaults(defineProps<Props>(), {
  title: '出现错误',
  type: 'error',
  closable: true,
  showIcon: true,
  center: false,
  showRetry: false
})

const emit = defineEmits<Emits>()

const handleClose = () => {
  emit('close')
}

const handleRetry = () => {
  emit('retry')
}
</script>

<style scoped>
.error-container {
  margin: 16px 0;
}

.error-actions {
  margin-top: 16px;
  text-align: center;
}
</style>