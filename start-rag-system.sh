#!/bin/bash

# RAG知识库系统启动脚本
# 用于生产环境部署和启动整个系统

set -e

# 颜色定义
RED='\033[0;31m'
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
BLUE='\033[0;34m'
NC='\033[0m' # No Color

# 日志函数
log_info() {
    echo -e "${GREEN}[INFO]${NC} $1"
}

log_warn() {
    echo -e "${YELLOW}[WARN]${NC} $1"
}

log_error() {
    echo -e "${RED}[ERROR]${NC} $1"
}

log_step() {
    echo -e "${BLUE}[STEP]${NC} $1"
}

# 配置变量
JAVA_HOME=${JAVA_HOME:-$(which java | xargs dirname | xargs dirname)}
MAVEN_HOME=${MAVEN_HOME:-$(which mvn | xargs dirname | xargs dirname)}
NODE_HOME=${NODE_HOME:-$(which node | xargs dirname | xargs dirname)}

# 项目配置
PROJECT_DIR=$(cd "$(dirname "$0")" && pwd)
BACKEND_DIR="$PROJECT_DIR"
FRONTEND_DIR="$PROJECT_DIR/frontend"
DATA_DIR="$PROJECT_DIR/data"
LOGS_DIR="$PROJECT_DIR/logs"

# 服务配置
BACKEND_PORT=${BACKEND_PORT:-8080}
FRONTEND_PORT=${FRONTEND_PORT:-3000}
OLLAMA_PORT=${OLLAMA_PORT:-11434}
REDIS_PORT=${REDIS_PORT:-6379}

# 环境配置
SPRING_PROFILES_ACTIVE=${SPRING_PROFILES_ACTIVE:-prod}
JAVA_OPTS=${JAVA_OPTS:-"-Xmx4g -Xms2g -XX:+UseG1GC"}

# 检查依赖
check_dependencies() {
    log_step "检查系统依赖..."
    
    # 检查Java
    if ! command -v java &> /dev/null; then
        log_error "Java未安装或未在PATH中"
        exit 1
    fi
    
    JAVA_VERSION=$(java -version 2>&1 | head -n1 | cut -d'"' -f2 | cut -d'.' -f1-2)
    log_info "Java版本: $JAVA_VERSION"
    
    # 检查Maven
    if ! command -v mvn &> /dev/null; then
        log_error "Maven未安装或未在PATH中"
        exit 1
    fi
    
    MVN_VERSION=$(mvn -version | head -n1 | cut -d' ' -f3)
    log_info "Maven版本: $MVN_VERSION"
    
    # 检查Node.js
    if ! command -v node &> /dev/null; then
        log_error "Node.js未安装或未在PATH中"
        exit 1
    fi
    
    NODE_VERSION=$(node --version)
    log_info "Node.js版本: $NODE_VERSION"
    
    # 检查npm
    if ! command -v npm &> /dev/null; then
        log_error "npm未安装或未在PATH中"
        exit 1
    fi
    
    NPM_VERSION=$(npm --version)
    log_info "npm版本: $NPM_VERSION"
}

# 检查Ollama服务
check_ollama() {
    log_step "检查Ollama服务..."
    
    if ! command -v ollama &> /dev/null; then
        log_warn "Ollama未安装，请先安装Ollama"
        log_info "安装命令: curl -fsSL https://ollama.ai/install.sh | sh"
        return 1
    fi
    
    # 检查Ollama服务是否运行
    if ! curl -s http://localhost:$OLLAMA_PORT/api/tags &> /dev/null; then
        log_warn "Ollama服务未运行，正在启动..."
        ollama serve &
        sleep 5
        
        if ! curl -s http://localhost:$OLLAMA_PORT/api/tags &> /dev/null; then
            log_error "无法启动Ollama服务"
            return 1
        fi
    fi
    
    log_info "Ollama服务运行正常"
    
    # 检查必需的模型
    log_step "检查Ollama模型..."
    
    EMBEDDING_MODEL=${EMBEDDING_MODEL:-nomic-embed-text}
    LLM_MODEL=${LLM_MODEL:-deepseek-r1:1.5b}
    
    if ! ollama list | grep -q "$EMBEDDING_MODEL"; then
        log_warn "嵌入模型 $EMBEDDING_MODEL 未安装，正在下载..."
        ollama pull "$EMBEDDING_MODEL"
    fi
    
    if ! ollama list | grep -q "$LLM_MODEL"; then
        log_warn "LLM模型 $LLM_MODEL 未安装，正在下载..."
        ollama pull "$LLM_MODEL"
    fi
    
    log_info "Ollama模型检查完成"
}

