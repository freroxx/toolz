// Supabase Edge Function: upload encrypted Whisper image bytes to ImgBB.
//
// Key rotation + durable queue:
//   Secrets IMGBB_API_KEY (primary), IMGBB_API_KEY_2, IMGBB_API_KEY_3 are
//   tried in order (starting from the last key that worked in this isolate);
//   rate-limit / auth / 5xx / network failures fall through to the next key.
//   When every key fails retryably the validated job is queued in
//   public.whisper_upload_queue and the caller gets 202 {queued, job_id};
//   queued jobs drain with exponential backoff whenever any upload/poll
//   request arrives (whisper_upload_queue_claim RPC), and the client polls
//   POST {job_id} until the job completes. Non-retryable failures (bad
//   payload) never queue.
import { serve } from "https://deno.land/std@0.224.0/http/server.ts";
// V2-FIX (reviewwhisper.md): module-level declarations were spliced INSIDE the import
// braces below (invalid syntax); the helper now lives under the completed import.
import { createRemoteJWKSet, jwtVerify } from "https://esm.sh/jose@5.9.6";
// -- INLINED from _shared/attest.ts (dashboard deploys are single-file;
//    keep in sync with the canonical copy) --
// Shared anti-mod attestation gate for Whisper edge functions.
//
// Server-side counterpart of PlayIntegrityAttestor.kt (Android client).
// Runs WITHOUT any Google Cloud key: strict package + signing-cert + version
// check driven purely by request headers vs function secrets.
//
// Required secrets (supabase secrets set):
//   OFFICIAL_PACKAGE      e.g. "com.frerox.toolz" (default when unset)
//   OFFICIAL_CERT_SHA256  upper/lower/colon-separated accepted; enforced only
//                         when set (unset = warn + pass cert check)
//   MIN_VERSION_CODE      e.g. "18"; defaults to 18 when unset/invalid
// Optional (Play Integrity verdict path, used by whisper-attest):
//   PLAY_INTEGRITY_ENABLED  "true" to ALSO require X-Play-Integrity-Token
//                           presence (JWT verdict is verified server-side
//                           in whisper-attest; this shared gate only
//                           checks presence). OPTIONAL AND DISABLED BY
//                           DEFAULT: the enforced baseline is
//                           cert + package + version ONLY — no Google
//                           JWT required, no Google API dependency.
//                           Keep it unset/"false" for the FOSS-safe
//                           GitHub-APK build: the local-only Android
//                           attestor (PlayIntegrityAttestor.kt) never
//                           sends the token, so enabling this would
//                           reject every current client.
//
// Import from function code with a relative path:
//   import { attestBlockedResponse } from "../_shared/attest.ts";
//
// Usage (3 lines at the top of serve(), AFTER auth, BEFORE any quota/RPC):
//   const blocked = await attestBlockedResponse(request, { userId });
//   if (blocked) return blocked;
//
// Denied callers get HTTP 428 + { error, attest:false } and a best-effort row
// in public.whisper_attest_log (see supabase/functions/whisper-attest/README.md
// for the table SQL — intentionally NOT appended to main-whisper-sql.sql here
// to avoid migration-file ownership collisions).

export const ATTEST_BLOCK_MESSAGE =
  "Unofficial build blocked - install official Toolz APK";

export const HEADER_INTEGRITY_TOKEN = "x-play-integrity-token";
export const HEADER_PACKAGE = "x-app-package";
export const HEADER_CERT = "x-app-cert-sha256";
export const HEADER_VERSION = "x-app-versioncode";

export interface AttestVerdict {
  ok: boolean;
  reason: string;
}

function normCert(raw: string): string {
  return raw.replace(/:/g, "").replace(/\s+/g, "").toUpperCase();
}

