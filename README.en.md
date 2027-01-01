# Smart App Drawer （智能分类抽屉）

<p align="center">
  <strong>A zero-dependency Android AI app drawer for people who hate digging through 200+ apps</strong><br />
  Fine-grained, never coarse · One app, many labels · Local rules + streaming 3-way concurrent AI · Google four-color frosted-glass UI
</p>

<p align="center">
  <a href="https://github.com/feiflyfly/SmartAppDrawer/stargazers"><img src="https://img.shields.io/github/stars/feiflyfly/SmartAppDrawer?style=flat-square&logo=github&color=FBBC04" alt="GitHub Stars" /></a>
  <a href="https://github.com/feiflyfly/SmartAppDrawer/releases"><img src="https://img.shields.io/github/v/release/feiflyfly/SmartAppDrawer?style=flat-square&color=1A73E8&label=release" alt="Latest Release" /></a>
  <img src="https://img.shields.io/badge/Android-8.0%2B%20(API%2026--35)-34A853?style=flat-square&logo=android&logoColor=white" alt="Android 8.0+" />
  <img src="https://img.shields.io/badge/APK-~225KB-4285F4?style=flat-square" alt="APK ~225KB" />
  <a href="LICENSE"><img src="https://img.shields.io/github/license/feiflyfly/SmartAppDrawer?style=flat-square&color=EA4335" alt="MIT License" /></a>
</p>

<p align="center">
  <a href="README.md">简体中文</a> · <strong>English</strong>
</p>

<p align="center">
  <a href="https://github.com/feiflyfly/SmartAppDrawer/releases/tag/v2.6.8"><strong>⬇️ Download APK v2.6.8 (233KB, free &amp; open source)</strong></a>
</p>

---

## Why you need it

100+ or 200+ apps on your phone, and finding one feels like mining your home screen?

| | Traditional drawer / folders | SmartAppDrawer |
| :--- | :--- | :--- |
| **Category granularity** | Manual dragging; auto-sorters dump food delivery, social security, bills and job hunting into one "Life Services" bucket | **Fine-grained, never coarse**: AI + local rules split out precise sub-categories (food delivery, government & social security, bills & telecom, …) |
| **Cross-purpose apps** | One app, one folder — endless dithering | **One app, many labels**: e.g. `Taobao Flash → Food Delivery + Shopping & Payment`, marked with a `••` badge |
| **Summon & find** | Back to home → swipe pages → open folder → scan icons | **Edge floating window: one tap to open** + **pinyin / initials search** (type `zfb`, launch Alipay instantly) |
| **Fixing mistakes** | Drag things around | **Long-press a category label** to delete / rename / merge in one tap |
| **Size & purity** | Tens of MB, recommendation slots, splash ads, analytics SDKs | **Pure native Java 11 · zero third-party dependencies** (~119KB code, ~209KB total), no ads, zero tracking |
| **AI & privacy** | No AI, or forced upload to a vendor cloud | **Bring your own key / local Ollama with no key**, Keystore **AES-256-GCM** hardware encryption, excluded from cloud backup |

## Screenshots

<p align="center">
  <img src="docs/demo.gif" width="320" alt="SmartAppDrawer demo: edge floating window, streaming AI classification, pinyin initials search" />
  <br />
  <sub>▲ Demo (8.4s loop): <b>① Edge floating window, one tap to open</b> → <b>② Streaming AI breaks up the "Life Services" mess (multi-label)</b> → <b>③ Type <code>zfb</code> to launch Alipay</b></sub>
</p>

| Home (Frosted wallpaper + Smartisan grid) | Settings · Appearance | Settings · Rules & Data |
| :---: | :---: | :---: |
| <img src="docs/screenshot_1.jpg" width="240" alt="Home (Frosted wallpaper + Smartisan grid)" /> | <img src="docs/screenshot_2.jpg" width="240" alt="Settings · Appearance" /> | <img src="docs/screenshot_3.jpg" width="240" alt="Settings · Rules & Data" /> |

