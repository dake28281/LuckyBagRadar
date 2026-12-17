# 福袋雷达 · LuckyBagRadar

一款用来**搜寻抖音直播间正在进行中的福袋抽奖**的 Android App。首页聚合展示带福袋的直播间，点进详情页可以看福袋奖品分类、开奖倒计时、当前参与人数、中奖名单，并一键跳转抖音直播间观看/参与。

> 默认使用**抖音直播网页端实时数据**（无需登录）：实时扫描正在发福袋的直播间，展示真实标题、主播、头像、粉丝数与在线人数；接口不可用时自动回退到内置演示数据。

> 技术栈：Kotlin + Jetpack Compose（Material 3）+ Navigation Compose + Coroutines/StateFlow，minSdk 26 / targetSdk 35，单 Activity 纯 Compose 架构。

## 下载安装

- 签名 Release APK：前往 [Releases](https://github.com/dake28281/LuckyBagRadar/releases) 下载 `LuckyBagRadar-vX.Y.Z-release.apk`
- 推送 `v*` 标签后，`.github/workflows/release.yml` 会自动构建带签名的 Release APK 并创建 GitHub Release

## 界面截图

| 首页（直播间列表） | 分类筛选 | 直播间详情 · 顶部 | 详情 · 福袋与中奖名单 |
| --- | --- | --- | --- |
| <img src="docs/screenshots/01_home.png" width="240"/> | <img src="docs/screenshots/02_home_filtered_beauty.png" width="240"/> | <img src="docs/screenshots/03_detail_top.png" width="240"/> | <img src="docs/screenshots/04_detail_winners.png" width="240"/> |

真实数据模式（顶部为「实时数据」徽标）：

| 实时首页 | 仅有福袋信号（未返回明细） | 拿到完整福袋明细 |
| --- | --- | --- |
| <img src="docs/screenshots/06_real_home.png" width="240"/> | <img src="docs/screenshots/07_real_detail_unknown.png" width="240"/> | <img src="docs/screenshots/08_real_detail_known.png" width="240"/> |

截图由 `ScreenshotTest`（Robolectric 原生图形渲染）在 JVM 上真实渲染导出，见下文「测试」。

## 功能对照

| 需求 | 实现位置 | 说明 |
| --- | --- | --- |
| 1. 主页面显示直播间列表 | `ui/home/HomeScreen.kt` | LazyColumn 卡片列表，支持「即将开奖 / 人气优先」排序，含「即将开奖」置顶逻辑 |
| 2. 标题、主播昵称、头像、粉丝数、在线人数 | `HomeScreen.kt` 的 `RoomCard`、`DetailScreen.kt` 的 `RoomHeader` | 头像为按种子生成的渐变头像 + 昵称首字，带「直播中」角标；数字自动格式化为 `8.2万` / `1,286` |
| 3. 点击直播间展开详情页，可进入直播间观看 | `ui/detail/DetailScreen.kt`、`util/DouyinNavigator.kt` | 已安装抖音优先走 `snssdk1128://live?room_id=xxx` 深链唤起，否则用浏览器打开 `https://live.douyin.com/{webRid}`，都失败时自动复制链接；另提供「复制直播间链接」按钮 |
| 4. 福袋奖品分类筛选 | `ui/components/Components.kt` 的 `CategoryFilterRow` | 首页按分类过滤直播间，详情页按分类过滤该直播间的福袋；8 个奖品分类：手机数码 / 美妆护肤 / 美食生鲜 / 服饰鞋包 / 虚拟卡券 / 游戏周边 / 现金红包 / 家居百货 |
| 5. 福袋倒计时 | `OngoingPanel`、`CountdownPill` | 每秒刷新，列表页显示最近一个福袋的倒计时胶囊，详情页大号等宽数字；≤60 秒变红提醒；归零后自动切换为「已开奖」 |
| 7. 福袋当前参与人数 | `OngoingPanel` / `DrawnPanel` | 每秒模拟增长（演示数据），同时展示中奖率与抽取人数 |
| 8. 福袋中奖名单 | `WinnersSection` | 已开奖福袋展示中奖用户（脱敏昵称 + 头像 + 奖品）；进行中的福袋显示「开奖后公布」及抽取规则 |
| 9. 福袋当前参与人数 | 同第 7 条 | 详情页进行中/已开奖卡片均展示参与人数 |

## 项目结构

```
LuckyBagRadar/
├── app/src/main/java/com/dake/luckybagradar/
│   ├── LuckyBagApp.kt              # Application + 简单依赖容器（AppContainer）
│   ├── MainActivity.kt             # 单 Activity，edge-to-edge
│   ├── data/
│   │   ├── Models.kt               # LiveRoom / LuckyBag / Winner / PrizeCategory 等模型
│   │   ├── LiveRoomDataSource.kt   # 数据源接口 + WinnerFactory（中奖名单生成）
│   │   ├── MockLiveRoomDataSource.kt  # 内置 16 个直播间、37 个福袋的演示数据
│   │   ├── DouyinWebDataSource.kt   # 抖音直播网页端实时数据源（真实房间 + 福袋信号/明细解析）
│   │   └── LuckyBagRepository.kt   # 状态仓库：拉取数据 + 每秒心跳（参与人数增长、倒计时归零自动开奖）
│   ├── ui/
│   │   ├── LuckyBagNavHost.kt      # 导航：home → room/{roomId}
│   │   ├── theme/                  # 深色主题、配色（抖音红 / 青 / 琥珀）
│   │   ├── components/             # 头像、分类标签、渐变按钮、倒计时胶囊等通用组件
│   │   ├── home/                   # HomeViewModel + HomeScreen
│   │   └── detail/                 # DetailViewModel + DetailScreen
│   └── util/
│       ├── Formatters.kt           # 数字/倒计时/中奖率/昵称脱敏格式化
│       └── DouyinNavigator.kt      # 跳转抖音直播间 / 网页版 / 复制链接
├── app/src/test/.../ScreenshotTest.kt  # Robolectric 截图测试
└── .github/workflows/              # build.yml：构建 Debug APK 并上传产物；release.yml：标签触发签名 Release
```

## 构建与运行

```bash
# 需要 JDK 17+ 与 Android SDK（Platform 35 / Build-Tools 35.0.0）
./gradlew assembleDebug          # 输出 app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest --tests "*ScreenshotTest*"   # 渲染界面截图到 /tmp/shots
```

- 直接安装：把根目录的 `LuckyBagRadar-v0.1.0-debug.apk` 传到手机安装即可（Debug 签名）。
- 推送到 GitHub `main` 分支后，Actions 会自动构建并上传 `LuckyBagRadar-debug-apk` 与 `screenshots` 两个产物。

### Release 签名

本地签名配置放在根目录的 `keystore.properties`（已被 `.gitignore` 忽略，**不要提交到仓库**）：

```properties
storeFile=release-keystore.jks
storePassword=******
keyAlias=luckybagradar
keyPassword=******
```

```bash
./gradlew assembleRelease        # 输出 app/build/outputs/apk/release/app-release.apk（已签名）
```

CI 签名通过仓库 Secrets 读取：`KEYSTORE_BASE64`（jks 的 base64）、`KEYSTORE_PASSWORD`、`KEY_ALIAS`、`KEY_PASSWORD`。推送 `v*` 标签即可触发 `Release` 工作流，自动校验签名并创建 GitHub Release。

## 数据源说明（重要）

### 默认真实数据：`DouyinWebDataSource`

不依赖任何第三方服务，直接请求抖音直播网页端（`live.douyin.com`，公开可访问、无需登录）：

1. **发现福袋直播间**：连续拉取 `GET https://live.douyin.com/webcast/feed/`（每轮约 20 个直播间，3 轮去重合并），
   仅保留 `others.web_enter_benefit_point_data.has_ongoing_lottery == true` 的直播间。
   房间标题、主播昵称、抖音号、头像、粉丝数、在线人数均为接口返回的真实字段。
2. **福袋明细**：对带福袋的房间调用 `GET https://live.douyin.com/webcast/lottery/melon/lottery_info/`，
   若返回 `lottery_info`，解析真实奖品名、开奖时间、参与人数（`candidate_num`）、奖品份数、参与条件（口令/粉丝团等）。
3. **实时刷新**：仓库每 60 秒自动重新扫描一次；前台点击刷新按钮立即重扫；真实模式不做任何人数模拟增长。

**平台限制（如实展示，不伪造数据）**：

- 未登录态下，`lottery_info` 多数情况返回空对象，此时只能确认真实房间「正在发福袋」，
  界面会显示「福袋进行中 · 点击进直播间查看」，进入详情后引导跳转直播间，**不编造奖品、倒计时和参与人数**（对应 `LuckyBag.detailAvailable = false`）。
- 抖音网页端不公开福袋中奖名单，已开奖福袋会提示「中奖名单以抖音直播间内公布为准」。
- 若 Feed 请求失败或当前没有带福袋的直播间，会自动回退到内置演示数据，并在顶部显示「演示数据」徽标。
- 想关闭真实数据、只用演示数据：把 `app/build.gradle.kts` 中 `USE_REAL_DOUYIN_DATA` 改为 `false`。

### 演示数据：`MockLiveRoomDataSource`

- 每次启动/刷新以当前时间为基准生成 16 个直播间、37 个福袋（25 个进行中 + 12 个已开奖）；
- 仓库每秒心跳：参与人数缓慢增长，倒计时归零的福袋会自动变为「已开奖」并生成中奖名单，可完整体验整个交互链路（仅在演示模式下生效）。

## 测试

`ScreenshotTest` 使用 Robolectric（`@GraphicsMode(NATIVE)`）在 JVM 上真实渲染 Compose 界面并导出 PNG，不需要模拟器或真机：

- `homeScreen`：首页列表
- `homeFilteredByBeautyCategory`：点击「美妆护肤」分类后的筛选结果
- `detailScreen`：直播间详情页顶部、滚动后的已开奖福袋与中奖名单

- `ScreenshotTest`：演示数据模式界面（首页、筛选、详情）
- `RealDataScreenshotTest`：真实数据模式界面（实时首页、福袋信号详情、完整明细详情）
- `DouyinWebDataSourceTest`：Feed 过滤、福袋 JSON 解析、奖品分类与计数解析的单元测试

由于界面有每秒跳动的倒计时，测试里关闭了时钟自动推进（`autoAdvance = false`）并手动 pump 主线程 Looper。

## 后续可以做的

- 支持导入抖音网页版登录 Cookie（配合请求签名）以读取需登录才返回的福袋明细
- 福袋开奖前本地提醒（WorkManager + 通知）
- 收藏关注的直播间、搜索主播/奖品关键词
- 中奖名单分页与「往期中奖」查看
