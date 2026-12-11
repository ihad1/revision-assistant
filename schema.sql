-- 期末复习助手 - 数据库初始化脚本
-- 用法：mysql -u root -p < schema.sql
-- 说明：
--   1. 级联删除由应用层负责（CourseServiceImpl.delete），这里不建外键，只建必要的查询索引。
--   2. 用 CREATE TABLE IF NOT EXISTS，重复导入不会破坏已有数据。
--   3. 如果库已存在且想重建，先手动 DROP DATABASE revision;

CREATE DATABASE IF NOT EXISTS revision
  DEFAULT CHARACTER SET utf8mb4
  DEFAULT COLLATE utf8mb4_unicode_ci;

USE revision;

-- 课程
CREATE TABLE IF NOT EXISTS course (
  id         BIGINT       NOT NULL AUTO_INCREMENT,
  name       VARCHAR(255) NOT NULL,
  exam_date  DATE         NULL,
  created_at DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 课程下的文档文件（PDF / PPT / PPTX）
CREATE TABLE IF NOT EXISTS doc_file (
  id            BIGINT       NOT NULL AUTO_INCREMENT,
  course_id     BIGINT       NOT NULL,
  original_name VARCHAR(512) NOT NULL,
  stored_name   VARCHAR(255) NOT NULL,
  file_type     VARCHAR(16)  NOT NULL,
  file_size     BIGINT       NOT NULL DEFAULT 0,
  status        VARCHAR(16)  NOT NULL DEFAULT 'PENDING',
  progress      INT          NOT NULL DEFAULT 0,
  stage         VARCHAR(64)  NULL,
  page_count    INT          NOT NULL DEFAULT 0,
  empty_pages   INT          NOT NULL DEFAULT 0,
  chunk_count   INT          NOT NULL DEFAULT 0,
  error_msg     TEXT         NULL,
  created_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_doc_file_course (course_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 文档切块 + 向量（embedding 为 512 维 float 的二进制，BLOB 足够容纳 512*4=2048 字节）
CREATE TABLE IF NOT EXISTS chunk (
  id         BIGINT     NOT NULL AUTO_INCREMENT,
  course_id  BIGINT     NOT NULL,
  file_id    BIGINT     NOT NULL,
  page_no    INT        NOT NULL DEFAULT 0,
  seq        INT        NOT NULL DEFAULT 0,
  content    MEDIUMTEXT NOT NULL,
  char_count INT        NOT NULL DEFAULT 0,
  embedding  BLOB       NULL,
  dim        INT        NOT NULL DEFAULT 512,
  created_at DATETIME   NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_chunk_course (course_id),
  KEY idx_chunk_file (file_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 问答会话
CREATE TABLE IF NOT EXISTS qa_session (
  id         BIGINT       NOT NULL AUTO_INCREMENT,
  course_id  BIGINT       NOT NULL,
  title      VARCHAR(255) NOT NULL,
  created_at DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_qa_session_course (course_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 问答消息（citations 存 JSON 字符串）
CREATE TABLE IF NOT EXISTS qa_message (
  id         BIGINT      NOT NULL AUTO_INCREMENT,
  session_id BIGINT      NOT NULL,
  role       VARCHAR(16) NOT NULL,
  content    MEDIUMTEXT  NOT NULL,
  citations  MEDIUMTEXT  NULL,
  best_score DOUBLE      NULL,
  created_at DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_qa_message_session (session_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
