package com.example

import com.example.util.NeuralArabicTtsClient
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import org.junit.Assert.assertTrue
import org.junit.Test

class GenerateSalawatAudioTest {

    @Test
    fun generateSalawatHumanAudioFile() {
        val targetFile = File("src/main/res/raw/salawat_human.mp3")
        if (targetFile.exists() && targetFile.length() > 5000L) {
            println("salawat_human.mp3 already exists with size: ${targetFile.length()} bytes")
            return
        }

        val client = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .build()

        val connId = UUID.randomUUID().toString().replace("-", "")
        val secMsGec = NeuralArabicTtsClient.generateSecMsGecV2()
        val url = "wss://speech.platform.bing.com/consumer/speech/synthesize/readaloud/edge/v1" +
            "?TrustedClientToken=6A5AA1D4EAFF4E9FB37E23D68491D6F4" +
            "&ConnectionId=$connId" +
            "&Sec-MS-GEC=$secMsGec" +
            "&Sec-MS-GEC-Version=2-143.0.3650.75"

        val request = Request.Builder()
            .url(url)
            .header("Pragma", "no-cache")
            .header("Cache-Control", "no-cache")
            .header("Origin", "chrome-extension://jdiccldimpdaibmpdkjnbmckianbfold")
            .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/143.0.0.0 Safari/537.36 Edg/143.0.0.0")
            .header("Accept-Language", "en-US,en;q=0.9")
            .build()

        val audioStream = ByteArrayOutputStream()
        val latch = CountDownLatch(1)
        var failed = false

        client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                try {
                    val sdf = SimpleDateFormat("EEE MMM dd yyyy HH:mm:ss 'GMT+0000 (Coordinated Universal Time)'", Locale.US).apply {
                        timeZone = TimeZone.getTimeZone("UTC")
                    }
                    val dateStr = sdf.format(Date())

                    val configFrame = "X-Timestamp:$dateStr\r\n" +
                        "Content-Type:application/json; charset=utf-8\r\n" +
                        "Path:speech.config\r\n\r\n" +
                        "{\"context\":{\"synthesis\":{\"audio\":{\"metadataoptions\":{\"sentenceBoundaryEnabled\":\"true\",\"wordBoundaryEnabled\":\"false\"},\"outputFormat\":\"audio-24khz-48kbitrate-mono-mp3\"}}}}\r\n"
                    webSocket.send(configFrame)

                    // Reverent, dignified, clear human pronunciation of Salawat with proper pauses and vowelling
                    val ssml = "<speak version='1.0' xmlns='http://www.w3.org/2001/10/synthesis' xml:lang='ar-SA'>" +
                        "<voice name='ar-SA-HamedNeural'>" +
                        "<prosody pitch='-1Hz' rate='-10%' volume='+5%'>" +
                        "اللَّهُمَّ صَلِّ، وَسَلِّمْ، وَبَارِكْ، عَلَىٰ نَبِيِّنَا مُحَمَّدٍ." +
                        "</prosody>" +
                        "</voice>" +
                        "</speak>"

                    val reqId = UUID.randomUUID().toString().replace("-", "")
                    val ssmlFrame = "X-RequestId:$reqId\r\n" +
                        "Content-Type:application/ssml+xml\r\n" +
                        "X-Timestamp:$dateStr\r\n" +
                        "Path:ssml\r\n\r\n" +
                        ssml
                    webSocket.send(ssmlFrame)
                } catch (e: Exception) {
                    println("onOpen error: ${e.message}")
                    failed = true
                    latch.countDown()
                }
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                if (text.contains("Path:turn.end")) {
                    webSocket.close(1000, "done")
                    latch.countDown()
                }
            }

            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                val arr = bytes.toByteArray()
                if (arr.size < 2) return
                val headerLen = ((arr[0].toInt() and 0xFF) shl 8) or (arr[1].toInt() and 0xFF)
                val payloadStart = 2 + headerLen
                if (payloadStart <= arr.size) {
                    val headerText = String(arr, 2, headerLen, Charsets.US_ASCII)
                    if (headerText.contains("Path:audio")) {
                        audioStream.write(arr, payloadStart, arr.size - payloadStart)
                    }
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                println("WebSocket failure: ${t.message}, response=${response?.code}")
                failed = true
                latch.countDown()
            }
        })

        assertTrue("Timed out waiting for synthesis", latch.await(20, TimeUnit.SECONDS))
        val audioBytes = audioStream.toByteArray()
        println("Synthesized audio size: ${audioBytes.size} bytes")
        assertTrue("Audio bytes should be > 5000", audioBytes.size > 5000)

        targetFile.parentFile?.mkdirs()
        targetFile.writeBytes(audioBytes)
        println("Saved ${targetFile.absolutePath} successfully (${targetFile.length()} bytes)")
        assertTrue("Target file must exist and have content", targetFile.exists() && targetFile.length() > 5000L)
    }
}
