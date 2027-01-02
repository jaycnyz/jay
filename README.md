# 混凝土智力工厂平台

面向预拌混凝土搅拌站的生产经营一体化平台。已交付**工程基座 + M0 基础平台**（登录/登出、修改密码、用户管理、角色与权限、站点/组织、数据字典、操作审计日志）、**M1 客户与合同订单 P0**（客户与工地档案、合同与价格版本/调价、要货订单与变更留痕、回款登记、订单执行看板）、**M2 生产计划与调度 P0**（产线/机组产能配置、日/周排产与产能校验、生产任务单与车次拆分、工地时段冲突提示、交接班记录）、**M3 配合比与工艺 P0**（配方库与不可覆盖版本、单级权限审批生效/失效、试配申请与结论、理论/施工配合比换算与按方量算料、材料参考单价与单方材料成本测算）以及 **M4 原材料与库存 P0**（供应商与材料档案、采购订单与到货预约、手工过磅与地磅读取适配扩展点、进厂检验与批次入库、库存台账与安全库存预警、手工领用/任务倒冲、盘点损耗与退货），并预留多站与多租户数据结构；M5-M11 业务模块尚未实现。

- 技术方案：[docs/技术方案-v0.1.md](docs/技术方案-v0.1.md)
- 需求依据（只读）：《产品需求框架 v0.4》《待确认问题跟踪表 v0.4》《评审决策清单 Q-02/04/05/06 v0.3》
- 代码审查报告：[docs/reviews/code-review-2026-12-19.txt](docs/reviews/code-review-2026-12-19.txt)（报告中的问题已修复，见下文「安全加固」）

## 技术栈

| 层 | 选型 |
| --- | --- |
| 后端 | Java 17、Spring Boot 3.5、Spring Security + JWT（HttpOnly Cookie / Bearer）、Spring Data JPA、Flyway、PostgreSQL 17、Maven |
| 前端 | Vite 6、Vue 3、TypeScript、Element Plus、Pinia、Vue Router、Axios |
| 部署 | Docker Compose（postgres + backend + frontend/Nginx） |
| 测试 | JUnit 5 + MockMvc + 内嵌 PostgreSQL（测试期真实数据库，不依赖外部 PG） |

## 目录结构

```text
.
├── README.md
├── docker-compose.yml
├── .env.example
├── docs/
│   ├── 技术方案-v0.1.md
│   └── reviews/code-review-2026-12-19.txt
├── backend/                     # Spring Boot 3 模块化单体
│   ├── Dockerfile
│   ├── pom.xml
│   └── src/main/java/com/concrete/platform/
│       ├── common/              # 统一响应、分页、异常
│       ├── framework/           # 安全/JWT、审计 AOP、配置、管理员初始密码初始化器
│       └── modules/system/      # M0：认证、用户、角色权限、组织站点、字典、审计
│   └── src/main/resources/db/migration/   # Flyway V1 建表、V2 初始化数据、V3 安全加固
└── frontend/                    # Vite + Vue 3 + TypeScript
    ├── Dockerfile / nginx.conf
    └── src/{api,stores,router,layout,views,utils}
```

## 本地启动

### 前置条件

- JDK 17、Maven 3.9+
- PostgreSQL 17（本地安装或 Docker）
- Node.js 22+、npm 10+

### 1. 准备数据库

```bash
# 以本地 PostgreSQL 为例
sudo -u postgres psql <<'SQL'
CREATE USER concrete WITH PASSWORD 'concrete_dev_pwd';
CREATE DATABASE concrete_platform OWNER concrete;
SQL
```

表结构与初始化数据由 Flyway 在后端首次启动时自动执行（`V1__init_schema.sql`、`V2__seed_data.sql`、`V3__security_hardening.sql`、`V4__invalidate_legacy_admin_password.sql`、`V5__login_attempt_and_audit_site.sql`、`V6__m1_customer_contract_order.sql`、`V7__m2_production_schedule.sql`、`V8__m3_mix_recipe_process.sql`、`V9__m4_material_inventory.sql`），无需手工建表。已应用的 V1-V8 迁移保持不变，M4 表结构、任务配方版本绑定字段与菜单权限全部通过新增 V9 迁移完成。

> 迁移说明：已应用的 `V2__seed_data.sql` 保持原始内容不变（不改写历史迁移，旧库不会因 Flyway 校验失败而无法启动）。旧库升级时自动应用 V3/V4/V5：V4 将旧版默认管理员口令哈希失效为占位符，启动初始化器随后按 `APP_ADMIN_INITIAL_PASSWORD` 重置或生成随机口令，因此旧默认口令 `Admin@123456` 升级后不再可用；已自行修改过管理员密码的库不受影响，无需执行 `flyway repair`。

### 2. 启动后端

后端**必须**配置 `APP_JWT_SECRET`（不少于 32 字节，且不能使用示例占位密钥），否则启动失败：

```bash
cd backend
export APP_JWT_SECRET="$(openssl rand -base64 48)"
# 可选：指定管理员初始密码（8-64 位）；不设置时首次启动自动生成随机口令并输出到启动日志
export APP_ADMIN_INITIAL_PASSWORD="请替换为你的初始密码"
# 本地 HTTP 调试需关闭 Secure Cookie（应用默认 Secure=true，生产 HTTPS 必须保持 true）
export APP_COOKIE_SECURE=false
# 可选：默认连接 jdbc:postgresql://localhost:5432/concrete_platform（concrete / concrete_dev_pwd）
# 可通过环境变量覆盖：DB_URL、DB_USERNAME、DB_PASSWORD
mvn spring-boot:run
```

启动成功后健康检查：`curl http://localhost:8080/api/health` 返回 `{"code":0,...,"data":{"status":"UP",...}}`。

### 3. 启动前端

