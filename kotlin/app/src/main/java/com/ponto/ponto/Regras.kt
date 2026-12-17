package com.ponto.ponto

import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalDate
import kotlin.random.Random

val DIAS = listOf("Segunda", "Terça", "Quarta", "Quinta", "Sexta", "Sábado", "Domingo")
val DIAS_CURTOS = listOf("Seg", "Ter", "Qua", "Qui", "Sex", "Sáb", "Dom")

fun nomeDoDia(dia: LocalDate): String = DIAS[dia.dayOfWeek.value - 1]

fun nomeCurto(dia: DayOfWeek): String = DIAS_CURTOS[dia.value - 1]

/** {SEG, TER, QUA, QUI} -> "Seg a Qui"; {SEG, QUI, SEX} -> "Seg, Qui e Sex"; {} -> "Nenhum dia" */
fun descreverDias(dias: Set<DayOfWeek>): String {
    val ordenados = dias.map { it.value }.sorted()
    val trechos = mutableListOf<String>()
    var i = 0
    while (i < ordenados.size) {
        var j = i
        while (j + 1 < ordenados.size && ordenados[j + 1] == ordenados[j] + 1) j++
        val de = DIAS_CURTOS[ordenados[i] - 1]
        val ate = DIAS_CURTOS[ordenados[j] - 1]
        when (j - i) {
            0 -> trechos += de
            1 -> trechos += listOf(de, ate)
            else -> trechos += "$de a $ate"
        }
        i = j + 1
    }
    return when (trechos.size) {
        0 -> "Nenhum dia"
        1 -> trechos[0]
        else -> trechos.dropLast(1).joinToString(", ") + " e " + trechos.last()
    }
}

private fun doisDigitos(n: Int) = n.toString().padStart(2, '0')

/** 425 -> "07:05" */
fun hhmm(minutos: Int): String = "${doisDigitos(minutos / 60)}:${doisDigitos(minutos % 60)}"

/** 531 -> "8h51" */
fun duracao(minutos: Int): String = "${minutos / 60}h${doisDigitos(minutos % 60)}"

/** 540 -> "9h", 510 -> "8h30" */
fun horas(minutos: Int): String = if (minutos % 60 == 0) "${minutos / 60}h" else duracao(minutos)

/** Converte "7:05", "07:05" ou "0705" em minutos desde 00:00; null se for inválido. */
fun lerHhmm(texto: String): Int? {
    val t = texto.trim()
    val (h, m) = when {
        ":" in t -> t.substringBefore(":") to t.substringAfter(":")
        t.length in 3..4 && t.all(Char::isDigit) -> t.dropLast(2) to t.takeLast(2)
        else -> return null
    }
    if (h.length !in 1..2 || !h.all(Char::isDigit) || m.length != 2 || !m.all(Char::isDigit)) return null
    val hora = h.toInt()
    val minuto = m.toInt()
    if (hora > 23 || minuto > 59) return null
    return hora * 60 + minuto
}

enum class Tipo { HORA, MINUTOS }

/** Um campo numérico da tela de configurações. */
interface CampoDef {
    val rotulo: String
    val tipo: Tipo
}

/** Campos que valem para todos os dias. [chave] é o nome salvo em JSON. */
enum class Campo(
    val chave: String,
    override val rotulo: String,
    override val tipo: Tipo,
    val ler: (Config) -> Int,
    val gravar: (Config, Int) -> Config,
) : CampoDef {
    ENTRADA_MIN("entrada_min", "Mais cedo", Tipo.HORA, { it.entradaMin }, { c, v -> c.copy(entradaMin = v) }),
    ENTRADA_MAX("entrada_max", "Mais tarde", Tipo.HORA, { it.entradaMax }, { c, v -> c.copy(entradaMax = v) }),
    SAIDA_ALMOCO_MIN("saida_almoco_min", "Saída a partir de", Tipo.HORA, { it.saidaAlmocoMin }, { c, v -> c.copy(saidaAlmocoMin = v) }),
    SAIDA_ALMOCO_MAX("saida_almoco_max", "Saída até", Tipo.HORA, { it.saidaAlmocoMax }, { c, v -> c.copy(saidaAlmocoMax = v) }),
    ALMOCO_MIN("almoco_min", "Duração mínima", Tipo.MINUTOS, { it.almocoMin }, { c, v -> c.copy(almocoMin = v) }),
    ALMOCO_MAX("almoco_max", "Duração máxima", Tipo.MINUTOS, { it.almocoMax }, { c, v -> c.copy(almocoMax = v) }),
    RETORNO_MIN("retorno_min", "Retorno a partir de", Tipo.HORA, { it.retornoMin }, { c, v -> c.copy(retornoMin = v) }),
    VARIACAO("variacao", "Variação (±)", Tipo.MINUTOS, { it.variacao }, { c, v -> c.copy(variacao = v) }),
}

