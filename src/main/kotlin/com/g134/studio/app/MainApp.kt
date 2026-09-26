package com.g134.studio.app

import com.g134.studio.core.CryptoBox
import com.g134.studio.core.TokenStore
import com.g134.studio.media.PythonEngine
import com.g134.studio.ui.dialogs.AddTokenDialog
import com.g134.studio.ui.tabs.CutTab
import com.g134.studio.ui.tabs.LogTab
import com.g134.studio.util.SystemStats
import com.g134.studio.vk.UploadOutcome
import com.g134.studio.vk.VkClient
import javafx.animation.AnimationTimer
import javafx.application.Application
import javafx.application.Platform
import javafx.geometry.Insets
import javafx.scene.Scene
import javafx.scene.control.*
import javafx.scene.layout.*
import javafx.stage.DirectoryChooser
import javafx.stage.Stage
import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import java.time.LocalDateTime
import java.util.Properties
import kotlin.concurrent.thread

class MainApp : Application() {
    private val tokenStore = TokenStore(TokenStore.defaultConfig())
    private val python = PythonEngine()
    private val stats = SystemStats()
    private val logTab = LogTab()
    private lateinit var cutTab: CutTab

    private val albumCombo = ComboBox<String>().apply {
        isEditable = true
        promptText = "https://vk.com/album-123_456"
        prefWidth = 640.0
    }
    private val photosFolderField = TextField().apply { promptText = "Папка с кадрами/фотами..." }
    private val photoListArea = TextArea("Выбери папку").apply {
        isEditable = false
        prefHeight = 130.0
    }
    private val uploadProgress = ProgressBar(0.0).apply { prefWidth = 900.0 }
    private val uploadStatus = Label("Жду загрузку")
    private val uploadButton = Button("Залить в альбом").apply { styleClass.add("upload-btn") }
    private val cancelUploadButton = Button("Стоп").apply {
        styleClass.add("cancel-btn")
        isDisable = true
    }
    private val accountBox = VBox(6.0)
    private val cpuLabel = Label("CPU: —")
    private val ramLabel = Label("RAM: —")
    private val diskLabel = Label("DISK: —")

    private val historyFile = File("album_history.txt")
    private val settingsFile = File("last_settings.properties")
    private val photoPaths = mutableListOf<String>()
    @Volatile private var cancelCut = false
    @Volatile private var cancelUpload = false
    @Volatile private var cutting = false
    @Volatile private var uploading = false

    override fun start(stage: Stage) {
        stage.title = "G134 Open Studio 48.0"
        stage.width = 1440.0
        stage.height = 860.0
        cutTab = CutTab(stage)

        val root = BorderPane()
        root.top = HBox(16.0).apply {
            styleClass.add("top-bar")
            children += Label("G134 Open Studio").apply { styleClass.add("title-label") }
            children += Label("Kotlin UI  ·  Java VK  ·  Python ffmpeg").apply { styleClass.add("sub-title") }
        }
        root.left = buildLeft()
        root.center = TabPane(cutTab, buildUploadTab(stage), logTab).apply { styleClass.add("tab-pane") }

        wireCut()
        wireUpload(stage)
        loadSettings()
        refreshAccounts()

        val scene = Scene(root)
        scene.stylesheets += javaClass.getResource("/styles/app.css")!!.toExternalForm()
        stage.scene = scene
        stage.show()
        startMonitor()
        log("Поднялись. Токенов в кармане: ${tokenStore.snapshot().size}")
        log("Python-скрипт: попробуем найти при первой нарезке.")
    }

