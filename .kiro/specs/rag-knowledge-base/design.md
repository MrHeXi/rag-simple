# 设计文档

## 概述

RAG知识库系统采用微服务架构，分为前端用户界面、后端API服务和本地AI服务三个主要层次。系统通过离线索引链路和在线问答链路两个核心流程，实现PDF文档的智能问答功能。整个系统完全本地化部署，确保数据隐私和安全。

## 架构

### 系统架构图

```mermaid
graph TB
    subgraph "前端层"
        UI[Vue3 用户界面]
    end
    
    subgraph "后端服务层"
        API[Spring Boot API]
        DOC[文档处理服务]
        VEC[向量化服务]
        RET[检索服务]
        QA[问答服务]
    end
    
    subgraph "数据存储层"
        VDB[(向量数据库<br/>Redis Search/H2+Lucene)]
        META[(元数据存储<br/>H2 Database)]
    end
    
    subgraph "AI服务层"
        OLLAMA[Ollama服务]
        EMB[嵌入模型]
        LLM[DeepSeek/Llama3]
    end
    
    UI --> API
    API --> DOC
    API --> RET
    API --> QA
    DOC --> VEC
    VEC --> VDB
    RET --> VDB
    QA --> OLLAMA
    VEC --> EMB
    DOC --> META
    RET --> META
    OLLAMA --> LLM
    OLLAMA --> EMB
```

### 数据流架构

#### 离线索引链路
```mermaid
sequenceDiagram
    participant U as 用户
    participant UI as Vue3界面
    participant API as Spring Boot API
    participant DOC as 文档处理服务
    participant VEC as 向量化服务
    participant VDB as 向量数据库
    participant META as 元数据库
    participant OLLAMA as Ollama服务

    U->>UI: 上传PDF文件
    UI->>API: POST /documents/upload
    API->>DOC: 解析PDF文档
    DOC->>DOC: 提取文本和元数据
    DOC->>DOC: 文档切片处理
    DOC->>META: 存储文档元数据
    DOC->>VEC: 发送文档片段
    VEC->>OLLAMA: 调用嵌入模型
    OLLAMA-->>VEC: 返回向量表示
    VEC->>VDB: 存储向量和片段
    VEC-->>API: 返回处理状态
    API-->>UI: 返回上传结果
    UI-->>U: 显示处理状态
```

#### 在线问答链路
```mermaid
sequenceDiagram
    participant U as 用户
    participant UI as Vue3界面
    participant API as Spring Boot API
    participant RET as 检索服务
    participant QA as 问答服务
    participant VDB as 向量数据库
    participant OLLAMA as Ollama服务

    U->>UI: 输入问题
    UI->>API: POST /chat/ask (WebSocket)
    API->>RET: 检索相关文档
    RET->>OLLAMA: 问题向量化
    OLLAMA-->>RET: 返回问题向量
    RET->>VDB: 向量相似度搜索
    VDB-->>RET: 返回相关文档片段
    RET-->>API: 返回检索结果
    API->>QA: 生成回答
    QA->>OLLAMA: 调用LLM生成回答
    OLLAMA-->>QA: 流式返回回答
    QA-->>API: 流式回答和来源
    API-->>UI: WebSocket流式推送
    UI-->>U: 实时显示回答
```

## 组件和接口

### 前端组件 (Vue3)

#### 文档上传组件 (DocumentUpload.vue)
- **职责**: 处理PDF文件上传和进度显示
- **接口**: 
  - `uploadDocument(file: File): Promise<UploadResponse>`
  - `getUploadProgress(): Observable<ProgressEvent>`

#### 问答界面组件 (ChatInterface.vue)
- **职责**: 处理用户问题输入和回答显示
- **接口**:
  - `sendQuestion(question: string): void`
  - `receiveAnswer(): Observable<ChatMessage>`

#### 来源显示组件 (CitationDisplay.vue)
- **职责**: 显示回答的文档来源信息
- **接口**:
  - `displayCitations(citations: Citation[]): void`
  - `showSourceDetail(citationId: string): void`

### 后端服务组件 (Spring Boot)

#### 文档控制器 (DocumentController)
```java
@RestController
@RequestMapping("/api/documents")
public class DocumentController {
    @PostMapping("/upload")
    public ResponseEntity<UploadResponse> uploadDocument(@RequestParam("file") MultipartFile file);
    
    @GetMapping("/{id}/status")
    public ResponseEntity<ProcessingStatus> getProcessingStatus(@PathVariable String id);
}
```

