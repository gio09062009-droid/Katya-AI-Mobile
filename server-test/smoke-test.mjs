#!/usr/bin/env node
/**
 * End-to-end smoke test for the isolated Katya Memory test Worker.
 * Requires Node.js 18+ (built-in fetch). No dependencies.
 *
 * Run:
 *   node server-test/smoke-test.mjs
 *
 * Optional:
 *   KATIA_TEST_URL=https://... node server-test/smoke-test.mjs
 *
 * Creates one disposable test profile and audit records in the TEST D1 only.
 * Test memories are soft-deleted and the test Android device is revoked.
 */
const BASE = (process.env.KATIA_TEST_URL || "https://katia-memory-test.gio09062009.workers.dev").replace(/\/$/, "");
const marker = "KATYA_PAIRING_SMOKE_" + Date.now();

async function call(path, { method = "GET", token, body, expected } = {}) {
  const headers = { Accept: "application/json" };
  if (token) headers.Authorization = "Bearer " + token;
  if (body !== undefined) headers["Content-Type"] = "application/json";
  const response = await fetch(BASE + path, {
    method,
    headers,
    body: body === undefined ? undefined : JSON.stringify(body),
    cache: "no-store"
  });
  const text = await response.text();
  let data = {};
  try { data = text ? JSON.parse(text) : {}; } catch {}
  if (expected !== undefined && response.status !== expected) {
    throw new Error(`${method} ${path}: esperaba HTTP ${expected}, recibí ${response.status} (${data.error || "sin detalle"})`);
  }
  return { status: response.status, data };
}

function check(condition, message) {
  if (!condition) throw new Error("FALLÓ: " + message);
  console.log("OK  " + message);
}

let webToken = null;
let androidToken = null;
let deviceId = null;
const memoryIds = [];

try {
  const health = await call("/health", { expected: 200 });
  check(health.data.ok === true && health.data.service === "katia-memory-test", "Worker de pruebas disponible");

  const session = await call("/v1/session", { method: "POST", body: {}, expected: 201 });
  webToken = session.data.token;
  check(typeof webToken === "string" && /^[a-f0-9]{64}$/i.test(webToken), "sesión web temporal creada");

  const webMemory = await call("/v1/memories", {
    method: "POST", token: webToken,
    body: { content: marker + "_WEB", category: "smoke_test" }, expected: 201
  });
  const webMemoryId = webMemory.data.memory?.memory_id;
  if (webMemoryId) memoryIds.push(webMemoryId);
  check(Boolean(webMemoryId), "recuerdo de prueba guardado desde la sesión web");

  const pairing = await call("/v1/pairings", {
    method: "POST", token: webToken, body: {}, expected: 201
  });
  const code = pairing.data.code;
  check(typeof code === "string" && /^[a-f0-9]{32}$/.test(code), "código temporal de emparejamiento generado");

  const claim = await call("/v1/pairings/claim", {
    method: "POST",
    body: { code, deviceName: "Katya QA test" },
    expected: 201
  });
  androidToken = claim.data.token;
  deviceId = claim.data.deviceId;
  check(typeof androidToken === "string" && /^[a-f0-9]{64}$/i.test(androidToken) && typeof deviceId === "string", "Android reclama el código y recibe su sesión");

  const devices = await call("/v1/devices", { token: webToken, expected: 200 });
  check(Array.isArray(devices.data.devices) && devices.data.devices.some(x => x.device_id === deviceId), "la web ve el dispositivo emparejado");

  const androidMemories = await call("/v1/memories", { token: androidToken, expected: 200 });
  check((androidMemories.data.memories || []).some(x => x.memory_id === webMemoryId), "Android lee el recuerdo creado desde la web");

  const androidMemory = await call("/v1/memories", {
    method: "POST", token: androidToken,
    body: { content: marker + "_ANDROID", category: "smoke_test" }, expected: 201
  });
  const androidMemoryId = androidMemory.data.memory?.memory_id;
  if (androidMemoryId) memoryIds.push(androidMemoryId);
  check(Boolean(androidMemoryId), "Android guarda un recuerdo en el mismo perfil");

  const webSeesAndroid = await call("/v1/memories", { token: webToken, expected: 200 });
  check((webSeesAndroid.data.memories || []).some(x => x.memory_id === androidMemoryId), "la web ve el recuerdo creado desde Android");

  await call("/v1/pairings/claim", {
    method: "POST", body: { code, deviceName: "Katya QA replay" }, expected: 400
  });
  check(true, "el código no se puede reutilizar");

  await call("/v1/devices/" + encodeURIComponent(deviceId), {
    method: "DELETE", token: webToken, expected: 200
  });
  check(true, "la web revoca el dispositivo Android");

  await call("/v1/memories", { token: androidToken, expected: 401 });
  check(true, "la sesión Android revocada ya no puede acceder");

  const afterRevoke = await call("/v1/memories", { token: webToken, expected: 200 });
  check(memoryIds.every(id => (afterRevoke.data.memories || []).some(x => x.memory_id === id)), "revocar el dispositivo NO borra los recuerdos");

  console.log("\nRESULTADO: todas las pruebas de emparejamiento pasaron.");
} catch (error) {
  console.error("\nRESULTADO: prueba incompleta o fallida.");
  console.error(error?.message || error);
  process.exitCode = 1;
} finally {
  if (webToken) {
    for (const id of memoryIds) {
      try {
        await call("/v1/memories/" + encodeURIComponent(id), {
          method: "DELETE", token: webToken, expected: 200
        });
      } catch {}
    }
  }
  if (webToken && deviceId) {
    try {
      await call("/v1/devices/" + encodeURIComponent(deviceId), {
        method: "DELETE", token: webToken, expected: 200
      });
    } catch {}
  }
}