# 检查Redis服务（可选）
check_redis() {
    log_step "检查Redis服务..."
    
    if command -v redis-server &> /dev/null; then
        if ! redis-cli -p $REDIS_PORT ping &> /dev/null; then
            log_warn "Redis服务未运行，正在启动..."
            redis-server --daemonize yes --port $REDIS_PORT
            sleep 2
        fi
        
        if redis-cli -p $REDIS_PORT ping &> /dev/null; then
            log_info "Redis服务运行正常"
            export VECTOR_DATABASE=redis
        else
            log_warn "Redis服务启动失败，将使用H2+Lucene作为向量存储"
            export VECTOR_DATABASE=h2-lucene
        fi
    else
        log_warn "Redis未安装，将使用H2+Lucene作为向量存储"
        export VECTOR_DATABASE=h2-lucene
    fi
}

# 创建必要的目录
create_directories() {
    log_step "创建必要的目录..."
    
    mkdir -p "$DATA_DIR/prod"
    mkdir -p "$LOGS_DIR"
    mkdir -p "$PROJECT_DIR/temp"
    
    log_info "目录创建完成"
}

# 构建后端
build_backend() {
    log_step "构建后端应用..."
    
    cd "$BACKEND_DIR"
    
    # 跳过测试构建（生产环境）
    mvn clean package -DskipTests -Pprod
    
    if [ $? -eq 0 ]; then
        log_info "后端构建成功"
    else
        log_error "后端构建失败"
        exit 1
    fi
}

# 构建前端
build_frontend() {
    log_step "构建前端应用..."
    
    cd "$FRONTEND_DIR"
    
    # 安装依赖
    if [ ! -d "node_modules" ]; then
        log_info "安装前端依赖..."
        npm install
    fi
    
    # 构建生产版本
    npm run build
    
    if [ $? -eq 0 ]; then
        log_info "前端构建成功"
    else
        log_error "前端构建失败"
        exit 1
    fi
}

# 启动后端服务
start_backend() {
    log_step "启动后端服务..."
    
    cd "$BACKEND_DIR"
    
    # 设置环境变量
    export SPRING_PROFILES_ACTIVE="$SPRING_PROFILES_ACTIVE"
    export SERVER_PORT="$BACKEND_PORT"
    
    # 启动Spring Boot应用
    nohup java $JAVA_OPTS \
        -Dspring.profiles.active="$SPRING_PROFILES_ACTIVE" \
        -Dserver.port="$BACKEND_PORT" \
        -jar target/knowledge-base-*.jar \
        > "$LOGS_DIR/backend.log" 2>&1 &
    
    BACKEND_PID=$!
    echo $BACKEND_PID > "$PROJECT_DIR/backend.pid"
    
    log_info "后端服务启动中，PID: $BACKEND_PID"
    
    # 等待服务启动
    log_info "等待后端服务启动..."
    for i in {1..30}; do
        if curl -s http://localhost:$BACKEND_PORT/api/actuator/health &> /dev/null; then
            log_info "后端服务启动成功"
            return 0
        fi
        sleep 2
    done
    
    log_error "后端服务启动超时"
    return 1
}

# 启动前端服务
start_frontend() {
    log_step "启动前端服务..."
    
    cd "$FRONTEND_DIR"
    
    # 启动前端开发服务器或使用nginx等静态服务器
    if [ "$NODE_ENV" = "production" ]; then
        # 生产环境：使用简单的HTTP服务器
        if command -v serve &> /dev/null; then
            nohup serve -s dist -l $FRONTEND_PORT > "$LOGS_DIR/frontend.log" 2>&1 &
        else
            log_warn "serve命令未找到，使用npm serve"
            npm install -g serve
            nohup serve -s dist -l $FRONTEND_PORT > "$LOGS_DIR/frontend.log" 2>&1 &
        fi
    else
        # 开发环境：使用Vite开发服务器
        nohup npm run dev > "$LOGS_DIR/frontend.log" 2>&1 &
    fi
    
    FRONTEND_PID=$!
    echo $FRONTEND_PID > "$PROJECT_DIR/frontend.pid"
    
    log_info "前端服务启动中，PID: $FRONTEND_PID"
    
    # 等待服务启动
    log_info "等待前端服务启动..."
    for i in {1..20}; do
        if curl -s http://localhost:$FRONTEND_PORT &> /dev/null; then
            log_info "前端服务启动成功"
            return 0
        fi
        sleep 2
    done
    
    log_warn "前端服务启动检查超时，但可能正在启动中"
}

