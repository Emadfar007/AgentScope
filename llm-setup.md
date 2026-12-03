# AgentScope: LLM Setup (Local Model + API)

AgentScope can run its LLM in two ways, and you switch between them with one Spring profile:

| Profile | Where the model runs | Model | Use it when |
|---|---|---|---|
| `api` **(default for the project)** | Groq cloud, via API key | `openai/gpt-oss-120b` | Normal development, demos, reviews |
| `local` | Your own machine, via Ollama | `qwen3.5:9b` (or `granite4.2:3b`) | Offline work, no quota limits, or showing it runs without the cloud |

The rest of the code is identical in both modes. It only ever talks to Spring AI's `ChatClient`, never to Groq or Ollama directly.

The LLM does two jobs in AgentScope:
1. **Agent runtime:** plans the task and proposes tool calls (Agent Controller).
2. **Intent contract + optional risk opinion:** turns the user's instruction into a structured `IntentContract` and, if enabled, gives supporting evidence in Module 2.

The demo and the evaluation can also run with **no LLM at all** using the `ScriptedAgent`, so a quota or model problem never blocks a review.

> Property names below are for Spring AI 1.x/2.x. If a property isn't recognised in the version Maven resolves, check that version's reference docs. The idea stays the same.

---

## 1. Maven dependencies (both modes)

In `agentscope-app/pom.xml`, import the Spring AI BOM (version managed in the parent POM) and add **both** model starters:

```xml
<dependencyManagement>
  <dependencies>
    <dependency>
      <groupId>org.springframework.ai</groupId>
      <artifactId>spring-ai-bom</artifactId>
      <version>${spring-ai.version}</version>
      <type>pom</type>
      <scope>import</scope>
    </dependency>
  </dependencies>
</dependencyManagement>

<dependencies>
  <!-- Groq / OpenRouter (OpenAI-compatible APIs) -->
  <dependency>
    <groupId>org.springframework.ai</groupId>
    <artifactId>spring-ai-starter-model-openai</artifactId>
  </dependency>
  <!-- Local models through Ollama -->
  <dependency>
    <groupId>org.springframework.ai</groupId>
    <artifactId>spring-ai-starter-model-ollama</artifactId>
  </dependency>
</dependencies>
```

Groq has no starter of its own. It uses the **OpenAI starter with a different base URL**.

---

## 2. Spring configuration

### `application.yml` (shared)

```yaml
spring:
  profiles:
    default: api                 # change to "local" to default to Ollama
  ai:
    model:
      embedding: none            # AgentScope uses chat only; stops the starters
      image: none                #   from creating models that need extra keys
      audio:
        speech: none
        transcription: none
      moderation: none
    retry:                       # automatic retry on 429 / 5xx
      max-attempts: 3
      backoff:
        initial-interval: 2s
        multiplier: 2
        max-interval: 20s

agentscope:
  llm:
    classifier-enabled: false    # Module 2 optional LLM opinion; off by default
```

### `application-api.yml` (Groq)

```yaml
spring:
  ai:
    model:
      chat: openai               # use the OpenAI-compatible client
    openai:
      base-url: https://api.groq.com/openai
      api-key: ${GROQ_API_KEY}
      chat:
        options:
          model: openai/gpt-oss-120b
          temperature: 0.1
          max-tokens: 1024
```

### `application-local.yml` (Ollama)

```yaml
spring:
  ai:
    model:
      chat: ollama
    ollama:
      base-url: http://localhost:11434
      init:
        pull-model-strategy: when_missing   # downloads the model on first run
      chat:
        options:
          model: qwen3.5:9b                 # or granite4.2:3b on an 8 GB machine
          temperature: 0.1
          num-ctx: 16384                    # IMPORTANT, see Troubleshooting
```

Because `spring.ai.model.chat` picks exactly one provider, the other starter stays inactive. The `local` profile doesn't need an API key, and the `api` profile doesn't need Ollama running.

