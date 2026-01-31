-- RAG知识库系统数据库表结构

-- 文档元数据表
CREATE TABLE IF NOT EXISTS document_metadata (
    id VARCHAR(36) PRIMARY KEY,
    filename VARCHAR(255) NOT NULL,
    content_type VARCHAR(100) NOT NULL,
    file_size BIGINT NOT NULL,
    upload_time TIMESTAMP NOT NULL,
    status VARCHAR(20) NOT NULL,
    checksum VARCHAR(64) NOT NULL,
    total_chunks INT DEFAULT 0,
    title VARCHAR(500),
    summary TEXT,
    processing_start_time TIMESTAMP,
    processing_end_time TIMESTAMP,
    error_message TEXT,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
);

-- 为checksum创建索引，用于去重检测
CREATE INDEX IF NOT EXISTS idx_document_checksum ON document_metadata(checksum);
CREATE INDEX IF NOT EXISTS idx_document_status ON document_metadata(status);
CREATE INDEX IF NOT EXISTS idx_document_upload_time ON document_metadata(upload_time);

-- 文档片段表
CREATE TABLE IF NOT EXISTS document_chunk (
    id VARCHAR(36) PRIMARY KEY,
    document_id VARCHAR(36) NOT NULL,
    content TEXT NOT NULL,
    chunk_index INT NOT NULL,
    start_position INT NOT NULL,
    end_position INT NOT NULL,
    metadata TEXT,  -- JSON格式存储元数据
    title VARCHAR(500),
    type VARCHAR(50),
    importance DOUBLE DEFAULT 0.0,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (document_id) REFERENCES document_metadata(id) ON DELETE CASCADE
);

-- 为document_id创建索引，用于快速查询文档的所有片段
CREATE INDEX IF NOT EXISTS idx_chunk_document_id ON document_chunk(document_id);
CREATE INDEX IF NOT EXISTS idx_chunk_index ON document_chunk(document_id, chunk_index);

-- 向量记录表（用于H2+Lucene存储方式）
CREATE TABLE IF NOT EXISTS vector_record (
    id VARCHAR(36) PRIMARY KEY,
    chunk_id VARCHAR(36) NOT NULL,
    vector_data TEXT NOT NULL,  -- JSON格式存储向量数据
    content TEXT NOT NULL,
    metadata TEXT,  -- JSON格式存储元数据
    dimension INT NOT NULL,
    timestamp BIGINT NOT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (chunk_id) REFERENCES document_chunk(id) ON DELETE CASCADE
);

-- 为chunk_id创建索引
CREATE INDEX IF NOT EXISTS idx_vector_chunk_id ON vector_record(chunk_id);
CREATE INDEX IF NOT EXISTS idx_vector_timestamp ON vector_record(timestamp);

-- 聊天会话表（可选，用于会话管理）
CREATE TABLE IF NOT EXISTS chat_session (
    id VARCHAR(36) PRIMARY KEY,
    user_id VARCHAR(36),
    session_name VARCHAR(255),
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    is_active BOOLEAN DEFAULT TRUE
);

-- 聊天历史表（可选，用于存储对话历史）
CREATE TABLE IF NOT EXISTS chat_history (
    id VARCHAR(36) PRIMARY KEY,
    session_id VARCHAR(36) NOT NULL,
    question TEXT NOT NULL,
    answer TEXT,
    citations TEXT,  -- JSON格式存储引用信息
    processing_time BIGINT,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (session_id) REFERENCES chat_session(id) ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_chat_session_id ON chat_history(session_id);
CREATE INDEX IF NOT EXISTS idx_chat_created_at ON chat_history(created_at);

-- 系统配置表（用于动态配置）
CREATE TABLE IF NOT EXISTS system_config (
    config_key VARCHAR(100) PRIMARY KEY,
    config_value TEXT NOT NULL,
    description VARCHAR(500),
    config_type VARCHAR(50) DEFAULT 'STRING',
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
);

-- 插入默认配置
INSERT INTO system_config (config_key, config_value, description, config_type) VALUES
('embedding.model', 'nomic-embed-text', '嵌入模型名称', 'STRING'),
('llm.model', 'deepseek-r1:1.5b', 'LLM模型名称', 'STRING'),
('chunk.size', '1000', '文档切片大小', 'INTEGER'),
('chunk.overlap', '200', '文档切片重叠大小', 'INTEGER'),
('retrieval.max_results', '5', '最大检索结果数', 'INTEGER'),
('similarity.threshold', '0.7', '相似度阈值', 'DOUBLE'),
('vector.database', 'redis', '向量数据库类型', 'STRING')
ON DUPLICATE KEY UPDATE config_value = VALUES(config_value);

-- 创建全文搜索索引（H2数据库）
-- CREATE ALIAS IF NOT EXISTS FT_INIT FOR "org.h2.fulltext.FullText.init";
-- CALL FT_INIT();
-- CALL FT_CREATE_INDEX('PUBLIC', 'DOCUMENT_CHUNK', 'CONTENT');

-- 性能监控表
CREATE TABLE IF NOT EXISTS performance_metrics (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    metric_name VARCHAR(100) NOT NULL,
    metric_value DOUBLE NOT NULL,
    metric_unit VARCHAR(20),
    tags TEXT,  -- JSON格式存储标签
    timestamp TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_metrics_name_time ON performance_metrics(metric_name, timestamp);
CREATE INDEX IF NOT EXISTS idx_metrics_timestamp ON performance_metrics(timestamp);