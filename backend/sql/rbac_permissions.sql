-- ============================================================
-- RBAC 权限数据初始化（重置）
-- 说明：
--   1. 清空 sys_permission 与 sys_role_permission，写入当前系统全部菜单/按钮权限
--   2. 权限标识与前端 v-permission、路由 meta.permission 保持一致
--   3. admin 角色分配全部权限，仅用于前端回显；后端 admin 本身绕过权限校验
--   4. 可重复执行
-- ============================================================

DELETE FROM sys_role_permission;
DELETE FROM sys_permission;

-- 系统管理（目录）
INSERT INTO sys_permission
(permission_id, parent_id, permission_name, type, perms, path, component, icon, sort, visible, status, is_deleted, create_time, update_time)
VALUES
(1001, 0, '系统管理', 1, NULL, '/system', NULL, 'Setting', 1, 1, 1, 0, NOW(), NOW());

-- 用户管理（菜单 + 按钮）
INSERT INTO sys_permission
(permission_id, parent_id, permission_name, type, perms, path, component, icon, sort, visible, status, is_deleted, create_time, update_time)
VALUES
(1101, 1001, '用户管理', 2, 'system:user:list', '/system/user', 'system/UserView', 'User', 1, 1, 1, 0, NOW(), NOW()),
(1102, 1101, '新增用户', 3, 'system:user:add', NULL, NULL, NULL, 1, 1, 1, 0, NOW(), NOW()),
(1103, 1101, '编辑用户', 3, 'system:user:edit', NULL, NULL, NULL, 2, 1, 1, 0, NOW(), NOW()),
(1104, 1101, '删除用户', 3, 'system:user:delete', NULL, NULL, NULL, 3, 1, 1, 0, NOW(), NOW());

-- 角色管理（菜单 + 按钮）
INSERT INTO sys_permission
(permission_id, parent_id, permission_name, type, perms, path, component, icon, sort, visible, status, is_deleted, create_time, update_time)
VALUES
(1201, 1001, '角色管理', 2, 'system:role:list', '/system/role', 'system/RoleView', 'UserFilled', 2, 1, 1, 0, NOW(), NOW()),
(1202, 1201, '新增角色', 3, 'system:role:add', NULL, NULL, NULL, 1, 1, 1, 0, NOW(), NOW()),
(1203, 1201, '编辑角色', 3, 'system:role:edit', NULL, NULL, NULL, 2, 1, 1, 0, NOW(), NOW()),
(1204, 1201, '删除角色', 3, 'system:role:delete', NULL, NULL, NULL, 3, 1, 1, 0, NOW(), NOW()),
(1205, 1201, '分配权限', 3, 'system:role:assign', NULL, NULL, NULL, 4, 1, 1, 0, NOW(), NOW());

-- 权限管理（菜单 + 按钮）
INSERT INTO sys_permission
(permission_id, parent_id, permission_name, type, perms, path, component, icon, sort, visible, status, is_deleted, create_time, update_time)
VALUES
(1301, 1001, '权限管理', 2, 'system:permission:list', '/system/permission', 'system/PermissionView', 'Key', 3, 1, 1, 0, NOW(), NOW()),
(1302, 1301, '新增权限', 3, 'system:permission:add', NULL, NULL, NULL, 1, 1, 1, 0, NOW(), NOW()),
(1303, 1301, '编辑权限', 3, 'system:permission:edit', NULL, NULL, NULL, 2, 1, 1, 0, NOW(), NOW()),
(1304, 1301, '删除权限', 3, 'system:permission:delete', NULL, NULL, NULL, 3, 1, 1, 0, NOW(), NOW());

-- 内置管理员角色分配全部权限
INSERT INTO sys_role_permission (id, role_id, permission_id, create_time, update_time)
SELECT permission_id + 1000000, 1, permission_id, NOW(), NOW()
FROM sys_permission;
