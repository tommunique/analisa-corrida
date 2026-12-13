package com.tom.analisacorrida

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Registro das ofertas analisadas, guardado só no celular. */
object Historico {

    private const val ARQUIVO = "historico.csv"
    const val CABECALHO = "data_hora;app;valor;km_total;min_total;rs_km;rs_hora;lucro;bairro_embarque;bairro_destino;veredito"

    data class Linha(
        val hora: Long, val app: String, val valor: Double, val km: Double, val min: Double,
        val rsKm: Double, val rsHora: Double, val lucro: Double,
        val origem: String, val destino: String, val veredito: String
    )

    private fun arquivo(ctx: Context) = File(ctx.filesDir, ARQUIVO)

    private fun limpar(s: String?) = (s ?: "").replace(";", ",").replace("\n", " ")

    fun registrar(ctx: Context, app: String, a: Avaliacao) {
        val o = a.oferta
        val linha = listOf(
            System.currentTimeMillis().toString(), app,
            o.valor.toString(), o.kmTotal.toString(), o.minTotal.toString(),
            a.rsKm.toString(), a.rsHora.toString(), a.lucro.toString(),
            limpar(o.origemBairro), limpar(o.destinoBairro), a.veredito
        ).joinToString(";")
        try { arquivo(ctx).appendText(linha + "\n") } catch (_: Exception) { }
    }

    fun ler(ctx: Context): List<Linha> {
        val f = arquivo(ctx)
        if (!f.exists()) return emptyList()
        return f.readLines().mapNotNull { l ->
            val p = l.split(";")
            if (p.size < 11) return@mapNotNull null
            try {
                Linha(p[0].toLong(), p[1], p[2].toDouble(), p[3].toDouble(), p[4].toDouble(),
                    p[5].toDouble(), p[6].toDouble(), p[7].toDouble(), p[8], p[9], p[10])
            } catch (_: Exception) { null }
        }
    }

    fun apagar(ctx: Context) { arquivo(ctx).delete() }

    /** CSV legível (data em texto) para compartilhar. */
    fun csv(ctx: Context): String {
        val fmt = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale("pt", "BR"))
        return CABECALHO + "\n" + ler(ctx).joinToString("\n") { l ->
            listOf(fmt.format(Date(l.hora)), l.app,
                Analisador.num(l.valor, 2), Analisador.num(l.km, 1), Analisador.num(l.min, 0),
                Analisador.num(l.rsKm, 2), Analisador.num(l.rsHora, 2), Analisador.num(l.lucro, 2),
                l.origem, l.destino, l.veredito).joinToString(";")
        }
    }

    private fun inicioDoDia(): Long = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    /** Resumo em texto: hoje e bairros de destino que mais pagam por km. */
    fun resumo(ctx: Context): String {
        val todas = ler(ctx)
        if (todas.isEmpty()) return "Nenhuma oferta registrada ainda."
        val hoje = todas.filter { it.hora >= inicioDoDia() }
        val sb = StringBuilder()
        sb.append("Hoje: ${hoje.size} ofertas")
        if (hoje.isNotEmpty()) {
            sb.append(" · média ${Analisador.brl(hoje.map { it.rsKm }.average())}/km")
            sb.append(" · ${hoje.count { it.veredito == "VALE A PENA" }} valeram a pena")
        }
        sb.append("\nTotal: ${todas.size} ofertas · média ${Analisador.brl(todas.map { it.rsKm }.average())}/km")

        val porBairro = todas.filter { it.destino.isNotBlank() }.groupBy { it.destino }
            .filter { it.value.size >= 2 }
            .map { (b, ls) -> Triple(b, ls.map { it.rsKm }.average(), ls.size) }
            .sortedByDescending { it.second }
        if (porBairro.isNotEmpty()) {
            sb.append("\n\nDestinos que mais pagam por km:")
            porBairro.take(5).forEach { (b, m, n) -> sb.append("\n  $b — ${Analisador.brl(m)}/km ($n)") }
            if (porBairro.size > 5) {
                sb.append("\n\nDestinos que menos pagam por km:")
                porBairro.takeLast(3).reversed().forEach { (b, m, n) -> sb.append("\n  $b — ${Analisador.brl(m)}/km ($n)") }
            }
        }

        val porHora = todas.groupBy { Calendar.getInstance().apply { timeInMillis = it.hora }.get(Calendar.HOUR_OF_DAY) }
            .filter { it.value.size >= 3 }
            .map { (h, ls) -> h to ls.map { it.rsKm }.average() }
            .sortedByDescending { it.second }
        if (porHora.isNotEmpty()) {
            sb.append("\n\nMelhores horários (R$/km):")
            porHora.take(3).forEach { (h, m) -> sb.append("\n  ${h}h–${h + 1}h — ${Analisador.brl(m)}/km") }
        }
        return sb.toString()
    }
}
