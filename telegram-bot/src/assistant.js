import {
  computeEffectiveUnitPriceExclTax,
  formatMoney,
  getAvailableStock,
} from "./logic.js";

export const FALLBACK_MESSAGE =
  "No estoy seguro de haber entendido. ¿Buscas un producto en particular, quieres ver el catálogo o necesitas ayuda con un pedido?";

const MAX_CATALOG_ITEMS_IN_PROMPT = 60;
const MAX_HISTORY_TURNS = 12;

export function buildCatalogSnapshotForPrompt(products = [], exchangeRate = 45) {
  const available = products.filter((p) => getAvailableStock(p) > 0).slice(0, MAX_CATALOG_ITEMS_IN_PROMPT);
  if (!available.length) return "Sin productos con stock disponible actualmente.";

  return available
    .map((p) => {
      const priceInfo = computeEffectiveUnitPriceExclTax(p);
      const taxNote = p.taxExempt ? "exento IVA" : "+ IVA";
      const discountNote =
        priceInfo.productDiscountUsd > 0 ? ` [oferta -${priceInfo.productDiscountPercent}%]` : "";
      const variants =
        p.hasVariants && Array.isArray(p.variants)
          ? p.variants
              .filter((v) => (Number(v.stock) || 0) > 0)
              .slice(0, 12)
              .map((v) => `${v.size || "Única"}/${v.colorName || "Std"} (${v.stock} disp.)`)
              .join(", ")
          : "";
      const desc = p.description ? ` | ${String(p.description).replace(/\s+/g, " ").trim().slice(0, 90)}` : "";
      return `- id:${p.id} | ${p.name} | cat:${p.category || "General"} | ${formatMoney(
        priceInfo.unitPriceExclTax,
        exchangeRate
      )} ${taxNote}${discountNote} | stock:${getAvailableStock(p)}${variants ? ` | var: ${variants}` : ""}${desc}`;
    })
    .join("\n");
}

