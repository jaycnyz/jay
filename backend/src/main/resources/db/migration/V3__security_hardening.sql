-- 安全加固：初始密码强制修改、令牌版本、登录失败锁定、登出令牌持久化、审计站点维度

ALTER TABLE sys_user ADD COLUMN must_change_password BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE sys_user ADD COLUMN token_version BIGINT NOT NULL DEFAULT 0;
ALTER TABLE sys_user ADD COLUMN failed_login_count INT NOT NULL DEFAULT 0;
ALTER TABLE sys_user ADD COLUMN locked_until TIMESTAMPTZ;

COMMENT ON COLUMN sys_user.must_change_password IS '是否需要强制修改密码（初始口令/管理员重置后为 TRUE）';
COMMENT ON COLUMN sys_user.token_version IS '令牌版本，重置/修改密码或停用账号时递增，使旧 JWT 失效';
COMMENT ON COLUMN sys_user.failed_login_count IS '连续登录失败次数';
COMMENT ON COLUMN sys_user.locked_until IS '登录锁定截止时间';

-- 新库中管理员密码为占位符，首次启动由初始化器写入密码并强制改密
UPDATE sys_user SET must_change_password = TRUE WHERE username = 'admin' AND password_hash = '!';

-- 审计日志增加站点维度，用于多站数据隔离
ALTER TABLE sys_audit_log ADD COLUMN site_id BIGINT REFERENCES sys_org (id);
COMMENT ON COLUMN sys_audit_log.site_id IS '操作人所属站点（集团级或未知用户为空），用于站点数据范围过滤';
CREATE INDEX idx_audit_site_id ON sys_audit_log (site_id);

-- 登出令牌黑名单持久化到数据库，支持重启与多实例共享
CREATE TABLE sys_revoked_token (
    jti VARCHAR(64) PRIMARY KEY,
    user_id BIGINT,
    expires_at TIMESTAMPTZ NOT NULL,
    revoked_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
COMMENT ON TABLE sys_revoked_token IS '已登出（撤销）的 JWT 黑名单';
CREATE INDEX idx_revoked_token_expires_at ON sys_revoked_token (expires_at);
