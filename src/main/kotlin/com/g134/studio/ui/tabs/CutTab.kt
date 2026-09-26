package com.g134.studio.ui.tabs

import javafx.geometry.Insets
import javafx.scene.control.*
import javafx.scene.layout.HBox
import javafx.scene.layout.Priority
import javafx.scene.layout.VBox
import javafx.stage.DirectoryChooser
import javafx.stage.FileChooser
import javafx.stage.Stage

class CutTab(private val stage: Stage) : Tab("Нарезка") {
    val videoPathField = TextField().apply { promptText = "Видеофайл..." }
    val outputPathField = TextField().apply { promptText = "Папка для кадров..." }
    val frameCountField = TextField("0").apply { prefWidth = 90.0 }
    val allFramesCheck = CheckBox("Выдрать все кадры").apply { isSelected = true }
    val videoInfoLabel = Label("Сначала выбери ролик — Python/ffprobe расскажет, что внутри.")
    val progressBar = ProgressBar(0.0).apply { prefWidth = 900.0 }
    val statusLabel = Label("Готов")
    val startButton = Button("Начать нарезку").apply { styleClass.add("primary-btn") }
    val cancelButton = Button("Отмена").apply {
        styleClass.add("cancel-btn")
        isDisable = true
    }

    var onVideoChosen: ((String) -> Unit)? = null

    init {
        isClosable = false
        frameCountField.isDisable = true
        allFramesCheck.setOnAction { frameCountField.isDisable = allFramesCheck.isSelected }

        val pickVideo = Button("Выбрать").apply {
            styleClass.add("action-button")
            setOnAction {
                val chooser = FileChooser().apply {
                    title = "Видео"
                    extensionFilters += FileChooser.ExtensionFilter("Видео", "*.mp4", "*.mkv", "*.avi", "*.mov", "*.webm")
                }
                chooser.showOpenDialog(stage)?.let {
                    videoPathField.text = it.absolutePath
                    onVideoChosen?.invoke(it.absolutePath)
                }
            }
        }
        val pickOut = Button("Выбрать").apply {
            styleClass.add("action-button")
            setOnAction {
                DirectoryChooser().apply { title = "Кадры" }.showDialog(stage)?.let {
                    outputPathField.text = it.absolutePath
                }
            }
        }

        val videoRow = HBox(8.0, videoPathField, pickVideo).also { HBox.setHgrow(videoPathField, Priority.ALWAYS) }
        val outRow = HBox(8.0, outputPathField, pickOut).also { HBox.setHgrow(outputPathField, Priority.ALWAYS) }

        content = VBox(
            12.0,
            Label("Видео").apply { styleClass.add("section-title") },
            videoRow,
            videoInfoLabel.apply { styleClass.add("hint-label") },
            Label("Куда складывать кадры").apply { styleClass.add("section-title") },
            outRow,
            Label("Режим").apply { styleClass.add("section-title") },
            allFramesCheck,
            HBox(8.0, Label("Лимит кадров (0 = все):"), frameCountField),
            HBox(10.0, startButton, cancelButton),
            progressBar,
            statusLabel.apply { styleClass.add("status-label") }
        ).apply {
            padding = Insets(16.0)
            styleClass.add("card")
        }
    }

    fun maxFrames(): Int = if (allFramesCheck.isSelected) 0 else frameCountField.text.toIntOrNull() ?: 0
}