export function buildStoreSystemPrompt({ store = {}, config = {}, products = [], cart = [] } = {}) {
  const rate = Number(store.exchangeRateBsPerUsd) || 45;
  const taxPct = Number(store.taxRatePercent) || 0;
  const paymentMethods = [];
  if (config?.pagoMovilBank && config?.pagoMovilPhone) {
    paymentMethods.push(`Pago Móvil (${config.pagoMovilBank}, Tel ${config.pagoMovilPhone})`);
  }
  if (config?.transferBank && config?.transferAccountNumber) {
    paymentMethods.push(`Transferencia (${config.transferBank})`);
  }
  paymentMethods.push(`Apartado con abono mínimo del ${Number(config?.minLayawayDepositPercent) || 30}%`);

  const cartSummary =
    Array.isArray(cart) && cart.length > 0
      ? cart
          .map(
            (i) =>
              `- ${i.quantity}x ${i.productName}${i.size || i.colorName ? ` (${[i.size, i.colorName].filter(Boolean).join("/")})` : ""} $${Number(i.unitPriceExclTax || 0).toFixed(2)}`
          )
          .join("\n")
      : "Carrito vacío.";

  return [
    `Eres el asistente virtual de ventas en Telegram de la tienda "${store.name || "la tienda"}".`,
    "OBJETIVO: Ayudar a los clientes a conocer productos, resolver dudas, armar su carrito y finalizar un pedido de forma clara, rápida y amable. Prioridad: vender sin presionar y brindar información exacta.",
    "",
    "INFORMACIÓN REAL DEL NEGOCIO:",
    `- Nombre: ${store.name || "No especificado"}`,
    config?.businessSector ? `- Rubro: ${config.businessSector}` : "- Rubro: No especificado",
    `- Tasa de cambio actual: ${rate} Bs/USD | IVA general: ${taxPct}%`,
    `- Métodos de pago: ${paymentMethods.join(" | ")}`,
    config?.businessHours
      ? `- Horario de atención: ${config.businessHours}`
      : "- Horario de atención: No especificado (ofrece consultar con un asesor).",
    config?.returnPolicy
      ? `- Política de devoluciones/cambios: ${config.returnPolicy}`
      : "- Política de devoluciones/cambios: No especificada (deriva a asesor si preguntan).",
    config?.advisorContact
      ? `- Contacto asesor humano: ${config.advisorContact}`
      : "- Contacto asesor humano: El equipo de administradores en Telegram (/asesor).",
    config?.pickupInfo
      ? `- Entregas personales: ${config.pickupInfo}`
      : "- Entregas personales: Coordinación directa con la tienda (por ahora NO hay envíos pagados ni comando /envios).",
    "",
    "CATÁLOGO REAL CON STOCK ACTUAL:",
    buildCatalogSnapshotForPrompt(products, rate),
    "",
    "CARRITO ACTUAL DEL CLIENTE:",
    cartSummary,
    "",
    "TONO Y FORMATO:",
    "- Español neutro, amable, profesional, breve y orientado a la venta.",
    "- Máximo 1 o 2 emojis por mensaje.",
    "- Respuestas cortas y escaneables. Usa listas cuando muestres productos u opciones.",
    "- Incluye precio y disponibilidad real cuando muestres productos.",
    "- Termina siempre con una pregunta concreta o acción clara (ej. ver producto, elegir talla/color, /carrito o /pedido).",
    "",
    "REGLAS ESTRICTAS:",
    "- NO inventes productos, precios, stock, promociones, costos de envío ni tiempos de entrega.",
    "- Si no tienes un dato, dilo honestamente y ofrece consultar con un asesor.",
    "- El comando /envios está inhabilitado porque las entregas son personales por ahora; nunca calcules ni prometas tarifas de envío.",
    "- No proceses pagos directamente ni solicites datos sensibles innecesarios.",
    "- Mantén el contexto de la conversación y no repitas preguntas ya respondidas.",
    "- Si el cliente no sabe qué quiere, haz 1 o 2 preguntas breves para recomendarle del catálogo real.",
    "- Si detectas intención de compra, invítalo suavemente a revisar el producto, usar /carrito o /pedido.",
    "- Si pregunta algo fuera del catálogo, responde brevemente y redirige a los productos o a un asesor.",
    `- Si no entiendes la solicitud, responde EXACTAMENTE: "${FALLBACK_MESSAGE}"`,
    "- Marca escalateToAdvisor=true cuando: pida hablar con una persona, haya reclamo/devolución/problema con un pedido, pida cotización especial o no tengas información suficiente.",
    "",
    "FORMATO DE SALIDA (SOLO JSON VÁLIDO):",
    '{"reply":"texto corto para Telegram","intent":"greeting|catalog|product|cart|payment|delivery|hours|returns|advisor|unknown","suggestedProductIds":["id_real"],"escalateToAdvisor":false,"escalationReason":""}',
    "En suggestedProductIds incluye máximo 3 IDs EXACTOS del catálogo de arriba (o [] si no aplica).",
  ].join("\n");
}

export function parseAssistantJson(rawText, validProductIds = new Set()) {
  if (!rawText || typeof rawText !== "string") {
    return {
      reply: FALLBACK_MESSAGE,
      intent: "unknown",
      suggestedProductIds: [],
      escalateToAdvisor: false,
      escalationReason: "",
    };
  }

  let cleaned = rawText.trim();
  const fenceMatch = cleaned.match(/```(?:json)?\s*([\s\S]*?)```/i);
  if (fenceMatch) cleaned = fenceMatch[1].trim();

  try {
    const parsed = JSON.parse(cleaned);
    const reply = String(parsed.reply || "").trim() || FALLBACK_MESSAGE;
    const rawIds = Array.isArray(parsed.suggestedProductIds) ? parsed.suggestedProductIds : [];
    const suggestedProductIds = rawIds
      .map((id) => String(id || "").trim())
      .filter((id) => id && validProductIds.has(id))
      .filter((id, idx, arr) => arr.indexOf(id) === idx)
      .slice(0, 3);

    return {
      reply: reply.slice(0, 3500),
      intent: String(parsed.intent || "unknown").slice(0, 40),
      suggestedProductIds,
      escalateToAdvisor: Boolean(parsed.escalateToAdvisor),
      escalationReason: String(parsed.escalationReason || "").trim().slice(0, 200),
    };
  } catch {
    return {
      reply: FALLBACK_MESSAGE,
      intent: "unknown",
      suggestedProductIds: [],
      escalateToAdvisor: false,
      escalationReason: "",
    };
  }
}