/** Pure header check — no I/O, safe to unit-test. */
export function verifyAttestHeaders(req: Request): AttestVerdict {
  const officialPkg =
    Deno.env.get("OFFICIAL_PACKAGE") ?? "com.frerox.toolz";
  const officialCert = normCert(Deno.env.get("OFFICIAL_CERT_SHA256") ?? "");
  const minCode = parseInt(Deno.env.get("MIN_VERSION_CODE") ?? "18", 10) || 18;

  const pkg = (req.headers.get(HEADER_PACKAGE) ?? "").trim();
  const cert = normCert(req.headers.get(HEADER_CERT) ?? "");
  const vcode = parseInt(req.headers.get(HEADER_VERSION) ?? "0", 10) || 0;

  if (!pkg || pkg !== officialPkg) {
    return { ok: false, reason: `package_mismatch:${pkg.slice(0, 80)}` };
  }
  if (officialCert) {
    if (!cert || cert !== officialCert) {
      return { ok: false, reason: "cert_mismatch" };
    }
  } else {
    console.warn("attest: OFFICIAL_CERT_SHA256 unset — cert check skipped");
  }
  if (minCode > 0 && vcode < minCode) {
    return { ok: false, reason: `stale_version:${vcode}<${minCode}` };
  }
  // Optional Play token presence check — DISABLED BY DEFAULT (see header
  // comment). Full JWT verdict verification lives in whisper-attest (needs
  // the Google API call); the per-function gate only enforces presence so a
  // token-stripped replay cannot silently downgrade to headers-only.
  if ((Deno.env.get("PLAY_INTEGRITY_ENABLED") ?? "") === "true") {
    const token = (req.headers.get(HEADER_INTEGRITY_TOKEN) ?? "").trim();
    if (!token) return { ok: false, reason: "integrity_token_missing" };
  }
  return { ok: true, reason: "ok" };
}

/** Best-effort denial log. Never throws, never blocks the caller. */
export async function logAttestDenied(
  supabaseUrl: string,
  serviceKey: string,
  entry: { reason: string; userId?: string; pkg?: string; version?: string },
): Promise<void> {
  try {
    await fetch(`${supabaseUrl}/rest/v1/whisper_attest_log`, {
      method: "POST",
      headers: {
        apikey: serviceKey,
        Authorization: `Bearer ${serviceKey}`,
        "Content-Type": "application/json",
        Prefer: "return=minimal",
      },
      body: JSON.stringify({
        user_id: entry.userId ?? null,
        reason: entry.reason.slice(0, 120),
        pkg: (entry.pkg ?? "").slice(0, 160),
        version_code: entry.version ?? null,
      }),
      signal: AbortSignal.timeout(5000),
    });
  } catch (e) {
    // Logging must never fail the request path.
    console.error("attest log failed (best-effort)", e instanceof Error ? e.message : e);
  }
}

function attestJson(body: unknown, status: number): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: {
      "Content-Type": "application/json",
      "Access-Control-Allow-Origin": "*",
      "Cache-Control": "no-store",
    },
  });
}

/**
 * Returns a 428 Response when the caller fails attestation, else null.
 * Pass the already-verified userId (when the function has one) for the log row.
 */
export async function attestBlockedResponse(
  req: Request,
  opts: { userId?: string } = {},
): Promise<Response | null> {
  const verdict = verifyAttestHeaders(req);
  if (verdict.ok) return null;
  const supabaseUrl = Deno.env.get("SUPABASE_URL") ?? "";
  const serviceKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY") ?? "";
  if (supabaseUrl && serviceKey) {
    // Fire-and-forget is wrong here (isolate may freeze); await with its own timeout.
    await logAttestDenied(supabaseUrl, serviceKey, {
      reason: verdict.reason,
      userId: opts.userId,
      pkg: req.headers.get(HEADER_PACKAGE) ?? "",
      version: req.headers.get(HEADER_VERSION) ?? "",
    });
  }
  console.error("attest denied", verdict.reason);
  return attestJson(
    { error: ATTEST_BLOCK_MESSAGE, attest: false, reason: verdict.reason },
    428,
  );
}
// -- END inlined attest helper --


// Lazily-built JWKS verifier: building at module-eval time would throw on a cold
// start if SUPABASE_URL were ever absent, turning EVERY request into a 500.
let _remoteJWKS: ReturnType<typeof createRemoteJWKSet> | null = null;
function jwks() {
  if (_remoteJWKS === null) {
    _remoteJWKS = createRemoteJWKSet(
      new URL(`${Deno.env.get("SUPABASE_URL") ?? ""}/auth/v1/.well-known/jwks.json`),
    );
  }
  return _remoteJWKS;
}

