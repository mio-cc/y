# 译幕

为 Android 打造的沉浸式全屏翻译应用。阅读时，译文会跟随当前应用的可见内容更新，并显示在原文附近。

[下载 Android 安装包 · v1.0.0](https://github.com/mio-cc/y/raw/refs/heads/main/Yimu-1.0.0.apk) · [浏览源码](https://github.com/mio-cc/y)

安装包大小为 84,553,946 字节，SHA-256 为 `55503B1237E5FBBE141E3F3947929F2CB51DFF86B63F06971CE628F08D6C9551`。最低支持 Android 9，包内包含 arm64-v8a、armeabi-v7a、x86 和 x86_64。

## 界面

| 全屏翻译 | 离线词库 | 应用设置 |
| --- | --- | --- |
| ![译幕翻译首页](docs/screenshots/home.png) | ![译幕词库](docs/screenshots/book.png) | ![译幕设置](docs/screenshots/settings.png) |

## 功能

- **实时跟随屏幕。** 通过 Android 无障碍服务读取前台窗口的可见文字和布局，跟随窗口与滚动变化刷新译文。Android 14 及以上支持本机窗口 OCR，可补充图像和字幕中的文字。
- **适配阅读的译文显示。** 支持原文覆盖、双语对照和底部字幕，可调整字号、背景色和不透明度。浮窗可拖动、暂停、恢复、框选区域和排除应用。
- **本机离线翻译。** 内置 753,815 条英汉基础词库，适合离线查询英语词语和常用词组。可下载 Google ML Kit 语言包，让支持的语言对在设备上离线翻译整句。词库支持个人术语，并在整句匹配时优先应用自定义译法。
- **可选大模型。** 支持兼容 OpenAI Chat Completions 的 HTTPS 接口，由使用者填写服务地址、模型名称和 API 密钥。译幕将当前可见的待译文本及命中的个人术语发往所选服务。屏幕图像留在设备上识别，API 密钥由 Android Keystore 加密保存。
- **多语言。** 界面提供英语、简体中文、日语、韩语、法语、德语、西班牙语、意大利语和葡萄牙语的语言选项。英汉基础词库内置，其余整句翻译需要下载相应离线语言包，或使用已配置的大模型。
- **隐私和控制。** 翻译由使用者手动启动。应用跳过输入框与密码页面，并过滤若干可识别的联系方式、验证码和敏感字符串。可随时暂停、停止或排除当前应用。

## 安装和首次使用

1. 在 Android 9 或更高版本的设备上下载上方 APK。如果系统询问来源权限，请允许当前安装来源安装应用。
2. 打开「译幕」，选择源语言、目标语言和翻译引擎。默认引擎为本机离线模式。
3. 轻触「开始全屏翻译」。系统会打开无障碍设置。找到「译幕 · 屏幕翻译」，手动启用服务，再返回译幕。
4. 再次开始翻译，切换到想阅读的应用。译文会随当前窗口更新。轻触浮窗展开控制，可暂停、切换显示方式、框选区域或停止。

在 Android 14 及更高版本上，可在「设置」中选择智能识别、界面文字或画面 OCR。OCR 会在设备本机处理窗口图像。受系统保护的窗口可能禁止截取。

### 离线句译包

打开「词库」或选择不同语言对后，按需下载 Google ML Kit 所需的语言包。语言包下载需要网络，下载完成后可在本机翻译句子。英汉基础词库无需网络。

### 大模型接口

在「设置」中选择大模型接口，填写兼容 Chat Completions 的 HTTPS 服务地址、模型名称和密钥。服务费用和请求数据的处理方式由所配置的服务商决定。使用者可以随时切回本机离线模式。

## 研究依据

译幕将实时内容更新、界面文字识别、上下文翻译和术语表设计建立在相关研究之上。论文提供方法设计依据，设备表现会因硬件、目标应用和模型而异。

- IWSLT 2020 · *Re-translation versus Streaming for Simultaneous Translation*，讨论实时翻译中流式输出和整句修订的延迟与质量取舍。译幕批量更新当前仍可见的译文，并忽略已离屏内容的过期结果。[论文原文](https://aclanthology.org/2020.iwslt-1.27/)
- CHI 2021 · *Screen Recognition: Creating Accessibility Metadata for Mobile Applications from Pixels*，研究从界面像素补充移动应用的无障碍语义信息。译幕优先使用界面文字，并在支持的 Android 版本上用本机 OCR 补充画面文字。[ACM DOI](https://doi.org/10.1145/3411764.3445186)
- ACL 2023 · *When Does Translation Require Context? A Data-driven, Multilingual Exploration*，研究翻译对上下文的需求。译幕按阅读顺序收集当前可见文本并保留位置。[论文原文](https://aclanthology.org/2023.acl-long.36/)
- EMNLP 2023 · *Document-Level Machine Translation with Large Language Models*，研究使用大语言模型进行文档级翻译。译幕将同屏相关文本组合发送，并将对应译文放回原位置。[论文原文](https://aclanthology.org/2023.emnlp-main.1036/)
- WMT 2023 · *Domain Terminology Integration into Machine Translation: Leveraging Large Language Models*，研究将专业术语纳入机器翻译。译幕会优先应用精确匹配的个人术语，并将相关词条提供给大模型。[论文原文](https://aclanthology.org/2023.wmt-1.82/)

## 构建

项目使用 Java 17、Gradle 8.9 和 Android Gradle Plugin 8.7.3。Windows 构建脚本从项目目录下的 `.tools/` 读取 JDK、Android SDK 和 Gradle，并把工具与构建缓存放在同一目录中。下载和配置构建工具后，在 PowerShell 中运行：

```powershell
.\build.ps1
```

运行完整的本地测试和检查：

```powershell
.\build.ps1 -Verify
```

构建脚本生成发布 APK，并在构建前需要时创建本机签名材料。`.tools/`、签名材料、构建输出和生成的 APK 均由 `.gitignore` 排除在源码提交之外。

## 许可

英汉基础词库附带的许可文本见 [`app/src/main/assets/ECDICT-LICENSE.txt`](app/src/main/assets/ECDICT-LICENSE.txt)。应用使用 Google ML Kit 文字识别和设备端翻译，并使用其各自的服务条款。