```bash
cd frontend
npm install
npm run dev
```

访问 `http://localhost:5173`，Vite 已将 `/api` 代理到 `http://localhost:8080`。

### 默认管理员与首次登录

| 用户名 | 初始密码来源 | 说明 |
| --- | --- | --- |
| `admin` | 环境变量 `APP_ADMIN_INITIAL_PASSWORD`；未配置时首次启动自动生成随机口令并打印在后端启动日志中 | 迁移脚本不再硬编码口令；默认首次登录强制修改密码（`APP_ADMIN_FORCE_PASSWORD_CHANGE=true`） |

初始化数据还包含：默认租户、组织树（默认集团 → 一号搅拌站 → 生产部/试验室）、系统管理菜单与按钮权限、字典类型 `common_status` 与 `org_type`。初始化只会在管理员密码为占位符时执行一次，重启不会覆盖已修改的密码。

### 环境变量

| 变量 | 默认值 | 说明 |
| --- | --- | --- |
| `SERVER_PORT` | `8080` | 后端端口 |
| `DB_URL` | `jdbc:postgresql://localhost:5432/concrete_platform` | 数据库连接串 |
| `DB_USERNAME` / `DB_PASSWORD` | `concrete` / `concrete_dev_pwd` | 数据库账号（Compose 部署中 `DB_PASSWORD` 为必填） |
| `APP_JWT_SECRET` | 无（必填） | JWT 签名密钥，不少于 32 字节；示例/占位密钥会被拒绝启动 |
| `APP_JWT_EXPIRATION_MINUTES` | `120` | 令牌有效期（分钟） |
| `APP_ADMIN_INITIAL_PASSWORD` | 空 | 管理员初始密码（8-64 位）；为空时首次启动生成随机口令并输出到日志 |
| `APP_ADMIN_FORCE_PASSWORD_CHANGE` | `true` | 首次登录是否强制修改密码 |
| `APP_LOGIN_MAX_FAILURES` / `APP_LOGIN_LOCK_MINUTES` | `5` / `15` | 按「用户名 + 来源 IP」维度的连续登录失败锁定阈值与锁定时长 |
| `APP_TRUST_PROXY` | `false` | 开启后仅当 TCP 对端属于 `APP_TRUSTED_PROXIES` 时采用 `X-Real-IP` / `X-Forwarded-For` 最右侧地址；Compose 中默认 `true` |
| `APP_TRUSTED_PROXIES` | `127.0.0.1,::1,172.16.0.0/12,10.0.0.0/8,192.168.0.0/16` | 可信反向代理地址/网段（IPv4/IPv6 CIDR），按实际部署收敛 |
| `APP_COOKIE_SECURE` | `true` | 会话 Cookie 默认仅经 HTTPS 传输；本地 HTTP 调试请显式设为 `false` |
| `APP_CORS_ALLOWED_ORIGINS` | `http://localhost:5173` | 允许跨域来源，逗号分隔 |

## Docker Compose 部署

```bash
cp .env.example .env
# 编辑 .env：必须填写 DB_PASSWORD 与 APP_JWT_SECRET（可用 openssl rand -base64 48 生成）
# APP_ADMIN_INITIAL_PASSWORD 可留空（首次启动自动生成随机口令并输出到 docker compose logs backend）
docker compose up -d --build
```

- 前端入口：`http://localhost:8088`（Nginx 托管静态资源，并将 `/api/` 代理到后端；已配置 CSP、X-Frame-Options、X-Content-Type-Options、Referrer-Policy 等安全响应头）
- 后端健康检查：`http://localhost:8080/api/health`
- PostgreSQL：`localhost:5432`，数据持久化在 `pgdata` 卷
- 后端启动时自动执行 Flyway 迁移
- `docker-compose.yml` 对 `DB_PASSWORD`、`APP_JWT_SECRET` 使用必填校验，未配置会直接报错退出

> 说明：当前开发环境未安装 Docker，**未在本机实际执行 `docker compose up`**；请运维在具备 Docker 的环境验证镜像构建与编排。本地等价启动方式（后端 + PostgreSQL + 前端 dev server）与自动化测试已实际验证。

## 安全加固（2026-12-19 审查问题修复）