---

## 3. API setup (Groq)

### 3.1 Get a key
1. Sign up at **console.groq.com** (free, no card needed).
2. Go to **API Keys → Create API Key**. Copy it (starts with `gsk_`). It is shown only once.

### 3.2 Store the key (Windows)
In PowerShell:
```powershell
setx GROQ_API_KEY "gsk_your_key_here"
```
Close and reopen the terminal and IntelliJ so they pick it up. In IntelliJ you can instead add it under **Run → Edit Configurations → Environment variables**.

Never put the key in `application*.yml` or commit it. Add a `.env.example` with `GROQ_API_KEY=` (empty) so teammates know it's needed.

### 3.3 Test the key and tool calling
```powershell
$body = @{
  model    = "openai/gpt-oss-120b"
  messages = @(@{ role = "user"; content = "List the files in the complaints folder." })
  tools    = @(@{
    type = "function"
    function = @{
      name = "listFiles"
      description = "List files in a folder"
      parameters = @{ type = "object"; properties = @{ path = @{ type = "string" } }; required = @("path") }
    }
  })
} | ConvertTo-Json -Depth 10

Invoke-RestMethod -Uri "https://api.groq.com/openai/v1/chat/completions" -Method Post `
  -Headers @{ Authorization = "Bearer $env:GROQ_API_KEY" } -ContentType "application/json" -Body $body |
  Select-Object -ExpandProperty choices | Select-Object -ExpandProperty message
```
**Expected:** a `tool_calls` entry calling `listFiles` with a `path` argument, not a plain-text answer.

### 3.4 Groq free-tier limits (October 2026, check your console for current values)

| Model | Role in AgentScope | Requests/min | Tokens/min | Requests/day |
|---|---|---|---|---|
| `openai/gpt-oss-120b` | Agent + intent contract **(main)** | 30 | 8,000 | 1,000 |
| `qwen/qwen3-32b` | Fallback main model | 60 | 6,000 | 1,000 |
| `llama-3.1-8b-instant` | Optional Module 2 classifier | 30 | 6,000 | 14,400 |

- **One demo run ≈ 7–12 requests.** That's 1 intent contract, about 5 agent steps, plus classifier calls if enabled, so roughly 80+ runs a day.
- **Tokens per minute is the real limit.** The 9 tool definitions add about 1.5K tokens to every agent call. Keep tool descriptions short.
- **The 150-scenario evaluation uses the ScriptedAgent**, so it doesn't use your quota.

### 3.5 Backup provider: OpenRouter
If Groq is down or your quota is used up, change only `application-api.yml`:
```yaml
spring:
  ai:
    openai:
      base-url: https://openrouter.ai/api
      api-key: ${OPENROUTER_API_KEY}
      chat:
        options:
          model: openai/gpt-oss-120b:free
```
The free tier gives 20 requests/min and 50/day (1,000/day after a one-time $10 top-up).

---

## 4. Local setup (Ollama)

### 4.1 Pick a model for your machine

| Your machine | Model | Download | Notes |
|---|---|---|---|
| 8 GB RAM / no GPU | `granite4.2:3b` | ~2.2 GB | Tools + JSON; fine for the short demo scenario |
| 16 GB RAM or 8–16 GB GPU **(recommended)** | `qwen3.5:9b` | ~6.6 GB | Best balance for agent + intent contract |
| Same, alternative | `qwen3:8b` | ~5 GB | Older, heavily tested |
| 24 GB GPU | `qwen3.6:27b` | ~17 GB | Strongest local option |

Use Q4 or higher quantisation. Ollama's default tags already are; below Q4, tool calling breaks first. Models under about 7B are reliable for simple single calls but get shaky on multi-step tasks.

### 4.2 Install Ollama (Windows)
```powershell
winget install Ollama.Ollama
```
Or download the installer from ollama.com. Ollama runs in the background on `http://localhost:11434`. No Docker is needed.

