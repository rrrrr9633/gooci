---
name: 部署经验
description: 延伟/谷器部署助手。写清四包怎么挂上 gooci.mod、人与中台怎么集成、合并演示和以后按业务域 Docker 供给怎么演进。用于升级主 API、挂新包、排查总线，不要用于中台日常查订单。
whenToUse: 维护延伟或谷器部署、升级/理解模块总线、设计可拔插包、容器名对不上 Compose、要把包供给别的系统时。中台日常查业务只走 gooci-ai-hub / yanwei-power。
---

# 部署经验

本技能给**运维/部署/接线助手**用。客户沙箱里的 AI 中台不要加载：那边只打 `$GOOCI_YANWEI_API_URL/api/mod`，不读仓库、不连 MySQL、不扫端口。

云上口保持该机 `.env` 原样。禁止改成开发机的 `15214 / 17888 / 8888` 等本地口。缺了问人，不要编。

协议细节（字段名、新包顺序）母本在 `demo/skills/gooci-mod`。本文件讲**这套东西在干什么、怎么挂、怎么集成、怎么部署**。

---

## 这是在干什么

谷器卖底座：业务包可以换、可以后加、以后可以是客户用 AI 造的 DIY 包。插口必须只有一套。

延伟一期是第一套挂上去的业务：图档、订单、质检、发货。人从工作台点砖块进页面；AI 中台问业务不翻源码、不连库，只点名调用。

三件事分开做，不要揉成一个类、一个容器、一套接口：

```
集成（谷器）     谁可以进来、砖块开给哪家客户、票签给谁
挂载（总线）     这个进程里有哪些包、每个包能点哪些 op
部署（Docker）   这些包跑在几个容器里、口登记在哪
```

演变：

```
现在：一个延伟主 API 进程里挂四个包     ← 能力可拔插，运行时还并着
以后：每个业务域一份镜像，开通表填它的口  ← 运行时可拔插
再以后：快照/回滚                       ← 还没接到这条链
```

---

## 集成设计（人怎么进、AI 怎么问）

工作台账号不在延伟里。延伟只收跳转身份、配本系统角色。不要在延伟做登录页。

```
企业账号登录谷器工作台
        │
        ├─ 点砖块（图文档 / 质检 / 订单 / 报告生成器）
        │     签发短票（uid / 姓名 / 手机 / 职务 / 入口）
        │     打开人用页  {BASE}/?entry=draw|qc|order|delivery&handoff=票
        │     延伟核票记下这个人，按角色裁左侧菜单
        │
        └─ 点「AI 中台」
              工作区 = 这家客户沙箱（default-workspace），不是仓库
              企业账户点进 = 已认证
              查业务只打已登记 apiOrigin 的 /api/mod
```

砖块对照（工作台编码 → 包短名 → 人用入口）：

```
EXT_YANWEI_ARCHIVE  → pack=archive  → ?entry=draw
EXT_YANWEI_QUALITY  → pack=qc       → ?entry=qc
EXT_YANWEI_ORDER    → pack=order    → ?entry=order
EXT_YANWEI_REPORT   → pack=ship     → ?entry=delivery   // 砖块名「报告生成器」，域仍是发货
```

两条调用路径，不要混：

```
人用页面     BASE_URL + ?entry= + handoff
机器/中台    API_URL  + /api/mod/manifest|invoke  + 头 X-Yanwei-Handoff
待办/站内信  子系统 POST 工作台 /api/hub/notice  + 头 X-Gooci-Hub-Secret
```

第三条不是模块总线。消息动态 = 站内信 `TM_INBOX`；待办 = `TM_TODO`。点待办「处理」签发跳转票打开子系统页。协议母本在 `demo/skills/gooci-hub-notice`。以后新系统都接这一份。

谷器侧：

- 开通表登记该包的本机口（没有本机口才填公网 https）
- `AiPackBus`：已登录工作台时，把 `/api/console/ai/packs/...` 转到包的 `/api/mod`，并带当前人票
- 中台进程通常没有工作台 Bearer，所以日常 **直打** `$GOOCI_YANWEI_API_URL/api/mod`，不要打 `/api/console/ai/packs`

口（开发机示例；云上读该机环境变量）：

