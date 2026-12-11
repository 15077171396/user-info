# 第 12 章：前端工程化：Router、Pinia、Axios 与 UnoCSS

> 页面能显示，不代表前端工程已经搭好。这一章把 Vite、TypeScript、路由、状态管理、请求封装和样式工具串起来。零基础同学不用背完整 API，先看懂一次页面跳转和一次接口请求是怎样协作的。

## 本章学什么

- 理解 Vite 在开发时做什么，TypeScript 在编译时检查什么。
- 看懂 `frontend/src` 的目录分工，知道新代码应该放在哪里。
- 理解自动导入、Element Plus 按需组件和 UnoCSS 原子类。
- 掌握 Router 的路由守卫、动态加载和后台布局。
- 掌握 Axios 的 Token 请求头、统一响应和错误对象。
- 分清 Pinia 持久化与 `localStorage` 中的 Token。
- 看懂开发代理怎样把 `/api` 转发到 Spring Boot。

## 前置知识

会启动 Spring Boot 和 Vite，知道 JSON 长什么样，能看懂简单的 HTML 与 JavaScript。本章出现的 TypeScript 泛型可以先知其然，不必马上知其所以然。

项目根目录是 `user-info`，前端代码在 `frontend`。下面执行前端命令时，先进入这个目录：

```bash
cd frontend
npm install
npm run dev
```

`npm install` 负责按 `package.json` 安装依赖。`npm run dev` 会启动 Vite 开发服务器。仓库截图记录的是 Vue + TypeScript 模板的创建过程：

![使用 Vite 创建 Vue 与 TypeScript 前端项目](../assets/images/03-Vite创建项目.jpg)

图 12-1：Vite 创建项目时选择了 Vue、TypeScript，并自动安装依赖、启动开发服务器。当前仓库又加入了 Router、Pinia、Axios、UnoCSS 等配置。

## 场景问题

假设登录页、用户管理页、个人中心都自己写一套请求。每个页面都要判断 Token、拆响应、处理 401。开始还行，页面一多，就会出现“登录页记得带 Token，另一个页面忘了”的经典事故。

样式也容易失控。今天写一个 `margin-top: 16px`，明天复制一份；按钮颜色散落十几个文件，改一个主题像给全城换路灯。

所以本章的目标很明确：**重复能力收进工程配置，业务页面只关心自己的表单和按钮。**

## 方案与落地步骤

### 一、先认清 Vite 和 TypeScript 的分工

Vite 是前端开发服务器，也是生产构建工具。开发时，它把 `.vue`、TypeScript、样式和依赖整理成浏览器能执行的内容；构建时，再把代码压缩、拆包，输出静态文件。

TypeScript 不负责运行页面，它更像严格的校对员。变量类型写错、接口少传参数、对象里没有某个字段，它会在构建时提醒。

`frontend/package.json` 中的构建脚本是：

```json
{
  "scripts": {
    "dev": "vite",
    "build": "vue-tsc -b && vite build",
    "preview": "vite preview",
    "openapi:generate": "openapi-ts"
  }
}
```

这里有个关键细节：`build` 先执行 `vue-tsc -b`，通过后才执行 `vite build`。也就是说，**类型检查没过，正式包就不会生成**。不要只看 Vite 最后有没有输出 `dist`。

### 二、目录不是文件夹，是责任说明书

```text
frontend/src
├── api/          接口调用、Axios 封装、生成的 SDK
├── layouts/      登录页布局、后台整体布局
├── router/       路由表与导航守卫
├── stores/       Pinia 状态仓库
├── types/        自动导入生成的类型声明
├── utils/        Token 读写等工具
├── views/        页面组件
└── main.ts       应用入口
```

页面里不要顺手塞入“万能工具函数”。Token 读写属于 `utils`，请求规则属于 `api`，跨页面共享的登录态属于 `stores`。目录分清楚，排查问题时才知道该打开哪个文件。

### 三、自动导入不是魔法，是编译帮忙补代码

打开 `LoginView.vue`，你会看到 `ref`、`reactive`、`useRouter`、`ElMessage` 没有显式导入。这不是它们凭空出现，而是 `vite.config.ts` 中的两个插件在工作：

