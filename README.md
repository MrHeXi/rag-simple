# RAG知识库系统

RAG知识库系统是一个完全本地化部署的智能问答系统，支持PDF文档的摄取、向量化存储和基于检索增强生成的智能问答功能。系统已完成开发并可投入生产使用。

## 项目架构

### 技术栈
- **后端框架**: Spring Boot 3.2.0
- **数据库**: H2 Database (开发环境) / MySQL (生产环境)
- **ORM框架**: MyBatis 3.0.3
- **向量存储**: Redis Search / H2+Lucene
- **文档处理**: Apache Tika 2.9.1
- **向量搜索**: Apache Lucene 9.8.0
- **AI集成**: 支持多种AI模型提供商
  - **本地模型**: Ollama集成（支持DeepSeek、Llama等模型）
  - **外部API**: OpenAI、通义千问、Claude等标准API接口
  - **灵活切换**: 配置驱动的AI服务提供商切换
- **前端**: Vue3 + Element Plus + TypeScript
- **测试框架**: JUnit 5 + jqwik (属性测试)
- **部署**: Docker + Docker Compose

### 核心功能
1. **文档摄取**: 支持PDF文档上传、解析和验证
2. **智能切片**: 多种切片策略（固定大小、段落感知、句子感知）
3. **文档去重**: 基于文件哈希的重复文档检测
4. **向量化存储**: 文档切片向量化和持久化存储
5. **智能问答**: 基于检索增强生成的实时问答功能
6. **来源溯源**: 回答内容的文档来源追踪和引用标注
7. **实时交互**: WebSocket支持的流式回答输出
8. **本地化部署**: 完全本地运行，保护数据隐私
9. **模块化架构**: 支持模型和数据库组件的灵活切换
10. **监控指标**: 完整的性能监控和业务指标收集

## 项目结构

```
├── frontend/                   # Vue3前端应用
│   ├── src/
│   │   ├── components/        # Vue组件
│   │   │   ├── Chat/         # 聊天相关组件
│   │   │   └── Layout/       # 布局组件
│   │   ├── services/         # API服务层
│   │   ├── stores/           # Pinia状态管理
│   │   ├── utils/            # 工具函数
│   │   └── views/            # 页面视图
│   ├── package.json
│   └── vite.config.ts
├── src/
│   ├── main/
│   │   ├── java/com/rag/knowledgebase/
│   │   │   ├── config/                 # 配置类
│   │   │   │   ├── RAGConfiguration.java
│   │   │   │   ├── MyBatisConfiguration.java
│   │   │   │   ├── WebSocketConfiguration.java
│   │   │   │   ├── OllamaConfiguration.java
│   │   │   │   └── typehandler/
│   │   │   ├── model/                  # 数据模型
│   │   │   │   ├── enums/             # 枚举类
│   │   │   │   ├── DocumentMetadata.java
│   │   │   │   ├── DocumentChunk.java
│   │   │   │   ├── VectorRecord.java
│   │   │   │   ├── Citation.java
│   │   │   │   └── ChatRequest/Response.java
│   │   │   ├── mapper/                 # MyBatis映射器
│   │   │   ├── service/               # 业务服务层
│   │   │   │   ├── chunking/         # 文档切片服务
│   │   │   │   ├── vector/           # 向量存储服务
│   │   │   │   ├── DocumentProcessingService.java
│   │   │   │   ├── VectorizationService.java
│   │   │   │   ├── RetrievalService.java
│   │   │   │   ├── QuestionAnsweringService.java
│   │   │   │   ├── CitationService.java
│   │   │   │   └── OllamaService.java
│   │   │   ├── controller/            # REST控制器
│   │   │   │   ├── DocumentController.java
│   │   │   │   ├── ChatController.java
│   │   │   │   ├── ConfigurationController.java
│   │   │   │   └── HealthController.java
│   │   │   ├── exception/             # 异常处理
│   │   │   └── util/                  # 工具类
│   │   └── resources/
│   │       ├── application.yml        # 主配置文件
│   │       ├── application-test.yml   # 测试配置
│   │       ├── application-prod.yml   # 生产配置
│   │       ├── application-docker.yml # Docker配置
│   │       └── schema.sql            # 数据库表结构
│   └── test/                         # 测试代码
│       ├── integration/              # 集成测试
│       ├── service/                  # 服务层测试
│       └── controller/               # 控制器测试
├── docker-compose.yml               # Docker编排文件
├── Dockerfile.backend              # 后端Docker镜像
├── start-rag-system.sh            # Linux启动脚本
├── start-rag-system.bat           # Windows启动脚本
└── DEPLOYMENT.md                  # 部署文档
```

## 快速开始

### 环境要求
- Java 17+
- Maven 3.6+
- Node.js 18+ (前端开发)
- npm 8+ (前端开发)
- Redis (可选，用于向量存储)
- Ollama (推荐，用于本地AI模型)

### 一键启动

