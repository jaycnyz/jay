# 混凝土智力工厂平台 · CI/CD 流水线说明

> 适用仓库：`jaycnyz/jay`（默认分支 `master`）
> 本文档对应的分支：`ci/github-actions-pipeline`（基于 `master`）
> 最后更新：2026-12-21

## 1. 仓库现状盘点

### 1.1 各分支实际情况

| 范围 | 现状 |
| --- | --- |
| 默认分支 `master`（`e97070b init`，2018 年） | 仅有一个 Eclipse Java 8 示例工程：`src/hiberinate/{Employee,Manager,Attend,Payment}.java` + `.classpath`/`.project`/`.settings`。**无构建工具（无 pom.xml / build.gradle）、无测试、无 Dockerfile、无任何 CI 配置**。且 `Employee.java` 本身无法编译（类在字段后被提前闭合、`Payments` 类型不存在、引用了 `jdk.internal.*` 与 CORBA 私有类），不可作为可部署产物。 |
| `origin/feature/m0-foundation`（`3bcb9e7`，团队实际平台代码，另有 `review/2026-12-20` 等评审分支） | 混凝土智力工厂平台 M0 工程基座，结构如下。 |

`feature/m0-foundation` 技术栈与工程形态（流水线按此设计）：

| 层 | 选型 / 文件 | 构建、测试命令 | 现状 |
| --- | --- | --- | --- |
| 后端 | Java 17、Spring Boot 3.5.16、Spring Security + JWT、Spring Data JPA、Flyway、PostgreSQL 17、Maven（`backend/pom.xml`） | `cd backend && mvn -B verify`（JUnit 5 + MockMvc + Zonky 内嵌 PostgreSQL，不依赖外部数据库；README 记录 `mvn -B -o test` 通过 32 个用例） | 已有单元/集成测试 6 个测试类；无 Checkstyle/Spotless 等静态检查插件 |
| 前端 | Node.js 22、Vite 6、Vue 3、TypeScript、Element Plus、Pinia、Vue Router（`frontend/package.json` + `package-lock.json`） | `cd frontend && npm ci && npm run build`（脚本为 `vue-tsc --noEmit -p tsconfig.json && vite build`，同时完成类型检查与构建） | 无 ESLint、无前端单测框架 |
| 容器化 | `backend/Dockerfile`（`maven:3.9-eclipse-temurin-17` → `eclipse-temurin:17-jre-alpine`，内置 `/api/health` HEALTHCHECK）、`frontend/Dockerfile`（`node:22-alpine` → `nginx:stable-alpine` + `nginx.conf` 反向代理 `/api` 到 `backend:8080`） | `docker build` | 开发环境无 Docker，README 注明尚未实际执行 `docker compose up`，待运维在 Docker 环境验证 |
| 部署形态 | 私有化单机 Docker Compose：`docker-compose.yml`（`postgres:17-alpine` + `backend` + `frontend`），数据卷 `pgdata`；`.env.example` 要求必填 `DB_PASSWORD`、`APP_JWT_SECRET`；运行期变量还含 `APP_ADMIN_INITIAL_PASSWORD`、`APP_COOKIE_SECURE`、`APP_CORS_ALLOWED_ORIGINS` 等 | `docker compose up -d --build` | Q-07 部署形态仍为待确认假设（私有化单机 Compose、数据归属搅拌站、HTTPS 由外部网关终结） |
| CI/CD | `.github/` 目录不存在 | — | 本次新增 |

### 1.2 盘点结论与设计依据

1. **流水线只面向 M0 平台代码（`backend/` + `frontend/`）**，不构建旧 `src/hiberinate` 示例。
2. 当前分支基于 `master`，其中尚无 `backend/`、`frontend/`、`docker-compose.yml`。为避免 M0 合入前 CI 误报红灯，`ci.yml` 与 `release.yml` 的 job 都会先检查工程文件是否存在：不存在时输出 `::notice::` 并跳过；**M0 代码合入 `master` 后流水线自动生效**（建议将本流水线与 `feature/m0-foundation` 一起合入）。
3. 部署方式按技术方案的当前工程假设（私有化单机 Docker Compose）落地为：**GitHub Actions 构建镜像并推送 GHCR → 通过 SSH 在目标主机 `docker compose pull/up`**。若 Q-07 最终改为云托管/Kubernetes，只需替换 `release.yml` 的部署 job 与 `.github/actions/deploy`，CI 与镜像构建阶段可复用。