| 编号 | 问题 | 修复方式 |
| --- | --- | --- |
| 高-01 | 用户管理可越权分配 ADMIN 等高权限角色 | 非管理员分配角色时校验：不得分配内置/ADMIN 角色，角色数据范围与权限集合不得超过操作人自身；`/roles/options` 按可分配范围过滤 |
| 高-02 | 角色管理可自提权 | 非管理员不能管理内置角色、自己持有的角色或权限/数据范围超出自身的角色；创建/编辑角色只能授予自身拥有的权限与不超过自身的数据范围 |
| 高-03 | 默认 JWT 密钥硬编码 | 移除所有默认密钥；`APP_JWT_SECRET` 为空、不足 32 字节或为示例占位值时启动失败；Compose 强制要求配置 |
| 高-04 | 默认管理员口令硬编码 | 保持 V2 原始迁移不变，新增 V4 将旧库默认口令哈希失效；启动初始化器按 `APP_ADMIN_INITIAL_PASSWORD` 设置或自动生成随机口令；默认首次登录强制改密；新增自助改密页与接口 |
| 高-05 | 审计日志缺站点隔离 | `sys_audit_log` 增加 `site_id` 并记录操作人站点；查询始终按租户过滤，并按数据范围（ALL/SITE/SELF）隔离；移除 `site_id` 外键以允许删除历史站点 |
| 2026-12-20 高 | 用户管理目标账号权限边界缺失 | 重置密码、编辑、启停、删除前校验目标账号：非管理员不能操作内置管理员、ADMIN 角色账号或权限/数据范围高于自身的账号 |
| 2026-12-20 中低 | 改密审计明文、登录锁定 DoS、部门移动站点未同步、CSRF/Secure 不足 | 审计脱敏 `oldPassword`/`confirmPassword`；登录失败锁定改为「用户名 + 来源 IP」维度（`sys_login_attempt`），避免账号级 DoS；部门移动后同步子树用户 `site_id`；写请求启用双提交 CSRF 令牌（`XSRF-TOKEN` Cookie + `X-XSRF-TOKEN` 请求头），Cookie `Secure` 默认开启 |
| 中-06 | 编辑内置 ADMIN 角色清空权限映射 | 后端忽略内置角色的 `permissionIds`，保留原有全部权限映射；前端不再提交空数组 |
| 中-07 | 重置密码后旧 JWT 仍有效 | 用户增加 `token_version` 并写入 JWT，重置/修改密码或停用账号时递增；过滤器校验版本，旧令牌立即 401 |
| 中-08 | 登出黑名单仅单实例内存 | 改为数据库表 `sys_revoked_token` 持久化，支持重启与多实例共享，并清理过期记录 |
| 中-09 | 登录无失败限制 | 增加 `failed_login_count` / `locked_until`，连续失败达到阈值锁定账号并返回 HTTP 429（`code=42900`） |
| 中-10 | 组织层级与用户站点一致性不足 | 强制集团→站点→部门层级；沿父链推导站点；校验组织与站点归属一致；被用户引用的站点不可修改类型 |
| 中-11 | 前端 Token 存 localStorage / 缺安全头 | 会话改为 HttpOnly + SameSite=Strict Cookie，前端不再保存令牌；Nginx 增加 CSP 等安全响应头；默认令牌有效期缩短为 120 分钟 |
| 低-12 | 角色权限树孤立按钮权限 | 后端校验按钮权限必须同时包含所属菜单；前端勾选子权限自动勾选父级、取消父级同步取消下级 |
| 低-13 | README Git 状态过期 | 更新 README 与实际仓库状态保持一致 |

## 验证命令与结果（2026-12-19）

| 验证项 | 命令 | 结果 |
| --- | --- | --- |
| 后端编译与测试 | `cd backend && mvn -B -o test`（测试属性注入测试专用 JWT 密钥与初始密码） | **通过**：`Tests run: 77, Failures: 0, Errors: 0, Skipped: 0`，`BUILD SUCCESS` |
| 前端类型检查与构建 | `cd frontend && npm run build` | **通过**：`vue-tsc --noEmit` 无类型错误，`vite build` 成功（仅 Element Plus 主包体积提示） |
| Docker Compose 编排 | `docker compose up -d --build` | **未执行**：当前环境无 Docker，待运维在 Docker 环境验证 |

后端测试类与覆盖：
- `AuthAndAuditIntegrationTest`（7）：登录/菜单/权限、错误密码 401 与审计、登出令牌失效、未登录 401、健康检查、HttpOnly Cookie 认证、参数校验中文提示。
- `UserRoleIntegrationTest`（4）：用户 CRUD/重置密码/停用/删除与审计脱敏、站点数据隔离、角色 CRUD 与删除保护、内置管理员保护。
- `OrgDictIntegrationTest`（4）：组织树层级、组织 CRUD 与删除保护、字典类型/字典项 CRUD 与级联删除、审计分页过滤。
- `SecurityHardeningIntegrationTest`（15）：角色分配越权拦截、角色管理自提权拦截、内置 ADMIN 权限不被清空、孤立按钮权限校验、重置密码旧令牌失效与强制改密流程、登录失败锁定、审计日志站点隔离、组织层级与用户站点一致性、目标账号权限边界（防重置管理员/高权限账号密码）、改密审计脱敏、登录锁定按来源 IP 隔离防 DoS、部门跨站移动同步用户站点、历史站点可删除（审计外键已移除）、Cookie 会话 CSRF 校验、旧默认管理员口令失效。
- `M1IntegrationTest`（6）：客户与工地档案 CRUD；合同初始价格版本/生效/调价合并规则/版本追溯/失效与审计；订单全生命周期与改量/改时间/取消/作废留痕（操作人、时间、前后值）及审计；订单看板按状态/工地/日期汇总；回款登记与客户合同归属校验；M1 权限校验与站点/SELF 数据范围隔离。
- `M2IntegrationTest`（7）：产线与时段产能 CRUD/唯一性/时段重叠校验、保留原时间段更新不触发唯一键冲突；排产草稿从已确认订单顺序生成、BLOCK 阻止与 WARN 提示、车次向上取整拆分、插单高优先级与重复草稿拦截；任务单调整/状态流转/取消与审计；工地浇筑时间冲突与同一工地时段重叠提示；交接班提交/查询与审计；M2 站点隔离与权限校验。
- `M3IntegrationTest`（9）：配方草稿→待审→生效→失效全流程与版本历史不可覆盖、审批/驳回/失效审计；试配申请与结论（PASS/FAIL）及审计；理论/施工配合比换算（砂石含水率、施工用水扣减）、按方量算料（损耗率）、单方材料成本与缺单价提示、负施工用水拦截；材料单价维护与调价审计；审批权限点可配置与站点隔离；配方明细理论用量/含水率/损耗率与材料单价精度校验（超精度拒绝、合法 3/2 位小数可保存，覆盖新增/编辑草稿版本/新建版本/单价新增与调整）；配方版本并发提交/审批串行化（6 并发仅 1 成功）；试配结论并发录入串行化（6 并发仅 1 成功）；V1 生效、V2 待审时并发审批 V2 与失效 V1 无死锁且最终 V2 生效/V1 失效（多轮验证）。
- `M4IntegrationTest`（21）：供应商/材料/采购/到货预约/手工过磅（净重=毛重-皮重、预约与采购单联动、photoUrl 仅允许 http/https 拒绝 javascript:/ftp:）/检验合格/入库/库存与流水对平；检验不合格拦截入库、不合格批次部分退货（保持 REJECTED、超剩余可退拒绝、累计退完置 RETURNED）；退货数量精度校验（4 位小数拒绝、3 位小数边界可退完剩余 0.001 并置 RETURNED）；手工领用、任务倒冲（绑定 M3 配方版本、理论/实际差异与未绑定拦截）、盘点损耗、库存对平与退货扣库存；任务绑定配方版本状态校验（草稿/待审拒绝、生效可绑定、调整时同样校验）；过期绑定版本允许任务调整与倒冲且版本选项返回完整信息、异常绑定（草稿/伪造/从未生效）拒绝调整与倒冲；各数量/重量字段 NUMERIC 精度校验；存量非法 photoUrl 读取兜底与 https 允许；取消采购单同步取消待预约到货预约；材料改名/改单位引用一致性校验；M4 站点隔离、权限与审计动作；并发领用/入库/倒冲/盘点一致性；并发取消采购单与到货预约仅 1 次成功；材料行锁串行化（改名、采购创建、M3 配方创建均等待行锁释放）；并发过磅与取消采购单不产生死锁且状态一致（多轮验证）；创建到货预约先锁材料再锁订单（通过 pg_stat_activity 确认实际锁等待，材料被外部锁时取消采购单不被阻塞）；创建到货预约与过磅/草稿采购单编辑并发交错无死锁且状态一致；等待锁期间订单改材料并确认时预约被锁内复核拒绝（409）且不触发新材料隐式外键锁等待。
- `JwtServiceTest`（2）：拒绝空/过短/占位密钥；令牌包含 `token_version` 声明。