**Windows:**
```bash
# 启动整个系统（包括前端、后端、Redis、Ollama）
start-rag-system.bat start

# 查看服务状态
start-rag-system.bat status

# 停止所有服务
start-rag-system.bat stop
```

**Linux/macOS:**
```bash
# 启动整个系统
./start-rag-system.sh start

# 查看服务状态
./start-rag-system.sh status

# 停止所有服务
./start-rag-system.sh stop
```

### Docker部署

```bash
# 使用Docker Compose一键部署
docker-compose up -d

# 查看服务状态
docker-compose ps

# 停止服务
docker-compose down
```

### 手动构建和运行

1. **克隆项目**
```bash
git clone <repository-url>
cd rag-knowledge-base
```

2. **后端构建和启动**
```bash
# 编译项目
mvn clean compile

# 运行测试
mvn test

# 启动后端服务
mvn spring-boot:run
```

3. **前端构建和启动**
```bash
cd frontend

# 安装依赖
npm install

# 开发模式启动
npm run dev

# 生产构建
npm run build
```

### 访问系统

- **前端界面**: http://localhost:3000
- **后端API**: http://localhost:8080
- **API文档**: http://localhost:8080/swagger-ui.html
- **健康检查**: http://localhost:8080/health

### 配置说明

主要配置项在 `application.yml` 中：

```yaml
rag:
  # AI服务提供商配置
  ai-provider: ollama                    # ollama, openai, qianwen, claude等
  
  # AI模型配置
  embedding-model: nomic-embed-text      # 嵌入模型
  llm-model: deepseek-r1:1.5b           # 大语言模型
  temperature: 0.1                       # 生成温度
  max-tokens: 2000                       # 最大token数
  
  # 文档处理配置
  chunk-size: 1000                       # 切片大小
  chunk-overlap: 200                     # 切片重叠
  max-file-size: 50MB                    # 最大文件大小
  
  # 检索配置
  max-retrieval-results: 5               # 最大检索结果数
  similarity-threshold: 0.7              # 相似度阈值
  
  # 向量数据库配置
  vector-database: h2-lucene             # redis 或 h2-lucene

# Ollama配置（本地模型服务）
ollama:
  base-url: http://localhost:11434       # Ollama服务地址
  timeout: 30s                           # 请求超时时间

# OpenAI配置（外部API服务）
openai:
  base-url: https://api.openai.com       # OpenAI API地址
  api-key: ${OPENAI_API_KEY}             # API密钥（环境变量）
  default-embedding-model: text-embedding-ada-002
  default-llm-model: gpt-3.5-turbo
  timeout: 30s

# 通义千问配置（阿里云API服务）
qianwen:
  base-url: https://dashscope.aliyuncs.com  # 通义千问API地址
  api-key: ${QIANWEN_API_KEY}               # API密钥（环境变量）
  default-embedding-model: text-embedding-v1
  default-llm-model: qwen-turbo
  timeout: 30s

# Redis配置（如果使用Redis向量存储）
spring:
  redis:
    host: localhost
    port: 6379
    timeout: 2000ms
```

**注意**: 系统现在支持多种AI模型提供商：
- **本地模型**: 使用Ollama部署的本地模型（默认）
- **外部API**: 支持OpenAI、通义千问、Claude等外部模型API
- **配置切换**: 通过`rag.ai-provider`配置项切换不同提供商

### AI服务提供商配置

#### 使用Ollama本地模型（默认）
```yaml
rag:
  ai-provider: ollama
  embedding-model: nomic-embed-text
  llm-model: deepseek-r1:1.5b

ollama:
  base-url: http://localhost:11434
```

#### 使用OpenAI API
```yaml
rag:
  ai-provider: openai
  embedding-model: text-embedding-ada-002
  llm-model: gpt-3.5-turbo

openai:
  api-key: your-openai-api-key
  base-url: https://api.openai.com
```

#### 使用通义千问API
```yaml
rag:
  ai-provider: qianwen
  embedding-model: text-embedding-v1
  llm-model: qwen-turbo

qianwen:
  api-key: your-qianwen-api-key
  base-url: https://dashscope.aliyuncs.com
```

#### 使用环境变量配置API密钥
```bash
export OPENAI_API_KEY=your-openai-api-key
export OPENAI_ORG_ID=your-organization-id  # 可选

export QIANWEN_API_KEY=your-qianwen-api-key
export QIANWEN_WORKSPACE_ID=your-workspace-id  # 可选
```

### 使用指南

1. **上传文档**: 访问前端界面，上传PDF文档
2. **等待处理**: 系统自动解析、切片和向量化文档
3. **开始问答**: 在聊天界面输入问题，获得基于文档的回答
4. **查看引用**: 回答中包含来源文档的引用信息

## 开发状态

