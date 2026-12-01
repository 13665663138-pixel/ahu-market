# 校园二手交易平台

基于 **Spring Boot + Vue 3** 的校园二手交易平台，已实现账号、商品、收藏、站内私信、举报处理和订单基础流程。线上付款、退款及学校身份认证尚未接入。

---

## 项目简介

校园二手交易平台是一个面向高校学生的废旧物品再利用平台，旨在为在校学生提供一个便捷、安全的二手物品交易渠道。项目采用前后端分离架构，后端基于 Spring Boot 提供 RESTful API，前端基于 Vue 3 + Element Plus 构建现代化用户界面，同时内置完整的管理后台。

---

## 技术栈

### 后端

| 分类 | 技术 | 版本 |
|------|------|------|
| 框架 | Spring Boot | 3.1.2 |
| 语言 | Java | 17 |
| ORM | MyBatis-Plus | 3.5.3.1 |
| 数据库 | MySQL | 8.0 |
| 认证 | JWT (jjwt) | 0.11.5 |
| 安全 | Spring Security + BCrypt | - |
| 构建 | Maven | 3.x |

### 前端

| 分类 | 技术 | 版本 |
|------|------|------|
| 框架 | Vue 3 (Composition API) | 3.5 |
| 构建 | Vite | 7.3 |
| UI 组件 | Element Plus | 2.13 |
| 状态管理 | Pinia | 3.0 |
| 路由 | Vue Router | 4.6 |
| 测试 | Vitest + Playwright | - |

---

## 功能模块

### 用户端

| 模块 | 功能 |
|------|------|
| 用户管理 | 注册、登录、JWT 认证、个人资料编辑、密码重置 |
| 商品浏览 | 商品列表、关键词搜索、分类筛选、价格区间、成色筛选、排序 |
| 商品发布 | 发布与编辑原商品、图片上传、草稿保存、自动分类 |
| 商品详情 | 图片画廊、卖家信息、浏览量统计 |
| 交易管理 | 创建与取消订单、30分钟未付款自动取消、商品释放；真实支付待接入 |
| 收藏功能 | 添加/取消收藏、收藏列表 |
| 站内消息 | 首次联系、收件箱与已发送、10秒刷新、已读与未读提醒 |
| 举报处理 | 商品举报、举报人查询结果、管理员审核与隐藏商品，保留记录 |

### 管理后台

| 模块 | 功能 |
|------|------|
| 仪表盘 | 平台数据统计（用户数、商品数、订单数、消息数） |
| 用户管理 | 用户列表、搜索、启用/禁用 |
| 商品管理 | 商品列表、搜索筛选、上架/下架/重新上架、批量操作 |
| 订单管理 | 订单列表、状态筛选、受控状态变更；禁止删除共享订单历史 |
| 分类管理 | 分类增删改、商品数量统计 |
| 消息管理 | 全站消息查看、搜索、删除 |
| 举报处理 | 按状态查看、审核说明、隐藏违规商品，保留举报及关联订单历史 |

---

## 项目结构

```
campus-secondhand/
├── afterend/                          # 后端 Spring Boot 项目
│   └── campussecondhand/
│       ├── src/main/java/com/example/campussecondhand/
│       │   ├── common/                # 统一响应封装 (ApiResponse)
│       │   ├── config/                # Spring Security + MyBatis-Plus 配置
│       │   ├── controller/            # 账号、商品、订单、消息、举报等 HTTP 接口
│       │   ├── dto/                   # 数据传输对象 (UserDTO)
│       │   ├── entity/                # 7 个业务实体，含 ProductReport
│       │   ├── exception/             # 全局异常处理
│       │   ├── repository/            # MyBatis-Plus Mapper 接口
│       │   ├── service/               # 业务逻辑层
│       │   └── util/                  # JWT 工具类
│       └── src/main/resources/
│           └── application.properties # 应用配置
│
├── frontend/                          # 前端 Vue 3 项目
│   └── campus-secondhand/
│       ├── src/
│       │   ├── api/                   # API 服务层 (auth/product/message/order/user)
│       │   ├── components/            # 可复用组件 (DashboardCard/HeroBanner/...)
│       │   ├── router/                # 路由配置 + 全局守卫
│       │   ├── stores/                # Pinia 状态管理 (notification)
│       │   └── views/                 # 页面视图
│       │       ├── Home.vue           # 首页
│       │       ├── Login.vue          # 登录
│       │       ├── Register.vue       # 注册
│       │       ├── Products.vue       # 商品列表
│       │       ├── ProductDetail.vue  # 商品详情
│       │       ├── PostProduct.vue    # 发布商品
│       │       ├── Messages.vue       # 站内消息
│       │       ├── Profile.vue        # 个人中心
│       │       ├── Reports.vue        # 我的举报及管理员处理
│       │       └── Admin/             # 管理后台
│       ├── vite.config.js             # Vite 配置 (含 API 代理)
│       └── package.json
│
├── auto_categorize_products.py        # 商品自动分类脚本
├── create_products.py                 # 测试数据生成脚本
├── update_product_images.py           # 图片更新脚本
├── update_product_prices.py           # 价格更新脚本
├── test_login.py                      # 登录测试脚本
├── test_register.py                   # 注册测试脚本
├── 基于Spring Boot的校园二手交易平台的设计与实现.docx   # 毕业论文
└── 数据库表结构.xlsx                   # 数据库设计文档
```

