
# 项目：期末复习助手 — 后端开发

## 一、项目背景

单用户本地部署的学习工具。用户上传课件（PPT/PDF），系统解析成文本块并向量化，之后可以针对课件内容提问，答案必须严格来自课件原文，找不到就明确回答找不到。

核心功能：

1. 上传课件，异步解析，切块，再向量化
2. 基于课件内容的问答（RAG）
3. 引用溯源：答案标注来自哪个文件第几页

## 二、技术栈与硬约束

- JDK 21
- Spring Boot 
- MyBatis-Plus 3.5.x
- MySQL 8（唯一外部依赖）
- Maven，编译用 `<release>21</release>` 和 `<encoding>UTF-8</encoding>`
- 本地磁盘存文件
- 本地 ONNX 模型做 embedding（bge-small-zh-v1.5，512 维）
- DeepSeek API 做生成（OpenAI 兼容接口）

硬约束，必须遵守：
- 每次完成一个功能点后，都要进行测试，确保没有 bug。测试用例要覆盖所有功能点，确保代码正确性
- 每次实现一个功能后，要git commit，备注好功能点，确保代码可追溯
- 不要引入 Redis。单机单用户，用 ConcurrentHashMap 本地缓存即可
- 不要引入 Spring AI。DeepSeek 调用用 java.net.http.HttpClient 手写
- 不要引入向量数据库。向量存 MySQL BLOB，检索时加载到内存暴力算余弦
- 不要引入 MinIO。文件存本地磁盘
- 不要做用户系统。没有注册登录，没有 user 表
- 不要用 WebFlux。用 Spring MVC + SseEmitter
- 不要用 JPA。用 MyBatis-Plus
- controller层只做参数接收、校验、调用 Service、包装 Result。不许写业务逻辑，不许直接调 Mapper。所有数据操作都通过 Service 层进行，确保数据一致性和完整性
- controller层只做参数接收、校验、调用 Service、包装 Result。不许写业务逻辑，不许直接调 Mapper。所有数据操作都通过 Service 层进行，确保数据一致性和完整性
- service层只做业务逻辑，不许写参数接收、校验、包装 Result。所有数据操作都通过 Mapper 层进行，确保数据一致性和完整性
- mapper层只做数据操作，不许写业务逻辑，不许写参数接收、校验、包装 Result。所有数据操作都通过 Mapper 层进行，确保数据一致性和完整性
## 三、代码分层要求（重点）

### 3.1 包结构

```
com.revision
├── RevisionApplication.java
├── config/
│   ├── AsyncConfig.java          线程池
│   ├── WebConfig.java            CORS、静态资源
│   └── AppProperties.java        @ConfigurationProperties("app")
├── common/
│   ├── Result.java               统一响应 { code, message, data }
│   ├── ErrorCode.java            错误码枚举
│   ├── BizException.java
│   └── GlobalExceptionHandler.java
├── controller/
│   ├── CourseController.java
│   ├── FileController.java
│   ├── ChatController.java
│   └── HealthController.java
├── service/
│   ├── CourseService.java            接口
│   ├── FileService.java              接口
│   ├── ParseService.java             接口
│   ├── EmbeddingService.java         接口
│   ├── IndexService.java             接口
│   ├── RetrievalService.java         接口
│   ├── ChatService.java              接口
│   └── impl/
│       ├── CourseServiceImpl.java
│       ├── FileServiceImpl.java
│       ├── ParseServiceImpl.java
│       ├── EmbeddingServiceImpl.java
│       ├── IndexServiceImpl.java
│       ├── RetrievalServiceImpl.java
│       └── ChatServiceImpl.java
├── mapper/
│   ├── CourseMapper.java
│   ├── DocFileMapper.java
│   ├── ChunkMapper.java
│   ├── QaSessionMapper.java
│   └── QaMessageMapper.java
├── pojo/
│   ├── entity/
│   │   ├── Course.java
│   │   ├── DocFile.java
│   │   ├── Chunk.java
│   │   ├── QaSession.java
│   │   └── QaMessage.java
│   ├── dto/
│   │   ├── CreateCourseDTO.java
│   │   ├── UpdateCourseDTO.java
│   │   └── ChatDTO.java
│   └── vo/
│       ├── CourseVO.java
│       ├── CourseDetailVO.java
│       ├── DocFileVO.java
│       ├── FileStatusVO.java
│       ├── QaSessionVO.java
│       ├── QaMessageVO.java
│       └── CitationVO.java
└── ai/
    ├── DocumentParser.java
    ├── Chunker.java
    ├── Embedder.java
    └── DeepSeekClient.java
```

