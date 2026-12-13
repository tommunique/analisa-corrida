package com.tom.analisacorrida

import android.content.Context

object Prefs {
    private const val NOME = "analisa_corrida"

    fun config(ctx: Context): Config {
        val p = ctx.getSharedPreferences(NOME, Context.MODE_PRIVATE)
        val d = Config()
        return Config(
            kmPorLitro = p.getFloat("kmPorLitro", d.kmPorLitro.toFloat()).toDouble(),
            precoCombustivel = p.getFloat("precoCombustivel", d.precoCombustivel.toFloat()).toDouble(),
            minRsKm = p.getFloat("minRsKm", d.minRsKm.toFloat()).toDouble(),
            minRsHora = p.getFloat("minRsHora", d.minRsHora.toFloat()).toDouble(),
            minLucro = p.getFloat("minLucro", d.minLucro.toFloat()).toDouble(),
            maxBuscaKm = p.getFloat("maxBuscaKm", d.maxBuscaKm.toFloat()).toDouble()
        )
    }

    fun salvar(ctx: Context, c: Config) {
        ctx.getSharedPreferences(NOME, Context.MODE_PRIVATE).edit()
            .putFloat("kmPorLitro", c.kmPorLitro.toFloat())
            .putFloat("precoCombustivel", c.precoCombustivel.toFloat())
            .putFloat("minRsKm", c.minRsKm.toFloat())
            .putFloat("minRsHora", c.minRsHora.toFloat())
            .putFloat("minLucro", c.minLucro.toFloat())
            .putFloat("maxBuscaKm", c.maxBuscaKm.toFloat())
            .apply()
    }

    /** Guarda o último texto lido com "R$", para diagnóstico. */
    fun salvarDiagnostico(ctx: Context, texto: String, resultado: String) {
        ctx.getSharedPreferences(NOME, Context.MODE_PRIVATE).edit()
            .putString("diag_texto", texto.take(4000))
            .putString("diag_resultado", resultado)
            .putLong("diag_hora", System.currentTimeMillis())
            .apply()
    }

    fun diagnostico(ctx: Context): Triple<String, String, Long> {
        val p = ctx.getSharedPreferences(NOME, Context.MODE_PRIVATE)
        return Triple(
            p.getString("diag_texto", "") ?: "",
            p.getString("diag_resultado", "") ?: "",
            p.getLong("diag_hora", 0L)
        )
    }
}