// M-19 FIX (reviewwhisper.md): 12 MB local abuse bound. The real client pipeline
// caps ciphertext at 5 MiB -> ~6.7 MiB PNG -> ~8.9 MiB base64, so this ceiling never
// rejects a legitimate payload. It is deliberately independent of ImgBB's own
// documented upload limit (~32 MB), which is not an abuse bound of ours.
// V2-FIX (reviewwhisper.md): stale comment claimed "lowered from 32 MB" as if ImgBB's
// acceptance window were the constraint — it never was.
const MAX_BASE64_LENGTH = 12 * 1024 * 1024;
const MIN_EXPIRY = 60;
const MAX_EXPIRY = 15_552_000;
// Daily upload cap per user (mirrored by the whisper_upload_quota table's RLS).
const QUOTA_PER_DAY = 50;
// ImgBB key rotation + durable queue bounds.
const QUEUE_MAX_ATTEMPTS = 50;
const QUEUE_BASE_BACKOFF_MS = 30_000;
const QUEUE_MAX_BACKOFF_MS = 120_000;
const DRAIN_CLAIM_LIMIT = 3;
// Whole-request budget: every ImgBB attempt and drain pass stops starting
// new work after this, keeping the response inside the client's 45s read cap.
const REQUEST_BUDGET_MS = 35_000;
const ATTEMPT_TIMEOUT_MS = 12_000;
// Index (into imgbbKeys()) of the last key that succeeded in this isolate;
// ephemeral by design — cold starts simply re-probe from the primary key.
let lastGoodKeyIdx = 0;

function imgbbKeys(): string[] {
  const keys = [
    Deno.env.get("IMGBB_API_KEY"),
    Deno.env.get("IMGBB_API_KEY_2"),
    Deno.env.get("IMGBB_API_KEY_3"),
  ].filter((k): k is string => !!k && k.length > 0);
  return [...new Set(keys)];
}

type UploadOutcome =
  | { kind: "ok"; url: string; deleteUrl: string; imageId: string | null }
  | { kind: "fatal"; message: string }
  | { kind: "retryable"; message: string };

async function tryUploadWithKeys(
  imageB64: string,
  name: string,
  expiration: number | undefined,
  deadlineAt: number,
): Promise<UploadOutcome> {
  const keys = imgbbKeys();
  if (keys.length === 0) return { kind: "fatal", message: "Image hosting is not configured" };
  let lastMessage = "Encrypted image upload failed";
  for (let i = 0; i < keys.length; i++) {
    const keyIdx = (lastGoodKeyIdx + i) % keys.length;
    const remaining = deadlineAt - Date.now();
    if (remaining < 3_000) break;
    const form = new FormData();
    form.set("image", imageB64);
    form.set("name", name || "whisper");
    // The API key travels as a form field (ImgBB accepts `key` there), keeping it out
    // of the URL where it could leak into access logs and referrer headers.
    form.set("key", keys[keyIdx]);
    if (expiration !== undefined) form.set("expiration", String(expiration));
    let upstream: Response;
    try {
      upstream = await fetch("https://api.imgbb.com/1/upload", {
        method: "POST",
        body: form,
        signal: AbortSignal.timeout(Math.min(ATTEMPT_TIMEOUT_MS, remaining)),
      });
    } catch (uploadError) {
      console.error("ImgBB upload threw", keyIdx, uploadError instanceof Error ? uploadError.message : uploadError);
      lastMessage = "Encrypted image upload failed";
      continue;
    }
    let result: any = null;
    try { result = await upstream.json(); } catch { /* handled below */ }
    const uploadedUrl = typeof result?.data?.url === "string" ? result.data.url : "";
    const deleteUrl = typeof result?.data?.delete_url === "string" ? result.data.delete_url : "";
    if (upstream.ok && result?.success && uploadedUrl && deleteUrl) {
      lastGoodKeyIdx = keyIdx;
      return { kind: "ok", url: uploadedUrl, deleteUrl, imageId: typeof result.data.id === "string" ? result.data.id : null };
    }
    console.error("ImgBB upload attempt failed", keyIdx, upstream.status);
    // 400 = the payload itself is rejected identically by every key — fail fast.
    if (upstream.status === 400) return { kind: "fatal", message: "Encrypted image upload failed" };
    lastMessage = "Encrypted image upload failed";
  }
  return { kind: "retryable", message: lastMessage };
}