# 显示服务状态
show_status() {
    log_step "服务状态检查..."
    
    echo "=========================================="
    echo "RAG知识库系统服务状态"
    echo "=========================================="
    
    # 后端服务状态
    if curl -s http://localhost:$BACKEND_PORT/api/actuator/health &> /dev/null; then
        echo -e "后端服务: ${GREEN}运行中${NC} (http://localhost:$BACKEND_PORT)"
    else
        echo -e "后端服务: ${RED}未运行${NC}"
    fi
    
    # 前端服务状态
    if curl -s http://localhost:$FRONTEND_PORT &> /dev/null; then
        echo -e "前端服务: ${GREEN}运行中${NC} (http://localhost:$FRONTEND_PORT)"
    else
        echo -e "前端服务: ${RED}未运行${NC}"
    fi
    
    # Ollama服务状态
    if curl -s http://localhost:$OLLAMA_PORT/api/tags &> /dev/null; then
        echo -e "Ollama服务: ${GREEN}运行中${NC} (http://localhost:$OLLAMA_PORT)"
    else
        echo -e "Ollama服务: ${RED}未运行${NC}"
    fi
    
    # Redis服务状态（如果使用）
    if [ "$VECTOR_DATABASE" = "redis" ]; then
        if redis-cli -p $REDIS_PORT ping &> /dev/null; then
            echo -e "Redis服务: ${GREEN}运行中${NC} (localhost:$REDIS_PORT)"
        else
            echo -e "Redis服务: ${RED}未运行${NC}"
        fi
    else
        echo -e "向量存储: ${BLUE}H2+Lucene${NC} (内嵌模式)"
    fi
    
    echo "=========================================="
    echo "访问地址:"
    echo "  前端界面: http://localhost:$FRONTEND_PORT"
    echo "  后端API:  http://localhost:$BACKEND_PORT/api"
    echo "  健康检查: http://localhost:$BACKEND_PORT/api/actuator/health"
    echo "  API文档:  http://localhost:$BACKEND_PORT/api/swagger-ui.html"
    echo "=========================================="
    
    echo "日志文件:"
    echo "  后端日志: $LOGS_DIR/backend.log"
    echo "  前端日志: $LOGS_DIR/frontend.log"
    echo "  应用日志: $LOGS_DIR/rag-knowledge-base.log"
    echo "=========================================="
}

# 停止服务
stop_services() {
    log_step "停止服务..."
    
    # 停止后端服务
    if [ -f "$PROJECT_DIR/backend.pid" ]; then
        BACKEND_PID=$(cat "$PROJECT_DIR/backend.pid")
        if kill -0 $BACKEND_PID 2>/dev/null; then
            kill $BACKEND_PID
            log_info "后端服务已停止"
        fi
        rm -f "$PROJECT_DIR/backend.pid"
    fi
    
    # 停止前端服务
    if [ -f "$PROJECT_DIR/frontend.pid" ]; then
        FRONTEND_PID=$(cat "$PROJECT_DIR/frontend.pid")
        if kill -0 $FRONTEND_PID 2>/dev/null; then
            kill $FRONTEND_PID
            log_info "前端服务已停止"
        fi
        rm -f "$PROJECT_DIR/frontend.pid"
    fi
}

# 主函数
main() {
    case "$1" in
        "start")
            log_info "启动RAG知识库系统..."
            check_dependencies
            check_ollama
            check_redis
            create_directories
            build_backend
            build_frontend
            start_backend
            start_frontend
            show_status
            ;;
        "stop")
            log_info "停止RAG知识库系统..."
            stop_services
            ;;
        "restart")
            log_info "重启RAG知识库系统..."
            stop_services
            sleep 3
            main start
            ;;
        "status")
            show_status
            ;;
        "build")
            log_info "构建RAG知识库系统..."
            check_dependencies
            build_backend
            build_frontend
            log_info "构建完成"
            ;;
        *)
            echo "用法: $0 {start|stop|restart|status|build}"
            echo ""
            echo "命令说明:"
            echo "  start   - 启动整个系统（包括构建）"
            echo "  stop    - 停止所有服务"
            echo "  restart - 重启系统"
            echo "  status  - 显示服务状态"
            echo "  build   - 仅构建项目"
            echo ""
            echo "环境变量:"
            echo "  SPRING_PROFILES_ACTIVE - Spring配置文件 (默认: prod)"
            echo "  BACKEND_PORT          - 后端端口 (默认: 8080)"
            echo "  FRONTEND_PORT         - 前端端口 (默认: 3000)"
            echo "  OLLAMA_PORT           - Ollama端口 (默认: 11434)"
            echo "  REDIS_PORT            - Redis端口 (默认: 6379)"
            echo "  JAVA_OPTS             - Java启动参数"
            exit 1
            ;;
    esac
}

# 执行主函数
main "$@"