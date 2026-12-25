import test from "node:test";
import assert from "node:assert/strict";
import {
  computeCartTotals,
  computeEffectiveUnitPriceExclTax,
  computeMinLayawayDepositUsd,
  extractCatalogFacets,
  filterProducts,
  formatHelpMessage,
  formatOrderConfirmationSummary,
  formatPaymentInstructions,
  formatPersonalDeliveryNotice,
  isValidPhone,
  isValidReference,
  shouldEscalateWithCooldown,
  validateLayawayDeposit,
} from "../src/logic.js";
import {
  FALLBACK_MESSAGE,
  buildStoreSystemPrompt,
  detectRuleBasedIntent,
  parseAssistantJson,
} from "../src/assistant.js";

const sampleProducts = [
  {
    id: "p1",
    name: "Gorra Bicolor",
    category: "Gorras",
    basePriceExclTax: 20,
    discountEnabled: true,
    discountType: "PERCENT",
    discountValue: 10,
    taxExempt: false,
    hasVariants: true,
    variants: [
      { variantId: "v1", size: "Única", colorName: "Negro", stock: 5 },
      { variantId: "v2", size: "Única", colorName: "Rojo", stock: 0 },
    ],
    totalStock: 5,
  },
  {
    id: "p2",
    name: "Franela Oversize",
    category: "Franelas",
    basePriceExclTax: 25,
    discountEnabled: false,
    taxExempt: true,
    hasVariants: true,
    variants: [
      { variantId: "v3", size: "M", colorName: "Blanco", stock: 3 },
      { variantId: "v4", size: "L", colorName: "Negro", stock: 2 },
    ],
    totalStock: 5,
  },
  {
    id: "p3",
    name: "Agotada",
    category: "Gorras",
    basePriceExclTax: 15,
    hasVariants: false,
    variants: [],
    totalStock: 0,
  },
];

test("extractCatalogFacets & filterProducts skip zero-stock items and filter by category/size/color", () => {
  const facets = extractCatalogFacets(sampleProducts);
  assert.deepEqual(facets.categories, ["Franelas", "Gorras"]);
  assert.deepEqual(facets.sizes, ["L", "M", "Única"]);
  assert.deepEqual(facets.colors, ["Blanco", "Negro"]); // Rojo has stock 0

  assert.equal(filterProducts(sampleProducts).length, 2);
  assert.deepEqual(filterProducts(sampleProducts, { category: "Gorras" }).map((p) => p.id), ["p1"]);
  assert.deepEqual(filterProducts(sampleProducts, { size: "L" }).map((p) => p.id), ["p2"]);
  assert.deepEqual(filterProducts(sampleProducts, { color: "Negro" }).map((p) => p.id), ["p1", "p2"]);
});

test("effective pricing applies product discount and cart totals apply IVA only on taxable items", () => {
  const price = computeEffectiveUnitPriceExclTax(sampleProducts[0]);
  assert.equal(price.originalUnitPriceExclTax, 20);
  assert.equal(price.unitPriceExclTax, 18);
  assert.equal(price.productDiscountUsd, 2);

  const totals = computeCartTotals(
    [
      {
        productId: "p1",
        variantId: "v1",
        productName: "Gorra Bicolor",
        quantity: 2,
        unitPriceExclTax: price.unitPriceExclTax,
        originalUnitPriceExclTax: price.originalUnitPriceExclTax,
        productDiscountPercent: price.productDiscountPercent,
        productDiscountUsd: price.productDiscountUsd,
        unitCostUsd: 10,
        taxExempt: false,
      },
      {
        productId: "p2",
        variantId: "v3",
        productName: "Franela Oversize",
        quantity: 1,
        unitPriceExclTax: 25,
        unitCostUsd: 12,
        taxExempt: true,
      },
    ],
    16
  );

  assert.equal(totals.subtotalExclTax, 61); // 36 + 25
  assert.equal(totals.taxAmount, 5.76); // 36 * 0.16
  assert.equal(totals.totalAmountUsd, 66.76);
  assert.equal(totals.totalCostUsd, 32);
});

test("layaway deposit validation enforces configurable minimum percentage", () => {
  assert.equal(computeMinLayawayDepositUsd(100, 30), 30);
  assert.equal(computeMinLayawayDepositUsd(33.33, 30), 10);

  const tooLow = validateLayawayDeposit(25, 100, 30);
  assert.equal(tooLow.valid, false);

  const ok = validateLayawayDeposit(35, 100, 30);
  assert.equal(ok.valid, true);
  assert.equal(ok.depositAmountUsd, 35);
  assert.equal(ok.remainingBalanceUsd, 65);

  const tooHigh = validateLayawayDeposit(150, 100, 30);
  assert.equal(tooHigh.valid, false);
});

