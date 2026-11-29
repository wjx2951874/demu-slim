# Demu轻册 · 后台面板

Cloudflare Worker，直读 `demu-r2-sync-EVENTS` KV 里的事件（与 App 上报共用），展示设备数、会话、版本分布与最近事件流。

- 线上地址：`https://admin.handemu.com/?k=<访问口令>`
- 口令存在 Worker Secret `ADMIN_KEY`，不在本仓库中。
- KV 绑定名 `EVENTS`，namespace `demu-r2-sync-EVENTS`（见 `metadata.json`）。

部署（脚本为 classic service-worker 形式，`body_part` 上传）：

```bash
curl -X PUT "https://api.cloudflare.com/client/v4/accounts/$ACC/workers/scripts/slim-admin" \
  -H "Authorization: Bearer $CF_TOKEN" \
  -F "metadata=@metadata.json;type=application/json" \
  -F "index.js=@index.js;type=application/javascript"
curl -X PUT "https://api.cloudflare.com/client/v4/accounts/$ACC/workers/scripts/slim-admin/secrets" \
  -H "Authorization: Bearer $CF_TOKEN" -H "Content-Type: application/json" \
  -d '{"name":"ADMIN_KEY","type":"secret_text","text":"<口令>"}'
```

路由：`admin.handemu.com/*` → `slim-admin`；DNS 用 proxied 占位 A 记录 `192.0.2.1`。

注意：`compatibility_date` 不能设成未来日期，否则 Worker 里访问 KV 会一直超时（表现为 1101 / connection timeout）。