## 已实现功能（M0）

- **认证与会话**：JWT 登录/登出、当前用户信息（角色/权限/菜单树）、HttpOnly Cookie 会话与 Bearer 头兼容、令牌版本校验、数据库持久化登出黑名单、登录失败锁定、首次登录强制改密与自助修改密码；登录成功/失败与改密均写审计。
- **用户管理**：分页检索、新增、编辑、启停、重置密码、删除、分配角色（带权限边界校验）；内置 `admin` 保护；非全局数据范围用户按站点/本人隔离。
- **角色与权限**：角色 CRUD、权限树勾选授权（按钮必须包含所属菜单）、数据范围（ALL/SITE/SELF）、角色管理权限边界；内置 ADMIN 角色保护；已分配用户的角色不可删除。
- **组织与站点**：集团/站点/部门三级树形管理，层级约束、新增下级、编辑、删除保护；站点维度为多站预留。
- **数据字典**：字典类型与字典项维护、编码/值唯一约束、启用状态过滤、按编码查询启用项接口。
- **操作审计**：`@Audit` AOP 自动记录写操作（操作人、站点、模块、动作、路径、脱敏参数，含 `oldPassword`/`newPassword` 等敏感字段，结果、失败原因、IP、耗时），登录/登出/改密显式记录；支持分页与多条件检索，按租户与站点数据范围隔离。
- **会话安全**：HttpOnly + SameSite=Strict + Secure（默认开启）Cookie 会话；写请求启用双提交 CSRF 校验（前端自动获取并回传 `X-XSRF-TOKEN`，强制改密期间仍允许获取 `/api/auth/csrf`）；登录失败锁定按「用户名 + 来源 IP」记录，避免攻击者锁定他人账号；代理场景下 Nginx 覆盖写入 `X-Real-IP` / `X-Forwarded-For`，后端仅信任 `APP_TRUSTED_PROXIES` 来源并取最右侧地址，防止 IP 失真与伪造头绕过。
- **前端**：登录页、基础布局（侧边栏菜单 + 顶栏用户菜单/修改密码/退出登录）、首页概览、修改密码页（含首次登录强制改密提示），以及用户/角色/组织/字典/审计五个管理页面。

## M1 客户与合同订单（P0）

- **客户与工地档案**：客户信息（编码、名称、联系人、电话、结算方式、状态）、工地档案（客户、地址、联系人、电话、浇筑条件、状态）；`biz_customer_account_binding` 预留客户账号与客户/工地绑定关系（M11 客户只读与签收使用，本轮不开放接口）。
- **合同与价格版本**：合同方量、结算方式、起止日期、状态（草稿/生效/失效）；初始价格版本按强度等级维护单价；调价单生成新版本并保留历史版本与生效区间，未调整的强度等级自动沿用上一版本；合同生效/失效与调价均进入审计。
- **要货订单**：客户、工地、可选生效合同、强度等级、方量、浇筑时间、坍落度、泵送方式、特殊要求；支持确认/开始/完成/取消/作废与改量/改时间变更，`biz_order_change_log` 记录操作人、时间、字段前后值与原因；变更与作废均进入审计。
- **回款登记**：按客户/合同登记回款金额、日期、方式、凭证号与备注，仅做记录，不做结算/成本计算。
- **订单执行看板**：按浇筑时间范围汇总订单总数、方量，以及按状态、工地、日期的订单数与方量。
- **权限与数据范围**：新增 M1 菜单与按钮权限（`m1:customer:*`、`m1:site:*`、`m1:contract:*`、`m1:order:*`、`m1:payment:*`、`m1:dashboard:view`）；沿用 `ALL/SITE/SELF` 数据范围，客户/工地/合同/订单/回款按站点与创建人隔离。
- **未实现边界**：Q-08 结算规则、Q-09 成本口径未拍板，不做结算单、对账与成本计算；Q-11 强度等级编码未确认，强度等级按文本录入；客户账号只读与签收属 M11；M2 排产、M7 发货/签收、M8 报表等不在本轮范围；订单不校验合同剩余方量/价格匹配，不自动生成发货单或结算单。