## Supported AI providers

7 built-in presets, all over the standard OpenAI-compatible protocol with streaming SSE, automatic fallback and 4-stage connection diagnostics:

| Preset | Default model | Notes |
| :--- | :--- | :--- |
| **Gemini** | `gemini-3.1-flash-lite` | Google OpenAI-compatible endpoint, auto-adapts `reasoning_effort` |
| **DeepSeek** | `deepseek-chat` | Strips `<think>` blocks and Markdown fences automatically |
| **Qwen (DashScope)** | `qwen-turbo` | Alibaba Cloud compatible mode, fast, strong on Chinese apps |
| **SiliconFlow** | `Qwen/Qwen2.5-7B-Instruct` | Low-latency hosting |
| **ModelScope** | `Qwen/Qwen2.5-7B-Instruct` | Developer community, free-tier friendly |
| **Local Ollama (no key)** | `qwen2.5:7b` | Direct to `http://127.0.0.1:11434/v1`, fully offline |
| **Custom OpenAI-compatible** | Your choice | OpenAI, OpenRouter, Groq, vLLM, LM Studio, any compatible service |

## Core features

- **Fine-grained philosophy**: built-in rules for food delivery, dining, groceries, logistics, government & social security, bills, fitness, jobs, housing, tech communities, browsers and more; AI is encouraged to create precise new categories instead of forcing everything into "Life Services / Tools".
- **One app, many categories**: e.g. `Meituan → Food Delivery · Dining`, `Chrome → Google · Browser`, with a `••` capsule badge for cross-category apps.
- **Cheap to fix**: long-press a category label to delete / rename / merge / AI-refine it; long-press an app to remove it from a category; multi-select batch management, AI preview with checkboxes, one-tap undo.
- **Fast & tiny**: pure Android SDK (Java 11), zero third-party dependencies (~119KB code, ~209KB with compressed WebP sponsor codes); search runs across **all** apps by default, with full-pinyin and initials search, Enter to launch.
- **Streaming concurrent AI & diagnostics**: first batch fixes category naming (no "Food Delivery / Food Delivery Service" splits), then **3-way concurrency**; built-in DNS / TCP / TLS / HTTP diagnostics and high-confidence `known:` rule hints.
- **Google-style visuals & presets**: four-color gradient vector icons, double-highlight frosted-glass cards, Android 12+ real wallpaper blur, light/dark adaptive; built-in "Best Visual (default) / Wallpaper Frosted / Minimal Pure" presets with one-tap restore.
- **Ergonomic edge floating window & widgets**: Quick Settings tile, home-screen category widgets, and an edge floating window at a comfortable right-thumb position (64% down the right edge, 35% opacity, 88×5dp, 16dp minimum touch zone) — one tap to open, fast and handy, with live preview and adjustable color, opacity, length and width.
- **Backup**: JSON export / import (API keys excluded automatically).

## Permissions & privacy

| Permission | Purpose | Required |
| :--- | :--- | :--- |
| `QUERY_ALL_PACKAGES` | Scan and list launchable installed apps | Yes (core drawer function) |
| `INTERNET` / `ACCESS_NETWORK_STATE` | Only when you tap "AI Classify" or "Test Connection" | On demand |
| `REQUEST_DELETE_PACKAGES` | Uninstall from long-press menu | Optional |
| `PACKAGE_USAGE_STATS` | Better "Frequent / Recent" ordering (manual grant) | Optional |
| `SYSTEM_ALERT_WINDOW` | Edge floating window, one tap to open (manual grant) | Optional |

- **API key safety**: encrypted with Android Keystore (AES-256-GCM) in a separate file `appdrawer_secrets.xml`, excluded from system cloud backup and JSON export.
- **Network safety**: remote endpoints must use HTTPS; only `localhost` / `127.0.0.1` may use HTTP.
- **Data boundary**: no ads, no popups, no analytics SDK, no backend of our own. Only when you tap "AI Classify" are app names, package names and local high-confidence rule hints sent to the endpoint **you** configured.

