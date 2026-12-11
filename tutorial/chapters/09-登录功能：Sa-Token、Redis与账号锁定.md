# 第 9 章：登录功能：Sa-Token、Redis 与账号锁定

> 浏览器刷新一次就掉线，服务重启一次全员掉线，账号输错五次直接被“封号”——登录功能想做好，远比返回一个 token 复杂。

## 一、本章学什么

学完本章，你能：

- 讲清 Session 和 token 两种登录态方案。
- 说明 Sa-Token 当前配置和 Redis 持久层如何工作。
- 读懂登录、失败计数、临时锁定和自动解锁。
- 处理多端登录、当前 token 退出和账号全端下线。
- 理解 `AccountGuard` 怎样拦截禁用后的存量 token。

当前登录方式只有邮箱加密码。验证码登录、扫码登录和第三方 OAuth 登录都没有实现。

## 二、前置知识

| 前置知识 | 本章怎么用 |
|---|---|
| HTTP 请求头 | 前端携带 `satoken` |
| Redis | 保存登录态、失败计数和账号状态缓存 |
| 第 7 章异常处理 | 区分 401、403 和业务错误 |
| 第 8 章 BCrypt | 登录时校验密码哈希 |
| Sa-Token 基础 | 会调用 `StpUtil.login`、`checkLogin` 更好 |

先启动后端、MySQL 和 Redis，再准备一个已注册且状态正常的测试账号。

## 三、场景问题

HTTP 本身没有记忆。你刚登录成功，下一请求再进来，服务器默认不知道你是谁。就像你刷卡进了公司，走到第二道门时，门卫已经忘了你刷过卡。

所以需要“登录态”：

- 浏览器保存一个凭证。
- 后续请求带上它。
- 服务端根据它找到“这是谁”。

如果服务端重启后登录态全丢，所有用户都得重新登录，体验会很差。如果账号已经被管理员禁用，旧 token 却还能访问，安全又很糟。

### 当前方案一句话

当前使用 **Sa-Token + Redis**：登录成功后签发 UUID 风格的 token，Redis 保存会话数据；后续请求在请求头带 `satoken`，后端校验 token 和账号状态。

## 四、方案与落地步骤

### 第一步：先理解两种登录态

| 方案 | 凭证放在哪 | 生活化类比 | 特点 |
|---|---|---|---|
| Session | 浏览器 Cookie，状态在服务端 | 商场储物柜号码牌 | 服务端集中管理 |
| Token | 前端保存，请求头携带 | 多次预约共用的电子票 | 适合多端和 API |

传统 Session 通常在服务端保存状态。Token 方案把凭证交给前端，服务端仍然可以保存状态。当前 Sa-Token 方案属于“有状态的 token”，不是完全把信息塞进 token、服务端不查数据库的 JWT。

![登录态与鉴权时序](../assets/diagrams/login-sequence.svg)

图 9-1：登录时查询用户、检查失败状态并创建会话；后续请求携带 token，后端校验登录态与角色。

### 第二步：确认当前 Sa-Token 配置

当前 `application.yaml` 的关键配置是：

```yaml
sa-token:
  token-name: satoken
  timeout: 604800
  active-timeout: -1
  is-concurrent: true
  is-share: false
  token-style: uuid
  is-read-cookie: false
  is-print: false
```

逐项翻译：

| 配置 | 当前含义 |
|---|---|
| `token-name: satoken` | 请求头字段叫 `satoken` |
| `timeout: 604800` | 有效期 7 天，单位秒 |
| `active-timeout: -1` | 不启用活跃续期 |
| `is-concurrent: true` | 同一账号允许多端同时在线 |
| `is-share: false` | 每次登录签发不同 token |
| `token-style: uuid` | token 是 UUID 风格字符串 |
| `is-read-cookie: false` | 纯 API，不从 Cookie 读取 token |

7 天是固定有效期，不是“每次请求都自动延长 7 天”。后者需要配置活跃续期，当前没有开启。

### 第三步：确认 Redis 持久层

当前 `backend/pom.xml` 引入了：

```xml
<dependency>
    <groupId>cn.dev33</groupId>
    <artifactId>sa-token-redis-template</artifactId>
    <version>1.46.0</version>
</dependency>
```

