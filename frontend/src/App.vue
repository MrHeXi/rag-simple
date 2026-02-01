<template>
  <div id="app">
    <!-- 全局错误通知组件 -->
    <ErrorNotification />
    
    <el-container class="app-container">
      <el-header class="app-header">
        <div class="header-content">
          <h1 class="app-title">
            <el-icon><Document /></el-icon>
            RAG知识库系统
          </h1>
          <nav class="nav-menu">
            <el-menu
              :default-active="$route.path"
              mode="horizontal"
              router
              class="nav-menu-items"
            >
              <el-menu-item index="/upload">
                <el-icon><Upload /></el-icon>
                文档上传
              </el-menu-item>
              <el-menu-item index="/chat">
                <el-icon><ChatDotRound /></el-icon>
                智能问答
              </el-menu-item>
            </el-menu>
          </nav>
        </div>
      </el-header>
      
      <el-main class="app-main">
        <router-view />
      </el-main>
      
      <el-footer class="app-footer">
        <p>&copy; 2024 RAG知识库系统 - 本地化智能问答解决方案</p>
      </el-footer>
    </el-container>
  </div>
</template>

<script setup lang="ts">
import { Document, Upload, ChatDotRound } from '@element-plus/icons-vue'
import ErrorNotification from '@/components/Layout/ErrorNotification.vue'
</script>

<style scoped>
.app-container {
  min-height: 100vh;
}

.app-header {
  background-color: #409eff;
  color: white;
  padding: 0;
}

.header-content {
  display: flex;
  justify-content: space-between;
  align-items: center;
  height: 100%;
  padding: 0 20px;
}

.app-title {
  margin: 0;
  display: flex;
  align-items: center;
  gap: 10px;
  font-size: 24px;
  font-weight: 600;
}

.nav-menu {
  display: flex;
  align-items: center;
}

.nav-menu-items {
  background-color: transparent;
  border-bottom: none;
}

.nav-menu-items .el-menu-item {
  color: white;
  border-bottom: 2px solid transparent;
}

.nav-menu-items .el-menu-item:hover,
.nav-menu-items .el-menu-item.is-active {
  background-color: rgba(255, 255, 255, 0.1);
  border-bottom-color: white;
  color: white;
}

.app-main {
  padding: 20px;
  background-color: #f5f7fa;
  min-height: calc(100vh - 120px);
}

.app-footer {
  background-color: #303133;
  color: #909399;
  text-align: center;
  padding: 20px;
}

.app-footer p {
  margin: 0;
}
</style>

<style>
body {
  margin: 0;
  font-family: 'Helvetica Neue', Helvetica, 'PingFang SC', 'Hiragino Sans GB', 'Microsoft YaHei', '微软雅黑', Arial, sans-serif;
}

#app {
  width: 100%;
  height: 100%;
}
</style>