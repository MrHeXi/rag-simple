@echo off
REM RAG知识库系统启动脚本 - Windows版本
REM 用于生产环境部署和启动整个系统

setlocal enabledelayedexpansion

REM 配置变量
set PROJECT_DIR=%~dp0
set BACKEND_DIR=%PROJECT_DIR%
set FRONTEND_DIR=%PROJECT_DIR%frontend
set DATA_DIR=%PROJECT_DIR%data
set LOGS_DIR=%PROJECT_DIR%logs

REM 服务配置
if "%BACKEND_PORT%"=="" set BACKEND_PORT=8080
if "%FRONTEND_PORT%"=="" set FRONTEND_PORT=3000
if "%OLLAMA_PORT%"=="" set OLLAMA_PORT=11434
if "%REDIS_PORT%"=="" set REDIS_PORT=6379

REM 环境配置
if "%SPRING_PROFILES_ACTIVE%"=="" set SPRING_PROFILES_ACTIVE=prod
if "%JAVA_OPTS%"=="" set JAVA_OPTS=-Xmx4g -Xms2g -XX:+UseG1GC

REM 颜色定义（Windows不支持，使用文本）
set INFO_PREFIX=[INFO]
set WARN_PREFIX=[WARN]
set ERROR_PREFIX=[ERROR]
set STEP_PREFIX=[STEP]

goto :main

:log_info
echo %INFO_PREFIX% %~1
goto :eof

:log_warn
echo %WARN_PREFIX% %~1
goto :eof

:log_error
echo %ERROR_PREFIX% %~1
goto :eof

:log_step
echo %STEP_PREFIX% %~1
goto :eof

:check_dependencies
call :log_step "检查系统依赖..."

REM 检查Java
java -version >nul 2>&1
if errorlevel 1 (
    call :log_error "Java未安装或未在PATH中"
    exit /b 1
)

for /f "tokens=3" %%i in ('java -version 2^>^&1 ^| findstr /i version') do (
    set JAVA_VERSION=%%i
    set JAVA_VERSION=!JAVA_VERSION:"=!
)
call :log_info "Java版本: !JAVA_VERSION!"

REM 检查Maven
mvn -version >nul 2>&1
if errorlevel 1 (
    call :log_error "Maven未安装或未在PATH中"
    exit /b 1
)

for /f "tokens=3" %%i in ('mvn -version 2^>^&1 ^| findstr "Apache Maven"') do (
    set MVN_VERSION=%%i
)
call :log_info "Maven版本: !MVN_VERSION!"

REM 检查Node.js
node --version >nul 2>&1
if errorlevel 1 (
    call :log_error "Node.js未安装或未在PATH中"
    exit /b 1
)

for /f %%i in ('node --version') do set NODE_VERSION=%%i
call :log_info "Node.js版本: !NODE_VERSION!"

REM 检查npm
npm --version >nul 2>&1
if errorlevel 1 (
    call :log_error "npm未安装或未在PATH中"
    exit /b 1
)

for /f %%i in ('npm --version') do set NPM_VERSION=%%i
call :log_info "npm版本: !NPM_VERSION!"

goto :eof

:check_ollama
call :log_step "检查Ollama服务..."

ollama --version >nul 2>&1
if errorlevel 1 (
    call :log_warn "Ollama未安装，请先安装Ollama"
    call :log_info "下载地址: https://ollama.ai/download"
    exit /b 1
)

REM 检查Ollama服务是否运行
curl -s http://localhost:%OLLAMA_PORT%/api/tags >nul 2>&1
if errorlevel 1 (
    call :log_warn "Ollama服务未运行，请手动启动Ollama"
    call :log_info "启动命令: ollama serve"
    exit /b 1
)

call :log_info "Ollama服务运行正常"

REM 检查必需的模型
call :log_step "检查Ollama模型..."

if "%EMBEDDING_MODEL%"=="" set EMBEDDING_MODEL=nomic-embed-text
if "%LLM_MODEL%"=="" set LLM_MODEL=deepseek-r1:1.5b

ollama list | findstr "%EMBEDDING_MODEL%" >nul 2>&1
if errorlevel 1 (
    call :log_warn "嵌入模型 %EMBEDDING_MODEL% 未安装，正在下载..."
    ollama pull %EMBEDDING_MODEL%
)

