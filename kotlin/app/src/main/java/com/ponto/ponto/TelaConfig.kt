package com.ponto.ponto

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.outlined.WorkOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.DayOfWeek

private class Secao(val titulo: String, val icone: ImageVector, val campos: List<Campo>)

private val SECOES = listOf(
    Secao("Entrada", Icons.AutoMirrored.Filled.Login, listOf(Campo.ENTRADA_MIN, Campo.ENTRADA_MAX)),
    Secao(
        "Almoço",
        Icons.Filled.Restaurant,
        listOf(Campo.SAIDA_ALMOCO_MIN, Campo.SAIDA_ALMOCO_MAX, Campo.ALMOCO_MIN, Campo.ALMOCO_MAX, Campo.RETORNO_MIN),
    ),
    Secao("Jornada", Icons.Outlined.WorkOutline, listOf(Campo.VARIACAO)),
)

/** Jornada sozinha numa linha; saída mínima e máxima lado a lado. */
private val LINHAS_ESCALA = listOf(listOf(CampoEscala.JORNADA), listOf(CampoEscala.SAIDA_MIN, CampoEscala.SAIDA_MAX))

/**
 * O teclado numérico do Android não tem ":", então o campo guarda só os
 * dígitos ("0705") e mostra "07:05".
 */
private object HoraTransformation : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val digitos = text.text
        val comDoisPontos = digitos.length > 2
        val exibido = if (comDoisPontos) digitos.take(2) + ":" + digitos.drop(2) else digitos
        val mapa = object : OffsetMapping {
            override fun originalToTransformed(offset: Int) = if (comDoisPontos && offset > 2) offset + 1 else offset
            override fun transformedToOriginal(offset: Int) = if (comDoisPontos && offset > 2) offset - 1 else offset
        }
        return TransformedText(AnnotatedString(exibido), mapa)
    }
}

private fun textoDoCampo(campo: CampoDef, valor: Int): String =
    if (campo.tipo == Tipo.HORA) hhmm(valor).replace(":", "") else valor.toString()

private fun lerCampo(campo: CampoDef, texto: String): Int? =
    if (campo.tipo == Tipo.HORA) lerHhmm(texto) else texto.toIntOrNull()

private fun erroDeFormato(campo: CampoDef) = if (campo.tipo == Tipo.HORA) "Use HH:MM" else "Número inválido"

/** Estado de um cartão de escala enquanto o usuário edita. */
private class EscalaForm(escala: Escala) {
    var dias by mutableStateOf(escala.dias)
    val textos = mutableStateMapOf<CampoEscala, String>().apply {
        CampoEscala.entries.forEach { put(it, textoDoCampo(it, it.ler(escala))) }
    }
    val erros = mutableStateMapOf<CampoEscala, String>()
    var erroDias by mutableStateOf<String?>(null)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TelaConfig(
    cfg: Config,
    snackbar: SnackbarHostState,
    onSalvar: (Config) -> Unit,
    onRestaurar: () -> Unit,
    onErro: () -> Unit,
    onVoltar: () -> Unit,
) {
    val textos = remember {
        mutableStateMapOf<Campo, String>().apply { Campo.entries.forEach { put(it, textoDoCampo(it, it.ler(cfg))) } }
    }
    val erros = remember { mutableStateMapOf<Campo, String>() }
    val escalas = remember { mutableStateListOf<EscalaForm>().apply { cfg.escalas.forEach { add(EscalaForm(it)) } } }
    var confirmarRestauracao by remember { mutableStateOf(false) }

    fun lerFormulario(): Config? {
        erros.clear()
        escalas.forEach { it.erros.clear(); it.erroDias = null }
        var novo = cfg
        for (campo in Campo.entries) {
            val valor = lerCampo(campo, textos[campo].orEmpty())
            if (valor == null) erros[campo] = erroDeFormato(campo) else novo = campo.gravar(novo, valor)
        }
        val novasEscalas = escalas.map { form ->
            var escala = Escala(form.dias, 0, 0, 0)
            for (campo in CampoEscala.entries) {
                val valor = lerCampo(campo, form.textos[campo].orEmpty())
                if (valor == null) form.erros[campo] = erroDeFormato(campo) else escala = campo.gravar(escala, valor)
            }
            escala
        }
        if (erros.isNotEmpty() || escalas.any { it.erros.isNotEmpty() }) return null
        novo = novo.copy(escalas = novasEscalas)
        val resultado = novo.validar()
        erros.putAll(resultado.campos)
        escalas.forEachIndexed { i, form ->
            form.erros.putAll(resultado.escalas[i])
            form.erroDias = resultado.dias[i]
        }
        return if (resultado.ok) novo else null
    }

    /** Marca ou desmarca o dia; se ele estava em outra escala, passa para esta. */
    fun alternarDia(form: EscalaForm, dia: DayOfWeek) {
        if (dia in form.dias) {
            form.dias -= dia
        } else {
            escalas.filter { it !== form && dia in it.dias }.forEach { it.dias -= dia }
            form.dias += dia
        }
        escalas.forEach { it.erroDias = null }
    }

    Scaffold(
        containerColor = Fundo,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text("Configurações") },
                navigationIcon = {
                    IconButton(onClick = onVoltar) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Fundo),
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                "Os valores ficam salvos neste celular. Nos horários, digite só os números (ex.: 0705).",
                fontSize = 13.sp,
                color = Cinza600,
            )

