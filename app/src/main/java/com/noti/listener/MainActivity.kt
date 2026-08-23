package com.noti.listener

import android.app.Activity
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    private lateinit var urlEdit: EditText
    private lateinit var hookStatusView: TextView
    private val selected = mutableSetOf<String>()

    // Paleta moderna oscura
    private val cBg = 0xFF0E1216.toInt()
    private val cCard = 0xFF1A2129.toInt()
    private val cInput = 0xFF10161D.toInt()
    private val cAccent = 0xFF3DDC84.toInt()
    private val cText = 0xFFF2F5F7.toInt()
    private val cSub = 0xFF8B99A6.toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        selected.addAll(Prefs.selectedApps(this))
        if (Build.VERSION.SDK_INT >= 21) {
            window.statusBarColor = cBg
            window.navigationBarColor = cBg
        }
        setContentView(buildUi())
    }

    override fun onResume() {
        super.onResume()
        setContentView(buildUi())
    }

    private fun buildUi(): View {
        val root = ScrollView(this).apply {
            setBackgroundColor(cBg)
            fitsSystemWindows = true
        }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(20), dp(16), dp(28))
        }
        root.addView(box)

        // ---- Header ----
        box.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(TextView(this@MainActivity).apply {
                text = "Noti Listener"
                textSize = 22f
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(cText)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            val granted = listenerGranted()
            addView(View(this@MainActivity).apply {
                background = circle(if (granted) cAccent else 0xFFFF5252.toInt())
                layoutParams = LinearLayout.LayoutParams(dp(10), dp(10)).apply { marginEnd = dp(6) }
            })
            addView(TextView(this@MainActivity).apply {
                text = if (granted) "Activo" else "Inactivo"
                textSize = 13f
                setTextColor(if (granted) cAccent else 0xFFFF5252.toInt())
            })
        })

        box.addView(TextView(this).apply {
            text = "Captura notificaciones y las envia a tu webhook"
            textSize = 13f
            setTextColor(cSub)
            layoutParams = linear().apply { topMargin = dp(2); bottomMargin = dp(4) }
        })

        if (!listenerGranted()) {
            box.addView(permCard())
        } else {
            box.addView(batteryCard())
            box.addView(webhookCard())
            box.addView(appsCard())
        }
        return root
    }

    // ---------- Tarjetas ----------

    private fun permCard(): View = card().apply {
        addView(TextView(context).apply {
            text = "Permiso requerido"
            textSize = 18f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(cText)
        })
        addView(TextView(context).apply {
            text = "Para escuchar notificaciones necesitas conceder el acceso en Ajustes. " +
                "La app no puede funcionar sin este permiso."
            textSize = 14f
            setTextColor(cSub)
            layoutParams = linear().apply { topMargin = dp(8) }
        })
        addView(primaryButton("Conceder acceso a notificaciones") {
            try {
                startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            } catch (_: Exception) {
                Toast.makeText(this@MainActivity, "No disponible", Toast.LENGTH_SHORT).show()
            }
        }.apply { layoutParams = linear().apply { topMargin = dp(16) } })
    }

    private fun batteryCard(): View {
        val ignoring = pm().isIgnoringBatteryOptimizations(packageName)
        return card().apply {
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                addView(ImageView(context).apply {
                    setImageResource(R.drawable.ic_launcher)
                    layoutParams = LinearLayout.LayoutParams(dp(26), dp(26))
                })
                addView(TextView(context).apply {
                    text = "Funcionamiento siempre activo"
                    textSize = 15f
                    setTypeface(typeface, Typeface.BOLD)
                    setTextColor(cText)
                    layoutParams = linear().apply { marginStart = dp(10) }
                })
            })
            addView(TextView(context).apply {
                text = if (ignoring)
                    "Excluida de optimizacion de bateria. Escuchara incluso con pantalla bloqueada."
                else
                    "Recomendado: excluye la app de la optimizacion de bateria para que nunca se detenga."
                textSize = 13f
                setTextColor(cSub)
                layoutParams = linear().apply { topMargin = dp(6) }
            })
            if (!ignoring) {
                addView(secondaryButton("Excluir de bateria") {
                    try {
                        startActivity(
                            Intent(
                                Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                Uri.parse("package:$packageName")
                            )
                        )
                    } catch (_: Exception) {
                        Toast.makeText(context, "No disponible", Toast.LENGTH_SHORT).show()
                    }
                }.apply { layoutParams = linear().apply { topMargin = dp(12) } })
                addView(secondaryButton("Permitir autoinicio (Xiaomi/Huawei)") { openAutostart() }
                    .apply { layoutParams = linear().apply { topMargin = dp(8) } })
            }
        }
    }

    private fun webhookCard(): View = card().apply {
        addView(sectionTitle("Webhook"))
        urlEdit = EditText(this@MainActivity).apply {
            hint = "http://192.168.x.x:3000/hook"
            setText(Prefs.webhookUrl(this@MainActivity))
            setSingleLine(true)
            textSize = 14f
            setTextColor(cText)
            setHintTextColor(cSub)
            background = round(cInput, dp(10))
            setPadding(dp(12), dp(10), dp(12), dp(10))
            layoutParams = linear().apply { topMargin = dp(8) }
        }
        addView(urlEdit)
        addView(primaryButton("Guardar webhook") {
            Prefs.setWebhookUrl(this@MainActivity, urlEdit.text.toString())
            Toast.makeText(this@MainActivity, "Webhook guardado", Toast.LENGTH_SHORT).show()
        }.apply { layoutParams = linear().apply { topMargin = dp(10) } })
        addView(secondaryButton("Probar webhook (envia POST de prueba)") {
            val url = urlEdit.text.toString().trim()
            if (url.isEmpty()) {
                Toast.makeText(this@MainActivity, "Escribe una URL primero", Toast.LENGTH_SHORT).show()
                return@secondaryButton
            }
            Prefs.setWebhookUrl(this@MainActivity, url)
            hookStatusView.text = "Probando..."
            Thread {
                val res = WebhookSender.post(
                    url,
                    "{\"test\":true,\"app\":\"NotiListener\",\"message\":\"webhook de prueba\"}"
                )
                runOnUiThread {
                    hookStatusView.text = "Prueba: $res"
                    Prefs.setWebhookStatus(this@MainActivity, "Prueba: $res")
                }
            }.start()
        }.apply { layoutParams = linear().apply { topMargin = dp(10) } })
        hookStatusView = TextView(this@MainActivity).apply {
            textSize = 12f
            setTextColor(cSub)
            text = Prefs.webhookStatus(this@MainActivity).ifEmpty { "Sin envios todavia" }
            layoutParams = linear().apply { topMargin = dp(8) }
        }
        addView(hookStatusView)
    }

    private fun appsCard(): View = card().apply {
        addView(sectionTitle("Apps a escuchar"))
        addView(TextView(context).apply {
            text = "Solo apps instaladas. Marca las que quieras capturar."
            textSize = 13f
            setTextColor(cSub)
            layoutParams = linear().apply { topMargin = dp(4) }
        })
        for (info in installedApps()) {
            addView(appRow(info))
        }
    }

    private fun appRow(info: ApplicationInfo): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = round(cInput, dp(12))
            setPadding(dp(10), dp(8), dp(10), dp(8))
            layoutParams = linear().apply { topMargin = dp(8) }
        }
        row.addView(ImageView(this).apply {
            setImageDrawable(packageManager.getApplicationIcon(info))
            layoutParams = LinearLayout.LayoutParams(dp(40), dp(40))
        })
        row.addView(CheckBox(this).apply {
            isChecked = info.packageName in selected
            setOnCheckedChangeListener { _, checked ->
                if (checked) selected.add(info.packageName) else selected.remove(info.packageName)
                Prefs.setSelectedApps(this@MainActivity, selected)
            }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { marginStart = dp(6) }
        })
        row.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(TextView(this@MainActivity).apply {
                text = appLabel(info)
                textSize = 14f
                setTextColor(cText)
                setTypeface(typeface, Typeface.BOLD)
            })
            addView(TextView(this@MainActivity).apply {
                text = info.packageName
                textSize = 11f
                setTextColor(cSub)
            })
        })
        return row
    }

    // ---------- Helpers UI ----------

    private fun openAutostart() {
        // intentos conocidos: MIUI/HyperOS, EMUI/Huawei, generico
        val intents = listOf(
            Intent().setClassName(
                "com.miui.securitycenter",
                "com.miui.permcenter.autostart.AutoStartManagementActivity"
            ),
            Intent().setClassName(
                "com.huawei.systemmanager",
                "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity"
            ),
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
        )
        for (i in intents) {
            try {
                startActivity(i)
                return
            } catch (_: Exception) {
            }
        }
    }

    private fun card(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = round(cCard, dp(16))
        setPadding(dp(16), dp(16), dp(16), dp(16))
        layoutParams = linear().apply { topMargin = dp(14) }
    }

    private fun sectionTitle(t: String): TextView = TextView(this).apply {
        text = t
        textSize = 17f
        setTypeface(typeface, Typeface.BOLD)
        setTextColor(cText)
    }

    private fun primaryButton(label: String, onClick: () -> Unit): Button =
        Button(this).apply {
            text = label
            isAllCaps = false
            textSize = 14f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.BLACK)
            background = round(cAccent, dp(24))
            setOnClickListener { onClick() }
            layoutParams = linear().apply { topMargin = dp(4) }
        }

    private fun secondaryButton(label: String, onClick: () -> Unit): Button =
        Button(this).apply {
            text = label
            isAllCaps = false
            textSize = 14f
            setTextColor(cText)
            background = round(0xFF273240.toInt(), dp(24))
            setOnClickListener { onClick() }
            layoutParams = linear().apply { topMargin = dp(4) }
        }

    private fun round(color: Int, radiusDp: Int): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radiusDp).toFloat()
        }

    private fun circle(color: Int): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(color)
        }

    private fun linear() = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
    )

    @Suppress("DEPRECATION")
    private fun listenerGranted(): Boolean {
        return try {
            val raw = Settings.Secure.getString(contentResolver, "enabled_notification_listeners")
            raw?.contains(packageName) == true
        } catch (_: Exception) {
            false
        }
    }

    private fun pm() = getSystemService(POWER_SERVICE) as PowerManager

    private fun installedApps(): List<ApplicationInfo> {
        val pm = packageManager
        val list = ArrayList<ApplicationInfo>()
        try {
            for (ai in pm.getInstalledApplications(PackageManager.GET_META_DATA)) {
                if (ai.packageName == packageName) continue
                // unicamente apps con icono en el lanzador (instaladas por el usuario);
                // funciona igual en Android antiguos y modernos
                if (pm.getLaunchIntentForPackage(ai.packageName) == null &&
                    pm.getLeanbackLaunchIntentForPackage(ai.packageName) == null
                ) continue
                list.add(ai)
            }
        } catch (_: Exception) {
        }
        return list.sortedBy { appLabel(it).lowercase() }
    }

    private fun appLabel(ai: ApplicationInfo): String =
        try {
            packageManager.getApplicationLabel(ai).toString()
        } catch (_: Exception) {
            ai.packageName
        }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
}
