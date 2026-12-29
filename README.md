# practice-android

Android 开发练习工程，基于 Android Studio Empty Views Activity 模板，当前仅包含一个显示 `Hello World!` 的启动页。

## 基本信息

- 包名：`com.practice.study`
- 语言：Java 11
- Gradle 9.6.0 / AGP 9.4.1
- minSdk 29 / targetSdk 37
- 依赖管理：`gradle/libs.versions.toml`

## 运行

用 Android Studio 打开项目根目录，同步 Gradle 后直接运行；或命令行执行：

```bash
./gradlew assembleDebug   # Windows 使用 gradlew.bat
```

测试：`./gradlew test`（本地单元测试）、`./gradlew connectedAndroidTest`（设备端测试）。

## 目录

- `app/src/main/java/com/example/study/MainActivity.java` — 启动页
- `app/src/main/res/layout/activity_main.xml` — 主布局
- `app/src/main/AndroidManifest.xml` — 应用配置
- `app/build.gradle.kts` — 模块构建配置
