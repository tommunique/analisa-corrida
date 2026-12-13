package com.tom.analisacorrida

import java.text.Normalizer

/** Dados de Teresina usados para reconhecer bairros nas ofertas. */
object Teresina {

    const val CENTRO_LAT = -5.0892
    const val CENTRO_LNG = -42.8019

    // Caixa que cobre a área urbana, usada para limitar a busca de endereços
    const val SUL = -5.30
    const val OESTE = -42.95
    const val NORTE = -4.90
    const val LESTE = -42.65

    /** Bairros oficiais (lista dos Correios) + nomes populares mais usados. */
    val BAIRROS: List<String> = listOf(
        "Acarape", "Aeroporto", "Água Mineral", "Alto Alegre", "Angélica", "Angelim", "Angelim Sul",
        "Areias", "Aroeiras", "Árvores Verdes", "Beira Rio", "Bela Vista", "Bom Jesus", "Bom Princípio",
        "Brasilar", "Buenos Aires", "Cabral", "Campestre", "Catarina", "Centro", "Chapadinha",
        "Cidade Industrial", "Cidade Jardim", "Cidade Nova", "Colorado", "Comprida", "Cristo Rei", "Cuídos",
        "Distrito Industrial", "Embrapa", "Esplanada", "Extrema", "Fátima", "Frei Serafim", "Gurupi",
        "Horto", "Ilhotas", "Ininga", "Itaperu", "Itararé", "Jacinta Andrade", "Jóquei", "Livramento",
        "Lourival Parente", "Macaúba", "Mafrense", "Mafuá", "Marquês", "Matadouro", "Matinha",
        "Memorare", "Mocambinho", "Monte Castelo", "Morada do Sol", "Morada Nova", "Morro da Esperança",
        "Morros", "Noivos", "Nossa Senhora das Graças", "Nova Brasília", "Novo Horizonte", "Novo Uruguai",
        "Olarias", "Parque Alvorada", "Parque Brasil", "Parque Ideal", "Parque Jacinta", "Parque Juliana",
        "Parque Piauí", "Parque Poti", "Parque São João", "Parque Sul", "Pedra Miúda", "Pedra Mole",
        "Piçarra", "Piçarreira", "Pio XII", "Pirajá", "Planalto", "Porenquanto", "Portal da Alegria",
        "Porto do Centro", "Poti Velho", "Primavera", "Promorar", "Real Copagri", "Recanto das Palmeiras",
        "Redenção", "Redonda", "Renascença", "Saci", "Samapi", "Santa Cruz", "Santa Isabel", "Santa Lia",
        "Santa Luzia", "Santa Maria", "Santa Rosa", "Santana", "Santo Antônio", "São Cristóvão",
        "São João", "São Joaquim", "São Lourenço", "São Pedro", "São Raimundo", "São Sebastião",
        "Satélite", "Socopo", "Tabajaras", "Tabuleta", "Tancredo Neves", "Todos os Santos", "Três Andares",
        "Triunfo", "Uruguai", "Vale do Gavião", "Vale Quem Tem", "Verde Lar", "Verdecap", "Vermelha",
        "Vila Operária", "Vila São Francisco", "Zoobotânico",
        // nomes populares
        "Dirceu Arcoverde", "Dirceu", "Porto Alegre", "Jockey", "Santa Maria da Codipi"
    ).distinct().sorted()

    /** Nome popular -> bairro a que se refere, para as listas de preferidos/evitar. */
    private val APELIDOS = mapOf(
        "Dirceu" to "Dirceu Arcoverde",
        "Jockey" to "Jóquei",
        "Santa Maria da Codipi" to "Santa Maria"
    )

    fun canonico(nome: String): String = APELIDOS[nome] ?: nome

    fun normalizar(s: String): String =
        Normalizer.normalize(s, Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
            .lowercase()
            .replace(Regex("[^a-z0-9]+"), " ")
            .trim()

    // Do nome mais longo para o mais curto, para "Angelim Sul" ganhar de "Angelim"
    private val busca: List<Pair<String, Regex>> = BAIRROS
        .sortedByDescending { it.length }
        .map { b -> b to Regex("(^| )" + Regex.escape(normalizar(b)) + "( |$)") }

    /** Bairro citado num texto, ou null. */
    fun bairroEm(texto: String): String? {
        val n = " " + normalizar(texto) + " "
        if (n.isBlank()) return null
        for ((nome, re) in busca) {
            if (re.containsMatchIn(n)) return canonico(nome)
        }
        return null
    }
}
