package com.fersaiyan.cyanbridge.ai.hub

import android.os.Bundle
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.fersaiyan.cyanbridge.ui.nav.NavScreen

/** Additive settings screen; the existing glasses dashboard and BLE lifecycle are untouched. */
class AiHubDestination : NavScreen() {
    private val preferences by lazy { getSharedPreferences(PREFERENCES, MODE_PRIVATE) }
    private val secrets by lazy { AiHubSecrets(this) }

    private var selectedProvider by mutableStateOf(AiProviderId.GEMINI)
    private var geminiKey by mutableStateOf("")
    private var openAiKey by mutableStateOf("")
    private var anthropicKey by mutableStateOf("")
    private var systemPrompt by mutableStateOf(DEFAULT_PROMPT)
    private var status by mutableStateOf("API 키와 기본 프롬프트를 설정할 수 있습니다.")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        selectedProvider = runCatching {
            AiProviderId.valueOf(preferences.getString(KEY_PROVIDER, AiProviderId.GEMINI.name)!!)
        }.getOrDefault(AiProviderId.GEMINI)
        geminiKey = secrets.get(AiProviderId.GEMINI).orEmpty()
        openAiKey = secrets.get(AiProviderId.OPENAI).orEmpty()
        anthropicKey = secrets.get(AiProviderId.ANTHROPIC).orEmpty()
        systemPrompt = preferences.getString(KEY_PROMPT, DEFAULT_PROMPT) ?: DEFAULT_PROMPT

        setContent {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("M02S AI Hub", style = MaterialTheme.typography.headlineMedium)
                Text(
                    "안경 연결과 카메라·마이크 제어는 기존 모듈을 유지하고, AI 서비스만 선택해서 교체할 수 있도록 구성합니다.",
                    style = MaterialTheme.typography.bodyMedium,
                )

                Text("기본 AI 서비스", style = MaterialTheme.typography.titleMedium)
                AiProviderId.entries.forEach { provider ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = selectedProvider == provider,
                            onClick = { selectedProvider = provider },
                        )
                        Text(provider.displayName)
                    }
                }

                Text("API 키", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(
                    value = geminiKey,
                    onValueChange = { geminiKey = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Gemini API Key") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                )
                OutlinedTextField(
                    value = openAiKey,
                    onValueChange = { openAiKey = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("OpenAI API Key") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                )
                OutlinedTextField(
                    value = anthropicKey,
                    onValueChange = { anthropicKey = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Anthropic API Key") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                )

                Text("기본 시스템 프롬프트", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(
                    value = systemPrompt,
                    onValueChange = { systemPrompt = it },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 4,
                    label = { Text("AI에게 항상 적용할 지침") },
                )

                Button(
                    onClick = ::saveSettings,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("설정 저장")
                }
                OutlinedButton(
                    onClick = { finish() },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("닫기")
                }
                Text(status, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(8.dp))
            }
        }
    }

    private fun saveSettings() {
        runCatching {
            secrets.put(AiProviderId.GEMINI, geminiKey.trim())
            secrets.put(AiProviderId.OPENAI, openAiKey.trim())
            secrets.put(AiProviderId.ANTHROPIC, anthropicKey.trim())
            preferences.edit()
                .putString(KEY_PROVIDER, selectedProvider.name)
                .putString(KEY_PROMPT, systemPrompt)
                .apply()
            status = "설정을 저장했습니다. API 키는 Android Keystore 기반으로 암호화해 보관합니다."
        }.onFailure {
            status = "저장하지 못했습니다: ${it.localizedMessage ?: "알 수 없는 오류"}"
        }
    }

    private companion object {
        const val PREFERENCES = "m02s_ai_hub"
        const val KEY_PROVIDER = "selected_provider"
        const val KEY_PROMPT = "system_prompt"
        const val DEFAULT_PROMPT = "답변은 한국어로 간결하고 정확하게 해주세요. 보이는 사물이나 상황을 설명할 때 불확실한 내용은 추측이라고 밝혀주세요."
    }
}