| 用途 | 环境变量 | 开发机常见 |
|---|---|---|
| 人用页 | `GOOCI_YANWEI_BASE_URL` | `http://127.0.0.1:15214` |
| 总线 | `GOOCI_YANWEI_API_URL` | `http://127.0.0.1:17888` |
| 中台 | `GOOCI_AI_HUB_URL` | `http://127.0.0.1:8888` |
| 跳转密钥 | `GOOCI_YANWEI_LAUNCH_SECRET` | 与延伟 `YANWEI_LAUNCH_SECRET` 相同 |
| 待办上报 | `GOOCI_HUB_URL` | 工作台后端，开发机常见 `http://127.0.0.1:8080` |

模块下一跳首选同机 `127.0.0.1`。公网 https 最次。已登记总线不是扫端口。

失败信封（HTTP 通、`code=1`，例如「请从工作台进入」）= 总线到了、身份没带上。≠ 没连上。不要改地址、不要开公网 HTTPS、不要让人再点砖块。有 `.dsh/yanwei-handoff` 就带头。

---

## 模块化挂载设计（包怎么挂上总线）

### 包怎么切

包 = 业务域，不是菜单页、不是一张表。

```
archive  图文档、填参、匹配、打印、图纸密级
order    销售订单、客户归档（详情不占菜单、不另起包）
qc       质量检验、检验标准、报告模板（填报不占菜单；标准/模板不拆 Docker）
ship     发货管理、报告中心、发货进度、交期、发货记录
配置     只是侧栏入口分组，不是第五业务域
```

子页跟主域。拆容器也按这个切，不要一页一个容器。

### 进程里谁干什么

```
platform.mod          门口：只收包名、点名、回报清单。不进各包库表
  ModController       GET /api/mod/manifest   POST /api/mod/invoke
  ModService          启动时收集所有桥，按 pack 分发
各包 *.mod.*ModPack   桥：报身份 + 能力表；每个 op 转到该包已有业务
各包 Service          真正读写。页面 /api/order 和总线 invoke 走同一份
```

桥必须报的身份：

```
pack      短名，如 order
appCode   工作台砖块，如 EXT_YANWEI_ORDER
name      给人看
entry     人用入口，如 order → ?entry=order
ops[]     能点的名字
```

每个 op：

```
name   点名用，如 orders.board
risk   read 只查；write 才改库。新包先挂 read
args   扁平键名，逗号分隔，不要嵌套各包私有请求体
note   一句话给 AI 何时用
```

调用：

```
入  { pack, op, args: { 扁平键值 } }
出  { pack, op, data }     // data 仍是该包原来的业务视图，不另造一层表
没有的 pack/op → 明确失败，不要空成功
```

清单：

```
protocol: gooci.mod/v1
system:   yanwei
packs: [ archive, order, qc, ship ]   // 合并部署时四个都在这一份
```

`?pack=order` 只滤这一包，不是整份清单只允许订单。

门口只能有一套。`3aaa579` 起：`ModController` + 四包桥。不要恢复只接 `orders.board` 的 `ModuleBusController`，不要两个 `/api/mod` 并存，不要在一个控制器里堆四个包的 if。

### 新包怎么挂（顺序）

1. 定域：一个业务域一个 pack。
2. 在包里实现桥（报身份 + ops），接到现成 Service，不复制查库。
3. 进程出口仍是 `/api/mod/*`，壳自动收集桥。合并部署不用新端口。
4. 先挂 read。write 另开口径。
5. 工作台开通砖块：`TARGET_URL` / `apiOrigin` 填本机口。
6. 中台 skill 写清 pack/op。不要再给这个包开 `/api/ai/...`。

延伟一期已挂的读能力（中台点这些名）：

```
archive  docs.tree docs.list docs.get fill.docs fill.list fill.get
         match.board match.resolve match.packs
order    orders.board orders.get orders.parse customers.tree customers.orders
qc       tasks.board tasks.get std.board tpls.list tpls.get
ship     draft.get pick.lines reports.board reports.get records.list board.day due.board
```

`orders.parse` 只拆客户乱表，不落库。匹配里的「模板」是填参模板，不是质检报告模板。

### 跨包

现在四个包同一进程、同一库，发货可以直接回写订单行、勾选质检已发布版式、用图号+材质找填参。这是合并部署的实现，不是协议。

拆 Docker 之后：跨包禁止再直连对方表，只能 `invoke` 对方 pack。这是拆容器验收门槛。

