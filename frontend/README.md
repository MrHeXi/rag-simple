# RAG知识库系统 - 前端应用

基于Vue3的RAG知识库系统前端应用，提供文档上传和智能问答功能。

## 技术栈

- **Vue 3** - 渐进式JavaScript框架
- **TypeScript** - 类型安全的JavaScript超集
- **Vite** - 快速的前端构建工具
- **Element Plus** - Vue 3组件库
- **Pinia** - Vue状态管理库
- **Vue Router** - Vue官方路由管理器
- **Axios** - HTTP客户端
- **Socket.IO** - WebSocket通信

## 项目结构

```
frontend/
├── src/
│   ├── components/          # 可复用组件
│   │   └── Layout/         # 布局组件
│   ├── views/              # 页面组件
│   ├── stores/             # Pinia状态管理
│   ├── services/           # API服务
│   ├── types/              # TypeScript类型定义
│   ├── utils/              # 工具函数
│   ├── router/             # 路由配置
│   ├── App.vue             # 根组件
│   └── main.ts             # 应用入口
├── public/                 # 静态资源
├── index.html              # HTML模板
├── vite.config.ts          # Vite配置
├── tsconfig.json           # TypeScript配置
└── package.json            # 项目依赖
```

## 功能特性

### 已实现功能

- ✅ 项目基础架构搭建
- ✅ Vue3 + TypeScript + Vite配置
- ✅ Element Plus UI组件库集成
- ✅ 路由配置和导航
- ✅ Pinia状态管理
- ✅ HTTP客户端服务
- ✅ WebSocket通信服务
- ✅ 基础布局和样式

### 待实现功能

- ⏳ 文档上传组件（任务11.2）
- ⏳ 问答界面组件（任务11.3）
- ⏳ 来源引用显示组件（任务11.3）

## 开发指南

### 安装依赖

```bash
cd frontend
npm install
```

### 开发模式

```bash
npm run dev
```

应用将在 http://localhost:3000 启动

### 构建生产版本

```bash
npm run build
```

### 代码检查

```bash
npm run lint
```

### 类型检查

```bash
npm run type-check
```

## API集成

前端应用通过以下方式与后端通信：

- **HTTP API**: 使用Axios进行RESTful API调用
- **WebSocket**: 使用Socket.IO进行实时通信（流式问答）

### API代理配置

开发环境下，Vite配置了API代理：

```typescript
server: {
  proxy: {
    '/api': {
      target: 'http://localhost:8080',
      changeOrigin: true
    }
  }
}
```

## 状态管理

使用Pinia进行状态管理，包含以下store：

- **AppStore**: 全局应用状态（加载状态、错误信息）
- **DocumentStore**: 文档管理状态
- **ChatStore**: 聊天会话状态

## 组件设计

### 布局组件

- **PageHeader**: 页面标题和描述
- **LoadingSpinner**: 加载状态指示器
- **ErrorMessage**: 错误信息显示

### 页面组件

- **DocumentUpload**: 文档上传页面
- **ChatInterface**: 智能问答页面

## 样式规范

- 使用Element Plus的设计系统
- 响应式设计，支持移动端
- 统一的颜色和字体规范
- 组件级作用域样式

## 开发规范

- 使用TypeScript进行类型安全开发
- 遵循Vue 3 Composition API最佳实践
- ESLint代码规范检查
- 组件和函数命名采用驼峰命名法
- 文件命名采用PascalCase（组件）或kebab-case（其他）

## 部署说明

构建后的静态文件位于`dist/`目录，可以部署到任何静态文件服务器。

推荐部署方式：
- Nginx静态文件服务
- Apache HTTP Server
- CDN + 对象存储

## 浏览器支持

- Chrome >= 87
- Firefox >= 78
- Safari >= 14
- Edge >= 88

## 许可证

本项目采用MIT许可证。