## 2. 流水线总览

### 2.1 新增文件

| 文件 | 作用 |
| --- | --- |
| `.github/workflows/ci.yml` | 可复用 CI：后端 Maven 测试与打包、前端类型检查与构建、Docker 镜像构建验证与部署 Compose 语法校验；PR 到 `master` 自动触发，也被 `release.yml` 复用 |
| `.github/workflows/release.yml` | 发布与部署：CI 门禁 → 计算镜像标签 → 构建并推送后端/前端镜像到 GHCR → 自动部署 staging / 人工审批后部署 production / 手动回滚 |
| `.github/actions/deploy/action.yml` | SSH 部署复合 Action：准备密钥与主机指纹、上传 `docker-compose.deploy.yml` 与 `remote-deploy.sh`、在目标主机执行部署或回滚 |
| `deploy/docker-compose.deploy.yml` | 目标主机部署编排：仅引用 GHCR 预构建镜像（`IMAGE_TAG` 指定版本），`postgres` 与 `backend` 只绑定 `127.0.0.1`，其余与 M0 `docker-compose.yml` 对齐 |
| `deploy/remote-deploy.sh` | 目标主机上的部署/回滚脚本：校验 `.env` → 部署前 `pg_dump` 备份 → 拉取并启动镜像 → 健康检查 → 记录版本标签 → 失败自动回滚 |
| `docs/cicd.md` | 本说明 |

### 2.2 触发矩阵

| 触发事件 | CI 校验 | 镜像构建并推送 GHCR | 部署 staging | 部署 production |
| --- | --- | --- | --- | --- |
| Pull Request → `master` | 执行 | 仅构建验证，不推送（`docker` job） | 不执行 | 不执行 |
| `push` 到 `master` | 执行 | 推送 `ghcr.io/jaycnyz/jay-{backend,frontend}:sha-<7位短hash>` | **自动部署** | 不执行 |
| `push` tag `v*`（如 `v0.1.0`） | 执行 | 推送 `:v0.1.0` 与 `:sha-<短hash>` | 不执行 | **等待 production 环境人工审批 → 部署** |
| `workflow_dispatch`（`action=deploy`） | 执行 | 推送 `:<image_tag>`（留空用 `sha-<短hash>`）与 `:sha-<短hash>` | 选择 `staging` 时部署 | 选择 `production` 时审批后部署 |
| `workflow_dispatch`（`action=rollback`） | 跳过 | 跳过 | 选择 `staging` 时回滚 | 选择 `production` 时审批后回滚 |

补充说明：

- 生产人工确认由 **GitHub Environments 的 Required reviewers** 实现（在仓库 Settings → Environments 配置），不需要在 workflow 里写额外审批动作；未配置审批人时 production 部署会直接执行，务必完成第 3.1 节配置。
- 所有镜像标签均为不可变版本标签（`sha-*` / `v*`），不使用 `latest`，便于确定性回滚。
- 部署 job 使用 `concurrency`（`deploy-staging` / `deploy-production`）串行化，避免并发部署互相覆盖。

### 2.3 各阶段作用

