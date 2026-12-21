-- =====================================================================
-- 企业/团队知识库多端微服务与 AI Agent 平台 - MySQL 8.0 建表脚本
-- 版本: V1.0 (2026-12)
-- 数据库: kb_agent_platform (utf8mb4)
-- =====================================================================
CREATE DATABASE IF NOT EXISTS kb_agent_platform
    DEFAULT CHARACTER SET utf8mb4
    DEFAULT COLLATE utf8mb4_unicode_ci;

USE kb_agent_platform;

-- ------------------------- system-service -------------------------
CREATE TABLE IF NOT EXISTS sys_dept (
    id BIGINT PRIMARY KEY,
    parent_id BIGINT NOT NULL DEFAULT 0,
    dept_name VARCHAR(64) NOT NULL,
    sort_order INT NOT NULL DEFAULT 0,
    status TINYINT NOT NULL DEFAULT 1,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='部门表';

CREATE TABLE IF NOT EXISTS sys_user (
    id BIGINT PRIMARY KEY,
    username VARCHAR(64) NOT NULL,
    password_hash VARCHAR(128) NOT NULL,
    nickname VARCHAR(64) NOT NULL,
    email VARCHAR(128) NULL,
    phone VARCHAR(32) NULL,
    dept_id BIGINT NULL,
    avatar VARCHAR(255) NULL,
    status TINYINT NOT NULL DEFAULT 1 COMMENT '1启用 0禁用',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_sys_user_username (username)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='用户表';

CREATE TABLE IF NOT EXISTS sys_role (
    id BIGINT PRIMARY KEY,
    role_code VARCHAR(64) NOT NULL,
    role_name VARCHAR(64) NOT NULL,
    description VARCHAR(255) NULL,
    status TINYINT NOT NULL DEFAULT 1,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uk_sys_role_code (role_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='角色表';

CREATE TABLE IF NOT EXISTS sys_menu (
    id BIGINT PRIMARY KEY,
    parent_id BIGINT NOT NULL DEFAULT 0,
    menu_name VARCHAR(64) NOT NULL,
    menu_type VARCHAR(16) NOT NULL COMMENT 'DIR/MENU/BUTTON',
    path VARCHAR(128) NULL,
    component VARCHAR(128) NULL,
    perms VARCHAR(128) NULL,
    icon VARCHAR(64) NULL,
    sort_order INT NOT NULL DEFAULT 0,
    visible TINYINT NOT NULL DEFAULT 1,
    status TINYINT NOT NULL DEFAULT 1,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='菜单及按钮权限表';

CREATE TABLE IF NOT EXISTS sys_user_role (
    id BIGINT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    role_id BIGINT NOT NULL,
    UNIQUE KEY uk_user_role (user_id, role_id),
    KEY idx_ur_role (role_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='用户角色关联表';

CREATE TABLE IF NOT EXISTS sys_role_menu (
    id BIGINT PRIMARY KEY,
    role_id BIGINT NOT NULL,
    menu_id BIGINT NOT NULL,
    UNIQUE KEY uk_role_menu (role_id, menu_id),
    KEY idx_rm_menu (menu_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='角色菜单关联表';

CREATE TABLE IF NOT EXISTS sys_role_ai_perm (
    id BIGINT PRIMARY KEY,
    role_id BIGINT NOT NULL,
    resource_type VARCHAR(20) NOT NULL COMMENT 'KB 或 TOOL',
    resource_key VARCHAR(64) NOT NULL COMMENT '知识库ID 或 Tool名称',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uk_role_ai_perm (role_id, resource_type, resource_key),
    KEY idx_role_ai_type (role_id, resource_type)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='角色AI资源白名单表';

CREATE TABLE IF NOT EXISTS sys_dict_type (
    id BIGINT PRIMARY KEY,
    dict_name VARCHAR(64) NOT NULL,
    dict_type VARCHAR(64) NOT NULL,
    remark VARCHAR(255) NULL,
    status TINYINT NOT NULL DEFAULT 1,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uk_dict_type (dict_type)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='字典类型表';

CREATE TABLE IF NOT EXISTS sys_dict_data (
    id BIGINT PRIMARY KEY,
    dict_type VARCHAR(64) NOT NULL,
    dict_label VARCHAR(64) NOT NULL,
    dict_value VARCHAR(64) NOT NULL,
    sort_order INT NOT NULL DEFAULT 0,
    tag_type VARCHAR(32) NULL,
    status TINYINT NOT NULL DEFAULT 1,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    KEY idx_dict_data_type (dict_type)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='字典数据表';

CREATE TABLE IF NOT EXISTS sys_oper_log (
    id BIGINT PRIMARY KEY,
    trace_id VARCHAR(64) NULL,
    user_id BIGINT NULL,
    username VARCHAR(64) NULL,
    module VARCHAR(64) NOT NULL,
    action VARCHAR(64) NOT NULL,
    http_method VARCHAR(16) NULL,
    request_uri VARCHAR(255) NULL,
    request_params TEXT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'SUCCESS',
    error_msg VARCHAR(500) NULL,
    duration_ms INT NOT NULL DEFAULT 0,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    KEY idx_oper_trace (trace_id),
    KEY idx_oper_created (created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='后台操作审计日志表';

CREATE TABLE IF NOT EXISTS ai_model_config (
    id BIGINT PRIMARY KEY,
    config_name VARCHAR(64) NOT NULL,
    provider VARCHAR(32) NOT NULL COMMENT 'mock/openai_compat/ollama/dashscope',
    base_url VARCHAR(255) NOT NULL,
    api_key_ref VARCHAR(128) NULL COMMENT '环境变量名引用，禁止明文落库',
    model_name VARCHAR(100) NOT NULL,
    purpose VARCHAR(20) NOT NULL COMMENT 'CHAT 或 EMBEDDING',
    timeout_seconds INT NOT NULL DEFAULT 60,
    temperature DOUBLE NOT NULL DEFAULT 0.3,
    weight INT NOT NULL DEFAULT 100,
    is_default TINYINT NOT NULL DEFAULT 0,
    status TINYINT NOT NULL DEFAULT 1,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='AI模型路由配置表';

CREATE TABLE IF NOT EXISTS ai_prompt_template (
    id BIGINT PRIMARY KEY,
    template_key VARCHAR(64) NOT NULL,
    version VARCHAR(20) NOT NULL,
    title VARCHAR(128) NOT NULL,
    content TEXT NOT NULL,
    is_active TINYINT NOT NULL DEFAULT 1,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_prompt_key_ver (template_key, version)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='Prompt模板版本表';

-- ------------------------- biz-service -------------------------
CREATE TABLE IF NOT EXISTS kb_base (
    id BIGINT PRIMARY KEY,
    kb_code VARCHAR(64) NOT NULL,
    kb_name VARCHAR(128) NOT NULL,
    description VARCHAR(500) NULL,
    chunk_size INT NOT NULL DEFAULT 600,
    chunk_overlap INT NOT NULL DEFAULT 100,
    owner_id BIGINT NOT NULL,
    doc_count INT NOT NULL DEFAULT 0,
    status TINYINT NOT NULL DEFAULT 1,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_kb_code (kb_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='知识库主表';

CREATE TABLE IF NOT EXISTS kb_document (
    id BIGINT PRIMARY KEY,
    kb_id BIGINT NOT NULL,
    doc_name VARCHAR(255) NOT NULL,
    file_type VARCHAR(20) NOT NULL COMMENT 'pdf/docx/md/txt',
    file_size BIGINT NOT NULL DEFAULT 0,
    storage_path VARCHAR(512) NOT NULL,
    parse_status VARCHAR(20) NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING/PROCESSING/READY/FAILED',
    chunk_count INT NOT NULL DEFAULT 0,
    error_msg VARCHAR(500) NULL,
    uploaded_by BIGINT NOT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    KEY idx_doc_kb (kb_id),
    KEY idx_doc_status (parse_status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='知识库文档表';

CREATE TABLE IF NOT EXISTS kb_chunk (
    id BIGINT PRIMARY KEY,
    kb_id BIGINT NOT NULL,
    doc_id BIGINT NOT NULL,
    doc_name VARCHAR(255) NOT NULL,
    chunk_index INT NOT NULL,
    page_no INT NOT NULL DEFAULT 1,
    heading VARCHAR(255) NULL,
    content TEXT NOT NULL,
    embedding_json LONGTEXT NULL COMMENT '内嵌向量库模式存储归一化浮点向量JSON',
    token_count INT NOT NULL DEFAULT 0,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    KEY idx_chunk_kb (kb_id),
    KEY idx_chunk_doc (doc_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='文档切片与向量表';

CREATE TABLE IF NOT EXISTS biz_ticket (
    id BIGINT PRIMARY KEY,
    ticket_no VARCHAR(32) NOT NULL,
    title VARCHAR(200) NOT NULL,
    description TEXT NOT NULL,
    category VARCHAR(32) NOT NULL,
    priority VARCHAR(32) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'OPEN' COMMENT 'OPEN/IN_PROGRESS/RESOLVED/CLOSED',
    creator_id BIGINT NOT NULL,
    creator_name VARCHAR(64) NOT NULL,
    assignee_id BIGINT NULL,
    assignee_name VARCHAR(64) NULL,
    source_session_id BIGINT NULL,
    source_type VARCHAR(20) NOT NULL DEFAULT 'MANUAL' COMMENT 'MANUAL/AGENT',
    resolved_at DATETIME NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_ticket_no (ticket_no),
    KEY idx_ticket_creator (creator_id),
    KEY idx_ticket_assignee (assignee_id),
    KEY idx_ticket_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='业务工单主表';

CREATE TABLE IF NOT EXISTS biz_ticket_log (
    id BIGINT PRIMARY KEY,
    ticket_id BIGINT NOT NULL,
    ticket_no VARCHAR(32) NOT NULL,
    action VARCHAR(32) NOT NULL COMMENT 'CREATE/ASSIGN/STATUS_CHANGE/COMMENT',
    from_status VARCHAR(20) NULL,
    to_status VARCHAR(20) NULL,
    operator_id BIGINT NOT NULL,
    operator_name VARCHAR(64) NOT NULL,
    remark VARCHAR(500) NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    KEY idx_tlog_ticket (ticket_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='工单状态流转日志表';

-- ------------------------- ai-agent-service -------------------------
CREATE TABLE IF NOT EXISTS ai_session (
    id BIGINT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    title VARCHAR(128) NOT NULL,
    kb_id BIGINT NULL COMMENT '指定知识库ID，空表示在授权范围内全库检索',
    message_count INT NOT NULL DEFAULT 0,
    last_message_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    KEY idx_session_user (user_id, last_message_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='AI会话表';

CREATE TABLE IF NOT EXISTS ai_message (
    id BIGINT PRIMARY KEY,
    session_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    role VARCHAR(16) NOT NULL COMMENT 'user/assistant',
    content TEXT NOT NULL,
    citations_json LONGTEXT NULL,
    tool_calls_json LONGTEXT NULL,
    model_name VARCHAR(100) NULL,
    trace_id VARCHAR(64) NULL,
    prompt_tokens INT NOT NULL DEFAULT 0,
    completion_tokens INT NOT NULL DEFAULT 0,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    KEY idx_msg_session (session_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='AI消息表';

CREATE TABLE IF NOT EXISTS ai_call_log (
    id BIGINT PRIMARY KEY,
    trace_id VARCHAR(64) NOT NULL,
    user_id BIGINT NOT NULL,
    username VARCHAR(64) NOT NULL,
    session_id BIGINT NULL,
    provider VARCHAR(32) NOT NULL,
    model_name VARCHAR(100) NOT NULL,
    question_summary VARCHAR(300) NOT NULL,
    hit_chunk_ids VARCHAR(500) NULL,
    hit_chunk_count INT NOT NULL DEFAULT 0,
    is_refused TINYINT NOT NULL DEFAULT 0,
    tool_calls_json LONGTEXT NULL,
    prompt_tokens INT NOT NULL DEFAULT 0,
    completion_tokens INT NOT NULL DEFAULT 0,
    ttft_ms INT NOT NULL DEFAULT 0,
    total_ms INT NOT NULL DEFAULT 0,
    status VARCHAR(20) NOT NULL DEFAULT 'SUCCESS' COMMENT 'SUCCESS/TIMEOUT/ERROR/DENIED',
    error_msg VARCHAR(500) NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    KEY idx_call_trace (trace_id),
    KEY idx_call_user (user_id),
    KEY idx_call_created (created_at),
    KEY idx_call_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='AI全链路调用日志表';

CREATE TABLE IF NOT EXISTS ai_feedback (
    id BIGINT PRIMARY KEY,
    message_id BIGINT NOT NULL,
    session_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    rating TINYINT NOT NULL COMMENT '1点赞 -1点踩',
    comment VARCHAR(500) NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uk_fb_msg_user (message_id, user_id),
    KEY idx_fb_rating (rating)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='AI回答反馈表';
