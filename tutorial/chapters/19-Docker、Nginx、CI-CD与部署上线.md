# 第 19 章：Docker、Nginx、CI/CD 与部署上线

到这一章，项目要离开“我这台电脑能跑”的舒适区。部署像把一家小店从家里厨房搬进商场：东西还是那些东西，但电力、网络、钥匙、库存和消防都得重新安排。

**重要说明：本章全部部署内容都是建议实现。** 当前仓库没有 SQL、Dockerfile、Compose、Nginx 或 GitHub Actions。下面的文件与命令用于建立目标方案，不能当成已经上线的证明。

## 本章学什么

- 用 Docker 统一 Java、Node、MySQL 和 Redis 的运行环境。
- 用 Compose 编排后端、前端和依赖服务。
- 用环境变量管理配置，避免把密钥写进镜像。
- 用 Nginx 提供 HTTPS、反向代理和真实客户端 IP。
- 用数据卷和备份保护数据库与头像。
- 用 GitHub Actions 完成测试、构建镜像和受控发布。

## 前置知识

大家需要知道端口、环境变量、数据卷和 SSH 的基本概念。没买云服务器也没关系，可以先把方案读懂，再在测试环境练习。

先理解三个词：

| 名词 | 人话解释 | 生活类比 |
|---|---|---|
| 镜像 | 打包好的运行环境 | 装修完、设备齐全的店铺 |
| 容器 | 镜像运行起来的实例 | 今天开始营业的那家店 |
| 数据卷 | 容器删除后仍保留的数据位置 | 店铺搬走，仓库里的货还在 |

## 场景问题

为什么后端在同学电脑上正常，到了服务器就连不上数据库？为什么前端刷新页面正常，直接访问 `/system/user` 却 404？为什么证书明明装了，接口还是走 HTTP？

这些问题的共同点是：部署不是把 jar 包传上去就结束。请求怎么进来、配置从哪里读、数据存在哪里、失败怎么回滚，都必须提前设计。

当前仓库只有本地开发配置，`application.yaml` 的数据库 URL 也固定指向 localhost。直接复制到服务器通常不会工作。因此先补基础设施，再谈上线。

## 方案与步骤

### 先看目标拓扑

下图是**建议实现**的生产拓扑，不是当前仓库已经完成部署的截图。浏览器通过 HTTPS 访问 Nginx，Nginx 提供前端页面并转发 API；后端连接 MySQL、Redis，头像保存在数据卷或对象存储中。

![建议生产部署拓扑：HTTPS、Nginx、Spring Boot、MySQL、Redis 与头像存储](../assets/diagrams/deploy.svg)

### 第一步：准备后端镜像

在 `backend/Dockerfile` 中建议使用多阶段构建：第一阶段编译 jar，第二阶段只保留运行环境。这样镜像更小，也不会把 Maven 和源码一起带上生产。

```dockerfile
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build
COPY pom.xml .
RUN mvn -B dependency:go-offline
COPY src ./src
RUN mvn -B clean package -DskipTests

FROM eclipse-temurin:21-jre-jammy
WORKDIR /app
RUN apt-get update \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/* \
    && groupadd --system app \
    && useradd --system --gid app app \
    && mkdir -p /app/uploads/avatar \
    && chown -R app:app /app
COPY --from=build /build/target/*.jar /app/app.jar
USER app
EXPOSE 8080
HEALTHCHECK --interval=30s --timeout=3s --start-period=30s \
    CMD curl -fsS http://127.0.0.1:8080/health || exit 1
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
```

这里跳过测试，是因为镜像构建阶段不应重复跑完整测试；CI 必须先用同一份源码完成测试。正式项目也可以拆成独立测试阶段，但不要构建一次、测试另一份代码。

当前 `/health` 只是静态存活检查。接入 Actuator 后，应把容器健康检查和业务就绪检查区分开。

### 第二步：准备前端镜像

前端 `npm run build` 会生成 `dist`。建议用 Nginx 静态镜像提供这些文件，SPA 刷新路由仍由 Nginx 回退到 `index.html`。

```dockerfile
FROM node:24-alpine AS build
WORKDIR /app
COPY package.json package-lock.json ./
RUN npm ci
COPY . .
RUN npm run build

FROM nginx:1.29-alpine
COPY --from=build /app/dist /usr/share/nginx/html
EXPOSE 80
```

