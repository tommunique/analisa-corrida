package com.tom.analisacorrida

import android.accessibilityservice.AccessibilityService
import android.content.Intent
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
import java.util.concurrent.Executors

/** Última oferta analisada, para a tela de mapa. */
object UltimaOferta {
    @Volatile var avaliacao: Avaliacao? = null
    @Volatile var destino: Pair<Double, Double>? = null
    @Volatile var posicao: Pair<Double, Double>? = null
}

class CorridaService : AccessibilityService() {

    companion object {
        const val PACOTE_UBER = "com.ubercab.driver"
        const val PACOTE_99 = "com.app99.driver"
        val PACOTES = setOf(PACOTE_UBER, PACOTE_99)
        private const val ATRASO_LEITURA_MS = 250L
        private const val ATRASO_ESCONDER_MS = 1500L
        private const val TEMPO_MAX_NA_TELA_MS = 25_000L
        private const val MAX_NOS = 900
        private val reKm = Regex("""\d\s*km\b""", RegexOption.IGNORE_CASE)
    }

    private val handler = Handler(Looper.getMainLooper())
    private val fundo = Executors.newSingleThreadExecutor()
    private var overlay: View? = null
    private var chaveAtual: String? = null
    private var chaveDispensada: String? = null
    private var pacoteAtual: String = PACOTE_UBER

    private val lerTela = Runnable { analisarTela() }
    private val esconder = Runnable { removerOverlay() }
    private val tempoEsgotado = Runnable { dispensar() }

    private fun dispensar() {
        chaveDispensada = chaveAtual
        removerOverlay(limparChave = false)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString()
        if (pkg != null && pkg !in PACOTES) return
        if (pkg != null) pacoteAtual = pkg
        // Agrupa vários eventos seguidos numa leitura só
        handler.removeCallbacks(lerTela)
        handler.postDelayed(lerTela, ATRASO_LEITURA_MS)
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        removerOverlay()
        fundo.shutdownNow()
        super.onDestroy()
    }

    // ---------- Leitura da tela ----------

    private fun coletarTextos(): List<String> {
        val textos = ArrayList<String>()
        val raizes = ArrayList<AccessibilityNodeInfo>()
        try {
            windows?.forEach { w ->
                val r = w.root
                if (r != null && r.packageName?.toString() in PACOTES) raizes += r
            }
        } catch (_: Exception) { }
        if (raizes.isEmpty()) {
            rootInActiveWindow?.let { if (it.packageName?.toString() in PACOTES) raizes += it }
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
                "valor=${it.valor} busca=${it.buscaMin}min/${it.buscaKm}km viagem=${it.viagemMin}min/${it.viagemKm}km " +
                    "embarque=${it.origemBairro ?: "?"} destino=${it.destinoBairro ?: "?"} [${it.destinoTexto ?: "sem endereço"}]"
            } ?: "não reconheci uma oferta"
            Prefs.salvarDiagnostico(this, textos.joinToString("\n"), resultado)
            if (oferta != null || textos.any { reKm.containsMatchIn(it) }) {
                Prefs.salvarDiagnosticoOferta(this, textos.joinToString("\n"), resultado)
            }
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

        val config = Prefs.config(this)
        val bairros = Prefs.bairros(this)
        val primeira = Analisador.avaliar(oferta, config, bairros)
        UltimaOferta.avaliacao = primeira
        UltimaOferta.destino = null
        mostrarOverlay(primeira, calculandoDestino = config.temDestino && oferta.destinoTexto != null)
        Historico.registrar(this, if (pacoteAtual == PACOTE_99) "99" else "Uber", primeira)
        handler.removeCallbacks(tempoEsgotado)
        handler.postDelayed(tempoEsgotado, TEMPO_MAX_NA_TELA_MS)

        // Localiza o destino em segundo plano e atualiza o quadro
        val textoDestino = oferta.destinoTexto
        if (textoDestino != null) {
            val chave = oferta.chave
            fundo.execute {
                val pos = Geo.localizar(this, textoDestino, oferta.destinoBairro)
                val atual = Geo.posicaoAtual(this)
                handler.post {
                    if (chaveAtual != chave) return@post
                    UltimaOferta.destino = pos
                    UltimaOferta.posicao = atual
                    if (config.temDestino) {
                        val info = pos?.let {
                            val fim = Geo.distanciaKm(it.first, it.second, config.destinoLat, config.destinoLng)
                            val aprox = atual?.let { a ->
                                Geo.distanciaKm(a.first, a.second, config.destinoLat, config.destinoLng) - fim
                            }
                            InfoDestino(fim, aprox)
                        }
                        val nova = Analisador.avaliar(oferta, config, bairros, info)
                        UltimaOferta.avaliacao = nova
                        if (overlay != null) mostrarOverlay(nova, calculandoDestino = false, semLocal = info == null)
                    }
                }
            }
        }
    }