### 已完成 ✅
- [x] 项目基础架构搭建
- [x] Spring Boot + MyBatis 配置
- [x] 核心数据模型定义
- [x] 文档处理服务（PDF解析、切片、去重）
- [x] 向量化服务（多种存储后端支持）
- [x] 多AI模型提供商支持（Ollama、OpenAI、通义千问等）
- [x] 检索和问答引擎
- [x] 来源追踪和引用系统
- [x] REST API和WebSocket支持
- [x] Vue3前端应用（文档上传、实时问答）
- [x] 错误处理和用户反馈
- [x] 系统监控和日志
- [x] Docker容器化部署
- [x] 完整的测试套件
- [x] 部署脚本和文档

### 开发中 🚧
- [ ] Claude API集成
- [ ] 文心一言API集成
- [ ] WORD文档格式支持
- [ ] 高级检索算法优化

### 计划中 📋
- [ ] 多语言支持
- [ ] 知识图谱集成
- [ ] 企业级权限管理
- [ ] 分布式部署支持

### 系统特性 🚀
- **多AI提供商支持**: 支持Ollama本地模型、OpenAI和通义千问等外部API
- **灵活配置切换**: 通过配置文件轻松切换不同AI服务提供商
- **完全本地化**: 支持基于Ollama的本地模型部署，保护数据隐私
- **实时交互**: WebSocket支持的流式回答
- **多存储后端**: 支持Redis和H2+Lucene
- **智能切片**: 多种文档切片策略
- **来源追踪**: 完整的引用信息标注
- **容器化部署**: Docker一键部署
- **监控完备**: 性能指标和业务监控

### 待实现功能 🚧
- **更多AI提供商**: Claude、文心一言等API集成
- **多格式支持**: WORD、PPT等更多文档格式
- **高级检索**: 混合检索、重排序等算法优化

## 测试

项目采用多层次测试策略：

1. **单元测试**: 验证特定功能和边界情况
2. **集成测试**: 验证服务间协作和端到端流程
3. **属性测试**: 使用jqwik验证通用属性和正确性

运行所有测试：
```bash
mvn test
```

运行特定测试：
```bash
# 运行文档处理测试
mvn test -Dtest=DocumentProcessingServiceTest

# 运行向量化服务测试
mvn test -Dtest=VectorizationServiceTest

# 运行集成测试
mvn test -Dtest=EndToEndIntegrationTest
```

测试覆盖率报告：
```bash
mvn jacoco:report
```

## 性能指标

系统内置完整的监控指标：

- **文档处理性能**: 解析时间、切片数量、处理成功率
- **向量化性能**: 向量生成时间、存储延迟、批处理效率
- **问答性能**: 检索时间、生成时间、端到端响应时间
- **系统资源**: CPU使用率、内存占用、存储空间
- **业务指标**: 文档数量、问答次数、用户活跃度

访问监控面板：http://localhost:8080/actuator

## 故障排除

### 常见问题

1. **Ollama连接失败**
   - 确保Ollama服务正在运行：`ollama serve`
   - 检查模型是否已下载：`ollama pull nomic-embed-text`

2. **Redis连接问题**
   - 启动Redis服务：`redis-server`
   - 或切换到H2+Lucene存储：设置`rag.vector-database=h2-lucene`

3. **前端构建失败**
   - 清理node_modules：`rm -rf node_modules && npm install`
   - 检查Node.js版本：需要18+

4. **内存不足**
   - 增加JVM堆内存：`-Xmx4g`
   - 调整文档切片大小：减小`rag.chunk-size`

详细故障排除指南请参考：[DEPLOYMENT.md](DEPLOYMENT.md)

## 贡献

欢迎提交Issue和Pull Request来改进项目。

### 开发指南

1. Fork项目并创建特性分支
2. 遵循代码规范和测试要求
3. 提交前运行完整测试套件
4. 更新相关文档

### 代码规范

- Java代码遵循Google Java Style Guide
- TypeScript代码遵循ESLint配置
- 提交信息遵循Conventional Commits规范

## 许可证

本项目采用MIT许可证。详见[LICENSE](LICENSE)文件。

## 致谢

感谢以下开源项目的支持：
- [Spring Boot](https://spring.io/projects/spring-boot)
- [Vue.js](https://vuejs.org/)
- [Apache Tika](https://tika.apache.org/)
- [Apache Lucene](https://lucene.apache.org/)
- [Ollama](https://ollama.ai/)
- [Element Plus](https://element-plus.org/)

---

**项目状态**: ✅ 生产就绪（支持多AI提供商）  
**AI提供商支持**: ✅ Ollama本地模型 + OpenAI API + 通义千问API  
**最后更新**: 2026年2月  
**维护状态**: 积极维护

## 版本说明

**当前版本 (v1.2)**: 
- 完整的本地化RAG系统
- 多AI模型提供商支持（Ollama + OpenAI + 通义千问）
- 支持PDF文档处理和智能问答
- 灵活的配置驱动架构

**下一版本 (v1.3) 计划**:
- Claude、文心一言等更多AI提供商
- WORD文档格式支持
- 检索算法优化