ollama list | findstr "%LLM_MODEL%" >nul 2>&1
if errorlevel 1 (
    call :log_warn "LLM模型 %LLM_MODEL% 未安装，正在下载..."
    ollama pull %LLM_MODEL%
)

call :log_info "Ollama模型检查完成"
goto :eof

:check_redis
call :log_step "检查Redis服务..."

redis-server --version >nul 2>&1
if errorlevel 1 (
    call :log_warn "Redis未安装，将使用H2+Lucene作为向量存储"
    set VECTOR_DATABASE=h2-lucene
    goto :eof
)

redis-cli -p %REDIS_PORT% ping >nul 2>&1
if errorlevel 1 (
    call :log_warn "Redis服务未运行，将使用H2+Lucene作为向量存储"
    set VECTOR_DATABASE=h2-lucene
) else (
    call :log_info "Redis服务运行正常"
    set VECTOR_DATABASE=redis
)

goto :eof

:create_directories
call :log_step "创建必要的目录..."

if not exist "%DATA_DIR%\prod" mkdir "%DATA_DIR%\prod"
if not exist "%LOGS_DIR%" mkdir "%LOGS_DIR%"
if not exist "%PROJECT_DIR%temp" mkdir "%PROJECT_DIR%temp"

call :log_info "目录创建完成"
goto :eof

:build_backend
call :log_step "构建后端应用..."

cd /d "%BACKEND_DIR%"

REM 跳过测试构建（生产环境）
mvn clean package -DskipTests

if errorlevel 1 (
    call :log_error "后端构建失败"
    exit /b 1
)

call :log_info "后端构建成功"
goto :eof

:build_frontend
call :log_step "构建前端应用..."

cd /d "%FRONTEND_DIR%"

REM 安装依赖
if not exist "node_modules" (
    call :log_info "安装前端依赖..."
    npm install
)

REM 构建生产版本
npm run build

if errorlevel 1 (
    call :log_error "前端构建失败"
    exit /b 1
)

call :log_info "前端构建成功"
goto :eof

:start_backend
call :log_step "启动后端服务..."

cd /d "%BACKEND_DIR%"

REM 查找JAR文件
for %%f in (target\knowledge-base-*.jar) do set JAR_FILE=%%f

if not exist "%JAR_FILE%" (
    call :log_error "未找到JAR文件，请先构建项目"
    exit /b 1
)

REM 启动Spring Boot应用
start "RAG Backend" java %JAVA_OPTS% -Dspring.profiles.active=%SPRING_PROFILES_ACTIVE% -Dserver.port=%BACKEND_PORT% -jar "%JAR_FILE%"

call :log_info "后端服务启动中..."

REM 等待服务启动
call :log_info "等待后端服务启动..."
set /a count=0
:wait_backend
set /a count+=1
if %count% gtr 30 (
    call :log_error "后端服务启动超时"
    exit /b 1
)

curl -s http://localhost:%BACKEND_PORT%/api/actuator/health >nul 2>&1
if errorlevel 1 (
    timeout /t 2 /nobreak >nul
    goto :wait_backend
)

call :log_info "后端服务启动成功"
goto :eof

:start_frontend
call :log_step "启动前端服务..."

cd /d "%FRONTEND_DIR%"

REM 检查是否有构建产物
if not exist "dist" (
    call :log_error "前端构建产物不存在，请先构建前端"
    exit /b 1
)

REM 启动前端服务（使用简单的HTTP服务器）
where serve >nul 2>&1
if errorlevel 1 (
    call :log_info "安装serve工具..."
    npm install -g serve
)

start "RAG Frontend" serve -s dist -l %FRONTEND_PORT%

call :log_info "前端服务启动中..."

REM 等待服务启动
call :log_info "等待前端服务启动..."
set /a count=0
:wait_frontend
set /a count+=1
if %count% gtr 20 (
    call :log_warn "前端服务启动检查超时，但可能正在启动中"
    goto :eof
)

curl -s http://localhost:%FRONTEND_PORT% >nul 2>&1
if errorlevel 1 (
    timeout /t 2 /nobreak >nul
    goto :wait_frontend
)

call :log_info "前端服务启动成功"
goto :eof

:show_status
call :log_step "服务状态检查..."

echo ==========================================
echo RAG知识库系统服务状态
echo ==========================================

