# 混凝土智力工厂平台

面向预拌混凝土搅拌站的生产经营一体化平台。本期交付**工程基座 + M0 基础平台最小闭环**（登录/登出、用户管理、角色与权限、站点/组织、数据字典、操作审计日志），并预留多站与多租户数据结构；M1-M11 业务模块不在本期范围。

- 技术方案：[docs/技术方案-v0.1.md](docs/技术方案-v0.1.md)
- 需求依据（只读）：《产品需求框架 v0.4》《待确认问题跟踪表 v0.4》《评审决策清单 Q-02/04/05/06 v0.3》

## 技术栈

| 层 | 选型 |
| --- | --- |
| 后端 | Java 17、Spring Boot 3.5、Spring Security + JWT、Spring Data JPA、Flyway、PostgreSQL 17、Maven |
| 前端 | Vite 6、Vue 3、TypeScript、Element Plus、Pinia、Vue Router、Axios |
| 部署 | Docker Compose（postgres + backend + frontend/Nginx） |
| 测试 | JUnit 5 + MockMvc + 内嵌 PostgreSQL（测试期真实数据库，不依赖外部 PG） |

## 目录结构

```text
.
├── README.md
├── docker-compose.yml
├── .env.example
├── docs/技术方案-v0.1.md
├── backend/                     # Spring Boot 3 模块化单体
│   ├── Dockerfile
│   ├── pom.xml
│   └── src/main/java/com/concrete/platform/
│       ├── common/              # 统一响应、分页、异常
│       ├── framework/           # 安全/JWT、审计 AOP、配置、健康检查
│       └── modules/system/      # M0：认证、用户、角色权限、组织站点、字典、审计
│   └── src/main/resources/db/migration/   # Flyway V1 建表、V2 初始化数据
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

表结构与初始化数据由 Flyway 在后端首次启动时自动执行（`V1__init_schema.sql`、`V2__seed_data.sql`），无需手工建表。

### 2. 启动后端

```bash
cd backend
# 默认连接 jdbc:postgresql://localhost:5432/concrete_platform（concrete / concrete_dev_pwd）
# 可通过环境变量覆盖：DB_URL、DB_USERNAME、DB_PASSWORD、APP_JWT_SECRET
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

### 默认账号

| 用户名 | 密码 | 角色 | 说明 |
| --- | --- | --- | --- |
| `admin` | `Admin@123456` | 平台管理员（ADMIN） | 首次登录后请通过「用户管理 → 重置密码」修改；生产环境必须修改 |

初始化数据还包含：默认租户、组织树（默认集团 → 一号搅拌站 → 生产部/试验室）、系统管理菜单与按钮权限、字典类型 `common_status` 与 `org_type`。

### 环境变量

| 变量 | 默认值 | 说明 |
| --- | --- | --- |
| `SERVER_PORT` | `8080` | 后端端口 |
| `DB_URL` | `jdbc:postgresql://localhost:5432/concrete_platform` | 数据库连接串 |
| `DB_USERNAME` / `DB_PASSWORD` | `concrete` / `concrete_dev_pwd` | 数据库账号 |
| `APP_JWT_SECRET` | 开发默认值（≥32 字节） | JWT 签名密钥，**生产必须替换为随机强密钥** |
| `APP_JWT_EXPIRATION_MINUTES` | `480` | 令牌有效期（分钟） |
| `APP_CORS_ALLOWED_ORIGINS` | `http://localhost:5173` | 允许跨域来源，逗号分隔 |

## Docker Compose 部署

```bash
cp .env.example .env
# 按需修改 .env 中的数据库密码与 APP_JWT_SECRET
docker compose up -d --build
```

- 前端入口：`http://localhost:8088`（Nginx 托管静态资源，并将 `/api/` 代理到后端）
- 后端健康检查：`http://localhost:8080/api/health`
- PostgreSQL：`localhost:5432`，数据持久化在 `pgdata` 卷
- 后端启动时自动执行 Flyway 迁移

> 说明：当前开发环境未安装 Docker，**未在本机实际执行 `docker compose up`**；请运维在具备 Docker 的环境验证镜像构建与编排。本地等价启动方式（后端 + PostgreSQL + 前端 dev server）已实际验证。

## 验证命令与结果（2026-12-17）