`npm ci` 要求锁文件与依赖一致。镜像标签建议固定明确版本，并在 CI 中定期更新，不要长期追逐 `latest`。

### 第三步：编写 Compose

建议新增 `deploy/compose.yaml`。它编排 MySQL、Redis、后端、前端静态服务和最外层 Nginx。MySQL、Redis 不映射公网端口，只允许同一 Docker 网络中的服务访问。

```yaml
name: user-info

services:
  mysql:
    image: mysql:8.4
    restart: unless-stopped
    env_file: ./mysql.env
    environment:
      MYSQL_DATABASE: user_info
    volumes:
      - mysql-data:/var/lib/mysql
    healthcheck:
      test: ["CMD-SHELL", "mysqladmin ping -h 127.0.0.1 -uroot -p\"$$MYSQL_ROOT_PASSWORD\" --silent"]
      interval: 10s
      timeout: 5s
      retries: 20

  redis:
    image: redis:7-alpine
    restart: unless-stopped
    env_file: ./redis.env
    command: ["sh", "-c", "exec redis-server --appendonly yes --requirepass \"$$REDIS_PASSWORD\""]
    volumes:
      - redis-data:/data
    healthcheck:
      test: ["CMD-SHELL", "redis-cli -a \"$$REDIS_PASSWORD\" ping | grep -q PONG"]
      interval: 10s
      timeout: 5s
      retries: 20

  backend:
    image: ${BACKEND_IMAGE:-user-info/backend:local}
    build: ./backend
    restart: unless-stopped
    env_file: ./backend.env
    environment:
      SPRING_DATASOURCE_URL: jdbc:mysql://mysql:3306/user_info?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai&sslMode=DISABLED&allowPublicKeyRetrieval=true
      SPRING_DATA_REDIS_HOST: redis
      SPRING_DATA_REDIS_PORT: 6379
      APP_UPLOAD_AVATAR_DIR: /app/uploads/avatar
    depends_on:
      mysql:
        condition: service_healthy
      redis:
        condition: service_healthy
    volumes:
      - avatar-data:/app/uploads/avatar
    expose:
      - "8080"

  frontend:
    image: ${FRONTEND_IMAGE:-user-info/frontend:local}
    build: ./frontend
    restart: unless-stopped
    expose:
      - "80"

  edge:
    image: nginx:1.29-alpine
    restart: unless-stopped
    ports:
      - "80:80"
      - "443:443"
    volumes:
      - ./nginx.conf:/etc/nginx/conf.d/default.conf:ro
      - ./certs:/etc/letsencrypt:ro
      - ./certbot:/var/www/certbot:ro
    depends_on:
      - backend
      - frontend

volumes:
  mysql-data:
  redis-data:
  avatar-data:
```

Compose 中双美元符号 `$$` 表示把变量留给容器，不让 Compose 提前替换。`depends_on: service_healthy` 比只写服务名更可靠，但它只保证数据库进程健康，不保证业务表已经建好。

### 第四步：管理环境变量

建议在服务器准备三份不进 Git 的文件：

| 文件 | 内容 |
|---|---|
| `mysql.env` | MySQL 用户、口令、root 口令 |
| `redis.env` | Redis 口令 |
| `backend.env` | 数据库账号口令、Redis 口令、邮箱配置 |

数据库应用账号只授予 `user_info` 库的必要权限，不给全局管理权限。密码用密钥管理器或 `openssl rand -base64 32` 生成，不要复用开发环境口令。

建议把这些规则加入 `.gitignore`：

```text
.env
*.env
deploy/certs/
backups/
uploads/
```

当前项目通过 `spring.config.import` 加载本地私有 YAML。容器部署建议统一改成环境变量或挂载只读密钥文件，不要把 `application-local.yaml` 打进镜像。还要确保生产邮箱配置缺失时立即报错，不能继续把验证码打印到日志。

### 第五步：配置 Nginx、HTTPS 和真实 IP

建议把下面配置保存为 `deploy/nginx.conf`。域名 `user.example.com` 是示例，部署时替换为自己的真实域名；证书路径也必须与服务器上实际签发的文件一致。