### 3.2 分层规则

- Controller：只做参数接收、校验、调用 Service、包装 Result。不许写业务逻辑，不许直接调 Mapper
- Service：定义接口 `XxxService` 加实现类 `XxxServiceImpl`。Controller 注入接口，不是实现类
- entity 只在 Service 和 Mapper 内部流转，绝不直接返回给前端。返回一律转成 vo，接收一律用 dto。转换方法放在 Service 里
- Mapper 只被 Service 调用

### 3.3 Mapper 写法约定（重要）

简单 SQL 用注解：

```java
@Mapper
public interface CourseMapper extends BaseMapper<Course> {

    @Select("SELECT * FROM course ORDER BY created_at DESC")
    List<Course> selectAllOrderByCreated();

    @Select("SELECT COUNT(*) FROM chunk WHERE course_id = #{courseId}")
    int countChunks(@Param("courseId") Long courseId);

    @Update("UPDATE doc_file SET status = #{status}, progress = #{progress} WHERE id = #{id}")
    int updateStatus(@Param("id") Long id,
                     @Param("status") String status,
                     @Param("progress") int progress);

    @Delete("DELETE FROM chunk WHERE file_id = #{fileId}")
    int deleteByFileId(@Param("fileId") Long fileId);
}
```

复杂 SQL 用 XML，放在 `src/main/resources/mapper/` 下。

适用场景：动态条件 `<if>`/`<where>`、批量插入 `<foreach>`、多表 join、需要自定义 resultMap。

例：chunk 批量插入，接口声明：

```java
int batchInsert(@Param("list") List<Chunk> list);
```

对应 XML：

```xml
<insert id="batchInsert">
  INSERT INTO chunk (course_id, file_id, page_no, seq, content, char_count, embedding, dim)
  VALUES
  <foreach collection="list" item="c" separator=",">
    (#{c.courseId}, #{c.fileId}, #{c.pageNo}, #{c.seq},
     #{c.content}, #{c.charCount}, #{c.embedding}, #{c.dim})
  </foreach>
</insert>
```

例：检索时只查 id 和向量，省内存：

```xml
<select id="selectVectorsByCourse" resultType="map">
  SELECT id, embedding FROM chunk WHERE course_id = #{courseId}
</select>
```

必须配 mapper-locations：

```yaml
mybatis-plus:
  mapper-locations: classpath*:/mapper/**/*.xml
  configuration:
    map-underscore-to-camel-case: true
```

## 四、数据库

表结构已建好，共 5 张表：course、doc_file、chunk、qa_session、qa_message。不要修改表结构，不要新增表。

关键字段：

- doc_file.status：PENDING / PARSING / SUCCESS / FAILED
- doc_file.progress：0-100
- doc_file.stage：阶段文字，如「解析中」「切块中」「向量化中」
- doc_file.stored_name：磁盘上的 UUID 文件名
- chunk.embedding：float32 数组的二进制，512 × 4 = 2048 字节
- chunk.course_id：冗余字段，检索免 join
- qa_message.citations：JSON 数组

## 五、接口契约

所有接口返回 `{ code, message, data }`，code=0 成功。HTTP 状态码恒为 200。

课程：

- POST /api/courses，body `{ name, examDate? }`，返回 CourseVO
- GET /api/courses，返回 List of CourseVO，含统计数据
- GET /api/courses/{id}，返回 CourseDetailVO
- PUT /api/courses/{id}，body `{ name?, examDate? }`，返回 CourseVO
- DELETE /api/courses/{id}，返回 null

文件：

- POST /api/courses/{id}/files，multipart 字段名 file，返回 DocFileVO
- GET /api/courses/{id}/files，返回 List of DocFileVO
- GET /api/files/{id}/status，返回 FileStatusVO
- DELETE /api/files/{id}，返回 null
- GET /api/files/{id}/content，文件流，PDF 用 inline，PPT 用 attachment