| 阶段（job / 文件） | 关键步骤 | 作用与说明 |
| --- | --- | --- |
| 检出与依赖缓存 | `actions/checkout@v4`；`actions/setup-java@v4`（`cache: maven`，按 `backend/pom.xml` 缓存 `~/.m2/repository`）；`actions/setup-node@v4`（`cache: npm`，按 `frontend/package-lock.json` 缓存 npm 缓存目录）；`docker/setup-buildx-action@v3`（GHA 层缓存） | 减少重复下载 Maven/npm/Docker 层耗时 |
| 后端测试与打包（`ci.yml / backend`） | `mvn -B -ntp verify` | 编译、运行 32 个 JUnit 5 用例（含内嵌 PostgreSQL 集成测试与 Flyway 迁移）、Spring Boot 打包；失败时上传 `backend/target/surefire-reports/` 供定位，成功时保留 `backend-jar` 产物（7 天） |
| 前端检查与构建（`ci.yml / frontend`） | `npm ci`；`npm run build` | `npm ci` 严格按 lockfile 安装；`npm run build` 内先执行 `vue-tsc --noEmit` 做 TypeScript 静态类型检查，再 `vite build` 产出 `frontend/dist/` 并上传（7 天） |
| 镜像与编排校验（`ci.yml / docker`） | 构建 backend/frontend 镜像（`push: false`）；`docker compose -f deploy/docker-compose.deploy.yml config --quiet` | 验证两个 Dockerfile 可构建（利用 Buildx GHA 缓存）、部署编排语法与必填变量插值正确 |
| 发布元数据（`release.yml / meta`） | 生成 `image_tag`、`environment`、`platform_present`、镜像 tags 列表 | 统一标签规则；写 Job Summary |
| 镜像发布（`release.yml / build-and-push`） | `docker/login-action` 登录 GHCR（`GITHUB_TOKEN`）；`docker/build-push-action@v6` 推送 backend/frontend 镜像 | 镜像带 `org.opencontainers.image.source/revision` 标签，便于追溯提交 |
| 部署 staging（`release.yml / deploy-staging`） | Environment `staging`（无审批）；调用 `.github/actions/deploy` | push `master` 自动部署或手动部署；SSH 到 staging 主机执行部署脚本 |
| 部署 production（`release.yml / deploy-production`） | Environment `production`（Required reviewers 审批）；调用 `.github/actions/deploy` | push `v*` tag 或手动选择 production 时触发；审批通过前 job 处于 Waiting for review，生产凭据（环境级 Secrets）审批后才可用 |
| 目标主机部署（`deploy/remote-deploy.sh`） | 校验 `.env` 必填项 → 若 `concrete-postgres` 运行中则 `pg_dump` 备份到 `backups/` → `docker compose pull` → `up -d --remove-orphans` → 轮询 `http://127.0.0.1:${BACKEND_PORT}/api/health` 与 `http://127.0.0.1:${FRONTEND_PORT}/`（默认最多 36 次 × 5 秒）→ 成功则更新 `.current_tag`/`.previous_tag`；失败打印容器日志并**自动回滚到 `.current_tag`**，最终 job 仍以失败结束 | 部署、冒烟验证与失败止损一体化 |
| 手动回滚（`release.yml / rollback`） | `workflow_dispatch` 且 `action=rollback`；调用 `.github/actions/deploy`（`action: rollback`） | 默认回滚到 `.previous_tag`，或通过 `image_tag` 指定任意历史版本；production 同样需要人工审批 |

## 3. 前置条件（需用户/运维补充的配置）

### 3.1 GitHub 仓库配置

1. **Actions 权限**：Settings → Actions → General：
   - 确认 Actions 已启用；
   - Workflow permissions 允许 workflow 内声明的 `packages: write`（`release.yml` 已显式声明 `contents: read` + `packages: write`）；若组织策略限制，需要在组织层放行 GHCR 包写入。
   - GHCR 首次推送后会在仓库 Packages 下生成 `jay-backend`、`jay-frontend` 两个包，确认与仓库关联。
2. **Environments（必需）**：Settings → Environments 新建：
   - `staging`：可选不加审批人；
   - `production`：**必须添加 Required reviewers**（建议至少 1 名运维/负责人，按团队要求可勾选 Prevent self-review），并可设置 Deployment branches and tags 仅允许 `master` 与 `v*` 标签部署；
   - 建议为两个环境配置 Environment variables：`STAGING_URL`、`PRODUCTION_URL`（显示在 Actions 部署记录中，可留空）。
