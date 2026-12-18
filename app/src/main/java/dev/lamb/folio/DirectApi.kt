package dev.lamb.folio

import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject
import java.math.BigDecimal
import java.math.BigInteger
import java.net.HttpURLConnection
import java.net.URL

internal fun fetchJson(url: String, body: JSONObject? = null): String {
    val conn = URL(url).openConnection() as HttpURLConnection
    try {
        conn.connectTimeout = 5000
        conn.readTimeout = 12000
        conn.instanceFollowRedirects = false
        conn.setRequestProperty("User-Agent", "CryptoFolio/1.0")
        if (body != null) {
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json")
            conn.outputStream.use { it.write(body.toString().toByteArray()) }
        }
        check(conn.responseCode == 200) { "HTTP ${conn.responseCode} on ${conn.url.host}" }
        return conn.inputStream.bufferedReader().use { it.readText() }
    } finally { conn.disconnect() }
}

internal object DirectApi {
    private val symbols = listOf("BTC", "ETH", "BNB", "SOL", "USDT", "USDC")
    private val periods = mapOf("1h" to (1 to 60), "4h" to (1 to 240), "1d" to (5 to 288),
        "7d" to (60 to 168), "1m" to (240 to 180), "1y" to (1440 to 365))

    private fun candles(symbol: String, period: String): JSONArray {
        val (interval, count) = periods.getValue(period)
        val pair = if (symbol == "BTC") "XBT" else symbol
        val result = JSONObject(fetchJson("https://api.kraken.com/0/public/OHLC?pair=${pair}USD&interval=$interval"))
            .getJSONObject("result")
        val rows = result.getJSONArray(result.keys().asSequence().first { it != "last" })
        require(rows.length() > count)
        return JSONArray().apply {
            for (i in rows.length() - count - 1 until rows.length()) {
                val row = rows.getJSONArray(i)
                put(JSONArray().put(row.getLong(0)).put(row.getDouble(4).also { require(it > 0) }))
            }
        }
    }

    fun history(symbol: String, period: String) = JSONObject().put("points", candles(symbol, period))

    suspend fun market(): JSONObject = coroutineScope {
        val rates = JSONObject()
        runCatching {
            val rows = JSONArray(fetchJson("https://api.coingecko.com/api/v3/coins/markets?vs_currency=usd" +
                "&ids=bitcoin,ethereum,solana,binancecoin,tether,usd-coin&sparkline=true"))
            for (i in 0 until rows.length()) {
                val row = rows.getJSONObject(i)
                val price = row.getDouble("current_price")
                val history = row.getJSONObject("sparkline_in_7d").getJSONArray("price").put(price)
                rates.put(row.getString("symbol").uppercase(), JSONObject().put("price", price).put("history", history))
            }
        }
        symbols.filterNot { rates.has(it) }.map { symbol ->
            async {
                symbol to runCatching {
                    val points = candles(symbol, "7d")
                    val values = JSONArray()
                    for (i in 0 until points.length()) values.put(points.getJSONArray(i).getDouble(1))
                    JSONObject().put("price", values.getDouble(values.length()-1)).put("history", values)
                }.getOrNull()
            }
        }.awaitAll().forEach { (symbol, quote) -> if (quote != null) rates.put(symbol, quote) }
        check(rates.length() > 0)
        rates
    }

    private data class Network(val url: String, val usdt: String, val usdc: String, val decimals: Int)
    private val networks = mapOf(
        "ETH" to Network("https://ethereum-rpc.publicnode.com",
            "0xdAC17F958D2ee523a2206206994597C13D831ec7", "0xA0b86991c6218b36c1d19D4a2e9Eb0cE3606eB48", 6),
        "BNB" to Network("https://bsc-rpc.publicnode.com",
            "0x55d398326f99059fF775485246999027B3197955", "0x8AC76a51cc950d9822D68b83fE1Ad97B32Cd580d", 18),
        "SOL" to Network("https://api.mainnet-beta.solana.com",
            "Es9vMFrzaCERmJfrF4H2FYD4KCoNkY11McCe8BenwNYB", "EPjFWdd5AufqSSqeM2qN1xzybapC8G4wEGGkZwyTDt1v", 6)
    )

