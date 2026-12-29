# kobaltPOS

<p align="center">
  <strong>Sistema de Punto de Venta (POS) e Inventario Textil para Android</strong><br>
  Sincronización en la nube en tiempo real • Multitienda • Escáner de códigos de barras/QR • Variantes por talla y color bicolor • Cupones • Apartados • Reportes PDF • WhatsApp
</p>

<p align="center">
  <img alt="Kotlin" src="https://img.shields.io/badge/Kotlin-2.4.21-7F52FF?logo=kotlin&logoColor=white" />
  <img alt="Jetpack Compose" src="https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white" />
  <img alt="Android" src="https://img.shields.io/badge/Android-minSdk%2024%20%7C%20targetSdk%2036-3DDC84?logo=android&logoColor=white" />
  <img alt="Firebase" src="https://img.shields.io/badge/Firebase-Auth%20%26%20Firestore-FFCA28?logo=firebase&logoColor=black" />
  <img alt="Versión" src="https://img.shields.io/badge/Releases-Por%20versi%C3%B3n%20SemVer-003B95" />
</p>

---

## Tabla de contenidos

1. [¿Qué es kobaltPOS y para qué se usa?](#qué-es-kobaltpos-y-para-qué-se-usa)
2. [Funcionalidades principales](#funcionalidades-principales)
3. [¿Con qué lenguaje y tecnologías se construyó?](#con-qué-lenguaje-y-tecnologías-se-construyó)
4. [Arquitectura y cómo se hizo](#arquitectura-y-cómo-se-hizo)
5. [Estructura del proyecto](#estructura-del-proyecto)
6. [Modelo de datos en Cloud Firestore](#modelo-de-datos-en-cloud-firestore)
7. [Roles, permisos y seguridad](#roles-permisos-y-seguridad)
8. [Guía detallada de uso](#guía-detallada-de-uso)
9. [Configuración del entorno y compilación](#configuración-del-entorno-y-compilación)
10. [Variables de entorno y secretos](#variables-de-entorno-y-secretos)
11. [Permisos de Android](#permisos-de-android)
12. [Pruebas automatizadas](#pruebas-automatizadas)
13. [Versionado automático](#versionado-automático)
14. [Identidad visual](#identidad-visual)
15. [Licencia](#licencia)

---

## ¿Qué es kobaltPOS y para qué se usa?

**kobaltPOS** es una aplicación nativa de Android orientada a **comercios minoristas, especialmente tiendas de ropa, gorras y accesorios** (`Gorras`, `Franelas`, `Sudaderas`, `Chaquetas`, `Accesorios` y categorías personalizadas).

Permite gestionar la operación diaria completa desde uno o varios teléfonos o tablets sincronizados en tiempo real:

- Controlar inventario con **variantes de talla y color (incluyendo colores bicolor)**.
- **Escanear códigos de barras y códigos QR** con la cámara del dispositivo para vender o registrar productos rápidamente.
- Cobrar en **Dólares (USD)** y **Bolívares (Bs)** con tasa de cambio e IVA configurables por tienda.
- Registrar ventas con **pagos simples o mixtos** (Efectivo, Tarjeta, Pago móvil).
- Aplicar **descuentos por producto** y **cupones promocionales** con límites de uso y fecha de expiración.
- Administrar **apartados (layaways)** con seguimiento de abonos parciales y saldo pendiente.
- Llevar un directorio completo de **clientes** con historial de compras, dirección y notas.
- Generar **recibos y reportes mensuales en PDF** y compartir comprobantes directamente por **WhatsApp / WhatsApp Business**.
- Operar en esquema **multitienda** con **códigos de invitación**, roles (`Dueño`, `Gerente`, `Cajero`) y **7 permisos granulares**.

---

## Funcionalidades principales

### 1. Inicio de sesión y gestión multitienda
- Autenticación real con **Google Sign-In** mediante **Jetpack Credential Manager** y **Firebase Auth** (no existe acceso anónimo).
- Asistente inicial (`OnboardingWizardScreen`) y centro de tienda vacía (`EmptyStoreHubScreen`) para:
  - **Crear una tienda nueva** con nombre, moneda principal (`USD` / `BS`), tasa de cambio, IVA y umbral de stock bajo.
  - **Unirse a una tienda existente** introduciendo su código de invitación (`joinCode`).
- Panel de inicio personalizable con widgets activables y reordenables:
  - Resumen de ventas del día (`SALES_KPI`)
  - Accesos rápidos (`QUICK_ACTIONS`)
  - Alertas de stock bajo (`LOW_STOCK_ALERTS`)
  - Últimas ventas (`RECENT_SALES`)
  - Estado del inventario (`INVENTORY_SNAPSHOT`)

### 2. Inventario avanzado para ropa y accesorios
- **Categorías**: `Gorras`, `Franelas`, `Sudaderas`, `Chaquetas`, `Accesorios` más cualquier categoría personalizada (guardadas localmente en DataStore y fusionadas con el catálogo).
- **Variantes por producto**:
  - Tallas predefinidas (`Única`, `Ajustable`, `XS`, `S`, `M`, `L`, `XL`, `XXL`, `S/M`, `L/XL`) y personalizadas.
  - Colores sólidos y **bicolor** con selector visual hexadecimal (swatch) y presets (p. ej. `Negro / Rojo`, `Azul / Blanco`, `Cobalto / Cian`, `Verde / Crema`).
  - Stock independiente por variante y opción de sobreescribir el precio base sin IVA por variante.
- **Precios, costos e impuestos**:
  - Precio base sin IVA (`basePriceExclTax`), costo unitario en USD (`unitCostUsd`) para cálculo de rentabilidad/márgenes, exención de IVA opcional y descuento por producto (monto fijo o porcentaje).
- **Códigos de barra y QR**: soporte para `BARCODE` y `QR`, SKU, escaneo directo con CameraX + ML Kit y generación/utilidades con ZXing.
- **Galería multimedia enriquecida**:
  - **Múltiples fotos** por producto (`photoUri` de portada + galería `photoUris`), redimensionadas automáticamente hasta `1080 px` y comprimidas en JPEG (calidad `82`).
  - **Visor tipo historias** (`ProductStoryViewerDialog`) con avance automático.
  - **Videos cortos de producto** (hasta **5 videos por producto**, máximo **30 segundos** y **15 MB** por archivo, validación de cabecera WebM/EBML o MP4, miniatura automática y reproducción con Media3/ExoPlayer).
- **Descripción con viñetas** (`BulletedDescriptionList`) y alertas configurables de **stock bajo**.
- **Caché local y subida en segundo plano**: las fotos y videos se guardan primero localmente (staged), se encolan en **Room** (`pending_photo_uploads` y `pending_video_uploads`) y se sincronizan mediante **WorkManager** con **ImgBB** (fotos) y **Cloudinary** (videos).

### 3. Punto de venta (POS) y cobro
- **Venta rápida (`QuickSaleScreen`)** con búsqueda por nombre, SKU o escáner de cámara.
- Selección de variante (talla/color) respetando disponibilidad en tiempo real.
- Carrito reactivo con cálculo automático de subtotal, descuentos por producto, cupón, IVA y total en USD y Bs.
- **Métodos de pago**:
  - Efectivo (`CASH`)
  - Tarjeta (`CARD`)
  - Pago móvil (`MOBILE_PAY`)
  - **Pago mixto (`MIXED`)** con constructor interactivo (`MixedPaymentBuilder`) para dividir el cobro entre múltiples métodos.
- Asociación opcional del ticket a un cliente del directorio.
- Anulación de ventas (`VOIDED`) protegida por reglas de estado terminal en Firestore.

### 4. Cupones de descuento
- Administrados exclusivamente por el **Dueño (`OWNER`)** desde la consola administrativa (`CouponsManagementSection`).
- Código personalizado (2–32 caracteres alfanuméricos, `-` o `_`) o **generado aleatoriamente** con prefijo `KBL-XXXXXX`.
- Porcentaje de descuento, estado activo/inactivo, **fecha de expiración opcional**, **límite total de usos** (`maxUses`) y **límite de usos por cliente** (`maxUsesPerUser`).
- Validación y consumo atómico en caja al momento de completar la venta.

### 5. Apartados (Layaways)
- Registro de prendas apartadas por clientes con fecha, monto total, abonos parciales y saldo restante.
- Estados: **Activo (`OPEN`)**, **Completado (`COMPLETED`)** y **Cancelado (`CANCELLED`)**.
- Generación de comprobante de apartado en PDF y envío por WhatsApp.

### 6. Gestión de clientes
- Directorio de clientes con nombre, teléfono, dirección, notas y acumulados de compras.
- Selector rápido de clientes en caja (`CustomerPickerSheet`).
- Creación, edición (incluyendo limpieza de campos opcionales como dirección o notas) y eliminación (`CustomersScreen` / `CustomerSheets`).

### 7. Reportes PDF y envío por WhatsApp
- **`PdfReportGenerator`** genera documentos PDF tamaño A4 (`595 × 842 pt`) nativos con `android.graphics.pdf.PdfDocument`:
  - Recibo individual de venta (`Recibo_<folio>.pdf`).
  - Comprobante de apartado (`Apartado_<folio>.pdf`).
  - Reporte mensual de ventas con resumen de tickets, ticket promedio, impuestos, unidades vendidas y **sección opcional de costos, ganancia bruta y margen promedio**.
- Vista previa integrada dentro de la app (`PdfPreviewScreen`) y compartición segura con `FileProvider`.
- **`WhatsAppReceiptHelper`** arma el mensaje formateado para **WhatsApp** (`com.whatsapp`) y **WhatsApp Business** (`com.whatsapp.w4b`), normalizando automáticamente números locales venezolanos (p. ej. `0412...` → `58412...`).

### 8. Notificaciones y Widget de pantalla de inicio
- Centro de notificaciones (`NotificationsScreen`) categorizado en **Alertas** (stock bajo), **Ventas** y **Sistema**, además de notificaciones locales con `NotificationHelper`.
- **Widget para Android (`KobaltWidgetProvider`)**: muestra el nombre de la tienda, ventas acumuladas del día, contador de alertas de stock bajo y botones de acceso directo a **Escanear** y **Venta rápida**.

### 9. Consola Administrativa y Reinicio Selectivo
- Gestión de miembros del equipo, cambio de rol (`OWNER`, `ADMIN`, `CASHIER`), activación/deshabilitación y edición de permisos individuales.
- Copia/consulta del código de unión (`joinCode`) para vincular nuevos dispositivos.
- Configuración de respaldo automático con digest SHA-256 y utilidades de cifrado **AES-256-GCM** (`CryptoAes256`).
- **Reinicio selectivo de tienda (`StoreResetSheet`)** exclusivo del Dueño:
  - Permite elegir qué colecciones vaciar (`Productos`, `Clientes`, `Ventas`, `Apartados`, `Cupones`, `Notificaciones`) preservando siempre la tienda y sus miembros.
  - Procesa el borrado en lotes seguros de hasta **400 documentos** por `WriteBatch`.
  - Exige doble confirmación escrita: la palabra clave exacta **`REINICIAR`** y el **nombre exacto de la tienda**.

---

## ¿Con qué lenguaje y tecnologías se construyó?

| Categoría | Tecnología / Librería | Versión | Uso en el proyecto |
| :--- | :--- | :--- | :--- |
| **Lenguaje principal** | **Kotlin** | `2.4.21` | Toda la lógica de negocio, estado, datos y UI. |
| **UI** | **Jetpack Compose + Material Design 3** | BOM `2024.09.00` | Interfaz declarativa, temas claro/oscuro/sistema, diseño adaptativo. |
| **Navegación** | **Navigation Compose + kotlinx.serialization** | `2.8.9` / `1.8.0` | Rutas `@Serializable` con tipado seguro (type-safe). |
| **Concurrencia** | **Kotlin Coroutines & Flow** | `1.10.2` | Flujos reactivos, escuchas en tiempo real de Firestore y tareas asíncronas. |
| **Build & Compilación** | **Gradle Kotlin DSL + AGP + KSP** | AGP `9.1.1` / KSP `2.3.14` | Construcción del proyecto y generación de código (Room y Moshi). |
| **SDK Android** | `minSdk 24` / `targetSdk 36` / `compileSdk 36.1` | Java `11` | Compatibilidad desde Android 7.0 hasta Android 16+. |
| **Autenticación** | **Firebase Auth + Credential Manager + Google ID** | BoM `35.1.0` / `1.5.0` / `1.1.1` | Inicio de sesión con Google. |
| **Base de datos en la nube** | **Cloud Firestore** | BoM `35.1.0` | Sincronización multitienda en tiempo real y reglas zero-trust. |
| **Caché local** | **Room Database** | `2.7.0` | Caché de catálogo y colas persistentes de fotos y videos por subir. |
| **Preferencias locales** | **DataStore Preferences** | `1.1.7` | Tema, tienda activa, orden de widgets, categorías/tallas/colores propios y folios. |
| **Tareas en segundo plano** | **WorkManager** | `2.10.0` | Subida confiable y con reintentos de fotos (ImgBB) y videos (Cloudinary). |
| **Red y JSON** | **Retrofit + OkHttp + Moshi** | `2.12.0` / `4.10.0` / `1.15.2` | Subida HTTP de imágenes y videos hacia ImgBB y Cloudinary. |
| **Cámara y Escáner** | **CameraX + ML Kit Barcode Scanning** | `1.5.0` / `17.3.0` | Lectura rápida de códigos de barras y QR. |
| **Códigos de barra / QR** | **ZXing Core** | `3.5.3` | Soporte adicional para generación/manejo de códigos. |
| **Imágenes y Animaciones** | **Coil Compose + Lottie Compose** | `2.7.0` / `6.6.2` | Carga de imágenes con caché y animación del escáner (`scanner.json`). |
| **Reproducción de video** | **AndroidX Media3 (ExoPlayer)** | `1.11.1` | Reproducción fluida de videos cortos de producto. |
| **Secretos** | **Secrets Gradle Plugin** | `2.0.1` | Inyección de variables desde `.env` / `.env.example` hacia `BuildConfig`. |
| **Pruebas** | **JUnit 4 + Robolectric + Coroutines Test + Firebase Emulator** | `4.13.2` / `4.16.1` / `1.10.2` | Pruebas unitarias JVM, pruebas de componentes Android y pruebas de reglas Firestore (`node --test`). |

> **Nota:** La interfaz está construida íntegramente en **Jetpack Compose**; el único layout XML tradicional es `res/layout/kobalt_widget_layout.xml`, requerido por el sistema `AppWidgetProvider` de Android.

---

## Arquitectura y cómo se hizo

kobaltPOS sigue el patrón **MVVM (Model–View–ViewModel)** combinado con **Repository Pattern** y un flujo de datos unidireccional reactivo:

```text
┌────────────────────────────────────────────────────────────────┐
│                        Capa UI (Compose)                       │
│  Screens • Components • Material 3 Theme • KobaltWidgetProvider│
└───────────────────────────────┬────────────────────────────────┘
                                │ StateFlow / Events
┌───────────────────────────────▼────────────────────────────────┐
│                        Capa ViewModel                          │
│         StoreSessionViewModel  •  PosInventoryViewModel        │
└───────────────────────────────┬────────────────────────────────┘
                                │ Coroutines / Flow
┌───────────────────────────────▼────────────────────────────────┐
│                       Capa Repository                          │
│  AuthRepository • StoreRepository • InventoryRepository • Pos  │
└───────────┬───────────────────┬────────────────────┬───────────┘
            │                   │                    │
┌───────────▼─────────┐ ┌───────▼──────────┐ ┌───────▼──────────┐
│   Firebase Cloud    │ │  Persistencia    │ │  Medios / Sync   │
│ Auth • Firestore    │ │ Room • DataStore │ │ WorkManager      │
│ (tiempo real +      │ │ (caché offline + │ │ ImgBB (fotos)    │
│  reglas zero-trust) │ │  colas de subida)│ │ Cloudinary (vid) │
└─────────────────────┘ └──────────────────┘ └──────────────────┘
```

### Decisiones técnicas destacadas
- **Diseño adaptativo:** `MainActivity` utiliza `BoxWithConstraints` para mostrar `NavigationBar` inferior en teléfonos y `NavigationRail` lateral en pantallas anchas/tablets.
- **Navegación type-safe:** todas las rutas se definen como `object` o `data class` anotados con `@Serializable` en `MainActivity.kt` (`HomeRoute`, `QuickSaleRoute`, `InventoryRoute`, `SettingsRoute`, `ScannerRoute`, `ProductFormRoute`, `ProductDetailRoute`, `CheckoutRoute`, `ReceiptRoute`, `SalesHistoryRoute`, `SaleDetailRoute`, `LayawaysRoute`, `ReportsRoute`, `PdfPreviewRoute`, `NotificationsRoute`, `AdminConsoleRoute`, `CustomersRoute`, `AboutRoute`).
- **Aislamiento de sesión por usuario:** la UI autenticada se envuelve en `key(user.uid)` para garantizar que al cambiar de cuenta no queden estados residuales en memoria.
- **Seguridad criptográfica:** `CryptoAes256.kt` implementa cifrado `AES/GCM/NoPadding` (IV aleatorio de 12 bytes, tag de autenticación de 128 bits, clave derivada con SHA-256) y `sha256Digest` para resúmenes de respaldo.
- **Sin permisos de almacenamiento intrusivos:** para seleccionar fotos y videos se utiliza el **Android Photo Picker** (`ActivityResultContracts.PickMultipleVisualMedia`), evitando solicitar `READ_MEDIA_IMAGES` o `READ_EXTERNAL_STORAGE`.
- **Sincronización multimedia tolerante a fallos:** al guardar un producto con fotos o videos nuevos, el producto se guarda de inmediato con referencias locales y los Workers (`ProductPhotoSyncWorker` / `ProductVideoSyncWorker`) suben los archivos en segundo plano actualizando luego las URLs `https://` en Firestore y limpiando la cola de Room.
- **PDF nativo sin librerías pesadas:** `PdfReportGenerator` dibuja recibos y reportes directamente sobre el lienzo `PdfDocument` del SDK de Android.

---

## Estructura del proyecto

```text
kobaltPOS/
├── app/
│   ├── build.gradle.kts               # Configuración Android, dependencias y autoIncrementVersion
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml    # Permisos, queries de WhatsApp, FileProvider y Widget
│       │   ├── java/com/example/
│       │   │   ├── MainActivity.kt    # Navegación Compose type-safe y shell adaptativo
│       │   │   ├── data/
│       │   │   │   ├── local/         # Room (LocalCache.kt) y DataStore (PreferencesManager.kt)
│       │   │   │   ├── model/         # Data classes Firestore y enums (Models.kt)
│       │   │   │   ├── remote/        # ImgBbApiService.kt y CloudinaryVideoService.kt
│       │   │   │   ├── repository/    # Auth, Store, Inventory y Pos repositories
│       │   │   │   └── worker/        # ProductPhotoSyncWorker y ProductVideoSyncWorker
│       │   │   ├── ui/
│       │   │   │   ├── components/    # Componentes reutilizables, video, historias, pagos mixtos, reset
│       │   │   │   ├── screens/       # 24 pantallas Compose (POS, inventario, clientes, reportes, etc.)
│       │   │   │   ├── theme/         # Color.kt, Theme.kt y Type.kt (Manrope + Inter)
│       │   │   │   └── viewmodel/     # StoreSessionViewModel y PosInventoryViewModel
│       │   │   ├── util/              # Cálculos comerciales, PDF, WhatsApp, AES-256, cupones, variantes, reset
│       │   │   └── widget/            # KobaltWidgetProvider.kt
│       │   └── res/
│       │       ├── drawable/          # Icono adaptativo, hero art y fondos de widget
│       │       ├── font/              # Fuentes locales inter.ttf y manrope.ttf
│       │       ├── layout/            # kobalt_widget_layout.xml
│       │       ├── raw/               # scanner.json (animación Lottie)
│       │       ├── values/            # strings.xml, colors.xml, themes.xml
│       │       └── xml/               # file_paths.xml, backup_rules.xml, kobalt_widget_info.xml
│       └── test/java/com/example/     # Pruebas unitarias y Robolectric
├── gradle/libs.versions.toml          # Catálogo centralizado de versiones y librerías
├── firebase-blueprint.json            # Esquema de entidades y rutas de Firestore
├── firebase.json                      # Configuración del emulador y base de datos Firestore
├── firestore.rules                    # Reglas de seguridad zero-trust
├── firestore.test.js                  # Suite de 12 pruebas de seguridad en emulador
├── .env.example                       # Plantilla de variables de entorno
└── settings.gradle.kts                # Configuración raíz del proyecto Gradle
```

---

## Modelo de datos en Cloud Firestore

Todas las colecciones están documentadas en `firebase-blueprint.json` y protegidas en `firestore.rules`:

| Ruta | Descripción |
| :--- | :--- |
| `/users/{userId}` | Perfil del usuario autenticado con Google y su `activeStoreId`. |
| `/store_codes/{joinCode}` | Índice de búsqueda exacta por código de invitación (`get` permitido, `list` bloqueado). |
| `/stores/{storeId}` | Configuración raíz de la tienda (nombre, moneda, tasa Bs/USD, IVA, umbral de stock, `memberUids`). |
| `/stores/{storeId}/members/{memberId}` | Miembros del equipo, rol (`OWNER`, `ADMIN`, `CASHIER`), estado y los 7 flags de permisos. |
| `/stores/{storeId}/products/{productId}` | Catálogo con código de barras/QR, SKU, precios, costos, descuentos, variantes, fotos y videos. |
| `/stores/{storeId}/customers/{customerId}` | Directorio de clientes (contacto, dirección, notas y totales de compra). |
| `/stores/{storeId}/sales/{saleId}` | Historial de ventas, snapshot de rentabilidad, pagos mixtos y líneas vendidas. |
| `/stores/{storeId}/notifications/{notificationId}` | Alertas de stock bajo, ventas y eventos del sistema. |
| `/stores/{storeId}/layaways/{layawayId}` | Apartados de clientes y registro de abonos parciales. |
| `/stores/{storeId}/coupons/{couponId}` | Cupones de descuento, límites globales/por usuario y expiración. |

---

## Roles, permisos y seguridad

Cada tienda asigna a sus integrantes uno de tres roles, junto con **7 permisos granulares** (`MemberPermissions`):

| Permiso | Dueño (`OWNER`) | Gerente (`ADMIN`) | Cajero (`CASHIER`) |
| :--- | :---: | :---: | :---: |
| `canCreateProducts` (Crear productos) | Sí | Sí | No |
| `canEditPrices` (Editar precios y costos) | Sí | Sí | No |
| `canAdjustStock` (Ajustar stock) | Sí | Sí | No |
| `canProcessSales` (Procesar ventas) | Sí | Sí | Sí |
| `canViewReports` (Ver reportes) | Sí | Sí | No |
| `canExportPdf` (Exportar PDF) | Sí | No* | No* |
| `canManageUsers` (Gestionar equipo) | Sí | No | No |

*\*Los permisos por defecto pueden personalizarse individualmente por miembro desde la Consola Administrativa, dentro de los límites que permiten las reglas de servidor.*

### Controles clave en `firestore.rules`
- **Deny-by-default:** usuarios no autenticados no pueden leer ni escribir ninguna colección.
- **Aislamiento entre tiendas:** cada lectura/escritura valida pertenencia al `storeId` y `memberUids`.
- **Protección contra escalada de privilegios:** al unirse mediante `joinCode`, un usuario no puede autoasignarse rol `OWNER` ni `ADMIN`.
- **Inmutabilidad de estados terminales:** las ventas anuladas y estados cerrados están protegidos frente a alteraciones indebidas.
- **Validaciones estrictas de negocio:**
  - Costos, descuentos por producto y pagos mixtos restringidos a `OWNER`/`ADMIN`.
  - Gestión de cupones exclusiva de `OWNER`; redención atómica permitida a cajeros respetando `maxUses`, `maxUsesPerUser` y fecha de vencimiento.
  - Creación de apartados restringida a `OWNER`/`ADMIN`.
  - Videos de producto acotados (máximo 5, URL `https://`, `<= 30 s`, `<= 15 MB`).
  - Reinicio de tienda (borrado de datos históricos/catálogo) **exclusivo del `OWNER`**.

---

## Guía detallada de uso

### 1. Primer inicio y configuración de tienda
1. Abre **kobaltPOS** y pulsa **«Continuar con Google»**.
2. Selecciona tu cuenta de Google en el cuadro de **Credential Manager**.
3. Si es tu primera vez:
   - Elige **Crear tienda**: define el nombre, moneda principal (`USD` o `Bs`), tasa de cambio (`Bs/USD`), porcentaje de IVA y umbral predeterminado de stock bajo.
   - O elige **Unirse a una tienda**: introduce el **código de invitación (`joinCode`)** que te compartió el Dueño.

### 2. Agregar un producto al inventario
1. Ve a la pestaña **Inventario** y pulsa el botón **+** (Nuevo producto).
2. *(Opcional)* Escanea el código de barras o QR con la cámara para rellenar el campo automáticamente.
3. Completa nombre, SKU, categoría (existente o nueva), descripción y precios:
   - Precio base **sin IVA**.
   - Costo unitario (USD) para calcular ganancia y margen en reportes.
   - Descuento opcional por producto (monto fijo o porcentaje).
   - Marca si está exento de IVA y define su alerta de stock bajo.
4. Añade **fotos** (portada + galería) y hasta **5 videos cortos** (máx. 30 s / 15 MB). Los archivos se optimizan y se sincronizan en segundo plano.
5. Activa **Variantes** si aplica: agrega combinaciones de **talla** y **color sólido o bicolor**, asignando stock individual y, si lo necesitas, precio específico por variante.
6. Pulsa **Guardar**. En la ficha del producto podrás tocar las imágenes para abrir el visor tipo historias y reproducir los videos.

### 3. Realizar una venta en caja
1. Pulsa **Ventas** (o el botón **Venta rápida** del widget / inicio) o usa el botón central **Escanear**.
2. Agrega productos buscando por texto o escaneando su etiqueta. Si el producto tiene variantes, selecciona la talla y el color exactos.
3. En la pantalla de **Cobro (`CheckoutScreen`)**:
   - Selecciona o registra un **cliente** (opcional, pero recomendado para cupones con límite por usuario e historial).
   - Introduce un **cupón de descuento** si el cliente tiene uno y valídalo.
   - Elige el método de pago: **Efectivo**, **Tarjeta**, **Pago móvil** o **Mixto** (combinando varios montos hasta cubrir el total).
4. Confirma la venta: se descuenta el stock automáticamente, se genera el folio y se abre la pantalla de **Recibo (`ReceiptScreen`)**.
5. Desde el recibo puedes ver/generar el **PDF** o enviarlo directamente al cliente por **WhatsApp / WhatsApp Business**.

### 4. Gestionar apartados (Layaways)
1. Ingresa a **Apartados** desde el menú de operaciones/ajustes.
2. Crea un nuevo apartado asignando cliente, artículos y abono inicial.
3. A medida que el cliente realice pagos, registra **abonos parciales** hasta completar el saldo.
4. Comparte el comprobante actualizado en PDF o por WhatsApp, o marca el apartado como **Completado** o **Cancelado**.

### 5. Administrar clientes
1. Entra a **Clientes** desde **Ajustes** o desde el acceso correspondiente.
2. Crea clientes nuevos con nombre, teléfono, dirección y notas.
3. Toca cualquier cliente para editar sus datos, vaciar campos opcionales o eliminarlo.

### 6. Crear cupones y administrar el equipo (Dueño)
1. Abre **Ajustes → Consola Administrativa**.
2. **Equipo:** comparte el código de invitación (`joinCode`), revisa la lista de miembros, cambia roles, deshabilita accesos o personaliza los 7 permisos por usuario.
3. **Cupones:** crea cupones escribiendo un código propio o generando uno aleatorio (`KBL-XXXXXX`), indica el porcentaje, fecha de vencimiento, usos totales y usos permitidos por cliente.
4. **Reinicio de tienda (zona peligrosa):** selecciona las colecciones a limpiar, escribe **`REINICIAR`** y el **nombre exacto de la tienda** para confirmar.

### 7. Consultar y exportar reportes PDF
1. Abre **Reportes** desde Inicio o Ajustes.
2. Revisa los indicadores del mes: ventas totales, cantidad de tickets, ticket promedio, impuestos, unidades vendidas y (si tienes permiso) costos, ganancia bruta y margen promedio.
3. Pulsa **Generar PDF**, previsualízalo en pantalla y compártelo o guárdalo usando el selector del sistema.

### 8. Personalizar tema, categorías y widget de inicio
- En **Ajustes** puedes alternar entre tema **Claro**, **Oscuro** y **Sistema**, administrar categorías, tallas y colores personalizados, activar/desactivar alertas de stock bajo y reordenar los widgets del panel principal.
- En la pantalla de inicio de Android, mantén presionado un espacio vacío → **Widgets** → **kobaltPOS Acceso Rápido** para añadir el acceso directo con métricas diarias.

---

## Configuración del entorno y compilación

### Requisitos previos
- **Android Studio** reciente con soporte para **AGP 9.1.1** y **Gradle Wrapper** incluido.
- **JDK 11+** (toolchain resuelto automáticamente mediante `foojay-resolver-convention`).
- **Cuenta y proyecto de Firebase** con:
  - **Authentication** → proveedor **Google** habilitado.
  - **Cloud Firestore** habilitado con las reglas de `firestore.rules`.
  - Archivo `app/google-services.json` correspondiente a tu proyecto y `applicationId` (`com.aistudio.kobaltpos.k8m2xq`).
- **Node.js** y **Firebase CLI** (solo si deseas ejecutar las pruebas de reglas de Firestore localmente).

### Pasos para compilar localmente
1. Clona el repositorio:
   ```bash
   git clone <URL_DEL_REPOSITORIO>
   cd kobaltPOS
   ```
2. Copia el archivo de ejemplo de variables de entorno y completa tus claves reales:
   ```bash
   cp .env.example .env
   ```
3. Coloca tu archivo `google-services.json` en `app/google-services.json`.
4. Compila el proyecto con Gradle:
   ```bash
   ./gradlew assembleDebug
   ```
   O ábrelo directamente en **Android Studio**, sincroniza Gradle y ejecútalo en un dispositivo o emulador.

---

## Variables de entorno y secretos

El proyecto usa el **Secrets Gradle Plugin** (`propertiesFileName = ".env"`, `defaultPropertiesFileName = ".env.example"`) para inyectar claves en `BuildConfig` **sin exponerlas en el código fuente**:

| Variable | Obligatoria para | Descripción |
| :--- | :--- | :--- |
| `IMGBB_API_KEY` | Subida de fotos | Clave de API de [ImgBB](https://api.imgbb.com/) usada por `ProductPhotoSyncWorker`. |
| `CLOUDINARY_CLOUD_NAME` | Subida de videos | Nombre de tu cloud en Cloudinary para almacenar videos cortos `.webm`. |
| `CLOUDINARY_UPLOAD_PRESET` | Subida de videos | Upload preset *unsigned* configurado en Cloudinary para video (máx. 15 MB). |

> **Seguridad:** nunca subas tu archivo `.env` real ni el API Secret de Cloudinary al repositorio. Usa siempre `.env.example` como plantilla pública.

---

## Permisos de Android

Declarados en `app/src/main/AndroidManifest.xml`:

| Permiso | Tipo | Motivo |
| :--- | :--- | :--- |
| `INTERNET` | Normal | Sincronización con Firebase y subida de fotos/videos. |
| `ACCESS_NETWORK_STATE` | Normal | Verificación de conectividad para WorkManager y caché. |
| `CAMERA` | Runtime (`required="false"`) | Escaneo de códigos de barras y códigos QR. |
| `POST_NOTIFICATIONS` | Runtime | Alertas de stock bajo y avisos de ventas. |

Además, `<queries>` declara `com.whatsapp` y `com.whatsapp.w4b` para poder abrir WhatsApp / WhatsApp Business directamente al compartir recibos.

---

## Pruebas automatizadas

### 1. Pruebas unitarias y Robolectric (Android / JVM)
Ubicadas en `app/src/test/java/com/example/`:
- `CustomerManagementTest.kt`
- `KobaltImageLoaderTest.kt`
- `ProductStoryViewerTest.kt`
- `ProductVideoTest.kt`
- `StoreResetLogicTest.kt`
- `ExampleRobolectricTest.kt`
- `ExampleUnitTest.kt`

Ejecutar con:
```bash
./gradlew :app:testDebugUnitTest
```

### 2. Pruebas de seguridad de Firestore (12 suites)
Ubicadas en `firestore.test.js`, validan contra el emulador local (`127.0.0.1:8085`):
- Bloqueo total a usuarios no autenticados.
- Aislamiento de perfil de usuario y campos permitidos.
- Creación de tienda, lookup exacto de `store_codes` (`list` denegado) y bloqueo de escalada de privilegios.
- Aislamiento entre tiendas y bloqueo de estados terminales.
- Expulsión de miembros, salida voluntaria y eliminación de tienda.
- Restricción de costos, descuentos, pagos mixtos y apartados para `CASHIER`.
- Descuentos por producto y decremento de stock en venta.
- Galería multi-imagen (`photoUris`).
- Límites de videos cortos `.webm` (máx. 5, `https`, `<= 30 s`, `<= 15 MB`).
- Gestión y redención atómica de cupones (`maxUses`, `maxUsesPerUser`, expiración).
- CRUD completo de clientes para todos los roles internos (y bloqueo a externos).
- Reinicio de tienda exclusivo para `OWNER`.

Ejecutar con:
```bash
firebase emulators:exec --project demo-no-project --only firestore "FIRESTORE_EMULATOR_HOST=127.0.0.1:8085 node --test firestore.test.js"
```

---

## Versionado automático

`app/build.gradle.kts` incluye una tarea Gradle personalizada llamada **`autoIncrementVersion`**, enlazada a `preBuild`:
- Calcula un hash **SHA-256** de los archivos del proyecto.
- Si detecta cambios desde la última compilación, incrementa automáticamente `versionCode` en `+1` y actualiza `versionName` en formato SemVer (`V X.Y.Z`).
- Soporta incremento manual de versión menor o mayor:
  ```bash
  ./gradlew autoIncrementVersion -PbumpMinor=true
  ./gradlew autoIncrementVersion -PbumpMajor=true
  ```

---

## GitHub Releases y generación de APKs

El proyecto incluye un workflow automático en `.github/workflows/android-release.yml` y un script local en `scripts/package-local-apk.sh` para publicar **ambos APKs (`debug` y `release`) por cada versión sin eliminar ni sobrescribir versiones anteriores**:

### Publicación automática en GitHub Actions
- **Disparador**: cada `push` a `main` (o ejecución manual desde **Actions → Android Release APKs**).
- **Tags inmutables**: lee `versionName` y `versionCode` desde `app/build.gradle.kts` (ej. `V 0.4.29`, build `57`) y crea el tag `v0.4.29`. Si ese Release o tag **ya existe**, la ejecución se omite para conservar intacto todo el historial anterior.
- **Archivos adjuntos en cada Release**:
  - `kobaltPOS-vX.Y.Z-buildN-debug.apk`
  - `kobaltPOS-vX.Y.Z-buildN-release.apk` (cuando los Secrets de firma de producción están configurados)
  - `SHA256SUMS.txt` (sumas de verificación SHA-256)
- **Notas automáticas de cambios**: cada Release muestra una línea breve de estado de firma, el resumen opcional de `CHANGELOG.md` (si existe una sección `## [X.Y.Z]` para esa versión), los commits desde el tag anterior, los archivos principales modificados y el enlace `Full Changelog`.
- **Repositorio liviano**: `.gitignore` excluye `*.apk`, `*.aab`, `releases/` y `*.jks` para no subir binarios ni llaves privadas a Git.

### Secrets recomendados en GitHub
Configúralos en **Settings → Secrets and variables → Actions**:

| Secret | Propósito |
| :--- | :--- |
| `RELEASE_KEYSTORE_BASE64` | Tu archivo `.jks` de producción (alias `upload`) codificado en Base64. |
| `RELEASE_STORE_PASSWORD` | Contraseña del almacén de llaves (`storePassword`). |
| `RELEASE_KEY_PASSWORD` | Contraseña de la llave (`keyPassword`). |
| `IMGBB_API_KEY` | Clave de ImgBB para subida de fotos en la nube. |
| `CLOUDINARY_CLOUD_NAME` | Nombre del cloud de Cloudinary para videos cortos `.webm`. |
| `CLOUDINARY_UPLOAD_PRESET` | Upload preset *unsigned* de Cloudinary. |
| `GOOGLE_SERVICES_JSON_BASE64` | **Obligatorio** si `app/google-services.json` no está en el repo. Acepta el contenido JSON directo o en Base64. |
| `DEBUG_KEYSTORE_BASE64` | *(Recomendado)* Tu `debug.keystore` en Base64 para conservar la huella SHA-1 de Google Sign-In/Firebase en los APKs `debug`. |

### Empaquetado local por versión
Para generar y conservar copias locales por versión en `releases/vX.Y.Z/` (ignorada por Git):
```bash
./scripts/package-local-apk.sh
```
Si además deseas incluir el APK `release` firmado localmente:
```bash
KEYSTORE_PATH=/ruta/a/my-upload-key.jks \
STORE_PASSWORD=tu_store_password \
KEY_PASSWORD=tu_key_password \
./scripts/package-local-apk.sh
```

---

## Identidad visual

- **Paleta de colores (`Color.kt`)**:
  - Primario Cobalto: `#003B95` (`#1D5FD6` variante brillante)
  - Acento Cian: `#00E5FF` (`#008B9E` legible en modo claro)
  - Superficies Oscuro: `#0B1220` (canvas), `#131C2E` (cards), `#1B273F` (elevated)
  - Superficies Claro: `#F5F7FB` (canvas), `#FFFFFF` (cards), `#EEF2F9` (elevated)
  - Semánticos: Éxito `#16A34A`, Advertencia `#F59E0B`, Error `#EF4444`
- **Tipografía (`Type.kt`)**: fuentes locales embebidas **Manrope** (encabezados y KPIs) e **Inter** (texto de interfaz y tablas).
- **Icono adaptativo**: icono personalizado `kobaltPOS` configurado en `res/mipmap-anydpi-v26/`.

---

## Licencia

Este proyecto se comparte con fines de desarrollo y uso propio. Define aquí la licencia específica (por ejemplo, MIT o propietaria) antes de publicarlo.
