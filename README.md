# 福袋雷达 · LuckyBagRadar

一款用来**搜寻抖音直播间正在进行中的福袋抽奖**的 Android App。界面采用**浅色金黄主题**（淡紫灰背景 + 纯白大圆角卡片 + 金黄色主色，顶部居中标题、金色渐变主统计卡与四宫格小卡片），首页聚合展示带福袋的直播间，点进详情页可以看福袋奖品分类、开奖倒计时、当前参与人数、中奖名单，并一键直接跳转抖音 APP 观看/参与。

> 默认使用**抖音直播网页端实时数据**：通过「推荐 Feed + 直播分区接口 + 分区/登录态关键词搜索」多路搜寻正在发福袋的直播间，首页提供**关键词搜索**（如搜索“三角洲”即展示相关分区下正在福袋抽奖的直播间，搜索“鼠标”匹配奖品关键词），支持**超级福袋**与**开奖倒计时（2/4/6/8/10 分钟内）**筛选，切换奖品分类后会按该分类关键词重新搜索相关直播间；展示真实标题、主播、头像、粉丝数与在线人数；App 内提供**抖音登录入口**，登录后携带**登录态 Cookie + a_bogus 请求签名**读取福袋明细（奖品、倒计时、参与人数）；明细请求限流并发并缓存已读取到的倒计时，接口未返回时用真实开奖时间字段兜底（**不抓取、不解析直播间弹幕**）；接口不可用时自动回退到内置演示数据。

> 技术栈：Kotlin + Jetpack Compose（Material 3）+ Navigation Compose + Coroutines/StateFlow，minSdk 26 / targetSdk 35，单 Activity 纯 Compose 架构。

## 下载安装

