package com.cpflogger.app.ai

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.cpflogger.app.data.AtomicFiles
import com.cpflogger.app.data.DEFAULT_PACKS
import com.cpflogger.app.data.LABEL_REMINDERS
import com.cpflogger.app.data.packEntries
import com.cpflogger.app.data.SplitBoundary
import com.cpflogger.app.domain.FoodProfile
import com.cpflogger.app.domain.FoodRef
import com.cpflogger.app.domain.Packaging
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
                   val vision: String = "", val tools: Boolean = true,
                   val protocol: String = "自动", val effort: String = "自动", val stream: Boolean = true) {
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
    val hasMode get() = prefs.contains("enabled")
    fun chooseOffline() = prefs.edit().putBoolean("enabled",false).apply()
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
        for (s in listOf(options.service) + options.others) services.put(JSONArray(listOf(s.base,s.token,s.model,s.vision,s.tools,s.protocol,s.effort,s.stream)))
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
        val services = List(all.length()) { i -> all.getJSONArray(i).let { Service(it.getString(0),it.getString(1),it.getString(2),it.getString(3),it.getBoolean(4),it.optString(5,"自动"),it.optString(6,"自动"),it.optBoolean(7,true)) } }
        return AiOptions(prefs.getBoolean("enabled",false),services.first(),services.drop(1),prefs.getString("start","日记")!!,
            prefs.getString("access","按需读取")!!,prefs.getBoolean("patterns",true),prefs.getString("instruction","")!!,
            prefs.getBoolean("photos",true),prefs.getBoolean("backupPhotos",false),prefs.getBoolean("backupChats",false),prefs.getInt("limit",12000))
    }
}

data class Turn(val user: Boolean, val text: String, val privateContext: Boolean = false)
data class Chat(val id: UUID = UUID.randomUUID(),val title: String = "",val turns: List<Turn> = emptyList())
val memoryCategories = linkedMapOf("饮食喜好" to "preferences", "忌口与限制" to "restrictions", "作息习惯" to "routines", "个人目标" to "goals")
data class MemoryEntry(val text: String, val source: String, val updated: java.time.Instant?, val lastUsed: java.time.Instant? = null)

