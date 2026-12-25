# x300ultra相机增强计划

面向国行 vivo X300 Ultra（PD2547）的 LSPosed 模块。当前版本为 **0.4.1**，包名为 `cn.pd2547.x500`。

[下载 0.4.1 测试包](release/X300UltraX500Pro-0.4.1.apk)

## 适配范围

| 应用 | 版本 | 模块开关 |
| --- | --- | --- |
| 原厂相机 `com.android.camera` | 16.3.2.51 | 拍照与人文基础风格、坐标无框水印、录像电影风格 |
| 原厂相册 `com.vivo.gallery` | 11.0.8.6 | 全量 bit 风格、晴天风格 |

相机与相册分别核验机型和全部 DEX 的 CRC32。更新系统应用后如出现版本不匹配，请先核对 [Profile.java](src/Profile.java) 中的版本特征。

## 使用

1. 在支持 libxposed API 102 的 LSPosed 环境中安装并启用模块，作用域只选上表中的两个应用。
2. 打开模块面板，确认框架已连接。建议一次只开启一项，保存后强行停止并重开对应应用。
3. 后置相机在“拍照”或“人文”的“风格 → 基础”中选择色彩。人文模式另有“人文银盐”。录像开关独立控制。
4. 遇到预览卡住或输出异常，先关闭对应开关并重开相机。如无法进入，直接在 LSPosed 中停用模块。请用测试素材验证照片、实况、HDR 和录像结果。

## 构建与验证

Windows 环境需要 Python 3、JDK 17、Android SDK Platform 35 和 Build Tools 35.0.0。可通过环境变量 `X500_JDK`、`X500_SDK` 指定本地目录。验证脚本的工具路径在脚本开头。

```powershell
python build.py
.\verify.ps1 -ApkDir 'D:\reference-apks'
```

验证目录需自行提供对应版本的 `com.android.camera.apk` 和 `com.vivo.gallery.apk`。原厂 APK 和签名密钥均不随仓库提供。首次构建会在当前用户的 LocalAppData 下生成本地测试签名。

## 工程内容

- `src/` 包含模块入口、控制面板、设备校验和照片、录像色彩处理。
- `modern/` 包含现代 Xposed 模块入口与作用域。依赖采用 [libxposed API](https://github.com/libxposed/api) 和 [service](https://github.com/libxposed/service) 102.0.0。
- `assets/videolut/` 包含构建所需的 SDR 和 HLG 色表。移植参考 [x300-camera-pro](https://github.com/z905888415-beep/x300-camera-pro)。
- `tests/` 包含离线测试。离线检查不覆盖实机拍摄效果。

### 安装包 SHA-256

`14317C76D8F7AA575E027F5AB838330F538DE2CE9F4CFEC41992288DA456A9C2`
