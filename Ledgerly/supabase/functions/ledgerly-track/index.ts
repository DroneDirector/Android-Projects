// Ledgerly "seen" tracking: a 1×1 transparent GIF that records when an e-mail was opened.
// Public (no login) — the random token is the only key. Nothing else about the e-mail is stored.
import { createClient } from "npm:@supabase/supabase-js@2";

const GIF = Uint8Array.from(atob("R0lGODlhAQABAIAAAAAAAP///yH5BAEAAAAALAAAAAABAAEAAAIBRAA7"), (c) => c.charCodeAt(0));
const admin = createClient(Deno.env.get("SUPABASE_URL")!, Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!);

Deno.serve(async (req) => {
  const t = new URL(req.url).searchParams.get("t") ?? "";
  if (/^[a-f0-9]{32,64}$/.test(t)) {
    try {
      const { data } = await admin.from("email_opens").select("opens").eq("token", t).maybeSingle();
      if (data) {
        await admin.from("email_opens").update({ opens: data.opens + 1, last_at: new Date().toISOString() }).eq("token", t);
      } else {
        await admin.from("email_opens").insert({ token: t });
      }
    } catch (_) { /* never break the picture */ }
  }
  return new Response(GIF, {
    headers: {
      "Content-Type": "image/gif",
      "Cache-Control": "no-store, no-cache, must-revalidate, max-age=0",
      "Access-Control-Allow-Origin": "*",
    },
  });
});