#### 问答控制器 (ChatController)
```java
@RestController
@RequestMapping("/api/chat")
public class ChatController {
    @MessageMapping("/ask")
    @SendTo("/topic/answers")
    public Flux<ChatResponse> askQuestion(ChatRequest request);
}
```

#### 文档处理服务 (DocumentProcessingService)
```java
@Service
public class DocumentProcessingService {
    public ProcessingResult processDocument(MultipartFile file);
    public List<DocumentChunk> chunkDocument(String content, DocumentMetadata metadata);
    public void saveDocumentMetadata(DocumentMetadata metadata);
}
```

#### 向量化服务 (VectorizationService)
```java
@Service
public class VectorizationService {
    public List<Float> generateEmbedding(String text);
    public void storeVectorWithChunk(List<Float> vector, DocumentChunk chunk);
    public List<DocumentChunk> searchSimilarChunks(String query, int topK);
}
```

#### 检索服务 (RetrievalService)
```java
@Service
public class RetrievalService {
    public List<RetrievalResult> retrieveRelevantChunks(String query, int maxResults);
    public String buildContext(List<RetrievalResult> results);
}
```

#### 问答服务 (QuestionAnsweringService)
```java
@Service
public class QuestionAnsweringService {
    public Flux<String> generateAnswer(String question, String context);
    public List<Citation> extractCitations(String answer, List<RetrievalResult> sources);
}
```

### AI服务接口

#### Ollama集成服务 (OllamaService)
```java
@Service
public class OllamaService {
    public List<Float> generateEmbedding(String text, String model);
    public Flux<String> generateCompletion(String prompt, String model);
    public boolean isModelAvailable(String modelName);
}
```

## 数据模型

### 文档相关模型

#### DocumentMetadata
```java
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DocumentMetadata {
    private String id;
    private String filename;
    private String contentType;
    private long fileSize;
    private LocalDateTime uploadTime;
    private ProcessingStatus status;
    private String checksum;
    private int totalChunks;
}
```

#### DocumentChunk
```java
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DocumentChunk {
    private String id;
    private String documentId;
    private String content;
    private int chunkIndex;
    private int startPosition;
    private int endPosition;
    private Map<String, Object> metadata;
}
```

#### VectorRecord
```java
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class VectorRecord {
    private String id;
    private String chunkId;
    private List<Float> vector;
    private String content;
    private Map<String, String> metadata;
    private float score; // 相似度分数
}
```

### 问答相关模型

#### ChatRequest
```java
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChatRequest {
    private String question;
    private String sessionId;
    private Map<String, Object> parameters;
}
```

#### ChatResponse
```java
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChatResponse {
    private String answer;
    private List<Citation> citations;
    private String sessionId;
    private ResponseType type; // PARTIAL, COMPLETE, ERROR
}
```

#### Citation
```java
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Citation {
    private String documentId;
    private String documentName;
    private String chunkId;
    private String content;
    private int startPosition;
    private int endPosition;
    private float relevanceScore;
}
```

### 配置模型

#### RAGConfiguration
```java
@Data
@ConfigurationProperties(prefix = "rag")
public class RAGConfiguration {
    private String embeddingModel = "nomic-embed-text";
    private String llmModel = "deepseek-r1:1.5b";
    private int chunkSize = 1000;
    private int chunkOverlap = 200;
    private int maxRetrievalResults = 5;
    private String vectorDatabase = "redis"; // redis 或 h2-lucene
}
```

### MyBatis映射器接口

#### DocumentMetadataMapper
```java
@Mapper
public interface DocumentMetadataMapper {
    @Insert("INSERT INTO document_metadata (id, filename, content_type, file_size, upload_time, status, checksum, total_chunks) " +
            "VALUES (#{id}, #{filename}, #{contentType}, #{fileSize}, #{uploadTime}, #{status}, #{checksum}, #{totalChunks})")
    void insert(DocumentMetadata metadata);
    
    @Select("SELECT * FROM document_metadata WHERE id = #{id}")
    DocumentMetadata findById(String id);
    
    @Select("SELECT * FROM document_metadata WHERE checksum = #{checksum}")
    DocumentMetadata findByChecksum(String checksum);
    
    @Update("UPDATE document_metadata SET status = #{status} WHERE id = #{id}")
    void updateStatus(@Param("id") String id, @Param("status") ProcessingStatus status);
}
```