对话：

- POST /api/courses/{id}/chat，body `{ sessionId?, question }`，返回 SSE
- GET /api/courses/{id}/sessions，返回 List of QaSessionVO
- GET /api/sessions/{id}/messages，返回 List of QaMessageVO
- DELETE /api/sessions/{id}，返回 null

系统：

- GET /api/health，返回 `{ db, tables, model }`

错误码：

- 0 成功
- 1001 参数错误
- 1002 类型不支持
- 1003 文件过大
- 1004 配额超限
- 2001 资源不存在
- 2002 状态不允许
- 3001 解析失败
- 3002 课件中无相关内容
- 3003 无可用课件
- 4001 模型调用失败
- 5000 服务器内部错误

SSE 事件，名称必须完全一致：

```
event: session     data: {"sessionId":12}
event: token       data: {"text":"截"}
event: citations   data: {"citations":[{"fileId":3,"fileName":"第三章.pdf","fileType":"pdf","page":3,"snippet":"截断误差是指..."}]}
event: refused     data: {"reason":"NOT_FOUND","message":"课件中没有找到相关内容。","bestScore":0.312}
event: error       data: {"message":"模型调用失败，请稍后重试"}
event: done        data: {}
```

每个事件格式为 `event: xxx` 换行 `data: {json}` 换行换行，末尾必须两个换行。

## 六、核心模块实现要求

### 6.1 文件上传（FileServiceImpl.upload）

校验顺序，任何一步失败直接返回，不要先落盘：

1. 文件非空
2. 读前 8 字节判断魔数。PDF 是 `25 50 44 46`，PPT 是 `D0 CF 11 E0 A1 B1 1A E1`，PPTX 是 `50 4B 03 04`。扩展名和魔数必须同时匹配
3. 大小不超过 30MB
4. 该课程文件数小于 20
5. 该课程总大小加本文件不超过 500MB

通过后：存盘到 `{upload-dir}/{courseId}/{uuid}.{ext}`，插入 doc_file 且 status=PENDING，提交异步任务，立即返回 DocFileVO。

### 6.2 异步解析管线（ParseServiceImpl）

重要：`@Async` 方法定义在 ParseService 接口上，通过注入接口调用。不要在 Impl 内部用 `this.parse()` 调用，否则会绕过代理导致异步失效。确有需要就注入自身接口或用 ApplicationContext.getBean。

流程：

1. status=PARSING，stage=「解析中」，progress=5
2. DocumentParser 解析，拿到 List of PageText。更新 page_count、empty_pages，progress=30
3. Chunker 切块，stage=「切块中」，progress=50
4. 逐块 embed，每 20 条批量插入（走 XML foreach）。stage=「向量化中」，progress 从 50 递增到 95。更新 chunk_count
5. status=SUCCESS，progress=100

异常处理：任何一步失败就把 status 设为 FAILED，error_msg 存异常信息（截断到 1000 字），progress 保留失败时的值，不要抛到上层。

线程池配置：核心 2、最大 4、队列 50，任务命名前缀 `parse-`。

### 6.3 切块规则（Chunker）

常量必须用这些值：

```java
int MIN_CHUNK = 120;   // 一页够这个字数就独立成块
int MAX_CHUNK = 500;   // 超过按句子切
int TINY = 40;         // 短页累积低于这个值丢弃
```

规则：

- 页字数大于等于 120，独立成块，不和其他页合并
- 页字数小于 120，挂起，和后续短页累积
- 挂起短页累积大于等于 40 字，合成一个独立块
- 挂起短页小于 40 字，丢弃
- 单块超过 500 字，按 `[。！？；\n]` 切句

关键：长页永远不能被前面累积的短页拖累。

每个 chunk 记录 fileId、pageNo（块起始页）、seq（文件内序号）、content、charCount。

### 6.4 Embedding（EmbeddingServiceImpl 与 Embedder）

用 ONNX Runtime，不要用 DJL 的 ModelZoo，`djl://` 路径不可靠。

依赖：