    fun chains(address: String): List<String> {
        if (address.matches(Regex("0x[0-9a-fA-F]{40}"))) return listOf("ETH", "BNB")
        if (address.matches(Regex("bc1[ac-hj-np-z02-9]{11,87}"))) return listOf("BTC")
        if (address.length !in 26..44) return emptyList()
        val alphabet = "123456789ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz"
        var n = BigInteger.ZERO
        for (c in address) {
            val digit = alphabet.indexOf(c)
            if (digit < 0) return emptyList()
            n = n * BigInteger.valueOf(58) + BigInteger.valueOf(digit.toLong())
        }
        val size = (n.bitLength()+7)/8 + address.takeWhile { it == '1' }.length
        if (size == 32) return listOf("SOL")
        if (size == 25 && address.first() in "13") return listOf("BTC")
        return emptyList()
    }

    private fun amount(address: String, chain: String, symbol: String): BigDecimal {
        if (chain == "BTC") {
            val data = JSONObject(fetchJson("https://blockstream.info/api/address/$address")).getJSONObject("chain_stats")
            return BigDecimal.valueOf(data.getLong("funded_txo_sum") - data.getLong("spent_txo_sum"), 8)
        }
        val network = networks.getValue(chain)
        fun rpc(method: String, vararg params: Any): Any {
            val body = JSONObject().put("jsonrpc","2.0").put("id",1).put("method",method)
                .put("params",JSONArray(params.toList()))
            return JSONObject(fetchJson(network.url, body)).get("result")
        }
        val token = if (symbol == "USDT") network.usdt else network.usdc
        if (chain == "SOL") {
            if (symbol == chain) return BigDecimal.valueOf((rpc("getBalance",address) as JSONObject).getLong("value"), 9)
            val accounts = (rpc("getTokenAccountsByOwner", address, JSONObject().put("mint",token),
                JSONObject().put("encoding","jsonParsed")) as JSONObject).getJSONArray("value")
            return (0 until accounts.length()).sumOf { i ->
                accounts.getJSONObject(i).getJSONObject("account").getJSONObject("data")
                    .getJSONObject("parsed").getJSONObject("info").getJSONObject("tokenAmount")
                    .getString("amount").toBigDecimal()
            }.movePointLeft(network.decimals)
        }
        val hex = if (symbol == chain) rpc("eth_getBalance", address, "latest") else {
            // ERC-20 balanceOf(address): method selector and a 32-byte ABI argument.
            val call = JSONObject().put("to", token).put("data", "0x70a08231" + address.drop(2).padStart(64,'0'))
            rpc("eth_call", call, "latest")
        }
        return BigDecimal(BigInteger((hex as String).removePrefix("0x"),16), if (symbol == chain) 18 else network.decimals)
    }

    suspend fun portfolio(address: String, market: Deferred<JSONObject?>): JSONObject = coroutineScope {
        val chains = chains(address)
        val balances = chains.flatMap { chain ->
            val tokens = if (chain == "BTC") listOf(chain) else listOf(chain,"USDT","USDC")
            tokens.map { symbol -> async {
                Triple(chain, symbol, runCatching { amount(address,chain,symbol) }.getOrNull())
            } }
        }.awaitAll()
        check(balances.any { it.third != null })
        val rates = market.await()
        val assets = JSONArray()
        val errors = JSONArray()
        var total = BigDecimal.ZERO
        for ((chain, symbol, value) in balances) {
            if (value == null) {
                errors.put("$chain/$symbol")
                continue
            }
            if (value.signum() == 0) continue
            val price = rates?.optJSONObject(symbol)?.getDouble("price")
            val usd = price?.let { value * BigDecimal.valueOf(it) }
            if (usd == null) errors.put("$symbol/USD") else total += usd
            assets.put(JSONObject().put("chain", chain).put("symbol", symbol)
                .put("amount",value.toPlainString()).put("usd",usd ?: JSONObject.NULL))
        }
        JSONObject().put("assets",assets).put("errors",errors).put("chains",JSONArray(chains))
            .put("total",if (errors.length() == 0) total else JSONObject.NULL)
            .put("updated",System.currentTimeMillis()/1000)
    }
}
