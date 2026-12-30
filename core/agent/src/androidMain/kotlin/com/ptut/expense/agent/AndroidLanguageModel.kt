package com.ptut.expense.agent

import android.content.Context
import android.os.Build
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.OpenApiTool
import com.google.ai.edge.litertlm.tool
import com.google.android.gms.tasks.Task
import com.google.android.play.core.aipacks.AiPackManagerFactory
import com.google.android.play.core.aipacks.AiPackState
import com.google.android.play.core.aipacks.AiPackStateUpdateListener
import com.google.android.play.core.aipacks.model.AiPackErrorCode
import com.google.android.play.core.aipacks.model.AiPackStatus
import com.ptut.expense.locale.AppText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import java.io.File
import kotlin.coroutines.resume

/**
 * #207: FunctionGemma through LiteRT-LM. Play's on-demand AI pack brings the model when the person
 * asks, and Play holds a pack this big until the phone is on Wi-Fi. The app opens no connection.
 *
 * A debug build is not installed by Play, so it also reads the file from the app's external files
 * folder, where `adb push` can put it.
 */
class AndroidLanguageModel(context: Context) : LanguageModelPort {
    private val app = context.applicationContext
    private val packs = AiPackManagerFactory.getInstance(app)
    private val current = MutableStateFlow(read())
    override val state: StateFlow<ModelState> = current.asStateFlow()

    private val engineLock = Mutex()
    private var engine: Engine? = null

    init {
        packs.registerListener(
            AiPackStateUpdateListener { pack ->
                if (pack.name() == PACK) current.value = stateOf(pack) ?: read()
            },
        )
    }

    override suspend fun call(text: String, tools: List<AgentTool>, feedback: String?): ModelReply? = withContext(Dispatchers.Default) {
        runCatching {
            val ready = engineOrNull() ?: return@runCatching null
            val config = ConversationConfig(tools = tools.map { tool(SchemaTool(it)) }, automaticToolCalling = false)
            ready.createConversation(config).use { conversation ->
                val prompt = if (feedback == null) text else "$text\n\n$feedback"
                conversation.sendMessage(prompt).toolCalls.firstOrNull()?.let { call ->
                    ModelReply(call.name, call.arguments.mapNotNull { (key, value) -> value?.let { key to argumentText(it) } }.toMap())
                }
            }
        }.getOrNull()
    }

    override suspend fun download() {
        if (current.value !is ModelState.NotInstalled && current.value !is ModelState.Failed) return
        // Play serves an AI pack only to an app it installed; asking from a test APK always fails.
        if (!installedByPlay()) {
            current.value = ModelState.NeedsStore(FUNCTION_GEMMA_BYTES)
            return
        }
        current.value = ModelState.Downloading(FUNCTION_GEMMA_BYTES, doneBytes = 0)
        val states = packs.fetch(listOf(PACK)).awaitOrNull()
        val pack = states?.packStates()?.get(PACK)
        current.value = when {
            pack != null -> stateOf(pack) ?: read()
            else -> ModelState.Failed(AppText.copy.settings.modelStoreOnly)
        }
    }

    override suspend fun remove() {
        engineLock.withLock {
            engine?.close()
            engine = null
        }
        packs.removePack(PACK).awaitOrNull()
        sideloaded().delete()
        current.value = read()
    }

    /** Builds the engine once, off the main thread: LiteRT-LM's start blocks for seconds. */
    private suspend fun engineOrNull(): Engine? = engineLock.withLock {
        engine?.let { return it }
        val file = modelFile() ?: return null
        val started = runCatching {
            Engine(EngineConfig(modelPath = file.path, backend = Backend.CPU(), cacheDir = app.cacheDir.path)).also { it.initialize() }
        }
        started.onFailure { current.value = ModelState.Failed(AppText.copy.settings.modelNotLoaded) }
        started.getOrNull()?.also { engine = it }
    }

    private fun read(): ModelState = modelFile()?.let { ModelState.Ready(it.length()) }
        ?: if (installedByPlay()) ModelState.NotInstalled(FUNCTION_GEMMA_BYTES) else ModelState.NeedsStore(FUNCTION_GEMMA_BYTES)

    /** True when Google Play installed this copy, the only case its AI packs reach the app. */
    private fun installedByPlay(): Boolean = runCatching {
        val installer = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            app.packageManager.getInstallSourceInfo(app.packageName).installingPackageName
        } else {
            @Suppress("DEPRECATION")
            app.packageManager.getInstallerPackageName(app.packageName)
        }
        installer == PLAY_STORE
    }.getOrDefault(false)

    /** Play's copy first; the pushed file only when the pack is not on the phone. */
    private fun modelFile(): File? {
        val fromPlay = packs.getPackLocation(PACK)?.assetsPath()?.let { File(it, MODEL_FILE) }
        return fromPlay?.takeIf { it.isFile } ?: sideloaded().takeIf { it.isFile }
    }

    private fun sideloaded(): File = File(app.getExternalFilesDir(null), MODEL_FILE)

    /** What a pack update means here, or null when the file on the phone decides it. */
    private fun stateOf(pack: AiPackState): ModelState? {
        val text = AppText.copy.settings
        val size = pack.totalBytesToDownload().takeIf { it > 0 } ?: FUNCTION_GEMMA_BYTES
        return when (pack.status()) {
            AiPackStatus.PENDING, AiPackStatus.DOWNLOADING, AiPackStatus.TRANSFERRING ->
                ModelState.Downloading(size, pack.bytesDownloaded())

            AiPackStatus.WAITING_FOR_WIFI, AiPackStatus.REQUIRES_USER_CONFIRMATION -> ModelState.Failed(text.modelWaitingForWifi)

            AiPackStatus.FAILED -> ModelState.Failed(
                when (pack.errorCode()) {
                    AiPackErrorCode.INSUFFICIENT_STORAGE -> text.modelNoRoom
                    else -> text.modelStoreOnly
                },
            )

            else -> null
        }
    }

    /** The model's numbers arrive as doubles; a whole one is written without ".0" so ToolCallCheck reads it as money. */
    private fun argumentText(value: Any): String = when (value) {
        is Double -> if (value % 1.0 == 0.0 && value in -WHOLE_LIMIT..WHOLE_LIMIT) value.toLong().toString() else value.toString()
        else -> value.toString()
    }

    /** One of the eight tools, in the JSON the iOS bridge hands FunctionGemma too. Never run here. */
    private class SchemaTool(private val agentTool: AgentTool) : OpenApiTool {
        override fun getToolDescriptionJsonString(): String =
            Json.parseToJsonElement(listOf(agentTool).schemaJson()).jsonArray.single().toString()

        override fun execute(paramsJsonString: String): String = ""
    }

    private companion object {
        /** The pack's name in `:assistant_model`; Play addresses it by this. */
        const val PACK = "assistant_model"
        const val MODEL_FILE = "functiongemma.litertlm"
        const val PLAY_STORE = "com.android.vending"

        /** Inside Long's range, so a whole number converts without clamping. */
        const val WHOLE_LIMIT = 9.0e18
    }
}

/** A Play task as a suspend call; null when it failed, so the caller reads the state instead. */
private suspend fun <T> Task<T>.awaitOrNull(): T? = suspendCancellableCoroutine { done ->
    addOnCompleteListener { task -> done.resume(if (task.isSuccessful) task.result else null) }
}
