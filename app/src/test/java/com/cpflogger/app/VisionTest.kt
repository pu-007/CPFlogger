package com.cpflogger.app

import com.cpflogger.app.ai.*
import com.sun.net.httpserver.HttpServer
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.net.InetSocketAddress
import java.util.Base64
import javax.imageio.ImageIO
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class VisionTest {
    private fun sample(color: Color): ByteArray {
        val image = BufferedImage(512,512,BufferedImage.TYPE_INT_RGB)
        val canvas = image.createGraphics()
        canvas.color = Color.WHITE
        canvas.fillRect(0,0,512,512)
        canvas.color = color
        for (left in listOf(30,190,350)) canvas.fillOval(left,170,120,120)
        canvas.dispose()
        return ByteArrayOutputStream().also { ImageIO.write(image,"jpg",it) }.toByteArray()
    }

    @Test fun photosReachVisionModelInOrder() = runBlocking {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1",0),0)
        val body = java.util.concurrent.CompletableFuture<String>()
        server.createContext("/v1/chat/completions") { exchange ->
            body.complete(exchange.requestBody.bufferedReader().readText())
            val response = """{"id":"test","object":"chat.completion","created":123456,"model":"vision","choices":[{"index":0,"message":{"role":"assistant","content":"OK"},"finish_reason":"stop"}]}""".toByteArray()
            exchange.responseHeaders.add("Content-Type","application/json")
            exchange.sendResponseHeaders(200,response.size.toLong())
            exchange.responseBody.use { it.write(response) }
        }
        server.start()
        try {
            val service = Service("http://127.0.0.1:${server.address.port}/v1","test","text","vision")
            val photos = listOf(sample(Color.BLUE),sample(Color.RED))
            val reply = ModelClient(service).ask("instructions",emptyList(),"question",photos) { _,_ -> "" }
            val request = Json.parseToJsonElement(body.get()).jsonObject
            assertEquals("vision",request.getValue("model").jsonPrimitive.content)
            val parts = request.getValue("messages").jsonArray.last().jsonObject.getValue("content").jsonArray
            assertEquals(3,parts.size)
            assertEquals("question",parts.first().jsonObject.getValue("text").jsonPrimitive.content)
            photos.forEachIndexed { index, bytes ->
                val part = parts[index+1].jsonObject
                val url = part.getValue("image_url").jsonObject.getValue("url").jsonPrimitive.content
                assertEquals("data:image/jpeg;base64",url.substringBefore(','))
                assertArrayEquals(bytes,Base64.getDecoder().decode(url.substringAfter(',')))
            }
            assertEquals("OK",reply)
        } finally { server.stop(0) }
    }
}