    // ---------- Overlay ----------

    private fun dp(v: Float): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, resources.displayMetrics).toInt()

    private fun linha(texto: String, cor: String, tam: Float, negrito: Boolean = false) = TextView(this).apply {
        text = texto
        setTextColor(Color.parseColor(cor))
        setTextSize(TypedValue.COMPLEX_UNIT_SP, tam)
        if (negrito) typeface = Typeface.DEFAULT_BOLD
        setPadding(0, dp(2f), 0, 0)
    }

    private fun botao(texto: String, acao: () -> Unit) = TextView(this).apply {
        text = texto
        setTextColor(Color.WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER
        setPadding(dp(14f), dp(8f), dp(14f), dp(8f))
        background = GradientDrawable().apply {
            setColor(Color.parseColor("#374151"))
            cornerRadius = dp(10f).toFloat()
        }
        setOnClickListener { acao() }
    }

    private fun mostrarOverlay(a: Avaliacao, calculandoDestino: Boolean, semLocal: Boolean = false) {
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

        a.alertas.forEach { caixa.addView(linha("⚠ $it", "#FCA5A5", 15f, true)) }

        val o = a.oferta
        val rota = buildString {
            append(o.origemBairro ?: "?")
            append("  →  ")
            append(o.destinoBairro ?: o.destinoTexto?.take(40) ?: "?")
            if (a.destinoPreferido) append("  ★")
        }
        if (o.origemBairro != null || o.destinoBairro != null || o.destinoTexto != null) {
            caixa.addView(linha(rota, "#FFFFFF", 16f, true))
        }

        val resumo = if (o.buscaConhecida)
            "Busca ${Analisador.km(o.buscaKm)} · ${Analisador.num(o.buscaMin, 0)} min   |   Viagem ${Analisador.km(o.viagemKm)} · ${Analisador.num(o.viagemMin, 0)} min"
        else
            "Viagem ${Analisador.km(o.viagemKm)} · ${Analisador.num(o.viagemMin, 0)} min (busca não lida)"
        caixa.addView(linha(resumo, "#D1D5DB", 13f))

        a.criterios.forEach { c ->
            val icone = if (c.ok) "✔" else "✘"
            caixa.addView(linha("$icone  ${c.nome}: ${c.valor}   (${c.limite})",
                if (c.ok) "#86EFAC" else "#FCA5A5", 16f))
        }
        if (calculandoDestino) caixa.addView(linha("…  calculando distância até o seu destino", "#9CA3AF", 13f))
        if (semLocal) caixa.addView(linha("Não consegui localizar o endereço do destino", "#9CA3AF", 13f))

        caixa.addView(linha(
            "Combustível ${Analisador.brl(a.custoCombustivel)} · Lucro/h ${Analisador.brl(a.lucroHora)}",
            "#9CA3AF", 12f))

        val barra = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
            setPadding(0, dp(8f), 0, 0)
        }
        barra.addView(botao("MAPA") {
            dispensar()
            startActivity(Intent(this, MapaActivity::class.java)
                .putExtra(MapaActivity.EXTRA_MODO, MapaActivity.MODO_VER)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        })
        barra.addView(View(this), LinearLayout.LayoutParams(dp(10f), 1))
        barra.addView(botao("FECHAR") { dispensar() })
        caixa.addView(barra)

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
