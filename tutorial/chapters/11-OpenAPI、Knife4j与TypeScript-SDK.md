# 第 11 章：OpenAPI、Knife4j 与 TypeScript SDK

> 后端接口写好了，前端还在靠聊天记录猜字段？这一章把接口文档、类型生成和请求复用串成一条流水线。零基础同学也能看懂，重点不是背名词，而是知道以后字段变了该改哪里。

## 本章学什么

- 分清 OpenAPI、Knife4j、Hey API 各自负责什么。
- 看懂后端如何暴露 `/v3/api-docs`，前端如何生成 SDK。
- 让生成的 SDK 复用 Axios，继续携带 `satoken`、处理统一响应。
- 解决头像上传最经典的 `multipart/form-data` 与 JSON 冲突。
- 掌握“后端改动 → 启动后端 → 重新生成 → 类型检查 → 联调”的流程。

## 前置知识

会启动 Spring Boot 和 Vite，知道 JSON 长什么样，能看懂一点 TypeScript。本章只解释关键代码，不要求同学先精通生成器。

建议先确认后端在 `8080`，前端在 Vite 默认端口。没有启动后端就生成 SDK，相当于让印刷厂开机，却忘了交稿件。

## 场景问题

假设后端把用户列表的 `total` 改成了 `totalCount`。如果前端类型靠手写，很可能出现两种结局：编辑器没提醒，页面运行时数字没了；或者提醒了，同学还在另一个旧类型文件里修，越修越乱。

更头疼的是上传头像。Knife4j 说“传文件”，生成代码却说 `Content-Type: application/json`。浏览器认真执行了这句话，后端却表示：我要的是文件，不是一碗 JSON 汤。

所以我们需要一条规则：**接口定义由后端提供，TypeScript 类型自动生成，传输细节统一处理。**

## 方案与步骤

### 一、先认清三个工具

你可以把它们想成餐厅里的三种角色：

| 工具 | 生活类比 | 本项目职责 |
|---|---|---|
| OpenAPI | 标准菜谱 | 用 JSON 描述路径、参数、返回值 |
| Knife4j | 精美菜单 | 把接口文档渲染出来，方便查看调试 |
| Hey API | 自动抄单员 | 根据菜谱生成 TypeScript 类型和调用函数 |

OpenAPI 是规范，不是某个网页。Knife4j 是网页工具，不负责创造接口。Hey API 读取规范，生成代码。三者配合，但谁也不能代替谁。

本项目实际使用的是 OpenAPI 3.0。后端依赖为 Spring Boot 4.1.2、springdoc 3.2.0、Knife4j 4.5.0，并在 `application.yaml` 中固定输出：

```yaml
springdoc:
  api-docs:
    path: /v3/api-docs
    version: OPENAPI_3_0
```

为什么固定 3.0？因为 Knife4j 4.5.0 对 3.1 的支持不完整。能打开文档不代表模型一定显示正确，版本组合也是工程配置的一部分。

后端通过 `@Tag` 描述接口分组，通过 `@Operation` 写摘要和说明，通过 `@Schema` 描述模型字段。例如用户列表接口明确写了“邮箱脱敏”，这对联调很重要：如果前端期待完整邮箱，不是网络坏了，而是接口契约本来如此。

### 二、先看规范，再看页面

启动后端后，按顺序访问：

1）`http://localhost:8080/v3/api-docs`：机器读取的 OpenAPI JSON。
2）`http://localhost:8080/doc.html`：人查看的 Knife4j 页面。

生成器只认第一个地址，不认第二个网页。像给机器人看食材清单，不是给它看餐厅装修。

![Knife4j 接入过程记录](../assets/images/07-Knife4j文档页.jpg)

图 11-1：仓库图片实际记录的是一次 Knife4j 接入排查对话，包含端口占用、OpenAPI 版本调整和 `/doc.html` 验证结果；它不是 Knife4j 页面本身的截图。

本地调试时，不要把文档页当成“绝对安全”。本项目文档主要提供接口浏览和调试能力，生产环境是否公开文档，要结合鉴权、访问控制和部署策略决定。

### 三、生成 TypeScript SDK

进入 `frontend` 目录执行：

```bash
npm run openapi:generate
```

配置在 `frontend/openapi-ts.config.ts`：

```ts
export default defineConfig({
  input: 'http://localhost:8080/v3/api-docs',
  output: 'src/api/generated',
  plugins: ['@hey-api/client-axios', '@hey-api/typescript', '@hey-api/sdk'],
})
```