## M2 生产计划与调度（P0）

- **产线/机组与产能配置**：`biz_production_line` + `biz_production_line_slot`；按站点隔离；产能单位支持 `VOLUME`（方量 m³）或 `TRUCK`（车次），默认 `VOLUME`；每日产能默认 `500`、单车方量默认 `8` m³、超产能策略默认 `BLOCK`（可在产线配置中调整）；可选时段产能（HH:mm，时段不可重叠）。
- **产能校验规则（假设与口径）**：
  - 日产能：同一产线同一排产日所有未取消任务（排除当前任务自身）负荷合计 + 本次负荷 ≤ `daily_capacity`；
  - 时段产能：与本次计划时段有交集的所有时段分别累加（同一任务计入其重叠的每个时段）≤ `slot.capacity`；
  - 策略 `BLOCK` 超限直接阻止并返回明细，`WARN` 允许保存并返回提示；负荷单位与产线 `capacity_unit` 一致（`TRUCK` 时按车次 `truck_count`）。
  - 需求未明确产能口径，以上默认值与规则均为可配置假设，详见技术方案 §12。
- **日/周排产**：排产看板按日期范围查看产线日/时段产能使用与超限标识、工地时段冲突提示和任务预览；支持从 M1 已确认订单顺序生成排产草稿（按开始时间与单任务时长依次排布，非自动优化算法），草稿可后续人工调整/插单。
- **生产任务单**：`biz_production_task`；关联订单与工地，记录产线、排产日期、计划起止时间、优先级（1 最高，默认 5）、插单标记、强度等级、方量、单车方量与车次（`ceil(方量/单车方量)` 向上取整）、配合比版本占位（M3 接入前可空）；状态覆盖 `DRAFT/草稿 → DISPATCHED/已下发 → IN_PRODUCTION/生产中 → COMPLETED/已完成`，未完成前可 `CANCELLED/已取消`；支持草稿/已下发状态排产调整并重新校验产能。
- **工地时段协同**：`GET /api/m2/schedule/conflicts` 返回两类提示：排产时段未覆盖订单要求浇筑时间（`ORDER_TIME`，以 M1 订单 `pouringTime` 为要求时间点）、同一工地排产时段重叠（`SITE_OVERLAP`）。
- **交接班记录**：`biz_shift_handover`，记录班次日期、班次、产线、交接人（当前提交人）、产量（方量/车次）、未完任务摘要与备注。
- **权限与审计**：新增 M2 菜单与按钮权限（`m2:line:*`、`m2:schedule:*`、`m2:task:*`、`m2:handover:*`）；排产调整、插单/新增、下发/开始/完成/取消、交接班提交均接入 `@Audit`；沿用 `ALL/SITE/SELF` 数据范围与站点隔离（产线为站点级基础配置）。
- **未实现边界**：不做自动排产算法、设备物联采集（M5）、配方下发/自动控制、运输调度（M7）与结算（Q-08）；任务单不校验订单合同剩余方量/价格；不自动同步 M1 订单状态；交接班不自动汇总任务单产量（手工填写）；不提供任务单变更明细表（审计日志记录变更前后参数）。

## M3 配合比与工艺（P0）

- **配方库**：`biz_mix_recipe` 按站点管理配方编码、名称、强度等级、坍落度、抗渗等级、使用场景；`biz_mix_recipe_version` 保存不可覆盖的版本（草稿/待审/生效/失效及提交、审批、生效、失效时间与意见）；`biz_mix_recipe_item` 保存材料名称、可选编码、材料类型、理论用量（kg/m³）、含水率（%）、损耗率（%）。
- **版本流转与审批**：`DRAFT → PENDING_REVIEW → EFFECTIVE → EXPIRED`；仅草稿版本可编辑，待审/生效/失效版本不可覆盖；审批通过时同配方原生效版本自动失效；驳回回到草稿；**Q-10 审批层级未确认**，当前为权限点 `m3:recipe:approve` 控制的单级审批，审批角色通过角色管理配置，不硬编码岗位。
- **试配申请与结论**：`biz_trial_mix` 关联配方与版本，记录试配日期、材料批次、实测坍落度、7d/28d 强度、结论（PENDING/PASS/FAIL）与备注；结论仅可录入一次。
- **配合比换算与算料假设**：
  - 非水材料施工用量 = 理论用量 × (1 + 含水率%)；施工用水 = 理论用水 - Σ(非水材料理论用量 × 含水率%)，若为负则拒绝计算；
  - 含损耗施工用量 = 施工用量 × (1 + 损耗率%)；按方量总用量 = 含损耗施工用量 × 方量；
  - 支持换算时临时覆盖含水率用于测算。
- **材料成本测算假设（Q-09 未定）**：材料参考单价 `biz_material_price` 按站点维护，单位 **元/吨**；单方材料成本 = Σ 理论用量 × (1 + 损耗率) ÷ 1000 × 参考单价；仅材料成本，不含人工、能耗、折旧、运输、税费与含水率折算；未维护单价的材料在结果中列示且不计入成本。
- **权限与审计**：新增 `m3` 菜单及 `m3:recipe:*`（list/create/update/submit/approve/expire）、`m3:trial:*`、`m3:conversion:list`、`m3:price:*` 权限点；所有 M3 数据按站点隔离；配方新增/编辑/提交/生效/驳回/失效、试配申请/结论、材料单价新增/调整均进入审计。
- **未实现边界**：不做配方下发/自动控制、M4 采购库存、M5 物联采集；Q-11 编码标准未定，强度等级、坍落度、抗渗等级、材料编码均为文本，不做强校验；试配结论不自动触发版本生效；成本仅材料成本。

## M4 原材料与库存（P0）

