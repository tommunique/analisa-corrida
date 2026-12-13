package com.tom.analisacorrida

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
    private lateinit var diag: TextView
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
        raiz.addView(texto("Mostra por cima da oferta da Uber se a corrida vale a pena."))

        status = texto("")
        status.setPadding(0, dp(16f), 0, dp(4f))
        status.typeface = Typeface.DEFAULT_BOLD
        raiz.addView(status)
        raiz.addView(botao("Ativar / desativar o leitor (Acessibilidade)") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        })

        raiz.addView(titulo("Seu carro", 18f))
        val c = Prefs.config(this)
        raiz.addView(campo("kmPorLitro", "Consumo (km por litro)", c.kmPorLitro))
        raiz.addView(campo("precoCombustivel", "Preço do combustível (R$/litro)", c.precoCombustivel))

        raiz.addView(titulo("Seus critérios", 18f))
        raiz.addView(campo("minRsKm", "Mínimo de R$ por km (busca + viagem)", c.minRsKm))
        raiz.addView(campo("minRsHora", "Mínimo de R$ por hora", c.minRsHora))
        raiz.addView(campo("minLucro", "Lucro líquido mínimo por corrida (R$)", c.minLucro))
        raiz.addView(campo("maxBuscaKm", "Distância máxima até o passageiro (km)", c.maxBuscaKm))

        raiz.addView(botao("Salvar") { salvar() })

        raiz.addView(texto("Verde = passa em todos os critérios · Amarelo = falha em 1 · Vermelho = falha em 2 ou mais").apply {
            setPadding(0, dp(8f), 0, 0)
        })

        raiz.addView(titulo("Testar sem a Uber", 18f))
        val teste = EditText(this).apply {
            setText("R$ 15,40  UberX  4 min (1,6 km) de distância  Viagem de 18 min (9,2 km)")
            textSize = 14f
        }
        raiz.addView(teste)
        val resultadoTeste = texto("")
        raiz.addView(botao("Calcular") {
            salvar(silencioso = true)
            val o = Analisador.lerOferta(listOf(teste.text.toString()))
            resultadoTeste.text = if (o == null) "Não reconheci valor e distância nesse texto."
            else descrever(Analisador.avaliar(o, Prefs.config(this)))
        })
        raiz.addView(resultadoTeste)

        raiz.addView(titulo("Diagnóstico", 18f))
        raiz.addView(texto("Último texto lido da tela da Uber que tinha \"R$\". Se o app não reconhecer as ofertas, copie e mande para ajustar a leitura."))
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

        val (t, r, h) = Prefs.diagnostico(this)
        diag.text = if (h == 0L) "(nada lido ainda)" else {
            val hora = SimpleDateFormat("dd/MM HH:mm:ss", Locale("pt", "BR")).format(Date(h))
            "[$hora] Resultado: $r\n\n$t"
        }
    }

    private fun servicoAtivo(): Boolean {
        val lista = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
        return lista.split(':').any { it.startsWith("$packageName/") }
    }

    private fun lerNumero(chave: String, padrao: Double): Double =
        campos[chave]?.text?.toString()?.trim()?.replace(',', '.')?.toDoubleOrNull() ?: padrao

    private fun salvar(silencioso: Boolean = false) {
        val d = Prefs.config(this)
        val nova = Config(
            kmPorLitro = lerNumero("kmPorLitro", d.kmPorLitro),
            precoCombustivel = lerNumero("precoCombustivel", d.precoCombustivel),
            minRsKm = lerNumero("minRsKm", d.minRsKm),
            minRsHora = lerNumero("minRsHora", d.minRsHora),
            minLucro = lerNumero("minLucro", d.minLucro),
            maxBuscaKm = lerNumero("maxBuscaKm", d.maxBuscaKm)
        )
        Prefs.salvar(this, nova)
        if (!silencioso) Toast.makeText(this, "Salvo", Toast.LENGTH_SHORT).show()
    }

    private fun descrever(a: Avaliacao): String {
        val o = a.oferta
        val sb = StringBuilder()
        sb.append("${a.veredito} — ${Analisador.brl(o.valor)}\n")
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
