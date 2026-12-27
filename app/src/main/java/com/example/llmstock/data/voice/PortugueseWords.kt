package com.example.llmstock.data.voice

internal val PortugueseWords = SpokenWords(
    numbers = mapOf(
        "um" to 1, "uma" to 1, "dois" to 2, "duas" to 2, "tres" to 3, "quatro" to 4, "cinco" to 5,
        "seis" to 6, "sete" to 7, "oito" to 8, "nove" to 9, "dez" to 10, "onze" to 11, "doze" to 12,
        "treze" to 13, "catorze" to 14, "quatorze" to 14, "quinze" to 15, "dezasseis" to 16,
        "dezesseis" to 16, "dezassete" to 17, "dezessete" to 17, "dezoito" to 18, "dezanove" to 19,
        "dezenove" to 19
    ),
    tens = mapOf("vinte" to 20, "trinta" to 30, "quarenta" to 40, "cinquenta" to 50, "sessenta" to 60),
    tensJoiner = "e",
    dozen = setOf("duzia", "duzias"),
    half = setOf("meia"),
    separators = setOf("e", "mais", "depois"),
    leading = setOf("eu", "comprei", "compramos", "tenho", "o", "a", "os", "as", "tambem", "adiciona"),
    ignored = setOf("que", "hum"),
    containers = setOf(
        "pacote", "pacotes", "saco", "sacos", "caixa", "caixas", "garrafa", "garrafas", "lata", "latas",
        "frasco", "frascos", "embalagem", "embalagens", "molho", "molhos"
    ),
    of = setOf("de", "do", "da", "dos", "das"),
    measures = setOf("l", "litro", "litros", "ml", "kg", "quilo", "quilos", "g", "grama", "gramas", "por", "%"),
    expiry = phrases(
        "expira", "expiram", "validade", "vence", "vencem", "caduca", "caducam", "valido ate", "valida ate",
        "validos ate", "validas ate", "consumir ate", "consumir antes de"
    ),
    lasting = phrases(
        "dura", "duram", "bom por", "boa por", "bons por", "boas por", "bom durante", "boa durante",
        "bons durante", "boas durante", "bom ate", "boa ate", "bons ate", "boas ate"
    ),
    dateFillers = setOf(
        "e", "em", "no", "na", "a", "ao", "o", "dia", "de", "ate", "durante", "por", "daqui", "dentro",
        "proximo", "proxima", "para", "cerca"
    ),
    relativeDays = mapOf(listOf("depois", "de", "amanha") to 2, listOf("amanha") to 1, listOf("hoje") to 0),
    weekdays = listOf("segunda", "terca", "quarta", "quinta", "sexta", "sabado", "domingo"),
    months = listOf(
        "janeiro", "fevereiro", "marco", "abril", "maio", "junho", "julho", "agosto", "setembro",
        "outubro", "novembro", "dezembro"
    ),
    days = setOf("dia", "dias"),
    weeks = setOf("semana", "semanas"),
    monthUnits = setOf("mes", "meses"),
    years = setOf("ano", "anos")
)
