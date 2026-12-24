import { withSupabase } from "npm:@supabase/server@1";
import { importPKCS8, SignJWT } from "npm:jose@6";

const account = JSON.parse(Deno.env.get("FIREBASE_SERVICE_ACCOUNT")!);

async function firebaseToken(): Promise<string> {
  const key = await importPKCS8(account.private_key, "RS256");
  const assertion = await new SignJWT({ scope: "https://www.googleapis.com/auth/firebase.messaging" })
    .setProtectedHeader({ alg: "RS256" })
    .setIssuer(account.client_email)
    .setAudience("https://oauth2.googleapis.com/token")
    .setIssuedAt()
    .setExpirationTime("5m")
    .sign(key);
  const response = await fetch("https://oauth2.googleapis.com/token", {
    method: "POST",
    body: new URLSearchParams({ grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer", assertion }),
  });
  if (!response.ok) throw new Error(`Google sign-in failed: ${await response.text()}`);
  return (await response.json()).access_token;
}

// Wakes the partner's phones. The message holds no note content; the app fetches that itself.
export default {
  fetch: withSupabase({ auth: "user" }, async (_request, context) => {
    const me = context.userClaims!.id;
    const members = await context.supabase.from("couple_members").select("user_id").neq("user_id", me);
    if (members.error) throw members.error;
    const partners = members.data.map((member) => member.user_id);

    const devices = await context.supabaseAdmin.from("devices").select("push_token").in("user_id", partners);
    if (devices.error) throw devices.error;
    if (devices.data.length === 0) return Response.json({ sent: 0 });

    const token = await firebaseToken();
    let sent = 0;
    for (const { push_token } of devices.data) {
      const response = await fetch(`https://fcm.googleapis.com/v1/projects/${account.project_id}/messages:send`, {
        method: "POST",
        headers: { Authorization: `Bearer ${token}`, "Content-Type": "application/json" },
        body: JSON.stringify({ message: { token: push_token, data: { type: "note" }, android: { priority: "HIGH" } } }),
      });
      if (response.ok) {
        sent++;
      } else if (response.status === 404) {
        // The app was removed from that phone.
        await context.supabaseAdmin.from("devices").delete().eq("push_token", push_token);
      } else {
        console.error("Push failed", response.status, await response.text());
      }
    }
    return Response.json({ sent });
  }),
};
