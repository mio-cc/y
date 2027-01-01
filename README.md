# 译幕

译幕是一款 Android 全屏翻译应用。滚动网页、翻页或切换应用时，译文随可见内容更新。可以覆盖原文、保留双语对照，或在屏幕底部显示字幕。

**[下载译幕 1.0.0 APK](https://github.com/mio-cc/y/raw/refs/heads/main/Yimu-1.0.0.apk)**　·　84.6 MB　·　Android 9 及以上　·　窗口 OCR 需要 Android 14 及以上

<details>
<summary>安装包详情与校验值</summary>

- 包名为 `cn.yimu.translate`，版本号为 `1.0.0`。
- 文件大小为 84,553,946 字节，支持 arm64-v8a、armeabi-v7a、x86 和 x86_64。
- 文件 SHA-256 为 `55503B1237E5FBBE141E3F3947929F2CB51DFF86B63F06971CE628F08D6C9551`。

</details>

## 界面

| 全屏翻译 | 离线词库 | 应用设置 |
| --- | --- | --- |
| ![译幕翻译首页](docs/screenshots/home.png) | ![译幕词库](docs/screenshots/book.png) | ![译幕设置](docs/screenshots/settings.png) |

## 安装和首次使用

1. 下载并打开 APK，按系统提示完成安装。打开「译幕」，默认使用英语 → 简体中文和「本地离线」。
2. 点击「开始全屏翻译」→「同意并前往系统设置」。在无障碍设置的「已安装的应用」或「已下载的应用」中启用「译幕 · 屏幕翻译」。
3. 返回译幕，再次点击「开始全屏翻译」，切换到要阅读的应用。按住浮窗查看原文，松开恢复译文。
4. 轻触浮窗可暂停、停止或排除当前应用。只想翻译一块区域时，选「框选」并拖出范围。切换横竖屏会恢复全屏。

## 选择翻译方式

| 使用场景 | 操作 |
| --- | --- |
| 查询英语单词和短语 | 「词库」内置 753,815 条英汉词条。输入 `machine translation`，点击「查询」即可离线查到「机器翻译」。 |
| 离线阅读完整句子 | 先选好语言，再打开「词库」→「离线句译包」→「下载所需语言包」。首次下载需要网络，完成后选择「本地离线」。 |
| 固定人名和专有名词的译法 | 在「词库」→「添加术语」中保存原文和指定译法。每个语言方向单独保存，整条匹配时优先使用。 |
| 用大模型结合上下文翻译 | 进入「设置」→「大模型接口」，填写兼容 OpenAI Chat Completions 的 HTTPS 服务地址、模型名称及服务商要求的 API 密钥。点击「测试连接」，成功后选择「保存并启用」。 |

可选语言包括英语、简体中文、日语、韩语、法语、德语、西班牙语、意大利语和葡萄牙语。

## 屏幕识别与隐私

- **界面文字**通过无障碍服务读取当前窗口的可见文字和位置。可在「设置」→「跟随速度」选择灵敏、均衡或省电，并在「译文样式」调整字号、配色和背景不透明度。
- **图片与字幕**可在 Android 14 及以上通过「设置」→「识别来源」→「智能识别」或「画面 OCR」识别。系统保护的窗口可能禁止截取。即使使用框选，译幕也要先在本机定位窗口中的文字。
- **数据范围**由翻译引擎决定。离线模式在设备上处理文字和图像。大模型模式将待译文字和匹配的术语发送至所选服务，费用和数据处理方式由服务商决定。窗口图像在本机识别，API 密钥通过 Android Keystore 加密保存。
- **敏感页面**可通过浮窗暂停或排除。译幕会跳过能识别的输入框和密码页面，图像中的敏感内容仍可能被识别为待译文字。可在「设置」→「排除应用」恢复翻译。

## 研究依据

译幕将实时内容更新、界面文字识别、上下文翻译和术语表设计建立在相关研究之上。论文提供方法设计依据，设备表现会因硬件、目标应用和模型而异。

- IWSLT 2020 · *Re-translation versus Streaming for Simultaneous Translation*，讨论实时翻译中流式输出和整句修订的延迟与质量取舍。译幕批量更新当前仍可见的译文，并忽略已离屏内容的过期结果。[论文原文](https://aclanthology.org/2020.iwslt-1.27/)
- CHI 2021 · *Screen Recognition: Creating Accessibility Metadata for Mobile Applications from Pixels*，研究从界面像素补充移动应用的无障碍语义信息。译幕优先使用界面文字，并在支持的 Android 版本上用本机 OCR 补充画面文字。[ACM DOI](https://doi.org/10.1145/3411764.3445186)
- ACL 2023 · *When Does Translation Require Context? A Data-driven, Multilingual Exploration*，研究翻译对上下文的需求。译幕按阅读顺序收集当前可见文本并保留位置。[论文原文](https://aclanthology.org/2023.acl-long.36/)
- EMNLP 2023 · *Document-Level Machine Translation with Large Language Models*，研究使用大语言模型进行文档级翻译。译幕将同屏相关文本组合发送，并将对应译文放回原位置。[论文原文](https://aclanthology.org/2023.emnlp-main.1036/)
- WMT 2023 · *Domain Terminology Integration into Machine Translation: Leveraging Large Language Models*，研究将专业术语纳入机器翻译。译幕会优先应用精确匹配的个人术语，并将相关词条提供给大模型。[论文原文](https://aclanthology.org/2023.wmt-1.82/)

## 构建

项目使用 Java 17、Gradle 8.9 和 Android Gradle Plugin 8.7.3。Windows 用户可将 JDK、Gradle 和 Android SDK 分别放入项目下的 `.tools/jdk/`、`.tools/gradle-8.9/` 和 `.tools/sdk/`。SDK 需要 Android 35 平台和 Build Tools 34.0.0。

在项目根目录打开 PowerShell，运行构建脚本生成签名 APK。

```powershell
.\build.ps1
```

添加 `-Verify` 可在构建时运行单元测试和 Android Lint。

```powershell
.\build.ps1 -Verify
```

首次运行脚本会在 `.tools/signing/` 创建本地签名密钥。自行构建时请妥善保留密钥，后续更新需要使用同一签名。仓库根目录的 `Yimu-1.0.0.apk` 是已签名的发布包。

## 许可

英汉基础词库由 ECDICT 整理而来，按 MIT 许可分发。[词库来源](https://github.com/skywind3000/ECDICT) · [许可全文](app/src/main/assets/ECDICT-LICENSE.txt)

文字识别与离线句译使用 Google ML Kit。[文字识别文档](https://developers.google.com/ml-kit/vision/text-recognition/v2/android) · [设备端翻译文档](https://developers.google.com/ml-kit/language/translation/android)