这个依赖通过自动配置注册 `SaTokenDaoForRedisTemplate`，作为 Sa-Token 的持久层。因此当前登录态会写入 Redis，不需要额外保留一个自定义 `RedisConfig` 才能工作。

Sa-Token 的 Redis DAO 会使用 `StringRedisTemplate`；业务层的 `RedisUtil` 也统一使用字符串序列化。计数、验证码和登录会话各用各的 key，不要为了“统一”硬套 JSON 序列化，否则 Redis `INCR` 可能报“不是整数”。

Redis 只是保存状态，不负责判断密码。密码校验仍然查询 MySQL，再用 BCrypt `matches` 比较。

### 第四步：配置全局登录拦截器

当前 `SaTokenConfig` 拦截所有路径，白名单放行公开接口：

```java
registry.addInterceptor(new SaInterceptor(handle -> {
            StpUtil.checkLogin();
            accountGuard.ensureActive(StpUtil.getLoginIdAsLong());
        }))
        .addPathPatterns("/**")
        .excludePathPatterns(
                "/api/auth/login",
                "/api/auth/register",
                "/api/auth/register/code",
                "/health",
                "/error",
                "/files/**",
                "/doc.html",
                "/webjars/**",
                "/img/**",
                "/v3/api-docs/**",
                "/swagger-ui/**",
                "/swagger-ui.html",
                "/favicon.ico"
        );
```

这里做了两道检查：

1）`checkLogin`：token 是否存在、是否有效。

2）`accountGuard.ensureActive`：账号是否仍然存在且状态正常。

只看 token 是不够的。token 像一张昨天还有效的门禁卡，账号状态像今天的保安名单。卡没到期，不代表人还能进。

当前接口文档和静态文件路径在白名单里，方便本地调试。生产环境应限制文档访问，别把内部接口说明直接公开给所有人。

### 第五步：走一遍登录流程

当前登录接口：

```http
POST /api/auth/login
Content-Type: application/json

{
  "email": "test@example.com",
  "password": "Example123"
}
```

`AuthService.login` 的执行顺序是：

1）邮箱去空格、转小写。

2）按 `email_password` 和邮箱查凭证。

3）邮箱不存在或密码字段为空，返回统一的“邮箱或密码错误”。

4）凭证未验证，提示邮箱尚未验证。

5）查用户主表；用户不存在，仍返回登录失败。

6）账号禁用，返回“账号已被禁用”。

7）账号锁定且未到期，返回剩余等待时间。

8）锁定已到期，先恢复正常状态。

9）BCrypt 校验密码；失败则累加计数，达到 5 次锁定 15 分钟。

10）密码正确，清失败计数、更新最后登录时间。

11）调用 `StpUtil.login(userId)` 创建会话。

12）清账号状态缓存，返回 token 和用户信息。

![Sa-Token 登录方案讨论记录](../assets/images/20-SaToken方案.jpg)

图 9-2：历史方案讨论中确定了多端登录、失败 5 次锁定 15 分钟、token 有效期 7 天等规则；最终配置以仓库代码为准。

成功响应结构如下：

```json
{
  "code": 200,
  "message": "成功",
  "data": {
    "tokenName": "satoken",
    "tokenValue": "登录后生成的token",
    "expiresIn": 604800,
    "user": {
      "userId": "1849234567890123456",
      "nickname": "test",
      "email": "test@example.com"
    }
  }
}
```

这里只展示部分用户字段，实际 `UserInfo` 还包含头像、简介、性别、生日、标签和角色。`tokenValue` 是敏感凭证，不能写进公开日志或截图。

![历史登录接口测试响应](../assets/images/22-登录接口测试.jpg)

图 9-3：Knife4j 中的历史登录成功响应，红框标出 token 名称和 token 值。不要复用或公开图中的凭证。

### 第六步：携带 token 访问接口

当前用户接口是：

```http
GET /api/auth/me
satoken: 登录后生成的token
```

不带 token 时，当前返回 HTTP 401：

```json
{
  "code": 401,
  "message": "未登录或登录已过期",
  "data": null
}
```