```nginx
limit_req_zone $binary_remote_addr zone=auth_limit:10m rate=10r/m;

server {
    listen 80;
    server_name user.example.com;

    location /.well-known/acme-challenge/ {
        root /var/www/certbot;
    }
    location / {
        return 301 https://$host$request_uri;
    }
}

server {
    listen 443 ssl;
    http2 on;
    server_name user.example.com;

    ssl_certificate     /etc/letsencrypt/live/user.example.com/fullchain.pem;
    ssl_certificate_key /etc/letsencrypt/live/user.example.com/privkey.pem;
    ssl_protocols TLSv1.2 TLSv1.3;
    ssl_session_cache shared:SSL:10m;
    ssl_session_tickets off;

    client_max_body_size 3m;

    add_header X-Content-Type-Options nosniff always;
    add_header Referrer-Policy strict-origin-when-cross-origin always;

    location /api/auth/ {
        limit_req zone=auth_limit burst=10 nodelay;
        proxy_pass http://backend:8080;
        include /etc/nginx/proxy_params;
        proxy_set_header X-Real-IP $remote_addr;
        proxy_set_header X-Forwarded-For $remote_addr;
        proxy_set_header X-Forwarded-Proto $scheme;
    }

    location /api/ {
        proxy_pass http://backend:8080;
        include /etc/nginx/proxy_params;
        proxy_set_header X-Real-IP $remote_addr;
        proxy_set_header X-Forwarded-For $remote_addr;
        proxy_set_header X-Forwarded-Proto $scheme;
    }

    location /files/ {
        proxy_pass http://backend:8080;
        include /etc/nginx/proxy_params;
        proxy_set_header X-Real-IP $remote_addr;
        proxy_set_header X-Forwarded-For $remote_addr;
        proxy_set_header X-Forwarded-Proto $scheme;
    }

    location / {
        proxy_pass http://frontend:80;
        include /etc/nginx/proxy_params;
        proxy_set_header X-Real-IP $remote_addr;
        proxy_set_header X-Forwarded-For $remote_addr;
        proxy_set_header X-Forwarded-Proto $scheme;
    }
}
```

`proxy_pass http://backend:8080` 后面不加斜杠，原请求中的 `/api` 会保留，正好匹配后端 Controller 路径。`client_max_body_size 3m` 与后端请求上限一致；上传仍受后端 2MB 单文件限制。

这里用 `$remote_addr` 覆盖转发头，是因为当前假定 Nginx 就是直接面对客户端的可信边缘。如果前面还有 CDN，应先配置 `set_real_ip_from`，只信任 CDN 网段，再使用 `real_ip_header` 和 `real_ip_recursive`。不要图方便信任所有地址，否则第 18 章的真实 IP 防护会被绕过。

HTTPS 建议用 Let's Encrypt 申请并自动续期。证书签发后先验证 HTTP 跳转、接口和 WebSocket 需求，再开启 HSTS。HSTS 会让浏览器强制使用 HTTPS，配错域名或子域名时，修复成本会变高。

### 第六步：初始化数据库与数据卷

当前仓库没有 SQL，这是上线的硬阻塞。必须先整理并验证表结构、索引、初始管理员和安全迁移脚本，再部署空数据库。**建议实现** Flyway 或 Liquibase，让测试、开发和生产使用同一套迁移。

迁移文件要向前兼容：先加字段，再发布代码，最后清理旧字段。不要直接修改已执行过的迁移。数据库变更和镜像发布一样，需要备份与回滚方案。

三个数据卷分别保存：

- `mysql-data`：业务数据。
- `redis-data`：Redis AOF 等持久化数据；Redis 不是业务数据库，登录态丢失会影响体验。
- `avatar-data`：后端写入的头像文件。

千万不要把 `docker compose down -v` 当普通关机命令。它会删除命名卷，数据库和头像可能一起消失。

### 第七步：备份与恢复演练

备份不是“命令敲过”，而是“真的能恢复”。建议每天自动备份，保留多份并异地存储。下面是 Linux 服务器上的建议命令：

```bash
mkdir -p backups

docker compose -f deploy/compose.yaml exec -T mysql \
  sh -c 'exec mysqldump --single-transaction --quick --no-tablespaces \
    -u"$MYSQL_USER" -p"$MYSQL_PASSWORD" "$MYSQL_DATABASE"' \
  > "backups/user_info-$(date +%F-%H%M).sql"

docker compose -f deploy/compose.yaml run --rm --no-deps -T \
  -v avatar-data:/data:ro backend \
  sh -c 'tar -C /app/uploads -czf - avatar' \
  > "backups/avatar-$(date +%F-%H%M).tar.gz"
```