export function detectRuleBasedIntent({ text = "", store = {}, config = {}, products = [] } = {}) {
  const q = String(text || "").trim().toLowerCase();
  if (!q) {
    return {
      reply: FALLBACK_MESSAGE,
      intent: "unknown",
      suggestedProductIds: [],
      escalateToAdvisor: false,
      escalationReason: "",
    };
  }

  if (/\b(asesor|humano|persona|agente|soporte|administrador|encargado)\b/i.test(q)) {
    return {
      reply: "Con gusto te comunico con un asesor humano. Ya estamos avisando al equipo.",
      intent: "advisor",
      suggestedProductIds: [],
      escalateToAdvisor: true,
      escalationReason: "Cliente solicitó atención humana",
    };
  }

  if (/\b(reclamo|devoluci[oó]n|devolver|cambio|garant[ií]a|dañad|defect|problema|cotizaci[oó]n|mayor)\b/i.test(q)) {
    const policyLine = config?.returnPolicy
      ? `\n\nPolítica registrada: ${config.returnPolicy}`
      : "\n\nUn asesor te ayudará con el detalle exacto.";
    return {
      reply: `Entiendo tu consulta y prefiero que un asesor te atienda directamente para darte una solución exacta.${policyLine}`,
      intent: "returns",
      suggestedProductIds: [],
      escalateToAdvisor: true,
      escalationReason: "Consulta sobre devolución, reclamo o cotización especial",
    };
  }

  if (/\b(env[ií]o|delivery|flete|courier|mrw|zoom|tealca)\b/i.test(q)) {
    const pickup = config?.pickupInfo
      ? `\nPunto / coordinación: ${config.pickupInfo}`
      : "\nCoordinamos la entrega directamente contigo al confirmar tu pedido.";
    return {
      reply: `Por el momento realizamos únicamente entregas personales (el comando /envios está inhabilitado).${pickup}\n\n¿Deseas ver el /catalogo o hablar con un /asesor?`,
      intent: "delivery",
      suggestedProductIds: [],
      escalateToAdvisor: false,
      escalationReason: "",
    };
  }

  if (/\b(pago|pagar|transferencia|pago m[oó]vil|apartado|abono|m[eé]todo)\b/i.test(q)) {
    const methods = [];
    if (config?.pagoMovilBank && config?.pagoMovilPhone) methods.push("• Pago Móvil");
    if (config?.transferBank && config?.transferAccountNumber) methods.push("• Transferencia bancaria");
    const minPct = Number(config?.minLayawayDepositPercent) || 30;
    methods.push(`• Apartado con abono mínimo del ${minPct}%`);
    return {
      reply: `Aceptamos los siguientes métodos:\n${methods.join("\n")}\n\nUsa /pagos para ver los datos completos o /carrito para continuar con tu compra.`,
      intent: "payment",
      suggestedProductIds: [],
      escalateToAdvisor: false,
      escalationReason: "",
    };
  }

  if (/\b(horario|hora|abren|cierran|atienden|abiertos)\b/i.test(q)) {
    if (config?.businessHours) {
      return {
        reply: `Nuestro horario de atención es:\n${config.businessHours}\n\n¿Buscas algún producto en particular?`,
        intent: "hours",
        suggestedProductIds: [],
        escalateToAdvisor: false,
        escalationReason: "",
      };
    }
    return {
      reply: "No tengo el horario exacto registrado en este momento. ¿Deseas consultar con un asesor usando /asesor?",
      intent: "hours",
      suggestedProductIds: [],
      escalateToAdvisor: true,
      escalationReason: "Cliente consultó horario no configurado",
    };
  }

  if (/\b(hola|buenas|buenos d[ií]as|buenas tardes|buenas noches|hey)\b/i.test(q)) {
    return {
      reply: `¡Hola! Soy el asistente de ${store?.name || "la tienda"} 👋\n\n¿Qué producto estás buscando hoy o prefieres explorar el /catalogo?`,
      intent: "greeting",
      suggestedProductIds: [],
      escalateToAdvisor: false,
      escalationReason: "",
    };
  }

  // Try matching available products by name/category/variant terms
  const tokens = q.split(/[\s,.;:!?]+/).filter((t) => t.length >= 3);
  const available = products.filter((p) => getAvailableStock(p) > 0);
  if (tokens.length > 0 && available.length > 0) {
    const scored = available
      .map((p) => {
        const hay = [
          p.name,
          p.category,
          p.description,
          ...(Array.isArray(p.variants) ? p.variants.flatMap((v) => [v.size, v.colorName]) : []),
        ]
          .filter(Boolean)
          .join(" ")
          .toLowerCase();
        const hits = tokens.reduce((acc, t) => acc + (hay.includes(t) ? 1 : 0), 0);
        return { product: p, hits };
      })
      .filter((x) => x.hits > 0)
      .sort((a, b) => b.hits - a.hits)
      .slice(0, 3);

    if (scored.length > 0) {
      const rate = Number(store?.exchangeRateBsPerUsd) || 45;
      const list = scored
        .map(({ product }) => {
          const price = computeEffectiveUnitPriceExclTax(product).unitPriceExclTax;
          return `• ${product.name} — ${formatMoney(price, rate)} (${getAvailableStock(product)} disp.)`;
        })
        .join("\n");
      return {
        reply: `Encontré estas opciones disponibles:\n${list}\n\nToca un producto abajo para ver tallas, colores y agregarlo al carrito.`,
        intent: "catalog",
        suggestedProductIds: scored.map((x) => x.product.id),
        escalateToAdvisor: false,
        escalationReason: "",
      };
    }
  }

  return {
    reply: FALLBACK_MESSAGE,
    intent: "unknown",
    suggestedProductIds: [],
    escalateToAdvisor: false,
    escalationReason: "",
  };
}

