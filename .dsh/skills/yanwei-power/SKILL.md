---
name: yanwei-power
description: 延伟电力一期。图文档、订单、质检、发货从谷器工作台四砖进入。AI 中台走 gooci.mod 总线，不直打各包路径。
---

# 延伟电力

谷器工作台账号点砖块签发短票后打开延伟。直开延伟仍是本机演示人。AI 中台连延伟只打 `http://127.0.0.1:17888/api/mod`，挂包做法见 `/Users/chenhaoran/Desktop/demo/skills/gooci-mod/SKILL.md`。

| 工作台砖块 | 编码 | pack | 延伟入口 |
|---|---|---|---|
| 图文档 | EXT_YANWEI_ARCHIVE | archive | `?entry=draw` |
| 质检 | EXT_YANWEI_QUALITY | qc | `?entry=qc` |
| 订单 | EXT_YANWEI_ORDER | order | `?entry=order` |
| 报告生成器 | EXT_YANWEI_REPORT | ship | `?entry=delivery` |

一期读能力（invoke 的 op）：

- archive：`docs.tree` `docs.list` `docs.get` `fill.docs` `fill.list` `fill.get` `match.board` `match.resolve` `match.packs`
- order：`orders.board` `orders.get` `orders.parse` `customers.tree` `customers.orders`
- qc：`tasks.board` `tasks.get` `std.board` `tpls.list` `tpls.get`
- ship：`draft.get` `pick.lines` `reports.board` `reports.get` `records.list` `board.day` `due.board`

`orders.parse` 只拆表不落库。匹配页的模板是填参模板，不是质检报告模板。身份权限在延伟配置页，账号仍在谷器。

不要扫控制台或延伟其它端口。改业务数据走总线或已有接口，不直接改库。
