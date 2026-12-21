-- M0 初始化数据
-- 默认管理员账号：admin / Admin@123456（首次登录后请立即修改；可在环境变量/部署文档中替换初始密码方案）

INSERT INTO sys_tenant (id, code, name, status) VALUES (1, 'default', '默认租户', 'ENABLED');

INSERT INTO sys_org (id, tenant_id, parent_id, code, name, org_type, sort_order, status, remark) VALUES
    (1, 1, NULL, 'GROUP-DEFAULT', '默认集团', 'GROUP', 1, 'ENABLED', '单租户起步的集团根组织'),
    (2, 1, 1, 'SITE-001', '一号搅拌站', 'SITE', 1, 'ENABLED', '首期落地站点（多站预留）'),
    (3, 1, 2, 'DEPT-PROD', '生产部', 'DEPARTMENT', 1, 'ENABLED', NULL),
    (4, 1, 2, 'DEPT-LAB', '试验室', 'DEPARTMENT', 2, 'ENABLED', NULL);

INSERT INTO sys_permission (id, tenant_id, parent_id, code, name, type, path, component, icon, sort_order, status) VALUES
    (1, 1, NULL, 'system', '系统管理', 'MENU', '/system', NULL, 'Setting', 1, 'ENABLED'),
    (10, 1, 1, 'system:user:list', '用户管理', 'MENU', '/system/users', 'system/user/index', 'User', 1, 'ENABLED'),
    (11, 1, 10, 'system:user:create', '新增用户', 'BUTTON', NULL, NULL, NULL, 1, 'ENABLED'),
    (12, 1, 10, 'system:user:update', '编辑用户', 'BUTTON', NULL, NULL, NULL, 2, 'ENABLED'),
    (13, 1, 10, 'system:user:delete', '删除用户', 'BUTTON', NULL, NULL, NULL, 3, 'ENABLED'),
    (14, 1, 10, 'system:user:reset', '重置密码', 'BUTTON', NULL, NULL, NULL, 4, 'ENABLED'),
    (20, 1, 1, 'system:role:list', '角色管理', 'MENU', '/system/roles', 'system/role/index', 'Avatar', 2, 'ENABLED'),
    (21, 1, 20, 'system:role:create', '新增角色', 'BUTTON', NULL, NULL, NULL, 1, 'ENABLED'),
    (22, 1, 20, 'system:role:update', '编辑角色', 'BUTTON', NULL, NULL, NULL, 2, 'ENABLED'),
    (23, 1, 20, 'system:role:delete', '删除角色', 'BUTTON', NULL, NULL, NULL, 3, 'ENABLED'),
    (30, 1, 1, 'system:org:list', '组织与站点', 'MENU', '/system/orgs', 'system/org/index', 'OfficeBuilding', 3, 'ENABLED'),
    (31, 1, 30, 'system:org:create', '新增组织', 'BUTTON', NULL, NULL, NULL, 1, 'ENABLED'),
    (32, 1, 30, 'system:org:update', '编辑组织', 'BUTTON', NULL, NULL, NULL, 2, 'ENABLED'),
    (33, 1, 30, 'system:org:delete', '删除组织', 'BUTTON', NULL, NULL, NULL, 3, 'ENABLED'),
    (40, 1, 1, 'system:dict:list', '数据字典', 'MENU', '/system/dicts', 'system/dict/index', 'Collection', 4, 'ENABLED'),
    (41, 1, 40, 'system:dict:create', '新增字典类型', 'BUTTON', NULL, NULL, NULL, 1, 'ENABLED'),
    (42, 1, 40, 'system:dict:update', '编辑字典类型', 'BUTTON', NULL, NULL, NULL, 2, 'ENABLED'),
    (43, 1, 40, 'system:dict:delete', '删除字典类型', 'BUTTON', NULL, NULL, NULL, 3, 'ENABLED'),
    (44, 1, 40, 'system:dict:item:create', '新增字典项', 'BUTTON', NULL, NULL, NULL, 4, 'ENABLED'),
    (45, 1, 40, 'system:dict:item:update', '编辑字典项', 'BUTTON', NULL, NULL, NULL, 5, 'ENABLED'),
    (46, 1, 40, 'system:dict:item:delete', '删除字典项', 'BUTTON', NULL, NULL, NULL, 6, 'ENABLED'),
    (50, 1, 1, 'system:audit:list', '审计日志', 'MENU', '/system/audit-logs', 'system/audit/index', 'Document', 5, 'ENABLED');

INSERT INTO sys_role (id, tenant_id, code, name, description, data_scope, status, built_in) VALUES
    (1, 1, 'ADMIN', '平台管理员', '内置超级管理员，拥有全部权限与全部数据范围', 'ALL', 'ENABLED', TRUE);

INSERT INTO sys_role_permission (role_id, permission_id)
SELECT 1, id FROM sys_permission WHERE tenant_id = 1;

INSERT INTO sys_user (id, tenant_id, org_id, site_id, username, password_hash, real_name, phone, email, status) VALUES
    (1, 1, 1, NULL, 'admin', '$2a$10$SHv9D4P9JLpO7yJIeYw9fuOOzELjNLaKnqteApNXpE.1GRq0a569.', '平台管理员', '13800000000', 'admin@example.com', 'ENABLED');

INSERT INTO sys_user_role (user_id, role_id) VALUES (1, 1);

INSERT INTO sys_dict_type (id, tenant_id, code, name, status, remark) VALUES
    (1, 1, 'common_status', '通用状态', 'ENABLED', '启用/停用等通用状态'),
    (2, 1, 'org_type', '组织类型', 'ENABLED', '组织与站点类型');

INSERT INTO sys_dict_item (id, tenant_id, dict_type_id, label, value, sort_order, status, remark) VALUES
    (1, 1, 1, '启用', 'ENABLED', 1, 'ENABLED', NULL),
    (2, 1, 1, '停用', 'DISABLED', 2, 'ENABLED', NULL),
    (3, 1, 2, '集团', 'GROUP', 1, 'ENABLED', NULL),
    (4, 1, 2, '站点', 'SITE', 2, 'ENABLED', NULL),
    (5, 1, 2, '部门', 'DEPARTMENT', 3, 'ENABLED', NULL);

SELECT setval(pg_get_serial_sequence('sys_org', 'id'), (SELECT max(id) FROM sys_org));
SELECT setval(pg_get_serial_sequence('sys_permission', 'id'), (SELECT max(id) FROM sys_permission));
SELECT setval(pg_get_serial_sequence('sys_role', 'id'), (SELECT max(id) FROM sys_role));
SELECT setval(pg_get_serial_sequence('sys_user', 'id'), (SELECT max(id) FROM sys_user));
SELECT setval(pg_get_serial_sequence('sys_dict_type', 'id'), (SELECT max(id) FROM sys_dict_type));
SELECT setval(pg_get_serial_sequence('sys_dict_item', 'id'), (SELECT max(id) FROM sys_dict_item));
SELECT setval(pg_get_serial_sequence('sys_tenant', 'id'), (SELECT max(id) FROM sys_tenant));