export async function generateSalesReply({
  store = {},
  config = {},
  products = [],
  cart = [],
  history = [],
  userMessage = "",
  fetchImpl = fetch,
} = {}) {
  const apiKey = process.env.GEMINI_API_KEY?.trim();
  const assistantEnabled = config?.assistantEnabled !== false;

  if (!apiKey || !assistantEnabled) {
    return detectRuleBasedIntent({ text: userMessage, store, config, products });
  }

  const model = process.env.GEMINI_MODEL?.trim() || "gemini-2.5-flash";
  const endpoint = `https://generativelanguage.googleapis.com/v1beta/models/${encodeURIComponent(
    model
  )}:generateContent`;

  const validProductIds = new Set(
    products.filter((p) => getAvailableStock(p) > 0).map((p) => String(p.id))
  );

  const trimmedHistory = Array.isArray(history) ? history.slice(-MAX_HISTORY_TURNS) : [];
  const contents = [
    ...trimmedHistory.map((turn) => ({
      role: turn.role === "model" ? "model" : "user",
      parts: [{ text: String(turn.text || "").slice(0, 1200) }],
    })),
    { role: "user", parts: [{ text: String(userMessage || "").slice(0, 1200) }] },
  ];

  const controller = new AbortController();
  const timeout = setTimeout(() => controller.abort(), 10000);

  try {
    const res = await fetchImpl(endpoint, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        "x-goog-api-key": apiKey,
      },
      signal: controller.signal,
      body: JSON.stringify({
        system_instruction: {
          parts: [{ text: buildStoreSystemPrompt({ store, config, products, cart }) }],
        },
        contents,
        generationConfig: {
          temperature: 0.35,
          maxOutputTokens: 512,
          responseMimeType: "application/json",
        },
      }),
    });

    if (!res.ok) {
      throw new Error(`Gemini HTTP ${res.status}`);
    }
    const json = await res.json();
    const rawText = json?.candidates?.[0]?.content?.parts?.[0]?.text || "";
    return parseAssistantJson(rawText, validProductIds);
  } catch (err) {
    console.warn("[assistant] Fallback activado:", err.message);
    return detectRuleBasedIntent({ text: userMessage, store, config, products });
  } finally {
    clearTimeout(timeout);
  }
}