恢复演练应在隔离环境进行：导入 SQL、恢复头像、启动对应版本后端，再验证登录和用户列表。给备份文件做校验和，设置访问权限和保留周期。备份文件本身也可能包含敏感数据，不能公开存放。

### 第八步：用 GitHub Actions 建立 CI/CD

建议新增 `.github/workflows/release.yml`。下面流程会在 PR 和主分支执行测试、构建镜像；手动触发时，把同一批镜像发布到服务器。

```yaml
name: test-build-release

on:
  pull_request:
  push:
    branches: [main]
  workflow_dispatch:
    inputs:
      image_tag:
        description: 要发布的 Git SHA 或镜像标签
        required: true

permissions:
  contents: read

env:
  REGISTRY: ghcr.io

jobs:
  verify:
    runs-on: ubuntu-latest
    services:
      mysql:
        image: mysql:8.4
        env:
          MYSQL_DATABASE: user_info
          MYSQL_ALLOW_EMPTY_PASSWORD: "yes"
        ports: ["3306:3306"]
        options: >-
          --health-cmd="mysqladmin ping -h 127.0.0.1 --silent"
          --health-interval=10s --health-timeout=5s --health-retries=20
      redis:
        image: redis:7-alpine
        ports: ["6379:6379"]
    steps:
      - uses: actions/checkout@v4
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: "21"
          cache: maven
      - name: 后端测试与打包
        working-directory: backend
        env:
          SPRING_DATASOURCE_URL: jdbc:mysql://127.0.0.1:3306/user_info?allowPublicKeyRetrieval=true&sslMode=DISABLED
          DB_USERNAME: root
          DB_PASSWORD: ""
          SPRING_DATA_REDIS_HOST: 127.0.0.1
        run: mvn -B verify
      - uses: actions/setup-node@v4
        with:
          node-version: "24"
          cache: npm
          cache-dependency-path: frontend/package-lock.json
      - name: 前端类型检查与构建
        working-directory: frontend
        run: |
          npm ci
          npm run build
      - name: 前端单元测试
        working-directory: frontend
        run: npm test

  images:
    if: github.event_name == 'workflow_dispatch' || github.ref == 'refs/heads/main'
    needs: verify
    runs-on: ubuntu-latest
    permissions:
      contents: read
      packages: write
    outputs:
      image_prefix: ${{ steps.names.outputs.prefix }}
      image_tag: ${{ steps.names.outputs.tag }}
    steps:
      - uses: actions/checkout@v4
      - name: 生成小写镜像名与发布标签
        id: names
        run: |
          echo "prefix=ghcr.io/${GITHUB_REPOSITORY,,}" >> "$GITHUB_OUTPUT"
          echo "tag=${{ inputs.image_tag || github.sha }}" >> "$GITHUB_OUTPUT"
      - uses: docker/login-action@v3
        with:
          registry: ${{ env.REGISTRY }}
          username: ${{ github.actor }}
          password: ${{ secrets.GITHUB_TOKEN }}
      - uses: docker/setup-buildx-action@v3
      - uses: docker/build-push-action@v6
        with:
          context: ./backend
          push: true
          tags: ${{ steps.names.outputs.prefix }}/backend:${{ steps.names.outputs.tag }}
      - uses: docker/build-push-action@v6
        with:
          context: ./frontend
          push: true
          tags: ${{ steps.names.outputs.prefix }}/frontend:${{ steps.names.outputs.tag }}

  deploy:
    if: github.event_name == 'workflow_dispatch'
    needs: images
    runs-on: ubuntu-latest
    environment: production
    steps:
      - name: 配置 SSH
        env:
          SSH_PRIVATE_KEY: ${{ secrets.SSH_PRIVATE_KEY }}
          SSH_KNOWN_HOSTS: ${{ secrets.SSH_KNOWN_HOSTS }}
        run: |
          mkdir -p ~/.ssh
          printf '%s' "$SSH_PRIVATE_KEY" > ~/.ssh/id_ed25519
          printf '%s' "$SSH_KNOWN_HOSTS" > ~/.ssh/known_hosts
          chmod 600 ~/.ssh/id_ed25519
      - name: 发布固定镜像标签
        env:
          DEPLOY_HOST: ${{ secrets.DEPLOY_HOST }}
          DEPLOY_USER: ${{ secrets.DEPLOY_USER }}
          IMAGE_PREFIX: ${{ needs.images.outputs.image_prefix }}
          IMAGE_TAG: ${{ needs.images.outputs.image_tag }}
        run: |
          ssh "$DEPLOY_USER@$DEPLOY_HOST" "mkdir -p /opt/user-info/deploy"
          scp deploy/compose.yaml deploy/nginx.conf "$DEPLOY_USER@$DEPLOY_HOST:/opt/user-info/deploy/"
          ssh "$DEPLOY_USER@$DEPLOY_HOST" \
            "cd /opt/user-info && printf 'BACKEND_IMAGE=%s/backend:%s\nFRONTEND_IMAGE=%s/frontend:%s\n' \
             '$IMAGE_PREFIX' '$IMAGE_TAG' '$IMAGE_PREFIX' '$IMAGE_TAG' > deploy/release.env && \
             docker compose --env-file deploy/release.env -f deploy/compose.yaml pull backend frontend && \
             docker compose --env-file deploy/release.env -f deploy/compose.yaml up -d && \
             docker compose --env-file deploy/release.env -f deploy/compose.yaml ps"
```

