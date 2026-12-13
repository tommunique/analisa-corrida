package com.tom.analisacorrida

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.location.Geocoder
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.Executors

/**
 * Mapa de Teresina (OpenStreetMap).
 * MODO_ESCOLHER: toque no mapa ou busque um endereço para definir "meu destino".
 * MODO_VER: mostra a última oferta (destino da corrida, você e seu destino).
 */
class MapaActivity : Activity() {

    companion object {
        const val EXTRA_MODO = "modo"
        const val MODO_ESCOLHER = "escolher"
        const val MODO_VER = "ver"
    }

    private lateinit var web: WebView
    private lateinit var info: TextView
    private val fundo = Executors.newSingleThreadExecutor()
    private val ui = Handler(Looper.getMainLooper())
    private var escolhido: Pair<Double, Double>? = null
    private var nomeEscolhido: String = ""

    private fun dp(v: Float): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, resources.displayMetrics).toInt()

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val modo = intent.getStringExtra(EXTRA_MODO) ?: MODO_ESCOLHER
        val c = Prefs.config(this)

        val raiz = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        web = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            addJavascriptInterface(Ponte(), "Ponte")
        }
        raiz.addView(web, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        val painel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14f), dp(10f), dp(14f), dp(14f))
            setBackgroundColor(Color.WHITE)
        }
        info = TextView(this).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setTextColor(Color.parseColor("#111827"))
        }

        if (modo == MODO_ESCOLHER) {
            painel.addView(TextView(this).apply {
                text = "Toque no mapa ou busque o lugar para onde você quer ir"
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.parseColor("#111827"))
            })
            val linhaBusca = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            val busca = EditText(this).apply {
                hint = "Ex.: Shopping Rio Poti, minha rua…"
                setSingleLine()
                imeOptions = EditorInfo.IME_ACTION_SEARCH
            }
            linhaBusca.addView(busca, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            val buscar = Button(this).apply { text = "Buscar"; isAllCaps = false }
            linhaBusca.addView(buscar)
            painel.addView(linhaBusca)
            val acaoBuscar = { buscarEndereco(busca.text.toString()) }
            buscar.setOnClickListener { acaoBuscar() }
            busca.setOnEditorActionListener { _, id, _ ->
                if (id == EditorInfo.IME_ACTION_SEARCH) { acaoBuscar(); true } else false
            }
            info.text = if (c.destinoLat != 0.0) "Atual: ${c.destinoNome}" else "Nenhum ponto escolhido"
            painel.addView(info)
            painel.addView(Button(this).apply {
                text = "Salvar como meu destino"
                isAllCaps = false
                setOnClickListener {
                    val p = escolhido
                    if (p == null) {
                        Toast.makeText(this@MapaActivity, "Escolha um ponto no mapa", Toast.LENGTH_SHORT).show()
                    } else {
                        Prefs.salvarDestino(this@MapaActivity, nomeEscolhido.ifBlank { "Ponto no mapa" }, p.first, p.second)
                        Toast.makeText(this@MapaActivity, "Destino salvo e ativado", Toast.LENGTH_SHORT).show()
                        finish()
                    }
                }
            })
        } else {
            val a = UltimaOferta.avaliacao
            info.text = if (a == null) "Nenhuma oferta analisada ainda." else buildString {
                append("${a.veredito} · ${Analisador.brl(a.oferta.valor)}\n")
                append("${a.oferta.origemBairro ?: "?"} → ${a.oferta.destinoBairro ?: "?"}\n")
                append(a.oferta.destinoTexto ?: "Endereço de destino não lido")
                if (UltimaOferta.destino == null && a.oferta.destinoTexto != null) append("\n(não consegui localizar o endereço)")
            }
            painel.addView(info)
            painel.addView(TextView(this).apply {
                text = "● vermelho: destino da corrida   ● azul: você   ● verde: seu destino"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setTextColor(Color.parseColor("#6B7280"))
            })
            val botoes = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            botoes.addView(Button(this).apply {
                text = "Abrir no Google Maps"
                isAllCaps = false
                setOnClickListener {
                    val d = UltimaOferta.destino
                    val texto = UltimaOferta.avaliacao?.oferta?.destinoTexto
                    val uri = when {
                        d != null -> Uri.parse("geo:${d.first},${d.second}?q=${d.first},${d.second}")
                        texto != null -> Uri.parse("geo:0,0?q=" + Uri.encode("$texto, Teresina - PI"))
                        else -> null
                    }
                    if (uri != null) try { startActivity(Intent(Intent.ACTION_VIEW, uri)) } catch (_: Exception) { }
                }
            })
            botoes.addView(Button(this).apply {
                text = "Voltar"
                isAllCaps = false
                setOnClickListener { finish() }
            })
            painel.addView(botoes)
        }

        raiz.addView(painel)
        setContentView(raiz)

        web.loadDataWithBaseURL("https://unpkg.com/", html(montarDados(modo, c)), "text/html", "utf-8", null)
    }

    override fun onDestroy() {
        fundo.shutdownNow()
        web.destroy()
        super.onDestroy()
    }

    private fun par(p: Pair<Double, Double>?) = p?.let { JSONArray().put(it.first).put(it.second) }

    private fun montarDados(modo: String, c: Config): String {
        val d = JSONObject()
        d.put("modo", modo)
        d.put("raio", c.raioDestinoKm)
        val alvo = if (c.destinoLat != 0.0 || c.destinoLng != 0.0) c.destinoLat to c.destinoLng else null
        alvo?.let { d.put("alvo", par(it)) }
        if (modo == MODO_VER) {
            par(UltimaOferta.destino)?.let { d.put("dest", it) }
            par(UltimaOferta.posicao ?: Geo.posicaoAtual(this))?.let { d.put("pos", it) }
        }
        val centro = alvo ?: (Teresina.CENTRO_LAT to Teresina.CENTRO_LNG)
        d.put("lat", centro.first)
        d.put("lng", centro.second)
        d.put("zoom", if (alvo != null) 14 else 12)
        return d.toString()
    }

    private fun buscarEndereco(q: String) {
        if (q.isBlank()) return
        info.text = "Buscando…"
        fundo.execute {
            val r = Geo.localizar(this, q)
            ui.post {
                if (r == null) {
                    info.text = "Não encontrei \"$q\" em Teresina"
                } else {
                    nomeEscolhido = q
                    escolhido = r
                    info.text = "Escolhido: $q"
                    web.evaluateJavascript("ir(${r.first},${r.second})", null)
                }
            }
        }
    }

    inner class Ponte {
        @JavascriptInterface
        fun escolher(lat: Double, lng: Double) {
            escolhido = lat to lng
            ui.post { info.text = "Escolhido: ponto no mapa (buscando endereço…)" }
            fundo.execute {
                @Suppress("DEPRECATION")
                val nome = try {
                    Geocoder(this@MapaActivity, Locale("pt", "BR")).getFromLocation(lat, lng, 1)
                        ?.firstOrNull()?.let { ad ->
                            listOfNotNull(ad.thoroughfare, ad.subLocality).joinToString(", ").ifBlank { null }
                        }
                } catch (_: Exception) { null }
                ui.post {
                    if (escolhido == (lat to lng)) {
                        nomeEscolhido = nome ?: "Ponto no mapa"
                        info.text = "Escolhido: $nomeEscolhido"
                    }
                }
            }
        }
    }

    private fun html(dados: String) = """
<!DOCTYPE html><html><head><meta name="viewport" content="width=device-width,initial-scale=1">
<link rel="stylesheet" href="https://unpkg.com/leaflet@1.9.4/dist/leaflet.css">
<style>html,body,#m{height:100%;margin:0}</style></head>
<body><div id="m"></div>
<script src="https://unpkg.com/leaflet@1.9.4/dist/leaflet.js"></script>
<script>
var D=$dados;
var m=L.map('m').setView([D.lat,D.lng],D.zoom);
L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png',{maxZoom:19,attribution:'&copy; OpenStreetMap'}).addTo(m);
var alvo=null,circ=null;
function setAlvo(lat,lng){
  if(alvo)m.removeLayer(alvo); if(circ)m.removeLayer(circ);
  circ=L.circle([lat,lng],{radius:D.raio*1000,color:'#16a34a',weight:2,fillOpacity:.08}).addTo(m);
  alvo=L.circleMarker([lat,lng],{radius:10,color:'#15803d',fillColor:'#22c55e',fillOpacity:.9}).addTo(m).bindTooltip('Meu destino');
}
function ir(lat,lng){ m.setView([lat,lng],15); setAlvo(lat,lng); }
if(D.alvo) setAlvo(D.alvo[0],D.alvo[1]);
if(D.modo=='escolher'){ m.on('click',function(e){ setAlvo(e.latlng.lat,e.latlng.lng); Ponte.escolher(e.latlng.lat,e.latlng.lng); }); }
var pts=[];
if(D.dest){ L.circleMarker(D.dest,{radius:11,color:'#991b1b',fillColor:'#dc2626',fillOpacity:.9}).addTo(m).bindTooltip('Destino da corrida',{permanent:true}); pts.push(D.dest); }
if(D.pos){ L.circleMarker(D.pos,{radius:8,color:'#1d4ed8',fillColor:'#3b82f6',fillOpacity:.9}).addTo(m).bindTooltip('Você'); pts.push(D.pos); }
if(D.modo=='ver' && D.alvo) pts.push(D.alvo);
if(D.modo=='ver'){ if(pts.length>1) m.fitBounds(pts,{padding:[40,40]}); else if(pts.length==1) m.setView(pts[0],14); }
</script></body></html>
"""
}
