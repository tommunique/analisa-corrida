package com.tom.analisacorrida

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.LocationManager
import java.util.Locale
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** Localização de endereços (Geocoder do próprio Android) e distâncias. */
object Geo {

    private val cache = HashMap<String, Pair<Double, Double>?>()

    fun distanciaKm(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val r = 6371.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLng = Math.toRadians(lng2 - lng1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLng / 2) * sin(dLng / 2)
        return 2 * r * asin(sqrt(a))
    }

    /** Endereço -> (lat, lng) dentro de Teresina. Bloqueia: chame fora da thread principal. */
    @Suppress("DEPRECATION")
    fun localizar(ctx: Context, texto: String, bairro: String? = null): Pair<Double, Double>? {
        val consulta = buildString {
            append(texto.substringBefore(" - CEP").trim())
            if (bairro != null && !Teresina.normalizar(texto).contains(Teresina.normalizar(bairro))) {
                append(", ").append(bairro)
            }
            if (!Teresina.normalizar(texto).contains("teresina")) append(", Teresina - PI")
        }
        synchronized(cache) { if (cache.containsKey(consulta)) return cache[consulta] }
        if (!Geocoder.isPresent()) return null
        val r = try {
            Geocoder(ctx, Locale("pt", "BR"))
                .getFromLocationName(consulta, 1, Teresina.SUL, Teresina.OESTE, Teresina.NORTE, Teresina.LESTE)
                ?.firstOrNull()?.let { it.latitude to it.longitude }
        } catch (_: Exception) { null }
        // Sem achar a rua, tenta só o bairro
        val final = r ?: if (bairro != null && texto != bairro) localizar(ctx, bairro, null) else null
        synchronized(cache) { cache[consulta] = final }
        return final
    }

    fun temPermissao(ctx: Context): Boolean =
        ctx.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ctx.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    /** Última posição conhecida do celular, sem ligar o GPS. */
    fun posicaoAtual(ctx: Context): Pair<Double, Double>? {
        if (!temPermissao(ctx)) return null
        val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        return try {
            lm.getProviders(true)
                .mapNotNull { p -> try { lm.getLastKnownLocation(p) } catch (_: SecurityException) { null } }
                .maxByOrNull { it.time }
                ?.let { it.latitude to it.longitude }
        } catch (_: Exception) { null }
    }
}