async function refundQuota(baseUrl: string, serviceKey: string, uid: string, day: string): Promise<void> {
  try {
    await fetch(`${baseUrl}/rest/v1/rpc/whisper_refund_upload_quota`, {
      method: "POST",
      headers: {
        apikey: serviceKey,
        Authorization: `Bearer ${serviceKey}`,
        "Content-Type": "application/json",
      },
      body: JSON.stringify({ p_uid: uid, p_day: day }),
    });
  } catch (refundError) {
    console.error("whisper_refund_upload_quota failed (best-effort)", refundError instanceof Error ? refundError.message : refundError);
  }
}

async function recordOwnership(
  supabaseUrl: string,
  serviceKey: string,
  userId: string,
  uploadedUrl: string,
  deleteUrl: string,
  imageId: string | null,
): Promise<void> {
  try {
    const ownershipRes = await fetch(`${supabaseUrl}/rest/v1/whisper_image_ownership`, {
      method: "POST",
      headers: {
        apikey: serviceKey,
        Authorization: `Bearer ${serviceKey}`,
        "Content-Type": "application/json",
        Prefer: "return=minimal",
      },
      body: JSON.stringify({
        user_id: userId,
        image_id: imageId,
        delete_url: deleteUrl,
        url: uploadedUrl,
      }),
    });
    if (!ownershipRes.ok) console.error("whisper_image_ownership insert failed", ownershipRes.status);
  } catch (ownershipError) {
    console.error("whisper_image_ownership insert threw (best-effort)", ownershipError instanceof Error ? ownershipError.message : ownershipError);
  }
}

interface QueuedJob {
  q_id: string;
  q_user_id: string;
  q_image: string;
  q_name: string;
  q_expiration: number | null;
  q_attempts: number;
  q_quota_day: string;
}

async function drainQueue(
  supabaseUrl: string,
  serviceKey: string,
  deadlineAt: number,
  limit: number,
): Promise<void> {
  let jobs: QueuedJob[] = [];
  try {
    const res = await fetch(`${supabaseUrl}/rest/v1/rpc/whisper_upload_queue_claim`, {
      method: "POST",
      headers: {
        apikey: serviceKey,
        Authorization: `Bearer ${serviceKey}`,
        "Content-Type": "application/json",
      },
      body: JSON.stringify({ p_limit: limit, p_lease_seconds: 600 }),
      signal: AbortSignal.timeout(10_000),
    });
    if (!res.ok) return;
    const body = await res.json().catch(() => null);
    if (Array.isArray(body)) jobs = body as QueuedJob[];
  } catch {
    return;
  }
  for (const job of jobs) {
    if (Date.now() >= deadlineAt) break;
    const outcome = await tryUploadWithKeys(
      job.q_image,
      job.q_name,
      job.q_expiration ?? undefined,
      deadlineAt,
    );
    const patch = async (fields: Record<string, unknown>) => {
      await fetch(`${supabaseUrl}/rest/v1/whisper_upload_queue?id=eq.${job.q_id}`, {
        method: "PATCH",
        headers: {
          apikey: serviceKey,
          Authorization: `Bearer ${serviceKey}`,
          "Content-Type": "application/json",
          Prefer: "return=minimal",
        },
        body: JSON.stringify({ ...fields, updated_at: new Date().toISOString() }),
        signal: AbortSignal.timeout(10_000),
      }).catch(() => null);
    };
    if (outcome.kind === "ok") {
      await recordOwnership(supabaseUrl, serviceKey, job.q_user_id, outcome.url, outcome.deleteUrl, outcome.imageId);
      await patch({ status: "done", result_url: outcome.url, result_delete_url: outcome.deleteUrl, last_error: null });
    } else if (outcome.kind === "fatal") {
      await patch({ status: "failed", last_error: outcome.message });
      await refundQuota(supabaseUrl, serviceKey, job.q_user_id, job.q_quota_day);
    } else {
      const attempts = job.q_attempts + 1;
      if (attempts >= QUEUE_MAX_ATTEMPTS) {
        await patch({ status: "failed", attempts, last_error: outcome.message });
        await refundQuota(supabaseUrl, serviceKey, job.q_user_id, job.q_quota_day);
      } else {
        const backoff = Math.min(QUEUE_BASE_BACKOFF_MS * 2 ** job.q_attempts, QUEUE_MAX_BACKOFF_MS);
        await patch({
          status: "pending",
          attempts,
          next_attempt_at: new Date(Date.now() + backoff).toISOString(),
          last_error: outcome.message,
        });
      }
    }
  }
}

