package com.tom.analisacorrida

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView

/** Marca bairros de Teresina como preferidos (★) ou a evitar (⚠). Toque para alternar. */
class BairrosActivity : Activity() {

    private val preferidos = HashSet<String>()
    private val evitar = HashSet<String>()
    private val todos = Teresina.BAIRROS.map { Teresina.canonico(it) }.distinct().sorted()
    private var visiveis: List<String> = todos
    private lateinit var adapter: BaseAdapter
    private lateinit var contagem: TextView

    private fun dp(v: Float): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, resources.displayMetrics).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val b = Prefs.bairros(this)
        preferidos += b.preferidos
        evitar += b.evitar

        val raiz = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16f), dp(24f), dp(16f), dp(8f))
        }
        raiz.addView(TextView(this).apply {
            text = "Bairros de Teresina"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#111827"))
        })
        raiz.addView(TextView(this).apply {
            text = "Toque para alternar: nada → ★ preferido → ⚠ evitar.\n" +
                "★ destino preferido perdoa 1 critério. ⚠ deixa o quadro vermelho com alerta."
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTextColor(Color.parseColor("#374151"))
        })
        contagem = TextView(this).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setPadding(0, dp(6f), 0, 0)
        }
        raiz.addView(contagem)
        val busca = EditText(this).apply { hint = "Buscar bairro"; setSingleLine() }
        raiz.addView(busca)

        adapter = object : BaseAdapter() {
            override fun getCount() = visiveis.size
            override fun getItem(p: Int) = visiveis[p]
            override fun getItemId(p: Int) = p.toLong()
            override fun getView(p: Int, v: View?, parent: ViewGroup?): View {
                val tv = (v as? TextView) ?: TextView(this@BairrosActivity).apply {
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
                    setPadding(dp(8f), dp(12f), dp(8f), dp(12f))
                }
                val nome = visiveis[p]
                when (nome) {
                    in preferidos -> { tv.text = "★  $nome"; tv.setTextColor(Color.parseColor("#15803D")); tv.typeface = Typeface.DEFAULT_BOLD }
                    in evitar -> { tv.text = "⚠  $nome"; tv.setTextColor(Color.parseColor("#B91C1C")); tv.typeface = Typeface.DEFAULT_BOLD }
                    else -> { tv.text = "     $nome"; tv.setTextColor(Color.parseColor("#111827")); tv.typeface = Typeface.DEFAULT }
                }
                return tv
            }
        }
        val lista = ListView(this).apply {
            adapter = this@BairrosActivity.adapter
            setOnItemClickListener { _, _, p, _ ->
                val nome = visiveis[p]
                when (nome) {
                    in preferidos -> { preferidos -= nome; evitar += nome }
                    in evitar -> evitar -= nome
                    else -> preferidos += nome
                }
                salvar()
            }
        }
        raiz.addView(lista, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        busca.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val q = Teresina.normalizar(s?.toString() ?: "")
                visiveis = if (q.isBlank()) todos else todos.filter { Teresina.normalizar(it).contains(q) }
                adapter.notifyDataSetChanged()
            }
        })

        setContentView(raiz)
        atualizarContagem()
    }

    private fun salvar() {
        Prefs.salvarBairros(this, Bairros(preferidos.toSet(), evitar.toSet()))
        adapter.notifyDataSetChanged()
        atualizarContagem()
    }

    private fun atualizarContagem() {
        contagem.text = "★ ${preferidos.size} preferidos   ⚠ ${evitar.size} a evitar"
    }
}