---

## 快速开始

本机需要 Java 17、MySQL 8、Maven 3、Node.js 20.19+ 或 22.12+、PowerShell 7，且前端依赖已经安装。

- 日常启动：双击项目根目录 `start-local.cmd`。后端窗口在本机询问 MySQL root 密码，密码仅用于当前进程，不写入源码。
- 前端地址：`http://127.0.0.1:5173`；后端地址：`http://127.0.0.1:8081`。使用期间保持运行窗口打开。
- 原有本机数据库：双击 `update-local-reports.cmd`，输入一次本机密码；先完整备份，再新增举报表并启动项目，不修改已有表或已有记录。
- 只有新建的空数据库才使用 `deployment/schema.sql`。已有数据库不要重复执行完整建表脚本。
- 本机 JWT 和邮件配置继续从当前 Windows 用户的 `%LOCALAPPDATA%\AhuMarket` 读取；凭据文件受 Windows 加密保护，不随源码复制。
- 云端部署说明见 `deployment/README.txt`。正式发布需要服务器、数据库、HTTPS 与相应账号，不能把本机地址当作公网地址。

应用保持 `spring.sql.init.mode=never`，启动时不会自动初始化或清空数据库。不要把真实密码、邮件授权码或 JWT 密钥提交到仓库。

## 当前进度与验收（2026-11-26）

本轮补齐收藏持久化、首次联系卖家及消息收发、商品分页搜索、原商品编辑、举报与后台审核。列表只返回封面，详情保留完整图片；兼容旧图片及中文成色，无需重写原商品。举报成立后隐藏商品，不能通过重新上架或标记售出绕过审核，相关订单和举报快照仍保留。被驳回的举报不限制商品正常操作。

登录和注册增加单实例限流，消息中的联系人只返回公开资料，账号被禁用后旧登录状态失效。多实例上线时需要共享限流存储；当前内存限流不能替代部署层的防护。

自动检查：后端 `mvn test` 使用隔离 H2 数据库；前端 `npm run test:unit -- --run`；生产构建 `npm run build`。浏览器检查使用模拟 API，覆盖收藏刷新、举报审核、私信、商品编辑及手机窄屏。这些检查不代表真实 MySQL、公网或支付已验收。

已有本机库的更新入口为 `update-local-reports.cmd`。备份保存在 `%LOCALAPPDATA%\AhuMarket\backups`，只有备份成功才新增 `product_reports`。只增加这一张表，不清空库；已有正确的举报表会跳过。若需回退应用代码，保留新增表与备份，不自动删表或覆盖原库。未更新数据库时，举报接口会明确提示暂不可用，其他基础功能可以继续使用。

仍待完成：真实 MySQL 上的新功能联调、真实收件箱密码重置验收、线上支付及退款、正式学校身份认证、公网服务器与 HTTPS 部署。待支付订单不能用前端按钮或管理员操作伪造为已付款。

---
## API 接口概览

| 模块 | 基路径 | 说明 |
|------|--------|------|
| 认证 | `/api/auth` | 登录、注册、忘记密码、验证链接及设置新密码 |
| 用户 | `/api/user` | 个人资料查询与更新 |
| 商品 | `/api/products` | 发布、编辑、分页搜索、分类、详情、上下架、举报 |
| 订单 | `/api/orders` | 创建、查询、取消与受控状态变更 |
| 分类 | `/api/categories` | 分类及层级查询，管理员维护 |
| 收藏 | `/api/favorites` | 收藏/取消/列表/检查 |
| 消息 | `/api/messages` | 发送、对话、未读、已读 |
| 举报 | `/api/reports/my` | 当前用户的举报及处理结果 |
| 管理 | `/api/admin` | 用户/商品/订单/分类/消息管理、举报审核及统计 |
| 首页 | `/api/home/summary` | 当前用户与平台真实统计 |
| 健康检查 | `/api/health` | 数据库连接检查 |

---

## 数据库设计

### 核心表

| 表名 | 说明 | 核心字段 |
|------|------|----------|
| `users` | 用户表 | id, username, email, password(BCrypt), phone, avatar, role, status |
| `products` | 商品表 | id, user_id, title, description, price, original_price, category, condition, images, view_count, status |
| `orders` | 订单表 | id, order_no, buyer_id, seller_id, product_id, price, status, payment_method |
| `categories` | 分类表 | id, name, description, parent_id, icon, sort_order |
| `favorites` | 收藏表 | id, user_id, product_id |
| `messages` | 消息表 | id, sender_id, receiver_id, product_id, content, is_read |
| `product_reports` | 举报表 | product_id, reporter_id, 商品快照, reason, details, status, 审核人及处理说明 |

