# Noti Listener

App Android ultraligera (~44 KB) que **escucha notificaciones de las apps que elijas**, guarda el JSON crudo localmente y lo envía por POST a un **webhook** configurable. Diseñada para funcionar **siempre**: cerrada, en segundo plano y con pantalla bloqueada.

## Caracteristicas

- **Selector de apps instaladas** con icono (nunca apps del sistema; compatible con Android antiguo y moderno gracias a `<queries>`).
- **Webhook HTTP o HTTPS** (red local o pública), con seguimiento de redirecciones.
- **Cola persistente sin duplicados**: cada notificación se guarda en disco *antes* de enviarse; solo se elimina si el servidor responde `2xx`. Si falla la red se reintenta automáticamente (alarma cada 60s, al reconectar y al reiniciar).
- **Anti-duplicado garantizado**: ID único por notificación (`key` + huella del contenido). Las actualizaciones de una misma notificación (p. ej. mensajes nuevos de WhatsApp) sí se envían; las re-entregas idénticas se descartan.
- **Envío en paralelo** (pool de 4 hilos): una notificación no bloquea a otra.
- **Siempre activo**:
  - `NotificationListenerService` vinculado por el sistema.
  - Foreground service silencioso + `START_STICKY`.
  - Watchdog por alarma cada 15 min (`setExactAndAllowWhileIdle`, con fallback para Android 12+).
  - Reinicio inmediato al quitar de recientes.
  - Arranque automático al encender el teléfono y tras actualizar la app.
- **UI moderna oscura** con puerta de permisos: hasta conceder el acceso a notificaciones no se muestra el resto.

## Formato del JSON enviado

POST `Content-Type: application/json` con los datos tal como los entrega Android:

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
    "actions": [ { "title": "Responder" } ]
  }
}
```

## Requisitos

- Android **5.0+ (API 21)** — funciona en versiones antiguas y modernas.

## Uso

1. Instala el APK (`app/build/outputs/apk/release/app-release.apk`).
2. Concede **acceso a notificaciones** (la app te lleva directo a Ajustes).
3. Excluye la app de la **optimización de batería** y activa el **autoinicio** (Xiaomi/Huawei) si aplica.
4. Escribe la URL del webhook y pulsa **Guardar**. Usa **Probar webhook** para verificar.
5. Marca las apps cuyas notificaciones quieres capturar.

## Compilar

Requiere JDK 17+ y Android SDK (API 35).

```bash
gradle assembleRelease
```

Salida: `app/build/outputs/apk/release/app-release.apk` (R8 + resource shrinking, sin dependencias externas — solo Kotlin stdlib).

## Arquitectura

| Archivo | Rol |
|---|---|
| `NotiListenerService.kt` | Escucha notificaciones, snapshot JSON, deduplicación |
| `WebhookQueue.kt` | Cola persistente en disco, envío paralelo, reintentos |
| `WebhookSender.kt` | Cliente HTTP/HTTPS con redirecciones |
| `KeepAlive.kt` | Watchdog por alarma |
| `BootReceiver.kt` | Arranque al encender / heartbeat / reintento |
| `Store.kt` | Respaldo local (JSONL) |
| `MainActivity.kt` | UI: permisos, webhook, selector de apps |

Sin AndroidX ni librerías de terceros: máximo rendimiento en celulares de bajos recursos.

## Licencia

MIT
