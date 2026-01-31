# RAG知识库系统

RAG知识库系统是一个完全本地化部署的智能问答系统，支持PDF、WORD文档的摄取、向量化存储和基于检索增强生成的智能问答功能。

## 项目架构

### 技术栈
- **后端框架**: Spring Boot 3.2.0
- **数据库**: H2 Database (开发环境) / MySQL (生产环境)
- **ORM框架**: MyBatis 3.0.3
- **向量存储**: Redis Search / H2+Lucene
- **文档处理**: Apache Tika 2.9.1
- **向量搜索**: Apache Lucene 9.8.0
- **AI集成**: 支持Ollama本地模型和外部API
- **前端**: Vue3 (计划中)
- **测试框架**: JUnit 5 + jqwik (属性测试)

### 核心功能
1. **文档摄取**: 支持PDF、WORD文档上传和解析
2. **向量化存储**: 文档切片、向量化和持久化存储
3. **智能问答**: 基于检索增强生成的问答功能
4. **来源溯源**: 回答内容的文档来源追踪
5. **本地化部署**: 完全本地运行，保护数据隐私
6. **模块化架构**: 支持模型和数据库组件的灵活切换

## 项目结构

```
src/
├── main/
│   ├── java/com/rag/knowledgebase/
│   │   ├── config/                 # 配置类
│   │   │   ├── RAGConfiguration.java
│   │   │   ├── MyBatisConfiguration.java
│   │   │   ├── WebSocketConfiguration.java
│   │   │   └── typehandler/
│   │   ├── model/                  # 数据模型
│   │   │   ├── enums/             # 枚举类
│   │   │   ├── DocumentMetadata.java
│   │   │   ├── DocumentChunk.java
│   │   │   ├── VectorRecord.java
│   │   │   └── ...
│   │   ├── mapper/                 # MyBatis映射器
│   │   ├── service/               # 业务服务层
│   │   ├── controller/            # REST控制器
│   │   └── exception/             # 异常处理
│   └── resources/
│       ├── application.yml        # 主配置文件
│       ├── application-test.yml   # 测试配置
│       └── schema.sql            # 数据库表结构
└── test/                         # 测试代码
```

## 快速开始

### 环境要求
- Java 17+
- Maven 3.6+
- Redis (可选，用于向量存储)
- Ollama (可选，用于本地AI模型)

### 构建和运行

1. **克隆项目**
```bash
git clone <repository-url>
cd rag-knowledge-base
```

2. **编译项目**
```bash
mvn clean compile
```

3. **运行测试**
```bash
mvn test
```

4. **启动应用**
```bash
mvn spring-boot:run
```

### 配置说明

主要配置项在 `application.yml` 中：

```yaml
rag:
  # 模型配置
  embedding-model: nomic-embed-text
  llm-model: deepseek-r1:1.5b
  
  # 文档处理配置
  chunk-size: 1000
  chunk-overlap: 200
  max-retrieval-results: 5
  similarity-threshold: 0.7
  
  # 向量数据库配置
  vector-database: redis  # redis 或 h2-lucene
```

## 开发进度

### 已完成 ✅
- [x] 项目基础架构搭建
- [x] Spring Boot + MyBatis 配置
- [x] 核心数据模型定义
- [x] 基础配置类和枚举
- [x] 单元测试框架搭建

### 进行中 🚧
- [ ] 文档处理服务实现
- [ ] 向量化服务开发
- [ ] Ollama集成
- [ ] REST API开发

### 计划中 📋
- [ ] Vue3前端开发
- [ ] 属性测试实现
- [ ] 性能优化
- [ ] 部署文档

## 测试

项目采用双重测试策略：

1. **单元测试**: 验证特定功能和边界情况
2. **属性测试**: 使用jqwik验证通用属性和正确性

运行所有测试：
```bash
mvn test
```

## 贡献

欢迎提交Issue和Pull Request来改进项目。

## 许可证

本项目采用MIT许可证。

![alt text](image.png)

点击开始任务
![alt text](image-1.png)