```ts
AutoImport({
  imports: ['vue', 'vue-router', 'pinia'],
  resolvers: [ElementPlusResolver()],
  dts: 'src/types/auto-imports.d.ts',
}),
Components({
  resolvers: [ElementPlusResolver()],
  dts: 'src/types/components.d.ts',
}),
```

`AutoImport` 处理 Vue、Router、Pinia 的 API，也处理 `ElMessage` 这类函数。`Components` 处理 `<el-form>`、`<el-input>` 这类标签。Element Plus 的解析器还让组件和 API 样式按需引入，不必把整个组件库全塞进页面。

两个 `.d.ts` 文件是生成给编辑器看的“成员名单”。**不要手改生成文件。** 如果自动导入突然失效，先重启 Vite，再检查配置和声明文件。开发服务器没热更新到，代码本身不一定有问题。

自动导入不等于禁止手动导入。某个 API 只使用一次，或者同学想明确看出依赖关系，显式导入反而更直观。`import type` 也仍然要写，因为类型只在编译时存在，不能指望值自动导入把接口类型一起变出来。遇到同名变量时，先检查是否与自动导入的 API 冲突，不要急着删配置。简言之：自动导入省的是重复劳动，不是阅读代码的责任。

### 四、UnoCSS 把样式写成短名字

当前页面中有这些类：

```html
<div class="flex min-h-screen bg-[#0b0f19] text-white">
  <h2 class="text-3xl font-bold tracking-tight text-white">欢迎回来</h2>
  <el-button class="mt-2 w-full" native-type="submit">登录</el-button>
</div>
```

`flex` 表示横向布局，`w-full` 表示占满宽度，`mt-2` 表示顶部间距，`text-white` 表示白色文字。方括号里的值，如 `bg-[#0b0f19]`，表示自定义颜色。

`main.ts` 中导入了 `virtual:uno.css`，`uno.config.ts` 使用 `presetWind3`。UnoCSS 会扫描代码里的类名，只生成实际用到的样式。你可以把它理解成“按点菜做菜”，不是把整本菜谱都端上桌。

优化版：颜色、圆角、阴影如果反复出现，建议整理成统一变量或项目约定。教程展示的原子类来自当前源码，不代表任意值越多越好。Element Plus 的暗色变量样式已经在 `main.ts` 中单独导入，路由切换暗色主题时不要漏掉它。

### 五、Router 管页面地图，也管入场资格

`router/index.ts` 中，`/login`、`/register` 是公开页面；首页、个人中心、用户管理放在 `AdminLayout` 下面。页面组件使用箭头函数动态导入：

```ts
{
  path: 'system/user',
  name: 'system-user',
  component: () => import('../views/system/UserView.vue'),
  meta: { title: '用户管理', breadcrumb: ['系统管理', '用户管理'], requiresAdmin: true },
}
```

动态导入等于“走到这条街再打开这家店”，不必一开始加载全部页面。

路由守卫做两件事：

1）访问非公开页面时，没有 Token 就跳登录页，并通过 `redirect` 记录原地址。
2）访问 `requiresAdmin` 页面时，当前用户不是管理员，就返回首页。

`afterEach` 还会根据 `meta.dark` 切换根元素的暗色类。登录页和后台页的主题因此不同。

**路由守卫只是前端体验，不是安全边界。** 真正的权限校验必须由后端完成。本项目用户管理 Controller 使用 `@SaCheckRole("admin")`，不能因为前端藏了菜单就认为安全。

### 六、Axios 把请求规则收进一个入口

`api/http.ts` 创建的 Axios 实例默认配置是：

```ts
const instance: AxiosInstance = axios.create({
  baseURL: '/api',
  timeout: 10000,
})
```

请求拦截器从 `auth-token.ts` 读取 Token，并以 `satoken` 为请求头名：

```ts
const token = getToken()
if (token) {
  config.headers.set(TOKEN_KEY, token)
}
```

后端统一响应的形状是：

```ts
export interface ApiResult<T = unknown> {
  code: number
  message: string
  data: T
}
```

响应拦截器先检查 `code` 是否为 `200`。不是 `200`，即使 HTTP 状态是 200，也包装成 `ApiError` 并拒绝请求。校验通过后，`request` 再取出 `response.data.data`。于是页面拿到的是业务数据，不用每次拆三层包装。

`ApiError` 同时保存 `message`、HTTP `status` 和业务 `code`。调用方因此能分清“没登录”“权限不足”和普通业务失败。