```xml
<dependency>
  <groupId>ai.djl.huggingface</groupId>
  <artifactId>tokenizers</artifactId>
  <version>0.30.0</version>
</dependency>
<dependency>
  <groupId>com.microsoft.onnxruntime</groupId>
  <artifactId>onnxruntime</artifactId>
  <version>1.18.0</version>
</dependency>
```

模型文件放 `{model-dir}/`，需要 model.onnx 和 tokenizer.json。

推理要求，已验证过，必须一致：

- HuggingFaceTokenizer 用 addSpecialTokens=true，truncation=true，maxLength=512
- 输入 input_ids、attention_mask。仅当 session.getInputNames() 包含 token_type_ids 时才传它
- 输出取 `result.get(0)`，形状是 `[1, seq, 512]`
- 取 `[0][0]` 即 CLS token 作为句向量
- 做 L2 归一化。归一化后余弦相似度等于点积
- 维度必须校验为 512，不符直接抛异常

模型在应用启动时加载一次，用 @Bean 管理生命周期。加载失败时 /api/health 返回 model=fail，不要让应用启动失败。

### 6.5 向量索引与检索（IndexServiceImpl 与 RetrievalServiceImpl）

存储：embedding 用 `ByteBuffer.allocate(dim * 4).putFloat(...)` 转 byte[]，读时用 `ByteBuffer.wrap(bytes).getFloat()`。读写字节序必须保持一致。

内存索引结构：

```java
ConcurrentHashMap<Long, CourseIndex> cache;

class CourseIndex {
    long[] chunkIds;
    float[][] vectors;   // 已归一化
}
```

- 首次检索某课程时，用 selectVectorsByCourse 加载，只查 id 和 embedding，不查 content
- 文件解析成功、文件删除、课程删除时 `cache.remove(courseId)`
- 用 computeIfAbsent 保证并发安全

检索流程：

1. 检查该课程是否有 status=SUCCESS 的文件，没有就返回 NO_AVAILABLE_FILE
2. 把 question 做 embed 并归一化
3. 遍历 vectors 算点积，排序取 topK，默认 5
4. bestScore 小于 0.48 就返回 NOT_FOUND，不调模型
5. 按 topK 的 chunkIds 查库，拿 content、page_no、file_id、file_name
6. 返回 List of RetrievedChunk，含 score

阈值 0.48 必须做成配置项 `app.retrieval.threshold`，不要写死在代码里。

### 6.6 RAG 问答（ChatServiceImpl）

流程：

1. sessionId 为空则新建 qa_session，title 取 question 前 20 字
2. 发 event: session
3. 保存 user 消息
4. 检索。失败则发 refused 加 done，结束
5. 拼 prompt，调 DeepSeek 流式
6. 逐 token 发 event: token
7. 流结束后解析答案里的【片段N】标记
8. 映射回检索结果生成 citations，发 event: citations
9. 保存 assistant 消息，含 citations JSON 和 bestScore
10. 发 event: done

System prompt 用这个意思：

```
你是一个学习助手。请严格根据下面提供的课件片段回答问题。
如果片段中没有相关信息，直接回答「课件中没有找到相关内容。」，
禁止用你自己的知识补充。
回答末尾用【片段N】标注你依据的片段。
```

User prompt 格式：

```
课件片段：
【片段1】（来自 第三章.pdf 第3页）
截断误差是指……

【片段2】（来自 第三章.pdf 第4页）
舍入误差是指……

问题：截断误差和舍入误差有什么区别？
```

引用处理：用正则 `【片段(\d+)】` 提取全部编号，按编号映射到检索结果，只保留真正被引用的，不是全部 topK。

DeepSeek 调用：

- 端点 `https://api.deepseek.com/chat/completions`
- model 用 `deepseek-chat`，temperature 0.2，stream=true
- HttpClient 读流，逐行解析 `data: {...}`，取 `choices[0].delta.content`
- 跳过 `data: [DONE]`

SseEmitter 注意：

- 超时设 120 秒
- finally 里必须 complete()
- 客户端断开时捕获 IOException 静默结束，不要抛异常
- 每个事件格式为 `event: xxx` 换行 `data: {json}` 换行换行

### 6.7 级联删除

