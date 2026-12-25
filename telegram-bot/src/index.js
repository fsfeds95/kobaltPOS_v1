import "dotenv/config";
import http from "node:http";
import {
  initFirebaseAdmin,
  watchAllStoreBotSecrets,
  watchOrdersForBuyerNotifications,
} from "./firebase.js";
import { TelegramApi, createUpdateHandler, notifyBuyerOrderDecision } from "./bot.js";

const db = initFirebaseAdmin();

// storeId -> { token, botUsername, stop() }
const activeRunners = new Map();
let shuttingDown = false;

function startStoreBot({ storeId, botToken, botUsername }) {
  const storeRef = db.collection("stores").document(storeId);
  const tgApi = new TelegramApi(botToken);
  const handleUpdate = createUpdateHandler({ tgApi, storeRef });

  let running = true;
  let offset = 0;

  const stopWatcher = watchOrdersForBuyerNotifications(storeRef, async (order) => {
    await notifyBuyerOrderDecision(tgApi, order);
  });

  const label = botUsername ? `${storeId} (@${botUsername})` : storeId;
  console.log(`[multi-store] Iniciando bot para tienda ${label}`);

  // Clear any stale webhook so getUpdates never fails silently with 409 Conflict
  tgApi
    .call("deleteWebhook", { drop_pending_updates: false })
    .catch((err) => console.warn(`[deleteWebhook ${label}]`, err.message));

  // Register Telegram command menu (intentionally excludes /envios because deliveries are personal)
  tgApi
    .call("setMyCommands", {
      commands: [
        { command: "start", description: "Iniciar conversación y menú" },
        { command: "catalogo", description: "Ver categorías y productos" },
        { command: "carrito", description: "Ver productos agregados" },
        { command: "pedido", description: "Iniciar o revisar un pedido" },
        { command: "pagos", description: "Consultar métodos de pago" },
        { command: "asesor", description: "Solicitar atención humana" },
        { command: "ayuda", description: "Mostrar ayuda" },
      ],
    })
    .catch((err) => console.warn(`[commands ${label}]`, err.message));

  (async () => {
    while (running && !shuttingDown) {
      try {
        const updates = await tgApi.call("getUpdates", {
          offset,
          timeout: 25,
          allowed_updates: ["message", "callback_query"],
        });
        for (const update of updates) {
          offset = update.update_id + 1;
          await handleUpdate(update);
        }
      } catch (err) {
        if (!running || shuttingDown) break;
        const msg = String(err.message || err);
        if (msg.includes("409") || msg.toLowerCase().includes("conflict")) {
          console.error(
            `[poll ${label}] Conflicto 409: otra instancia o webhook está usando este mismo token. Detén las demás instancias.`
          );
        } else {
          console.error(`[poll ${label}] Error:`, msg);
        }
        await new Promise((r) => setTimeout(r, 4000));
      }
    }
  })();

  return {
    token: botToken,
    botUsername,
    stop() {
      running = false;
      if (typeof stopWatcher === "function") stopWatcher();
      console.log(`[multi-store] Bot detenido para tienda ${label}`);
    },
  };
}

function syncStoreBots(secretsByStore) {
  if (shuttingDown) return;

  // Stop removed stores or stores whose token changed
  for (const [storeId, runner] of activeRunners.entries()) {
    const next = secretsByStore.get(storeId);
    if (!next || next.botToken !== runner.token) {
      runner.stop();
      activeRunners.delete(storeId);
    }
  }

  // Start new stores (or restarted stores with new token)
  for (const [storeId, secret] of secretsByStore.entries()) {
    if (!activeRunners.has(storeId)) {
      activeRunners.set(storeId, startStoreBot(secret));
    }
  }
}

let stopSecretsWatcher = null;
const manualToken = process.env.TELEGRAM_BOT_TOKEN?.trim();
const manualStoreId = process.env.STORE_ID?.trim();
const mode = manualToken && manualStoreId ? "single-store" : "multi-store";

if (mode === "single-store") {
  console.log("[kobaltpos-telegram-bot] Modo mono-tienda (.env) activo.");
  activeRunners.set(
    manualStoreId,
    startStoreBot({ storeId: manualStoreId, botToken: manualToken, botUsername: "" })
  );
} else {
  console.log(
    "[kobaltpos-telegram-bot] Modo MULTI-TIENDA activo: leyendo tokens configurados en Consola Admin → Bot Telegram de cada tienda."
  );
  stopSecretsWatcher = watchAllStoreBotSecrets(db, syncStoreBots);
}

// Lightweight HTTP healthcheck server for Railway / Render / Fly.io
const port = Number(process.env.PORT) || 3000;
const server = http.createServer((req, res) => {
  if (req.url === "/health" || req.url === "/") {
    res.writeHead(200, { "Content-Type": "application/json" });
    res.end(
      JSON.stringify({
        ok: true,
        service: "kobaltpos-telegram-bot",
        mode,
        activeStores: Array.from(activeRunners.keys()),
      })
    );
    return;
  }
  res.writeHead(404);
  res.end("Not found");
});
server.listen(port, () => {
  console.log(`[kobaltpos-telegram-bot] Healthcheck escuchando en :${port}`);
});

function shutdown() {
  shuttingDown = true;
  if (typeof stopSecretsWatcher === "function") stopSecretsWatcher();
  for (const runner of activeRunners.values()) runner.stop();
  activeRunners.clear();
  server.close(() => process.exit(0));
  setTimeout(() => process.exit(0), 2000);
}

process.on("SIGINT", shutdown);
process.on("SIGTERM", shutdown);
