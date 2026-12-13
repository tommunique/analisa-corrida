package com.tom.analisacorrida

import java.util.Locale

/** Dados lidos da tela de oferta. */
data class Oferta(
    val valor: Double,          // R$
    val buscaMin: Double,       // minutos até o passageiro
    val buscaKm: Double,        // km até o passageiro
    val viagemMin: Double,      // minutos da viagem
    val viagemKm: Double,       // km da viagem
    val buscaConhecida: Boolean, // false se a tela só mostrou um trecho
    val origemBairro: String? = null,
    val destinoBairro: String? = null,
    val origemTexto: String? = null,
    val destinoTexto: String? = null
) {
    val kmTotal: Double get() = buscaKm + viagemKm
    val minTotal: Double get() = buscaMin + viagemMin
    val chave: String get() = "$valor|$buscaKm|$viagemKm|$buscaMin|$viagemMin|$destinoTexto"
}

/** Parâmetros definidos pelo motorista. */
data class Config(
    val kmPorLitro: Double = 10.0,
    val precoCombustivel: Double = 6.74, // média ANP Teresina, nov/2026
    val minRsKm: Double = 1.80,
    val minRsHora: Double = 30.0,
    val minLucro: Double = 8.0,
    val maxBuscaKm: Double = 3.0,
    val destinoAtivo: Boolean = false,
    val destinoNome: String = "",
    val destinoLat: Double = 0.0,
    val destinoLng: Double = 0.0,
    val raioDestinoKm: Double = 3.0
) {
    val temDestino: Boolean get() = destinoAtivo && (destinoLat != 0.0 || destinoLng != 0.0)
}

/** Bairros marcados pelo motorista. */
data class Bairros(val preferidos: Set<String> = emptySet(), val evitar: Set<String> = emptySet())

/** Resultado do modo "meu destino", calculado depois de localizar o endereço. */
data class InfoDestino(val distFimKm: Double, val aproximaKm: Double?)

data class Criterio(val nome: String, val valor: String, val limite: String, val ok: Boolean)

data class Avaliacao(
    val oferta: Oferta,
    val rsKm: Double,
    val rsHora: Double,
    val custoCombustivel: Double,
    val lucro: Double,
    val lucroHora: Double,
    val criterios: List<Criterio>,
    val alertas: List<String> = emptyList(),
    val destinoPreferido: Boolean = false,
    val infoDestino: InfoDestino? = null
) {
    val falhas: Int get() = criterios.count { !it.ok }
    /** 0 = verde (aceitar), 1 = amarelo (avaliar), 2 = vermelho (recusar) */
    val nivel: Int get() {
        if (alertas.isNotEmpty()) return 2
        val f = if (destinoPreferido && falhas > 0) falhas - 1 else falhas
        return when {
            f == 0 -> 0
            f == 1 -> 1
            else -> 2
        }
    }
    val veredito: String get() = when {
        alertas.isNotEmpty() -> "ATENÇÃO"
        nivel == 0 -> "VALE A PENA"
        nivel == 1 -> "AVALIE"
        else -> "NÃO VALE"
    }
}

object Analisador {

    private val reValor = Regex("""(\+?)\s*R\$\s?(\d{1,3}(?:\.\d{3})*,\d{2}|\d+,\d{2}|\d+\.\d{2})""")

    // Ex.: "5 min (2,1 km)", "1 h 05 min (45,2 km)", "3 min (800 m)", "1 h (40 km)"
    private val reTrecho = Regex(
        """(?:(\d+)\s*h(?:oras?|rs?)?\s*)?(?:(\d+)\s*min(?:utos?)?\s*)?\(\s*(\d+(?:[.,]\d+)?)\s*(km|m)\s*\)""",
        RegexOption.IGNORE_CASE
    )

    // Formato alternativo sem parênteses: "5 min · 2,1 km" ou "5 min 2,1 km"
    private val reTrechoAlt = Regex(
        """(?:(\d+)\s*h\s*)?(\d+)\s*min\s*[·•\-–,]?\s*(\d+(?:[.,]\d+)?)\s*(km|m)\b""",
        RegexOption.IGNORE_CASE
    )

    // Linhas que parecem endereço: "Rua ...", "Av. ...", "Conjunto ...", "..., Teresina"
    private val reEndereco = Regex(
        """(^|\s)(rua|r\.|av\.?|avenida|travessa|tv\.?|quadra|qd\.?|conjunto|residencial|condom[ií]nio|pra[çc]a|estrada|rodovia|alameda|shopping|teresina)\b""",
        RegexOption.IGNORE_CASE
    )

    fun numeroBr(s: String): Double {
        // "1.234,56" -> 1234.56 ; "2,1" -> 2.1 ; "12.50" -> 12.5
        return if (s.contains(',')) s.replace(".", "").replace(',', '.').toDouble()
        else s.toDouble()
    }

    private data class Trecho(val min: Double, val km: Double)