#### DocumentChunkMapper
```java
@Mapper
public interface DocumentChunkMapper {
    @Insert("INSERT INTO document_chunk (id, document_id, content, chunk_index, start_position, end_position, metadata) " +
            "VALUES (#{id}, #{documentId}, #{content}, #{chunkIndex}, #{startPosition}, #{endPosition}, #{metadata,typeHandler=JsonTypeHandler})")
    void insert(DocumentChunk chunk);
    
    @Select("SELECT * FROM document_chunk WHERE document_id = #{documentId} ORDER BY chunk_index")
    List<DocumentChunk> findByDocumentId(String documentId);
    
    @Select("SELECT * FROM document_chunk WHERE id = #{id}")
    DocumentChunk findById(String id);
    
    @Delete("DELETE FROM document_chunk WHERE document_id = #{documentId}")
    void deleteByDocumentId(String documentId);
}
```

## 错误处理

### 异常层次结构

```java
public class RAGException extends RuntimeException {
    private final ErrorCode errorCode;
    private final String userMessage;
}

public enum ErrorCode {
    DOCUMENT_PARSING_FAILED("文档解析失败"),
    VECTORIZATION_FAILED("向量化处理失败"),
    RETRIEVAL_FAILED("文档检索失败"),
    LLM_UNAVAILABLE("语言模型不可用"),
    STORAGE_ERROR("存储操作失败"),
    INVALID_FILE_FORMAT("不支持的文件格式");
}
```

### 错误处理策略

1. **文档处理错误**: 记录详细日志，向用户返回友好错误信息，支持重试机制
2. **向量化错误**: 实现降级策略，可切换到备用嵌入模型
3. **检索错误**: 提供缓存机制，在数据库不可用时返回缓存结果
4. **LLM错误**: 实现超时和重试机制，提供模型健康检查
5. **存储错误**: 实现事务回滚，确保数据一致性

### 监控和日志

```java
@Component
public class RAGMetrics {
    private final MeterRegistry meterRegistry;
    
    public void recordDocumentProcessingTime(Duration duration);
    public void recordRetrievalLatency(Duration latency);
    public void recordLLMResponseTime(Duration responseTime);
    public void incrementErrorCount(ErrorCode errorCode);
}
```

## 正确性属性

*属性是一个特征或行为，应该在系统的所有有效执行中保持为真——本质上是关于系统应该做什么的正式陈述。属性作为人类可读规范和机器可验证正确性保证之间的桥梁。*

### 属性 1: 文档处理管道完整性
*对于任何*有效的PDF文件，文档处理管道应当能够完成解析、切片、向量化和存储的完整流程，并且存储的向量数量应当等于生成的文档片段数量
**验证需求: 需求 1.1, 1.3, 2.1, 2.2, 2.3**

### 属性 2: 错误处理一致性  
*对于任何*无效或损坏的输入文件，系统应当拒绝处理并返回明确的错误信息，同时确保不会产生部分处理的脏数据
**验证需求: 需求 1.2, 1.5, 2.4**

### 属性 3: 去重检测有效性
*对于任何*已经处理过的文档，当再次上传相同文档时，系统应当检测到重复并避免重复存储，保持存储的唯一性
**验证需求: 需求 2.5**

### 属性 4: 检索功能正确性
*对于任何*用户问题，检索系统应当能够返回相关的文档片段，并且返回结果的相关性评分应当按降序排列
**验证需求: 需求 3.1, 3.2, 6.3**

### 属性 5: LLM调用流式输出
*对于任何*准备好的上下文和问题，问答引擎应当能够调用本地LLM并以流式方式输出回答内容
**验证需求: 需求 3.3, 3.4**

### 属性 6: 来源追踪完整性
*对于任何*生成的回答，系统应当能够追踪并标注所有使用的文档片段来源，确保每个引用都包含文档ID和位置信息
**验证需求: 需求 4.1, 4.2, 4.4**

### 属性 7: 引用信息处理
*对于任何*缺失引用信息的回答部分，系统应当明确标注该信息无法溯源，保持引用信息的完整性和准确性
**验证需求: 需求 4.5**