翻译成人话：从后端规范读取接口，输出到 `generated`，同时生成请求客户端、类型和 SDK 函数。

生成目录里重点看三个文件：

| 文件 | 内容 | 是否手改 |
|---|---|---|
| `types.gen.ts` | `LoginRequest`、`UserInfo` 等类型 | 不手改 |
| `client.gen.ts` | 客户端基础配置 | 不手改 |
| `sdk.gen.ts` | `login`、`page`、`uploadAvatar` 等函数 | 不手改 |

比如生成后的登录调用长这样：

```ts
const { data } = await login({ body: { email, password }, throwOnError: true })
```

`body` 放请求体，`path` 放路径参数，`query` 放查询参数。参数名写错时，TypeScript 会提前提醒。这个提醒不是碍事，是在帮你拦住“上线后才发现”的事故。

### 四、让 SDK 复用项目 Axios

生成器不知道项目要往请求头塞 `satoken`，也不知道后端统一响应长什么样。所以不能生成完就放着不管。

项目在 `frontend/src/api/index.ts` 中做桥接：

```ts
client.setConfig({
  baseURL: window.location.origin,
  axios: instance as unknown as AxiosStatic,
})
```

这里的 `instance` 来自 `api/http.ts`。于是 SDK 的网络请求仍走项目封装：请求拦截器加 token，响应拦截器检查业务码，401 触发统一处理。

注意，SDK 生成的 URL 已包含 `/api`，例如 `/api/users`。如果把 Axios 的 `baseURL` 继续设成 `/api`，可能拼出 `/api/api/users`。桥接时把 SDK 的 `baseURL` 设为站点源，就是为了避免这种“前缀叠Buff”。

### 五、 multipart  Content-Type 坑

当前 `generated/sdk.gen.ts` 中的 `uploadAvatar` 自动生成了：

```ts
headers: {
  'Content-Type': 'application/json',
  ...options?.headers
}
```

但后端接收的是 `@RequestParam("file") MultipartFile`。JSON 和文件表单不是一种包装方式。前端硬编码 JSON，可能导致后端拿不到 `file`。

当前项目没有直接调用这个生成的上传函数，而是在 `api/profile.ts` 中手写了 `FormData`：

```ts
const formData = new FormData()
formData.append('file', file)
return http.post<string>('/profile/avatar', formData)
```

**不要给这个请求手动设置 `Content-Type`。** 让浏览器看到 `FormData` 后自己补上：

```text
Content-Type: multipart/form-data; boundary=...
```

`boundary` 是浏览器生成的分隔标记，像快递箱里的隔板。同学自己写一个，分隔符对不上，文件就散架了。

优化版：如果以后要统一使用生成 SDK 上传文件，可以在调用时覆盖错误头：

```ts
await uploadAvatar({
  body: { file },
  headers: { 'Content-Type': undefined },
})
```

这是建议实现，不是当前 `api/profile.ts` 的写法。更长期的建议实现，是让后端用 OpenAPI 注解准确声明 `multipart/form-data`，再重新生成；生成器是从规范来的，规范错了，同学不能指望它自己猜对。

### 六、重新生成的完整流程

1）改后端 DTO、Controller 或 OpenAPI 注解。
2）重启后端，先手工访问 `/v3/api-docs`，确认改动已经出现在规范里。
3）执行 `npm run openapi:generate`。
4）用 `git diff -- frontend/src/api/generated` 检查变化是否符合预期。
5）在 `frontend` 执行 `npm run build`，让 `vue-tsc` 找类型问题。
6）启动前后端，按真实业务流程联调。

这里最容易漏的是第二步：后端代码改了，进程没重启，生成器只能读到旧规范。它兢兢业业地复制了旧答案，你还以为它坏了。

## 原理解析

一次 SDK 请求可以拆成五层：

| 层级 | 做什么 |
|---|---|
| 后端注解 | 产生接口描述 |
| OpenAPI JSON | 传输接口契约 |
| Hey API | 把契约翻译成 TS 代码 |
| Axios 封装 | 加 token、统一错误 |
| 页面 API | 剥开业务外壳，返回页面需要的数据 |

本项目的手写 API 与生成 SDK 目前是混用的：`api/auth.ts` 使用生成的登录、注册接口；`api/user.ts` 和 `api/profile.ts` 使用 `http` 手写请求。不是用了 SDK 就禁止手写，而是**类型尽量来自契约，传输行为尽量统一**。

