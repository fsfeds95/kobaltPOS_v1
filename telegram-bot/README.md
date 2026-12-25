# Bot de Telegram Multi-Tienda para kobaltPOS

Servidor Node.js único listo para desplegar en **Railway**, **Render**, **Fly.io** o Docker que **detecta automáticamente todas las tiendas** que configuren su token desde la app Android.

**Cada Dueño de tienda configura su propio token** de `@BotFather` directamente dentro de **kobaltPOS → Consola Admin → Bot Telegram y Token** (o **Ajustes → Bot Telegram → Configuración**). El token se guarda en `stores/{storeId}/telegram_secrets/bot`, bloqueado por reglas de Firestore para que **solo el Dueño** de esa tienda (ni siquiera gerentes, cajeros ni otras tiendas) pueda leerlo o editarlo.

## 1. Desplegar el servidor (OBLIGATORIO para que el bot responda)
La app Android **no ejecuta el bot por sí sola**: guarda el token y los ajustes en Firestore. Para que Telegram responda a `/start`, `/miid`, `/catalogo`, etc., debes desplegar y mantener encendida esta carpeta `telegram-bot/` en Railway, Render, Fly.io o un VPS/PC con Node.js 18+:

1. Ve a **Firebase Console → Configuración del proyecto → Cuentas de servicio**.
2. Genera una nueva clave privada (JSON) y pégala en `FIREBASE_SERVICE_ACCOUNT_JSON` (o usa `GOOGLE_APPLICATION_CREDENTIALS`).
3. Configura `FIRESTORE_DATABASE_ID` con el ID mostrado en `.env.example`.
4. Opcional (Asistente IA): agrega `GEMINI_API_KEY` (y opcional `GEMINI_MODEL`, por defecto `gemini-2.5-flash`) para habilitar respuestas conversacionales con IA. Si se omite, el bot igual responde usando reglas seguras.
5. Opcional (capturas en app): agrega `CLOUDINARY_CLOUD_NAME` y `CLOUDINARY_UPLOAD_PRESET` para ver las capturas de pago dentro de la app Android.

```bash
cd telegram-bot
cp .env.example .env
# Configura FIREBASE_SERVICE_ACCOUNT_JSON (y opcional GEMINI_API_KEY)
npm install
npm start
```

Comprueba que quedó encendido abriendo `http://TU_SERVIDOR:3000/health` — debes ver `"activeStores"` con el ID de tu tienda.

## 2. Conectar cada tienda (desde la app kobaltPOS)
1. El **Dueño** crea su bot en **@BotFather** (`/newbot`).
2. En **kobaltPOS**, abre **Consola Admin → Bot Telegram y Token → Configuración**.
3. Pega el token y pulsa **Verificar y guardar** (la app valida el token con Telegram y muestra su `@username`).
4. Con el servidor encendido, escribe `/miid` a tu bot para obtener tu Chat ID y agrégalo en **Chat IDs de administradores**.
5. Configura **Pago Móvil** y/o **Transferencia**, ajusta el **Abono mínimo (%)**, completa los datos del **Asistente Virtual** y activa el interruptor.
6. El servidor Node.js inicia automáticamente el bot de esa tienda en tiempo real sin necesidad de reiniciar.

*(También mantiene compatibilidad con modo mono-tienda si decides definir `TELEGRAM_BOT_TOKEN` y `STORE_ID` en `.env`.)*
