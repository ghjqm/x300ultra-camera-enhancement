# x300ultra相机增强计划

面向国行 vivo X300 Ultra（PD2547）的 LSPosed 模块。当前版本为 **0.5.3**，包名为 `cn.pd2547.x500`。

[下载 0.5.3 测试包](release/X300UltraX500Pro-0.5.3.apk)

## 0.5.1 更新

新增 vivo X300 Pro（PD2502）适配配置，对应原厂相机 16.3.2.62 的 DEX 校验。

## 0.4.4 更新

- 总览显示已选功能数、适配基线、当前设备版本、LSPosed 连接状态和注意事项。
- 推荐配置选择拍照基础风格与两个相册选项。全部开启包含五项影像功能，诊断日志独立控制。全部关闭也会关闭日志。修改后需点“保存配置”，保存前可以撤销。
- 新增相机 16.3.2.55 适配，保留 16.3.2.51。面板已在国行 vivo X300 Ultra（V2547A，OriginOS 7 / Android 17，固件 PD2547B_A_17.1.17.2.W10）上检查，相机为 16.3.2.55，相册为 11.0.8.6。

| 总览 | 拍照 | 录像 | 相册 |
| --- | --- | --- | --- |
| ![总览](release/ui-0.4.4/home.png) | ![拍照](release/ui-0.4.4/photo.png) | ![录像](release/ui-0.4.4/video.png) | ![相册](release/ui-0.4.4/gallery.png) |

[适配信息](release/ui-0.4.4/firmware.png) · [注意事项](release/ui-0.4.4/baseline.png)

## 适配范围

| 应用 | 版本 | 模块开关 |
| --- | --- | --- |
| 原厂相机 `com.android.camera` | 16.3.2.55、16.3.2.51 | 拍照与人文基础风格、坐标无框水印、录像电影风格 |
| 原厂相册 `com.vivo.gallery` | 11.0.8.6 | 全量 bit 风格、晴天风格 |

相机与相册分别核验机型和全部 DEX 的 CRC32。更新系统应用后如出现版本不匹配，请先核对 [Profile.java](src/Profile.java) 中的版本特征。

## 使用

1. 在支持 libxposed API 102 的 LSPosed 环境中安装并启用模块，作用域只选上表中的两个应用。
2. 打开模块面板，确认框架已连接。建议一次只开启一项，保存后强行停止并重开对应应用。
3. 后置相机在“拍照”或“人文”的“风格 → 基础”中选择色彩。录像开关独立控制。坐标水印可能透露拍摄地点，分享前请检查。
4. 遇到预览卡住或输出异常，先关闭对应开关并重开相机。如无法进入，直接在 LSPosed 中停用模块。请用测试素材验证照片、实况、HDR 和录像结果。

## 构建与验证

Windows 环境需要 Python 3、JDK 17、Android SDK Platform 35 和 Build Tools 35.0.0。可通过环境变量 `X500_JDK`、`X500_SDK` 指定本地目录。验证脚本的工具路径在脚本开头。

```powershell
python build.py
.\verify.ps1 -ApkDir 'D:\reference-apks'
```

可追加参数 `-Cam55Apk D:\reference-apks\camera-55.apk` 检查 16.3.2.55。基础验证目录需自行提供相机 16.3.2.51 和相册 11.0.8.6 对应的 `com.android.camera.apk` 和 `com.vivo.gallery.apk`。原厂 APK 和签名密钥均不随仓库提供。首次构建会在当前用户的 LocalAppData 下生成本地测试签名。

## 工程内容

- `src/` 包含模块入口、控制面板、设备校验和照片、录像色彩处理。
- `modern/` 包含现代 Xposed 模块入口与作用域。依赖采用 [libxposed API](https://github.com/libxposed/api) 和 [service](https://github.com/libxposed/service) 102.0.0。
- `assets/videolut/` 包含构建所需的 SDR 和 HLG 色表。移植参考 [x300-camera-pro](https://github.com/z905888415-beep/x300-camera-pro)。
- `tests/` 包含离线测试。离线检查不覆盖实机拍摄效果。

### 安装包 SHA-256

`101D2B0BA8E273EF03C29ED9830DC627070D19C864F33B301916C402DD9738C6`
