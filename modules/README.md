# 模块索引

本目录存放从公开 `guoapp-modules/index` 提取的非成人模块元数据。

- `index.json` — 模块清单 + SHA-256 校验值（构建时校验）
- 模块源码上游：各 `guoapp-modules/<id>` 公开仓库，按 tag 拉取

## 为何不内置源码

模块 `main.js` 由 goja 沙箱在运行时加载，沙箱强制域名白名单。
构建时从上游按 SHA-256 校验拉取，避免源码重复维护与许可混淆。

## 安全边界

- 模块只能访问 `manifest.hosts` 声明的域名
- 模块状态按 ID 隔离（`host.loadState/saveState`）
- 无文件系统、无 OS 能力暴露
- 社区模块未经收录校验，安装前请确认来源可信
