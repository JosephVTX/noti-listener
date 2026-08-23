<div align="center">

<img src="assets/icon.svg" width="120" alt="Noti Listener icon" />

# Noti Listener

**Escucha notificaciones de las apps que elijas y envíalas a tu webhook — siempre activo, sin duplicados.**

![Kotlin](https://img.shields.io/badge/Kotlin-2.0-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)
![Android](https://img.shields.io/badge/Android-5.0%20%7C%2015%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white)
![API](https://img.shields.io/badge/API-21%20to%2035-4285F4?style=for-the-badge&logo=android&logoColor=white)

![Release](https://img.shields.io/github/v/release/JosephVTX/noti-listener?style=flat-square&color=3DDC84)
![APK Size](https://img.shields.io/badge/APK-~35%20KB-success?style=flat-square)
![Dependencies](https://img.shields.io/badge/dependencias-cero-orange?style=flat-square)
![License](https://img.shields.io/badge/licencia-MIT-blue?style=flat-square)
![Platform](https://img.shields.io/badge/plataforma-solo%20Android-lightgrey?style=flat-square)

</div>

---

## ¿Qué hace?

> Captura las notificaciones de las apps que selecciones, guarda el **JSON crudo** tal como lo entrega Android y lo envía por **POST a tu webhook** (HTTP o HTTPS, red local o pública). Funciona **siempre**: cerrada, en segundo plano, con pantalla bloqueada e incluso reiniciando el teléfono.

## Características

| | |
|:---|:---|
| 🔔 **Selector de apps** | Lista las apps instaladas con su icono — visibilidad total de paquetes en Android 11+ (`QUERY_ALL_PACKAGES` + `<queries>`) |
| 🌐 **Webhook universal** | HTTP y HTTPS, local o público, con seguimiento de redirecciones |
| 💾 **Cola persistente** | Guarda en disco *antes* de enviar; borra solo con respuesta `2xx`. Si falla la red → reintento automático. Escrituras serializadas (sin carreras ni corrupción) |
| 🚫 **Cero duplicados** | ID único (`key` + huella del contenido): mensajes nuevos se envían, re-entregas idénticas se descartan |
| ⚡ **Envío paralelo** | Pool de hilos: una notificación nunca bloquea a otra |
| ♾️ **Siempre activo** | Foreground service + `START_STICKY` + watchdog cada 15 min (alarma exacta en Android 12+) + autoarranque + re-bind con respaldo |
| 📱 **Multi-marca** | Autoinicio guiado para Xiaomi/MIUI/HyperOS, Huawei/EMUI, Oppo/Realme/ColorOS, vivo, OnePlus y genérico; arranque por `BOOT_COMPLETED`, `MY_PACKAGE_REPLACED` y QuickBoot de OEMs |
| 🪶 **Ultraligera** | ~35 KB, sin AndroidX ni librerías externas — ideal para celulares de bajos recursos |
| 🎨 **UI moderna oscura** | Puerta de permisos primero, tarjetas redondeadas, indicador de estado en vivo |

## Cómo garantiza que funcione "siempre"

```
┌─────────────────────────────────────────────┐
│  1. NotificationListenerService vinculado   │ ← el sistema lo mantiene
│  2. Foreground service silencioso           │ ← prioridad alta de proceso
│  3. START_STICKY                            │ ← reinicio tras muerte
│  4. Watchdog (alarma exacta cada 15 min)    │ ← revive aunque todo falle,
│                                             │   incluso en Doze / Android 12+
│  5. Alarma de reinicio inmediato (1.5 s)    │ ← al quitar de recientes
│  6. BOOT_COMPLETED / MY_PACKAGE_REPLACED /  │ ← arranca al encender
│     QUICKBOOT_POWERON (OEMs)                │
│  7. requestRebind() si se desconecta        │ ← reconexión automática
│     + alarma de respaldo                    │
└─────────────────────────────────────────────┘
```

## Formato del JSON enviado

```json
{
  "package": "com.whatsapp",
  "key": "0|com.whatsapp|123|null|10123",
  "id": 123,
  "tag": null,
  "post_time": 1724440000000,
  "is_ongoing": false,
  "is_clearable": true,
  "channel_id": "messages",
  "app_name": "WhatsApp",
  "notification": {
    "when": 1724439999999,
    "ticker_text": null,
    "category": null,
    "priority": 0,
    "visibility": 0,
    "flags": 34,
    "extras": {
      "android.title": "Juan",
      "android.text": "Hola, ¿cómo estás?",
      "android.bigText": "Hola, ¿cómo estás?"
    },
    "actions": [{ "title": "Responder" }]
  }
}
```

## Instalación

1. Descarga el APK desde [Releases](https://github.com/JosephVTX/noti-listener/releases/latest).
2. Abre la app → concede el **acceso a notificaciones** (te lleva directo a Ajustes; la app no continúa sin este permiso).
3. Pulsa **Excluir de batería** y, en Xiaomi/Huawei, también **Permitir autoinicio**.
4. Escribe la URL del webhook → **Guardar** → usa **Probar webhook** para verificar.
5. Marca las apps cuyas notificaciones quieres capturar. Listo.

## Compilar

Requiere JDK 17+ y Android SDK (API 35):

```bash
gradle assembleRelease
```

Salida: `app/build/outputs/apk/release/app-release.apk` — R8 + resource shrinking, firmado con clave debug para instalar directamente.

## Arquitectura

| Archivo | Rol |
|---|---|
| `NotiListenerService.kt` | Escucha notificaciones, snapshot JSON, deduplicación, cachés de selección y etiquetas |
| `WebhookQueue.kt` | Cola persistente en disco (escrituras serializadas), envío paralelo, reintentos |
| `WebhookSender.kt` | Cliente HTTP/HTTPS con redirecciones |
| `KeepAlive.kt` | Watchdog por alarma (Doze-safe, alarma exacta en Android 12+) |
| `BootReceiver.kt` | Arranque al encender (BOOT/QuickBoot) + `InternalReceiver` (heartbeat/reintento/reinicio, no exportado) |
| `Store.kt` | Respaldo local en JSONL con compactación periódica |
| `MainActivity.kt` | UI: permisos, webhook, selector de apps |

## Novedades v1.1

- 🛠️ Cola de webhooks sin condiciones de carrera (un solo lock + renombrado atómico)
- ⏰ Alarmas exactas garantizadas en Android 12+ (`USE_EXACT_ALARM` / `SCHEDULE_EXACT_ALARM`)
- 👁️ Visibilidad total de apps instaladas (`QUERY_ALL_PACKAGES`) — el selector ve todas las apps en Android 11+
- 📲 Autoinicio para más marcas: Oppo/Realme, vivo y OnePlus además de Xiaomi/Huawei
- 🔒 Receptor interno no exportado (watchdog/reintentos no manipulables por otras apps)
- ♻️ Re-bind del listener con alarma de respaldo si se desconecta

## Licencia

[MIT](LICENSE)

---

<div align="center">

**⬇️ Descarga el APK aquí: [Latest Release](https://github.com/JosephVTX/noti-listener/releases/latest)**

</div>