## Download & verification

👉 **[Download the latest APK (v2.6.8)](https://github.com/feiflyfly/SmartAppDrawer/releases/tag/v2.6.8)**

- System: **Android 8.0+** (`minSdk 26`, `targetSdk 35`)
- Current version: `v2.6.8` (`com.zhao.appdrawer`, ~**233KB**, in-place upgrade from `v2.0–v2.6.7`, settings kept)
- Official release signing certificate SHA-256:
  `fe6ef58a4bc345445764cc4c77541f630c1bb333d918db525de6007f6f42c80e`

> If you build and sign with your own keystore, do not install over the official build (uninstall first, or keep the same signing file).

## Build from source

Requires JDK 11+ and Android SDK (`build-tools 35.0.0`, `platforms/android-35`):

```bash
export ANDROID_SDK_ROOT=/path/to/android-sdk
export APP_KS_PASS="your keystore password"
export APP_KS_ALIAS="appdrawer"   # optional, default appdrawer
./build.sh
```

## Roadmap

### Done (v2.6.8)
- [x] **Pure-Transparent preset, shared local wallpaper & 4-step onboarding (v2.6.4–v2.6.8)**: added zero-mask / zero-border `纯透壁纸` preset with dark-shadowed white labels; upgraded `WallpaperBlurHelper` into a unified opaque engine shared across `壁纸透视` (StackBlur) and `纯透壁纸` (sharp original) so one pick works across all presets with zero ColorOS ghosting/black-halo flashes; replaced legacy dialogs with a modern 4-step bottom-sheet `OnboardingSheetHelper`
- [x] **Offline StackBlur wallpaper, 120Hz crossfade & ClearGridView (v2.6.0–v2.6.3)**: zero-dep, permission-free `WallpaperBlurHelper` (~11ms StackBlur), in-place 220ms `CrossfadeBackgroundDrawable`, and `ClearGridView` per-frame clear eliminating immediate-scroll double-icon ghosting
- [x] **SplashScreen & ghost-free transitions (v2.5.1–v2.5.6)**: `ClearRootLayout` (`PorterDuff.Mode.SRC` / `CLEAR`), transparent Android 12+ SplashScreen, and permanent removal of `FLAG_BLUR_BEHIND`
- [x] **Modular 4-tab grouped card Settings & More Tools bottom sheets (v2.5.0)**: extracted `SettingsSheetHelper`
- [x] Pure native Java 11, zero dependencies; Google four-color vector icons, double frosted glass
- [x] Fine-grained multi-label categories, streaming 3-way concurrent AI, `known:` rule hints
- [x] Search across all apps by default; visual presets with one-tap restore
- [x] Edge floating window one-hand optimization (live preview, adjustable), widgets, Quick Settings tile, 4-stage network diagnostics
- [x] WebP sponsor codes (~33KB in package), Keystore AES-256-GCM, JSON import/export

### Planned
- [ ] More AI presets (Claude / Volcengine Ark / Zhipu GLM) and `/models` auto-fetch
- [ ] Bigger offline rule dictionary to cut first-run AI token use
- [ ] Material You dynamic color, category icon customization, haptics
- [ ] New-app incremental prompts and encrypted WebDAV config sync
- [ ] English UI, TalkBack labels, large-font layout
- [ ] GitHub Actions builds/tests, category-rule PR template

> Want a feature? Open an [Issue](https://github.com/feiflyfly/SmartAppDrawer/issues) or PR `assets/default_rules.json` directly!

## Support the project

SmartAppDrawer is free and open source. If it saves you time, a ⭐ Star is the best support. You can also use the **Sponsor** button at the top of this repo.

## License

[MIT](LICENSE)