---

## 项目亮点

- **前后端分离**：Spring Boot RESTful API + Vue 3 SPA，架构清晰
- **基础业务流程**：注册、登录、发布、浏览、收藏、私信、举报及待支付订单管理；真实支付仍需接入
- **管理后台**：内置完整的数据管理面板，支持用户/商品/订单/分类/消息全维度管理
- **JWT 认证**：无状态 Token 认证，支持双存储策略（localStorage/sessionStorage）
- **自动分类**：商品发布时根据标题关键词智能匹配分类
- **消息系统**：买卖双方站内私信，每10秒轮询刷新，未读消息提醒
- **图片处理**：前端图片压缩（800px + JPEG 0.7），节省带宽和存储
- **草稿功能**：商品发布支持本地草稿保存，防止编辑丢失
- **组件化开发**：Vue 3 Composition API + Element Plus，代码可维护性高

---

## 许可证

MIT License

## 邮件找回密码（2026-11-21）

已接通 `/forgot` → 邮件链接 → `/reset-password` → 使用新密码登录。
链接15分钟内有效，密码修改成功后，所有旧链接及旧登录凭证失效。
不新增表，不需要执行数据库迁移；并发提交通过条件更新保证只成功一次。
后端重启不会使未到期链接失效，前提是继续使用同一份 JWT 密钥。

后端所需环境变量（不要把真实值提交到仓库）：

| 变量 | 用途 |
| --- | --- |
| `QQ_MAIL_USERNAME` | 发件QQ邮箱 |
| `QQ_MAIL_AUTH_CODE` | QQ邮箱SMTP授权码，不能使用QQ登录密码 |
| `PASSWORD_RESET_ENABLED` | 显式设为 `true` 才开放邮件申请；默认关闭 |
| `FRONTEND_BASE_URL` | 前端固定地址，本机默认 `http://127.0.0.1:5173`；公网部署必须改成真实HTTPS站点地址 |
| `JWT_SECRET` | 持久化的随机签名密钥，至少64字节，使用Base64编码 |

本机启动脚本支持读取 `%LOCALAPPDATA%\AhuMarket\mail-settings.json`。
其中的授权码由Windows DPAPI加密，只能由对应Windows用户解密，不能直接搬到云服务器。
更换邮箱时使用工作区 `outputs/configure-mail.cmd`，全程在本机输入，不通过聊天传递。
启动时会自动加载此配置；配置保存与SMTP登录检查均不代表实际邮件已到达收件箱。

申请接口对已注册和未注册邮箱返回相同提示，查库和发信在有界队列中异步执行。
每邮箱每分钟1次、每小时5次；每来源地址每分钟5次、每小时30次；全站每分钟30次、每小时300次。
当前限流保存在单个后端进程内，重启会清空；多实例部署前需要改用共享限流存储。
SMTP失败只记录通用错误，不将授权码、收件地址或重置链接写入应用日志。
重置链接凭证放在URL片段中，进入页面后通过路由替换清除地址栏与历史状态中的凭证。

验证包括真实MyBatis/H2条件更新及并发测试、真实Spring Boot HTTP流程、前端表单测试和浏览器检查。
测试使用隔离内存数据库与本机邮件接收替身，不读写现有MySQL数据，不向真实用户发信。
设计参考：[OWASP Forgot Password Cheat Sheet](https://cheatsheetseries.owasp.org/cheatsheets/Forgot_Password_Cheat_Sheet.html)。

## 待支付订单超时处理

默认下单30分钟后仍未付款的订单，由后台每分钟检查并自动取消，保留订单历史。
订单页显示服务器计算的付款截止时间，点击“刷新订单”可查看最新处理结果。
后台停止期间不执行检查，重新启动后会继续检查历史待支付订单。

| 环境变量 | 默认值 | 用途 |
| --- | --- | --- |
| `ORDER_EXPIRATION_ENABLED` | `true` | 是否启用定时检查及截止时间提示 |
| `ORDER_UNPAID_TIMEOUT_MINUTES` | `30` | 未付款占用商品的时限，必须为正数 |
| `ORDER_EXPIRATION_SCAN_MS` | `60000` | 检查间隔，单位毫秒；启动后也先等待该间隔 |

只处理待支付状态、创建时间已知，且付款时间和交易流水均为空的订单。
先按商品、订单的固定顺序加锁，再重新检查状态；取消与商品释放在同一事务中执行。
仅当商品仍为“交易中”且没有其他进行中的订单时，自动恢复在售。
已售、已下架的历史商品不会被自动重新上架；失败的订单保留原状态并在后续检查时重试。
每次扫描按订单ID分批读取，每个订单独立提交，避免一个异常订单阻塞后续订单。

当前仍未接入真实线上支付。后续接入时，必须在超时流程中补齐支付渠道查单、关单与付款回调的协调，
确认渠道侧未付款后再释放商品；本地数据库状态不能替代渠道确认。
本步骤不需要数据库表结构变更；测试只在隔离H2数据库中执行。
