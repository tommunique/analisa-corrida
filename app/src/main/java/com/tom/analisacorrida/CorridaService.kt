package com.tom.analisacorrida

import android.accessibilityservice.AccessibilityService
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.LinearLayout
import android.widget.TextView

class CorridaService : AccessibilityService() {

    companion object {
        const val PACOTE_UBER = "com.ubercab.driver"
        private const val ATRASO_LEITURA_MS = 250L
        private const val ATRASO_ESCONDER_MS = 1500L
        private const val TEMPO_MAX_NA_TELA_MS = 25_000L
        private const val MAX_NOS = 800
    }

    private val handler = Handler(Looper.getMainLooper())
    private var overlay: View? = null
    private var chaveAtual: String? = null
    private var chaveDispensada: String? = null

    private val lerTela = Runnable { analisarTela() }
    private val esconder = Runnable { removerOverlay() }
    private val tempoEsgotado = Runnable { dispensar() }

    private fun dispensar() {
        chaveDispensada = chaveAtual
        removerOverlay(limparChave = false)
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString()
        if (pkg != null && pkg != PACOTE_UBER) return
        // Agrupa vários eventos seguidos numa leitura só
        handler.removeCallbacks(lerTela)
        handler.postDelayed(lerTela, ATRASO_LEITURA_MS)
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        removerOverlay()
        super.onDestroy()
    }

    // ---------- Leitura da tela ----------

    private fun coletarTextos(): List<String> {
        val textos = ArrayList<String>()
        val raizes = ArrayList<AccessibilityNodeInfo>()
        try {
            windows?.forEach { w ->
                val r = w.root
                if (r != null && r.packageName?.toString() == PACOTE_UBER) raizes += r
            }
        } catch (_: Exception) { }
        if (raizes.isEmpty()) {
            rootInActiveWindow?.let { if (it.packageName?.toString() == PACOTE_UBER) raizes += it }
        }
        var contador = 0
        fun visitar(n: AccessibilityNodeInfo?) {
            if (n == null || contador > MAX_NOS) return
            contador++
            n.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { textos += it }
            n.contentDescription?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let {
                if (textos.lastOrNull() != it) textos += it
            }
            for (i in 0 until n.childCount) {
                visitar(try { n.getChild(i) } catch (_: Exception) { null })
            }
        }
        raizes.forEach { visitar(it) }
        return textos
    }

    private fun analisarTela() {
        val textos = coletarTextos()
        val oferta = Analisador.lerOferta(textos)

        if (textos.any { it.contains("R$") }) {
            val resultado = oferta?.let {
                "valor=${it.valor} busca=${it.buscaMin}min/${it.buscaKm}km viagem=${it.viagemMin}min/${it.viagemKm}km"
            } ?: "não reconheci uma oferta"
            Prefs.salvarDiagnostico(this, textos.joinToString("\n"), resultado)
        }

        if (oferta == null) {
            chaveDispensada = null
            if (overlay != null) {
                handler.removeCallbacks(esconder)
                handler.postDelayed(esconder, ATRASO_ESCONDER_MS)
            }
            return
        }

        handler.removeCallbacks(esconder)
        if (oferta.chave == chaveDispensada) return
        if (oferta.chave == chaveAtual && overlay != null) return
        chaveAtual = oferta.chave
        mostrarOverlay(Analisador.avaliar(oferta, Prefs.config(this)))
        handler.removeCallbacks(tempoEsgotado)
        handler.postDelayed(tempoEsgotado, TEMPO_MAX_NA_TELA_MS)
    }

    // ---------- Overlay ----------

    private fun dp(v: Float): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, resources.displayMetrics).toInt()

    private fun mostrarOverlay(a: Avaliacao) {
        removerOverlay(limparChave = false)

        val cor = when (a.nivel) {
            0 -> Color.parseColor("#16A34A")
            1 -> Color.parseColor("#CA8A04")
            else -> Color.parseColor("#DC2626")
        }

        val caixa = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14f), dp(10f), dp(14f), dp(12f))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#F2111827"))
                cornerRadius = dp(16f).toFloat()
                setStroke(dp(3f), cor)
            }
        }

        caixa.addView(TextView(this).apply {
            text = "${a.veredito}  ·  ${Analisador.brl(a.oferta.valor)}"
            setTextColor(cor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
            typeface = Typeface.DEFAULT_BOLD
        })

        val o = a.oferta
        val resumo = if (o.buscaConhecida)
            "Busca ${Analisador.km(o.buscaKm)} · ${Analisador.num(o.buscaMin, 0)} min   |   Viagem ${Analisador.km(o.viagemKm)} · ${Analisador.num(o.viagemMin, 0)} min"
        else
            "Viagem ${Analisador.km(o.viagemKm)} · ${Analisador.num(o.viagemMin, 0)} min (busca não lida)"
        caixa.addView(TextView(this).apply {
            text = resumo
            setTextColor(Color.parseColor("#D1D5DB"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        })

        a.criterios.forEach { c ->
            caixa.addView(TextView(this).apply {
                val icone = if (c.ok) "✔" else "✘"
                text = "$icone  ${c.nome}: ${c.valor}   (${c.limite})"
                setTextColor(if (c.ok) Color.parseColor("#86EFAC") else Color.parseColor("#FCA5A5"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                setPadding(0, dp(3f), 0, 0)
            })
        }

        caixa.addView(TextView(this).apply {
            text = "Combustível ${Analisador.brl(a.custoCombustivel)} · Lucro/h ${Analisador.brl(a.lucroHora)}  —  toque para fechar"
            setTextColor(Color.parseColor("#9CA3AF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setPadding(0, dp(6f), 0, 0)
        })

        caixa.setOnClickListener { dispensar() }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP
            x = 0
            y = dp(56f)
            horizontalMargin = 0.03f
        }

        try {
            (getSystemService(WINDOW_SERVICE) as WindowManager).addView(caixa, params)
            overlay = caixa
        } catch (_: Exception) {
            overlay = null
        }
    }

    private fun removerOverlay(limparChave: Boolean = true) {
        overlay?.let {
            try { (getSystemService(WINDOW_SERVICE) as WindowManager).removeView(it) } catch (_: Exception) { }
        }
        overlay = null
        if (limparChave) chaveAtual = null
    }
}