- **供应商与材料档案**：`biz_supplier`（编码、名称、联系人、电话、地址、状态）；`biz_material_archive`（材料名称、可选编码、计量单位默认「吨」、类别与 M3 一致、安全库存、状态）；材料名称与 M3 配方/材料单价对齐，不改 V8。
- **采购订单与到货预约**：`biz_purchase_order` 状态流转 `DRAFT/草稿 → CONFIRMED/已下单 → ARRIVED/已到货（过磅触发）→ COMPLETED/已完成（入库触发）`，草稿与已下单可取消；`biz_arrival_appointment` 针对已下单采购单预约到货（`PLANNED/ARRIVED/CANCELLED`），过磅时自动推进预约与采购单为已到货。
- **地磅过磅与适配扩展点**：`biz_weigh_record` 记录车号、材料、供应商、可选采购单/预约、毛重/皮重/净重（净重必须等于毛重-皮重）、过磅时间、磅单照片位与来源；磅单照片地址仅允许 `http://` / `https://` 协议（拒绝 `javascript:`、`ftp:` 等危险或非 HTTP 协议）；**Q-06 现场联调待做**，当前仅支持手工过磅（`MANUAL`），预留 `WeighbridgeReader` 接口及 `DATABASE`/`API`/`FILE` 三个占位适配器，`/api/m4/weighbills/adapters` 展示可用性。
- **进厂检验**：`biz_inspection_item` 按站点配置快检项目（可按材料类别限定、可停用）；`POST /api/m4/inspections` 录入含水率、检验时间、快检项结果与结论（PASS/FAIL），存在不合格项时结论不能为 PASS；检验生成并绑定批次：PASS → `PENDING_INBOUND`，FAIL → `REJECTED`；不合格批次禁止入库并支持退货，完整不合格评审留 M6。
- **入库与批次**：`biz_material_batch` 记录批次号、供应商、净重、含水率、检验结论、入库时间与状态；仅检验通过的待入库批次可入库，入库写入 `biz_inventory_stock`（按站点/材料/批次）与 `biz_stock_ledger` 入库流水，并推进过磅单为已入库、采购单为已完成。
- **库存台账与安全库存预警**：库存汇总按材料聚合当前库存、安全库存、批次数，`总库存 < 安全库存` 时标记 `belowSafety` 预警；支持按材料查看批次库存与流水（入库/领用/倒冲/退货/损耗/盘盈/盘亏）。
- **生产领用与倒冲**：支持手工领用（可指定批次，否则 FIFO 从最早批次扣减）；任务倒冲按 M2 任务方量与绑定的 M3 配方版本计算理论用量并扣减库存，记录理论用量、实际用量与差异；任务未绑定配方版本时返回明确提示「任务单未绑定配方版本，不执行倒冲」；同一任务不可重复倒冲，库存不足整单回滚。
- **盘点、损耗与退货**：盘点按已入库批次记录账面数、实盘数、差异与 MATCH/LOSS/GAIN 结果，自动生成盘盈/盘亏流水并调整库存；损耗登记扣减指定批次库存写 `LOSS` 流水；退货支持检验不合格批次（不扣库存）与已入库批次（按批次库存扣减、支持部分退货）。不合格批次按累计已退数量判断状态：部分退货后保持 `REJECTED` 并继续退剩余可退数量，累计达到批次净重后才置为 `RETURNED`；退货数量不得超过剩余可退数量。
- **并发控制（2026-12-25 审查修复）**：库存扣减（手工领用/倒冲/损耗/退货）使用 `SELECT ... FOR UPDATE` 悲观行锁锁定批次库存行（按 `batchId` 升序、倒冲按材料 ID 升序统一加锁避免死锁），防止并发超扣与 FIFO 丢失更新；入库、盘点、损耗、退货锁定批次行，防止重复入库、并发盘点覆盖与并发退货超退；任务倒冲锁定任务行，防止同一任务并发重复倒冲；盘点先锁库存行再读取账面数，保证库存余额与流水对平；库存锁查询均带租户/站点过滤。
- **2026-12-26 审查修复**：退货数量增加 `@Digits(integer=11, fraction=3)` 校验并在比较/持久化前统一 `setScale(3, HALF_UP)` 归一化，避免 `NUMERIC(14,3)` 四舍五入后内存比较与数据库值不一致；批次列表库存与退货合计改为批量查询（消除 N+1）；M2 任务绑定配方版本仅允许已生效（`EFFECTIVE`）版本，前端配方版本选项同步过滤；清理未使用 import 与死方法。
- **2026-12-27 审查修复**：
  - 配方版本绑定口径：新绑定仅允许 `EFFECTIVE` 版本；已绑定版本后续失效（`EXPIRED` 且曾生效）不阻断任务调整与倒冲；倒冲入口校验绑定版本有效（拒绝草稿/待审/伪造/从未生效版本）；任务列表通过完整版本选项显示配方名称/编码/版本号与失效状态，编辑时保留当前已绑定失效版本。
  - 所有 M4 数量/重量/单价/含水率字段按库表 NUMERIC 精度补齐 `@Digits` 校验（14,3 → 11 位整数 3 位小数；14,2 → 12 位整数 2 位小数；8,3 → 5 位整数 3 位小数），避免静默舍入或数据库溢出。
  - 存量非法 `photoUrl` 读取时按无照片兜底（不阻断列表），前端仅对 `http/https` 地址渲染直链并加 `rel=noopener noreferrer`。
  - 取消采购订单时同步取消其待预约到货（`PLANNED`）的到货预约，避免遗留无效预约。
  - 材料改名/改单位引用一致性：被 M3 配方明细或材料单价引用时禁止改名（M3 按材料名称引用）；已有 M4 业务单据/库存或 M3 引用时禁止修改计量单位；仅被 M4 单据引用时允许改名，各列表按 `materialId` 动态展示最新名称。
  - `InventoryStockRepository.findByTenantIdAndBatchIdIn` 补齐租户过滤。
