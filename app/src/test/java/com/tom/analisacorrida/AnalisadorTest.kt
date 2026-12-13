package com.tom.analisacorrida

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AnalisadorTest {

    private val ofertaTeresina = listOf(
        "UberX", "R$ 15,40", "4,95 ★",
        "4 min (1,6 km) de distância", "Rua Areolino de Paiva, 1200 - Ininga",
        "Viagem de 18 min (9,2 km)", "Av. Barão de Gurguéia, 3000 - Vermelha, Teresina - PI"
    )

    @Test
    fun ofertaPadrao() {
        val o = Analisador.lerOferta(ofertaTeresina)
        assertNotNull(o); o!!
        assertEquals(15.40, o.valor, 0.001)
        assertEquals(4.0, o.buscaMin, 0.001)
        assertEquals(1.6, o.buscaKm, 0.001)
        assertEquals(18.0, o.viagemMin, 0.001)
        assertEquals(9.2, o.viagemKm, 0.001)
    }

    @Test
    fun bairrosDaOferta() {
        val o = Analisador.lerOferta(ofertaTeresina)!!
        assertEquals("Ininga", o.origemBairro)
        assertEquals("Vermelha", o.destinoBairro)
        assertTrue(o.destinoTexto!!.startsWith("Av. Barão de Gurguéia"))
    }

    @Test
    fun reconheceBairros() {
        assertEquals("Angelim Sul", Teresina.bairroEm("Rua 10, Angelim Sul"))
        assertEquals("Porto do Centro", Teresina.bairroEm("Quadra 5 - Porto do Centro"))
        assertEquals("Dirceu Arcoverde", Teresina.bairroEm("Av. Joaquim Nelson, Dirceu"))
        assertEquals("Jóquei", Teresina.bairroEm("Rua Jockey Club - JOQUEI"))
        assertEquals("Piçarra", Teresina.bairroEm("piçarra"))
        assertNull(Teresina.bairroEm("UberX"))
    }

    @Test
    fun bairroEvitadoDeixaVermelho() {
        val o = Analisador.lerOferta(ofertaTeresina)!!
        val a = Analisador.avaliar(o, Config(minRsKm = 0.5, minRsHora = 1.0, minLucro = 0.0), Bairros(evitar = setOf("Vermelha")))
        assertEquals(2, a.nivel)
        assertEquals(1, a.alertas.size)
    }

    @Test
    fun preferidoPerdoaUmCriterio() {
        val o = Analisador.lerOferta(ofertaTeresina)!!
        val c = Config(minRsKm = 5.0, minRsHora = 1.0, minLucro = 0.0, maxBuscaKm = 10.0)
        assertEquals(1, Analisador.avaliar(o, c).nivel)
        assertEquals(0, Analisador.avaliar(o, c, Bairros(preferidos = setOf("Vermelha"))).nivel)
    }

    @Test
    fun meuDestino() {
        val o = Analisador.lerOferta(ofertaTeresina)!!
        val c = Config(destinoAtivo = true, destinoLat = -5.1, destinoLng = -42.8, raioDestinoKm = 3.0)
        val perto = Analisador.avaliar(o, c, Bairros(), InfoDestino(1.5, 4.0))
        assertTrue(perto.criterios.last().ok)
        val longe = Analisador.avaliar(o, c, Bairros(), InfoDestino(8.0, -2.0))
        assertFalse(longe.criterios.last().ok)
    }

    @Test
    fun metrosEHoras() {
        val o = Analisador.lerOferta(listOf("R$ 62,10", "3 min (800 m)", "1 h 5 min (45,3 km)"))!!
        assertEquals(0.8, o.buscaKm, 0.001)
        assertEquals(65.0, o.viagemMin, 0.001)
        assertEquals(45.3, o.viagemKm, 0.001)
    }

    @Test
    fun ignoraAdicional() {
        val o = Analisador.lerOferta(listOf("+R$ 2,00 incluído", "R$ 11,90", "5 min (2 km)", "10 min (4,1 km)"))!!
        assertEquals(11.90, o.valor, 0.001)
    }

    @Test
    fun formatoSemParenteses() {
        val o = Analisador.lerOferta(listOf("R$ 9,80", "6 min · 2,3 km", "12 min · 5,0 km"))!!
        assertEquals(2.3, o.buscaKm, 0.001)
        assertEquals(5.0, o.viagemKm, 0.001)
    }

    @Test
    fun semOferta() {
        assertNull(Analisador.lerOferta(listOf("Você está online", "Procurando viagens")))
        assertNull(Analisador.lerOferta(listOf("Ganhos de hoje R$ 120,00")))
    }

    @Test
    fun avaliacao() {
        val o = Oferta(15.40, 4.0, 1.6, 18.0, 9.2, true)
        val a = Analisador.avaliar(o, Config(kmPorLitro = 10.0, precoCombustivel = 6.0))
        // 10,8 km total; 22 min
        assertEquals(15.40 / 10.8, a.rsKm, 0.001)
        assertEquals(15.40 / (22.0 / 60.0), a.rsHora, 0.001)
        assertEquals(10.8 / 10.0 * 6.0, a.custoCombustivel, 0.001)
        assertEquals(4, a.criterios.size)
        assertTrue(a.nivel in 0..2)
    }
}
