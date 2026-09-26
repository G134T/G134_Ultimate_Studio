package com.g134.studio.ui.dialogs

import com.g134.studio.vk.VkAuth
import javafx.geometry.Insets
import javafx.scene.Scene
import javafx.scene.control.*
import javafx.scene.layout.HBox
import javafx.scene.layout.VBox
import javafx.scene.web.WebView
import javafx.stage.Modality
import javafx.stage.Stage

class AddTokenDialog(
    private val owner: Stage,
    private val onSave: (String, String) -> Unit
) {
    fun show() {
        val dialog = Stage().apply {
            initOwner(owner)
            initModality(Modality.APPLICATION_MODAL)
            title = "Токен VK"
            width = 560.0
            height = 320.0
        }
        val nameField = TextField().apply { promptText = "Имя аккаунта, хоть 'батя'" }
        val tokenField = TextField().apply { promptText = "vk1.a.... или ссылка с access_token=" }
        val save = Button("Сохранить").apply {
            styleClass.add("primary-btn")
            setOnAction {
                val name = nameField.text.trim()
                val token = tokenField.text.trim()
                if (name.isEmpty() || token.isEmpty()) {
                    Alert(Alert.AlertType.WARNING, "Оба поля, без выебонов.").showAndWait()
                    return@setOnAction
                }
                onSave(name, token)
                dialog.close()
            }
        }
        val oauth = Button("Войти через VK").apply {
            styleClass.add("action-button")
            setOnAction {
                val picked = ChoiceDialog(VkAuth.APP_IDS.keys.first(), VkAuth.APP_IDS.keys).apply {
                    title = "Клиент VK"
                    headerText = "Каким приложением авторизуемся"
                }.showAndWait()
                if (picked.isEmpty) return@setOnAction
                val appId = VkAuth.APP_IDS[picked.get()] ?: return@setOnAction
                openOauth(dialog, appId) { token, userId ->
                    tokenField.text = token
                    if (nameField.text.isBlank()) {
                        nameField.text = if (userId != null) "user_$userId" else "acc_${token.take(6)}"
                    }
                }
            }
        }
        dialog.scene = Scene(
            VBox(
                10.0,
                Label("Имя"),
                nameField,
                Label("Токен"),
                tokenField,
                HBox(8.0, save, oauth)
            ).apply { padding = Insets(16.0) }
        ).also { it.stylesheets += javaClass.getResource("/styles/app.css")!!.toExternalForm() }
        dialog.showAndWait()
    }

    private fun openOauth(owner: Stage, appId: String, onToken: (String, Int?) -> Unit) {
        val stage = Stage().apply {
            initOwner(owner)
            title = "OAuth VK"
            width = 480.0
            height = 720.0
        }
        val web = WebView()
        web.engine.locationProperty().addListener { _, _, loc ->
            val extracted = VkAuth.extract(loc)
            if (extracted.token() != null) {
                onToken(extracted.token(), extracted.userId())
                stage.close()
            }
        }
        web.engine.load(VkAuth.authUrl(appId))
        stage.scene = Scene(web)
        stage.show()
    }
}