serve(async (request) => {
  // 1. Handle preflight CORS requests
  if (request.method === "OPTIONS") {
    return new Response("ok", { headers: { "Access-Control-Allow-Origin": "*" } });
  }

  if (request.method !== "POST") return json({ error: "Method not allowed" }, 405);

  const startedAt = Date.now();
  const deadlineAt = startedAt + REQUEST_BUDGET_MS;

  // Reject oversized bodies before parsing them: a declared Content-Length over the
  // ceiling never gets buffered into memory. Chunked requests without the header are
  // still bounded by the base64 payload validation below.
  const rawLen = request.headers.get("content-length");
  const contentLength = rawLen ? parseInt(rawLen, 10) : 0;
  if (rawLen && isNaN(contentLength)) return json({ error: "Invalid content length" }, 400);
  if (!isNaN(contentLength) && contentLength > 40 * 1024 * 1024) return json({ error: "Request too large" }, 413);

  const authHeader = request.headers.get("Authorization");
  if (!authHeader?.startsWith("Bearer ")) return json({ error: "Unauthorized" }, 401);

  // Verify JWT in-function (defense-in-depth even with verify_jwt=true at gateway)
  // to prevent forged sub claims if gateway is bypassed or misconfigured.
  const userId = await extractVerifiedUserId(authHeader.slice(7));
  if (!userId) return json({ error: "Unauthorized" }, 401);

  // Anti-mod gate: unofficial builds stop here (428), BEFORE quota is consumed.
  const blocked = await attestBlockedResponse(request, { userId });
  if (blocked) return blocked;

  const supabaseUrl = Deno.env.get("SUPABASE_URL");
  // V2-FIX (reviewwhisper.md): quota RPCs are now service-role-only (uid-parameterized),
  // so the anon key is no longer needed here; the service role key is mandatory.
  const serviceRoleKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY");
  if (!supabaseUrl) return json({ error: "Server misconfigured" }, 500);
  // Fail closed: without the service role key the uid-parameterized RPCs are
  // unreachable, so uploads must not proceed.
  if (!serviceRoleKey) return json({ error: "Server misconfigured" }, 503);

  // Parse + validate the payload BEFORE consuming quota (M-3 FIX part 1): invalid or
  // oversized bodies no longer burn one of the caller's scarce daily slots.
  let image = "";
  let name = "whisper";
  let expiration: number | undefined = undefined;
  let jobId = "";
  try {
    const payload = await request.json();
    image = typeof payload.image === "string" ? payload.image : "";
    jobId = typeof payload.job_id === "string" ? payload.job_id : "";
    name = typeof payload.name === "string" ? payload.name.replace(/[^a-zA-Z0-9_-]/g, "").slice(0, 80) : "whisper";
    expiration = payload.expiration == null ? undefined : Number(payload.expiration);

    if (!jobId && (!image || image.length > MAX_BASE64_LENGTH || image.length % 4 !== 0)) {
      return json({ error: "Invalid encrypted image payload" }, 400);
    }
    // Validate base64 without giant regex (avoid 50-200ms isolate block for large payloads)
    let validB64 = true;
    for (let i = 0; i < image.length; i++) {
      const c = image.charCodeAt(i);
      if (!(c >= 65 && c <= 90 || c >= 97 && c <= 122 || c >= 48 && c <= 57 || c === 43 || c === 47 || c === 61)) { validB64 = false; break; }
    }
    if (!validB64) return json({ error: "Invalid encrypted image payload" }, 400);

    // Robustness: Validate expiration range
    if (expiration !== undefined && (!Number.isInteger(expiration) || expiration < MIN_EXPIRY || expiration > MAX_EXPIRY)) {
      return json({ error: "Invalid image expiration" }, 400);
    }
  } catch {
    return json({ error: "Invalid request" }, 400);
  }

  // Queue poll: {job_id} without image. Drains due jobs first (this poll may
  // itself complete the job), then reports the job's state. Never touches quota.
  if (jobId && !image) {
    if (!/^[0-9a-f-]{36}$/i.test(jobId)) return json({ error: "Invalid job id" }, 400);
    await drainQueue(supabaseUrl, serviceRoleKey, deadlineAt, DRAIN_CLAIM_LIMIT);
    try {
      const jobRes = await fetch(
        `${supabaseUrl}/rest/v1/whisper_upload_queue?select=id,status,result_url,result_delete_url,last_error&id=eq.${jobId}&user_id=eq.${userId}`,
        {
          headers: { apikey: serviceRoleKey, Authorization: `Bearer ${serviceRoleKey}` },
          signal: AbortSignal.timeout(10_000),
        },
      );
      if (!jobRes.ok) return json({ error: "Upload queue unavailable" }, 503);
      const rows = await jobRes.json().catch(() => null);
      const row = Array.isArray(rows) ? rows[0] : undefined;
      if (!row) return json({ error: "Upload job not found" }, 404);
      if (row.status === "done") {
        return json({ status: "done", url: row.result_url, id: row.result_delete_url }, 200);
      }
      if (row.status === "failed") {
        return json({ status: "failed", error: row.last_error ?? "Encrypted image upload failed" }, 200);
      }
      return json({ status: row.status, queued: true, job_id: jobId }, 202);
    } catch (pollError) {
      console.error("whisper_upload_queue poll failed", pollError instanceof Error ? pollError.message : pollError);
      return json({ error: "Upload queue unavailable" }, 503);
    }
  }

  // Atomic per-user daily quota via RPC — serializes concurrent bursts, no undercount.
  // FAIL CLOSED (was fail-open): an RPC outage must not become an unlimited upload
  // window. The RPC ships with migration 20260822 (uid-parameterized variant: 20260827);
  // if it is missing, uploads stay down.
  // V2-FIX (reviewwhisper.md): called with the SERVICE ROLE key and the verified userId
  // as p_uid — the old user-token forwarding let any authenticated caller increment an
  // arbitrary row once the RPC took p_uid; the RPC itself now rejects non-service callers.
  const today = new Date().toISOString().slice(0, 10);

  // Compensating decrement (M-3 FIX part 2): an ImgBB outage must not eat
  // the caller's daily slots. Floor-at-zero semantics live in the SQL
  // function; refundQuota is the module-level helper above.

  try {
    const quotaRes = await fetch(`${supabaseUrl}/rest/v1/rpc/whisper_increment_upload_quota`, {
      method: "POST",
      headers: {
        apikey: serviceRoleKey,
        Authorization: `Bearer ${serviceRoleKey}`,
        "Content-Type": "application/json",
      },
      body: JSON.stringify({ p_uid: userId, p_day: today }),
    });
    if (!quotaRes.ok) {
      // V2-FIX (reviewwhisper.md): log status code + first 120 chars only — full
      // PostgREST bodies can carry row data or internal details into the logs.
      const errText = (await quotaRes.text().catch(() => "")).slice(0, 120);
      console.error("whisper_increment_upload_quota failed", quotaRes.status, errText);
      return json({ error: "Upload quota service unavailable" }, 503);
    }
    const count = Number(await quotaRes.json());
    if (count > QUOTA_PER_DAY) {
      // V2-FIX (reviewwhisper.md): the increment already happened, so an over-limit
      // attempt must be refunded or every rejected upload permanently inflates the
      // counter and locks the user out early.
      await refundQuota(supabaseUrl, serviceRoleKey, userId, today);
      return json({ error: "Daily upload limit reached" }, 429);
    }
  } catch (quotaError) {
    console.error("whisper_increment_upload_quota failed", quotaError);
    return json({ error: "Upload quota service unavailable" }, 503);
  }

  if (imgbbKeys().length === 0) {
    await refundQuota(supabaseUrl, serviceRoleKey, userId, today);
    return json({ error: "Image hosting is not configured" }, 503);
  }

  const outcome = await tryUploadWithKeys(image, name || "whisper", expiration, deadlineAt);

  if (outcome.kind === "ok") {
    // Record ownership so whisper-image-delete can authorize deletions
    // object-level (the delete capability alone was a bearer token anyone
    // could replay). Best-effort: never fail a completed upload.
    await recordOwnership(supabaseUrl, serviceRoleKey, userId, outcome.url, outcome.deleteUrl, outcome.imageId);
    // Opportunistically drain queued jobs with whatever budget remains.
    if (Date.now() < deadlineAt) {
      await drainQueue(supabaseUrl, serviceRoleKey, deadlineAt, 2);
    }
    return json({
      url: outcome.url,
      // This capability URL is encrypted inside the Whisper attachment envelope.
      id: outcome.deleteUrl
    }, 200);
  }

  if (outcome.kind === "fatal") {
    await refundQuota(supabaseUrl, serviceRoleKey, userId, today);
    return json({ error: "Encrypted image upload failed" }, 502);
  }

  // Every key failed retryably (rate limit / outage): persist the validated
  // job and let the queue drain it with backoff. The quota slot stays
  // consumed and is refunded by the drain only on terminal failure.
  let enqueuedId: string | null = null;
  try {
    const enqueueRes = await fetch(`${supabaseUrl}/rest/v1/whisper_upload_queue`, {
      method: "POST",
      headers: {
        apikey: serviceRoleKey,
        Authorization: `Bearer ${serviceRoleKey}`,
        "Content-Type": "application/json",
        Prefer: "return=representation",
      },
      body: JSON.stringify({
        user_id: userId,
        image,
        name: name || "whisper",
        expiration: expiration ?? null,
        quota_day: today,
      }),
      signal: AbortSignal.timeout(10_000),
    });
    if (enqueueRes.ok) {
      const rows = await enqueueRes.json().catch(() => null);
      enqueuedId = Array.isArray(rows) && rows[0]?.id ? String(rows[0].id) : null;
    } else {
      console.error("whisper_upload_queue insert failed", enqueueRes.status);
    }
  } catch (enqueueError) {
    console.error("whisper_upload_queue insert threw", enqueueError instanceof Error ? enqueueError.message : enqueueError);
  }
  if (!enqueuedId) {
    await refundQuota(supabaseUrl, serviceRoleKey, userId, today);
    return json({ error: "Encrypted image upload failed" }, 502);
  }
  return json({ queued: true, job_id: enqueuedId }, 202);
});