遇到 HTTP 401 时，当前实现会清除本地 Token，并调用 `main.ts` 注入的统一处理器。HTTP 403 不会自动退出登录，因为“已经登录但权限不够”和“登录过期”不是一回事。

### 七、Pinia 保存共享状态，但 Token 另有住处

`stores/user.ts` 用 Setup Store 保存 Token、用户信息，以及 `nickname`、`isAdmin` 等计算属性。登录成功后保存 Token 和用户信息；退出时无论后端接口是否成功，都会清理本地状态。

容易看错的是持久化配置：

```ts
{
  persist: {
    key: 'user-info-store',
    pick: ['user'],
  },
}
```

它只把 `user` 写入 `user-info-store`，**没有把 `token` 放进 Pinia 持久化数据**。Token 由 `saveToken` 单独写入 `localStorage` 的 `satoken` 键。刷新页面时，Pinia 先通过 `getToken()` 恢复 Token。

优化版：用户信息只是缓存，不能当成永久真相。进入后台布局后，当前代码会调用 `/api/auth/me` 重新拉取用户信息。若 Token 已失效，401 处理器会清理状态并回登录页。

安全建议：当前方案使用 `localStorage`，任何同源脚本都可能读取它。正式项目应评估 XSS 防护、短期 Token、HttpOnly Cookie 等方案。这是建议实现，不是当前仓库已经具备的能力，也不能只改前端就完成迁移。

### 八、开发代理让前后端像在同一个地址上班

浏览器请求 `/api/auth/login` 时，Vite 根据配置把请求转发到 `http://localhost:8080`：

```ts
server: {
  proxy: {
    '/api': { target: 'http://localhost:8080', changeOrigin: true },
    '/files': { target: 'http://localhost:8080', changeOrigin: true },
  },
},
```

开发时页面看起来只访问 Vite，实际由它把请求转给后端。这样可以少处理一套本地跨域配置。

`api/index.ts` 让生成 SDK 复用这个 Axios 实例，并把 SDK 的 `baseURL` 设为 `window.location.origin`。为什么不是 `/api`？因为 SDK 生成的 URL 已经包含 `/api`，再叠加一次可能变成 `/api/api/auth/login`。

`openapi-ts.config.ts` 则负责读取 `http://localhost:8080/v3/api-docs`，输出到 `src/api/generated`。后端必须先启动，生成器才能读到最新接口。

优化版：生产环境由 Nginx 转发 `/api` 和 `/files`。`createWebHistory` 还需要配置“找不到静态文件时回退到 `index.html`”，否则刷新 `/profile` 可能得到 404。当前 Vite 配置只解决开发环境，不包含生产 Nginx 规则。

### 九、按顺序验收，不要跳步

1）启动后端，确认 `8080` 可访问。
2）进入 `frontend`，执行 `npm run dev`。
3）浏览器打开终端显示的本地地址，检查页面和控制台。
4）执行 `npm run build`，确认类型检查与生产构建通过。
5）接口有变化时，先重启后端，再执行 `npm run openapi:generate`。
6）检查生成目录的 diff，再联调业务。

看到构建成功只说明代码能打包，不代表数据库、Redis、邮件和真实登录流程都已经通过。

## 原理解析

一次登录请求的路线可以画成：

```text
LoginView.vue
  → useUserStore().login()
  → api/auth.ts 中的 SDK 函数
  → api/index.ts 桥接的 Axios 实例
  → Vite 开发代理
  → Spring Boot /api/auth/login
  → 统一响应拦截器
  → Pinia 与 localStorage
  → Router 跳转
```

每一层只负责一件事。页面不直接操作 Token，请求层不直接 import Router，状态层不关心按钮长什么样。这样拆分后，改请求头不用翻遍所有页面，改登录跳转也不用动后端。

开发与生产也要分清：

| 阶段 | 谁提供页面 | 谁转发 `/api` |
|---|---|---|
| 本地开发 | Vite | Vite 代理 |
| 生产环境 | Nginx 或静态服务器 | 部署配置中的反向代理 |

## AI提示词

