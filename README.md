# 自习室座位预约与签到系统

学生可以查询自习室、选座、预约、取消和网页签到。管理员可以维护房间与座位、发布开放时段并查看预约明细和统计。业务时区为 Asia/Shanghai。

## 本地启动

需要 Java 17、MySQL 8.0 和 Node.js 20.19+ 或 22.12+。Windows 需把 MySQL 的 `bin` 加入 PATH，以便脚本找到 `mysql.exe` 和 `mysqld.exe`。后端使用 Maven Wrapper，首次构建需要下载 Maven 和依赖。

首次初始化演示数据库时，在项目根目录打开 PowerShell，自行设置演示密码并启动后端。重启已有演示数据库时，直接运行启动脚本即可。

```powershell
$env:STUDYROOM_DEMO_STUDENT_PASSWORD = [Net.NetworkCredential]::new('', (Read-Host '设置演示学生密码' -AsSecureString)).Password
$env:STUDYROOM_DEMO_ADMIN_PASSWORD = [Net.NetworkCredential]::new('', (Read-Host '设置演示管理员密码' -AsSecureString)).Password
.\scripts\Start-Backend.ps1
```

默认启动独立 MySQL 实例 `127.0.0.1:3307`，在当前项目的 `.local` 存放数据和随机生成的数据库密码。脚本通过临时目录中的目录联接兼容 MySQL 对中文路径的处理，系统原有 MySQL 服务可以继续使用自己的端口。Spring Boot 在 `127.0.0.1:8085` 启动，Flyway 自动建表并导入固定时段。

另开一个 PowerShell，启动前端。

```powershell
Set-Location frontend
npm.cmd ci
npm.cmd run dev
```

打开 [http://127.0.0.1:5175](http://127.0.0.1:5175)。Vite 把同源 `/api` 请求转发至后端。切换账号前先退出，也可用两个独立的浏览器会话对比学生视图。结束时在各终端按 Ctrl+C，然后从项目根目录运行 `.\scripts\LocalDatabase.ps1 -Stop`。

## 演示账号

| 账号 | 首次初始化所用的密码设置 | 角色 |
| --- | --- | --- |
| `student1` | `STUDYROOM_DEMO_STUDENT_PASSWORD` | 学生 |
| `student2` | `STUDYROOM_DEMO_STUDENT_PASSWORD` | 学生 |
| `admin` | `STUDYROOM_DEMO_ADMIN_PASSWORD` | 管理员 |

演示密码只在创建缺失账号时读取。已有账号继续使用初始化时设置的密码。

演示模式预置呈贡校区的桦苑4栋学习空间（50 个演示座位）和东陆校区的鼎鑫公寓3栋自习室（24 个演示座位），并补齐当天及之后 6 天的四个固定时段。重新启动时已经关闭的开放安排保持关闭。晚于当天末场时段后，选次日可以演示预约和取消。签到以服务端实际时间为准，完整的时间边界场景可用验收测试复现。

## 接入已有 MySQL

先以数据库管理员身份执行 [database/create-db.sql](database/create-db.sql)，创建具有 `study_room.*` 权限的独立数据库账号。通过环境变量将该账号提供给后端。`DB_PASSWORD` 使用自己设置的密码。`STUDYROOM_DEMO` 默认关闭。首次在新数据库启用演示账号前，请在同一终端按上面的步骤设置演示密码。

```powershell
$env:DB_HOST = '127.0.0.1'
$env:DB_PORT = '3306'
$env:DB_NAME = 'study_room'
$env:DB_USER = 'your_database_user'
$env:DB_PASSWORD = Read-Host '数据库密码'
$env:STUDYROOM_DEMO = 'true'
.\scripts\Start-Backend.ps1 -UseExistingDatabase
```

前端用 `npm.cmd run build` 构建，产物位于 `frontend/dist`。可用 `npm.cmd run preview` 本地预览。统一入口部署时，把 `/api` 转发至 Spring Boot，并为 Vue Router 配置回退到 `index.html`。可用 `APP_PORT` 调整后端端口，用 `API_TARGET` 指定 Vite 的后端地址。

## 验收

在项目根目录启动测试库并运行真实 MySQL 集成测试。测试可反复执行，预约与占用测试数据会在 `study_room_test` 中重置。

```powershell
. .\scripts\LocalDatabase.ps1
$env:STUDYROOM_MYSQL_TEST = 'true'
Push-Location backend
.\mvnw.cmd "-Dmaven.repo.local=$PWD\.mvn\repository" test
Pop-Location
```

测试通过真实 HTTP 调用验证会话与 CSRF、角色和预约归属、房间与时段维护、两条占用唯一约束、20 并发请求、取消后重约、签到边界、超时与时段结算、关停与预约竞争、统计与分页。测试用可控时钟驱动时间场景，运行输出含 20 并发的成功数及耗时。生产应用每 30 秒扫描超时及结束的预约。

本地验收使用 MySQL 8.0.45，7 项集成测试全部通过。50 座位场景中，20 个同时提交的同座位请求有 1 个成功、19 个返回冲突，库中仅保留 1 条预约历史和 1 条有效占用。该轮耗时为 206 ms，单请求 P95 为 186 ms。浏览器另外跑通了学生预约与取消、管理员房间和开放安排页面、统计页及 390 px 宽度的学生端。

## 源码入口

- `frontend/src/views` 放置学生端和管理端页面，`frontend/src/api.js` 管理会话和 CSRF。
- `backend/src/main/java/cn/studyroom` 按控制器、业务服务和数据访问分层。
- `backend/src/main/resources/db/migration` 包含 7 张业务表和固定时段，`backend/src/test` 包含验收测试。
