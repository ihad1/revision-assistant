# 期末复习助手（后端）

基于 RAG（检索增强生成）的课程复习问答后端：上传 PDF/PPT 课件 → 解析切块 → 本地向量化 → 索引 → 结合 DeepSeek 进行流式问答，并给出引用来源。

## 技术栈

- **Java 21** + **Spring Boot 3.5.3**
- **MyBatis-Plus 3.5.12** + **MySQL 8**
- **Apache PDFBox / POI**：PDF、PPT、PPTX 解析
- **ONNX Runtime + DJL tokenizer**：本地 BGE-small-zh 文本向量化（512 维）
- **DeepSeek API**：流式问答（SSE）

## 环境要求

- JDK 21
- MySQL 8.x（本地 3306 端口）
- Maven（项目自带 `mvnw`，可不装全局 Maven）
- 向量模型文件（见下方「准备模型文件」）

## 快速开始

### 1. 建库并导入表结构

```bash
# 会创建 revision 库和全部表；如库已存在只想建表，也可直接导入
mysql -u root -p < schema.sql
```

> 表结构见 `schema.sql`。级联删除由应用层负责，脚本不建外键。

### 2. 准备模型文件

向量模型不在仓库里（`data/` 已被 git 忽略）。需要把 **BGE-small-zh**（512 维，ONNX 格式）放到：

```
data/models/bge-small-zh/
├── model.onnx        # ONNX 权重
└── tokenizer.json    # HuggingFace 分词器
```

- 模型来源：BAAI 的 `bge-small-zh` 系列（如 `BAAI/bge-small-zh-v1.5`），需导出为 **ONNX** 并把 tokenizer 存为 `tokenizer.json`。
- 缺这两个文件**不会导致启动失败**，但向量化会降级为不可用，检索/问答将失效（见「注意事项」）。

### 3. 配置环境变量

项目读取两个环境变量（见 `.env.example`）：

| 变量 | 必填 | 说明 |
|---|---|---|
| `DB_PASSWORD` | 是（否则用默认值 `1234`） | MySQL root 密码 |
| `DEEPSEEK_API_KEY` | 问答功能需要 | DeepSeek API Key；不填可启动但问答会报错 |

> **Spring Boot 不会自动读取 `.env` 文件**，请用下面任一方式注入：
>
> - **IntelliJ IDEA**：Run → Edit Configurations → Environment variables 里填 `DB_PASSWORD=...;DEEPSEEK_API_KEY=...`
> - **命令行（bash）**：
>   ```bash
>   export DB_PASSWORD='你的密码'
>   export DEEPSEEK_API_KEY='你的key'
>   ```
> - **可选**：在 `application.yml` 里加一行 `spring.config.import: optional:file:.env[.properties]`，即可让根目录的 `.env`（`KEY=VALUE` 格式）被自动加载。

### 4. 运行

```bash
# 用自带的 Maven Wrapper 启动
./mvnw spring-boot:run        # macOS / Linux / Git Bash
mvnw.cmd spring-boot:run      # Windows CMD

# 或先在 IDE 里直接运行 RevisionApplication
```

默认端口 **8080**，访问 `http://localhost:8080/api/health` 自检（会返回数据库与模型状态）。

## API 一览

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/api/health` | 健康检查（DB / 模型状态） |
| POST | `/api/courses` | 创建课程 `{name, examDate?}` |
| GET | `/api/courses` | 课程列表 |
| GET | `/api/courses/{id}` | 课程详情（含文件/切块/会话统计） |
| PUT | `/api/courses/{id}` | 更新课程 |
| DELETE | `/api/courses/{id}` | 删除课程（级联删文件、切块、会话及磁盘文件） |
| POST | `/api/courses/{id}/files` | 上传课件（multipart，支持 pdf/ppt/pptx，≤30MB） |
| GET | `/api/courses/{id}/files` | 课程文件列表 |
| GET | `/api/files/{id}/status` | 解析进度/状态 |
| GET | `/api/files/{id}/content` | 预览/下载原文件 |
| DELETE | `/api/files/{id}` | 删除文件 |
| POST | `/api/courses/{id}/chat` | 流式问答（SSE）`{sessionId?, question}` |
| GET | `/api/courses/{id}/sessions` | 课程下的问答会话列表 |
| GET | `/api/sessions/{id}/messages` | 会话消息记录 |
| DELETE | `/api/sessions/{id}` | 删除会话 |

## 配置项（application.yml）

| 配置 | 默认 | 说明 |
|---|---|---|
| `server.port` | `8080` | 服务端口 |
| `spring.servlet.multipart.max-file-size` | `30MB` | 单文件上传上限（与 `app.limits.max-file-size` 需保持一致） |
| `app.upload-dir` | `./data/uploads` | 上传文件存储目录（**相对启动工作目录**） |
| `app.model-dir` | `./data/models/bge-small-zh` | 向量模型目录（相对启动工作目录） |
| `app.deepseek-key` | `${DEEPSEEK_API_KEY:}` | DeepSeek Key |
| `app.retrieval.threshold` | `0.48` | 检索相似度阈值 |
| `app.retrieval.top-k` | `5` | 检索返回块数 |
| `app.limits.max-file-size` | `31457280`（30MB） | 单文件大小上限 |
| `app.limits.max-files-per-course` | `20` | 每课程文件数上限 |
| `app.limits.max-total-size-per-course` | `524288000`（500MB） | 每课程文件总大小上限 |

## 目录结构

```
src/main/java/com/revision/
├── controller/     # REST 接口
├── service/        # 业务逻辑（impl 实现）
├── ai/             # 文档解析、Embedder(ONNX)、DeepSeek 客户端
├── mapper/         # MyBatis-Plus Mapper
├── pojo/           # entity / dto / vo
└── config/         # AppProperties、线程池、Embedding 配置
src/main/resources/
├── application.yml
└── mapper/         # 自定义 SQL XML
data/               # 运行时数据（已被 git 忽略）
├── uploads/        # 上传文件：{courseId}/{uuid}.{ext}
└── models/         # 本地向量模型
```

## 注意事项

- **相对路径依赖启动目录**：`./data/...` 锚定的是 JVM 当前工作目录，不是项目根。请**始终从项目根目录启动**，否则会从别处找 `data`，导致模型加载失败 / 上传写错位置。
- **模型缺失会静默降级**：模型找不到时应用仍能启动，但向量化不可用、检索始终为空。表现为「能上传、问答却没用」，排查时先看启动日志里的 `embedding model load failed`。
- **`data/` 不进 git**：上传文件和约 90MB 的模型都被忽略；换机器需自行准备模型。
- **密钥安全**：`DB_PASSWORD` 不设时回退到默认 `1234`，请通过环境变量覆盖，勿把真实密码/Key 写进 `application.yml` 后提交。

## 已知限制

- 向量索引在**内存中**构建，进程重启后需重新解析/索引，未持久化到外部向量库。