3. **分支保护（建议，M0 合入 `master` 后启用）**：
   - `master` 要求 PR 合并并启用 Required status checks：`backend（Maven 测试与打包）`、`frontend（TypeScript 类型检查与 Vite 构建）`、`docker（镜像构建验证与 Compose 配置校验）`；
   - 禁止直接 push `master`，tag `v*` 仅允许发布负责人创建。

### 3.2 GitHub Environment Secrets（`staging` 与 `production` 分别配置）

| Secret | 是否必需 | 说明 |
| --- | --- | --- |
| `DEPLOY_HOST` | 是 | 目标主机 IP 或域名 |
| `DEPLOY_USER` | 是 | SSH 登录用户（需有 docker 执行权限，建议加入 `docker` 组或配置免密 sudo 的受限账号） |
| `DEPLOY_SSH_KEY` | 是 | SSH 私钥全文（ed25519，无口令，因为 CI 使用 `BatchMode=yes`）；对应公钥写入目标主机该用户的 `~/.ssh/authorized_keys` |
| `DEPLOY_SSH_KNOWN_HOSTS` | 是 | 目标主机主机指纹，由运维在可信网络执行 `ssh-keyscan -p <端口> <主机>` 并核对指纹后填入，用于防中间人攻击（Action 内 `StrictHostKeyChecking=yes`） |
| `DEPLOY_PORT` | 否 | SSH 端口，缺省 22 |

Environment Variables（非敏感）：

| Variable | 缺省值 | 说明 |
| --- | --- | --- |
| `DEPLOY_PATH` | `/opt/concrete-platform` | 目标主机部署目录，存放 `docker-compose.yml`、`remote-deploy.sh`、`.env`、版本记录文件与 `backups/` |
| `STAGING_URL` / `PRODUCTION_URL` | 空 | 仅用于 GitHub 部署界面展示的访问地址 |

> 说明：Secrets 为**环境级**，staging 与 production 可用不同主机/账号/密钥；production 的 Secrets 只有在审批通过后才会注入 job。

### 3.3 目标主机前置条件（staging、production 各一次）

1. **系统与软件**：Linux x86_64；Docker Engine 24+ 且安装 Compose v2 插件（`docker compose version` 可用）；`curl`、`gzip`、`openssh-server`；建议磁盘预留 ≥ 20GB 给镜像与备份。
2. **部署目录与 `.env`**：
   ```bash
   sudo mkdir -p /opt/concrete-platform/backups
   sudo chown <DEPLOY_USER>:<DEPLOY_USER> /opt/concrete-platform
   chmod 700 /opt/concrete-platform
   ```
   在 `${DEPLOY_PATH}/.env` 手工维护运行期配置（`chmod 600`，**不入库、不经由 CI 传输**）。示例（等号右侧均为占位符，请替换为真实值，值不要带空格与引号）：
   ```dotenv
   DB_NAME=concrete_platform
   DB_USERNAME=concrete
   DB_PASSWORD=<数据库强密码>
   POSTGRES_PORT=5432
   BACKEND_PORT=8080
   FRONTEND_PORT=8088
   APP_JWT_SECRET=<openssl rand -base64 48 生成，不少于 32 字节>
   APP_ADMIN_INITIAL_PASSWORD=<管理员初始密码 8-64 位，或留空由首次启动随机生成>
   APP_ADMIN_FORCE_PASSWORD_CHANGE=true
   APP_LOGIN_MAX_FAILURES=5
   APP_LOGIN_LOCK_MINUTES=15
   APP_TRUST_PROXY=false
   APP_COOKIE_SECURE=true
   APP_CORS_ALLOWED_ORIGINS=https://<对外访问域名>
   ```
   要点：生产必须 `APP_COOKIE_SECURE=true` 且由外部网关/反向代理提供 HTTPS；如后端仅经前端 Nginx 访问，可将 `APP_TRUST_PROXY` 设为 `true`（使登录失败锁定按真实客户端 IP 计），请结合网关配置确认。`APP_ADMIN_INITIAL_PASSWORD` 留空时首次启动会打印随机口令到 `docker compose logs backend`，请限制日志访问权限并首次登录后修改。
