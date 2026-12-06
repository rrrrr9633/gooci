---
name: 部署经验
description: 延伟主系统本地部署与 AI 中台模块总线故障排查经验。用于主后端路由缺失、已登记 API 地址返回 404、需要将后端改动部署并验证时。
whenToUse: 明确在维护本地延伟或谷器部署、修复 Yanwei 模块总线，或复盘本次部署问题时使用。中台日常查业务数据时不要使用。
---

# 部署经验

## 适用范围

本技能用于本机开发和部署维护。客户沙箱里的 AI 中台只按 `gooci-ai-hub` / `yanwei-power` 操作，不读取仓库源码、不连接 MySQL、不扫描端口。

本地仓库通常在 `/root/gooci`（谷器）和 `/root/yanwei`（延伟）。先检查仓库自己的 `AGENTS.md`、部署文件和 Git 状态；工作区可能已有用户改动，只编辑本次必要文件，不覆盖或清理其它改动。

## 处理已登记地址 404

服务在 `GOOCI_YANWEI_API_URL` 上返回 HTTP 200，只能说明有 HTTP 服务。Spring Boot 对未注册路由也会返回 JSON 404，不能据此断定接口路径写错，也不能只检查端口。

按这个顺序查：

1. 从配置和现有文档确认已登记 API Origin；不要另行猜测地址、扫描端口或改业务调用方的登记值。
2. 在**实际 Yanwei 后端仓库**搜索控制器映射、DTO、业务服务和 bus 契约。Gooci 的 `/api/console/ai/...` 是代理入口；Yanwei 才负责对外提供 `/api/mod/manifest` 和 `/api/mod/invoke`。
3. 对照 `gooci.mod/v1` 调用契约，确认 manifest 方法、invoke JSON 字段、pack 名称和 op 名称。优先调用已有业务 service，不要从总线控制器复制一套数据库查询。
4. 确认目标运行容器的真实镜像、Compose project/service、网络、环境变量、端口映射和数据库连接。容器名或镜像标签可能与用途不一致；不要假设 `yanwei-main-api` 一定由 `main-api` Compose service 管理。
5. 阅读当前部署定义，确定只需替换哪个 API 服务。保留已有数据库、环境变量、应用网络和端口；避免重启无关前端、旁挂服务或数据库。
6. 构建并部署后，先查 manifest，再用只读 invoke 验证业务数据。响应必须检查 HTTP 状态和应用 JSON 的 `code/message/data`，不能只看连接成功。

## 本次修复记录

本次 `127.0.0.1:17888` 有 Spring Boot 服务，但 `/api/mod/manifest` 与 `/api/mod/invoke` 返回 404。检查发现：

- Gooci 的 `AiPackBus` 按 `gooci.mod/v1` 请求 Yanwei 的 `/api/mod/manifest` 和 `/api/mod/invoke`。
- 延伟订单实际业务接口位于 `/api/order/orders`，看板由 `OrderService.board(...)` 实现。
- 主 API 容器运行的仍是旧应用包，因此源码里有订单接口但没有模块总线路由。
- 新增薄控制器映射 `/api/mod`，manifest 声明 `order` 包的只读 `orders.board`；invoke 将 args 传给既有 `OrderService.board(...)` 并按总线格式返回 `{pack, op, data}`。
- 通过检查 Compose 配置与容器 inspection，确认主 API 和旁挂 API 独立；仅替换主 API 容器，保留其端口、网络、数据库和 handoff secret，旁挂 `17898/15224` 保持运行。
- 部署后 `GET /api/mod/manifest?pack=order` 返回 `code=0`；`POST /api/mod/invoke` 的 `orders.board` 返回 `code=0` 和订单看板数据。

本次用到的核对命令示例（维护环境中执行，变量和端口按部署配置读取）：

```bash
git status --short
docker ps --format '{{.ID}} {{.Names}} {{.Ports}}'
docker inspect <api-container> --format '{{.Name}} {{.Config.Image}} {{json .Config.Env}} {{json .NetworkSettings.Networks}}'
curl -i "$API_ORIGIN/api/mod/manifest?pack=order"
curl -i -H 'Content-Type: application/json' \
  -d '{"pack":"order","op":"orders.board","args":{}}' \
  "$API_ORIGIN/api/mod/invoke"
```

## 注意事项

- 先确定运行的代码版本和路由注册，再判断 404 是路径问题还是运行包缺少实现。
- 控制器仅做参数校验、协议适配和结果包装；业务规则留在现有 Service。
- manifest 要描述当前确实实现的操作。没有实现的 pack/op 应明确拒绝，不能返回看似成功的空数据。
- 不在文档或命令历史里记录真实密码、handoff secret、访问票据或客户数据。
- 修改用户环境前，记录原有容器和端口状态；部署后复核目标服务、关联服务及已登记总线。
