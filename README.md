# practice-android

Android 开发练习工程，配套 `practice-web` / `springboot-server` 的 App 端：
账号登录、自助注册、底部导航（首页 / 模型 / 房间 / 我的），以及「扫码确认网页端登录」。

## 基本信息

- 包名：`com.practice.study`
- 语言：Java 11
- Gradle 9.6.0 / AGP 9.4.1
- minSdk 29 / targetSdk 37
- 依赖管理：`gradle/libs.versions.toml`
- 扫码：`com.journeyapps:zxing-android-embedded:4.3.0` + `com.google.zxing:core:3.5.3`
- 网络：`HttpURLConnection` + `org.json`（无额外网络库）
- 主题：Material3 固定浅色（品牌蓝 `#3D6BFF` + 柔和灰底 `#F5F7FB`），底部为悬浮胶囊式导航

## 后端地址

后端地址统一在 `app/src/main/java/com/practice/study/AppConfig.java` 的 `API_BASE_URL` 配置，页面上不展示、不提供输入：

- 当前值：`http://192.168.31.72:8080`
- 模拟器调试可改为 `http://10.0.2.2:8080`（访问宿主机 localhost）

## 屏幕方向

- 横屏已全面禁用，所有页面固定竖屏：
  - `LoginActivity` / `RegisterActivity` / `MainActivity` / `Scene3DActivity` 均锁定 `android:screenOrientation="portrait"`
  - 扫码页（`com.journeyapps.barcodescanner.CaptureActivity`）在 Manifest 中覆盖为 `portrait`，避免扫码时横屏
- 后续如需 3D 操作页横屏，只需将对应 Activity 的 `screenOrientation` 改为 `sensorLandscape`（目前 `Scene3DActivity` 为竖屏占位）

## 功能结构

- `LoginActivity` — 账号密码登录（`POST /auth/login`），可跳转注册页
- `RegisterActivity` — 自助注册（`POST /auth/register`），成功后返回登录页并回填账号
- `MainActivity` — 主框架：悬浮胶囊式底部导航（首页 / 模型 / 房间 / 我的）
  - `ui/HomeFragment` — 首页：品牌渐变问候卡 + 快捷入口（模型 / 房间）+ 扫码登录指引
  - `ui/PlaceholderFragment` — 模型 / 房间占位页（含 3D 演示入口）
  - `ui/MineFragment` — 我的：账号信息（`GET /auth/profile`）、扫一扫、刷新登录状态、退出登录
- 扫码确认流程（入口在「我的」→「扫一扫」，类似支付宝 / 淘宝）：
  1. App 扫码解析 `practice://qr-login?ticket=xxx`
  2. App 调用 `POST /auth/qr/scan` 上报已扫描，网页端显示「已扫描，请在手机上确认」
  3. App 弹出确认框，用户点击「确认登录」调用 `POST /auth/qr/confirm`（网页端自动登录）
     或点击「取消登录」调用 `POST /auth/qr/cancel`（网页端显示「已取消登录」并停止轮询）
  4. App 页面同步展示当前扫码状态（已扫描 / 确认中 / 已确认 / 已取消 / 失败）
- `Scene3DActivity` — 3D 操作页（当前固定竖屏占位）
- `AppConfig` — 应用配置（后端地址 `API_BASE_URL`）
- `data/SessionManager` — 本地 token / 用户信息
- `net/ApiClient` — 接口封装，统一处理 `{ code, msg, data }`
- `util/QrTicketUtils` — 二维码内容解析

## 运行

用 Android Studio 打开项目根目录，同步 Gradle 后直接运行；或命令行执行：

```bash
./gradlew assembleDebug   # Windows 使用 gradlew.bat
```

测试：`./gradlew test`（本地单元测试）、`./gradlew connectedAndroidTest`（设备端测试）。
