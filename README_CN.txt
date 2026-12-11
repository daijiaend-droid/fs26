FS26 GAR 工具 - Android 项目 0.3.0-alpha

本版新增/调整：
- 中文 Android 界面
- Android 系统文件选择器选择 dataS.gar
- Rust JNI 原生 GAR 读取桥接层
- GAR 内部目录列表、文件名搜索
- XML/Lua 文件类型过滤
- 单文件提取并预览 XML/Lua/TXT/JSON/I3D（预览上限 256 KiB）
- 批量提取当前列表中全部文件
- 拒绝绝对路径、.. 等路径穿越条目
- 批量提取进度提示

重要兼容性说明：
- 原生层使用 Paint-a-Farm/gar-lib（MIT，Rust，只读 GAR/DLC 库）。
- 上游 README 声明功能为只读访问、自动密钥检测、glob 匹配；没有写入/重新打包 API。
- 上游公开资料没有明确声明支持 FS26。用户样本的可见标识为 GAR，版本字段为 4；只有在真实 ARM64 设备上成功解析目录并成功提取、校验文件内容，才能判定 FS26 兼容。
- 重新打包未实现。不能把普通 ZIP 打包冒充 GAR 打包。后续必须研究并实现索引、加密、填充、压缩及数据布局重建，并用游戏可读性验证。
- 本目录是 Android Studio 项目源码，不是 APK。当前构建环境没有 Android SDK/NDK、Gradle、Rust/Cargo，无法在此处编译安装包。

构建环境：
1. 安装 Android Studio、Android SDK 35、Android NDK、Rust stable。
2. 安装 cargo-ndk：cargo install cargo-ndk
3. 在 native 目录执行：
   cargo ndk -t arm64-v8a -o ../app/src/main/jniLibs build --release
4. 用 Android Studio 打开项目根目录，等待 Gradle 同步，再执行 Build > Build APK(s)。
5. 安装 APK，选择原版 dataS.gar。确认目录列表、XML/Lua 单文件提取和批量提取。
6. 将实际运行日志和提取失败提示发回，以便适配 FS26。

依赖：
https://github.com/Paint-a-Farm/gar-lib

注意：当前 Cargo.toml 使用 git main 分支；若上游 API 变化，构建时可能需要锁定已验证的 commit。

自动云端编译（无需在手机安装 Android SDK）：
1. 将整个项目上传到你自己的 GitHub 仓库，默认分支命名为 main。
2. 打开仓库的 Actions 页面，选择 “Build FS26 GAR Tool APK”。
3. 点击 Run workflow，等待任务结束。
4. 在成功的运行记录底部 Artifacts 下载 FS26-GAR-Tool-debug-apk。
5. 下载 ZIP 并解压，安装其中的 APK。

注意：云端构建仍可能因 gar-lib 上游 API/Android NDK 兼容问题失败；失败时请把 Actions 的完整错误日志发回。即使 APK 编译成功，也只代表应用成功构建，不代表 FS26 dataS.gar 已经解包成功。当前项目仍未实现 GAR 重新打包。
