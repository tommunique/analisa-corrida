package com.tom.analisacorrida

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.util.TypedValue
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : Activity() {

    private lateinit var status: TextView
    private lateinit var statusLocal: TextView
    private lateinit var diag: TextView
    private lateinit var destinoInfo: TextView
    private lateinit var destinoAtivo: CheckBox
    private lateinit var bairrosInfo: TextView
    private lateinit var historicoInfo: TextView
    private val campos = LinkedHashMap<String, EditText>()

    private fun dp(v: Float): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, resources.displayMetrics).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val raiz = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20f), dp(28f), dp(20f), dp(28f))
        }

        raiz.addView(titulo("Analisa Corrida", 26f))
        raiz.addView(texto("Mostra por cima da oferta da Uber ou da 99 se a corrida vale a pena. Feito para Teresina."))

        status = texto("")
        status.setPadding(0, dp(16f), 0, dp(4f))
        status.typeface = Typeface.DEFAULT_BOLD
        raiz.addView(status)
        raiz.addView(botao("Ativar / desativar o leitor (Acessibilidade)") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        })
        statusLocal = texto("")
        raiz.addView(statusLocal)
        raiz.addView(botao("Permitir localização (para o modo meu destino)") {
            requestPermissions(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION), 1)
        })

        val c = Prefs.config(this)

        raiz.addView(titulo("Seu carro", 18f))
        raiz.addView(campo("kmPorLitro", "Consumo (km por litro)", c.kmPorLitro))
        raiz.addView(campo("precoCombustivel", "Preço do combustível (R$/litro) — média ANP Teresina em nov/2026: R$ 6,74", c.precoCombustivel))

        raiz.addView(titulo("Seus critérios", 18f))
        raiz.addView(campo("minRsKm", "Mínimo de R$ por km (busca + viagem)", c.minRsKm))
        raiz.addView(campo("minRsHora", "Mínimo de R$ por hora", c.minRsHora))
        raiz.addView(campo("minLucro", "Lucro líquido mínimo por corrida (R$)", c.minLucro))
        raiz.addView(campo("maxBuscaKm", "Distância máxima até o passageiro (km)", c.maxBuscaKm))

        raiz.addView(titulo("Meu destino", 18f))
        raiz.addView(texto("Escolha um lugar no mapa (sua casa, uma região boa de corrida). A oferta mostra a que distância dele a corrida termina e se te aproxima ou afasta."))
        destinoAtivo = CheckBox(this).apply {
            text = "Usar meu destino nas ofertas"
            isChecked = c.destinoAtivo
            setOnCheckedChangeListener { _, marcado ->
                salvar(silencioso = true, destinoLigado = marcado)
                atualizarDestino()
            }
        }
        raiz.addView(destinoAtivo)
        destinoInfo = texto("")
        raiz.addView(destinoInfo)
        raiz.addView(botao("Escolher no mapa") {
            salvar(silencioso = true)
            startActivity(Intent(this, MapaActivity::class.java).putExtra(MapaActivity.EXTRA_MODO, MapaActivity.MODO_ESCOLHER))
        })
        raiz.addView(campo("raioDestinoKm", "Raio: a corrida conta como \"rumo ao destino\" se terminar a até (km)", c.raioDestinoKm))

        raiz.addView(titulo("Bairros", 18f))
        bairrosInfo = texto("")
        raiz.addView(bairrosInfo)
        raiz.addView(botao("Marcar bairros (★ preferidos / ⚠ evitar)") {
            startActivity(Intent(this, BairrosActivity::class.java))
        })

        raiz.addView(botao("Salvar") { salvar() })
        raiz.addView(texto("Verde = passa em todos os critérios · Amarelo = falha em 1 · Vermelho = falha em 2 ou mais, ou bairro a evitar").apply {
            setPadding(0, dp(8f), 0, 0)
        })

        raiz.addView(titulo("Histórico", 18f))
        historicoInfo = texto("").apply { setTextIsSelectable(true) }
        raiz.addView(historicoInfo)
        raiz.addView(botao("Ver a última oferta no mapa") {
            startActivity(Intent(this, MapaActivity::class.java).putExtra(MapaActivity.EXTRA_MODO, MapaActivity.MODO_VER))
        })
        raiz.addView(botao("Compartilhar histórico (planilha CSV)") {
            val envio = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, "Histórico Analisa Corrida")
                putExtra(Intent.EXTRA_TEXT, Historico.csv(this@MainActivity))
            }
            startActivity(Intent.createChooser(envio, "Compartilhar histórico"))
        })
        raiz.addView(botao("Apagar histórico") {
            Historico.apagar(this)
            atualizarHistorico()
            Toast.makeText(this, "Histórico apagado", Toast.LENGTH_SHORT).show()
        })

        raiz.addView(titulo("Testar sem a Uber", 18f))
        val teste = EditText(this).apply {
            setText("R$ 15,40\nUberX\n4 min (1,6 km) de distância\nRua Areolino de Paiva, 1200 - Ininga\nViagem de 18 min (9,2 km)\nAv. Barão de Gurguéia, 3000 - Vermelha, Teresina - PI")
            textSize = 14f
        }
        raiz.addView(teste)
        val resultadoTeste = texto("")
        raiz.addView(botao("Calcular") {
            salvar(silencioso = true)
            val o = Analisador.lerOferta(teste.text.toString().split("\n"))
            resultadoTeste.text = if (o == null) "Não reconheci valor e distância nesse texto."
            else descrever(Analisador.avaliar(o, Prefs.config(this), Prefs.bairros(this)))
        })
        raiz.addView(resultadoTeste)

        raiz.addView(titulo("Diagnóstico", 18f))
        raiz.addView(texto("Último texto lido da tela da Uber/99 que tinha \"R$\". Se o app não reconhecer as ofertas, copie e mande para ajustar a leitura."))
        diag = texto("").apply {
            setTextIsSelectable(true)
            textSize = 12f
            setPadding(0, dp(8f), 0, dp(8f))
        }
        raiz.addView(diag)
        raiz.addView(botao("Copiar diagnóstico") {
            val cm = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("diagnostico", diag.text))
            Toast.makeText(this, "Copiado", Toast.LENGTH_SHORT).show()
        })

        setContentView(ScrollView(this).apply { addView(raiz) })
    }

    override fun onResume() {
        super.onResume()
        val ativo = servicoAtivo()
        status.text = if (ativo) "● Leitor ATIVO" else "● Leitor DESATIVADO — toque no botão abaixo e ative \"Analisa Corrida\""
        status.setTextColor(if (ativo) Color.parseColor("#16A34A") else Color.parseColor("#DC2626"))
        val local = Geo.temPermissao(this)
        statusLocal.text = if (local) "Localização permitida" else "Localização não permitida (o \"te aproxima\" fica sem cálculo)"
        statusLocal.setTextColor(if (local) Color.parseColor("#16A34A") else Color.parseColor("#6B7280"))

        val c = Prefs.config(this)
        destinoAtivo.setOnCheckedChangeListener(null)
        destinoAtivo.isChecked = c.destinoAtivo
        destinoAtivo.setOnCheckedChangeListener { _, marcado ->
            salvar(silencioso = true, destinoLigado = marcado)
            atualizarDestino()
        }
        atualizarDestino()

        val b = Prefs.bairros(this)
        bairrosInfo.text = buildString {
            append("★ Preferidos: ").append(if (b.preferidos.isEmpty()) "nenhum" else b.preferidos.sorted().joinToString(", "))
            append("\n⚠ Evitar: ").append(if (b.evitar.isEmpty()) "nenhum" else b.evitar.sorted().joinToString(", "))
        }
        atualizarHistorico()

        val (t, r, h) = Prefs.diagnostico(this)
        diag.text = if (h == 0L) "(nada lido ainda)" else {
            val hora = SimpleDateFormat("dd/MM HH:mm:ss", Locale("pt", "BR")).format(Date(h))
            "[$hora] Resultado: $r\n\n$t"
        }
    }

    private fun atualizarDestino() {
        val c = Prefs.config(this)
        destinoInfo.text = when {
            c.destinoLat == 0.0 && c.destinoLng == 0.0 -> "Nenhum lugar escolhido ainda."
            c.destinoAtivo -> "Ativo: ${c.destinoNome}"
            else -> "Desligado (lugar salvo: ${c.destinoNome})"
        }
    }

    private fun atualizarHistorico() {
        historicoInfo.text = Historico.resumo(this)
    }

    private fun servicoAtivo(): Boolean {
        val lista = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
        return lista.split(':').any { it.startsWith("$packageName/") }
    }

    private fun lerNumero(chave: String, padrao: Double): Double =
        campos[chave]?.text?.toString()?.trim()?.replace(',', '.')?.toDoubleOrNull() ?: padrao

    private fun salvar(silencioso: Boolean = false, destinoLigado: Boolean? = null) {
        val d = Prefs.config(this)
        val nova = d.copy(
            kmPorLitro = lerNumero("kmPorLitro", d.kmPorLitro),
            precoCombustivel = lerNumero("precoCombustivel", d.precoCombustivel),
            minRsKm = lerNumero("minRsKm", d.minRsKm),
            minRsHora = lerNumero("minRsHora", d.minRsHora),
            minLucro = lerNumero("minLucro", d.minLucro),
            maxBuscaKm = lerNumero("maxBuscaKm", d.maxBuscaKm),
            raioDestinoKm = lerNumero("raioDestinoKm", d.raioDestinoKm),
            destinoAtivo = destinoLigado ?: d.destinoAtivo
        )
        Prefs.salvar(this, nova)
        if (!silencioso) Toast.makeText(this, "Salvo", Toast.LENGTH_SHORT).show()
    }

    private fun descrever(a: Avaliacao): String {
        val o = a.oferta
        val sb = StringBuilder()
        sb.append("${a.veredito} — ${Analisador.brl(o.valor)}\n")
        a.alertas.forEach { sb.append("⚠ $it\n") }
        sb.append("Embarque: ${o.origemBairro ?: "?"} · Destino: ${o.destinoBairro ?: "?"}${if (a.destinoPreferido) " ★" else ""}\n")
        sb.append("Busca: ${Analisador.km(o.buscaKm)}, ${Analisador.num(o.buscaMin, 0)} min\n")
        sb.append("Viagem: ${Analisador.km(o.viagemKm)}, ${Analisador.num(o.viagemMin, 0)} min\n")
        a.criterios.forEach { sb.append("${if (it.ok) "✔" else "✘"} ${it.nome}: ${it.valor} (${it.limite})\n") }
        sb.append("Combustível: ${Analisador.brl(a.custoCombustivel)} · Lucro/h: ${Analisador.brl(a.lucroHora)}")
        return sb.toString()
    }

    // ---------- helpers de layout ----------

    private fun titulo(s: String, tam: Float) = TextView(this).apply {
        text = s
        setTextSize(TypedValue.COMPLEX_UNIT_SP, tam)
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(Color.parseColor("#111827"))
        setPadding(0, dp(18f), 0, dp(4f))
    }

    private fun texto(s: String) = TextView(this).apply {
        text = s
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        setTextColor(Color.parseColor("#374151"))
    }

    private fun botao(s: String, acao: () -> Unit) = Button(this).apply {
        text = s
        isAllCaps = false
        setOnClickListener { acao() }
    }

    private fun campo(chave: String, rotulo: String, valor: Double): LinearLayout {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(6f), 0, 0)
        }
        box.addView(texto(rotulo))
        val et = EditText(this).apply {
            setText(Analisador.num(valor, 2))
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            // aceita vírgula do teclado brasileiro
            keyListener = android.text.method.DigitsKeyListener.getInstance("0123456789.,")
        }
        campos[chave] = et
        box.addView(et)
        return box
    }
}
