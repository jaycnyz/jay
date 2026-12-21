-- 登录失败锁定改为按「用户名 + 来源 IP」维度记录，避免攻击者通过错误密码锁定他人账号（账号级 DoS）
CREATE TABLE sys_login_attempt (
    username VARCHAR(64) NOT NULL,
    client_ip VARCHAR(64) NOT NULL,
    failed_count INT NOT NULL DEFAULT 0,
    locked_until TIMESTAMPTZ,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (username, client_ip)
);
COMMENT ON TABLE sys_login_attempt IS '登录失败计数与锁定（按用户名+来源IP，防止账号级 DoS）';

-- 账号级失败计数字段不再使用
ALTER TABLE sys_user DROP COLUMN IF EXISTS failed_login_count;
ALTER TABLE sys_user DROP COLUMN IF EXISTS locked_until;

-- 审计日志 site_id 为历史快照，不保留外键约束，避免历史站点因审计记录无法删除
ALTER TABLE sys_audit_log DROP CONSTRAINT IF EXISTS sys_audit_log_site_id_fkey;