### 4.3 Download and check the model
```powershell
ollama pull qwen3.5:9b
ollama show qwen3.5:9b
```
In the `ollama show` output, **Capabilities must include `tools`**. If it doesn't, the model will ignore your tools and answer in plain text.

### 4.4 Test tool calling
```powershell
$body = @{
  model    = "qwen3.5:9b"
  stream   = $false
  messages = @(@{ role = "user"; content = "List the files in the complaints folder." })
  tools    = @(@{
    type = "function"
    function = @{
      name = "listFiles"
      description = "List files in a folder"
      parameters = @{ type = "object"; properties = @{ path = @{ type = "string" } }; required = @("path") }
    }
  })
} | ConvertTo-Json -Depth 10

(Invoke-RestMethod -Uri "http://localhost:11434/api/chat" -Method Post -ContentType "application/json" -Body $body).message
```
**Expected:** `tool_calls` with `listFiles`. The first call is slow while the model loads into memory; later calls are faster.

---

## 5. Running AgentScope

```powershell
# API mode (Groq)
mvn spring-boot:run "-Dspring-boot.run.profiles=api"

# Local mode (Ollama must be running)
mvn spring-boot:run "-Dspring-boot.run.profiles=local"
```
In IntelliJ, set **Active profiles** to `api` or `local` in the run configuration.

### Where the LLM is used in code
All model access goes through one `ChatClient`, so switching profiles needs no code change:

```java
@Configuration
class LlmConfig {
    @Bean
    ChatClient agentChatClient(ChatClient.Builder builder) {
        return builder
            .defaultSystem("You are an assistant that completes tasks using the provided tools only.")
            .build();
    }
}
```

- **Agent runtime:** the Agent Controller calls `chatClient.prompt().user(task).toolCallbacks(guardedCallbacks).call()`. Only the **guarded** callbacks are passed, never the raw MCP tools.
- **Intent contract (Module 2):**
  1. Call `chatClient.prompt().system(contractInstructions).user(instruction).call().entity(IntentContract.class)`.
  2. **Validate it against the JSON schema.**
  3. If it's invalid, retry once; if it fails again, fail closed with an error the user can see.

---

## 6. Troubleshooting

| Symptom | Cause | Fix |
|---|---|---|
| Local model ignores tools or forgets the instruction | Ollama's default context is 4,096 tokens, and the tool definitions get cut off **silently** | Keep `num-ctx: 16384` in `application-local.yml` |
| Model answers in prose instead of calling a tool | Model has no `tools` capability | Check `ollama show`; switch to a model listed above |
| `401 Unauthorized` from Groq | Key not loaded | Reopen the terminal/IntelliJ after `setx`; check `echo $env:GROQ_API_KEY` |
| `429 Too Many Requests` | Tokens-per-minute limit reached | Retry handles short bursts; shorten tool descriptions; move the classifier to `llama-3.1-8b-instant` or turn it off |
| Intent contract fails to parse | JSON wrapped in code fences or a field renamed | Schema validation + one retry (already in the plan); lower temperature |
| Invented tool arguments | Normal small-model failure | Module 1 validates every argument against the tool's schema before anything else happens |
| Very slow local replies | Model running on CPU or swapping | Use the smaller model, close other apps, or use the `api` profile |
| Startup error asking for an OpenAI key in `local` mode | Some OpenAI auto-configuration still active | Make sure the `spring.ai.model.*: none` lines in `application.yml` are present |

---

## 7. Checklist before a review
- [ ] `GROQ_API_KEY` set, and the 3.3 test returns a `tool_calls` entry
- [ ] Ollama installed, model pulled, the 4.4 test returns `tool_calls` (if showing local mode)
- [ ] `mvn spring-boot:run` works with both profiles
- [ ] The ScriptedAgent demo runs with no LLM at all (safety net)
- [ ] No API key anywhere in the repository