test("reference, phone, and payment instructions helpers validate properly", () => {
  assert.equal(isValidReference("123456"), true);
  assert.equal(isValidReference("12"), false);
  assert.equal(isValidPhone("0412-555-0199"), true);
  assert.equal(isValidPhone("123"), false);

  const text = formatPaymentInstructions(
    { pagoMovilBank: "Banesco", pagoMovilPhone: "04121234567", pagoMovilTaxId: "V-12345678", pagoMovilHolder: "kobaltPOS" },
    "PAGO_MOVIL",
    20,
    50
  );
  assert.match(text, /Banesco/);
  assert.match(text, /04121234567/);
  assert.match(text, /\$20\.00 USD/);
});

test("assistant parses valid JSON, drops hallucinated product IDs, and builds grounded prompt", () => {
  const prompt = buildStoreSystemPrompt({
    store: { name: "KURAGUE", exchangeRateBsPerUsd: 50, taxRatePercent: 16 },
    config: {
      businessSector: "Gorras y ropa urbana",
      businessHours: "Lun-Sáb 9am-6pm",
      returnPolicy: "Cambios en 48h",
      advisorContact: "@asesor_kurague",
      pickupInfo: "Entregas en tienda centro",
      minLayawayDepositPercent: 30,
    },
    products: sampleProducts,
    cart: [],
  });
  assert.match(prompt, /KURAGUE/);
  assert.match(prompt, /Gorra Bicolor/);
  assert.doesNotMatch(prompt, /Agotada/);
  assert.match(prompt, /\/envios está inhabilitado/);

  const parsed = parseAssistantJson(
    '```json\n{"reply":"Tenemos Gorra Bicolor disponible.","intent":"product","suggestedProductIds":["p1","fake_id"],"escalateToAdvisor":false,"escalationReason":""}\n```',
    new Set(["p1", "p2"])
  );
  assert.deepEqual(parsed.suggestedProductIds, ["p1"]);
  assert.equal(parsed.intent, "product");

  const broken = parseAssistantJson("not json", new Set(["p1"]));
  assert.equal(broken.reply, FALLBACK_MESSAGE);
});

test("rule-based fallback handles advisor, returns, disabled shipping, catalog match, and exact fallback", () => {
  const base = { store: { name: "KURAGUE", exchangeRateBsPerUsd: 50 }, config: { returnPolicy: "48h con etiqueta" }, products: sampleProducts };

  assert.equal(detectRuleBasedIntent({ ...base, text: "quiero hablar con un asesor" }).escalateToAdvisor, true);
  assert.equal(detectRuleBasedIntent({ ...base, text: "tengo un reclamo por devolución" }).escalateToAdvisor, true);

  const ship = detectRuleBasedIntent({ ...base, text: "cuanto cuesta el envio por mrw" });
  assert.match(ship.reply, /entregas personales/i);

  const prod = detectRuleBasedIntent({ ...base, text: "tienes gorra negra?" });
  assert.deepEqual(prod.suggestedProductIds, ["p1"]);

  const unknown = detectRuleBasedIntent({ ...base, text: "asdfghjkl zxcvb" });
  assert.equal(unknown.reply, FALLBACK_MESSAGE);
});

test("help omits /envios, confirmation shows personal delivery, and cooldown prevents alert spam", () => {
  const help = formatHelpMessage({ name: "KURAGUE" }, { businessHours: "9am-6pm" });
  assert.doesNotMatch(help, /\/envios/);
  assert.match(help, /\/asesor/);
  assert.match(formatPersonalDeliveryNotice({ pickupInfo: "Centro comercial" }), /entregas personales/i);

  const summary = formatOrderConfirmationSummary(
    {
      orderType: "LAYAWAY",
      totals: { subtotalExclTax: 20, taxRatePercent: 16, taxAmount: 3.2, totalAmountUsd: 23.2 },
      depositAmountUsd: 10,
      remainingBalanceUsd: 13.2,
      customerName: "Ana Pérez",
      deliveryNote: "Plaza Bolívar",
      paymentMethod: "PAGO_MOVIL",
    },
    [{ productName: "Gorra Bicolor", size: "Única", colorName: "Negro", quantity: 1, unitPriceExclTax: 20 }],
    50
  );
  assert.match(summary, /Entrega: Personal/);
  assert.match(summary, /Plaza Bolívar/);
  assert.match(summary, /Ana Pérez/);

  assert.equal(shouldEscalateWithCooldown(1000, 50000, 120000), false);
  assert.equal(shouldEscalateWithCooldown(1000, 130000, 120000), true);
});