还有一个容易忽略的边界：健康接口 `/health` 不在 `/api` 前缀下，生成的 `health()` 使用完整路径。联调时不要把“所有接口都必须以 `/api` 开头”当成铁律，要以规范为准。

## AI 提示词（适用时）

```markdown
你是一位熟悉 Spring Boot、OpenAPI 3.0、Hey API 和 Vue 3 的工程师。
请检查当前仓库的 backend 与 frontend，目标是把接口契约到 TypeScript SDK 的流程讲清楚。

要求：
1. 核对 openapi-ts.config.ts、api/index.ts、api/http.ts 和 generated/sdk.gen.ts。
2. 解释生成 SDK 如何复用 Axios，以及 token、统一响应、401 分别在哪里处理。
3. 找出上传接口的 multipart Content-Type 问题，区分当前实现与优化建议。
4. 给出后端改动后的重新生成步骤，以及每一步的人工验收点。
5. 不直接修改 generated 目录，不虚构测试通过；不确定的内容明确标注未验证。
```

AI 很适合帮你定位差异，但生成结果必须人工看 diff。尤其是删除字段、缩小枚举这类变化，编译能过，不代表业务逻辑一定正确。

## 常见报错与解决方案

| 现象 | 常见原因 | 处理办法 |
|---|---|---|
| `ECONNREFUSED 8080` | 后端未启动或端口不对 | 先启动后端，再生成 |
| 生成成功但类型没变 | 规范仍是旧内容 | 重启后端，检查 JSON |
| `/api/api/users` | 两处 baseURL 叠加 | 检查 SDK 与 Axios 配置 |
| `Content-Type` 是 JSON | 上传被按普通 JSON 请求处理 | 使用 FormData，不手写请求头 |
| `TS2339` 找不到属性 | 类型未重新生成或字段改名 | 重生成后查调用处 |
| `throwOnError` 没拦住业务失败 | HTTP 200 但业务码不是 200 | 看响应拦截器和包装函数 |
| 文档页白屏 | 版本组合、静态资源或后端异常 | 先确认规范地址返回 200 |

不要一看到上传失败就改后端端口。先看浏览器 Network：请求地址、方法、请求头、请求体，四项查完再动手。

## 学习技巧

给自己画一张“字段旅行图”：DTO 字段 → OpenAPI JSON → `types.gen.ts` → API 包装 → 页面。每次联调出错，都沿这条路走一遍。

看生成代码时，只抓三处：URL、`body/query/path`、`headers`。其余泛型先跳过，不必被一串尖括号劝退。

把生成目录当“自动排版的书”，不要把铅笔字直接写进书里。要长期调整生成规则，就改配置或后端契约，而不是改完就被下一次生成覆盖。

## 反问与自测

- 为什么 Knife4j 页面能打开，生成器还是失败？
- 为什么 SDK 的 `baseURL` 与 Axios 实例的默认值需要配合？
- HTTP 200 一定代表业务成功吗？
- FormData 为什么不能让同学随便指定 `Content-Type`？
- 后端新增字段后，哪一步最容易被漏掉？

自测标准：能解释一次登录请求从 SDK 到 Axios 的流转；能指出当前头像接口为什么没有直接用生成函数；能说出重新生成前必须确认规范已更新。

## 扩展任务

1）用后端 `@Schema` 补充一个字段说明，重新生成并检查注释是否更新。
2）画一张“普通 JSON 请求”和“头像上传请求”的 Network 对照表。
3）评估是否让所有业务接口统一走生成 SDK，列出迁移成本。
4）为生成结果设计 CI 检查，让“后端契约变了但前端没重生成”能够被发现。

## 本节小结

- OpenAPI 是接口契约，Knife4j 是文档界面，Hey API 是代码生成器。
- 本项目固定 OpenAPI 3.0，规范地址是 `/v3/api-docs`。
- SDK 通过 `api/index.ts` 复用 Axios，因此能继续统一携带 token 和错误处理。
- FormData 上传不要硬编码 JSON 请求头。
- 重新生成前先重启后端，生成后先看 diff，再做类型检查和联调。

下一章我们把镜头转向整个前端工程：Vite 如何启动项目，自动导入省掉哪些重复代码，Pinia 如何保存登录态，Axios 与代理如何协作。页面好看之前，先把工程骨架搭明白。
