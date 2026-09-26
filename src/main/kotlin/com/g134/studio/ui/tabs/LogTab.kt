package com.g134.studio.ui.tabs

import javafx.application.Platform
import javafx.geometry.Insets
import javafx.scene.control.Button
import javafx.scene.control.Tab
import javafx.scene.control.TextArea
import javafx.scene.layout.BorderPane
import javafx.scene.layout.HBox
import java.time.LocalTime
import java.time.format.DateTimeFormatter

class LogTab : Tab("Журнал") {
    private val area = TextArea().apply {
        isEditable = false
        isWrapText = true
        styleClass.add("text-area")
    }

    init {
        isClosable = false
        val clear = Button("Очистить").apply {
            styleClass.add("action-button")
            setOnAction { area.clear() }
        }
        content = BorderPane().apply {
            padding = Insets(12.0)
            top = HBox(8.0, clear).apply { padding = Insets(0.0, 0.0, 8.0, 0.0) }
            center = area
        }
    }

    fun addLog(message: String) {
        val stamp = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss"))
        val line = "[$stamp] $message"
        if (Platform.isFxApplicationThread()) {
            area.appendText(line + "\n")
        } else {
            Platform.runLater { area.appendText(line + "\n") }
        }
    }
}