3. **GHCR 拉取凭据（一次性）**：`docker-compose.deploy.yml` 中镜像为 `ghcr.io/jaycnyz/jay-backend` / `ghcr.io/jaycnyz/jay-frontend`。GHCR 包默认私有，需在目标主机以具备 `read:packages` 权限的 PAT 登录一次：
   ```bash
   echo '<PAT>' | docker login ghcr.io -u <github账号> --password-stdin
   ```
   （或由管理员在 Packages 设置中改为公开；生产环境不建议公开。仓库改名/转移后需同步修改 `deploy/docker-compose.deploy.yml` 中的镜像前缀。）
4. **SSH 与网络**：
   - 生成专用 ed25519 密钥对并把公钥加入 `DEPLOY_USER` 的 `authorized_keys`；
   - 防火墙只放行必要来源访问 22 端口（GitHub 托管 runner 出口 IP 不固定，若需固定源 IP 白名单，后续可改用自托管 runner 或经跳板机发布）；
   - 对公网仅暴露前端端口或由网关反代到 `${FRONTEND_PORT}`；`postgres`、`backend` 已绑定 `127.0.0.1`，不直接对外。
5. **备份**：部署脚本会在每次 `deploy` 前对运行中的 `concrete-postgres` 执行 `pg_dump` 并保存到 `backups/pre-deploy-<tag>-<时间>.sql.gz`；生产仍需额外配置每日定时 `pg_dump` + 异地/离线留存（需求要求审计数据留存 ≥5 年，本流水线未覆盖定时归档，需运维补充 cron/备份机）。

## 4. 验证方法

### 4.1 本地静态校验（无远端影响）

```bash
# 1) Workflow 语法与表达式校验（actionlint）
actionlint .github/workflows/ci.yml .github/workflows/release.yml

# 2) 远端脚本语法
bash -n deploy/remote-deploy.sh

# 3) 部署 Compose 语法与变量插值校验
IMAGE_TAG=ci-check DB_PASSWORD=ci-check APP_JWT_SECRET=ci-check-secret-0123456789abcdef \
  docker compose -f deploy/docker-compose.deploy.yml config --quiet

# 4) 在合并了 M0 代码的分支上验证应用构建与测试（与 CI 一致）
(cd backend && mvn -B verify)
(cd frontend && npm ci && npm run build)
docker build -t concrete-backend:local backend
docker build -t concrete-frontend:local frontend
```

### 4.2 CI 验证（PR 阶段）

1. 本 PR 打开后，在 PR Checks 中确认 `backend（Maven 测试与打包）`、`frontend（TypeScript 类型检查与 Vite 构建）`、`docker（镜像构建验证与 Compose 配置校验）` 三个 job 均通过；由于本分支尚未包含 M0 代码，三个构建 job 会输出跳过 notice 且为绿色（不误报）。
2. M0 代码（`feature/m0-foundation`）合入后，再 PR 改动 `backend/` 或 `frontend/` 触发真实构建，确认测试、类型检查、镜像构建全部通过。
3. 反向验证门禁：临时破坏一个后端测试或前端类型（仅用于演练的分支），确认对应 job 失败且 `backend-surefire-reports` 产物可下载；恢复后重新通过。
4. 若当前分支仍是旧 `master` 内容，确认三个 job 均输出跳过 notice 且为绿色（不误报）。

### 4.3 部署验证（staging）

1. 合并到 `master` 后，在 Actions 中观察 `Release & Deploy`：CI → 构建并推送镜像 → `部署 staging` 自动执行。
2. 在 staging 主机检查：
   ```bash
   cd /opt/concrete-platform
   cat .current_tag .previous_tag
   docker compose --env-file .env -f docker-compose.yml ps
   curl -fsS http://127.0.0.1:8080/api/health
   curl -fsS -o /dev/null -w '%{http_code}\n' http://127.0.0.1:8088/
   ```
