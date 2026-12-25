/**
 * Pure domain logic for kobaltPOS Telegram Bot.
 * Shared by the bot handlers and unit-tested with `node --test`.
 */

export function round2(value) {
  return Math.round((Number(value) || 0) * 100) / 100;
}

export function formatMoney(usd, exchangeRateBsPerUsd = 45) {
  const usdVal = round2(usd);
  const bsVal = round2(usdVal * (Number(exchangeRateBsPerUsd) || 1));
  return `$${usdVal.toFixed(2)} USD (Bs ${bsVal.toLocaleString("es-VE", {
    minimumFractionDigits: 2,
    maximumFractionDigits: 2,
  })})`;
}

export function computeEffectiveUnitPriceExclTax(product, variant = null) {
  const base =
    variant && typeof variant.priceExclTaxOverride === "number" && variant.priceExclTaxOverride >= 0
      ? variant.priceExclTaxOverride
      : Number(product.basePriceExclTax) || 0;

  if (!product.discountEnabled || !(Number(product.discountValue) > 0)) {
    return {
      originalUnitPriceExclTax: round2(base),
      unitPriceExclTax: round2(base),
      productDiscountPercent: 0,
      productDiscountUsd: 0,
    };
  }

  const val = Number(product.discountValue) || 0;
  let discountUsd = 0;
  let discountPct = 0;
  if (product.discountType === "PERCENT") {
    discountPct = Math.min(100, Math.max(0, val));
    discountUsd = base * (discountPct / 100);
  } else {
    discountUsd = Math.min(base, Math.max(0, val));
    discountPct = base > 0 ? (discountUsd / base) * 100 : 0;
  }

  return {
    originalUnitPriceExclTax: round2(base),
    unitPriceExclTax: round2(Math.max(0, base - discountUsd)),
    productDiscountPercent: round2(discountPct),
    productDiscountUsd: round2(discountUsd),
  };
}

export function getAvailableStock(product, variant = null) {
  if (variant) return Math.max(0, Number(variant.stock) || 0);
  if (product.hasVariants && Array.isArray(product.variants) && product.variants.length > 0) {
    return product.variants.reduce((sum, v) => sum + Math.max(0, Number(v.stock) || 0), 0);
  }
  return Math.max(0, Number(product.totalStock) || 0);
}

export function extractCatalogFacets(products) {
  const categories = new Set();
  const sizes = new Set();
  const colors = new Set();

  for (const p of products) {
    if (getAvailableStock(p) <= 0) continue;
    if (p.category) categories.add(String(p.category).trim());
    if (Array.isArray(p.variants)) {
      for (const v of p.variants) {
        if ((Number(v.stock) || 0) <= 0) continue;
        if (v.size) sizes.add(String(v.size).trim());
        if (v.colorName) colors.add(String(v.colorName).trim());
      }
    }
  }

  return {
    categories: Array.from(categories).sort((a, b) => a.localeCompare(b, "es")),
    sizes: Array.from(sizes).sort((a, b) => a.localeCompare(b, "es")),
    colors: Array.from(colors).sort((a, b) => a.localeCompare(b, "es")),
  };
}

export function filterProducts(products, { category = null, size = null, color = null } = {}) {
  return products.filter((p) => {
    if (getAvailableStock(p) <= 0) return false;
    if (category && String(p.category || "").trim().toLowerCase() !== category.trim().toLowerCase()) {
      return false;
    }
    if (size) {
      const hasSize =
        Array.isArray(p.variants) &&
        p.variants.some(
          (v) =>
            (Number(v.stock) || 0) > 0 &&
            String(v.size || "").trim().toLowerCase() === size.trim().toLowerCase()
        );
      if (!hasSize) return false;
    }
    if (color) {
      const hasColor =
        Array.isArray(p.variants) &&
        p.variants.some(
          (v) =>
            (Number(v.stock) || 0) > 0 &&
            String(v.colorName || "").trim().toLowerCase() === color.trim().toLowerCase()
        );
      if (!hasColor) return false;
    }
    return true;
  });
}

export function computeCartTotals(cartItems, taxRatePercent = 16) {
  const rate = Math.min(100, Math.max(0, Number(taxRatePercent) || 0));
  let subtotalExclTax = 0;
  let taxAmount = 0;
  let totalCostUsd = 0;

  const saleItems = cartItems.map((entry) => {
    const qty = Math.max(1, Math.floor(Number(entry.quantity) || 1));
    const unitExcl = round2(entry.unitPriceExclTax);
    const lineSub = round2(unitExcl * qty);
    const lineTax = entry.taxExempt ? 0 : round2(lineSub * (rate / 100));
    const lineTotal = round2(lineSub + lineTax);
    const unitCost = round2(entry.unitCostUsd || 0);

    subtotalExclTax += lineSub;
    taxAmount += lineTax;
    totalCostUsd += unitCost * qty;

    const item = {
      productId: entry.productId,
      variantId: entry.variantId || "",
      productName: String(entry.productName || "").slice(0, 140),
      sku: String(entry.sku || "").slice(0, 64),
      size: String(entry.size || "").slice(0, 32),
      colorName: String(entry.colorName || "").slice(0, 40),
      quantity: qty,
      unitPriceExclTax: unitExcl,
      lineTotal,
    };
    if (unitCost > 0) item.unitCostUsd = unitCost;
    if (entry.productDiscountUsd > 0.0001) {
      item.originalUnitPriceExclTax = round2(entry.originalUnitPriceExclTax || unitExcl);
      item.productDiscountPercent = round2(entry.productDiscountPercent || 0);
      item.productDiscountUsd = round2(entry.productDiscountUsd);
    }
    return item;
  });

  subtotalExclTax = round2(subtotalExclTax);
  taxAmount = round2(taxAmount);
  totalCostUsd = round2(totalCostUsd);
  const totalAmountUsd = round2(subtotalExclTax + taxAmount);

  return {
    saleItems,
    subtotalExclTax,
    taxRatePercent: rate,
    taxAmount,
    discountAmount: 0,
    totalAmountUsd,
    totalCostUsd,
  };
}

