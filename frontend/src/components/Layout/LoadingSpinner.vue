<template>
  <div class="loading-container" :class="{ 'full-screen': fullScreen }">
    <el-loading
      :text="text"
      :spinner="spinner"
      :background="background"
      :element-loading-text="text"
      :element-loading-spinner="spinner"
      :element-loading-background="background"
      v-loading="loading"
    >
      <div v-if="!fullScreen" class="loading-content">
        <el-icon class="loading-icon" :size="size">
          <Loading />
        </el-icon>
        <p v-if="text" class="loading-text">{{ text }}</p>
      </div>
    </el-loading>
  </div>
</template>

<script setup lang="ts">
import { Loading } from '@element-plus/icons-vue'

interface Props {
  loading?: boolean
  text?: string
  spinner?: string
  background?: string
  fullScreen?: boolean
  size?: number
}

withDefaults(defineProps<Props>(), {
  loading: true,
  text: '加载中...',
  background: 'rgba(0, 0, 0, 0.7)',
  fullScreen: false,
  size: 32
})
</script>

<style scoped>
.loading-container {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  min-height: 200px;
}

.loading-container.full-screen {
  position: fixed;
  top: 0;
  left: 0;
  right: 0;
  bottom: 0;
  z-index: 9999;
  background-color: rgba(0, 0, 0, 0.7);
  min-height: 100vh;
}

.loading-content {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 16px;
}

.loading-icon {
  color: #409eff;
  animation: rotate 2s linear infinite;
}

.loading-text {
  margin: 0;
  color: #606266;
  font-size: 14px;
}

@keyframes rotate {
  from {
    transform: rotate(0deg);
  }
  to {
    transform: rotate(360deg);
  }
}
</style>