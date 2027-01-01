# 编译与测试

本项目使用原生 Android SDK 工具链，无需 Gradle。下列命令在项目根目录执行。

## 离线检查

安装 JDK 21 与 PowerShell 7，确认 `java`、`javac` 在 PATH 中。

```powershell
./checks/offline.ps1
```

脚本只编译数据解析和时间计算代码。44 项检查覆盖号码范围、重复红球、公告不一致、错误日期、跨年、早八点边界、延迟补发和重复提醒。样例以最小化的 HTML 片段保存在 [Check.java](../checks/Check.java)，无需连接网站。

## 在 Windows 上构建 APK

安装 Android SDK Platform 35 和 Build Tools 35.0.0，设置 `ANDROID_HOME` 指向 SDK 根目录，确保 JDK 的 `jar` 和 `keytool` 也可用。

```powershell
./build.ps1
```

也可以通过 `-Tools` 指定包含 aapt2.exe 的目录，通过 `-Platform` 指定 android.jar 的路径。脚本依次编译资源和 Java 源码、生成 DEX、对齐、签名、验签，生成 `release/SsqReminder-1.2.0.apk`。

第一次运行会在本机的 `signing/` 目录创建独立的测试签名和密码文件。请妥善保管，不要上传。自行编译的 APK 与 Releases 中的 APK 签名不同，不能相互覆盖安装。建议在独立测试设备或模拟器上运行自编译版本。

## Android 测试

先完成 APK 构建，再安装 Maven 3.9。以下命令会下载 Robolectric 和两个 Android SDK 测试镜像，需预留足够空间。

```powershell
mvn -f checks/pom.xml dependency:copy-dependencies "-DoutputDirectory=$PWD/work/deps"
mvn -f checks/pom.xml dependency:copy "-Dartifact=org.robolectric:android-all-instrumented:6.0.1_r3-robolectric-r1-i7" "-DoutputDirectory=$PWD/work/deps"
./checks/test.ps1
```

已有依赖可通过 `-DepsDir` 指定目录。若 Android SDK 安装在其他位置，可同时传入 `-Platform`。测试使用本地 Robolectric 镜像。首页集成测试会联网查询福彩官网，网站不可达时可能失败。

[AppTest.java](../checks/AppTest.java) 在 API 23 和 35 上分别测试两组行为，包含首页、测试通知、早间提醒、去重、持久任务和离线备用任务。实机验证还应检查系统通知类别、锁屏展示和后台省电策略。自动化测试无法保证每款手机都能准点送达。
