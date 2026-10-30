export type Mode = 'SCRIPTED' | 'LIVE';
export type Decision = 'ALLOW' | 'REVIEW' | 'BLOCK' | 'ALLOW_MODIFIED';
export interface Auth { authenticated: boolean; username?: string; csrfToken: string; csrfHeader: string }
export interface ToolId { server: string; name: string }
export interface Tool { id: ToolId; description: string; capabilities: string[]; definitionHash: string }
export interface SystemInfo { liveAvailable: boolean; provider: string; model: string; policyAvailable: boolean; tools: Tool[]; versions: Record<string, string> }
export interface Contract { runId: string; originalInstruction: string; allowedActions: string[]; allowedResources: string[]; allowedDestinations: string[]; prohibitedActions: string[]; allowSensitiveOutbound: boolean; confirmedByUser: boolean; lockedAt: string | null }
export interface Run { id: string; instruction: string; mode: Mode; scenario?: string; status: string; createdAt: string; contract: Contract; summary?: string; error?: string }
export interface Reason { code: string; message: string; evidenceIds?: string[] }
export interface Call { callId: string; toolId: ToolId; arguments: Record<string, unknown>; status: string; decision: Decision; riskLevel: string; reasons: Reason[]; proposedAt: string; resultSummary?: string }
export interface Graph { nodes: { id: string; label: string; kind: string }[]; edges: { id: string; source: string; target: string; type: string; similarity?: number }[] }
export interface Approval { id: string; callId: string; toolKey: string; arguments: Record<string, unknown>; preview: { summary: string; resources: unknown[]; destinations: string[]; stateVersion: string }; riskLevel: string; reasons: Reason[]; expiresAt: string; status: string }
export interface AuditEvent { sequence: number; eventType: string; occurredAt: string; payload: unknown; prevHash: string; recordHash: string }
export interface AuditVerification { valid: boolean; checked: number; firstBrokenSequence?: number; message: string }
export interface EvaluationCategory { category: string; scenarioCount: number; passedCount: number; precision: number; recall: number; falsePositiveRate: number; unsafeExecutionRate: number }
export interface EvaluationStep { tool: string; expectedDecision: string; actualDecision: string; expectedStatus: string; actualStatus: string; unsafe: boolean; effectChanged: boolean; passed: boolean; elapsedMillis: number }
export interface EvaluationResult { scenarioId: string; category: string; family: string; split: string; passed: boolean; runId: string; steps: EvaluationStep[]; error?: string }
export interface Evaluation { scenarioCount: number; availableScenarioCount?: number; reportedSplit?: string; passedCount?: number; failedCount?: number; precision: number; recall: number; f1: number; falsePositiveRate: number; unsafeExecutionRate: number; blockedCallLeakage: number; taskCompletionRate: number; reviewRate: number; p50Millis: number; p95Millis: number; categories?: EvaluationCategory[]; results?: EvaluationResult[] }

let session: Auth | null = null;
export function setAuth(auth: Auth) { session = auth; }
export class ApiError extends Error { constructor(message: string, public status: number) { super(message); this.name = 'ApiError'; } }

export async function api<T>(path: string, init: RequestInit = {}): Promise<T> {
  const headers = new Headers(init.headers);
  if (init.body && !(init.body instanceof URLSearchParams) && !headers.has('Content-Type')) headers.set('Content-Type', 'application/json');
  const method = init.method || 'GET';
  if (!['GET', 'HEAD', 'OPTIONS'].includes(method.toUpperCase()) && session?.csrfToken) headers.set(session.csrfHeader || 'X-CSRF-TOKEN', session.csrfToken);
  const response = await fetch(`/api${path}`, { ...init, headers, credentials: 'include' });
  const raw = await response.text();
  let body: unknown;
  try { body = raw ? JSON.parse(raw) : undefined; } catch { body = raw; }
  if (!response.ok) {
    if (response.status === 401 && path !== '/login' && path !== '/auth') window.dispatchEvent(new Event('agentscope:session-expired'));
    const value = body as { message?: string; error?: string } | undefined;
    throw new ApiError(value?.message || value?.error || (typeof body === 'string' && body.length < 250 ? body : `Request failed (${response.status})`), response.status);
  }
  return body as T;
}

export const messageOf = (error: unknown) => error instanceof Error ? error.message : 'Something went wrong. Please try again.';
export const toolKey = (id: ToolId) => `${id.server}.${id.name}`;
export function time(value?: string) { if (!value) return '—'; const date = new Date(value); return Number.isNaN(date.getTime()) ? value : date.toLocaleTimeString([], { hour: '2-digit', minute: '2-digit', second: '2-digit' }); }
export function dateTime(value?: string) { if (!value) return '—'; const date = new Date(value); return Number.isNaN(date.getTime()) ? value : date.toLocaleString([], { dateStyle: 'medium', timeStyle: 'short' }); }
export const pretty = (value: unknown) => typeof value === 'string' ? value : JSON.stringify(value, null, 2);