| 验证项 | 命令 | 结果 |
| --- | --- | --- |
| 后端编译与集成测试 | `cd backend && mvn test` | **通过**：`Tests run: 14, Failures: 0, Errors: 0, Skipped: 0`，`BUILD SUCCESS`。测试使用内嵌 PostgreSQL 运行 Flyway 迁移与完整接口调用，不依赖外部数据库或 Docker |
| 后端打包 | `cd backend && mvn -DskipTests package` | **通过**：生成 `target/concrete-platform-backend-0.1.0-SNAPSHOT.jar` |
| 前端类型检查与构建 | `cd frontend && npm install && npm run build` | **通过**：`vue-tsc --noEmit` 无类型错误，`vite build` 成功（仅有 Element Plus 全量引入导致的 chunk 体积提示，不影响构建） |
| 本地数据库迁移与启动 | 本地 PostgreSQL 17 + `mvn spring-boot:run` | **通过**：Flyway V1/V2 执行成功，Hibernate `validate` 通过，`/api/health` 返回 UP |
| 登录接口冒烟 | `POST /api/auth/login`（admin/Admin@123456）→ `GET /api/auth/me` → `GET /api/system/users` | **通过**：登录返回 JWT，`/auth/me` 返回角色、权限与系统管理菜单树，用户列表返回 admin 记录；错误密码返回 HTTP 401 |
| 浏览器端到端冒烟 | 启动前端 dev server 后浏览器访问 `http://localhost:5173/login` 并登录 | **通过**：登录成功离开登录页，侧边栏显示「系统管理」及「用户管理/角色管理/组织与站点/数据字典/审计日志」，用户列表显示 `admin` 行 |
| Docker Compose 编排 | `docker compose up -d --build` | **未执行**：当前环境无 Docker，待运维在 Docker 环境验证 |

后端测试覆盖：认证与审计（6 例）、用户/角色/数据范围隔离/审计脱敏（4 例）、组织/字典/审计分页（4 例）。其中包含站点范围用户（`data_scope=SITE`）跨站查看/编辑/创建被拒绝的用例，以及写操作审计参数中密码被脱敏为 `******` 的断言。

## 已实现功能（M0）

- **认证**：JWT 登录、登出（令牌黑名单）、当前用户信息（角色/权限/菜单树）；登录成功与失败均写审计。
- **用户管理**：分页检索、新增、编辑、启停、重置密码、删除、分配角色；内置 `admin` 保护；非全局数据范围用户按站点/本人隔离。
- **角色与权限**：角色 CRUD、权限树勾选授权、数据范围（ALL/SITE/SELF）；内置 ADMIN 角色保护；已分配用户的角色不可删除。
- **组织与站点**：集团/站点/部门树形管理，支持新增下级、编辑、删除保护；站点维度为多站预留。
- **数据字典**：字典类型与字典项维护、编码/值唯一约束、启用状态过滤、按编码查询启用项接口。
- **操作审计**：`@Audit` AOP 自动记录写操作（操作人、模块、动作、路径、脱敏参数、结果、失败原因、IP、耗时），登录/登出显式记录；支持分页与多条件检索。
- **前端**：登录页、基础布局（侧边栏菜单 + 顶栏用户菜单）、首页概览，以及用户/角色/组织/字典/审计五个管理页面。

## 遗留清理说明

原仓库 `src/hiberinate` 下的 Java 8 示例（`Manager.java`、`Attend.java`、`Employee.java`、`Payment.java`）无法编译且与本项目无关，已按要求清理；同时移除了绑定的 Eclipse 配置 `.classpath`、`.project`、`.settings/org.eclipse.jdt.core.prefs`。Git 历史保留，可通过 `git show HEAD:src/hiberinate/...` 追溯原文件。

## 未决事项与假设

本期严格未将以下待确认项当作结论实现：

- **Q-07（部署形态/等保/数据归属）待确认**：当前以「私有化单机 Docker Compose、数据归属搅拌站」作为工程假设，未做等保加固、HTTPS、自动备份与多实例高可用。
- **Q-16（多租户）待确认**：按「单租户起步、数据模型预留多租户」实现——所有表带 `tenant_id`（默认 1），配置 `app.tenant.default-id=1` 提供租户上下文，不开放租户管理界面；未启用数据库 RLS。
- **Q-17（CA 服务商）及其余 11 条待确认项**：不实现、不预埋厂商 SDK 或未确认业务口径；Q-05 已确认的「法定 CA 电子签收」属 M10/M11 范围，待 Q-17 确认后按适配层接入。
- 产品名称沿用任务口径「混凝土智力工厂平台」（Q-01 未确认）。

## 已知限制与后续事项

- 登出令牌黑名单为单实例内存实现，重启后旧令牌在有效期内仍有效；多实例部署前需替换为 Redis 等共享存储。
- 无自助修改密码页面与登录失败锁定/密码复杂度策略（依赖 Q-07 安全要求确认）；初始管理员密码为公开默认值，首次登录后请重置。
- 权限/菜单项由 Flyway 迁移维护，未提供在线增删改界面；新增菜单需同步前端路由表。
- 审计日志仅提供检索，未提供导出与长期归档策略（≥5 年留存待部署与合规方案确认）。
- 前端构建主包体积约 1.3MB（gzip 约 420KB），后续可做 Element Plus 按需引入与分包。
- 本期不包含 M1-M11 业务功能与对应验收项（AC-01—AC-05、AC-09—AC-12）。

## Git 状态

按交付要求**未提交、未推送**，所有改动保留在工作区当前分支（`trae/agent-5a39db1883342eb2`，基于 `master` 历史），未修改原有提交历史。