![未携带 token 访问当前用户接口](../assets/images/23-token鉴权测试.jpg)

图 9-4：历史测试中未带 token 请求 `/api/auth/me`，HTTP 状态和业务 code 都是 401。

成功时，`currentUser` 从 `StpUtil.getLoginIdAsLong()` 拿当前用户 ID，再查数据库。用户 ID 来自登录态，**不是前端传什么就信什么**。这能防止水平越权。

### 第七步：理解失败计数和锁定

当前规则是连续失败 5 次，锁定 15 分钟。计数 key 为：

```text
auth:login:fail:test@example.com
```

失败计数使用固定 15 分钟窗口：第一次失败时设置 TTL，后续失败只自增，不延长窗口。第 5 次失败时：

- 把 `sys_user.status` 更新为 3。
- 写入 `locked_until = 当前时间 + 15 分钟`。
- 删除 Redis 失败计数。
- 返回“账号已锁定 15 分钟”。

锁定到期后，不是靠一个定时任务恢复，而是在下一次登录尝试时检查 `locked_until`，发现已过期就先恢复为正常，再继续校验密码。

这里也有安全边界：邮箱不存在或密码为空的凭证不会增加失败计数，避免直接暴露账号是否存在。但已知账号仍可能被恶意连续输错而锁定，形成拒绝服务风险。建议后续增加 IP 限流、验证码或风险评分。

### 第八步：处理账号状态缓存

`AccountGuard` 把账号状态缓存 30 秒，避免每个请求都查 MySQL。状态正常返回 `1`，禁用、锁定或删除都会踢出账号并返回 401。

状态缓存像门口的临时名单，能提速，但可能短暂过期。当前业务在状态变更后调用 `evict` 清缓存；禁用或删除还会在数据库事务提交后调用 `StpUtil.kickout(userId)`，让该账号所有端下线。

如果是绕过应用直接改数据库，缓存最多可能陈旧 30 秒。更实时的做法是数据库变更事件、消息通知或更短的缓存时间，但当前没有实现这些机制。

### 第九步：理解 Redis 版本兼容

当前 Sa-Token Redis DAO 的 `update` 方法使用 Redis `SET ... KEEPTTL`，要求 Redis 6.0 及以上。低于 6.0 时可能出现：

```text
ERR syntax error
```

这不是 Java 注解写错了，而是 Redis 不认识新命令。处理顺序建议是：确认版本、优先升级 Redis、备份数据、在测试端口验证、再切换服务。不要一上来就改框架源码绕过。

![历史 Redis 升级记录](../assets/images/21-Redis升级.jpg)

图 9-5：历史升级记录显示 Redis 从 5.0.14.1 升级到 8.10.3，并提到备份与兼容性测试。这只是当时的操作记录，不是要求所有项目都升级到同一版本。

## 五、原理解析

### token 为什么不能当成“身份证照片”

UUID token 本身不包含昵称、角色等明文资料。它更像一把钥匙，后端拿钥匙去 Redis 找会话，再根据用户 ID 查资料。这样角色和状态变更更容易生效。

但 token 一旦泄露，别人在有效期内就可能冒充你。所以生产环境必须使用 HTTPS，前端不要放进 URL，日志不要打印完整值，退出登录要让当前 token 失效。

### 多端登录和全端下线

当前配置允许同账号多端登录，每次登录生成新 token。因此：

- `StpUtil.logout()`：退出当前请求对应的 token。
- `StpUtil.logout(userId)`：退出该用户的所有 token。
- `StpUtil.kickout(userId)`：踢出该用户的所有登录态。

修改密码后，当前 `ProfileService` 在事务提交后调用 `logout(userId)`。禁用、删除用户也会在提交后踢出。不能反过来在数据库事务里先踢人，否则数据库回滚后，用户已经被动下线了。

### 角色校验不是登录校验

当前 `StpInterfaceImpl.getPermissionList` 返回空列表，`getRoleList` 从 `sys_user.role` 读取角色。只有状态正常的用户才返回角色。

所以后台接口即使只写“检查登录”，也不能替代“检查管理员”。登录回答“你是谁”，角色回答“你能不能做这件事”。下一章会把这两层讲透。

## 六、AI 提示词