- 签名 Release APK：前往 [Releases](https://github.com/dake28281/LuckyBagRadar/releases) 下载 `LuckyBagRadar-vX.Y.Z-release.apk`
- 推送 `v*` 标签后，`.github/workflows/release.yml` 会自动构建带签名的 Release APK 并创建 GitHub Release

## 界面截图

| 首页（筛选折叠） | 筛选展开 | 分类筛选 | 超级福袋筛选 | 倒计时筛选（4 分钟内） | 直播间详情 · 顶部 | 详情 · 福袋与中奖名单 |
| --- | --- | --- | --- | --- | --- | --- |
| <img src="docs/screenshots/01_home.png" width="160"/> | <img src="docs/screenshots/10_home_filter_expanded.png" width="160"/> | <img src="docs/screenshots/02_home_filtered_beauty.png" width="160"/> | <img src="docs/screenshots/05_home_super_filter.png" width="160"/> | <img src="docs/screenshots/09_home_countdown_filter.png" width="160"/> | <img src="docs/screenshots/03_detail_top.png" width="160"/> | <img src="docs/screenshots/04_detail_winners.png" width="160"/> |

搜索功能（首页搜索框输入关键词，搜索「鼠标」与真实网络搜索「三角洲」）：

| 搜索「鼠标」 | 真实搜索「三角洲」 |
| --- | --- |
| <img src="docs/screenshots/13_home_search_mouse.png" width="160"/> | <img src="docs/screenshots/14_real_search_delta.png" width="160"/> |

真实数据模式（顶部为「实时数据」徽标）：

| 实时首页 | 仅有福袋信号（未返回明细） | 拿到完整福袋明细 |
| --- | --- | --- |
| <img src="docs/screenshots/06_real_home.png" width="240"/> | <img src="docs/screenshots/07_real_detail_unknown.png" width="240"/> | <img src="docs/screenshots/08_real_detail_known.png" width="240"/> |

首页右上角为**登录入口**（未登录显示红色「登录」，登录后显示绿色「已登录」）；未登录时详情页的福袋卡片会提示并引导登录。

截图由 `ScreenshotTest`（Robolectric 原生图形渲染）在 JVM 上真实渲染导出，见下文「测试」。

## 功能对照

| 需求 | 实现位置 | 说明 |
| --- | --- | --- |
| 1. 主页面显示直播间列表 | `ui/home/HomeScreen.kt` | LazyColumn 卡片列表，支持「即将开奖 / 人气优先」排序，含「即将开奖」置顶逻辑 |
| 2. 标题、主播昵称、头像、粉丝数、在线人数 | `HomeScreen.kt` 的 `RoomCard`、`DetailScreen.kt` 的 `RoomHeader` | 头像为按种子生成的渐变头像 + 昵称首字，带「直播中」角标；数字自动格式化为 `8.2万` / `1,286` |
| 3. 点击直播间进入详情页，点击「进入直播间观看」直接跳转抖音 APP | `ui/detail/DetailScreen.kt`、`util/DouyinNavigator.kt` | 通过 `snssdk1128://live?room_id=xxx` 深链并指定包名（`com.ss.android.ugc.aweme`，兼容极速版）直接拉起抖音 APP，不会落到浏览器；未安装抖音时才回退浏览器打开 `https://live.douyin.com/{webRid}`，都失败时自动复制链接；另提供「复制直播间链接」按钮 |
| 4. 福袋奖品分类筛选 | `ui/components/Components.kt` 的 `CategoryFilterRow` | 首页按分类过滤直播间，切换分类后（已登录）自动按该分类关键词重新搜索抖音直播间；详情页按分类过滤该直播间的福袋；8 个奖品分类：手机数码 / 美妆护肤 / 美食生鲜 / 服饰鞋包 / 虚拟卡券 / 游戏周边 / 现金红包 / 家居百货 |
| 4.1 超级福袋搜寻 | `HomeViewModel.selectSuperFilter`、`DouyinWebDataSource.detectSuperBag` | 分类条新增「⚡ 超级福袋」筛选：展示带超级福袋的直播间并显示金色角标；已登录时用“超级福袋”关键词定向搜索；识别依据为接口 super 标记、奖品/标题文本（“超级福袋”）或电商直播间福袋 |
| 4.2 开奖倒计时筛选 | `ui/components/Components.kt` 的 `CountdownFilterRow`、`HomeViewModel.selectCountdown` | 可按「2 / 4 / 6 / 8 / 10 分钟内」筛选即将开奖的福袋直播间，每秒随倒计时实时更新；与分类、超级福袋筛选可叠加，空结果时可一键清除筛选 |
| 4.2.1 筛选折叠收起 | `HomeScreen.kt` 的 `FilterToggleBar` | 分类与开奖倒计时筛选默认折叠为一行摘要栏（显示当前筛选与生效数量），点击「展开 / 收起」切换，节省列表空间 |
| 4.2.2 福袋内容重新读取 | `DouyinWebDataSource.refreshRoomDetail`、`LuckyBagRepository.refreshRoomDetail`、`DetailScreen.kt` | 未读取到福袋明细时，列表卡片提供「重新读取」按钮、详情页提供「重新读取福袋内容」按钮；已登录进入详情页会自动重新读取一次；请求携带与 Cookie 一致的 msToken，兼容 `lottery_info` / `lotteries` 等返回结构并支持 `count_down` 倒计时兜底 |
| 4.2.3 多来源读取福袋信息（不依赖弹幕） | `DouyinWebDataSource.fetchLotteryBag` / `fetchCategorySnapshots` / `parsePartitionRooms` | 已取消直播间弹幕抓取与 protobuf 解析；福袋明细仅在登录态下请求 `lottery_info`，明细请求限制并发（3）并设置单轮配额（24 个房间），已读到的明细/倒计时缓存优先保留，避免请求风暴触发风控后倒计时消失；移除实测不返回福袋字段的进房接口请求；当只拿到接口返回的真实开奖时间 `lottery_finish_time` 时，列表与详情页展示真实倒计时并保留「重新读取」；发现渠道使用结构化直播分区接口，失败时回退分区页 SSR |
| 4.2.4 关键词搜索（如“三角洲”“鼠标”） | `HomeScreen.kt` 的 `SearchBar`、`HomeViewModel.submitSearch`、`LuckyBagRepository.search`、`DouyinWebDataSource.searchRooms` | 首页顶部新增圆角搜索框，输入关键词后进入搜索模式：**匿名分区搜索**（`partition/search` 匹配名称含关键词的直播分区 → 拉取分区房间，只保留接口标记“正在福袋”的直播间，搜索“三角洲”约 0.7 秒返回相关福袋直播间，无需登录）；叠加本地已发现房间的标题/主播/奖品匹配；已登录且分区未命中时再调用抖音直播搜索接口（带 `a_bogus` 签名）并用 `lottery_info` 复核；搜索立即清空旧列表并展示“正在搜索”状态，与普通刷新互不阻塞；搜索模式下每 60 秒轮询与手动刷新都保持该关键词，支持一键退出搜索恢复正常列表 |
| 4.3 浅色金黄主题（参考图风格） | `ui/theme/Color.kt`、`ui/theme/Theme.kt` | 淡紫灰背景（#F1EFF5）+ 纯白大圆角卡片 + 金黄色主色（#E7B32B，渐变 #F7CF5A→#E9B427）+ 金色上的深色文字；首页顶部居中标题、金色渐变主统计卡、四宫格小卡片、白色圆角搜索框与列表卡片；详情/登录页顶部栏居中标题、浅金渐变头卡，状态栏使用深色图标 |
| 5. 福袋倒计时 | `OngoingPanel`、`CountdownPill` | 每秒刷新，列表卡片直接展示最近一个福袋的倒计时胶囊（读取到明细后自动显示），详情页大号等宽数字；≤60 秒变红提醒；归零后自动切换为「已开奖」 |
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
│   │   ├── DouyinWebDataSource.kt   # 抖音直播网页端实时数据源（Feed / 分区接口发现 + a_bogus 签名请求福袋明细 + 限流缓存 + 房间缓存）
│   │   ├── DouyinSessionStore.kt    # 登录态 Cookie 加密本地存储（Android Keystore AES-256-GCM）
│   │   ├── CookieCipher.kt          # Android Keystore 加解密（密钥不可导出，退出即销毁）
│   │   └── LuckyBagRepository.kt   # 状态仓库：拉取数据 + 每秒心跳（参与人数增长、倒计时归零自动开奖）
│   ├── ui/
│   │   ├── LuckyBagNavHost.kt      # 导航：home → room/{roomId}、login
│   │   ├── theme/                  # 浅色金黄主题、配色（淡紫灰 / 金 / 深金）
│   │   ├── components/             # 头像、分类标签、渐变按钮、倒计时胶囊等通用组件
│   │   ├── home/                   # HomeViewModel + HomeScreen
│   │   ├── detail/                 # DetailViewModel + DetailScreen
│   │   └── login/                  # 登录页：WebView 登录抖音 / 粘贴 Cookie / 退出登录
│   └── util/
│       ├── ABogus.kt               # a_bogus 请求签名（SM3 + RC4 + 自定义 Base64）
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

- 直接安装：前往 Releases 下载对应版本的签名 APK 即可。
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

不依赖任何第三方服务，直接请求抖音直播网页端（`live.douyin.com`）：

1. **多路搜寻福袋直播间（规则已升级）**：
   - **推荐 Feed**：并行拉取 `GET https://live.douyin.com/webcast/feed/`（默认 2 轮去重合并），筛选 `has_ongoing_lottery == true` 的直播间；
   - **直播分区接口**：请求 `GET https://live.douyin.com/webcast/web/partition/detail/room/v2/`（带 `a_bogus` 签名，覆盖聊天 / 音乐 / 游戏 / 二次元 / 舞蹈 / 文化 / 生活 / 运动 8 个分区），直接读取结构化房间数据并筛选正在发福袋的直播间；接口不可用时回退抓取 `https://live.douyin.com/categorynew/{分区}` 的 SSR 内嵌房间数据，结果缓存 15 分钟；
   - **关键词搜索（匿名分区通道 + 登录态补充）**：
     - 输入关键词（如“三角洲”）后，先请求匿名可用的 `https://live.douyin.com/webcast/web/partition/search/` 找到名称匹配的直播分区（如“三角洲行动”），再拉取该分区房间（`partition/detail/room/v2/`，签名请求失败/空响应时回退 `webcast.amemv.com` 匿名接口），只保留 `has_ongoing_lottery` 为真的正在福袋直播间；同时匹配当前已发现房间的标题/主播/奖品字段。
     - 已登录且分区未命中时（如搜索奖品“鼠标”），再请求 `https://www.douyin.com/aweme/v1/web/live/search/`（`search_channel=aweme_live`，带 `a_bogus` 签名），候选房间用 `lottery_info` 复核，只保留确认正在福袋抽奖的直播间。
     - 搜索独立于普通刷新执行（不排队等待长轮询），进入搜索即清空旧列表并显示「正在搜索「xxx」…」；切换奖品分类时按对应关键词（如“美妆 福袋”“手机 福袋”）搜索，选择「超级福袋」时按“超级福袋”搜索；搜索模式下后台轮询与手动刷新保持当前关键词，退出搜索后恢复常规发现列表。
   房间标题、主播昵称、抖音号、头像、粉丝数、在线人数均为接口返回的真实字段。
2. **房间缓存**：本轮未出现的已发现房间会在内存中保留 15 分钟（最多 80 个），配合每 60 秒的自动刷新，
   列表会持续累积更多正在进行福袋的直播间，避免一次扫描漏掉的房间立刻消失。
3. **福袋明细（需要登录态 + 签名）**：对带福袋的房间调用 `GET https://live.douyin.com/webcast/lottery/melon/lottery_info/`：
   - 请求携带 App 内登录后保存的**登录态 Cookie**；
   - query 追加 `msToken` 并用 **`a_bogus` 签名**（`util/ABogus.kt` 纯 Kotlin 实现：SM3 + RC4 + 自定义 Base64，与网页端 webmssdk 算法一致，带单元测试向量）；
   - 请求头带 `Referer: https://live.douyin.com/<webRid>` 与一致的桌面 Chrome UA。
   接口返回 `lottery_info` 时解析真实奖品名、开奖时间、参与人数（`candidate_num`）、奖品份数、参与条件（口令/粉丝团等）。
   明细接口实测进房响应不返回福袋字段，因此不再请求进房接口；为避免一次刷新对数十个直播间同时发起大量签名请求触发平台风控（曾导致明细与倒计时全部返回空），明细请求最多 3 路并发、单轮最多 24 个房间、每个房间默认只请求一次（仅主入口失败时才换入口重试），未登录时不发起明细请求；已读取到的明细与开奖倒计时会缓存在内存中，单次读取失败不会让列表倒计时消失。
4. **不读取弹幕；开奖时间兜底**：已完全移除 `webcast/im/fetch` 弹幕请求、protobuf 解析与相关界面展示，不再读取任何公屏弹幕。
   若 Feed / 分区等接口返回了真实的 `lottery_finish_time`，即使奖品与参与人数未返回，也会在列表卡片与详情页展示真实开奖倒计时，并保留「重新读取」按钮；其余缺失字段不伪造。
5. **实时刷新**：仓库每 60 秒自动重新扫描一次（App 退到后台时暂停轮询，回到前台立即刷新并恢复）；前台点击刷新按钮立即重扫；登录/退出后会清空明细缓存并立即重拉；真实模式不做任何人数模拟增长。

**登录入口与登录态**：

- 首页右上角「登录」按钮进入登录页（`ui/login/LoginScreen.kt`）；登录页内嵌 WebView 打开 `https://live.douyin.com/`，用抖音扫码或验证码登录即可，
  登录成功后自动从 `CookieManager` 收集 `www.douyin.com` + `live.douyin.com` 的 Cookie、合并去重并保存到本机 `SharedPreferences`（`DouyinSessionStore`）；
- 也支持在登录页右上角「粘贴 Cookie」手动导入（需包含 `sessionid`）；已登录时登录页提供「退出登录」清除本地 Cookie；
- Cookie 仅保存在本机，仅用于随请求发送给抖音网页端接口。

**安全加固**：

- **Cookie 加密存储**：登录态 Cookie 使用 Android Keystore 中不可导出的 AES-256-GCM 密钥加密后写入 `SharedPreferences`（随机 IV，密文 + IV Base64），磁盘上不出现明文；Keystore 不可用时只保留内存态，不回退明文落盘；旧版本遗留的明文 Cookie 会在启动时自动加密迁移并删除。
- **退出登录彻底清理**：删除密文、销毁 Keystore 密钥，同时清除 WebView 的 Cookie、WebStorage 本地存储、表单与 HTTP 认证缓存，并触发一次未登录态刷新；旧密文无法再解密。
- **禁止备份与明文流量**：`allowBackup=false` + `dataExtractionRules` 排除云备份/设备迁移；`usesCleartextTraffic=false` 且登录 WebView 仅允许加载 HTTPS 页面、禁用文件与 content 访问。
- **日志脱敏**：代码不输出请求头与 Cookie 日志；对外提供 `DouyinSessionStore.redactCookie` 仅保留 Cookie 名并将值替换为 `***`。
- **后台停止轮询**：所有 Activity 退到后台时暂停 60 秒定时轮询，回到前台后再刷新并恢复；降低无谓请求与平台风控风险。
- **风险提示**：登录页提示「建议使用抖音小号登录、请勿分享 Cookie」；本工具仅用于个人学习研究，使用登录态访问非官方接口存在触发平台风控/限流的可能，请勿用主号或共享 Cookie。

**平台限制（如实展示，不伪造数据）**：

- 未登录时 `lottery_info` 返回空对象，只能确认真实房间「正在发福袋」，界面显示「福袋进行中 · 点击进直播间查看」，
  并在详情页提供「登录抖音查看福袋明细」按钮，**不编造奖品、倒计时和参与人数**（对应 `LuckyBag.detailAvailable = false`）。
- 抖音直播搜索接口要求登录（未登录返回 `status_code=2483 请先登录，再继续搜索吧`）：未登录时仍可通过匿名分区搜索找到游戏/分区类关键词（如“三角洲”）相关的正在福袋直播间，也可匹配已发现房间；奖品类关键词未命中分区时需登录后再搜索全站，界面会给出提示与「去登录」入口。
- 即使已登录，若平台风控要求验证或该场福袋未返回明细，仍会显示占位说明并引导进入直播间查看。
- 中奖名单：仅在接口返回 `lucky_users` / `winner_list` 等字段时解析展示；抖音网页端通常不公开已开奖名单，此时提示「中奖名单以抖音直播间内公布为准」。
- 若 Feed 请求失败或当前没有带福袋的直播间，会自动回退到内置演示数据，并在顶部显示「演示数据」徽标。
- 想关闭真实数据、只用演示数据：把 `app/build.gradle.kts` 中 `USE_REAL_DOUYIN_DATA` 改为 `false`。

### 演示数据：`MockLiveRoomDataSource`

- 每次启动/刷新以当前时间为基准生成 16 个直播间、37 个福袋（25 个进行中 + 12 个已开奖）；
- 仓库每秒心跳：参与人数缓慢增长，倒计时归零的福袋会自动变为「已开奖」并生成中奖名单，可完整体验整个交互链路（仅在演示模式下生效）。

## 测试

`ScreenshotTest` 使用 Robolectric（`@GraphicsMode(NATIVE)`）在 JVM 上真实渲染 Compose 界面并导出 PNG，不需要模拟器或真机：

- `homeScreen`：首页列表（筛选默认折叠）
- `homeFilterPanelExpanded`：点击筛选栏展开分类与倒计时筛选
- `homeFilteredByBeautyCategory`：点击「美妆护肤」分类后的筛选结果
- `homeFilteredBySuperBag`：点击「⚡ 超级福袋」后的筛选结果（含金色角标）
- `homeFilteredByCountdown`：点击「4分钟内」开奖倒计时筛选后的结果
- `homeSearchMouse`：搜索框输入「鼠标」并提交后的搜索结果
- `docs/screenshots/14_real_search_delta.png`：真实网络数据搜索「三角洲」后的结果（7 个相关福袋直播间）
- `detailScreen`：直播间详情页顶部、滚动后的已开奖福袋与中奖名单

- `ScreenshotTest`：演示数据模式界面（首页、筛选、详情）
- `RealDataScreenshotTest`：真实数据模式界面（实时首页、福袋信号详情、完整明细详情）
- `DouyinWebDataSourceTest`：Feed 过滤与开奖时间解析、结构化分区接口解析、分区页 SSR 解析、分区名称搜索解析、搜索接口解析（含 `lives.rawdata` 字符串）、超级福袋识别、福袋 JSON/中奖名单解析、奖品分类与计数解析的单元测试
- `ABogusTest`：a_bogus 签名算法确定性向量测试（SM3 / 签名结果与参考实现逐字节一致）
- `DouyinSessionStoreTest`：登录态判断、Cookie 规范化与多域合并、日志脱敏、磁盘不落明文、旧版明文自动迁移、退出清除密文与密钥测试
- `SearchTest`：关键词匹配（标题/奖品/多词、必须存在进行中福袋）与演示数据源搜索测试

由于界面有每秒跳动的倒计时，测试里关闭了时钟自动推进（`autoAdvance = false`）并手动 pump 主线程 Looper。

## 后续可以做的

- 登录态失效检测（接口返回未登录时提示重新登录）
- 福袋开奖前本地提醒（WorkManager + 通知）
- 收藏关注的直播间、保存历史搜索词
- 中奖名单分页与「往期中奖」查看
