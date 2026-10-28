# AgentScope local dashboard

The dashboard connects to the real AgentScope backend. It does not provide frontend mock responses.

```powershell
npm.cmd ci
npm.cmd run dev
```

Open http://127.0.0.1:5173. Vite proxies `/api` to http://127.0.0.1:8080. Set `AGENTSCOPE_API_URL` in `web/.env.local` when the backend uses another port. Provider credentials belong in backend environment variables and never in this frontend.

For live-agent mode, configure `OPENROUTER_API_KEY` and `OPENROUTER_MODEL` in the backend environment, then restart the backend. The dashboard displays the provider and model reported by `/api/system`; it never accepts or stores an API key. Scripted mode works without an OpenRouter configuration.

Local demonstration accounts are `emad` and `reviewer`, with password `agentscope-local`.

```powershell
npm.cmd run build
```

The UI uses a session cookie and the CSRF token returned by `/api/auth`. It polls the selected run as a fallback to its server-sent event subscription. Exact operation parameters and preview state are available on the approval card. The backend must enforce run ownership on every API and event stream.