// Key-type-agnostic JWT verification (FIX for "Unauthorized" on projects using the
// newer asymmetric JWT signing keys):
//   1. Fast path — legacy symmetric HS256 via SUPABASE_JWT_SECRET.
//   2. Fallback — asymmetric ES256/RS256/EdDSA tokens verified against the project's
//      JWKS at /auth/v1/.well-known/jwks.json (createRemoteJWKSet fetches lazily and
//      caches, so this costs one request per cold start).
// The gateway's verify_jwt=true already rejected invalid tokens before us; this
// in-function check stays as defense-in-depth but must not depend on key type.

async function extractVerifiedUserId(jwt: string): Promise<string | null> {
  const secret = Deno.env.get("SUPABASE_JWT_SECRET");
  if (secret) {
    try {
      const { payload } = await jwtVerify(jwt, new TextEncoder().encode(secret), { algorithms: ["HS256"] });
      if (typeof payload.sub === "string") return payload.sub;
    } catch { /* not an HS256 token or secret mismatch — try asymmetric below */ }
  }
  try {
    const { payload } = await jwtVerify(jwt, jwks(), { algorithms: ["ES256", "RS256", "EdDSA"] });
    return typeof payload.sub === "string" ? payload.sub : null;
  } catch {
    return null;
  }
}

function json(body: unknown, status: number) {
  return new Response(JSON.stringify(body), {
    status,
    headers: {
      "Content-Type": "application/json",
      "Access-Control-Allow-Origin": "*"
    },
  });
}