这个流程默认同学们已经补上第 17 章的测试。当前直接运行 `npm test` 会失败，因为前端还没有测试脚本；这正是需要先完成的工作，不是把步骤删掉。

CI 使用临时数据库和空密码，只适用于隔离测试环境。生产密钥放在 GitHub Environment Secrets 或服务器密钥管理服务中。`SSH_KNOWN_HOSTS` 要来自可信渠道，不要在流程里随便信任扫描到的公钥。

数据库迁移应作为独立的一次性任务执行，不能在每个后端实例启动时同时跑。回滚时先恢复上一个镜像标签；数据库结构必须保持向后兼容，否则旧代码可能无法运行。

### 上线检查清单

- SQL 迁移、索引和初始管理员已在测试库验证。
- 默认口令已移除，邮件未配置不再打印验证码。
- MySQL、Redis 不暴露公网，应用账号权限最小。
- 环境变量和证书不进 Git，镜像中不含私有 YAML。
- HTTPS、证书续期、Nginx 真实 IP 和上传大小已实测。
- 数据库与头像备份成功，并在隔离环境恢复过。
- 健康检查能区分存活与就绪，日志和告警可查。
- 同一镜像标签在测试环境验证后，再发布生产。
- 准备上一个版本标签和数据库回滚方案。
- 上线后验证注册、登录、用户管理、上传和退出登录。

## 原理解析

Docker 解决的是“环境不一致”，Compose 解决的是“多个服务如何一起启动和通信”，Nginx 解决的是“公网流量如何安全进入”，CI/CD 解决的是“每次发布能否重复、可控、可追踪”。

环境变量像餐厅的当日营业配置：店还是那家店，但密码、地址和库存每天可以换。数据卷像仓库，容器重建不会把货带走。健康检查像开店前的电力和燃气检查，不能只看门有没有打开。

CD 的核心不是“自动登录服务器执行命令”，而是**构建一次，提升同一个制品**。测试通过的镜像标签或摘要，应该原样进入生产。回滚也应该切回已知标签，而不是现场重新编译一份碰碰运气。

## AI 提示词（适用时）

```markdown
你是一位负责容器化与发布的上线工程师。

请为当前 Spring Boot 4 + Vue 3 用户管理仓库设计部署方案，
但不要直接修改应用代码。先阅读 pom.xml、package.json、
application.yaml 和现有启动方式，再完成：
1. 后端与前端多阶段 Dockerfile。
2. Compose 编排 MySQL、Redis、backend、frontend、edge Nginx。
3. 环境变量、最小权限、数据卷和备份恢复命令。
4. Nginx HTTPS、/api 与 /files 代理、SPA 回退、真实 IP。
5. GitHub Actions 测试、镜像构建、手动审批发布和回滚。
6. 上线检查清单与故障排查表。

约束：
- 明确当前仓库缺少 SQL、Docker、Nginx、CI，所有新增内容标为建议实现。
- 不在示例中写真实密码、授权码或私钥。
- 数据库迁移作为独立任务，不随每个实例重复执行。
- 镜像发布使用固定标签，记录可回滚版本。
- 说明哪些命令尚未在真实服务器验证。
```