```markdown
你是一位 Sa-Token 安全工程师，请审查当前 Spring Boot 4 登录链路。

先阅读：
- AuthService.login、logout、currentUser
- SaTokenConfig
- AccountGuard
- StpInterfaceImpl
- application.yaml 中的 sa-token、redis 配置
- pom.xml 中的 sa-token-redis-template 依赖
- GlobalExceptionHandler 的 401/403 处理

请说明：
1. token 的签发、请求头携带、Redis 校验和账号状态检查流程。
2. 当前是否允许多端登录，logout 和 logout(userId) 的区别。
3. 失败 5 次、锁定 15 分钟、到期恢复的真实逻辑。
4. 禁用账号后旧 token 会被怎样拦截，是否存在最多 30 秒缓存窗口。
5. Redis 6.0 的 KEEPTTL 要求来自哪里。
6. 当前实现还有哪些安全风险，哪些是建议实现而非已完成功能。

不要修改代码，不要输出真实 token、密码或邮箱配置，不要使用表情符号。
```

## 七、常见报错与解决方案

| 报错或现象 | 原因 | 解决 |
|---|---|---|
| `ERR syntax error` | Redis 低于 6.0，不支持 `KEEPTTL` | 升级 Redis 或评估兼容 DAO |
| Redis 连接失败 | 服务未启动、端口或密码不对 | 检查 Redis 状态和 `spring.data.redis` 配置 |
| 登录成功但下一页 401 | 前端没带 `satoken` 或字段名错 | 检查请求头和代理配置 |
| 账号正确却一直锁定 | 5 次失败后状态仍为 3 | 等待 `locked_until`，到期后重新登录 |
| 管理员禁用后还能访问 | 绕过状态校验或缓存未清 | 保留 `AccountGuard` 和提交后踢出逻辑 |
| 退出后其他端也掉线 | 使用了 `logout(userId)` 而非当前 token 退出 | 按需求选择退出范围 |
| 服务重启后掉线 | 只用了内存会话或 Redis 数据丢失 | 使用 Redis 持久层并配置可靠持久化 |

## 八、学习技巧

画登录流程时，把“浏览器、后端、MySQL、Redis”四个方框摆开，每发生一次读写就画一条线。能独立画出这张图，Sa-Token 就不再是黑盒。

调 token 问题时先查三层：请求头有没有、Redis 会话有没有、账号状态是不是正常。不要一上来就重新生成 token，那可能只是把问题盖住。

## 九、反问与自测

1）为什么 token 方案仍然可以依赖服务端状态？

2）为什么禁用账号后只检查 token 过期不够？

3）当前锁定到期靠什么恢复？

4）当前退出登录会踢掉其他设备吗？

5）为什么用户 ID 要从登录态取，不能信前端传参？

自测建议：连续输错 5 次；锁定期间用正确密码登录；到期后重试；两个浏览器登录同一账号；只退出其中一个；再禁用账号，观察另一个会话。

## 十、扩展任务

- 为登录增加 IP 与账号双维度限流，降低恶意锁定风险。
- 增加登录日志表，记录成功、失败和异常来源。
- 增加设备管理页，展示会话并支持远端下线。
- 为 Redis 配置持久化、监控和故障恢复演练。
- 生产环境关闭接口文档白名单，或增加文档访问认证。

这些当前没有全部实现，不要当作现有功能。

## 十一、本节小结

- 当前登录态由 Sa-Token 管理，依赖自动配置将会话写入 Redis。
- token 放在 `satoken` 请求头，有效期 7 天，允许多端分别登录。
- 登录失败 5 次锁定 15 分钟，到期后在下一次登录时恢复。
- `AccountGuard` 检查存量 token 背后的账号状态，异常账号返回 401。
- 当前 token 退出和账号全端下线是不同操作。
- Redis 6.0+ 的 `KEEPTTL` 要求必须写进环境检查清单。

## 十二、下一章预告

登录解决“你是谁”，下一章解决“你能干什么”。我们会讲 `@SaCheckRole`、最后管理员保护、分页查询、数据脱敏、逻辑删除和并发风险，并说明当前单字段角色模型与完整 RBAC 的差距。
