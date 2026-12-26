const ORIGIN = "https://gio09062009-droid.github.io";
const DB = "KATIA_MEMORY_DB";
const json = (data, status=200, headers={}) => new Response(JSON.stringify(data), {
  status, headers: {"Content-Type":"application/json; charset=utf-8", "Cache-Control":"no-store", ...headers}
});
const cors = (request) => {
  const origin = request.headers.get("Origin");
  if (origin && origin !== ORIGIN) return null;
  return {
    "Access-Control-Allow-Origin": ORIGIN,
    "Access-Control-Allow-Methods": "GET, POST, DELETE, OPTIONS",
    "Access-Control-Allow-Headers": "Content-Type, Authorization",
    "Access-Control-Max-Age": "86400",
    "Vary": "Origin"
  };
};
const randomHex = (bytes=32) => {
  const a = new Uint8Array(bytes); crypto.getRandomValues(a);
  return [...a].map(x=>x.toString(16).padStart(2,"0")).join("");
};
const sha256 = async (value) => {
  const digest = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(value));
  return [...new Uint8Array(digest)].map(x=>x.toString(16).padStart(2,"0")).join("");
};
const readJson = async (request, max=8192) => {
  const text = await request.text();
  if (text.length > max) throw new Error("BODY_TOO_LARGE");
  try { return JSON.parse(text); } catch { throw new Error("INVALID_JSON"); }
};
async function authenticate(request, env) {
  const header = request.headers.get("Authorization") || "";
  const match = header.match(/^Bearer ([a-f0-9]{64})$/i);
  if (!match) return null;
  const hash = await sha256(match[1].toLowerCase());
  const row = await env[DB].prepare(
    "SELECT s.user_id, s.session_id FROM user_sessions s WHERE s.token_hash = ? AND s.revoked_at IS NULL AND s.expires_at > strftime('%Y-%m-%dT%H:%M:%fZ','now') LIMIT 1"
  ).bind(hash).first();
  if (!row) return null;
  await env[DB].prepare("UPDATE user_sessions SET last_seen_at = strftime('%Y-%m-%dT%H:%M:%fZ','now') WHERE session_id = ?").bind(row.session_id).run();
  return row;
}
async function audit(env, userId, action, resourceId=null) {
  await env[DB].prepare("INSERT INTO memory_audit_events(event_id,user_id,action,resource_id) VALUES(?,?,?,?)")
    .bind(crypto.randomUUID(), userId, action, resourceId).run();
}
export default {
 async fetch(request, env) {
  const headers = cors(request);
  if (!headers) return json({error:"ORIGIN_NOT_ALLOWED"},403);
  if (request.method === "OPTIONS") return new Response(null,{status:204,headers});
  if (!env[DB]) return json({error:"DATABASE_NOT_CONFIGURED"},503,headers);
  const url = new URL(request.url);
  const path = url.pathname.replace(/\/+$/, "") || "/";
  try {
   if (request.method === "GET" && path === "/health") {
    return json({ok:true,service:"katia-memory",version:"1.0.0"},200,headers);
   }
   if (request.method === "POST" && path === "/v1/session") {
    const ip = request.headers.get("CF-Connecting-IP") || "unknown";
    const ipHash = await sha256(ip);
    await env[DB].prepare("INSERT INTO session_creation_limits(ip_hash,window_start,attempts) VALUES(?,unixepoch(),1) ON CONFLICT(ip_hash) DO UPDATE SET attempts=CASE WHEN window_start < unixepoch()-3600 THEN 1 ELSE attempts+1 END, window_start=CASE WHEN window_start < unixepoch()-3600 THEN unixepoch() ELSE window_start END").bind(ipHash).run();
    const limit = await env[DB].prepare("SELECT attempts FROM session_creation_limits WHERE ip_hash=?").bind(ipHash).first();
    if (Number(limit?.attempts || 0) > 10) return json({error:"RATE_LIMITED"},429,headers);
    const token = randomHex(32);
    const tokenHash = await sha256(token);
    const userId = "usr_" + randomHex(16);
    const sessionId = "ses_" + randomHex(16);
    await env[DB].batch([
      env[DB].prepare("INSERT INTO user_profiles(user_id) VALUES(?)").bind(userId),
      env[DB].prepare("INSERT INTO user_sessions(session_id,user_id,token_hash,expires_at) VALUES(?,?,?,strftime('%Y-%m-%dT%H:%M:%fZ','now','+365 days'))").bind(sessionId,userId,tokenHash)
    ]);
    await audit(env,userId,"session_created",sessionId);
    return json({ok:true,token,userId},201,headers);
   }
   const identity = await authenticate(request,env);
   if (!identity) return json({error:"UNAUTHORIZED"},401,headers);
   if (request.method === "GET" && path === "/v1/memories") {
    const result = await env[DB].prepare("SELECT memory_id,content,category,source,created_at,updated_at FROM user_memories WHERE user_id=? AND deleted_at IS NULL ORDER BY updated_at DESC LIMIT 100").bind(identity.user_id).all();
    return json({ok:true,memories:result.results||[]},200,headers);
   }
   if (request.method === "POST" && path === "/v1/memories") {
    const body = await readJson(request);
    const content = typeof body.content === "string" ? body.content.trim() : "";
    const category = typeof body.category === "string" ? body.category.trim().slice(0,40) : "general";
    if (!content || content.length > 4000) return json({error:"INVALID_MEMORY"},400,headers);
    const id = "mem_" + randomHex(16);
    await env[DB].prepare("INSERT INTO user_memories(memory_id,user_id,content,category,source) VALUES(?,?,?,?,'user_saved')").bind(id,identity.user_id,content,category||"general").run();
    await audit(env,identity.user_id,"created",id);
    return json({ok:true,memory:{memory_id:id,content,category:category||"general"}},201,headers);
   }
   if (request.method === "DELETE" && path === "/v1/memories") {
    await env[DB].prepare("UPDATE user_memories SET deleted_at=strftime('%Y-%m-%dT%H:%M:%fZ','now'),updated_at=strftime('%Y-%m-%dT%H:%M:%fZ','now') WHERE user_id=? AND deleted_at IS NULL").bind(identity.user_id).run();
    await audit(env,identity.user_id,"deleted",null);
    return json({ok:true},200,headers);
   }
   const memoryMatch = path.match(/^\/v1\/memories\/(mem_[a-f0-9]{32})$/);
   if (request.method === "DELETE" && memoryMatch) {
    await env[DB].prepare("UPDATE user_memories SET deleted_at=strftime('%Y-%m-%dT%H:%M:%fZ','now'),updated_at=strftime('%Y-%m-%dT%H:%M:%fZ','now') WHERE memory_id=? AND user_id=? AND deleted_at IS NULL").bind(memoryMatch[1],identity.user_id).run();
    await audit(env,identity.user_id,"deleted",memoryMatch[1]);
    return json({ok:true},200,headers);
   }
   return json({error:"NOT_FOUND"},404,headers);
  } catch (error) {
   const code = String(error && error.message || "INTERNAL_ERROR");
   if (code === "BODY_TOO_LARGE" || code === "INVALID_JSON") return json({error:code},400,headers);
   console.error("katia-memory request failed:",code);
   return json({error:"INTERNAL_ERROR"},500,headers);
  }
 }
};