## 常见报错与解决方案

| 现象 | 原因 | 解决方式 |
|---|---|---|
| 后端连接 localhost 失败 | 容器里的 localhost 是容器自己 | 改用 Compose 服务名 `mysql`、`redis` |
| 依赖启动顺序报错 | 只依赖进程启动，未等待就绪 | 配置 healthcheck 和 `service_healthy` |
| 后端启动后提示表不存在 | 当前没有 SQL 迁移 | 先补齐迁移，再执行独立初始化任务 |
| Nginx 返回 502 | 上游服务名、端口或健康状态不对 | 检查 `docker compose ps` 和后端日志 |
| 前端刷新子路由 404 | 静态服务器没有 SPA 回退 | 配置 `try_files $uri $uri/ /index.html` |
| 上传返回 413 | Nginx 请求体上限太小 | 对齐 Nginx 3MB 与后端 multipart 限制 |
| HTTPS 仍跳回 HTTP | 后端生成错误地址或代理协议头丢失 | 设置 `X-Forwarded-Proto https` |
| 证书续期失败 | 80 端口或 ACME 目录未映射 | 检查挑战路径、防火墙和续期任务 |
| 发布后数据消失 | 使用匿名卷或误执行 `down -v` | 使用命名卷并演练备份恢复 |
| Actions 推镜像失败 | 缺少 packages 权限或仓库名大小写不符 | 检查权限，镜像名统一小写 |
| SSH 发布失败 | 密钥权限或 known_hosts 不匹配 | 使用专用部署账号和可信主机指纹 |

## 学习技巧

- 本地先运行 `docker compose config --quiet` 检查语法，不要公开粘贴含密钥的完整配置输出。
- 一次只引入一个组件，先 MySQL，再 Redis，再后端，最后前端和 Nginx。
- 所有端口都写清用途，能不用公网端口就不用。
- 备份后必须做恢复演练，没恢复过的备份只能算心理安慰。
- 每次发布记录源码 SHA、镜像标签、迁移版本和操作人。

## 反问与自测

1）为什么容器里不能继续用 localhost 连接数据库？
2）`depends_on` 和 `service_healthy` 有什么区别？
3）为什么 `/api` 反向代理时 `proxy_pass` 路径不能随手加斜杠？
4）为什么 Nginx 不应原样信任客户端的 `X-Forwarded-For`？
5）镜像、容器和数据卷分别会在什么时候删除？
6） CI 通过为什么还不代表生产已经就绪？

学习成果自检：能画出请求从浏览器到 Nginx、后端、MySQL 的路径；能说出三个数据卷的作用；能解释镜像标签回滚；能列出当前仓库上线前最硬的三个缺口：SQL、测试、部署与监控。

## 扩展任务

- 在测试服务器跑通 Compose，并记录首次启动与重启恢复结果。
- 增加 Flyway 迁移和最小权限数据库账号。
- 用 Let's Encrypt 配置真实域名 HTTPS 和自动续期。
- 加一台备份机或对象存储，自动加密上传数据库与头像备份。
- 为 GitHub Actions 配置生产环境保护和手动审批。
- 增加蓝绿或滚动发布，发布失败自动切回上一镜像标签。

## 本节小结

- 当前仓库没有容器、Nginx、SQL 和 CI，本章全部是建议实现。
- Docker 统一环境，Compose 管理服务，环境变量管理配置，数据卷保护数据。
- Nginx 负责 HTTPS、静态页面、反向代理和可信真实 IP。
- 数据库迁移、备份恢复和固定镜像标签是上线底线。
- CI/CD 的价值是重复、可控、可追踪，不是单纯自动执行命令。

## 下一章预告

最后一章不再继续堆功能。我们会诚实复盘需求与实现的差异，整理真正能讲的亮点和短板，规划扩展路线，并练习简历写法与高频面试题。项目做完不是终点，能讲清楚为什么这样做，才算真的学会。