/** Campos de cada escala. [chave] é o nome salvo em JSON. */
enum class CampoEscala(
    val chave: String,
    override val rotulo: String,
    override val tipo: Tipo,
    val ler: (Escala) -> Int,
    val gravar: (Escala, Int) -> Escala,
) : CampoDef {
    JORNADA("jornada", "Jornada", Tipo.HORA, { it.jornada }, { e, v -> e.copy(jornada = v) }),
    SAIDA_MIN("saida_min", "Saída mínima", Tipo.HORA, { it.saidaMin }, { e, v -> e.copy(saidaMin = v) }),
    SAIDA_MAX("saida_max", "Saída máxima", Tipo.HORA, { it.saidaMax }, { e, v -> e.copy(saidaMax = v) }),
}

/** Jornada e faixa de saída de um grupo de dias da semana. Horários e durações em minutos. */
data class Escala(
    val dias: Set<DayOfWeek>,
    val jornada: Int,
    val saidaMin: Int,
    val saidaMax: Int,
) {
    val saida: IntRange get() = saidaMin..saidaMax

    fun validar(retornoMin: Int): Map<CampoEscala, String> {
        val erros = linkedMapOf<CampoEscala, String>()
        if (jornada !in 60..16 * 60) erros[CampoEscala.JORNADA] = "Entre 01:00 e 16:00"
        if (saidaMin <= retornoMin) erros[CampoEscala.SAIDA_MIN] = "Precisa ser depois do retorno"
        if (saidaMax <= saidaMin) erros[CampoEscala.SAIDA_MAX] = "Precisa ser depois da mínima"
        return erros
    }

    fun paraJson(): JSONObject {
        val json = JSONObject().put("dias", JSONArray(dias.map { it.value }.sorted()))
        CampoEscala.entries.forEach { json.put(it.chave, it.ler(this)) }
        return json
    }

    companion object {
        /** null se o JSON não for uma escala completa. */
        fun deJson(json: JSONObject): Escala? {
            val lista = json.optJSONArray("dias") ?: return null
            val dias = (0 until lista.length()).map { i ->
                val n = lista.opt(i) as? Int ?: return null
                if (n !in 1..7) return null
                DayOfWeek.of(n)
            }.toSet()
            var escala = Escala(dias, 0, 0, 0)
            for (campo in CampoEscala.entries) {
                val valor = json.opt(campo.chave) as? Int ?: return null
                escala = campo.gravar(escala, valor)
            }
            return escala
        }
    }
}

private val SEG_A_QUI = setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY)

val ESCALAS_PADRAO = listOf(
    // 16:55 é o mínimo do RH
    Escala(SEG_A_QUI, jornada = 9 * 60, saidaMin = 16 * 60 + 55, saidaMax = 17 * 60 + 10),
    Escala(setOf(DayOfWeek.FRIDAY), jornada = 8 * 60, saidaMin = 15 * 60 + 55, saidaMax = 16 * 60 + 10),
)

/** Resultado de [Config.validar]; [escalas] e [dias] seguem a ordem de [Config.escalas]. */
data class Erros(
    val campos: Map<Campo, String>,
    val escalas: List<Map<CampoEscala, String>>,
    val dias: List<String?>,
    val geral: String?,
) {
    val ok: Boolean get() = campos.isEmpty() && escalas.all { it.isEmpty() } && dias.all { it == null } && geral == null
}

