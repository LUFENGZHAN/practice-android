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

## 后端地址

后端地址统一在 `app/src/main/java/com/practice/study/AppConfig.java` 的 `API_BASE_URL` 配置，页面上不展示、不提供输入：

- 当前值：`http://192.168.31.72:8080`
- 模拟器调试可改为 `http://10.0.2.2:8080`（访问宿主机 localhost）

## 屏幕方向

- 默认全部竖屏：`LoginActivity` / `RegisterActivity` / `MainActivity` 均在 Manifest 中锁定 `android:screenOrientation="portrait"`
- 仅 3D 操作页允许横屏：`Scene3DActivity` 设置 `android:screenOrientation="sensorLandscape"`，从模型 / 房间页的「进入 3D 演示（横屏）」进入，返回后自动回到竖屏
- 后续 3D 渲染 / 交互逻辑统一放在 `Scene3DActivity` 中

## 功能结构

- `LoginActivity` — 账号密码登录（`POST /auth/login`），可跳转注册页
- `RegisterActivity` — 自助注册（`POST /auth/register`），成功后返回登录页并回填账号
- `MainActivity` — 底部导航容器
  - `ui/HomeFragment` — 首页：扫一扫确认网页端登录（解析 `practice://qr-login?ticket=xxx` → `POST /auth/qr/confirm`）
  - `ui/PlaceholderFragment` — 模型 / 房间占位页（含 3D 演示入口）
  - `ui/MineFragment` — 我的：账号信息（`GET /auth/profile`）、刷新登录状态、退出登录
- `Scene3DActivity` — 3D 操作页（唯一可横屏页面）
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
