-- ============================================================
-- RBAC 模块初始化脚本
-- 数据库：MySQL 8.4 / InnoDB / utf8mb4
-- 说明：
--   1. 主键统一 BIGINT，由应用侧 MyBatis-Plus 雪花算法（ASSIGN_ID）生成
--   2. 本脚本可重复执行（建表除外），内置角色使用固定 ID 1、2
--   3. 执行顺序：建表 -> 内置角色 -> 存量用户角色迁移
-- ============================================================

-- 1. 角色表
CREATE TABLE IF NOT EXISTS sys_role (
    role_id     BIGINT       NOT NULL                COMMENT '角色ID',
    role_name   VARCHAR(50)  NOT NULL                COMMENT '角色名称',
    role_key    VARCHAR(50)  NOT NULL                COMMENT '角色标识，Sa-Token 校验用，如 admin',
    sort        INT          NOT NULL DEFAULT 0      COMMENT '显示顺序',
    status      TINYINT      NOT NULL DEFAULT 1      COMMENT '状态：1-正常 2-禁用',
    remark      VARCHAR(255) DEFAULT NULL            COMMENT '备注',
    is_deleted  TINYINT      NOT NULL DEFAULT 0      COMMENT '逻辑删除：0-未删除 1-已删除',
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (role_id),
    UNIQUE KEY uk_role_key (role_key)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '角色表';

-- 2. 权限表（树形：目录/菜单/按钮）
CREATE TABLE IF NOT EXISTS sys_permission (
    permission_id   BIGINT       NOT NULL                COMMENT '权限ID',
    parent_id       BIGINT       NOT NULL DEFAULT 0      COMMENT '父权限ID，0 表示根节点',
    permission_name VARCHAR(50)  NOT NULL                COMMENT '权限名称（目录/菜单/按钮名称）',
    type            TINYINT      NOT NULL                COMMENT '类型：1-目录 2-菜单 3-按钮',
    perms           VARCHAR(100) DEFAULT NULL            COMMENT '权限标识，如 system:user:list；目录可为空',
    path            VARCHAR(200) DEFAULT NULL            COMMENT '路由地址；按钮为空',
    component       VARCHAR(255) DEFAULT NULL            COMMENT '前端组件路径；目录、按钮可为空',
    icon            VARCHAR(100) DEFAULT NULL            COMMENT '菜单图标',
    sort            INT          NOT NULL DEFAULT 0      COMMENT '显示顺序',
    visible         TINYINT      NOT NULL DEFAULT 1      COMMENT '是否显示：0-隐藏 1-显示',
    status          TINYINT      NOT NULL DEFAULT 1      COMMENT '状态：1-正常 2-禁用',
    is_deleted      TINYINT      NOT NULL DEFAULT 0      COMMENT '逻辑删除：0-未删除 1-已删除',
    create_time     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (permission_id),
    KEY idx_parent_id (parent_id),
    KEY idx_perms (perms)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '权限表（目录/菜单/按钮）';

-- 3. 用户角色关联表
CREATE TABLE IF NOT EXISTS sys_user_role (
    id          BIGINT   NOT NULL                COMMENT '主键',
    user_id     BIGINT   NOT NULL                COMMENT '用户ID',
    role_id     BIGINT   NOT NULL                COMMENT '角色ID',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_user_role (user_id, role_id),
    KEY idx_role_id (role_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '用户角色关联表';

-- 4. 角色权限关联表
CREATE TABLE IF NOT EXISTS sys_role_permission (
    id            BIGINT   NOT NULL                COMMENT '主键',
    role_id       BIGINT   NOT NULL                COMMENT '角色ID',
    permission_id BIGINT   NOT NULL                COMMENT '权限ID',
    create_time   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_role_permission (role_id, permission_id),
    KEY idx_permission_id (permission_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '角色权限关联表';

-- 5. 内置角色（固定 ID，便于存量数据迁移）
INSERT IGNORE INTO sys_role (role_id, role_name, role_key, sort, status, remark)
VALUES (1, '超级管理员', 'admin', 1, 1, '系统内置'),
       (2, '普通用户',   'user',  2, 1, '系统内置');

-- 6. 存量用户角色迁移：旧数据一人一角色，关联表主键直接复用 user_id
INSERT IGNORE INTO sys_user_role (id, user_id, role_id)
SELECT u.user_id, u.user_id,
       CASE WHEN u.role = 'admin' THEN 1 ELSE 2 END
FROM sys_user u
WHERE u.is_deleted = 0;