- **2026-12-29 审查修复**：
  - 采购订单确认/取消/完成、到货预约创建/取消、过磅推进到货均对采购订单/预约行加悲观写锁；取消采购单联动取消 `PLANNED` 预约时先锁订单行再锁预约行，并发取消仅 1 次成功，避免重复取消与状态覆盖。
  - 材料改名/改单位一致性校验加行锁消除 TOCTOU：`updateMaterial` 先锁材料行再校验引用；采购订单创建/编辑、过磅创建对材料行加锁；M3 配方创建/编辑草稿版本/新建版本与材料单价新增/调整按材料名称锁定已存在的材料档案行，与改名/改单位校验串行化。
  - M3 精度校验补齐：配方明细 `theoreticalDosage`（NUMERIC(14,3)）、`moistureContent`/`lossRate`（NUMERIC(8,3)）、材料单价 `unitPrice`（NUMERIC(14,2)）、试配强度（NUMERIC(10,2)）均增加 `@Digits` 并在服务层 `setScale` 对齐库表精度，覆盖配方新增、草稿版本编辑、新建版本、材料单价新增/调整、试配结论接口。
- **2026-12-30 审查修复**：
  - **统一全局加锁顺序**：固定为 `MaterialArchive（材料档案） → PurchaseOrder（采购订单） → ArrivalAppointment（到货预约）`；采购订单编辑改为先锁材料再锁订单；过磅创建先锁材料，带预约时先无锁读取预约所属订单 ID，再按 订单 → 预约 顺序加锁，避免与采购取消/编辑交叉持锁死锁。
  - **配方版本状态机串行化**：`MixRecipeVersion` 版本行加悲观写锁（编辑草稿、提交、审批、驳回、失效），审批/失效/新建版本额外锁配方行，保证同配方版本状态流转串行、仅一个生效版本、版本号不冲突。
  - **试配结论并发控制**：`TrialMix` 行加悲观写锁，并发提交结论仅 1 次成功，其余提示「试配结论已录入，不可重复提交」。
- **2026-12-31 审查修复**：
  - **配方版本操作统一锁顺序**：所有版本编辑/提交/审批/驳回/失效/新建版本操作统一先锁配方聚合根 `MixRecipe`，再锁版本行 `MixRecipeVersion`（`Recipe -> Version`）；审批/失效不再在持有版本锁后反向等待配方锁，消除「审批 V2」与「失效 V1」并发死锁。
  - **避免持久化上下文脏状态**：`requireAccessibleVersion` 通过标量投影查询 `recipeId` 后再按顺序加锁版本实体；过磅预读预约所属订单改为标量投影 `findOrderRefByIdAndTenantId`，避免先加载实体导致加锁后状态不刷新。
  - **M3/M4 悲观锁顺序审计与约定（2027-01-02 修订）**：
    - 配方链路：`MixRecipe -> MixRecipeVersion -> MaterialArchive`（配方明细材料按名称升序）。
    - 过磅/采购链路：`WeighRecord -> MaterialArchive -> PurchaseOrder -> ArrivalAppointment`（检验创建批次按此顺序；过磅创建新建过磅单，按 `MaterialArchive -> PurchaseOrder -> ArrivalAppointment`；采购编辑按 `MaterialArchive -> PurchaseOrder`；创建预约按 `MaterialArchive -> PurchaseOrder` 并在锁内复核订单材料未变更；取消采购单按 `PurchaseOrder -> ArrivalAppointment`）。
    - 库存链路：`ProductionTask -> MaterialBatch -> InventoryStock`（FIFO 领用/倒冲先按材料 ID 升序锁定各材料全部批次、批次按 `id` 升序，再锁库存行；指定批次领用按 `MaterialBatch -> InventoryStock`；库存行按 `batchId` 升序）。
    - 隐式更新登记：入库在持有 `MaterialBatch -> InventoryStock` 锁后隐式更新过磅单与采购订单状态（`Batch -> Stock -> WeighRecord -> PurchaseOrder`）；退货在持有 `MaterialBatch -> InventoryStock` 锁后隐式更新过磅单状态（`Batch -> Stock -> WeighRecord`）；无任何路径在持有 `WeighRecord/PurchaseOrder` 锁时反向等待批次/库存行。
    - 单聚合根/单行锁：`TrialMix`、材料单价写入（锁材料行）、材料改名/改单位（锁材料行）、取消到货预约（锁预约行）、手工指定批次领用（锁批次再锁库存行）不跨表反向等待。
- **2027-01-01 审查修复（到货预约外键隐式锁死锁与锁审计）**：
  - **创建到货预约锁顺序**：`createAppointment` 先通过标量投影获取订单材料/站点，按 `材料档案 -> 采购订单 -> 到货预约` 顺序显式加锁后再插入预约；预约插入外键检查对 `material_id`/`purchase_order_id` 的隐式 `FOR KEY SHARE` 锁已在事务内提前持有，消除与过磅/采购编辑（`材料 -> 订单`）的死锁环。
  - **隐式外键锁纳入规则**：任何插入/更新引用被 `FOR UPDATE` 锁定父行的子表前，必须先按全局顺序锁定父行。检验创建批次先锁过磅单（串行化重复检验/唯一约束）再锁材料、采购订单；库存扣减（手工领用 FIFO/倒冲/退货/损耗/盘点/入库）统一先锁批次（`Batch -> Stock`，多批次按 `id` 升序、倒冲按材料 ID 升序），再锁库存行并写流水，避免 `biz_stock_ledger` 外键隐式锁与批次锁反向持锁。
  - **唯一约束**：过磅单加行锁后检验串行执行，`uk_biz_material_batch_weigh` 不再因并发重复检验触发唯一约束冲突；其余唯一键生成均在对应聚合行锁内完成。