---

## Docker 部署设计

### 现在（合并演示，主路径）

观感仍是一套壳。一个主 API 挂四个包，一个人用前端按 `?entry=` 落到对应组。

```
人用页容器/进程     WEB_PORT（开发机 15214）
主 API 容器/进程    SERVER_PORT（开发机 17888）  ← 四个 pack 的 apiOrigin
MySQL               宿主机映射口（开发机 12306）
AI 中台             宿主机 dsh web，不要进延伟容器
```

仓库根 `docker-compose.yml` 常见只有 mysql + `profile=ship` 旁挂。云上主 API 往往由**叠加 compose** 起，容器名常见 `yanwei-main-api`。**仓库文件里没有这个服务名不是失败。** 不要假设它叫 `main-api`。重启 API 必须用叠加文件，不能只开某一份 cloud yml。

`profile=ship`（开发机常见 web `15224` / api `17898`）：发货旁挂样例，**不是主系统**。它从整仓构建、仍共用同一套库，还不是「一键供给」合格模板。不要用 `--profile ship` 当主系统升级。

改口只改该机 `.env`，再重建该动的服务。不要把开发机口写进云上配置。

### 以后（按域供给，协议不变）

一键给别的系统用，给的不是源码、不是库账号，是一份运行物 + 三个口：

```
供给物（每个业务域一份）
  镜像：该域的 API（必须有 /api/mod）+ 可选该域前端
  人用页（可选）：?entry=该域 + handoff
  机器口（必给）：该容器 apiOrigin
  身份：仍用谷器票，包内不做登录
```

开通表登记这个本机口。中台/别的系统只认登记地址。拆开之后每个包自己的 `apiOrigin`，`gooci.mod/v1` 不变。合并时四个包共用一个 Origin——调用方不需要知道现在并着还是拆着。

合格拆分（以后做，现在不要提前拆仓库）：

- 按域，不按菜单
- 包自带自己的表前缀（`TD_AR_*` / `TD_OD_*` / `TD_QC_*` / `TD_SH_*`），跨包只 invoke
- 镜像不带别家源码、不要求调用方连 MySQL
- 快照/回滚是再下一层，不要借挂包任务上 K8s

### 升级主 API 怎么做

1. 拉延伟主分支。确认没有 `ModuleBusController`，只有 `platform.mod` + 四包桥。
2. 只重建**主系统 API**（云上常见替换 `yanwei-main-api`）。不要 `--profile ship`。
3. 保留库、网络、已有端口、handoff 密钥、环境变量。
4. 核：

```bash
curl -sS -m 3 "$GOOCI_YANWEI_API_URL/api/mod/manifest"
curl -sS -m 8 "$GOOCI_YANWEI_API_URL/api/mod/invoke" \
  -H 'Content-Type: application/json' \
  -d '{"pack":"order","op":"orders.board","args":{}}'
```

成功：HTTP 通、`code=0`、协议 `gooci.mod/v1`、`packs` 四个都在、订单看板有列表。

---

## 已登记地址 404

HTTP 200 只说明有 HTTP。Spring 未注册路由也会 JSON 404。不要猜新地址、不要扫端口、不要改开通表里的口。

1. 确认 `GOOCI_YANWEI_API_URL`。
2. 看**正在跑的**延伟：门口必须是 `/api/mod`，业务仍在各包 Service。
3. 看真实容器：镜像、Compose project、网络、环境变量、端口、库。不要只看仓库 compose 服务名。
4. 只替换主 API。不要重启无关前端、旁挂、数据库。
5. 先 manifest，再只读 invoke。同时看 HTTP 状态和 `code/message/data`。

```bash
git status --short
git log -1 --oneline
docker ps --format '{{.ID}} {{.Names}} {{.Ports}}'
docker inspect <api-container> --format '{{.Name}} {{.Config.Image}} {{json .Config.Env}} {{json .NetworkSettings.Networks}}'
curl -sS -m 3 "$API_ORIGIN/api/mod/manifest"
```

不要把密码、handoff secret、票据写进文档或命令历史。

---

## 历史（不要再做）

曾有过：主 API 有订单页接口、没有 `/api/mod`，云上临时加了只接 `order/orders.board` 的薄控制器。能查订单，但清单不是 `packs[]`，另外三包点不了。现已用四包桥替换，不要加回去。
