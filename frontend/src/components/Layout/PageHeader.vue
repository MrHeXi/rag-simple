<template>
  <div class="page-header">
    <div class="header-content">
      <div class="title-section">
        <el-icon class="title-icon" :size="24">
          <component :is="icon" />
        </el-icon>
        <h2 class="page-title">{{ title }}</h2>
      </div>
      <div class="description-section" v-if="description">
        <p class="page-description">{{ description }}</p>
      </div>
    </div>
    <div class="actions-section" v-if="$slots.actions">
      <slot name="actions"></slot>
    </div>
  </div>
</template>

<script setup lang="ts">
interface Props {
  title: string
  description?: string
  icon?: string
}

withDefaults(defineProps<Props>(), {
  icon: 'Document'
})
</script>

<style scoped>
.page-header {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  margin-bottom: 24px;
  padding: 20px 0;
  border-bottom: 1px solid #e4e7ed;
}

.header-content {
  flex: 1;
}

.title-section {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 8px;
}

.title-icon {
  color: #409eff;
}

.page-title {
  margin: 0;
  font-size: 24px;
  font-weight: 600;
  color: #303133;
}

.description-section {
  margin-left: 36px;
}

.page-description {
  margin: 0;
  color: #606266;
  font-size: 14px;
  line-height: 1.5;
}

.actions-section {
  display: flex;
  gap: 12px;
  align-items: center;
}

@media (max-width: 768px) {
  .page-header {
    flex-direction: column;
    gap: 16px;
  }

  .actions-section {
    width: 100%;
    justify-content: flex-end;
  }
}
</style>