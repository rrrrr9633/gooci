# 模块连接

同机优先。控制台、模块、AI 中台默认跑在同一台机器上。

```text
首选
  浏览器 / 门口 → http://127.0.0.1:端口
  延伟：15214
  AI 中台：8888（dsh web）

最次
  允许名单内的公网 https
```

AI 中台界面就是 gooci-harness，不要再写一页。工作区是客户沙箱，不要在 harness 仓库根启动。本机：

```text
sh /Users/chenhaoran/Desktop/gooci/scripts/start-ai-hub.sh
```

主目录只有 `default-workspace`，不要点「添加工作区」去选 Documents。技能从 `gooci/.dsh/skills` 注入沙箱。问「能连延伟」只打 `http://127.0.0.1:17888/api/mod/manifest`。延伟后端没起来时中台会连不上，这不是扫端口被禁。

`TARGET_URL` 填本机口。`GOOCI_AI_HUB_LOCAL_FORWARD=true` 放行回环探活和转发。公网地址只在没有本机口时使用。

安全组只放行门口。库和文件不要对公网开放。