- **2027-01-02 审查修复（预约改材料窗口与文档同步）**：
  - `createAppointment` 在锁定订单后复核 `order.materialId` 是否仍等于已锁定的材料；等待锁期间草稿订单被改材料并确认时返回 409「采购订单材料已变更，请刷新后重试」，不再按旧材料插入预约并对新材料产生隐式外键锁，消除死锁窗口。
  - 测试移除固定 `Thread.sleep(400)` 阻塞断言，改为轮询 `pg_stat_activity` 确认请求真实处于材料行锁等待；新增「等待锁期间订单改材料并确认」确定性交错用例（同时持新材料锁验证预约直接 409 不等待）。
  - README 与技术方案 §14.3 锁顺序表同步修订：补充 `WeighRecord -> MaterialArchive -> PurchaseOrder` 链路、inbound/退货对过磅单/采购订单的隐式更新顺序，移除过时的「手工领用仅锁库存行」描述。
- **权限与审计**：新增 `m4` 菜单及 `m4:material:*`、`m4:purchase:*`、`m4:weigh:*`、`m4:inspection:*`、`m4:batch:inbound`、`m4:inventory:*`、`m4:stocktake:*`、`m4:return:*` 等权限点（权限 ID 400-461）；所有 M4 数据按租户+站点隔离；过磅、检验、快检项目配置、入库、领用/倒冲、损耗、盘点、退货、采购订单（含价格）及供应商/材料/预约写操作均进入审计。
- **前端**：新增「原材料与库存」菜单及 6 个页面（供应商与材料、采购与到货、过磅与入库、库存台账、盘点、退货），按权限控制菜单与按钮；M2 任务单页面支持选择绑定 M3 配方版本。
- **假设与未实现边界**：假设单仓（站点级）+ 单计量单位，不做多仓库/多计量单位换算；倒冲理论用量不含 M3 损耗率，单位支持 kg/千克/公斤 与 吨/t/ton（其他单位提示改用手工领用）；不实现 ERP/财务对接（P1）、GPS（P1）、压力机（P2）与真实地磅驱动；不做采购到货数量差异结算与盘点审批流。

## 遗留清理说明

原仓库 `src/hiberinate` 下的 Java 8 示例（`Manager.java`、`Attend.java`、`Employee.java`、`Payment.java`）无法编译且与本项目无关，已按要求清理；同时移除了绑定的 Eclipse 配置 `.classpath`、`.project`、`.settings/org.eclipse.jdt.core.prefs`。Git 历史保留，可通过初始提交 `e97070b` 追溯原文件。

## 未决事项与假设

本期严格未将以下待确认项当作结论实现：

- **Q-07（部署形态/等保/数据归属）待确认**：当前以「私有化单机 Docker Compose、数据归属搅拌站」作为工程假设，未做等保加固、自动备份与多实例高可用；HTTPS 需由外部网关或运维反向代理配置（并同步设置 `APP_COOKIE_SECURE=true`）。
- **Q-16（多租户）待确认**：按「单租户起步、数据模型预留多租户」实现——所有表带 `tenant_id`（默认 1），配置 `app.tenant.default-id=1` 提供租户上下文，不开放租户管理界面；未启用数据库 RLS。
- **Q-17（CA 服务商）及其余待确认项**：不实现、不预埋厂商 SDK 或未确认业务口径；Q-05 已确认的「法定 CA 电子签收」属 M10/M11 范围，待 Q-17 确认后按适配层接入。
- **Q-06（地磅设备与现场联调）待确认/待做**：当前仅手工过磅，DATABASE/API/FILE 三种读取适配器为预留扩展点（调用提示 Q-06 现场联调待做）；现场确认设备接口方式后填充适配器实现。
- **M4 库存口径假设（未确认需求）**：单仓（站点级）+ 单计量单位，数量按材料档案单位记录，不做多仓库/多计量单位换算；如需多仓或多单位换算，需扩展库存维度与换算配置。
- 产品名称沿用任务口径「混凝土智力工厂平台」（Q-01 未确认）。

## 已知限制与后续事项

- 首次启动若未配置 `APP_ADMIN_INITIAL_PASSWORD`，随机初始口令会打印到后端启动日志，请及时登录修改并保护日志访问权限。
- 登出黑名单与登录失败锁定已持久化到 PostgreSQL，但登录失败计数并发更新使用行锁串行化；高并发场景可后续引入缓存/限流组件。
- 权限/菜单项由 Flyway 迁移维护，未提供在线增删改界面；新增菜单需同步前端路由表。
- 审计日志仅提供检索，未提供导出与长期归档策略（≥5 年留存待部署与合规方案确认）。
- 前端构建主包体积约 1.3MB（gzip 约 417KB），后续可做 Element Plus 按需引入与分包。
- 本期不包含 M5-M11 业务功能与对应验收项（AC-01—AC-05、AC-09—AC-12）。
- M4 未实现（按需求边界）：ERP/财务对接（P1）、GPS（P1）、压力机（P2）、真实地磅驱动（Q-06 待现场联调）、M6 完整不合格评审、多仓库/多计量单位换算。

## Git 状态

- 当前分支：`feature/m0-foundation`，已推送至 `origin/feature/m0-foundation`（包含 M0 工程、安全加固、M1 客户与合同订单、M2 生产计划与调度、M3 配合比与工艺、M4 原材料与库存及 2026-12-25 至 2027-01-02 审查修复）
- 2027-01-02 审查修复（预约改材料锁内复核、真实锁等待测试、文档锁顺序同步）已提交并推送；`master` 未改动。