    private fun buildLeft(): VBox {
        val add = Button("Добавить").apply {
            styleClass.add("action-button")
            setOnAction {
                AddTokenDialog(Stage()) { name, token ->
                    if (tokenStore.save(name, token)) {
                        refreshAccounts()
                        log("Токен $name записан (${CryptoBox.mask(TokenStore.cleanToken(token) ?: token)})")
                    } else {
                        log("Этот токен не пролез. Кривая строка.")
                    }
                }.show()
            }
        }
        val remove = Button("Снести").apply {
            styleClass.add("action-button")
            setOnAction {
                val names = tokenStore.names()
                if (names.isEmpty()) return@setOnAction
                ChoiceDialog(names.first(), names).apply {
                    title = "Удалить"
                    headerText = "Кого нахуй из списка"
                }.showAndWait().ifPresent {
                    tokenStore.remove(it)
                    refreshAccounts()
                    log("Токен $it выкинут")
                }
            }
        }
        val reload = Button("Обновить").apply {
            styleClass.add("action-button")
            setOnAction {
                tokenStore.load()
                refreshAccounts()
                log("Перечитали config.ini")
            }
        }
        return VBox(
            10.0,
            Label("Аккаунты").apply { styleClass.add("section-title") },
            accountBox,
            HBox(6.0, add, remove, reload),
            Label("Железо").apply { styleClass.add("section-title") },
            VBox(4.0, cpuLabel, ramLabel, diskLabel).apply { styleClass.add("monitor-box") }
        ).apply {
            styleClass.add("left-panel")
        }
    }

    private fun buildUploadTab(stage: Stage): Tab {
        val pick = Button("Папка").apply {
            styleClass.add("action-button")
            setOnAction {
                DirectoryChooser().apply { title = "Фото" }.showDialog(stage)?.let {
                    photosFolderField.text = it.absolutePath
                    scanPhotos(it)
                    saveSetting("last_photos_folder", it.absolutePath)
                }
            }
        }
        val paste = Button("Вставить").apply {
            styleClass.add("action-button")
            setOnAction {
                val clip = javafx.scene.input.Clipboard.getSystemClipboard().string
                if (!clip.isNullOrBlank()) {
                    albumCombo.editor.text = clip
                    rememberAlbum(clip)
                }
            }
        }
        val box = VBox(
            12.0,
            Label("Альбом VK").apply { styleClass.add("section-title") },
            HBox(8.0, albumCombo, paste).also { HBox.setHgrow(albumCombo, Priority.ALWAYS) },
            Label("Папка с фото").apply { styleClass.add("section-title") },
            HBox(8.0, photosFolderField, pick).also { HBox.setHgrow(photosFolderField, Priority.ALWAYS) },
            photoListArea,
            HBox(10.0, uploadButton, cancelUploadButton),
            uploadProgress,
            uploadStatus.apply { styleClass.add("status-label") },
            Label("Токены слева ротируются сами, если ВК орёт flood control.").apply { styleClass.add("hint-label") }
        ).apply { padding = Insets(16.0) }
        return Tab("Загрузка", box).apply { isClosable = false }
    }

    private fun wireCut() {
        cutTab.onVideoChosen = { path ->
            saveSetting("last_video_path", path)
            thread {
                try {
                    val meta = python.probe(path)
                    Platform.runLater {
                        cutTab.videoInfoLabel.text =
                            "${meta.fileName}  ·  ${meta.width}x${meta.height}  ·  ${meta.durationLabel()}  ·  ${"%.1f".format(meta.fps)} fps  ·  ${meta.codec}"
                    }
                    log("Проба видео через Python: ${meta.width}x${meta.height}, кадров ~${meta.totalFrames}")
                } catch (e: Exception) {
                    log("probe наебнулся: ${e.message}")
                    Platform.runLater { cutTab.videoInfoLabel.text = "ffprobe не отработал: ${e.message}" }
                }
            }
        }
        cutTab.startButton.setOnAction { startCut() }
        cutTab.cancelButton.setOnAction {
            cancelCut = true
            python.cancel()
            log("Нарезку оборвали")
        }
        cutTab.outputPathField.textProperty().addListener { _, _, v ->
            if (!v.isNullOrBlank()) saveSetting("last_output_folder", v)
        }
    }

