-- 旧库在原始 V2 迁移中写入了公开默认管理员口令哈希；
-- 通过新增迁移将其失效为占位符，由启动初始化器按 APP_ADMIN_INITIAL_PASSWORD 重新设置或生成随机口令，
-- 从而保证旧库升级后默认口令 Admin@123456 不再可用，且无需修改已应用的 V2 迁移（避免 Flyway 校验失败）。
-- 已自行修改过管理员密码的库不受影响。

UPDATE sys_user
SET password_hash = '!',
    must_change_password = TRUE,
    token_version = token_version + 1,
    failed_login_count = 0,
    locked_until = NULL
WHERE username = 'admin'
  AND password_hash = '$2a$10$SHv9D4P9JLpO7yJIeYw9fuOOzELjNLaKnqteApNXpE.1GRq0a569.';
