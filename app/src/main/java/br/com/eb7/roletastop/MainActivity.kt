
package br.com.eb7.roletastop

import android.app.Activity
import android.content.*
import android.media.AudioManager
import android.media.ToneGenerator
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.NumberFormat
import java.util.Locale

private val Black = Color(0xFF070A08)
private val Panel = Color(0xFF151D18)
private val Neon = Color(0xFF39F27A)
private val Red = Color(0xFFFF6262)

class MainActivity : ComponentActivity() {

    private var tts: TextToSpeech? = null
    private var latestOcr by mutableStateOf("Aguardando leitura da tela…")
    private var autoBalance by mutableStateOf("")

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, i: Intent?) {
            latestOcr = i?.getStringExtra(
                OcrCaptureService.EXTRA_TEXT
            ).orEmpty().take(2500)

            val found = Regex(
                "(?i)(?:R\\$\\s*)?\\d{1,3}(?:[.,]\\d{3})*(?:[.,]\\d{2})|\\d+[.,]\\d{2}"
            ).findAll(latestOcr).map { it.value }.lastOrNull()

            if (found != null) {
                autoBalance = found.replace("R$", "").replace(" ", "")
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        tts = TextToSpeech(this) {
            if (it == TextToSpeech.SUCCESS) {
                tts?.language = Locale("pt", "BR")
            }
        }

        registerReceiver(
            receiver,
            IntentFilter(OcrCaptureService.ACTION_OCR),
            RECEIVER_NOT_EXPORTED
        )

        setContent {
            AppScreen(
                latestOcr,
                autoBalance,
                { autoBalance = it },
                { startCapture() },
                { stopCapture() },
                { msg, win -> speak(msg, win) }
            )
        }
    }

    private fun startCapture() {
        val manager =
            getSystemService(MEDIA_PROJECTION_SERVICE)
                as MediaProjectionManager

        projectionLauncher.launch(
            manager.createScreenCaptureIntent()
        )
    }

    private val projectionLauncher =
        registerForActivityResult(
            ActivityResultContracts.StartActivityForResult()
        ) { result ->

            if (
                result.resultCode == Activity.RESULT_OK &&
                result.data != null
            ) {
                val intent = Intent(
                    this,
                    OcrCaptureService::class.java
                ).putExtra(
                    OcrCaptureService.EXTRA_RESULT,
                    result.resultCode
                ).putExtra(
                    OcrCaptureService.EXTRA_DATA,
                    result.data
                )

                if (android.os.Build.VERSION.SDK_INT >= 26) {
                    startForegroundService(intent)
                } else {
                    startService(intent)
                }
            }
        }

    private fun stopCapture() {
        startService(
            Intent(this, OcrCaptureService::class.java)
                .setAction(OcrCaptureService.ACTION_STOP)
        )
    }

    private fun speak(message: String, win: Boolean) {
        val styles = if (win) {
            listOf(
                1.12f to 1.05f,
                0.92f to 1.18f,
                1.0f to 0.95f
            )
        } else {
            listOf(
                0.82f to 0.88f,
                1.18f to 1.08f,
                0.95f to 0.92f
            )
        }

        val style = styles.random()

        tts?.setPitch(style.first)
        tts?.setSpeechRate(style.second)
        tts?.speak(
            message,
            TextToSpeech.QUEUE_FLUSH,
            null,
            "eb7_${System.nanoTime()}"
        )

        try {
            ToneGenerator(
                AudioManager.STREAM_NOTIFICATION,
                35
            ).startTone(
                if (win) ToneGenerator.TONE_PROP_ACK
                else ToneGenerator.TONE_PROP_NACK,
                180
            )
        } catch (_: Exception) {
        }
    }

    override fun onDestroy() {
        unregisterReceiver(receiver)
        tts?.stop()
        tts?.shutdown()
        super.onDestroy()
    }
}