3. 浏览器访问前端地址，用管理员完成登录（首次强制改密）、查看首页与系统管理菜单，确认前后端联通。
4. 在 GitHub Actions 日志中确认部署前备份文件已生成：`ls -lh /opt/concrete-platform/backups/`。

### 4.4 生产发布与人工确认验证

1. 打标签触发：`git tag v0.1.0 && git push origin v0.1.0`（由发布负责人在合并后执行）。
2. 确认 `部署 production（需审批）` job 停在 Waiting for review，未审批前目标主机无变化、日志中不出现生产 Secrets。
3. 审批人批准后部署执行，验证 `.current_tag` 为 `v0.1.0`、`.previous_tag` 为上一版本、健康检查与登录冒烟通过。
4. 拒绝审批的演练：再次触发并拒绝，确认 job 被取消且主机版本不变。

### 4.5 回滚演练（建议先在 staging 执行）

- 手动回滚：Actions → Release & Deploy → Run workflow，选择 `environment=staging`、`action=rollback`、`image_tag` 留空；执行后确认 `.current_tag` 变为原 `.previous_tag` 且健康检查通过。CLI 等价：
  ```bash
  gh workflow run release.yml -f environment=staging -f action=rollback -f image_tag=
  ```
- 自动回滚：在 staging 构造一次健康检查失败的发布（例如临时发布不可用标签/在测试主机停止服务模拟），确认部署脚本打印失败日志后自动恢复旧版本且 job 为失败状态。

## 5. 回滚方案

### 5.1 触发方式

| 方式 | 触发条件 | 操作 |
| --- | --- | --- |
| 自动回滚（首选） | 部署时拉取/启动失败，或健康检查超时失败（后端 `/api/health` 或前端首页不可达） | `remote-deploy.sh` 在检测到失败后自动用 `.current_tag`（部署前版本）重新 `up -d` 并等待健康；恢复成功会打印「自动回滚成功」，但 CI job 仍标记失败以便人工确认。若自动回滚也失败会提示人工介入 |
| 手动回滚（GitHub Actions） | 发布后发现业务/性能/安全异常，或自动回滚失败后需指定版本 | Actions → `Release & Deploy` → Run workflow：`environment` 选 staging/production，`action=rollback`，`image_tag` 留空回滚到 `.previous_tag`，或填写 `v0.1.0` / `sha-xxxxxxx` 回滚到指定版本；production 需人工审批 |
| 手工兜底（Actions 不可用时） | GitHub 不可用或极端故障 | 登录目标主机执行下方命令 |

手工兜底命令（在目标主机执行）：

```bash
cd /opt/concrete-platform
# 回滚到上一版本
DEPLOY_DIR=$PWD DEPLOY_ACTION=rollback IMAGE_TAG="$(cat .previous_tag)" bash remote-deploy.sh
# 或回滚到指定标签
DEPLOY_DIR=$PWD DEPLOY_ACTION=rollback IMAGE_TAG=sha-abc1234 bash remote-deploy.sh
# 等价手工操作（不走脚本）：
# IMAGE_TAG=sha-abc1234 docker compose --env-file .env -f docker-compose.yml up -d --remove-orphans
```

### 5.2 回滚步骤与注意事项

1. **先止损再定位**：确认异常后优先回滚镜像（上述任一方式），保留失败版本的容器日志（`docker compose logs --tail=200 backend frontend`）和 Actions 日志用于复盘。
2. **数据库与 Flyway 迁移注意**：后端启动时自动执行 Flyway 迁移，迁移是前向不可逆的。镜像回滚**不会**自动回滚数据库结构；若新版本包含不兼容迁移，需同时恢复部署前备份：
   ```bash
   # 仅在确认 schema/数据不兼容时执行；会丢失备份时间点之后的写入，执行前先停写
   docker compose --env-file .env -f docker-compose.yml stop frontend backend
   gunzip -c backups/pre-deploy-<版本>-<时间>.sql.gz | \
     docker exec -i concrete-postgres psql -U concrete -d concrete_platform
   # 再将 IMAGE_TAG 指向旧版本启动
   ```
   大多数情况下优先「前向修复」或仅回滚镜像（新迁移保持向后兼容）。
