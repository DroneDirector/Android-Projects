// Ledgerly account helper (Supabase Edge Function).
//
// actions:
//   signup     { email, password, name }            -> creates a confirmed user (no e-mail needed)
//   questions  { email }                             -> the account's recovery questions + salts
//   recover    { email, index, verifier, password }  -> checks one answer; on success sets the new
//                                                       (derived) password and returns the wrapped key
//
// Answers never reach the server: the app sends only a PBKDF2-derived verifier, and the server
// stores only a SHA-256 hash of it. Five wrong answers lock recovery for an hour.
import "jsr:@supabase/functions-js/edge-runtime.d.ts";

const URL_ = Deno.env.get("SUPABASE_URL")!;
const KEY = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!;
const admin = { apikey: KEY, Authorization: `Bearer ${KEY}`, "Content-Type": "application/json" };
const cors = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, apikey, content-type",
};

const json = (body: unknown, status = 200) =>
  new Response(JSON.stringify(body), { status, headers: { ...cors, "Content-Type": "application/json" } });
const fail = (msg: string, status = 400) => json({ error: msg }, status);

async function sha256Hex(b64: string): Promise<string> {
  const bytes = Uint8Array.from(atob(b64), (c) => c.charCodeAt(0));
  const d = new Uint8Array(await crypto.subtle.digest("SHA-256", bytes));
  return [...d].map((x) => x.toString(16).padStart(2, "0")).join("");
}

function sameText(a: string, b: string): boolean {
  if (a.length !== b.length) return false;
  let r = 0;
  for (let i = 0; i < a.length; i++) r |= a.charCodeAt(i) ^ b.charCodeAt(i);
  return r === 0;
}

async function getRecovery(email: string) {
  const r = await fetch(`${URL_}/rest/v1/recovery?email=eq.${encodeURIComponent(email)}&select=*`, { headers: admin });
  const rows = await r.json();
  return Array.isArray(rows) && rows.length ? rows[0] : null;
}

async function patchRecovery(userId: string, fields: Record<string, unknown>) {
  await fetch(`${URL_}/rest/v1/recovery?user_id=eq.${userId}`, {
    method: "PATCH", headers: { ...admin, Prefer: "return=minimal" }, body: JSON.stringify(fields),
  });
}

Deno.serve(async (req) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: cors });
  if (req.method !== "POST") return fail("POST only", 405);
  let b: Record<string, unknown>;
  try { b = await req.json(); } catch { return fail("Bad request"); }
  const email = String(b.email ?? "").trim().toLowerCase();
  if (!email.includes("@")) return fail("Please enter a valid e-mail address.");

  switch (b.action) {
    case "signup": {
      const password = String(b.password ?? "");
      if (password.length < 32) return fail("Bad request");
      const r = await fetch(`${URL_}/auth/v1/admin/users`, {
        method: "POST", headers: admin,
        body: JSON.stringify({ email, password, email_confirm: true, user_metadata: { name: String(b.name ?? "") } }),
      });
      if (r.ok) return json({ ok: true });
      const e = await r.json().catch(() => ({}));
      const msg = String(e.msg ?? e.message ?? e.error_description ?? "");
      if (r.status === 422 || /already/i.test(msg)) return fail("There is already an account with this e-mail. Sign in instead.", 409);
      return fail(msg || "Couldn't create the account.", 500);
    }

    case "questions": {
      const row = await getRecovery(email);
      const qs = Array.isArray(row?.questions) ? row.questions : [];
      if (!row || qs.length === 0) return fail("Password recovery isn't set up for this e-mail.", 404);
      return json({
        questions: qs.map((q: Record<string, unknown>) => ({
          question: q.question, saltWrap: q.saltWrap, saltVerify: q.saltVerify, iterations: q.iterations,
        })),
      });
    }

    case "recover": {
      const row = await getRecovery(email);
      const qs = Array.isArray(row?.questions) ? row.questions : [];
      if (!row || qs.length === 0) return fail("Password recovery isn't set up for this e-mail.", 404);
      if (row.locked_until && new Date(row.locked_until) > new Date()) {
        return fail("Too many wrong answers. Please try again in an hour.", 429);
      }
      const i = Number(b.index);
      const q = qs[i];
      const password = String(b.password ?? "");
      if (!q || typeof b.verifier !== "string" || password.length < 32) return fail("Bad request");
      const ok = sameText(await sha256Hex(b.verifier), String(q.verifierHash ?? ""));
      if (!ok) {
        const attempts = (row.attempts ?? 0) + 1;
        await patchRecovery(row.user_id, attempts >= 5
          ? { attempts: 0, locked_until: new Date(Date.now() + 3600_000).toISOString() }
          : { attempts });
        return fail(attempts >= 5 ? "Too many wrong answers. Please try again in an hour." : "That answer isn't right.", 403);
      }
      const r = await fetch(`${URL_}/auth/v1/admin/users/${row.user_id}`, {
        method: "PUT", headers: admin, body: JSON.stringify({ password }),
      });
      if (!r.ok) return fail("Couldn't set the new password. Please try again.", 500);
      await patchRecovery(row.user_id, { attempts: 0, locked_until: null });
      return json({ wrapped: q.wrapped, saltWrap: q.saltWrap, iterations: q.iterations });
    }
  }
  return fail("Unknown action");
});
