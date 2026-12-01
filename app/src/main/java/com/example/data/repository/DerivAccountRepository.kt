package com.example.data.repository

import com.example.data.model.DerivAccountStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Real-time Deriv WebSocket API bridge (wss://ws.derivws.com/websockets/v3?app_id=1089).
 * Authorizes with user-provided API token, syncs live account balance & open portfolio contracts.
 */
class DerivAccountRepository(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .pingInterval(25, TimeUnit.SECONDS)
        .build()
) {
    private val _accountStatus = MutableStateFlow(DerivAccountStatus())
    val accountStatus: StateFlow<DerivAccountStatus> = _accountStatus.asStateFlow()

    private var activeSocket: WebSocket? = null
    private var onBalanceUpdatedCallback: ((Double) -> Unit)? = null

    fun connectWithToken(
        apiToken: String,
        onBalanceUpdated: (Double) -> Unit
    ) {
        val cleanToken = apiToken.trim()
        if (cleanToken.isBlank()) {
            _accountStatus.value = DerivAccountStatus(
                errorMessage = "Enter a valid Deriv API Token to connect."
            )
            return
        }

        disconnect(clearError = false)
        onBalanceUpdatedCallback = onBalanceUpdated
        _accountStatus.value = DerivAccountStatus(isConnecting = true, errorMessage = null)

        val request = Request.Builder()
            .url("wss://ws.derivws.com/websockets/v3?app_id=1089")
            .build()

        activeSocket = httpClient.newWebSocket(
            request,
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    val authJson = JSONObject().apply {
                        put("authorize", cleanToken)
                    }
                    webSocket.send(authJson.toString())
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    handleMessage(webSocket, text)
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    _accountStatus.update {
                        it.copy(
                            isConnected = false,
                            isConnecting = false,
                            errorMessage = t.localizedMessage ?: "Deriv WebSocket connection failed"
                        )
                    }
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    _accountStatus.update {
                        it.copy(isConnected = false, isConnecting = false)
                    }
                }
            }
        )
    }

    private fun handleMessage(webSocket: WebSocket, text: String) {
        try {
            val json = JSONObject(text)
            if (json.has("error")) {
                val errMsg = json.optJSONObject("error")?.optString("message")
                    ?: "Deriv API authorization failed"
                _accountStatus.value = DerivAccountStatus(
                    isConnected = false,
                    isConnecting = false,
                    errorMessage = errMsg
                )
                return
            }

            when (json.optString("msg_type")) {
                "authorize" -> {
                    val auth = json.optJSONObject("authorize") ?: return
                    val balance = auth.optDouble("balance", 0.0)
                    val currency = auth.optString("currency", "USD")
                    val loginId = auth.optString("loginid", "")
                    val isVirtual = auth.optInt("is_virtual", 1) == 1

                    _accountStatus.value = DerivAccountStatus(
                        isConnected = true,
                        isConnecting = false,
                        loginId = loginId,
                        currency = currency,
                        balance = balance,
                        isVirtual = isVirtual,
                        lastSyncMillis = System.currentTimeMillis()
                    )
                    onBalanceUpdatedCallback?.invoke(balance)

                    // Subscribe to live balance updates and inspect open portfolio contracts
                    webSocket.send(JSONObject().apply {
                        put("balance", 1)
                        put("subscribe", 1)
                    }.toString())
                    webSocket.send(JSONObject().apply {
                        put("portfolio", 1)
                    }.toString())
                }

                "balance" -> {
                    val balObj = json.optJSONObject("balance") ?: return
                    val balance = balObj.optDouble("balance", 0.0)
                    val currency = balObj.optString("currency", "USD")
                    val loginId = balObj.optString("loginid", _accountStatus.value.loginId)
                    _accountStatus.update {
                        it.copy(
                            isConnected = true,
                            isConnecting = false,
                            loginId = loginId,
                            currency = currency,
                            balance = balance,
                            lastSyncMillis = System.currentTimeMillis()
                        )
                    }
                    onBalanceUpdatedCallback?.invoke(balance)
                }

                "portfolio" -> {
                    val portfolio = json.optJSONObject("portfolio") ?: return
                    val contracts = portfolio.optJSONArray("contracts")
                    val count = contracts?.length() ?: 0
                    val summary = if (contracts != null && count > 0) {
                        (0 until minOf(count, 3)).joinToString(" • ") { i ->
                            val c = contracts.getJSONObject(i)
                            val sym = c.optString("symbol", "DERIV")
                            val type = c.optString("contract_type", "POS")
                            val buyPrice = c.optDouble("buy_price", 0.0)
                            "$sym $type ($${"%.2f".format(buyPrice)})"
                        }
                    } else {
                        "No open Deriv contracts"
                    }
                    _accountStatus.update {
                        it.copy(
                            openPositionsCount = count,
                            openPositionsSummary = summary,
                            lastSyncMillis = System.currentTimeMillis()
                        )
                    }
                }
            }
        } catch (_: Exception) {
            // Ignore malformed socket frames
        }
    }

    fun refreshPortfolio() {
        activeSocket?.send(JSONObject().apply { put("portfolio", 1) }.toString())
    }

    fun disconnect(clearError: Boolean = true) {
        activeSocket?.close(1000, "User disconnected")
        activeSocket = null
        onBalanceUpdatedCallback = null
        _accountStatus.value = DerivAccountStatus(
            errorMessage = if (clearError) null else _accountStatus.value.errorMessage
        )
    }
}