            SECOES.forEach { secao ->
                CartaoSecao(secao.titulo, secao.icone) {
                    LinhasDeCampos(secao.campos.chunked(2), textos, erros)
                }
            }

            Column(Modifier.padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Escalas", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = Cinza900)
                Text(
                    "Cada escala vale para os dias marcados. Marcar um dia que está em outra escala passa ele para esta.",
                    fontSize = 13.sp,
                    color = Cinza600,
                )
                val folgas = DayOfWeek.entries.toSet() - escalas.flatMap { it.dias }.toSet()
                Text(
                    if (folgas.isEmpty()) "Nenhum dia de folga." else "Folga (sem escala): ${descreverDias(folgas)}.",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Cor,
                )
            }

            escalas.forEachIndexed { i, form ->
                key(form) {
                    CartaoEscala(
                        numero = i + 1,
                        form = form,
                        podeRemover = escalas.size > 1,
                        onAlternarDia = { alternarDia(form, it) },
                        onRemover = { escalas.remove(form) },
                    )
                }
            }

            OutlinedButton(
                onClick = { escalas += EscalaForm(ESCALAS_PADRAO.first().copy(dias = emptySet())) },
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(16.dp),
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Adicionar escala")
            }

            Button(
                onClick = {
                    val novo = lerFormulario()
                    if (novo == null) onErro() else onSalvar(novo)
                },
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Cor),
            ) {
                Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Salvar")
            }
            OutlinedButton(
                onClick = { confirmarRestauracao = true },
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Vermelho),
            ) {
                Icon(Icons.Filled.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Restaurar padrões")
            }
            Spacer(Modifier.height(8.dp))
        }
    }

    if (confirmarRestauracao) {
        AlertDialog(
            onDismissRequest = { confirmarRestauracao = false },
            title = { Text("Restaurar padrões?") },
            text = { Text("Todas as configurações e escalas voltam para os valores originais do app.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmarRestauracao = false
                    onRestaurar()
                    Campo.entries.forEach { textos[it] = textoDoCampo(it, it.ler(Config.PADRAO)) }
                    erros.clear()
                    escalas.clear()
                    Config.PADRAO.escalas.forEach { escalas += EscalaForm(it) }
                }) { Text("Restaurar") }
            },
            dismissButton = {
                TextButton(onClick = { confirmarRestauracao = false }) { Text("Cancelar") }
            },
        )
    }
}

@Composable
private fun CartaoSecao(
    titulo: String,
    icone: ImageVector,
    acao: (@Composable () -> Unit)? = null,
    conteudo: @Composable () -> Unit,
) {
    Column(
        Modifier.fillMaxWidth().cartao().padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icone, contentDescription = null, tint = Cor, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(titulo, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Cinza900, modifier = Modifier.weight(1f))
            acao?.invoke()
        }
        conteudo()
    }
}

@Composable
private fun CartaoEscala(
    numero: Int,
    form: EscalaForm,
    podeRemover: Boolean,
    onAlternarDia: (DayOfWeek) -> Unit,
    onRemover: () -> Unit,
) {
    CartaoSecao(
        titulo = "Escala $numero · ${descreverDias(form.dias)}",
        icone = Icons.Filled.DateRange,
        acao = if (podeRemover) {
            {
                IconButton(onClick = onRemover, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Filled.DeleteOutline, contentDescription = "Remover escala", tint = Vermelho)
                }
            }
        } else {
            null
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            // Os sete dias numa linha só, com a mesma largura
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                DayOfWeek.entries.forEach { dia ->
                    val marcado = dia in form.dias
                    Surface(
                        onClick = { onAlternarDia(dia) },
                        shape = RoundedCornerShape(10.dp),
                        color = if (marcado) Cor else Color.White,
                        contentColor = if (marcado) Color.White else Cinza700,
                        border = if (marcado) null else BorderStroke(1.dp, Cinza100),
                        modifier = Modifier.weight(1f).height(40.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(nomeCurto(dia), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
                    }
                }
            }
            form.erroDias?.let { Text(it, fontSize = 12.sp, color = Vermelho) }
        }
        LinhasDeCampos(LINHAS_ESCALA, form.textos, form.erros)
    }
}

/** Campos em linhas; uma linha com um campo só deixa ele com meia largura, como os outros. */
@Composable
private fun <K : CampoDef> LinhasDeCampos(
    linhas: List<List<K>>,
    textos: SnapshotStateMap<K, String>,
    erros: SnapshotStateMap<K, String>,
) {
    linhas.forEach { linha ->
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            linha.forEach { campo ->
                val hora = campo.tipo == Tipo.HORA
                OutlinedTextField(
                    value = textos[campo].orEmpty(),
                    onValueChange = { novo ->
                        textos[campo] = novo.filter(Char::isDigit).take(if (hora) 4 else 3)
                        erros.remove(campo)
                    },
                    label = { Text(campo.rotulo) },
                    placeholder = if (hora) ({ Text("HH:MM") }) else null,
                    suffix = if (hora) null else ({ Text("min") }),
                    visualTransformation = if (hora) HoraTransformation else VisualTransformation.None,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    isError = campo in erros,
                    supportingText = erros[campo]?.let { { Text(it) } },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f),
                )
            }
            if (linha.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}
