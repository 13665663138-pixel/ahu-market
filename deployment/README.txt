ahu-market 零成本部署记录（2026-11-23）

2026-11-26 补充（以下历史部署准备记录仍保留）
当前没有已验证的公网地址，尚未进行实际云数据库初始化或生产部署。
本轮新增举报模块，schema.sql 现在包含7张表；init_cloud_db.py 仍仅允许独立空云数据库。
已有本机6表库请使用根目录 update-local-reports.cmd：本机输入密码、完整备份、只新增举报表，随后启动项目。
备份位于当前Windows用户的 LocalAppData\AhuMarket\backups，不上传仓库。
需要回退代码时保留举报表与记录，不执行清库或自动覆盖恢复。
新增的本机启动入口为 start-local.cmd，使用期间保留前后端窗口。
当前支持收藏、站内私信、举报审核、商品分页与原商品编辑；线上付款、退款、学校身份认证尚未完成。
历史供应商方案与费用仅记录当时核实结果，正式选择部署平台前需重新核实。

当前状态
已准备 Vue 3 + Java 17 / Spring Boot 3.1.2 的同源部署。
云账号注册、私有 GitHub 部署仓库和云数据库连接尚未完成，当前没有公网地址。
本地 MySQL 未执行任何写入、初始化、删除或目录操作。
本地实表核验因现有连接凭据被拒绝而未完成。
原“数据库表结构.xlsx”为 0 字节。schema.sql 根据实体和 Mapper 查询编写，不能视为原库导出。

推荐方案
Render Free Web Service：一个 Docker 镜像包含 Vue 静态文件和 Spring Boot。
TiDB Cloud Starter Free（MySQL-compatible）：云端保存账号、商品和图片。
用户已同意云端使用 TiDB，本地继续使用 MySQL 8。
云数据库连接要求 TLS 校验，JDBC 使用 sslMode=VERIFY_IDENTITY。
前端默认请求 /api，同一 HTTPS 域名，无需开放跨域。
如使用独立前端域名，VITE_API_BASE 必须填写完整 API 根地址（以 /api 结尾），
后端 CORS_ALLOWED_ORIGINS 填写该前端 HTTPS Origin，多项用逗号分隔。

费用核实
Render Free：512 MB 内存，空闲 15 分钟会休眠，唤醒需要等待。
Render 文件系统不持久化，不能用来保存业务图片或数据库文件。
未绑定支付方式时，超出免费带宽或构建额度将暂停服务/构建，不开付费升级。
TiDB Starter：前五个免费实例各有 5 GiB 行存储、5 GiB 列存储和每月 5000 万 RU。
不绑定支付方式，不设置大于 0 的 Spending Limit；额度耗尽时会限制连接。
Aiven 已停止新建免费 MySQL 实例。
Filess 有免费 MySQL 选项，但当前免费容量仅 10 MB，不适合本项目的 Base64 商品图片。
Koyeb 注册要求银行卡并有预授权，不采用。
不要创建 Render 付费磁盘、PostgreSQL、付费实例或 TiDB Essential / Dedicated。

官方依据
https://render.com/docs/free
https://render.com/docs/blueprint-spec
https://docs.pingcap.com/tidbcloud/manage-serverless-spend-limit/
https://docs.pingcap.com/tidbcloud/create-tidb-cluster-serverless/?plan=starter
https://aiven.io/free-mysql-database-retired
https://filess.io/
https://www.koyeb.com/docs/faqs/pricing

部署所需
1. 用自己的账号登录 Render 和 TiDB Cloud；邮箱验证/第三方登录由账号本人完成。
2. 建立自己的私有 GitHub 仓库，上传本部署包中的源码。不要上传原仓库的 Git 历史、
   旧 Python 维护脚本、备份或真实环境变量文件。
3. 在 TiDB Starter Free 新实例中准备独立空数据库，例如 ahu_market_demo。
   用初始化工具写入 schema.sql；该工具拒绝已有任何表的数据库及本地/private 地址。
   仅在新云数据库执行，失败后先检查是否部分创建，不自动清空重试。
4. Render 使用根目录 render.yaml 创建 Free Docker Web Service，不添加数据库/磁盘。
5. 在 Render Secret 环境变量设置中填写 cloud.env.example 列出的必需变量。
   JWT_SECRET 应由本机生成至少 64 随机字节的 Base64，始终保密。
   DB_JDBC_URL 不包含用户名和密码，示例中端口必须替换为云端提供的真实端口。
   FRONTEND_BASE_URL 必须是服务实际分配的 HTTPS Origin。
6. 成功构建后检查 /api/health、主页和页面刷新；Render 提供 HTTPS 证书。
7. 云端运行 smoke.py create 创建测试账号和商品，再重启服务后运行 verify。
   本机测试并不能替代这一步云端验证。

本次修改
新增根目录 Dockerfile、.dockerignore、render.yaml。
新增 cloud profile：PORT、云数据库、连接池、JWT、前端地址及 CORS 环境变量。
新增 /api/health 数据库健康检查和 Vue history 路由回退。
统一 auth/user/product/message/order 和管理端的 VITE_API_BASE 使用方式。
集中配置允许的跨域来源，移除控制器上的通配跨域。
修复仍断言“You did it!”的前端脚手架测试。
新增 schema.sql、空云数据库初始化工具、create/verify 验收工具（当前为7张表）。
商品图片保持项目现有 Base64 保存方式，images/头像字段采用 MEDIUMTEXT。
密码重置邮件默认关闭；Render 免费实例限制常见 SMTP 端口，此功能不在本次要求范围。

已执行验证
前端 npm run build：成功；仍有 Vite 大 chunk 提示，不阻止构建。
前端 npm run test:unit -- --run：41 项通过。
后端 mvn -B -ntp test：123 项通过。
新增后端验证实际 HTTP 注册、登录、发布、浏览、BCrypt 存储、匿名发布拒绝及 CORS。
后端 mvn -B -ntp package -DskipTests：成功；打包前已经完成上述测试。
在独立 H2 文件库运行最终 JAR：7 个 Vue 路由直接刷新通过。
注册、登录、商品及图片发布、浏览通过；应用进程重启后账号、商品、图片仍可读。
该文件库位于独立测试目录，与 MySQL Data 及原数据库无关；它不属于部署内容。
本机没有 Docker，因此 Docker 镜像构建仍需在云平台验证。
尚未验证：本地 MySQL 实表、实际 TiDB SQL/TLS 兼容、公网 HTTPS、云端重启持久化。

手动验收工具（均在仓库根目录运行，密码不在命令行填写）
python deployment/init_cloud_db.py --initialize-empty-cloud-database
初始化工具需 PyMySQL，连接信息通过提示或 CLOUD_DB_* 环境变量输入。
python deployment/smoke.py create --url https://实际域名 --state 本机私有状态文件.private.json
云端服务重启后：
python deployment/smoke.py verify --url https://实际域名 --state 同一私有状态文件.private.json
私有状态文件包含随机测试账号密码，不提交、不上传、不发送到聊天。
create 会创建独立测试账号和商品并保留；verify 仅登录、查询并产生正常的浏览计数。

后续需先完成账号登录及连接，再继续实际云端初始化、部署和验收。