    private fun startCut() {
        if (cutting) {
            log("Уже пилим, подожди")
            return
        }
        val video = cutTab.videoPathField.text
        val out = cutTab.outputPathField.text
        if (video.isNullOrBlank() || out.isNullOrBlank()) {
            alert("Укажи видео и папку, не будь овощем")
            return
        }
        cutting = true
        cancelCut = false
        cutTab.startButton.isDisable = true
        cutTab.cancelButton.isDisable = false
        cutTab.progressBar.progress = 0.0
        log("Нарезка через Python+ffmpeg: $video")
        thread {
            try {
                val frames = python.extract(video, out, "jpg", cutTab.maxFrames()) { event ->
                    if (cancelCut) return@extract
                    val type = event.get("type")?.asString
                    if (type == "progress") {
                        val percent = event.get("percent")?.asInt ?: 0
                        Platform.runLater {
                            cutTab.progressBar.progress = percent / 100.0
                            cutTab.statusLabel.text = "Режем: $percent%"
                        }
                    }
                }
                Platform.runLater {
                    cutTab.progressBar.progress = 1.0
                    cutTab.statusLabel.text = "Готово, кадров: $frames"
                    photosFolderField.text = out
                    scanPhotos(File(out))
                }
                log("Нарезали $frames кадров")
            } catch (e: Exception) {
                log("Нарезка сдохла: ${e.message}")
                Platform.runLater { cutTab.statusLabel.text = "Ошибка: ${e.message}" }
            } finally {
                cutting = false
                Platform.runLater {
                    cutTab.startButton.isDisable = false
                    cutTab.cancelButton.isDisable = true
                }
            }
        }
    }

    private fun wireUpload(stage: Stage) {
        uploadButton.setOnAction { startUpload() }
        cancelUploadButton.setOnAction {
            cancelUpload = true
            log("Заливку стопнули")
        }
    }

    private fun startUpload() {
        if (uploading) return
        val album = albumCombo.editor.text ?: albumCombo.value.orEmpty()
        if (album.isBlank()) {
            alert("Ссылку на альбом вставь")
            return
        }
        if (photoPaths.isEmpty()) {
            alert("Фоток нет. Сначала папку или нарезку.")
            return
        }
        val tokens = tokenStore.snapshot()
        if (tokens.isEmpty()) {
            alert("Ни одного токена. Добавь слева, не геройствуй.")
            return
        }
        rememberAlbum(album)
        saveSetting("last_album_url", album)
        uploading = true
        cancelUpload = false
        uploadButton.isDisable = true
        cancelUploadButton.isDisable = false
        log("Заливаем ${photoPaths.size} файлов в $album, аккаунтов ${tokens.size}")

        thread {
            val names = tokens.keys.toList()
            val clients = tokens.mapValues { VkClient(it.value.token, false) }
            var uploaded = 0
            var failed = 0
            var idx = 0
            val start = System.currentTimeMillis()
            val report = StringBuilder()
            try {
                photoPaths.forEachIndexed { i, path ->
                    if (cancelUpload) return@forEachIndexed
                    val fileName = File(path).name
                    var ok = false
                    val tried = mutableSetOf<String>()
                    while (!ok && tried.size < names.size && !cancelUpload) {
                        val name = names[idx % names.size]
                        idx++
                        if (!tried.add(name)) continue
                        val client = clients[name] ?: continue
                        Platform.runLater {
                            uploadStatus.text = "[$name] $fileName"
                            uploadProgress.progress = (i + 1.0) / photoPaths.size
                        }
                        log("[$name] жрём $fileName")
                        val result: UploadOutcome = try {
                            client.uploadPhoto(album, path)
                        } catch (e: Exception) {
                            UploadOutcome.fail(e.message ?: "boom")
                        }
                        if (result.success) {
                            ok = true
                            uploaded++
                            log("[$name] $fileName → ${result.photoId}")
                            report.appendLine("OK $fileName id=${result.photoId} acc=$name")
                        } else {
                            val msg = result.message
                            log("[$name] облом: $msg")
                            if (msg.contains("flood", true) || msg.contains("VK 6") || msg.contains("VK 9")) {
                                Thread.sleep(1500)
                            }
                        }
                    }
                    if (!ok) {
                        failed++
                        report.appendLine("FAIL $fileName")
                    }
                    Thread.sleep(350)
                }
            } finally {
                clients.values.forEach { it.close() }
            }
            val elapsed = (System.currentTimeMillis() - start) / 1000.0
            Files.createDirectories(Path.of("logs"))
            val logFile = Path.of("logs", "upload_${System.currentTimeMillis()}.txt")
            Files.writeString(
                logFile,
                "Отчёт ${LocalDateTime.now()}\nальбом=$album\nok=$uploaded fail=$failed time=${elapsed}s\n$report"
            )
            log("Финиш: $uploaded ок, $failed в говне, ${"%.0f".format(elapsed)} сек. Отчёт $logFile")
            uploading = false
            Platform.runLater {
                uploadButton.isDisable = false
                cancelUploadButton.isDisable = true
                uploadProgress.progress = 1.0
                uploadStatus.text = "Готово: $uploaded / ошибок $failed"
                alert("Заливка: ок $uploaded, ошибок $failed")
            }
        }
    }

