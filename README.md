# practice-android

Android 开发练习工程，配套 `practice-web` / `springboot-server` 的 App 端：
账号登录、自助注册、底部导航（首页 / 发现 / 通讯录 / 我的），以及「扫码确认网页端登录」。

## 基本信息

- 包名：`com.practice.study`
- 语言：Java 11
- Gradle 9.6.0 / AGP 9.4.1
- minSdk 29 / targetSdk 37
- 依赖管理：`gradle/libs.versions.toml`
- 扫码：`com.journeyapps:zxing-android-embedded:4.3.0` + `com.google.zxing:core:3.5.3`
- 网络：`HttpURLConnection` + `org.json`（无额外网络库）
- 主题：Material3 固定浅色（品牌蓝 `#3D6BFF` + 柔和灰底 `#F5F7FB`），底部为悬浮胶囊式导航

## 目录结构（按模块划分）

```
com.practice.study
├── PracticeApp.java             # 应用全局入口：初始化全局网络监控
├── common
│   ├── AppConfig.java            # 全局配置（后端服务地址）
│   └── utils/QrTicketUtils.java  # 二维码内容解析
├── data
│   └── SessionManager.java       # 本地 token / refreshToken / 用户信息
├── network
│   ├── ApiClient.java            # 接口封装（接口路径直接写全 /api/app/**）
│   ├── ApiException.java
│   ├── KickSocketManager.java    # 强制下线 WebSocket
│   └── NetworkMonitor.java       # 全局网络监控（断网/恢复回调）
└── ui
    ├── login/                    # 登录 / 注册
    ├── main/                     # 主框架与底部导航
    ├── home/                     # 首页
    ├── discover/                 # 发现
    ├── contacts/                 # 通讯录
    ├── mine/                     # 我的（含登录设备）
    └── scene3d/                  # 3D 操作页
```

## 全局网络监控

- `PracticeApp` 在应用启动时通过 `NetworkMonitor` 注册系统默认网络回调（`ConnectivityManager.registerDefaultNetworkCallback`）
- 断网：立即清理强制下线 WebSocket 连接并停止重连定时器，避免无效重试
- 网络恢复 / Wi-Fi 与蜂窝切换：立即废弃旧连接并按当前 token 重建 WebSocket，不等 3 秒重试定时器
- `KickSocketManager` 同时保留 10 秒心跳 + 25 秒 WebSocket 保活，作为断网/后台休眠时的兜底

## 后端地址

后端地址统一在 `app/src/main/java/com/practice/study/common/AppConfig.java` 的 `API_BASE_URL` 配置，只填协议+域名/IP，不带 `/api`，页面上不展示、不提供输入：

- 当前值：`http://47.117.109.213`
- 接口完整路径（如 `/api/app/auth/login`）在 `network/ApiClient` 各方法中直接写全，经 Nginx 反向代理去掉 `/api` 后转发到后端 `/app/**`
- 模拟器调试可改为 `http://10.0.2.2:8080`（直连后端 8080 时接口路径需改为 `/app/**`）

## 屏幕方向

- 横屏已全面禁用，所有页面固定竖屏：
  - `LoginActivity` / `RegisterActivity` / `MainActivity` / `Scene3DActivity` 均锁定 `android:screenOrientation="portrait"`
  - 扫码页（`com.journeyapps.barcodescanner.CaptureActivity`）在 Manifest 中覆盖为 `portrait`，避免扫码时横屏
- 后续如需 3D 操作页横屏，只需将对应 Activity 的 `screenOrientation` 改为 `sensorLandscape`（目前 `Scene3DActivity` 为竖屏占位）

## 功能结构

- `ui/login/LoginActivity` — 账号密码登录（`POST /api/app/auth/login`），可跳转注册页
- `ui/login/RegisterActivity` — 自助注册（`POST /api/app/auth/register`），成功后返回登录页并回填账号
- `ui/main/MainActivity` — 主框架：悬浮胶囊式底部导航（首页 / 发现 / 通讯录 / 我的）
  - `ui/home/HomeFragment` — 首页：品牌渐变问候卡 + 快捷入口（发现 / 通讯录）
  - `ui/discover/DiscoverFragment` — 发现开发中占位页（展示「开发中」，暂不提供 3D 入口）
  - `ui/contacts/ContactsFragment` — 通讯录开发中占位页（展示「开发中」，暂不提供 3D 入口）
  - `ui/mine/MineFragment` — 我的：账号信息（有头像时圆形显示头像，未设置时回退首字母）、扫一扫、登录设备、退出登录（进入页面时静默校验登录态并刷新资料，不提供手动刷新按钮）
- `ui/mine/SessionsActivity` — 登录设备：展示当前账号所有在线设备（当前设备绿色标签，其余可「下线」），对应 `GET /api/app/auth/sessions` 与 `POST /api/app/auth/sessions/kick`
- 登录态无感刷新：
  1. 登录接口（`POST /api/app/auth/login`）返回 `refreshToken`（有效期 30 天），App 存在 `SessionManager` 本地
  2. 任意携带 token 的接口返回 401（登录过期 / 凭证无效）时，`ApiClient` 自动调用 `POST /api/app/auth/refresh` 静默换新 token 并重试原请求一次，用户无感知
  3. 退出登录 / 被踢下线 / 被顶下线 / 账号禁用 / 重置密码后刷新凭证会被后端吊销，此时才会回到登录页
- 扫码确认流程（入口在「我的」→「扫一扫」，类似支付宝 / 淘宝）：
  1. App 扫码解析 `practice://qr-login?ticket=xxx`
  2. App 调用 `POST /api/app/auth/qr/scan` 上报已扫描，网页端显示「已扫描，请在手机上确认」
  3. App 弹出全屏确认页（展示当前账号头像 / 账号 / 角色），用户点击「确认登录」调用 `POST /api/app/auth/qr/confirm`（网页端自动登录）
     或点击「取消登录」调用 `POST /api/app/auth/qr/cancel`（网页端显示「已取消登录」并停止轮询）
  4. App 页面同步展示当前扫码状态（已扫描 / 确认中 / 已确认 / 已取消 / 失败）
- `ui/scene3d/Scene3DActivity` — 3D 操作页（固定竖屏占位；入口已暂时下线，发现 / 通讯录只展示「开发中」）
- `common/AppConfig` — 应用配置（后端地址 `API_BASE_URL`，只填协议+域名/IP）
- `data/SessionManager` — 本地 token / refreshToken / 用户信息
- `network/ApiClient` — 接口封装，接口路径直接写全 `/api/app/**`，统一处理 `{ code, msg, data }`，401 时自动无感刷新并重试
- `common/utils/QrTicketUtils` — 二维码内容解析

## 运行

用 Android Studio 打开项目根目录，同步 Gradle 后直接运行；或命令行执行：

```bash
./gradlew assembleDebug   # Windows 使用 gradlew.bat
```

测试：`./gradlew test`（本地单元测试）、`./gradlew connectedAndroidTest`（设备端测试）。
