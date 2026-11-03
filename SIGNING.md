# ZYNotificationHistory 发布签名说明

## 方案

三个 ZY 系列 Android 应用（ZYEmail / RemoteFileManager / ZYNotificationHistory）共用同一个**固定发布 keystore**，保证：

- 同一应用的所有版本签名一致 → 用户可以稳定地覆盖安装与升级
- 版本号 / versionCode 在 `app/build.gradle` 中固定，不随构建变化
- 签名证书 SHA-256（校验值）在每次 Release 的 Step Summary 中输出，应恒定不变：

```
52:C7:67:37:D2:2A:A3:E7:F2:BF:1A:C9:8E:9F:DB:5F:D4:77:60:34:61:22:64:E6:83:21:3C:44:D2:70:A1:B4
```

## Debug 包签名（CI）

CI 中 `assembleDebug` 产出的 debug 包**同样使用上面的固定签名**（Secret 注入后，
`debug` buildType 自动挂上 `signingConfigs.release`），因此：

- debug 包与 release 包可以互相覆盖安装升级
- 每次构建的 debug 包签名一致，不再依赖 runner 随机生成的调试密钥
- Secret 未配置时 CI 会告警并退回随机调试签名（不阻塞质量门）
- 每次 CI 的 Step Summary 会输出当前包的签名证书 SHA-256，应恒等于上面的固定值

## keystore 与 Secrets 的关系

- keystore 原件由仓库所有者本地保管（**不要提交进仓库**）
- CI 通过 4 个 Actions Secrets 使用它（已配置）：
  - `KEYSTORE_BASE64` — keystore 的 base64 编码
  - `KEYSTORE_PASSWORD` / `KEY_ALIAS`（`zy_release`）/ `KEY_PASSWORD`

## 更换机器 / 丢失 Secret 时重新配置

```bash
# 1. 用本地备份的 keystore 重新生成 base64
base64 -w0 zy-release.keystore > keystore.b64

# 2. 重新写入 Secrets（gh 已登录时）
gh secret set KEYSTORE_BASE64 --repo zhengyang3552/ZYNotificationHistory < keystore.b64
gh secret set KEYSTORE_PASSWORD --repo zhengyang3552/ZYNotificationHistory --body "<密码>"
gh secret set KEY_ALIAS --repo zhengyang3552/ZYNotificationHistory --body "zy_release"
gh secret set KEY_PASSWORD --repo zhengyang3552/ZYNotificationHistory --body "<密码>"
```

## 统一的构建产物（CI）

CI 只产出**一个**可安装包 —— `assembleRelease` 的正式构建：

- debug 变体只用于跑单测 / lint，不再单独出包，所以不存在「debug 包和正式包不一样」
- debug / release 共用同一 `signingConfig`、同一 `versionCode` / `versionName`，
  任意两个 CI 包之间都能互相覆盖安装
- 签名方案 v1 + v2 + v3 全开（v1 兜底老系统与部分第三方安装器）

版本号规则（`app/build.gradle`）：

```
versionCode = 7 + GITHUB_RUN_NUMBER   // 单调递增，避免同版本号 / 降级装不上
versionName = tag 名（tag 构建）或 0.0.1（分支构建）
```

产物获取方式：

| 来源 | 说明 |
| --- | --- |
| `main` 分支 push 后的 `ci-latest` 预发布 | 直链，永远指向最新构建：`https://github.com/zhengyang3552/ZYNotificationHistory/releases/download/ci-latest/ZYNotificationHistory-latest.apk` |
| Actions 运行页的 artifact | 是 zip，需解压出 `ZYNotificationHistory-latest.apk` 再安装 |
| `v*` 标签 | 正式 Release，包名 `ZYNotificationHistory-<tag>.apk` |

## 发版流程

1. （可选）更新 `app/build.gradle` 里的 `versionName` 基线；`versionCode` 由 CI 自动递增，无需手改
2. 提交并打 `v*` 标签推送，CI 的 release job 自动构建签名包并发布到 GitHub Releases
3. 在 Release 的 CI Step Summary 里核对签名指纹是否仍为上面的固定值

## 本地构建

不设置 `KEYSTORE_PATH` 时本地可正常构建（release 为 unsigned，仅供验证编译）。
需要本地出签名包时：

```bash
export KEYSTORE_PATH=/path/to/zy-release.keystore
export KEYSTORE_PASSWORD="<密码>"
export KEY_ALIAS=zy_release
export KEY_PASSWORD="<密码>"
./gradlew assembleRelease   # 或 gradle :app:assembleRelease
```
