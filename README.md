# 智能分类抽屉 (Smart App Drawer)

> 为「强迫症懒人」打造的 **零第三方依赖** Android 智能应用分类抽屉（纯代码约 119KB，含高清赞赏码约 271KB）。  
> 宁细勿粗 · 一应用多标签 · 本地规则 + 流式多并发 AI · 毛玻璃质感

## 截图预览

| 首页与细分分类 | 更多工具 | 设置 |
| :---: | :---: | :---: |
| <img src="docs/screenshot_1.jpg" width="240" alt="首页与细分分类" /> | <img src="docs/screenshot_2.jpg" width="240" alt="更多工具" /> | <img src="docs/screenshot_3.jpg" width="240" alt="设置" /> |

## 核心特性

- **宁细勿粗的分类哲学**：内置外卖、餐饮美食、买菜生鲜、快递物流、政务社保、缴费通信、运动健康、求职招聘、房产租房、数码社区、浏览器等细分规则；AI 默认鼓励新建精准小类，拒绝把不同用途的应用强行塞进「生活服务 / 工具」。
- **一应用多分类（允许重复）**：如 `淘宝闪购 → 外卖 · 购物支付`、`美团 → 外卖 · 餐饮美食`、`交管12123 → 政务社保 · 出行地图`，卡片右上角 `••` 胶囊标识跨类应用。
- **极低成本删改**：长按右侧分类标签即可一键删除 / 重命名 / 合并 / 用 AI 细分重排（多标签应用仅移除该标签，其余归入「其他」）；分类内长按应用可一键移出；支持多选批量管理、AI 预览勾选与一键撤销。
- **极速与轻量**：纯 Android SDK（Java 11）零第三方依赖（纯代码约 **119KB**，含内嵌赞赏二维码约 **271KB**）；支持拼音全拼与首字母搜索（回车直启）。
- **流式并发 AI & 分阶段诊断**：支持 Gemini、DeepSeek、通义千问 DashScope、硅基流动 SiliconFlow、魔搭 ModelScope、本地 Ollama（免 Key）及自定义 OpenAI 兼容接口；多批次时首批先行统一定名，后续 3 路并发，并内置 DNS / TCP / TLS / HTTP 分阶段连接诊断与高置信度 `已知` 规则提示。
- **Google 风格质感**：Google 四色立体渐变矢量图标、双层高光毛玻璃卡片、单行等高自动省略、矢量顶部栏与搜索胶囊、右侧标签字阶分层、Android 12+ 真实壁纸模糊、深浅色自适应、Quick Settings 磁贴、桌面分类小组件与边缘侧滑把手。
- **配置备份**：支持 JSON 导出 / 导入（自动排除 API Key）。

## 权限与隐私说明

| 权限 | 用途 | 是否必需 |
| :--- | :--- | :--- |
| `QUERY_ALL_PACKAGES` | 扫描并展示已安装的可启动应用 | 是（抽屉核心功能） |
| `INTERNET` / `ACCESS_NETWORK_STATE` | 仅在点击「AI 分类」或「测试连接」时请求你配置的接口 | 按需 |
| `REQUEST_DELETE_PACKAGES` | 长按菜单发起应用卸载 | 可选 |
| `PACKAGE_USAGE_STATS` | 提升「常用 / 最近」排序准确度（需用户手动授权） | 可选 |
| `SYSTEM_ALERT_WINDOW` | 启用屏幕边缘侧滑呼出把手（需用户手动授权） | 可选 |

- **API Key 安全**：经 Android Keystore（AES-256-GCM）加密保存于独立文件 `appdrawer_secrets.xml`，已从系统云备份与导出 JSON 中排除。
- **网络安全**：远程接口默认强制 HTTPS，仅 `localhost` / `127.0.0.1` 允许 HTTP。
- **数据边界**：无广告、无弹窗、无统计 SDK、无自建后端；仅在你主动点击「AI 分类」时将待分类应用的名称、包名及本地高置信度规则提示发往你自行配置的接口。

## 下载与校验

- 支持系统：**Android 8.0+**（`minSdk 26`，`targetSdk 35`）
- 当前版本：`v2.1.3`（`com.zhao.appdrawer`）
- 作者官方 Release 签名证书 SHA-256：
  `fe6ef58a4bc345445764cc4c77541f630c1bb333d918db525de6007f6f42c80e`

> 如自行重新生成 keystore 签名，请勿覆盖官方版安装（需先卸载或保持同一签名文件）。

## 从源码构建

需要 JDK 11+ 与 Android SDK（`build-tools 35.0.0`、`platforms/android-35`）：

```bash
export ANDROID_SDK_ROOT=/path/to/android-sdk
export APP_KS_PASS="你的签名密码"
export APP_KS_ALIAS="appdrawer"   # 可选，默认 appdrawer
./build.sh
```

- 构建脚本不会内置任何默认密码；若 `keystore/appdrawer-release.jks` 不存在，将自动生成一份本地签名文件（**切勿提交 `.jks` 文件到 Git 仓库**）。
- 构建产物位于 `dist/智能分类抽屉-v2.1.3.apk`。
- 核心逻辑单元测试：`tests/CoreLogicTest.java`（需配合 `org.json` 实现运行，涵盖 `RuleEngine`、`PinyinHelper` 与 `AiClient` 解析，当前 63 项用例全部通过）。

## 配置自愿赞助 / 捐赠入口

项目保持**完全免费、无广告、无强制弹窗**。你可以同时在 **GitHub 页面** 和 **应用内「更多工具 → 支持作者 / 关于」** 开启自愿支持入口：

1. **GitHub 页面赞助按钮**：编辑 [.github/FUNDING.yml](.github/FUNDING.yml)，取消对应行注释并填入你的 GitHub 用户名 / Buy Me a Coffee / 爱发电链接，并在仓库 Settings → Features 中勾选 **Sponsorships**。
2. **应用内赞赏入口**：
   - 在 [res/values/strings.xml](res/values/strings.xml) 中填入 `github_repo_url`、`sponsor_github_url`、`sponsor_afdian_url`、`sponsor_coffee_url`（留空则自动隐藏对应按钮）。
   - 可选：将微信 / 支付宝赞赏码图片分别命名为 `qr_wechat.png` 和 `qr_alipay.png` 放入 `res/drawable/` 目录后重新运行 `./build.sh`，应用内会自动显示对应赞赏码按钮。
   - **提示**：若在 `README.md` 展示赞赏码，可将图片放在 `docs/` 并在下方引用。

## 支持项目

如果这个小工具帮你省下了找应用的时间，欢迎：

- 点一个 **Star ⭐** 让更多人看到它
- 提交 Issue 反馈误分类应用或建议，或直接给 `assets/default_rules.json` 提 PR
- 通过微信或支付宝自愿请作者喝杯咖啡：

| 微信 | 支付宝 |
| :---: | :---: |
| <img src="docs/qr_wechat.png" width="200" alt="微信赞赏/收款码" /> | <img src="docs/qr_alipay.jpg" width="200" alt="支付宝赞赏/收款码" /> |

## License

[MIT License](LICENSE)