3. **回滚后验证**：检查 `.current_tag` 与 `docker compose ps`；执行 `curl -fsS http://127.0.0.1:8080/api/health` 与前端首页检查；完成一次登录冒烟；查看审计日志确认服务正常。
4. **记录与复盘**：记录故障时间线、影响范围、回滚版本与耗时，产出复盘并补充监控/测试用例；若自动回滚失败，排查目标主机 Docker 磁盘、GHCR 凭据与 `.env` 配置。
5. **版本记录文件**：`.current_tag` 当前运行版本；`.previous_tag` 上一次成功部署版本（`rollback` 成功后 `.current_tag` 更新为目标回滚版本，`.previous_tag` 保持不变；如需回滚到更早版本请显式传 `image_tag`）。

## 6. 待用户补充/确认的配置项清单

- [ ] **确认部署形态（Q-07）**：当前按「私有化单机 Docker Compose + SSH」实现；若改为 Kubernetes / 云托管，需重写部署 job 与部署清单。
- [ ] 在 GitHub 创建 `staging`、`production` 两个 Environment；为 `production` 配置 Required reviewers（必须），建议限制可部署分支/标签为 `master` 与 `v*`。
- [ ] 在两个 Environment 中配置 Secrets：`DEPLOY_HOST`、`DEPLOY_USER`、`DEPLOY_SSH_KEY`、`DEPLOY_SSH_KNOWN_HOSTS`、可选 `DEPLOY_PORT`；Variables：可选 `DEPLOY_PATH`、`STAGING_URL`、`PRODUCTION_URL`。
- [ ] 准备目标主机：Docker + Compose v2、`curl`/`gzip`、部署目录、`.env`（`chmod 600`，重点填写 `DB_PASSWORD`、`APP_JWT_SECRET`、`APP_CORS_ALLOWED_ORIGINS`、`APP_COOKIE_SECURE=true`）、SSH 公钥、GHCR 拉取凭据（`docker login ghcr.io` 或调整包可见性）。
- [ ] 确认外部网关/HTTPS 方案并配置到前端端口；按网关行为决定 `APP_TRUST_PROXY`。
- [ ] 确认 Actions 可写 Packages（组织策略）；若 SSH 需固定源 IP 白名单，确认是否引入自托管 runner。
- [ ] 生产额外配置定时 `pg_dump` + 异地留存与日志/监控告警（本次未内置，需运维补充）。
- [ ] 合并顺序：将本流水线与 `feature/m0-foundation`（M0 平台代码）一并合入 `master`；M0 合入前流水线各构建 job 会自动跳过。
- [ ] 建议后续补充（本次未添加，避免改动应用依赖）：前端 ESLint/Vitest、后端 Checkstyle/Spotless 或依赖漏洞扫描（Dependabot/CodeQL）。

## 7. 本次未执行/已知限制

- 改动位于分支 `ci/github-actions-pipeline`（基于 `master`），通过 PR 合入；真实构建与部署需在 GitHub Actions 及具备 Docker 的主机上首次验证。
- 本环境无 JDK/Maven/Docker，未能实际执行 `mvn verify` 与 `docker build`；已基于 `feature/m0-foundation` 代码实际验证前端 `npm ci && npm run build`（类型检查与打包通过），并通过 actionlint、YAML 解析、`bash -n`、部署脚本模拟测试（成功/健康失败自动回滚/回滚/缺必填变量）与 Compose 文件语法审查进行本地校验。
- 后端集成测试依赖 Zonky 内嵌 PostgreSQL，需要非 root 用户运行（GitHub 托管 `ubuntu-latest` runner 满足；如迁移到容器化 runner 需注意）。
- 流水线中的镜像名固定为 `ghcr.io/jaycnyz/jay-{backend,frontend}`，仓库改名/转移后需同步修改 `deploy/docker-compose.deploy.yml`。