class PersonalFiles(private val root: File) {
    private fun program(file: File): List<String> {
        if (!file.isFile) return emptyList()
        val text = AtomicFiles.readUtf8Strict(file)
        return SplitBoundary.split(text).programZone.lines()
    }
    private fun write(file: File, generated: String) {
        val note = if (file.exists()) SplitBoundary.split(AtomicFiles.readUtf8Strict(file)).userNoteZone else ""
        AtomicFiles.writeAtomic(file,generated + "---\n" + note)
    }
    private fun chatFile(id: UUID) = File(root,"conversations/$id.md")
    fun save(chat: Chat) = write(chatFile(chat.id),buildString {
        appendLine("# ${chat.title.lineSequence().first()}")
        for (turn in chat.turns) {
            appendLine(if (turn.user) "## 我" else "## 助手")
            if (turn.privateContext) appendLine("<!-- cpf:only-this-turn -->")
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
            var limited = false
            fun flush() { if (body.isNotEmpty()) turns += Turn(me,body.joinToString("\n"),limited); body.clear(); limited = false }
            for (line in lines.drop(1)) when {
                line.startsWith("## ") -> { flush(); me = line == "## 我" }
                line == "<!-- cpf:only-this-turn -->" -> limited = true
                line.startsWith("> ") -> body += line.drop(2)
            }
            flush()
            Chat(UUID.fromString(file.nameWithoutExtension),lines.first().removePrefix("# "),turns)
        }.getOrNull() }
    private fun memoryFile(category: String) = File(root,"memory/${memoryCategories.getValue(category)}.md")
    private val temporaryFile get() = File(root,"memory/temporary.md")
    fun temporary(now: java.time.Instant = java.time.Instant.now()): Map<String, java.time.Instant> =
        program(temporaryFile).filter { it.startsWith("- ") }.mapNotNull { row ->
            val value = row.drop(2)
            val expiry = java.time.Instant.parse(value.substringBefore(' '))
            if (expiry > now) value.substringAfter(' ') to expiry else null
        }.toMap()

    fun setTemporary(text: String, until: java.time.Instant?) {
        val key = text.trim().lines().joinToString(" ")
        require(key.length in 1..300)
        val entries = temporary().toMutableMap()
        if (until == null) entries.remove(key) else entries[key] = until
        write(temporaryFile, "# 临时状态\n" + entries.entries.joinToString("") { "- ${it.value} ${it.key}\n" })
    }

    private val ignoredFile get() = File(root,"memory/ignored.md")
    private fun packs(path: String): Map<UUID, String> {
        val file = File(root, path)
        return if (file.exists()) packEntries(path, program(file)) else emptyMap()
    }
    fun defaultPacks(): Set<FoodRef> = packs(DEFAULT_PACKS).map { (food, revision) ->
        FoodRef(food, UUID.fromString(revision))
    }.toSet()

    @Synchronized
    fun choosePack(food: FoodProfile, foods: List<FoodProfile>, selected: Boolean) {
        require(food in foods && !food.archived && !food.supplement && food.packaging == Packaging.PACKED)
        val alternatives = foods.filter { it.name.trim().equals(food.name.trim(), true) }.map { it.id }.toSet()
        val entries = defaultPacks().filterNot { it.food in alternatives }.toMutableSet()
        if (selected) entries.add(FoodRef(food.id, food.current.id))
        write(File(root, DEFAULT_PACKS), "# 默认规格\n" + entries.joinToString("") { "- ${it.food} ${it.revision}\n" })
    }
    fun labelReminders(): Map<UUID, String> = packs(LABEL_REMINDERS)
    fun setLabelReminder(id: UUID, value: String?) {
        val entries = labelReminders().toMutableMap()
        if (value == null) entries.remove(id) else {
            require(value == "不再提醒" || value == "没有包装" || java.time.LocalDate.parse(value).year in 1..9999)
            entries[id] = value
        }
        write(File(root, LABEL_REMINDERS), "# 包装核对提醒\n" + entries.entries.joinToString("") { "- ${it.key} ${it.value}\n" })
    }
    fun ignored() = program(ignoredFile).filter { it.startsWith("- ") }.map { it.drop(2) }.toSet()
    fun ignore(name: String, enabled: Boolean) {
        require(name.isNotBlank() && name.none(Char::isISOControl))
        val next = if (enabled) ignored() + name else ignored() - name
        write(ignoredFile, "# 不再推断\n" + next.joinToString("") { "- $it\n" })
    }
    fun entries(category: String): List<MemoryEntry> {
        val rows = program(memoryFile(category))
        return rows.mapIndexedNotNull { index, line ->
            if (!line.startsWith("- ")) return@mapIndexedNotNull null
            val meta = rows.getOrNull(index + 1)?.takeIf { it.startsWith("<!-- cpf:memory ") && it.endsWith(" -->") }
                ?.removePrefix("<!-- cpf:memory ")?.removeSuffix(" -->")?.split(' ')
            fun time(field: Int) = meta?.getOrNull(field)?.takeUnless { it == "—" }?.let(java.time.Instant::parse)
            MemoryEntry(line.drop(2), meta?.firstOrNull() ?: "明确记录", time(1), time(2))
        }
    }
    fun memory() = memoryCategories.keys.associateWith { category -> entries(category).map { it.text } }

    private fun saveEntries(category: String, entries: List<MemoryEntry>) = write(memoryFile(category), buildString {
        appendLine("# $category")
        entries.forEach { entry ->
            appendLine("- ${entry.text}")
            appendLine("<!-- cpf:memory ${entry.source} ${entry.updated ?: "—"} ${entry.lastUsed ?: "—"} -->")
        }
    })

    @Synchronized
    fun remember(category: String, lines: List<String>, source: String = "手动填写", expected: List<MemoryEntry>? = null): List<MemoryEntry> {
        require(source in setOf("手动填写", "助手确认", "主动记住"))
        val previous = entries(category)
        require(expected == null || previous == expected)
        val prior = previous.associateBy { it.text }
        val next = lines.map { it.lines().joinToString(" ").trim() }.distinct().map { text ->
            require(text.length in 1..300)
            prior[text] ?: MemoryEntry(text, source, java.time.Instant.now())
        }
        if (next != previous) saveEntries(category, next)
        return next
    }

    @Synchronized
    internal fun rememberFact(fact: Proposal.Fact, source: String): (() -> Unit)? {
        val previous = entries(fact.category)
        val next = remember(fact.category, previous.map { it.text } + fact.value, source, previous)
        if (next == previous) return null
        return { restore(fact.category, next, previous) }
    }

    @Synchronized
    fun restore(category: String, expected: List<MemoryEntry>, previous: List<MemoryEntry>) {
        require(entries(category) == expected)
        saveEntries(category, previous)
    }

    @Synchronized
    fun markUsed(included: Map<String, List<String>>, at: java.time.Instant = java.time.Instant.now()) {
        included.forEach { (category, values) ->
            val prior = entries(category)
            val updated = prior.map { if (it.text in values) it.copy(lastUsed = at) else it }
            if (updated != prior) saveEntries(category, updated)
        }
    }
}