REM 后端服务状态
curl -s http://localhost:%BACKEND_PORT%/api/actuator/health >nul 2>&1
if errorlevel 1 (
    echo 后端服务: 未运行
) else (
    echo 后端服务: 运行中 ^(http://localhost:%BACKEND_PORT%^)
)

REM 前端服务状态
curl -s http://localhost:%FRONTEND_PORT% >nul 2>&1
if errorlevel 1 (
    echo 前端服务: 未运行
) else (
    echo 前端服务: 运行中 ^(http://localhost:%FRONTEND_PORT%^)
)

REM Ollama服务状态
curl -s http://localhost:%OLLAMA_PORT%/api/tags >nul 2>&1
if errorlevel 1 (
    echo Ollama服务: 未运行
) else (
    echo Ollama服务: 运行中 ^(http://localhost:%OLLAMA_PORT%^)
)

REM Redis服务状态（如果使用）
if "%VECTOR_DATABASE%"=="redis" (
    redis-cli -p %REDIS_PORT% ping >nul 2>&1
    if errorlevel 1 (
        echo Redis服务: 未运行
    ) else (
        echo Redis服务: 运行中 ^(localhost:%REDIS_PORT%^)
    )
) else (
    echo 向量存储: H2+Lucene ^(内嵌模式^)
)

echo ==========================================
echo 访问地址:
echo   前端界面: http://localhost:%FRONTEND_PORT%
echo   后端API:  http://localhost:%BACKEND_PORT%/api
echo   健康检查: http://localhost:%BACKEND_PORT%/api/actuator/health
echo ==========================================

echo 日志文件:
echo   应用日志: %LOGS_DIR%\rag-knowledge-base.log
echo ==========================================

goto :eof

:stop_services
call :log_step "停止服务..."

REM 停止Java进程（后端）
for /f "tokens=2" %%i in ('tasklist /fi "imagename eq java.exe" /fo csv ^| findstr "knowledge-base"') do (
    taskkill /pid %%i /f >nul 2>&1
)

REM 停止Node.js进程（前端）
for /f "tokens=2" %%i in ('tasklist /fi "imagename eq node.exe" /fo csv ^| findstr "serve"') do (
    taskkill /pid %%i /f >nul 2>&1
)

call :log_info "服务已停止"
goto :eof

:main
if "%1"=="start" (
    call :log_info "启动RAG知识库系统..."
    call :check_dependencies
    if errorlevel 1 exit /b 1
    call :check_ollama
    if errorlevel 1 exit /b 1
    call :check_redis
    call :create_directories
    call :build_backend
    if errorlevel 1 exit /b 1
    call :build_frontend
    if errorlevel 1 exit /b 1
    call :start_backend
    if errorlevel 1 exit /b 1
    call :start_frontend
    call :show_status
) else if "%1"=="stop" (
    call :log_info "停止RAG知识库系统..."
    call :stop_services
) else if "%1"=="restart" (
    call :log_info "重启RAG知识库系统..."
    call :stop_services
    timeout /t 3 /nobreak >nul
    call :main start
) else if "%1"=="status" (
    call :show_status
) else if "%1"=="build" (
    call :log_info "构建RAG知识库系统..."
    call :check_dependencies
    if errorlevel 1 exit /b 1
    call :build_backend
    if errorlevel 1 exit /b 1
    call :build_frontend
    if errorlevel 1 exit /b 1
    call :log_info "构建完成"
) else (
    echo 用法: %0 {start^|stop^|restart^|status^|build}
    echo.
    echo 命令说明:
    echo   start   - 启动整个系统（包括构建）
    echo   stop    - 停止所有服务
    echo   restart - 重启系统
    echo   status  - 显示服务状态
    echo   build   - 仅构建项目
    echo.
    echo 环境变量:
    echo   SPRING_PROFILES_ACTIVE - Spring配置文件 ^(默认: prod^)
    echo   BACKEND_PORT          - 后端端口 ^(默认: 8080^)
    echo   FRONTEND_PORT         - 前端端口 ^(默认: 3000^)
    echo   OLLAMA_PORT           - Ollama端口 ^(默认: 11434^)
    echo   REDIS_PORT            - Redis端口 ^(默认: 6379^)
    echo   JAVA_OPTS             - Java启动参数
    exit /b 1
)

endlocal