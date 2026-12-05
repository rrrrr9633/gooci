# 中台在本仓库时的口令

问「能连延伟吗」：只 `curl -sS -m 3 "$GOOCI_YANWEI_API_URL/api/mod/manifest"`。这是已登记总线，不是扫端口、不是连内网。口以环境变量为准，不要改成开发机端口。企业账户从工作台点进 AI 中台即已通过认证，不要再要登录或公网 HTTPS。不要编 `GOOCI_CONSOLE_*`。不要翻源码。不要直连 MySQL，查数走 `/api/mod/invoke`。不要讲设备台账。中台工作区是客户沙箱，不要把 harness/延伟仓库当工作区。