### 属性 8: 本地化部署隔离
*对于任何*文档处理和问答操作，系统应当完全使用本地服务（Ollama模型、本地数据库），不向外部网络发送任何数据请求
**验证需求: 需求 5.2, 5.3, 5.4, 5.5**

### 属性 9: 配置切换功能
*对于任何*支持的模型或数据库配置变更，系统应当能够通过配置文件实现无缝切换，切换后的功能应当正常工作
**验证需求: 需求 7.1, 7.2, 7.3**

### 属性 10: UI状态管理一致性
*对于任何*用户操作（上传、提问、错误），用户界面应当正确显示对应的状态信息（进度、回答、错误提示），保持UI状态与后端状态的一致性
**验证需求: 需求 8.2, 8.3, 8.4, 8.5**

## 测试策略

### 双重测试方法

本系统采用单元测试和基于属性的测试相结合的方法：

- **单元测试**: 验证特定示例、边界情况和错误条件
- **基于属性的测试**: 验证所有输入的通用属性
- 两者互补，确保全面覆盖（单元测试捕获具体错误，属性测试验证通用正确性）

### 单元测试重点

单元测试应专注于：
- 特定示例，展示正确行为
- 组件之间的集成点
- 边界情况和错误条件（空文档、无效文件格式、网络错误）
- PDF解析的特定格式兼容性
- 向量数据库连接失败的处理
- Ollama服务不可用时的降级策略

### 基于属性的测试配置

- **测试框架**: 使用JUnit 5 + jqwik进行基于属性的测试
- **最小迭代次数**: 每个属性测试运行最少100次迭代
- **测试标签格式**: **Feature: rag-knowledge-base, Property {number}: {property_text}**
- 每个正确性属性必须由单个基于属性的测试实现
- 每个属性测试必须引用其设计文档属性

### 测试数据生成策略

#### PDF文档生成器
```java
@Provide
Arbitrary<byte[]> validPdfFiles() {
    return Arbitraries.of(
        generateSimpleTextPdf(),
        generateMultiPagePdf(),
        generatePdfWithImages(),
        generatePdfWithTables()
    );
}

@Provide  
Arbitrary<byte[]> invalidFiles() {
    return Arbitraries.of(
        generateCorruptedPdf(),
        generateNonPdfFile(),
        generateEmptyFile(),
        generateOversizedFile()
    );
}
```

#### 问题和上下文生成器
```java
@Provide
Arbitrary<String> userQuestions() {
    return Arbitraries.strings()
        .withCharRange('a', 'z')
        .withCharRange('A', 'Z')
        .withCharRange('0', '9')
        .withChars(' ', '?', '.')
        .ofMinLength(5)
        .ofMaxLength(200);
}

@Provide
Arbitrary<List<DocumentChunk>> documentChunks() {
    return Arbitraries.of(DocumentChunk.class)
        .list()
        .ofMinSize(1)
        .ofMaxSize(10);
}
```

### 性能测试策略

虽然正确性属性不包含性能要求，但系统需要独立的性能测试：

- **响应时间测试**: 使用JMeter测试问答响应时间
- **吞吐量测试**: 测试并发文档处理能力  
- **内存使用测试**: 监控大文档处理时的内存消耗
- **向量检索性能**: 测试不同数据量下的检索延迟

### 集成测试策略

- **端到端流程测试**: 从文档上传到问答的完整流程
- **Ollama集成测试**: 验证与本地LLM的集成
- **数据库集成测试**: 验证Redis Search和H2+Lucene的切换
- **前后端集成测试**: 验证WebSocket通信和流式响应

### 测试环境配置

```yaml
# application-test.yml
rag:
  embedding-model: "nomic-embed-text"
  llm-model: "deepseek-r1:1.5b"  
  chunk-size: 500  # 测试用较小值
  chunk-overlap: 100
  max-retrieval-results: 3
  vector-database: "h2-lucene"  # 测试用内存数据库

ollama:
  base-url: "http://localhost:11434"
  timeout: 30s
  
spring:
  datasource:
    url: "jdbc:h2:mem:testdb"
    driver-class-name: "org.h2.Driver"
```

### 测试覆盖率要求

- **代码覆盖率**: 最低80%的行覆盖率
- **分支覆盖率**: 最低70%的分支覆盖率  
- **属性覆盖率**: 所有10个正确性属性必须有对应的属性测试
- **集成覆盖率**: 所有主要集成点必须有集成测试覆盖