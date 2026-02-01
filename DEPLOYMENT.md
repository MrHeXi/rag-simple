# RAG知识库系统部署指南

## 概述

RAG知识库系统是一个完全本地化部署的智能问答系统，支持PDF、WORD文档的摄取、向量化存储和基于检索增强生成的智能问答功能。本文档提供了多种部署方式的详细说明。

## 系统架构

```
┌─────────────────┐    ┌─────────────────┐    ┌─────────────────┐
│   Vue3 前端     │    │  Spring Boot    │    │   Ollama AI     │
│   (端口: 3000)  │◄──►│   后端服务      │◄──►│   模型服务      │
│                 │    │  (端口: 8080)   │    │  (端口: 11434)  │
└─────────────────┘    └─────────────────┘    └─────────────────┘
                              │
                              ▼
                    ┌─────────────────┐
                    │  Redis/H2+Lucene│
                    │   向量数据库     │
                    │  (端口: 6379)   │
                    └─────────────────┘
```

## 部署方式

### 1. 本地开发部署

#### 前置要求

- Java 17+
- Maven 3.6+
- Node.js 18+
- npm 8+
- Ollama (可选，用于本地AI模型)
- Redis (可选，用于向量存储)

#### 快速启动

**Windows:**
```bash
# 启动整个系统
start-rag-system.bat start

# 查看服务状态
start-rag-system.bat status

# 停止服务
start-rag-system.bat stop
```

**Linux/macOS:**
```bash
# 启动整个系统
./start-rag-system.sh start

# 查看服务状态
./start-rag-system.sh status

# 停止服务
./start-rag-system.sh stop
```

#### 手动启动

**1. 启动Ollama服务 (可选)**
```bash
# 安装Ollama
curl -fsSL https://ollama.ai/install.sh | sh

# 启动服务
ollama serve

# 下载模型
ollama pull nomic-embed-text
ollama pull deepseek-r1:1.5b
```

**2. 启动Redis服务 (可选)**
```bash
# 启动Redis
redis-server

# 或使用Docker
docker run -d --name redis -p 6379:6379 redis:alpine
```

**3. 构建并启动后端**
```bash
# 构建项目
mvn clean package -DskipTests

# 启动后端服务
java -jar target/knowledge-base-*.jar --spring.profiles.active=prod
```

**4. 构建并启动前端**
```bash
cd frontend

# 安装依赖
npm install

# 启动开发服务器
npm run dev

# 或构建生产版本
npm run build
npx serve -s dist -l 3000
```

### 2. Docker部署

#### 前置要求

- Docker 20.10+
- Docker Compose 2.0+
- NVIDIA Docker (如果使用GPU)

#### 快速启动

```bash
# 启动所有服务
docker-compose up -d

# 查看服务状态
docker-compose ps

# 查看日志
docker-compose logs -f

# 停止服务
docker-compose down
```

#### 自定义配置

创建 `.env` 文件：
```bash
# 端口配置
BACKEND_PORT=8080
FRONTEND_PORT=3000
OLLAMA_PORT=11434
REDIS_PORT=6379

# 模型配置
EMBEDDING_MODEL=nomic-embed-text
LLM_MODEL=deepseek-r1:1.5b

# 向量数据库选择
VECTOR_DATABASE=redis

# 资源配置
JAVA_OPTS=-Xmx4g -Xms2g
```

#### GPU支持

如果有NVIDIA GPU，可以启用GPU加速：

```bash
# 安装NVIDIA Docker
distribution=$(. /etc/os-release;echo $ID$VERSION_ID)
curl -s -L https://nvidia.github.io/nvidia-docker/gpgkey | sudo apt-key add -
curl -s -L https://nvidia.github.io/nvidia-docker/$distribution/nvidia-docker.list | sudo tee /etc/apt/sources.list.d/nvidia-docker.list

sudo apt-get update && sudo apt-get install -y nvidia-docker2
sudo systemctl restart docker

# 启动支持GPU的服务
docker-compose --profile gpu up -d
```

### 3. 生产环境部署

#### 系统要求

**最低配置:**
- CPU: 4核心
- 内存: 8GB RAM
- 存储: 50GB SSD
- 网络: 100Mbps

**推荐配置:**
- CPU: 8核心
- 内存: 16GB RAM
- 存储: 200GB SSD
- 网络: 1Gbps
- GPU: NVIDIA RTX 4060 或更高 (可选)

