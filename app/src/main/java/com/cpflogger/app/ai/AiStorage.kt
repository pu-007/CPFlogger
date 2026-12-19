package com.cpflogger.app.ai

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.cpflogger.app.data.AtomicFiles
import com.cpflogger.app.data.SplitBoundary
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URI
import java.security.KeyStore
import java.util.Base64
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class Service(val base: String = "https://api.openai.com/v1", val token: String = "", val model: String = "",
                   val vision: String = "", val tools: Boolean = true) {
    override fun toString() = model
    fun validEndpoint() = runCatching {
        val uri = URI(base)
        require(uri.host != null && uri.userInfo == null && uri.fragment == null && uri.query == null)
        require(uri.scheme == "https" || (uri.scheme == "http" && uri.host in listOf("127.0.0.1","localhost")))
    }.isSuccess
}

data class AiOptions(val enabled: Boolean = false, val service: Service = Service(), val others: List<Service> = emptyList(),
                     val start: String = "日记", val access: String = "按需读取", val patterns: Boolean = true,
                     val instruction: String = "", val photos: Boolean = true, val backupPhotos: Boolean = false,
                     val backupChats: Boolean = false, val limit: Int = 12000)

class ServiceStore(context: Context) {
    private val prefs = context.getSharedPreferences("assistant",Context.MODE_PRIVATE)
    private val key: SecretKey get() {
        val alias = "cpf.services.v1"
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        return ks.getKey(alias,null) as? SecretKey ?: KeyGenerator.getInstance("AES","AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes("GCM").setEncryptionPaddings("NoPadding").setKeySize(256).build())
        }.generateKey()
    }
    var lastChat: Boolean
        get() = prefs.getBoolean("lastChat",false)
        set(value) { prefs.edit().putBoolean("lastChat",value).apply() }

    fun save(options: AiOptions) {
        val services = JSONArray()
        for (s in listOf(options.service) + options.others) services.put(JSONArray(listOf(s.base,s.token,s.model,s.vision,s.tools)))
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE,key) }
        val bytes = cipher.iv + cipher.doFinal(services.toString().toByteArray())
        check(prefs.edit().putString("services",Base64.getEncoder().encodeToString(bytes))
            .putBoolean("enabled",options.enabled).putString("start",options.start).putString("access",options.access)
            .putBoolean("patterns",options.patterns).putBoolean("photos",options.photos).putString("instruction",options.instruction)
            .putBoolean("backupPhotos",options.backupPhotos).putBoolean("backupChats",options.backupChats).putInt("limit",options.limit).commit())
    }
    fun load(): AiOptions {
        val bytes = Base64.getDecoder().decode(prefs.getString("services",null) ?: return AiOptions())
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE,key,GCMParameterSpec(128,bytes,0,12)) }
        val all = JSONArray(cipher.doFinal(bytes,12,bytes.size-12).decodeToString())
        val services = List(all.length()) { i -> all.getJSONArray(i).let { Service(it.getString(0),it.getString(1),it.getString(2),it.getString(3),it.getBoolean(4)) } }
        return AiOptions(prefs.getBoolean("enabled",false),services.first(),services.drop(1),prefs.getString("start","日记")!!,
            prefs.getString("access","按需读取")!!,prefs.getBoolean("patterns",true),prefs.getString("instruction","")!!,
            prefs.getBoolean("photos",true),prefs.getBoolean("backupPhotos",false),prefs.getBoolean("backupChats",false),prefs.getInt("limit",12000))
    }
}

data class Turn(val user: Boolean, val text: String)
data class Chat(val id: UUID = UUID.randomUUID(),val title: String = "",val turns: List<Turn> = emptyList())
val memoryCategories = linkedMapOf("饮食喜好" to "preferences", "忌口与限制" to "restrictions", "作息习惯" to "routines", "个人目标" to "goals")
class PersonalFiles(private val root: File) {
    private fun program(file: File): List<String> {
        if (!file.isFile) return emptyList()
        val text = AtomicFiles.readUtf8Strict(file)
        return (SplitBoundary.splitOrNull(text)?.programZone ?: text).lines()
    }
    private fun write(file: File, generated: String) {
        val note = if (file.exists()) SplitBoundary.splitOrNull(AtomicFiles.readUtf8Strict(file))?.userNoteZone.orEmpty() else ""
        AtomicFiles.writeAtomic(file,generated + "---\n" + note)
    }
    private fun chatFile(id: UUID) = File(root,"conversations/$id.md")
    fun save(chat: Chat) = write(chatFile(chat.id),buildString {
        appendLine("# ${chat.title.lineSequence().first()}")
        for (turn in chat.turns) {
            appendLine(if (turn.user) "## 我" else "## 助手")
            turn.text.lines().forEach { appendLine("> $it") }
        }
    })
    fun delete(id: UUID) = chatFile(id).delete()
    fun chats() = File(root,"conversations").listFiles().orEmpty().filter { it.extension == "md" }
        .sortedByDescending { it.lastModified() }.mapNotNull { file -> runCatching {
            val lines = program(file)
            val turns = mutableListOf<Turn>()
            val body = mutableListOf<String>()
            var me = false
            fun flush() { if (body.isNotEmpty()) turns += Turn(me,body.joinToString("\n")); body.clear() }
            for (line in lines.drop(1)) when {
                line.startsWith("## ") -> { flush(); me = line == "## 我" }
                line.startsWith("> ") -> body += line.drop(2)
            }
            flush()
            Chat(UUID.fromString(file.nameWithoutExtension),lines.first().removePrefix("# "),turns)
        }.getOrNull() }
    private fun memoryFile(category: String) = File(root,"memory/${memoryCategories.getValue(category)}.md")
    fun memory() = memoryCategories.keys.associateWith { category ->
        program(memoryFile(category)).filter { it.startsWith("- ") }.map { it.drop(2) }
    }
    fun remember(category: String, lines: List<String>) = write(memoryFile(category),
        "# $category\n" + lines.distinct().joinToString("") { "- ${it.lines().joinToString(" ")}\n" })
}
