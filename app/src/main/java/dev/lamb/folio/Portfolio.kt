package dev.lamb.folio

import android.app.Application
import android.content.Context
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.*
import kotlinx.coroutines.*
import org.json.JSONObject

@Entity
data class Wallet(@PrimaryKey val address: String, val label: String, val data: String = "")

@Dao
interface WalletDao {
    @Query("SELECT * FROM Wallet ORDER BY label") suspend fun list(): List<Wallet>
    @Upsert suspend fun save(wallet: Wallet)
    @Delete suspend fun remove(wallet: Wallet)
}

@Database(entities = [Wallet::class], version = 1, exportSchema = false)
abstract class WalletDb : RoomDatabase() { abstract fun wallets(): WalletDao }

data class Asset(val symbol: String, val chain: String, val amount: Double, val usd: Double?)
fun Wallet.assets(): List<Asset> {
    val rows = JSONObject(data.ifBlank { "{}" }).optJSONArray("assets") ?: return emptyList()
    return List(rows.length()) {
        val row = rows.getJSONObject(it)
        Asset(row.getString("symbol"), row.getString("chain"), row.getDouble("amount"),
            row.optDouble("usd").takeIf(Double::isFinite))
    }
}

class Portfolio(app: Application) : AndroidViewModel(app) {
    private val dao = Room.databaseBuilder(app, WalletDb::class.java, "folio.db").build().wallets()
    private val prefs = app.getSharedPreferences("server", Context.MODE_PRIVATE)
    var endpoint by mutableStateOf(prefs.getString("url", "").orEmpty().takeUnless { it == "http://127.0.0.1:8000" && !prefs.contains("modeSelected") }.orEmpty())
        private set
    var wallets by mutableStateOf(emptyList<Wallet>())
        private set
    var rates by mutableStateOf(JSONObject(prefs.getString("market", "{}")!!))
        private set
    var busy by mutableStateOf(false)
    var message by mutableStateOf("")

    var demo by mutableStateOf(false)
        private set
    var hidden by mutableStateOf(prefs.getBoolean("hidden", false))
        private set
    fun toggleVisibility() {
        hidden = !hidden
        prefs.edit().putBoolean("hidden", hidden).apply()
    }

    private val samples = listOf(
        Wallet("1A1zP1eP5QGefi2DMPTfTL5SLmv7DivfNa", "Bitcoin Genesis"),
        Wallet("0xd8da6bf26964af9d7eed9e03e53415d37aa96045", "vitalik.eth"),
        Wallet("44P5Ct5JkPz76Rs2K6juC65zXMpFRDrHatxcASJ4Dyra", "Wintermute · Solana")
    )
    fun switchDemo() {
        if (busy) return
        demo = !demo
        wallets = if (demo) samples else emptyList()
        refresh()
    }

    suspend fun history(symbol: String, period: String) = withContext(Dispatchers.IO) {
        fromServer("/history/$symbol/$period") ?: DirectApi.history(symbol,period)
    }
    init { refresh() }

    fun configure(url: String) {
        endpoint = url.trim().trimEnd('/')
        prefs.edit().putString("url", endpoint).putBoolean("modeSelected",true).apply()
        refresh()
    }

    private fun fromServer(path: String, address: String? = null): JSONObject? {
        val base = endpoint
        if (base.isBlank()) return null
        return runCatching {
            val body = address?.let { JSONObject().put("address", it) }
            JSONObject(fetchJson(base + path, body))
        }.getOrNull()
    }

    fun refresh(add: Wallet? = null, remove: Wallet? = null) {
        if (busy) return
        busy = true
        message = ""
        viewModelScope.launch {
            try {
                if (demo && (remove != null || add != null)) return@launch
                remove?.let { dao.remove(it) }
                add?.let { w ->
                    val old = dao.list().find { it.address == w.address }
                    dao.save(w.copy(data = old?.data.orEmpty()))
                }
                if (!demo) wallets = dao.list()
                if (remove != null) return@launch
                val market = async(Dispatchers.IO) {
                    fromServer("/market") ?: runCatching { DirectApi.market() }.getOrNull()
                }
                val results = wallets.map { w -> async(Dispatchers.IO) {
                    runCatching {
                        val data = fromServer("/portfolio", w.address) ?: DirectApi.portfolio(w.address, market)
                        data.getJSONArray("assets")
                        w.copy(data = data.toString())
                    }.getOrNull()
                } }.awaitAll()
                val fresh = market.await()
                if (fresh != null) {
                    rates = fresh
                    prefs.edit().putString("market", fresh.toString()).apply()
                }
                if (demo) {
                    wallets = wallets.mapIndexed { i, w -> results[i] ?: w }
                } else {
                    results.filterNotNull().forEach { dao.save(it) }
                    wallets = dao.list()
                }
                if (fresh == null || fresh.length() < 6 || results.any { it == null })
                    message = "Не все данные обновлены. Проверь адреса и интернет. Сохранённые значения могут устареть."
            } catch (e: Exception) {
                message = "Не удалось обновить данные"
            } finally { busy = false }
        }
    }
}