    private fun trechos(texto: String): List<Trecho> {
        fun extrair(re: Regex): List<Trecho> = re.findAll(texto).mapNotNull { m ->
            val h = m.groupValues[1]
            val mi = m.groupValues[2]
            if (h.isEmpty() && mi.isEmpty()) return@mapNotNull null
            val minutos = (h.toDoubleOrNull() ?: 0.0) * 60 + (mi.toDoubleOrNull() ?: 0.0)
            var dist = numeroBr(m.groupValues[3])
            if (m.groupValues[4].equals("m", ignoreCase = true)) dist /= 1000.0
            Trecho(minutos, dist)
        }.toList()

        val principais = extrair(reTrecho)
        return if (principais.isNotEmpty()) principais else extrair(reTrechoAlt)
    }

    private data class Local(val texto: String, val bairro: String?)

    /** Textos que parecem endereço ou citam um bairro de Teresina, na ordem da tela. */
    private fun locais(textos: List<String>): List<Local> = textos.mapNotNull { t ->
        val limpo = t.trim()
        if (limpo.length < 3 || limpo.contains("R$")) return@mapNotNull null
        if (reTrecho.containsMatchIn(limpo) && !reEndereco.containsMatchIn(limpo)) return@mapNotNull null
        val bairro = Teresina.bairroEm(limpo)
        if (bairro != null || reEndereco.containsMatchIn(limpo)) Local(limpo, bairro) else null
    }.distinctBy { it.texto }

    /** Recebe todos os textos visíveis da tela e tenta montar a oferta. */
    fun lerOferta(textos: List<String>): Oferta? {
        val texto = textos.joinToString("  ")
            .replace('\u00A0', ' ')
            .replace('\u202F', ' ')

        // Valor: o primeiro "R$" que não seja um adicional ("+R$ 2,00")
        val valores = reValor.findAll(texto).toList()
        val principal = valores.firstOrNull { it.groupValues[1].isEmpty() } ?: return null
        val valor = numeroBr(principal.groupValues[2])
        if (valor <= 0.0) return null

        val ts = trechos(texto)
        if (ts.isEmpty()) return null

        // Embarque vem antes do destino no cartão de oferta
        val ls = locais(textos.map { it.replace('\u00A0', ' ').replace('\u202F', ' ') })
        val origem = if (ls.size >= 2) ls.first() else null
        val destino = ls.lastOrNull()

        return if (ts.size >= 2) {
            Oferta(valor, ts[0].min, ts[0].km, ts[1].min, ts[1].km, true,
                origem?.bairro, destino?.bairro, origem?.texto, destino?.texto)
        } else {
            Oferta(valor, 0.0, 0.0, ts[0].min, ts[0].km, false,
                origem?.bairro, destino?.bairro, origem?.texto, destino?.texto)
        }
    }

    fun avaliar(o: Oferta, c: Config, b: Bairros = Bairros(), d: InfoDestino? = null): Avaliacao {
        val kmTotal = o.kmTotal
        val minTotal = o.minTotal
        val rsKm = if (kmTotal > 0) o.valor / kmTotal else 0.0
        val rsHora = if (minTotal > 0) o.valor / (minTotal / 60.0) else 0.0
        val custo = if (c.kmPorLitro > 0) kmTotal / c.kmPorLitro * c.precoCombustivel else 0.0
        val lucro = o.valor - custo
        val lucroHora = if (minTotal > 0) lucro / (minTotal / 60.0) else 0.0

        val criterios = mutableListOf(
            Criterio("R$/km", brl(rsKm), "mín ${brl(c.minRsKm)}", rsKm >= c.minRsKm),
            Criterio("R$/hora", brl(rsHora), "mín ${brl(c.minRsHora)}", rsHora >= c.minRsHora),
            Criterio("Lucro", brl(lucro), "mín ${brl(c.minLucro)}", lucro >= c.minLucro)
        )
        if (o.buscaConhecida) {
            criterios += Criterio(
                "Busca", km(o.buscaKm), "máx ${km(c.maxBuscaKm)}", o.buscaKm <= c.maxBuscaKm
            )
        }
        if (c.temDestino && d != null) {
            val perto = d.distFimKm <= c.raioDestinoKm
            val extra = d.aproximaKm?.let {
                if (it >= 0) ", te aproxima ${km(it)}" else ", te afasta ${km(-it)}"
            } ?: ""
            criterios += Criterio(
                "Meu destino", "termina a ${km(d.distFimKm)}$extra", "até ${km(c.raioDestinoKm)}", perto
            )
        }

        val alertas = mutableListOf<String>()
        o.destinoBairro?.let { if (it in b.evitar) alertas += "Destino em bairro que você evita: $it" }
        o.origemBairro?.let { if (it in b.evitar) alertas += "Embarque em bairro que você evita: $it" }
        val preferido = o.destinoBairro != null && o.destinoBairro in b.preferidos

        return Avaliacao(o, rsKm, rsHora, custo, lucro, lucroHora, criterios, alertas, preferido, d)
    }

    private val ptBR = Locale("pt", "BR")
    fun brl(v: Double): String = "R$ " + String.format(ptBR, "%.2f", v)
    fun km(v: Double): String = String.format(ptBR, "%.1f km", v)
    fun num(v: Double, casas: Int = 1): String = String.format(ptBR, "%.${casas}f", v)
}