export function computeMinLayawayDepositUsd(totalUsd, minDepositPercent = 30) {
  const total = Number(totalUsd) || 0;
  if (total <= 0) return 0;
  const pct = Math.min(99, Math.max(1, Number(minDepositPercent) || 30));
  return Math.ceil(total * (pct / 100) * 100) / 100;
}

export function validateLayawayDeposit(amountUsd, totalUsd, minDepositPercent = 30) {
  const amt = Number(amountUsd);
  const total = round2(totalUsd);
  const minUsd = computeMinLayawayDepositUsd(total, minDepositPercent);

  if (!Number.isFinite(amt) || amt <= 0) {
    return { valid: false, minUsd, reason: "Ingresa un monto numérico válido mayor a 0." };
  }
  if (amt + 0.001 < minUsd) {
    return {
      valid: false,
      minUsd,
      reason: `El abono mínimo es $${minUsd.toFixed(2)} USD (${minDepositPercent}% de $${total.toFixed(2)} USD).`,
    };
  }
  if (amt > total + 0.01) {
    return {
      valid: false,
      minUsd,
      reason: `El abono no puede superar el total del pedido ($${total.toFixed(2)} USD).`,
    };
  }
  const cleanAmt = round2(Math.min(amt, total));
  return {
    valid: true,
    minUsd,
    depositAmountUsd: cleanAmt,
    remainingBalanceUsd: round2(Math.max(0, total - cleanAmt)),
  };
}

export function formatPaymentInstructions(config, method, amountUsd, exchangeRate) {
  const lines = [`💳 *Monto a pagar:* ${formatMoney(amountUsd, exchangeRate)}`, ""];
  if (method === "PAGO_MOVIL") {
    lines.push("📲 *Datos para Pago Móvil:*");
    lines.push(`• Banco: ${config.pagoMovilBank || "No configurado"}`);
    lines.push(`• Teléfono: ${config.pagoMovilPhone || "No configurado"}`);
    lines.push(`• Cédula / RIF: ${config.pagoMovilTaxId || "No configurado"}`);
    if (config.pagoMovilHolder) lines.push(`• Titular: ${config.pagoMovilHolder}`);
  } else {
    lines.push("🏦 *Datos para Transferencia Bancaria:*");
    lines.push(`• Banco: ${config.transferBank || "No configurado"}`);
    lines.push(`• Cuenta: \`${config.transferAccountNumber || "No configurado"}\``);
    if (config.transferAccountType) lines.push(`• Tipo: ${config.transferAccountType}`);
    lines.push(`• Cédula / RIF: ${config.transferTaxId || "No configurado"}`);
    if (config.transferHolder) lines.push(`• Titular: ${config.transferHolder}`);
  }
  return lines.join("\n");
}

export function isValidReference(raw) {
  const clean = String(raw || "").trim();
  return clean.length >= 4 && clean.length <= 60;
}

export function isValidPhone(raw) {
  const digits = String(raw || "").replace(/[^\d]/g, "");
  return digits.length >= 7 && digits.length <= 15;
}

export function formatPersonalDeliveryNotice(config = {}) {
  const lines = [
    "Por el momento realizamos únicamente *entregas personales* (el comando /envios está inhabilitado).",
  ];
  if (config?.pickupInfo) {
    lines.push(`• Punto / coordinación: ${config.pickupInfo}`);
  } else {
    lines.push("• Coordinamos el lugar y horario directamente contigo al confirmar el pedido.");
  }
  if (config?.businessHours) {
    lines.push(`• Horario: ${config.businessHours}`);
  }
  lines.push("", "¿Quieres ver el /catalogo o coordinar con un /asesor?");
  return lines.join("\n");
}

