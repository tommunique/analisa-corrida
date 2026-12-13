package com.tom.analisacorrida

import android.content.Context

object Prefs {
    private const val NOME = "analisa_corrida"

    private fun sp(ctx: Context) = ctx.getSharedPreferences(NOME, Context.MODE_PRIVATE)

    fun config(ctx: Context): Config {
        val p = sp(ctx)
        val d = Config()
        // v1 guardava Float; v2 guarda String
        fun dbl(k: String, padrao: Double): Double = when (val v = p.all[k]) {
            is String -> v.toDoubleOrNull() ?: padrao
            is Float -> v.toDouble()
            else -> padrao
        }
        return Config(
            kmPorLitro = dbl("kmPorLitro", d.kmPorLitro),
            precoCombustivel = dbl("precoCombustivel", d.precoCombustivel),
            minRsKm = dbl("minRsKm", d.minRsKm),
            minRsHora = dbl("minRsHora", d.minRsHora),
            minLucro = dbl("minLucro", d.minLucro),
            maxBuscaKm = dbl("maxBuscaKm", d.maxBuscaKm),
            destinoAtivo = p.getBoolean("destinoAtivo", false),
            destinoNome = p.getString("destinoNome", "") ?: "",
            destinoLat = dbl("destinoLat", 0.0),
            destinoLng = dbl("destinoLng", 0.0),
            raioDestinoKm = dbl("raioDestinoKm", d.raioDestinoKm)
        )
    }

    fun salvar(ctx: Context, c: Config) {
        sp(ctx).edit()
            .remove("kmPorLitro").remove("precoCombustivel").remove("minRsKm")
            .remove("minRsHora").remove("minLucro").remove("maxBuscaKm")
            .apply()
        sp(ctx).edit()
            .putString("kmPorLitro", c.kmPorLitro.toString())
            .putString("precoCombustivel", c.precoCombustivel.toString())
            .putString("minRsKm", c.minRsKm.toString())
            .putString("minRsHora", c.minRsHora.toString())
            .putString("minLucro", c.minLucro.toString())
            .putString("maxBuscaKm", c.maxBuscaKm.toString())
            .putBoolean("destinoAtivo", c.destinoAtivo)
            .putString("destinoNome", c.destinoNome)
            .putString("destinoLat", c.destinoLat.toString())
            .putString("destinoLng", c.destinoLng.toString())
            .putString("raioDestinoKm", c.raioDestinoKm.toString())
            .apply()
    }

    fun salvarDestino(ctx: Context, nome: String, lat: Double, lng: Double) {
        sp(ctx).edit()
            .putString("destinoNome", nome)
            .putString("destinoLat", lat.toString())
            .putString("destinoLng", lng.toString())
            .putBoolean("destinoAtivo", true)
            .apply()
    }

    fun bairros(ctx: Context): Bairros {
        val p = sp(ctx)
        return Bairros(
            p.getStringSet("preferidos", emptySet())?.toSet() ?: emptySet(),
            p.getStringSet("evitar", emptySet())?.toSet() ?: emptySet()
        )
    }

    fun salvarBairros(ctx: Context, b: Bairros) {
        sp(ctx).edit()
            .putStringSet("preferidos", HashSet(b.preferidos))
            .putStringSet("evitar", HashSet(b.evitar))
            .apply()
    }

    /** Guarda o último texto lido com "R$", para diagnóstico. */
    fun salvarDiagnostico(ctx: Context, texto: String, resultado: String) {
        sp(ctx).edit()
            .putString("diag_texto", texto.take(4000))
            .putString("diag_resultado", resultado)
            .putLong("diag_hora", System.currentTimeMillis())
            .apply()
    }

    /** Guarda a última tela que parecia oferta (tinha R$ e km); a tela inicial não apaga. */
    fun salvarDiagnosticoOferta(ctx: Context, texto: String, resultado: String) {
        sp(ctx).edit()
            .putString("diag_of_texto", texto.take(4000))
            .putString("diag_of_resultado", resultado)
            .putLong("diag_of_hora", System.currentTimeMillis())
            .apply()
    }

    fun diagnosticoOferta(ctx: Context): Triple<String, String, Long> {
        val p = sp(ctx)
        return Triple(
            p.getString("diag_of_texto", "") ?: "",
            p.getString("diag_of_resultado", "") ?: "",
            p.getLong("diag_of_hora", 0L)
        )
    }

    fun diagnostico(ctx: Context): Triple<String, String, Long> {
        val p = sp(ctx)
        return Triple(
            p.getString("diag_texto", "") ?: "",
            p.getString("diag_resultado", "") ?: "",
            p.getLong("diag_hora", 0L)
        )
    }
}