@Composable
private fun AppScreen(
    ocr: String,
    detected: String,
    onDetected: (String) -> Unit,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onSpeak: (String, Boolean) -> Unit
) {

    var initial by remember { mutableStateOf("300") }
    var current by remember { mutableStateOf("300") }
    var goal by remember { mutableStateOf("50") }
    var limit by remember { mutableStateOf("50") }
    var reminder by remember { mutableStateOf(true) }

    val start = initial.toMoney()
    val balance = current.toMoney()
    val profit = balance - start
    val target = goal.toMoney()
    val loss = limit.toMoney()

    val hitGoal = target > 0 && profit >= target
    val hitLoss = loss > 0 && profit <= -loss

    val money = NumberFormat.getCurrencyInstance(
        Locale("pt", "BR")
    )

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Neon,
            background = Black,
            surface = Panel
        )
    ) {

        Column(
            Modifier
                .fillMaxSize()
                .background(Black)
                .verticalScroll(rememberScrollState())
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(13.dp)
        ) {

            Text(
                "ROLETASTOP",
                fontSize = 29.sp,
                fontWeight = FontWeight.Black,
                color = Color.White
            )

            Text(
                "EB7 • SEU ALERTA DE BANCA",
                color = Neon,
                fontWeight = FontWeight.Bold
            )

            Card(
                colors = CardDefaults.cardColors(
                    containerColor = Panel
                ),
                shape = RoundedCornerShape(18.dp)
            ) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(15.dp),
                    verticalArrangement = Arrangement.spacedBy(9.dp)
                ) {

                    Text(
                        "CONTROLE DA SESSÃO",
                        color = Neon,
                        fontWeight = FontWeight.Bold
                    )

                    MoneyField("Banca inicial (R$)", initial) {
                        initial = it
                    }

                    MoneyField("Saldo atual (R$)", current) {
                        current = it
                    }

                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("RESULTADO", color = Color.LightGray)

                        Text(
                            money.format(profit),
                            color = if (profit >= 0) Neon else Red,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Card(
                colors = CardDefaults.cardColors(
                    containerColor = Panel
                ),
                shape = RoundedCornerShape(18.dp)
            ) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(15.dp),
                    verticalArrangement = Arrangement.spacedBy(9.dp)
                ) {

                    Text(
                        "LIMITES CONFIGURÁVEIS",
                        color = Neon,
                        fontWeight = FontWeight.Bold
                    )

                    MoneyField("Meta de lucro (R$)", goal) {
                        goal = it
                    }

                    MoneyField("Limite de perda (R$)", limit) {
                        limit = it
                    }

                    Text(
                        when {
                            hitGoal -> "META ATINGIDA — encerre a sessão."
                            hitLoss -> "LIMITE DE PERDA — encerre a sessão."
                            else -> "Alertas ajudam no controle; não garantem ganhos."
                        },
                        color = when {
                            hitGoal -> Neon
                            hitLoss -> Red
                            else -> Color.LightGray
                        },
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Card(
                colors = CardDefaults.cardColors(
                    containerColor = Panel
                )
            ) {
                Column(
                    Modifier.padding(15.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {

                    Text(
                        "LEITURA AUTOMÁTICA DA TELA",
                        color = Neon,
                        fontWeight = FontWeight.Bold
                    )

                    Text(
                        "A captura exige sua autorização na janela do Android. O reconhecimento é feito no aparelho; imagens não são salvas nem enviadas pelo app.",
                        color = Color.LightGray,
                        fontSize = 12.sp
                    )

                    Button(
                        onClick = onStart,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Neon,
                            contentColor = Black
                        )
                    ) {
                        Text("INICIAR CAPTURA DA TELA")
                    }

                    OutlinedButton(
                        onClick = onStop,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("PARAR CAPTURA")
                    }

                    Text(
                        ocr,
                        color = Color.Gray,
                        fontSize = 11.sp,
                        maxLines = 5
                    )

                    if (detected.isNotBlank()) {
                        Text(
                            "Valor detectado: $detected",
                            color = Neon
                        )

                        Button(
                            onClick = {
                                current = detected.replace(",", ".")
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("USAR VALOR DETECTADO")
                        }
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    reminder,
                    { reminder = it }
                )

                Text(
                    "Ativar lembretes falados a cada 5 min após atingir limite",
                    color = Color.LightGray,
                    fontSize = 12.sp
                )
            }

            Button(
                onClick = {
                    val message = when {
                        hitGoal ->
                            "GOOOOOL! Meta batida! Sai da mesa no auge, craque!"

                        hitLoss ->
                            "Ih, rapaz… o prejuízo pediu música. Fecha a sessão e vai tomar uma água."

                        else ->
                            "Atenção, jogador! Confere a banca e respeita seus limites."
                    }

                    onSpeak(message, hitGoal)
                },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Neon,
                    contentColor = Black
                )
            ) {
                Text(
                    "TESTAR AVISO COM VOZ + EFEITO",
                    fontWeight = FontWeight.Black
                )
            }

            Text(
                "O app não aposta, não controla a roleta e não bloqueia o site. A leitura OCR pode confundir valores; confira antes de aplicar. Lembretes são avisos, não uma garantia de controle.",
                color = Color.Gray,
                fontSize = 11.sp
            )
        }
    }
}

@Composable
private fun MoneyField(
    label: String,
    value: String,
    onValue: (String) -> Unit
) {

    OutlinedTextField(
        value,
        onValueChange = {
            onValue(
                it.filter { character ->
                    character.isDigit() ||
                    character == '.' ||
                    character == ','
                }
            )
        },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Decimal
        ),
        modifier = Modifier.fillMaxWidth(),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = Neon,
            focusedLabelColor = Neon,
            cursorColor = Neon
        )
    )
}

private fun String.toMoney(): Double =
    replace(",", ".").toDoubleOrNull() ?: 0.0
