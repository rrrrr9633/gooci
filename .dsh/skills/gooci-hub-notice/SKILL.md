---
name: gooci-hub-notice
description: 已开通子系统把待办和站内信推到谷器工作台。待办可跳回子系统处理页。以后新系统都接这一份，不要另开接口。
---

# 子系统上报工作台待办 / 站内信

不要跟 `gooci.mod` 混。那条是 AI 中台点名查业务。这条是人在工作台看的待办和消息动态。

消息动态 = 站内信。待办任务 = 待办。两张表、两套口，不要合成一条「通知」。

## 总关系

```
已开通子系统（延伟 / 以后别的）
    业务事件发生（质检提交待审核、审核生效…）
        POST  谷器 /api/hub/notice/todo        // 写入 TM_TODO
        POST  谷器 /api/hub/notice/todo/done   // 办结
        POST  谷器 /api/hub/notice/inbox       // 写入 TM_INBOX = 消息动态
              头 X-Gooci-Hub-Secret
              协议 gooci.hub.notice/v1

工作台
    人看 GET /api/console/todo 、 /api/console/inbox
    点待办「处理」→ 签发跳转票 → 打开子系统 handlePath
```

三条路不要混：

```
人点砖块     签发 handoff，打开人用页
AI 中台      只打已登记 /api/mod
待办/站内信  子系统推到 /api/hub/notice ，人在工作台处理再跳回去
```

## 上报字段

待办 `POST /api/hub/notice/todo`：

```
appCode      // 工作台砖块编码，如 EXT_YANWEI_QUALITY。必须已开通
sourceId     // 子系统自己的幂等键，如 qc:task:12
enterId      // 谷器企业 id（跳转票里的 enterId）
senderUid    // 当前操作人，谷器用户 id
senderName
bizLine      // 业务线，给人看
taskType     // 类型，给人看
content
handlePath   // 子系统页路径，如 /inspection/12。不要写工作台路由
toUserIds    // 可选，点名收件人
toGranted    // 默认 true：发给该砖块已授权的本企业用户
```

办结 `POST /api/hub/notice/todo/done`：同一 `appCode + sourceId` 的未处理行全部关掉。再提交同一 sourceId 会重新打开。

站内信 `POST /api/hub/notice/inbox`：字段同待办的收件人部分，`content` 必填。`sourceId` 有则按人去重更新。

密钥：头 `X-Gooci-Hub-Secret`。默认与跳转票同一把 `GOOCI_YANWEI_LAUNCH_SECRET` / `YANWEI_LAUNCH_SECRET`。不要用人的 Bearer。

子系统地址：`GOOCI_HUB_URL`（工作台后端，开发机常见 `http://127.0.0.1:8080`）。云上填该机同机口，不要抄开发机端口。上报失败不挡本系统业务。

## 跳转

工作台存的是 `appCode + handlePath`，不是 `/workbench/...`。

点「处理」：签发该砖块跳转票。本机工作台打开签发地址 `{yanweiOrigin}{handlePath}?entry=…&handoff=票`；人从公网域名进工作台时打开同域 `/yanwei{handlePath}`。

以后别的系统：同样上报 `appCode + handlePath`；工作台按开通表打开那块砖。

## 延伟现在接了什么

质量检验提交 → 待办「待审核」，处理页 `/inspection/{id}`；同时写一条站内信。

审核通过 / 退回 / 作废 → 办结该待办，再写一条站内信。

必须从工作台带着票进延伟，本机无票演示人没有企业 id，不会上报。

新包要报待办：业务事件里调同一份上报客户端，不要直写工作台库，不要走 `/api/mod`。
