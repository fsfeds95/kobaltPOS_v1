import {
  computeCartTotals,
  computeEffectiveUnitPriceExclTax,
  computeMinLayawayDepositUsd,
  extractCatalogFacets,
  filterProducts,
  formatAdvisorHandoffMessage,
  formatHelpMessage,
  formatMoney,
  formatOrderConfirmationSummary,
  formatPaymentInstructions,
  formatPaymentsOverview,
  formatPersonalDeliveryNotice,
  getAvailableStock,
  isValidPhone,
  isValidReference,
  shouldEscalateWithCooldown,
  validateLayawayDeposit,
} from "./logic.js";
import { generateSalesReply } from "./assistant.js";
import {
  approveOrderFromTelegram,
  createOrderAndReserveStock,
  getOrdersByChatId,
  getProducts,
  getStoreSnapshot,
  getTelegramConfig,
  rejectOrderFromTelegram,
} from "./firebase.js";

const SESSIONS = new Map(); // chatId -> { cart, filter, checkout, lastCatalog, history, lastEscalationAt }

function getSession(chatId) {
  const key = String(chatId);
  if (!SESSIONS.has(key)) {
    SESSIONS.set(key, {
      cart: [],
      filter: { category: null, size: null, color: null },
      checkout: null,
      lastCatalog: [],
      history: [],
      lastEscalationAt: 0,
    });
  }
  return SESSIONS.get(key);
}

function pushHistory(session, role, text) {
  const clean = String(text || "").trim().slice(0, 1200);
  if (!clean) return;
  session.history.push({ role, text: clean });
  if (session.history.length > 12) {
    session.history = session.history.slice(-12);
  }
}

export class TelegramApi {
  constructor(token) {
    this.token = token;
    this.baseUrl = `https://api.telegram.org/bot${token}`;
  }

  async call(method, payload = {}) {
    const res = await fetch(`${this.baseUrl}/${method}`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(payload),
    });
    const json = await res.json();
    if (!json.ok) {
      throw new Error(`Telegram ${method} failed: ${json.description || res.status}`);
    }
    return json.result;
  }

  async sendMessage(chatId, text, replyMarkup = undefined, parseMode = "Markdown") {
    return this.call("sendMessage", {
      chat_id: chatId,
      text,
      ...(parseMode ? { parse_mode: parseMode } : {}),
      ...(replyMarkup ? { reply_markup: replyMarkup } : {}),
    });
  }

  async sendSafeMessage(chatId, text, replyMarkup = undefined) {
    try {
      return await this.sendMessage(chatId, text, replyMarkup, "Markdown");
    } catch {
      return this.sendMessage(chatId, text, replyMarkup, null);
    }
  }

  async sendPhoto(chatId, photo, caption, replyMarkup = undefined) {
    return this.call("sendPhoto", {
      chat_id: chatId,
      photo,
      caption,
      parse_mode: "Markdown",
      ...(replyMarkup ? { reply_markup: replyMarkup } : {}),
    });
  }

  async answerCallback(callbackQueryId, text = "") {
    return this.call("answerCallbackQuery", {
      callback_query_id: callbackQueryId,
      ...(text ? { text } : {}),
    }).catch(() => {});
  }

  async getFileUrl(fileId) {
    const file = await this.call("getFile", { file_id: fileId });
    return `https://api.telegram.org/file/bot${this.token}/${file.file_path}`;
  }
}

async function maybeUploadProofToCloudinary(tgApi, fileId) {
  const cloudName = process.env.CLOUDINARY_CLOUD_NAME?.trim();
  const preset = process.env.CLOUDINARY_UPLOAD_PRESET?.trim();
  if (!cloudName || !preset) return null;

  try {
    const tgUrl = await tgApi.getFileUrl(fileId);
    const imgRes = await fetch(tgUrl);
    if (!imgRes.ok) return null;
    const blob = await imgRes.blob();
    const form = new FormData();
    form.append("file", blob, `proof_${Date.now()}.jpg`);
    form.append("upload_preset", preset);
    form.append("folder", "kobaltpos_telegram_proofs");
    const upRes = await fetch(`https://api.cloudinary.com/v1_1/${cloudName}/image/upload`, {
      method: "POST",
      body: form,
    });
    if (!upRes.ok) return null;
    const upJson = await upRes.json();
    return upJson.secure_url || null;
  } catch (err) {
    console.warn("[cloudinary] Upload skipped:", err.message);
    return null;
  }
}

function mainMenuKeyboard(cartCount = 0) {
  return {
    inline_keyboard: [
      [{ text: "🛍 Ver todos los productos", callback_data: "cat:all" }],
      [
        { text: "🏷 Categoría", callback_data: "facet:cat" },
        { text: "📏 Talla", callback_data: "facet:size" },
        { text: "🎨 Color", callback_data: "facet:color" },
      ],
      [
        { text: `🛒 Carrito (${cartCount})`, callback_data: "cart:view" },
        { text: "📦 Mis pedidos", callback_data: "orders:mine" },
      ],
      [
        { text: "💳 Pagos", callback_data: "info:payments" },
        { text: "👤 Hablar con asesor", callback_data: "advisor:ask" },
      ],
    ],
  };
}

