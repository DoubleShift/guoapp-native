# guoapp-native

Android 原生重写版（Kotlin + Jetpack Compose + Material 3），目标：低内存、低资源、省电、页面清爽。

## 当前状态

- **阶段**：仓库骨架 + 模块提取（Android 工程尚未初始化）
- **模块**：内置 5 个非成人站源模块（见下），首启动自动安装
- **编译**：GitHub Actions（`.github/workflows/build.yml`），手动触发或 push

## 内置模块（非成人）

| id | 名称 | 类型 | 说明 |
|---|---|---|---|
| ikanbot | 爱看机器人 | 电影/剧集 | 全网聚合搜索，多线路 |
| sorani | 青空 | 番剧/动画 | 需登录，滑块验证 |
| guipian | 鬼片 | 恐怖/电视剧/动漫 | 分类浏览 |
| hanxiaoquan | 韩小圈 | 韩剧/电影/综艺 | 分类浏览 |
| taiquan | 泰圈 | 泰剧/华语/短剧 | 自定义加密协议 |

模块源码与 SHA-256 校验值见 `modules/index.json`，上游为公开的 `guoapp-modules/index`。

> 成人内容模块（adult: true）不在内置范围。限制级遮罩机制保留，但需用户自行安装可信来源模块。

## 技术栈（规划）

- Kotlin + Jetpack Compose + Material 3
- Media3 / ExoPlayer（单一播放内核，无 mpv）
- Room / DataStore（本地数据）
- WorkManager（低频后台任务）
- 不引入 Flutter、React Native、重框架

## 构建

GitHub Actions 自动编译 debug APK。本地构建需 Android SDK + JDK 17：

```bash
./gradlew assembleDebug
```

## 隐私

- 不注入更新/统计/模块云更新服务器地址
- 模块只能访问其清单声明的域名（goja 沙箱强制）
- 诊断日志仅本地

## 许可

GPL-3.0（上游 guoapp 为 GPL-3.0）。模块源码版权归各模块作者。
