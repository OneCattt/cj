# CJ CMS 1.0

外贸独立站建站平台单仓库（Q45–Q52）。

## 仓库结构

- `backend/`：Java 21 LTS + Spring Boot 3.5 + MyBatis-Plus + MySQL 8.4 + Flyway（Redis 按 [ADR-0008](docs/adr/0008-optional-redis-and-caddy-static-hosting.md) 调整为可选组件）
- `apps/admin/`：平台管理后台（Vite + React + TypeScript + Tailwind CSS，部署时由 Caddy 统一托管静态产物）
- `apps/workspace/`：客户工作台与设计器（Vite + React + TypeScript + Tailwind CSS，部署时由 Caddy 统一托管静态产物）
- `apps/website/`：访客站渲染服务（Next.js + React + TypeScript）
- `packages/shared/`：前端共享类型与请求工具（`@cj/shared`）
- `deploy/`：Docker Compose（默认 4 常驻服务：`mysql`、`backend`、`website`、`caddy`）与 Caddy 部署配置

## 本地开发与验证

### 后端测试

```bash
cd backend
mvn test -DskipTests=false -Dmaven.test.skip=false
```

### 前端安装与构建

```bash
pnpm install
pnpm build:all
```

### Docker Compose 启动

```bash
# 本地开发构建启动
cp deploy/.env.example deploy/.env
docker compose -f deploy/docker-compose.yml --env-file deploy/.env up -d --build

# 目标服务器（2 vCPU / 8 GB）拉取预构建镜像启动（严禁在目标机编译，见 Issue #74）
IMAGE_TAG=sha-<commit> docker compose -f deploy/docker-compose.prod.yml --env-file deploy/.env pull
IMAGE_TAG=sha-<commit> docker compose -f deploy/docker-compose.prod.yml --env-file deploy/.env up -d
```

默认本地端口（可在 `deploy/.env` 中切换为 `CADDYFILE_PATH=./Caddyfile.https` 并配置受控域名与 `*.preview.<domain>` 泛解析，由 Caddy 结合 `/api/public/tls/verify` 自动按需签发子域名 HTTPS 证书）：
- 平台管理后台：`http://localhost:8081`（默认管理员 `admin` / `Admin@123456`）
- 客户工作台：`http://localhost:8082`
- 访客站：`http://localhost:8083`（按请求 `Host` / `X-Forwarded-Host` 解析测试子域名）