```markdown
你是一位熟悉 Vue 3、Vite、TypeScript、Vue Router、Pinia、Axios、UnoCSS 和 Spring Boot 的工程师。
请只阅读并讲解 E:\wxl-project\user-info 当前仓库，不要修改应用代码。

要求：
1. 核对 frontend/package.json、vite.config.ts、openapi-ts.config.ts、main.ts。
2. 讲解 router/index.ts 的动态路由、公开页面、管理员守卫和暗色主题。
3. 讲解 api/http.ts 的请求头、统一响应、ApiError、401 处理，以及 api/index.ts 如何桥接生成 SDK。
4. 讲解 stores/user.ts 的持久化范围，明确区分 user-info-store 与 localStorage 的 satoken。
5. 解释自动导入、Element Plus 按需引入、UnoCSS 和开发代理。
6. 所有优化建议单独标注“优化版/建议实现”，不得冒充当前实现。
7. 输出适合零基础同学的排查顺序，不要声称未经执行验证的测试已经通过。
```

让 AI 画架构图之前，先让它指出每个结论来自哪个文件。它很会整理，但也可能把“常见做法”说成“你的项目已经这样做”。

## 常见报错与解决方案

| 现象 | 常见原因 | 解决办法 |
|---|---|---|
| `ref is not defined` | 自动导入未生效或声明未加载 | 重启 Vite，检查插件配置 |
| `Failed to resolve component: ElForm` | 组件自动导入失效 | 检查 Components 解析器与声明文件 |
| UnoCSS 类名没效果 | 漏导入 `virtual:uno.css` 或类名未生成 | 检查 `main.ts`，重启开发服务器 |
| `npm run build` 报类型错误 | 字段、参数或类型不匹配 | 先修类型，再继续构建 |
| 请求变成 `/api/api/...` | Axios 与 SDK 前缀叠加 | 检查 `baseURL` 两层配置 |
| 代理连接失败 | 后端没启动或端口不是 8080 | 先确认后端，再检查代理 |
| 页面能开，接口提示跨域 | 请求绕过了代理 | 检查实际请求地址是否同源 |
| 刷新 `/profile` 出现 404 | History 路由缺少回退规则 | 在生产服务器配置 `index.html` 回退 |
| `getActivePinia` 报错 | 在 Pinia 安装前使用 Store | 检查 `main.ts` 的安装顺序 |

## 学习技巧

给自己画两条线：一条是“文件职责线”，从页面画到 API、Store、Router；另一条是“请求路线线”，从浏览器画到 Vite、后端、响应拦截器。以后报错，先定位它在哪条线的哪一层。

看配置时只问三个问题：这个插件帮谁少写代码？生成了什么文件？什么时候需要重新生成？把这三个问题答出来，自动导入就不再神秘。

## 反问与自测

- Vite 和 TypeScript 各自负责什么？
- 为什么 `build` 脚本先运行 `vue-tsc`？
- Token 到底存在哪个键里？Pinia 又持久化了什么？
- 为什么 SDK 的 `baseURL` 不能再写一次 `/api`？
- 路由守卫为什么不能代替后端权限校验？

自测标准：能不看源码说出一次登录请求经过哪些层；能解释 `user-info-store` 与 `satoken` 的区别；能处理一个自动导入失效问题，并知道先重启、再查配置。

## 扩展任务

1）优化版：把反复出现的颜色整理成项目设计约定，并记录在代码规范中。
2）建议实现：为生产 Nginx 写一份 `/api`、`/files` 代理和 History 回退配置。
3）优化版：设计一个异步路由守卫，在管理员信息尚未恢复时先请求 `/me`，再决定是否放行。
4）画一张当前请求链与生产请求链的对照图，标出每一层的部署位置。

## 本节小结

- Vite 负责开发与构建，TypeScript 负责提前发现类型问题。
- 自动导入和按需组件减少重复代码，但生成声明不能手改。
- UnoCSS 用原子类拼样式，项目仍需要统一的设计约定。
- Router 管理页面与前端导航规则，真正的权限判断在后端。
- Axios 统一携带 `satoken`、拆响应、抛 `ApiError`，401 有全局处理。
- Pinia 只持久化 `user`，Token 单独保存在 `localStorage`。
- 开发代理把 `/api` 和 `/files` 转发到 8080，生产环境要另配。

## 下一章预告

下一章我们把这些能力用在真实页面上：注册表单怎样校验，验证码倒计时怎样防止乱点，登录成功后怎样恢复地址，以及 401、403 怎样区分处理。