export function formatPaymentsOverview(store = {}, config = {}) {
  const lines = ["💳 *Métodos de pago disponibles*", ""];
  let hasAny = false;
  if (config?.pagoMovilBank && config?.pagoMovilPhone) {
    hasAny = true;
    lines.push("• *Pago Móvil*");
    lines.push(`  Banco: ${config.pagoMovilBank}`);
    lines.push(`  Teléfono: ${config.pagoMovilPhone}`);
    if (config.pagoMovilTaxId) lines.push(`  Cédula/RIF: ${config.pagoMovilTaxId}`);
    if (config.pagoMovilHolder) lines.push(`  Titular: ${config.pagoMovilHolder}`);
    lines.push("");
  }
  if (config?.transferBank && config?.transferAccountNumber) {
    hasAny = true;
    lines.push("• *Transferencia bancaria*");
    lines.push(`  Banco: ${config.transferBank}`);
    lines.push(`  Cuenta: \`${config.transferAccountNumber}\``);
    if (config.transferAccountType) lines.push(`  Tipo: ${config.transferAccountType}`);
    if (config.transferTaxId) lines.push(`  Cédula/RIF: ${config.transferTaxId}`);
    if (config.transferHolder) lines.push(`  Titular: ${config.transferHolder}`);
    lines.push("");
  }
  if (!hasAny) {
    lines.push("Aún no hay cuentas de pago configuradas. Usa /asesor para coordinar.");
  } else {
    const minPct = Number(config?.minLayawayDepositPercent) || 30;
    lines.push(`• *Apartado con abono:* desde el *${minPct}%* del total.`);
    lines.push("• *Nota:* No procesamos pagos dentro del chat; validamos tu referencia y comprobante.");
  }
  lines.push("", "¿Deseas ver tu /carrito o iniciar un /pedido?");
  return lines.join("\n");
}

export function formatHelpMessage(store = {}, config = {}) {
  const lines = [
    `ℹ️ *Ayuda — ${store?.name || "Tienda"}*`,
    "",
    "Comandos disponibles:",
    "• /start — Menú principal",
    "• /catalogo — Ver productos, categorías, tallas y colores",
    "• /carrito — Revisar tu carrito y totales",
    "• /pedido — Iniciar un pedido o ver los tuyos",
    "• /pagos — Consultar métodos de pago y apartados",
    "• /asesor — Hablar con un asesor humano",
    "• /ayuda — Mostrar esta ayuda",
    "• /cancelar — Cancelar el paso actual",
    "",
    "También puedes escribirme con normalidad qué buscas y te ayudo con precios y disponibilidad real.",
  ];
  if (config?.businessHours) lines.push("", `Horario: ${config.businessHours}`);
  if (config?.returnPolicy) lines.push(`Cambios/devoluciones: ${config.returnPolicy}`);
  lines.push("Entrega: Personal (sin costo de envío).");
  return lines.join("\n");
}

export function formatAdvisorHandoffMessage(config = {}, alertedAdmins = false) {
  const lines = ["👤 *Atención con asesor humano*"];
  if (alertedAdmins) {
    lines.push("Ya notifiqué al equipo de la tienda para que te atiendan pronto.");
  }
  if (config?.advisorContact) {
    lines.push(`Contacto directo: *${config.advisorContact}*`);
  }
  if (config?.businessHours) {
    lines.push(`Horario de atención: ${config.businessHours}`);
  }
  lines.push("", "Si deseas, cuéntame brevemente tu consulta para que el asesor la vea al instante.");
  return lines.join("\n");
}

export function formatOrderConfirmationSummary(checkout, cart = [], exchangeRate = 45) {
  const itemsText = cart
    .map(
      (i) =>
        `• ${i.quantity}x ${i.productName}${i.size || i.colorName ? ` (${[i.size, i.colorName].filter(Boolean).join("/")})` : ""} — $${round2(i.quantity * i.unitPriceExclTax).toFixed(2)}`
    )
    .join("\n");
  const lines = [
    "📋 *Confirma tu pedido antes de continuar*",
    "",
    itemsText,
    "",
    `Subtotal: $${checkout.totals.subtotalExclTax.toFixed(2)}`,
    `IVA (${checkout.totals.taxRatePercent}%): $${checkout.totals.taxAmount.toFixed(2)}`,
    "Entrega: Personal (sin cargo de envío)",
    `*Total: ${formatMoney(checkout.totals.totalAmountUsd, exchangeRate)}*`,
  ];
  if (checkout.orderType === "LAYAWAY") {
    lines.push(
      `Abono inicial: *$${Number(checkout.depositAmountUsd || 0).toFixed(2)} USD* (Saldo: *$${Number(checkout.remainingBalanceUsd || 0).toFixed(2)} USD*)`
    );
  }
  lines.push(
    "",
    `Cliente: *${checkout.customerName}*`,
    checkout.deliveryNote ? `Zona / entrega personal: ${checkout.deliveryNote}` : "Zona / entrega personal: Por coordinar",
    `Método: ${checkout.paymentMethod === "TRANSFER" ? "Transferencia bancaria" : "Pago Móvil"}`,
    "",
    "¿Confirmas estos datos para registrar la referencia y el comprobante?"
  );
  return lines.join("\n");
}

export function shouldEscalateWithCooldown(lastEscalationAtMs, nowMs = Date.now(), cooldownMs = 120000) {
  const last = Number(lastEscalationAtMs) || 0;
  return nowMs - last >= cooldownMs;
}