    private fun scanPhotos(folder: File) {
        val images = folder.listFiles()
            ?.filter { it.isFile && it.extension.lowercase() in setOf("jpg", "jpeg", "png", "webp", "bmp") }
            ?.sortedBy { it.name }
            .orEmpty()
        photoPaths.clear()
        photoPaths += images.map { it.absolutePath }
        photoListArea.text = if (images.isEmpty()) {
            "В ${folder.name} пусто"
        } else {
            "Нашли ${images.size} фото:\n" + images.take(18).joinToString("\n") { "  • ${it.name}" } +
                if (images.size > 18) "\n  … и ещё ${images.size - 18}" else ""
        }
        log("Папка ${folder.name}: ${images.size} картинок")
    }

    private fun refreshAccounts() {
        accountBox.children.clear()
        val all = tokenStore.snapshot()
        if (all.isEmpty()) {
            accountBox.children += Label("Пусто. Добавь токен.").apply { styleClass.add("empty-label") }
        } else {
            all.keys.forEach { name ->
                accountBox.children += Label(name).apply { styleClass.add("account-item") }
            }
        }
    }

    private fun startMonitor() {
        object : AnimationTimer() {
            var last = 0L
            override fun handle(now: Long) {
                if (now - last < 1_000_000_000) return
                last = now
                try {
                    val s = stats.snapshot()
                    cpuLabel.text = "CPU: ${s.cpuPercent()}%"
                    ramLabel.text = "RAM: ${s.ramPercent()}% (${SystemStats.humanBytes(s.ramUsed())} / ${SystemStats.humanBytes(s.ramTotal())})"
                    diskLabel.text = "DISK: ${s.diskPercent()}%"
                } catch (_: Exception) {
                }
            }
        }.start()
    }

    private fun rememberAlbum(url: String) {
        val history = loadHistory().toMutableList()
        history.remove(url)
        history.add(0, url)
        while (history.size > 20) history.removeLast()
        historyFile.writeText(history.joinToString("\n"))
        albumCombo.items.setAll(history)
        albumCombo.editor.text = url
    }

    private fun loadHistory(): List<String> =
        if (historyFile.exists()) historyFile.readLines().filter { it.isNotBlank() }.distinct() else emptyList()

    private fun loadSettings() {
        albumCombo.items.setAll(loadHistory())
        if (!settingsFile.exists()) return
        val p = Properties()
        settingsFile.inputStream().use { p.load(it) }
        p.getProperty("last_video_path")?.let { cutTab.videoPathField.text = it }
        p.getProperty("last_output_folder")?.let { cutTab.outputPathField.text = it }
        p.getProperty("last_album_url")?.let {
            albumCombo.editor.text = it
            rememberAlbum(it)
        }
        p.getProperty("last_photos_folder")?.let {
            photosFolderField.text = it
            val f = File(it)
            if (f.isDirectory) scanPhotos(f)
        }
    }

    private fun saveSetting(key: String, value: String) {
        val p = Properties()
        if (settingsFile.exists()) settingsFile.inputStream().use { p.load(it) }
        p[key] = value
        settingsFile.outputStream().use { p.store(it, "G134 Open Studio") }
    }

    private fun log(msg: String) = logTab.addLog(msg)

    private fun alert(msg: String) {
        Platform.runLater {
            Alert(Alert.AlertType.INFORMATION, msg, ButtonType.OK).apply {
                headerText = null
                title = "G134"
                showAndWait()
            }
        }
    }
}

fun main() {
    Application.launch(MainApp::class.java)
}