export async function notifyBuyerOrderDecision(tgApi, order) {
  if (!order.telegramChatId) return;
  if (order.status === "APPROVED") {
    const extra =
      order.orderType === "LAYAWAY"
        ? `Tu *apartado* quedó activo. Saldo pendiente: *$${Number(order.remainingBalanceUsd || 0).toFixed(2)} USD*.`
        : "Tu *compra* fue registrada exitosamente. ¡Gracias por tu preferencia!";
    await tgApi.sendMessage(
      order.telegramChatId,
      `✅ *¡Pago aprobado!*\n\nPedido: *${order.folioNumber}*\n${extra}`,
      mainMenuKeyboard(0)
    );
  } else if (order.status === "REJECTED") {
    await tgApi.sendMessage(
      order.telegramChatId,
      `❌ *Pago no verificado*\n\nPedido: *${order.folioNumber}*\nMotivo: ${
        order.rejectionReason || "Datos o comprobante no confirmados."
      }\n\nEl stock reservado fue liberado. Si crees que es un error, escríbenos o realiza un nuevo pedido.`,
      mainMenuKeyboard(0)
    );
  }
}

export function createUpdateHandler({ tgApi, storeRef }) {
  async function sendHome(chatId) {
    const [store, config] = await Promise.all([getStoreSnapshot(storeRef), getTelegramConfig(storeRef)]);
    const session = getSession(chatId);
    const count = session.cart.reduce((s, i) => s + i.quantity, 0);
    const sectorNote = config?.businessSector ? ` (${config.businessSector})` : "";
    await tgApi.sendSafeMessage(
      chatId,
      `👋 ¡Hola! Bienvenido a *${store.name}*${sectorNote}.\n\n¿Qué producto buscas hoy o prefieres explorar nuestro catálogo? Puedes escribirme directamente lo que necesitas o usar los botones (entregas personales, Pago Móvil, Transferencia y apartados).`,
      mainMenuKeyboard(count)
    );
  }

  async function notifyAdminsEscalation({ chatId, fromUser, reason, userText, session, force = false }) {
    const config = await getTelegramConfig(storeRef);
    const adminIds = Array.isArray(config?.adminChatIds) ? config.adminChatIds : [];
    const now = Date.now();
    const cooldown = force ? 15000 : 120000;
    if (!shouldEscalateWithCooldown(session.lastEscalationAt, now, cooldown)) {
      return { config, alerted: false };
    }
    session.lastEscalationAt = now;

    if (!adminIds.length) {
      return { config, alerted: false };
    }

    const name = [fromUser?.first_name, fromUser?.last_name].filter(Boolean).join(" ") || "Cliente";
    const handle = fromUser?.username ? ` (@${fromUser.username})` : "";
    const cartSummary = session.cart.length
      ? session.cart
          .map((i) => `• ${i.quantity}x ${i.productName}${i.size || i.colorName ? ` (${[i.size, i.colorName].filter(Boolean).join("/")})` : ""}`)
          .join("\n")
      : "Carrito vacío";

    const alertText = [
      "👤 SOLICITUD DE ASESOR HUMANO",
      `Cliente: ${name}${handle}`,
      `Chat ID: ${chatId}`,
      `Motivo: ${reason || "Solicitud directa del cliente"}`,
      userText ? `Mensaje: "${String(userText).slice(0, 400)}"` : null,
      "",
      "Carrito actual:",
      cartSummary,
    ]
      .filter(Boolean)
      .join("\n");

    let sent = 0;
    for (const adminChatId of adminIds) {
      try {
        await tgApi.sendMessage(adminChatId, alertText, undefined, null);
        sent += 1;
      } catch (e) {
        console.error(`[advisor-alert ${adminChatId}]`, e.message);
      }
    }
    return { config, alerted: sent > 0 };
  }

  async function handleAdvisorRequest(chatId, fromUser, reason = "Cliente solicitó atención humana", userText = "") {
    const session = getSession(chatId);
    const { config, alerted } = await notifyAdminsEscalation({
      chatId,
      fromUser,
      reason,
      userText,
      session,
      force: true,
    });
    const count = session.cart.reduce((s, i) => s + i.quantity, 0);
    await tgApi.sendSafeMessage(chatId, formatAdvisorHandoffMessage(config, alerted), mainMenuKeyboard(count));
  }

  async function sendOrdersList(chatId) {
    const session = getSession(chatId);
    const orders = await getOrdersByChatId(storeRef, chatId);
    if (!orders.length) {
      return tgApi.sendMessage(
        chatId,
        "Aún no tienes pedidos registrados.",
        mainMenuKeyboard(session.cart.reduce((s, i) => s + i.quantity, 0))
      );
    }
    const lines = orders.map(
      (o) =>
        `• *${o.folioNumber}* — ${o.orderType === "LAYAWAY" ? "Apartado" : "Compra"} — *$${Number(
          o.depositAmountUsd || 0
        ).toFixed(2)}* — ${
          o.status === "APPROVED" ? "✅ Aprobado" : o.status === "REJECTED" ? "❌ Rechazado" : "⏳ Pendiente"
        }`
    );
    return tgApi.sendSafeMessage(
      chatId,
      `📦 *Tus últimos pedidos*\n\n${lines.join("\n")}`,
      mainMenuKeyboard(session.cart.reduce((s, i) => s + i.quantity, 0))
    );
  }

  async function sendCatalog(chatId, filter = {}) {
    const [store, products] = await Promise.all([getStoreSnapshot(storeRef), getProducts(storeRef)]);
    const list = filterProducts(products, filter);
    const session = getSession(chatId);
    session.filter = filter;
    session.lastCatalog = list;

    const activeFilterLabel = [
      filter.category ? `Categoría: ${filter.category}` : null,
      filter.size ? `Talla: ${filter.size}` : null,
      filter.color ? `Color: ${filter.color}` : null,
    ]
      .filter(Boolean)
      .join(" • ");

    if (!list.length) {
      await tgApi.sendMessage(
        chatId,
        `No hay productos disponibles${activeFilterLabel ? ` para *${activeFilterLabel}*` : ""}.`,
        mainMenuKeyboard(session.cart.reduce((s, i) => s + i.quantity, 0))
      );
      return;
    }

    const buttons = list.slice(0, 18).map((p) => {
      const price = computeEffectiveUnitPriceExclTax(p).unitPriceExclTax;
      const stock = getAvailableStock(p);
      return [
        {
          text: `${p.name} — $${price.toFixed(2)} (${stock} disp.)`,
          callback_data: `prod:${p.id}`,
        },
      ];
    });
    buttons.push([{ text: "🏠 Menú principal", callback_data: "home" }]);

    await tgApi.sendMessage(
      chatId,
      `🛍 *Catálogo disponible*${activeFilterLabel ? `\n_${activeFilterLabel}_` : ""}\n\nToca un producto para ver detalles, tallas/colores y agregarlo al carrito (precios base + IVA ${store.taxRatePercent || 0}%):`,
      { inline_keyboard: buttons }
    );
  }

  async function sendFacetMenu(chatId, type) {
    const products = await getProducts(storeRef);
    const facets = extractCatalogFacets(products);
    const map = {
      cat: { title: "🏷 Elige una categoría:", values: facets.categories, prefix: "fcat" },
      size: { title: "📏 Elige una talla:", values: facets.sizes, prefix: "fsize" },
      color: { title: "🎨 Elige un color:", values: facets.colors, prefix: "fcolor" },
    };
    const spec = map[type];
    if (!spec || !spec.values.length) {
      await tgApi.sendMessage(chatId, "No hay opciones disponibles con stock actualmente.", mainMenuKeyboard(0));
      return;
    }
    const rows = [];
    for (let i = 0; i < spec.values.length; i += 2) {
      rows.push(
        spec.values.slice(i, i + 2).map((v) => ({
          text: v,
          callback_data: `${spec.prefix}:${i + spec.values.slice(i, i + 2).indexOf(v)}`,
        }))
      );
    }
    const session = getSession(chatId);
    session[`last_${type}`] = spec.values;
    rows.push([{ text: "🏠 Menú principal", callback_data: "home" }]);
    await tgApi.sendMessage(chatId, spec.title, { inline_keyboard: rows });
  }

  async function sendProductDetail(chatId, productId) {
    const [store, products] = await Promise.all([getStoreSnapshot(storeRef), getProducts(storeRef)]);
    const product = products.find((p) => p.id === productId);
    if (!product) {
      await tgApi.sendMessage(chatId, "Este producto ya no está disponible.", mainMenuKeyboard(0));
      return;
    }
    const rate = Number(store.exchangeRateBsPerUsd) || 45;
    const priceInfo = computeEffectiveUnitPriceExclTax(product);
    const taxNote = product.taxExempt ? "Exento de IVA" : `+ ${store.taxRatePercent || 0}% IVA`;
    const caption = [
      `*${product.name}*`,
      product.category ? `Categoría: ${product.category}` : null,
      product.description ? `\n${product.description}\n` : null,
      `💵 Precio: *${formatMoney(priceInfo.unitPriceExclTax, rate)}* (${taxNote})`,
      priceInfo.productDiscountUsd > 0
        ? `🔥 ¡Oferta! Antes $${priceInfo.originalUnitPriceExclTax.toFixed(2)} (-${priceInfo.productDiscountPercent}%)`
        : null,
      `📦 Stock disponible: *${getAvailableStock(product)}*`,
    ]
      .filter(Boolean)
      .join("\n");

    const rows = [];
    if (product.hasVariants && Array.isArray(product.variants) && product.variants.length > 0) {
      for (const v of product.variants) {
        if ((Number(v.stock) || 0) <= 0) continue;
        const vPrice = computeEffectiveUnitPriceExclTax(product, v).unitPriceExclTax;
        rows.push([
          {
            text: `➕ ${v.size} / ${v.colorName} — $${vPrice.toFixed(2)} (${v.stock} disp.)`,
            callback_data: `add:${product.id}:${v.variantId}`,
          },
        ]);
      }
    } else if (getAvailableStock(product) > 0) {
      rows.push([{ text: "➕ Agregar 1 al carrito", callback_data: `add:${product.id}:_` }]);
    }
    rows.push([{ text: "🛍 Volver al catálogo", callback_data: "cat:all" }]);
    rows.push([{ text: "🛒 Ver carrito", callback_data: "cart:view" }]);

    const keyboard = { inline_keyboard: rows };
    if (product.photoUri && String(product.photoUri).startsWith("https://")) {
      await tgApi.sendPhoto(chatId, product.photoUri, caption, keyboard).catch(() =>
        tgApi.sendMessage(chatId, caption, keyboard)
      );
    } else {
      await tgApi.sendMessage(chatId, caption, keyboard);
    }
  }

  async function sendCartView(chatId) {
    const store = await getStoreSnapshot(storeRef);
    const session = getSession(chatId);
    if (!session.cart.length) {
      await tgApi.sendMessage(chatId, "🛒 Tu carrito está vacío.", mainMenuKeyboard(0));
      return;
    }
    const rate = Number(store.exchangeRateBsPerUsd) || 45;
    const totals = computeCartTotals(session.cart, store.taxRatePercent);
    const lines = session.cart.map(
      (i, idx) =>
        `${idx + 1}. *${i.productName}*${i.size || i.colorName ? ` (${[i.size, i.colorName].filter(Boolean).join(" / ")})` : ""}\n   ${i.quantity} × $${i.unitPriceExclTax.toFixed(2)} = $${(i.quantity * i.unitPriceExclTax).toFixed(2)}`
    );
    lines.push("");
    lines.push(`Subtotal: $${totals.subtotalExclTax.toFixed(2)}`);
    lines.push(`IVA (${totals.taxRatePercent}%): $${totals.taxAmount.toFixed(2)}`);
    lines.push("Entrega: Personal (sin cargo de envío)");
    lines.push(`*Total: ${formatMoney(totals.totalAmountUsd, rate)}*`);

    await tgApi.sendSafeMessage(chatId, `🛒 *Tu carrito*\n\n${lines.join("\n")}`, {
      inline_keyboard: [
        [{ text: "💳 Compra completa", callback_data: "co:FULL_SALE" }],
        [{ text: "📆 Apartado con abono", callback_data: "co:LAYAWAY" }],
        [
          { text: "🗑 Vaciar carrito", callback_data: "cart:clear" },
          { text: "🛍 Seguir comprando", callback_data: "cat:all" },
        ],
      ],
    });
  }

  async function startCheckout(chatId, orderType) {
    const [store, config] = await Promise.all([getStoreSnapshot(storeRef), getTelegramConfig(storeRef)]);
    if (!config || !config.enabled) {
      await tgApi.sendMessage(
        chatId,
        "⏸️ En este momento la tienda no está recibiendo pedidos por Telegram. Intenta más tarde.",
        mainMenuKeyboard(0)
      );
      return;
    }
    const session = getSession(chatId);
    if (!session.cart.length) {
      await tgApi.sendMessage(chatId, "Tu carrito está vacío.", mainMenuKeyboard(0));
      return;
    }
    const totals = computeCartTotals(session.cart, store.taxRatePercent);
    const minPct = Number(config.minLayawayDepositPercent) || 30;
    const minDepositUsd = computeMinLayawayDepositUsd(totals.totalAmountUsd, minPct);

    session.checkout = {
      orderType,
      totals,
      minPct,
      minDepositUsd,
      depositAmountUsd: orderType === "FULL_SALE" ? totals.totalAmountUsd : null,
      remainingBalanceUsd: orderType === "FULL_SALE" ? 0 : null,
      paymentMethod: null,
      customerName: null,
      deliveryNote: null,
      paymentReference: null,
      payerPhone: null,
      step: orderType === "LAYAWAY" ? "DEPOSIT" : "PAYMENT_METHOD",
    };

    if (orderType === "LAYAWAY") {
      await tgApi.sendMessage(
        chatId,
        `📆 *Apartado con abono*\n\nTotal del pedido: *${formatMoney(
          totals.totalAmountUsd,
          store.exchangeRateBsPerUsd
        )}*\nAbono mínimo requerido (*${minPct}%*): *$${minDepositUsd.toFixed(
          2
        )} USD*\n\nEscribe el monto en *USD* que deseas abonar ahora (ejemplo: \`${minDepositUsd.toFixed(2)}\`):`
      );
    } else {
      await askPaymentMethod(chatId);
    }
  }

  async function askPaymentMethod(chatId) {
    const config = await getTelegramConfig(storeRef);
    const buttons = [];
    if (config?.pagoMovilBank && config?.pagoMovilPhone) {
      buttons.push([{ text: "📲 Pago Móvil", callback_data: "pm:PAGO_MOVIL" }]);
    }
    if (config?.transferBank && config?.transferAccountNumber) {
      buttons.push([{ text: "🏦 Transferencia Bancaria", callback_data: "pm:TRANSFER" }]);
    }
    buttons.push([{ text: "❌ Cancelar pedido", callback_data: "co:cancel" }]);
    await tgApi.sendMessage(chatId, "Selecciona tu método de pago:", { inline_keyboard: buttons });
  }

  async function finalizeOrderSubmission(msg, proofTelegramFileId) {
    const chatId = msg.chat.id;
    const session = getSession(chatId);
    const co = session.checkout;
    if (!co) return;

    await tgApi.sendMessage(chatId, "⏳ Reservando stock y registrando tu pedido...");

    const proofImageUrl = await maybeUploadProofToCloudinary(tgApi, proofTelegramFileId);
    try {
      const order = await createOrderAndReserveStock(storeRef, {
        orderType: co.orderType,
        telegramChatId: chatId,
        telegramUserId: msg.from?.id,
        telegramUsername: msg.from?.username,
        customerName: co.customerName,
        customerPhone: co.payerPhone,
        paymentMethod: co.paymentMethod,
        paymentReference: co.paymentReference,
        payerPhone: co.payerPhone,
        proofImageUrl,
        proofTelegramFileId,
        subtotalExclTax: co.totals.subtotalExclTax,
        taxRatePercent: co.totals.taxRatePercent,
        taxAmount: co.totals.taxAmount,
        totalAmountUsd: co.totals.totalAmountUsd,
        totalCostUsd: co.totals.totalCostUsd,
        depositAmountUsd: co.depositAmountUsd,
        remainingBalanceUsd: co.remainingBalanceUsd,
        items: co.totals.saleItems,
      });

      session.cart = [];
      session.checkout = null;

      await tgApi.sendMessage(
        chatId,
        `✅ *¡Pedido enviado!*\n\nFolio: *${order.folioNumber}*\nEstado: *Pendiente por verificación*\nStock reservado temporalmente.\n\nTe avisaremos por aquí apenas el equipo verifique tu pago.`,
        mainMenuKeyboard(0)
      );

      // Alert all configured admin Chat IDs with photo + inline Approve/Reject buttons
      const config = await getTelegramConfig(storeRef);
      const adminIds = Array.isArray(config?.adminChatIds) ? config.adminChatIds : [];
      const itemsText = order.items
        .map(
          (i) =>
            `• ${i.quantity}x ${i.productName}${i.size || i.colorName ? ` (${[i.size, i.colorName].filter(Boolean).join("/")})` : ""}`
        )
        .join("\n");
      const adminCaption = [
        order.orderType === "LAYAWAY" ? "📆 *NUEVO APARTADO TELEGRAM*" : "🛎 *NUEVO PEDIDO TELEGRAM*",
        `Folio: *${order.folioNumber}*`,
        `Cliente: ${order.customerName}${order.telegramUsername ? ` (@${order.telegramUsername})` : ""}`,
        co.deliveryNote ? `Entrega personal / zona: ${co.deliveryNote}` : "Entrega: Personal (por coordinar)",
        `Total: *$${order.totalAmountUsd.toFixed(2)} USD*`,
        order.orderType === "LAYAWAY"
          ? `Abono: *$${order.depositAmountUsd.toFixed(2)}* | Restante: *$${order.remainingBalanceUsd.toFixed(2)}*`
          : null,
        `Método: ${order.paymentMethod === "TRANSFER" ? "Transferencia" : "Pago Móvil"}`,
        `Ref: \`${order.paymentReference}\``,
        `Tel emisor: \`${order.payerPhone}\``,
        "",
        itemsText,
      ]
        .filter(Boolean)
        .join("\n");

      const adminButtons = {
        inline_keyboard: [
          [
            { text: "✅ Aprobar", callback_data: `adm:ok:${order.id}` },
            { text: "❌ Rechazar", callback_data: `adm:no:${order.id}` },
          ],
        ],
      };

      for (const adminChatId of adminIds) {
        await tgApi
          .sendPhoto(adminChatId, proofTelegramFileId, adminCaption, adminButtons)
          .catch(() => tgApi.sendMessage(adminChatId, adminCaption, adminButtons))
          .catch((e) => console.error(`[admin-alert ${adminChatId}]`, e.message));
      }
    } catch (err) {
      session.checkout = null;
      await tgApi.sendMessage(
        chatId,
        `⚠️ No se pudo crear el pedido: ${err.message}\n\nVerifica tu carrito e intenta de nuevo.`,
        mainMenuKeyboard(session.cart.reduce((s, i) => s + i.quantity, 0))
      );
    }
  }

  return async function handleUpdate(update) {
    try {
      if (update.callback_query) {
        const cb = update.callback_query;
        const chatId = cb.message.chat.id;
        const data = String(cb.data || "");
        const session = getSession(chatId);
        await tgApi.answerCallback(cb.id);

        if (data === "home") return sendHome(chatId);
        if (data === "cat:all") return sendCatalog(chatId, {});
        if (data === "facet:cat") return sendFacetMenu(chatId, "cat");
        if (data === "facet:size") return sendFacetMenu(chatId, "size");
        if (data === "facet:color") return sendFacetMenu(chatId, "color");
        if (data.startsWith("fcat:")) {
          const idx = Number(data.slice(5));
          return sendCatalog(chatId, { category: session.last_cat?.[idx] || null });
        }
        if (data.startsWith("fsize:")) {
          const idx = Number(data.slice(6));
          return sendCatalog(chatId, { size: session.last_size?.[idx] || null });
        }
        if (data.startsWith("fcolor:")) {
          const idx = Number(data.slice(7));
          return sendCatalog(chatId, { color: session.last_color?.[idx] || null });
        }
        if (data.startsWith("prod:")) return sendProductDetail(chatId, data.slice(5));
        if (data.startsWith("add:")) {
          const [, productId, variantId] = data.split(":");
          const products = await getProducts(storeRef);
          const product = products.find((p) => p.id === productId);
          if (!product) return tgApi.sendMessage(chatId, "Producto no encontrado.");
          const variant =
            variantId && variantId !== "_"
              ? (product.variants || []).find((v) => v.variantId === variantId)
              : null;
          const avail = getAvailableStock(product, variant);
          const existing = session.cart.find(
            (i) => i.productId === productId && i.variantId === (variant?.variantId || "")
          );
          const nextQty = (existing?.quantity || 0) + 1;
          if (nextQty > avail) {
            return tgApi.sendMessage(chatId, `⚠️ Solo hay ${avail} unidad(es) disponible(s).`);
          }
          const priceInfo = computeEffectiveUnitPriceExclTax(product, variant);
          if (existing) {
            existing.quantity = nextQty;
          } else {
            session.cart.push({
              productId: product.id,
              variantId: variant?.variantId || "",
              productName: product.name,
              sku: product.sku || "",
              size: variant?.size || "",
              colorName: variant?.colorName || "",
              quantity: 1,
              unitPriceExclTax: priceInfo.unitPriceExclTax,
              originalUnitPriceExclTax: priceInfo.originalUnitPriceExclTax,
              productDiscountPercent: priceInfo.productDiscountPercent,
              productDiscountUsd: priceInfo.productDiscountUsd,
              unitCostUsd: Number(product.unitCostUsd) || 0,
              taxExempt: Boolean(product.taxExempt),
            });
          }
          const totalCount = session.cart.reduce((s, i) => s + i.quantity, 0);
          return tgApi.sendMessage(
            chatId,
            `✅ Agregado: *${product.name}*${variant ? ` (${variant.size} / ${variant.colorName})` : ""}\n🛒 Productos en carrito: *${totalCount}*`,
            {
              inline_keyboard: [
                [{ text: `🛒 Ver carrito (${totalCount})`, callback_data: "cart:view" }],
                [{ text: "🛍 Seguir comprando", callback_data: "cat:all" }],
              ],
            }
          );
        }
        if (data === "cart:view") return sendCartView(chatId);
        if (data === "cart:clear") {
          session.cart = [];
          session.checkout = null;
          return tgApi.sendMessage(chatId, "🗑 Carrito vaciado.", mainMenuKeyboard(0));
        }
        if (data === "co:FULL_SALE") return startCheckout(chatId, "FULL_SALE");
        if (data === "co:LAYAWAY") return startCheckout(chatId, "LAYAWAY");
        if (data === "co:cancel") {
          session.checkout = null;
          return tgApi.sendMessage(chatId, "Checkout cancelado.", mainMenuKeyboard(session.cart.length));
        }
        if (data === "info:payments") {
          const [store, config] = await Promise.all([getStoreSnapshot(storeRef), getTelegramConfig(storeRef)]);
          return tgApi.sendSafeMessage(
            chatId,
            formatPaymentsOverview(store, config),
            mainMenuKeyboard(session.cart.reduce((s, i) => s + i.quantity, 0))
          );
        }
        if (data === "advisor:ask") {
          return handleAdvisorRequest(chatId, cb.from, "Cliente presionó Hablar con asesor");
        }
        if (data === "co:skip_note" && session.checkout && session.checkout.step === "DELIVERY_NOTE") {
          const store = await getStoreSnapshot(storeRef);
          session.checkout.deliveryNote = "";
          session.checkout.step = "CONFIRM";
          return tgApi.sendSafeMessage(
            chatId,
            formatOrderConfirmationSummary(session.checkout, session.cart, store.exchangeRateBsPerUsd),
            {
              inline_keyboard: [
                [{ text: "✅ Confirmar y continuar", callback_data: "co:confirm" }],
                [{ text: "❌ Cancelar pedido", callback_data: "co:cancel" }],
              ],
            }
          );
        }
        if (data === "co:confirm" && session.checkout && session.checkout.step === "CONFIRM") {
          const [store, config] = await Promise.all([getStoreSnapshot(storeRef), getTelegramConfig(storeRef)]);
          session.checkout.step = "REFERENCE";
          const instructions = formatPaymentInstructions(
            config,
            session.checkout.paymentMethod,
            session.checkout.depositAmountUsd,
            store.exchangeRateBsPerUsd
          );
          return tgApi.sendSafeMessage(
            chatId,
            `${instructions}\n\n3️⃣ Ahora escribe el *número de referencia bancaria*:`
          );
        }
        if (data.startsWith("pm:") && session.checkout) {
          const method = data.slice(3);
          session.checkout.paymentMethod = method;
          session.checkout.step = "NAME";
          return tgApi.sendSafeMessage(
            chatId,
            "1️⃣ Escribe tu *nombre y apellido* para el pedido (usamos tus datos solo para gestionarlo):"
          );
        }
        if (data === "orders:mine") {
          return sendOrdersList(chatId);
        }
        if (data.startsWith("adm:ok:") || data.startsWith("adm:no:")) {
          const config = await getTelegramConfig(storeRef);
          const adminIds = (config?.adminChatIds || []).map(String);
          if (!adminIds.includes(String(chatId))) {
            return tgApi.sendMessage(chatId, "⛔ No tienes permisos de administrador para aprobar pedidos.");
          }
          const isApprove = data.startsWith("adm:ok:");
          const orderId = data.slice(7);
          const reviewer = [cb.from?.first_name, cb.from?.last_name].filter(Boolean).join(" ") || cb.from?.username || "Admin";
          try {
            const updated = isApprove
              ? await approveOrderFromTelegram(storeRef, orderId, reviewer)
              : await rejectOrderFromTelegram(storeRef, orderId, reviewer);
            await notifyBuyerOrderDecision(tgApi, updated);
            return tgApi.sendMessage(
              chatId,
              isApprove
                ? `✅ Pedido *${updated.folioNumber}* aprobado por ${reviewer}. Cliente notificado.`
                : `❌ Pedido *${updated.folioNumber}* rechazado por ${reviewer}. Stock devuelto y cliente notificado.`
            );
          } catch (err) {
            return tgApi.sendMessage(chatId, `⚠️ ${err.message}`);
          }
        }
        return;
      }

      if (!update.message) return;
      const msg = update.message;
      const chatId = msg.chat.id;
      const text = String(msg.text || "").trim();
      const session = getSession(chatId);

      const command = text.startsWith("/") ? text.split(/[\s@]+/)[0].toLowerCase() : "";

      if (command === "/miid") {
        return tgApi.sendMessage(
          chatId,
          `🆔 Tu Chat ID es:\n\`${chatId}\`\n\nCópialo en *kobaltPOS → Ajustes → Bot Telegram → Chat IDs de administradores*.`
        );
      }
      if (command === "/start" || command === "/menu") {
        session.checkout = null;
        return sendHome(chatId);
      }
      if (command === "/catalogo") return sendCatalog(chatId, {});
      if (command === "/carrito") return sendCartView(chatId);
      if (command === "/pedido") {
        if (session.cart.length > 0) return sendCartView(chatId);
        return sendOrdersList(chatId);
      }
      if (command === "/pagos") {
        const [store, config] = await Promise.all([getStoreSnapshot(storeRef), getTelegramConfig(storeRef)]);
        return tgApi.sendSafeMessage(
          chatId,
          formatPaymentsOverview(store, config),
          mainMenuKeyboard(session.cart.reduce((s, i) => s + i.quantity, 0))
        );
      }
      if (command === "/envios") {
        const config = await getTelegramConfig(storeRef);
        return tgApi.sendSafeMessage(
          chatId,
          formatPersonalDeliveryNotice(config),
          mainMenuKeyboard(session.cart.reduce((s, i) => s + i.quantity, 0))
        );
      }
      if (command === "/ayuda") {
        const [store, config] = await Promise.all([getStoreSnapshot(storeRef), getTelegramConfig(storeRef)]);
        return tgApi.sendSafeMessage(
          chatId,
          formatHelpMessage(store, config),
          mainMenuKeyboard(session.cart.reduce((s, i) => s + i.quantity, 0))
        );
      }
      if (command === "/asesor") {
        session.checkout = null;
        return handleAdvisorRequest(chatId, msg.from, "Cliente ejecutó /asesor", text);
      }
      if (command === "/cancelar") {
        session.checkout = null;
        return tgApi.sendMessage(chatId, "Operación cancelada.", mainMenuKeyboard(session.cart.reduce((s, i) => s + i.quantity, 0)));
      }

      // Active checkout wizard
      if (session.checkout) {
        const co = session.checkout;
        if (co.step === "DEPOSIT") {
          const check = validateLayawayDeposit(text.replace(",", "."), co.totals.totalAmountUsd, co.minPct);
          if (!check.valid) return tgApi.sendMessage(chatId, `⚠️ ${check.reason}`);
          co.depositAmountUsd = check.depositAmountUsd;
          co.remainingBalanceUsd = check.remainingBalanceUsd;
          co.step = "PAYMENT_METHOD";
          return askPaymentMethod(chatId);
        }
        if (co.step === "NAME") {
          if (text.length < 2) return tgApi.sendMessage(chatId, "⚠️ Por favor ingresa tu nombre y apellido.");
          co.customerName = text.slice(0, 120);
          co.step = "DELIVERY_NOTE";
          return tgApi.sendSafeMessage(
            chatId,
            "2️⃣ Opcional: escribe tu *ciudad/zona o referencia* para coordinar la entrega personal (o toca *Omitir*):",
            { inline_keyboard: [[{ text: "⏭ Omitir", callback_data: "co:skip_note" }]] }
          );
        }
        if (co.step === "DELIVERY_NOTE") {
          const store = await getStoreSnapshot(storeRef);
          co.deliveryNote = text.toLowerCase() === "omitir" ? "" : text.slice(0, 160);
          co.step = "CONFIRM";
          return tgApi.sendSafeMessage(
            chatId,
            formatOrderConfirmationSummary(co, session.cart, store.exchangeRateBsPerUsd),
            {
              inline_keyboard: [
                [{ text: "✅ Confirmar y continuar", callback_data: "co:confirm" }],
                [{ text: "❌ Cancelar pedido", callback_data: "co:cancel" }],
              ],
            }
          );
        }
        if (co.step === "CONFIRM") {
          return tgApi.sendSafeMessage(
            chatId,
            "Toca *Confirmar y continuar* para recibir los datos de pago o *Cancelar pedido*.",
            {
              inline_keyboard: [
                [{ text: "✅ Confirmar y continuar", callback_data: "co:confirm" }],
                [{ text: "❌ Cancelar pedido", callback_data: "co:cancel" }],
              ],
            }
          );
        }
        if (co.step === "REFERENCE") {
          if (!isValidReference(text)) {
            return tgApi.sendMessage(chatId, "⚠️ Ingresa un número de referencia válido (mínimo 4 caracteres).");
          }
          co.paymentReference = text.slice(0, 120);
          co.step = "PHONE";
          return tgApi.sendMessage(
            chatId,
            "4️⃣ Escribe el *número de teléfono* desde el cual realizaste el pago (ej. `04121234567`):"
          );
        }
        if (co.step === "PHONE") {
          if (!isValidPhone(text)) {
            return tgApi.sendMessage(chatId, "⚠️ Ingresa un número de teléfono válido (7 a 15 dígitos).");
          }
          co.payerPhone = text.slice(0, 40);
          co.step = "PROOF";
          return tgApi.sendMessage(
            chatId,
            "5️⃣ Por último, envía la *foto / captura del comprobante de pago*:"
          );
        }
        if (co.step === "PROOF") {
          const photo = Array.isArray(msg.photo) && msg.photo.length > 0 ? msg.photo[msg.photo.length - 1] : null;
          if (!photo) {
            return tgApi.sendMessage(chatId, "⚠️ Por favor adjunta una *imagen/captura* del comprobante de pago.");
          }
          return finalizeOrderSubmission(msg, photo.file_id);
        }
      }

      // Free-text message -> Hybrid Virtual Sales Assistant (Gemini + safe fallback)
      if (text) {
        const [store, config, products] = await Promise.all([
          getStoreSnapshot(storeRef),
          getTelegramConfig(storeRef),
          getProducts(storeRef),
        ]);
        const aiResult = await generateSalesReply({
          store,
          config,
          products,
          cart: session.cart,
          history: session.history,
          userMessage: text,
        });

        pushHistory(session, "user", text);
        pushHistory(session, "model", aiResult.reply);

        let replyText = aiResult.reply;
        if (aiResult.escalateToAdvisor) {
          const { alerted } = await notifyAdminsEscalation({
            chatId,
            fromUser: msg.from,
            reason: aiResult.escalationReason || "Escalamiento automático del asistente",
            userText: text,
            session,
          });
          const contactLine = config?.advisorContact
            ? `\n\nContacto asesor: ${config.advisorContact}`
            : "";
          const alertLine = alerted ? "\nYa notifiqué al equipo de la tienda." : "";
          replyText = `${replyText}${alertLine}${contactLine}`;
        }

        const inlineRows = [];
        for (const prodId of aiResult.suggestedProductIds || []) {
          const prod = products.find((p) => p.id === prodId);
          if (!prod) continue;
          const price = computeEffectiveUnitPriceExclTax(prod).unitPriceExclTax;
          inlineRows.push([
            {
              text: `🔎 ${prod.name} — $${price.toFixed(2)}`,
              callback_data: `prod:${prod.id}`,
            },
          ]);
        }
        const cartCount = session.cart.reduce((s, i) => s + i.quantity, 0);
        inlineRows.push([
          { text: "🛍 Ver catálogo", callback_data: "cat:all" },
          { text: `🛒 Carrito (${cartCount})`, callback_data: "cart:view" },
        ]);
        if (aiResult.escalateToAdvisor) {
          inlineRows.push([{ text: "👤 Avisar a un asesor", callback_data: "advisor:ask" }]);
        }

        return tgApi.sendSafeMessage(chatId, replyText, { inline_keyboard: inlineRows });
      }

      return sendHome(chatId);
    } catch (err) {
      console.error("[handleUpdate] Error:", err);
    }
  };
}