- 删课程：删子表记录，删磁盘目录 `{upload-dir}/{courseId}/`，`cache.remove(courseId)`
- 删文件：删 chunk，删磁盘文件，`cache.remove(courseId)`
- 删会话：删 message

磁盘删除失败只记日志，不能让接口报错。

## 七、配置

```yaml
server:
  port: 8080

spring:
  datasource:
    url: jdbc:mysql://localhost:3306/revision?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai&allowPublicKeyRetrieval=true
    username: root
    password: ${DB_PASSWORD:root}
  servlet:
    multipart:
      max-file-size: 30MB
      max-request-size: 35MB

mybatis-plus:
  mapper-locations: classpath*:/mapper/**/*.xml
  configuration:
    map-underscore-to-camel-case: true

app:
  upload-dir: ./data/uploads
  model-dir: ./data/models/bge-small-zh
  deepseek-key: ${DEEPSEEK_API_KEY:}
  retrieval:
    threshold: 0.48
    top-k: 5
  limits:
    max-file-size: 31457280
    max-files-per-course: 20
    max-total-size-per-course: 524288000
```

## 八、开发顺序

严格按顺序，每步跑通再做下一步：

1. 骨架：pom 加 yml 加 Result/ErrorCode/BizException/GlobalExceptionHandler 加 pojo 三层空包 加健康检查。验收：/api/health 返回 tables=5
2. 课程 CRUD，含 CourseService 与 Impl、CourseMapper、DTO 与 VO 转换。验收：Postman 增删改查全通
3. 文件上传加校验加存盘加列表。验收：文件落盘，库有记录，status=PENDING
4. DocumentParser 与 Chunker，先同步跑。验收：控制台打印正确的页数、空页数、块数
5. EmbeddingServiceImpl 与 Embedder。验收：单条文本能出 512 维归一化向量
6. 异步解析管线。验收：上传后 status 自动到 SUCCESS，chunk 表有数据
7. IndexServiceImpl 与 RetrievalServiceImpl。验收：控制台打印 topK 和分数
8. ChatServiceImpl 与 SSE。验收：curl 能看到流式 token 和 citations
9. 级联删除加边界处理

## 九、禁止事项

- 不要改表结构，不要新增表
- 不要用 JPA
- 不要用 Spring AI 或 LangChain4j
- 不要加 Redis、消息队列、向量库、MinIO
- 不要杜撰不存在的依赖或 API
- Controller 里不许写业务逻辑，不许直接调 Mapper
- entity 不许直接返回给前端，必须转 VO
- 不要把 embedding 存成 JSON 字符串，必须 BLOB
- 不要每次请求重新加载模型
- 不要返回 HTTP 500 给业务错误
- 不要在日志里打印完整课件内容和用户问题

## 十、输出要求

第一步只输出：pom.xml、application.yml、目录结构、基础类（Result/ErrorCode/BizException/GlobalExceptionHandler/HealthController），以及各 pojo 包的示例类各一个。

我确认后再进行第二步，也就是课程 CRUD。不要一次性输出整个项目。

## 补充约定（覆盖前文，与前文冲突时，以补充约定为准）

1. 取消 CourseDetailVO，GET /api/courses/{id} 返回 CourseVO。

2. QaSessionVO 字段为：
   id, courseId, title, messageCount, lastMessageAt, createdAt
   （没有 updatedAt）
   查询用 XML，SQL：
   SELECT s.id, s.course_id AS courseId, s.title, s.created_at AS createdAt,
   COUNT(m.id) AS messageCount, MAX(m.created_at) AS lastMessageAt
   FROM qa_session s LEFT JOIN qa_message m ON m.session_id = s.id
   WHERE s.course_id = #{courseId}
   GROUP BY s.id, s.course_id, s.title, s.created_at
   ORDER BY COALESCE(MAX(m.created_at), s.created_at) DESC

3. FileStatusVO 字段为：
   id, status, progress, stage, errorMsg, pageCount, chunkCount, emptyPages

4. 会话 title 由后端生成：取首个问题的前 20 字，不加省略号。
   前端不传 title。

5. refused 情况（课件中无相关内容、无可用课件）也要把
   「课件中没有找到相关内容。」作为 assistant 消息存入 qa_message，
   citations 存空数组，bestScore 存实际分值。