#### 部署步骤

**1. 环境准备**
```bash
# 创建部署目录
sudo mkdir -p /opt/rag-knowledge-base
cd /opt/rag-knowledge-base

# 克隆项目
git clone <repository-url> .

# 设置权限
sudo chown -R $USER:$USER /opt/rag-knowledge-base
```

**2. 配置环境变量**
```bash
# 创建生产环境配置
sudo tee /etc/environment << EOF
# RAG知识库系统环境变量
SPRING_PROFILES_ACTIVE=prod
JAVA_OPTS="-Xmx8g -Xms4g -XX:+UseG1GC"
OLLAMA_BASE_URL=http://localhost:11434
REDIS_HOST=localhost
REDIS_PORT=6379
VECTOR_DATABASE=redis
EOF

# 重新加载环境变量
source /etc/environment
```

**3. 安装系统服务**

创建systemd服务文件：

**后端服务 (`/etc/systemd/system/rag-backend.service`):**
```ini
[Unit]
Description=RAG Knowledge Base Backend Service
After=network.target

[Service]
Type=simple
User=rag
Group=rag
WorkingDirectory=/opt/rag-knowledge-base
ExecStart=/usr/bin/java -jar target/knowledge-base-*.jar
Restart=always
RestartSec=10
Environment=SPRING_PROFILES_ACTIVE=prod
Environment=JAVA_OPTS=-Xmx8g -Xms4g -XX:+UseG1GC

[Install]
WantedBy=multi-user.target
```

**前端服务 (`/etc/systemd/system/rag-frontend.service`):**
```ini
[Unit]
Description=RAG Knowledge Base Frontend Service
After=network.target

[Service]
Type=simple
User=rag
Group=rag
WorkingDirectory=/opt/rag-knowledge-base/frontend
ExecStart=/usr/bin/serve -s dist -l 3000
Restart=always
RestartSec=10

[Install]
WantedBy=multi-user.target
```

**4. 启动服务**
```bash
# 重新加载systemd配置
sudo systemctl daemon-reload

# 启动并启用服务
sudo systemctl enable --now rag-backend
sudo systemctl enable --now rag-frontend

# 检查服务状态
sudo systemctl status rag-backend
sudo systemctl status rag-frontend
```

#### Nginx反向代理配置

创建 `/etc/nginx/sites-available/rag-knowledge-base`:
```nginx
server {
    listen 80;
    server_name your-domain.com;

    # 前端静态文件
    location / {
        proxy_pass http://localhost:3000;
        proxy_set_header Host $host;
        proxy_set_header X-Real-IP $remote_addr;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
        proxy_set_header X-Forwarded-Proto $scheme;
    }

    # 后端API
    location /api/ {
        proxy_pass http://localhost:8080/api/;
        proxy_set_header Host $host;
        proxy_set_header X-Real-IP $remote_addr;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
        proxy_set_header X-Forwarded-Proto $scheme;
        
        # WebSocket支持
        proxy_http_version 1.1;
        proxy_set_header Upgrade $http_upgrade;
        proxy_set_header Connection "upgrade";
    }

    # 文件上传大小限制
    client_max_body_size 100M;
}
```

启用站点：
```bash
sudo ln -s /etc/nginx/sites-available/rag-knowledge-base /etc/nginx/sites-enabled/
sudo nginx -t
sudo systemctl reload nginx
```

## 配置说明

### 环境变量

| 变量名 | 默认值 | 说明 |
|--------|--------|------|
| `SPRING_PROFILES_ACTIVE` | `prod` | Spring配置文件 |
| `BACKEND_PORT` | `8080` | 后端服务端口 |
| `FRONTEND_PORT` | `3000` | 前端服务端口 |
| `OLLAMA_BASE_URL` | `http://localhost:11434` | Ollama服务地址 |
| `EMBEDDING_MODEL` | `nomic-embed-text` | 嵌入模型名称 |
| `LLM_MODEL` | `deepseek-r1:1.5b` | 语言模型名称 |
| `VECTOR_DATABASE` | `redis` | 向量数据库类型 |
| `REDIS_HOST` | `localhost` | Redis主机地址 |
| `REDIS_PORT` | `6379` | Redis端口 |
| `CHUNK_SIZE` | `1000` | 文档切片大小 |
| `MAX_RETRIEVAL_RESULTS` | `5` | 最大检索结果数 |