/** Regras de geração. Horários e durações em minutos. */
data class Config(
    val entradaMin: Int = 6 * 60 + 55, // 06:55 (tolerância antecipada de 5 min)
    val entradaMax: Int = 7 * 60 + 15, // 07:15 (tolerância de 15 min da CCT)
    val saidaAlmocoMin: Int = 11 * 60 + 55, // 11:55 (mínimo do RH)
    val saidaAlmocoMax: Int = 12 * 60 + 10, // 12:10
    val almocoMin: Int = 60, // 1h00
    val almocoMax: Int = 70, // 1h10
    val retornoMin: Int = 12 * 60 + 55, // 12:55 (mínimo do RH)
    val variacao: Int = 10, // ±10 min na jornada
    val escalas: List<Escala> = ESCALAS_PADRAO,
) {
    /** Escala do dia; null quando o dia é de folga (não está em nenhuma escala). */
    fun escala(dia: LocalDate): Escala? = escalas.firstOrNull { dia.dayOfWeek in it.dias }

    /** Dias da semana que não estão em nenhuma escala. */
    fun folgas(): Set<DayOfWeek> = DayOfWeek.entries.toSet() - escalas.flatMap { it.dias }.toSet()

    fun validar(): Erros {
        val erros = linkedMapOf<Campo, String>()
        if (entradaMax < entradaMin) erros[Campo.ENTRADA_MAX] = "Antes do horário mais cedo"
        if (saidaAlmocoMax < saidaAlmocoMin) erros[Campo.SAIDA_ALMOCO_MAX] = "Antes da saída mínima"
        if (saidaAlmocoMin <= entradaMax) erros[Campo.SAIDA_ALMOCO_MIN] = "Precisa ser depois da entrada"
        if (almocoMin !in 0..240) erros[Campo.ALMOCO_MIN] = "Entre 0 e 240 min"
        if (almocoMax !in 0..240) {
            erros[Campo.ALMOCO_MAX] = "Entre 0 e 240 min"
        } else if (almocoMax < almocoMin) {
            erros[Campo.ALMOCO_MAX] = "Menor que a mínima"
        }
        if (variacao !in 0..60) erros[Campo.VARIACAO] = "Entre 0 e 60 min"

        val usados = mutableSetOf<DayOfWeek>()
        val dias = escalas.map { escala ->
            when {
                escala.dias.isEmpty() -> "Escolha pelo menos um dia"
                escala.dias.any { it in usados } -> "Dia repetido em outra escala"
                else -> null
            }.also { usados += escala.dias }
        }
        return Erros(
            campos = erros,
            escalas = escalas.map { it.validar(retornoMin) },
            dias = dias,
            geral = if (escalas.isEmpty()) "Crie pelo menos uma escala" else null,
        )
    }

    /** Campos gerais no mesmo formato da versão em Python, mais a lista "escalas". */
    fun paraJson(): String {
        val json = JSONObject()
        Campo.entries.forEach { json.put(it.chave, it.ler(this)) }
        json.put("escalas", JSONArray(escalas.map { it.paraJson() }))
        return json.toString()
    }

    companion object {
        val PADRAO = Config()

        /** Lê a configuração salva; campos ausentes ou inválidos voltam ao padrão. */
        fun deJson(texto: String?): Config {
            if (texto.isNullOrBlank()) return PADRAO
            val json = try {
                JSONObject(texto)
            } catch (e: Exception) {
                return PADRAO
            }
            var cfg = PADRAO
            for (campo in Campo.entries) {
                val valor = json.opt(campo.chave)
                if (valor is Int) cfg = campo.gravar(cfg, valor)
            }
            val escalas = when (val lista = json.opt("escalas")) {
                null -> escalasDoFormatoAntigo(json)
                is JSONArray -> (0 until lista.length()).map { i ->
                    lista.optJSONObject(i)?.let(Escala::deJson) ?: return PADRAO
                }
                else -> return PADRAO
            }
            cfg = cfg.copy(escalas = escalas)
            return if (cfg.validar().ok) cfg else PADRAO
        }

        /** Até a 2.1.0 havia só "segunda a quinta" e "sexta", com chaves soltas. */
        private fun escalasDoFormatoAntigo(json: JSONObject): List<Escala> {
            fun valor(chave: String, padrao: Int) = json.opt(chave) as? Int ?: padrao
            val (semana, sexta) = ESCALAS_PADRAO
            return listOf(
                Escala(
                    semana.dias,
                    valor("jornada_semana", semana.jornada),
                    valor("saida_min_semana", semana.saidaMin),
                    valor("saida_max_semana", semana.saidaMax),
                ),
                Escala(
                    sexta.dias,
                    valor("jornada_sexta", sexta.jornada),
                    valor("saida_min_sexta", sexta.saidaMin),
                    valor("saida_max_sexta", sexta.saidaMax),
                ),
            )
        }
    }
}

data class Horario(val entrada: Int, val saidaAlmoco: Int, val retorno: Int, val saida: Int) {
    val trabalhado: Int get() = (saidaAlmoco - entrada) + (saida - retorno)

    fun lista(): List<Int> = listOf(entrada, saidaAlmoco, retorno, saida)
}

/** Sorteia entre minimo e maximo, nunca abaixo do piso (o piso vence o máximo). */
fun sortear(minimo: Int, maximo: Int, piso: Int? = null, random: Random = Random.Default): Int {
    val de = if (piso != null) maxOf(minimo, piso) else minimo
    return random.nextInt(de, maxOf(de, maximo) + 1)
}

/** Horário do dia pela escala dele; null quando o dia é de folga. */
fun gerarHorario(dia: LocalDate, cfg: Config = Config.PADRAO, random: Random = Random.Default): Horario? =
    cfg.escala(dia)?.let { gerarHorario(it, cfg, random) }

fun gerarHorario(escala: Escala, cfg: Config, random: Random = Random.Default): Horario {
    val entrada = sortear(cfg.entradaMin, cfg.entradaMax, random = random)
    val saidaAlmoco = sortear(cfg.saidaAlmocoMin, cfg.saidaAlmocoMax, random = random)
    val almoco = sortear(cfg.almocoMin, cfg.almocoMax, piso = cfg.retornoMin - saidaAlmoco, random = random)
    val retorno = saidaAlmoco + almoco
    // Jornada = manhã + tarde (sem o almoço)
    val manha = saidaAlmoco - entrada
    val base = escala.jornada
    // Jornadas que deixam a saída dentro da faixa mínima-máxima da escala.
    // A faixa da saída vence a jornada: se a jornada levaria a saída para fora dela,
    // a saída fica no limite e a jornada do dia aumenta ou diminui um pouco.
    val permitida = escala.saida.let { (it.first - retorno + manha)..(it.last - retorno + manha) }
    val jornada = random.nextInt(
        (base - cfg.variacao).coerceIn(permitida),
        (base + cfg.variacao).coerceIn(permitida) + 1,
    )
    return Horario(entrada, saidaAlmoco, retorno, retorno + jornada - manha)
}