### 配置文件

- `application.yml` - 默认配置
- `application-prod.yml` - 生产环境配置
- `application-docker.yml` - Docker环境配置
- `application-test.yml` - 测试环境配置

## 监控和维护

### 健康检查

```bash
# 后端健康检查
curl http://localhost:8080/api/actuator/health

# 前端健康检查
curl http://localhost:3000

# Ollama健康检查
curl http://localhost:11434/api/tags
```

### 日志查看

```bash
# 应用日志
tail -f logs/rag-knowledge-base.log

# 系统服务日志
sudo journalctl -u rag-backend -f
sudo journalctl -u rag-frontend -f

# Docker日志
docker-compose logs -f rag-backend
docker-compose logs -f rag-frontend
```

### 性能监控

访问监控端点：
- Prometheus指标: `http://localhost:8080/api/actuator/prometheus`
- 应用信息: `http://localhost:8080/api/actuator/info`
- 系统指标: `http://localhost:8080/api/actuator/metrics`

### 数据备份

```bash
# 备份H2数据库
cp -r data/ backup/data-$(date +%Y%m%d)/

# 备份Redis数据
redis-cli --rdb backup/redis-$(date +%Y%m%d).rdb

# 备份配置文件
tar -czf backup/config-$(date +%Y%m%d).tar.gz src/main/resources/application*.yml
```

## 故障排除

### 常见问题

**1. 后端启动失败**
```bash
# 检查Java版本
java -version

# 检查端口占用
netstat -tlnp | grep 8080

# 查看详细错误日志
java -jar target/knowledge-base-*.jar --debug
```

**2. Ollama连接失败**
```bash
# 检查Ollama服务状态
ollama list

# 测试连接
curl http://localhost:11434/api/tags

# 重启Ollama服务
pkill ollama
ollama serve
```

**3. Redis连接失败**
```bash
# 检查Redis服务状态
redis-cli ping

# 查看Redis日志
sudo journalctl -u redis -f

# 切换到H2+Lucene模式
export VECTOR_DATABASE=h2-lucene
```

**4. 前端无法访问后端**
```bash
# 检查CORS配置
curl -H "Origin: http://localhost:3000" \
     -H "Access-Control-Request-Method: POST" \
     -H "Access-Control-Request-Headers: X-Requested-With" \
     -X OPTIONS \
     http://localhost:8080/api/chat/ask

# 检查代理配置
cat frontend/vite.config.ts
```

### 性能优化

**1. JVM调优**
```bash
# 增加堆内存
export JAVA_OPTS="-Xmx8g -Xms4g"

# 启用G1垃圾收集器
export JAVA_OPTS="$JAVA_OPTS -XX:+UseG1GC"

# 启用JIT编译优化
export JAVA_OPTS="$JAVA_OPTS -XX:+TieredCompilation"
```

**2. 数据库优化**
```bash
# Redis内存优化
redis-cli CONFIG SET maxmemory 4gb
redis-cli CONFIG SET maxmemory-policy allkeys-lru

# H2数据库优化
export DB_OPTS=";CACHE_SIZE=65536;ANALYZE_AUTO=1000"
```

**3. 网络优化**
```bash
# 增加文件描述符限制
echo "* soft nofile 65536" >> /etc/security/limits.conf
echo "* hard nofile 65536" >> /etc/security/limits.conf

# 优化TCP参数
echo "net.core.somaxconn = 65535" >> /etc/sysctl.conf
sysctl -p
```

## 安全建议

1. **网络安全**
   - 使用防火墙限制端口访问
   - 配置HTTPS证书
   - 启用CORS保护

2. **数据安全**
   - 定期备份数据
   - 加密敏感配置
   - 限制文件上传大小

3. **访问控制**
   - 配置用户认证
   - 实施API限流
   - 监控异常访问

## 支持和联系

如果在部署过程中遇到问题，请：

1. 查看日志文件获取详细错误信息
2. 检查系统资源使用情况
3. 参考故障排除章节
4. 提交Issue到项目仓库

---

**注意**: 本系统设计为完全本地化部署，不会向外部发送任何数据。所有AI模型和数据处理都在本地完成，确保数据隐私和安全。