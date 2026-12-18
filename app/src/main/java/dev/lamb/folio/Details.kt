package dev.lamb.folio

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.*
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.*

private val periods = linkedMapOf("1h" to "1Ч", "4h" to "4Ч", "1d" to "1Д",
    "7d" to "7Д", "1m" to "1М", "1y" to "1Г")

@Composable fun Logo(s: String) {
    Image(painterResource(when(s) {
        "BTC" -> R.drawable.btc
        "ETH" -> R.drawable.eth
        "SOL" -> R.drawable.sol
        "BNB" -> R.drawable.bnb
        "USDT" -> R.drawable.usdt
        else -> R.drawable.usdc
    }),null, Modifier.size(36.dp))
}

@Composable fun PrivacyButton(hidden: Boolean, onClick: () -> Unit) {
    IconButton(onClick,modifier=Modifier.semantics { contentDescription = if(hidden) "Показать баланс" else "Скрыть баланс" }) {
        Canvas(Modifier.size(23.dp)) {
            val line = androidx.compose.ui.graphics.drawscope.Stroke(1.6.dp.toPx())
            drawOval(muted,Offset(0f,size.height*.2f),androidx.compose.ui.geometry.Size(size.width,size.height*.6f),style=line)
            drawCircle(muted,4.dp.toPx())
            if(hidden) drawLine(muted,Offset.Zero,Offset(size.width,size.height),2.dp.toPx())
        }
    }
}

private data class Quote(val time: Long, val price: Double)

@Composable fun Details(vm: Portfolio, symbol: String, close: () -> Unit) {
    BackHandler(onBack=close)
    var period by remember { mutableStateOf("1d") }
    var attempt by remember { mutableIntStateOf(0) }
    var points by remember(period,attempt) { mutableStateOf(emptyList<Quote>()) }
    var failed by remember(period,attempt) { mutableStateOf(false) }
    var selected by remember(period,attempt) { mutableStateOf<Int?>(null) }
    LaunchedEffect(period,attempt) {
        try {
            val rows = vm.history(symbol,period).getJSONArray("points")
            points = List(rows.length()) { i ->
                val row = rows.getJSONArray(i)
                Quote(row.getLong(0)*1000, row.getDouble(1))
            }
            failed = points.size < 2
        } catch(e: Exception) { failed = true }
    }
    Surface(Modifier.fillMaxSize(),color=bg) {
        Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(horizontal=18.dp)) {
            Row(verticalAlignment=Alignment.CenterVertically) {
                TextButton(close) { Text("‹  Назад",fontSize=16.sp) }
                Spacer(Modifier.weight(1f))
                Text("Kraken  /  USD",color=muted)
            }
            Row(verticalAlignment=Alignment.CenterVertically) {
                Logo(symbol)
                Spacer(Modifier.width(10.dp))
                Heading(coins.getValue(symbol)+" · "+symbol)
            }
            Row(Modifier.fillMaxWidth().padding(vertical=14.dp)) {
                periods.forEach { (id,label) ->
                    Text(label,Modifier.weight(1f).background(if(period==id) gold else bg,RoundedCornerShape(9.dp))
                        .clickable { period=id }.padding(vertical=10.dp),
                        textAlign=androidx.compose.ui.text.style.TextAlign.Center,
                        color=if(period==id) bg else muted,fontWeight=FontWeight.Bold)
                }
            }
            if(failed) {
                Text("Нет данных за этот период. Проверь подключение к интернету.")
                TextButton({attempt++}) {Text("Повторить")}
            } else if(points.size<2) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
            } else {
                val index = selected ?: points.lastIndex
                val now = points[index]
                val prices = points.map { it.price }
                val delta = now.price - prices.first()
                val tint = if(delta>=0) green else red
                val decimals = if(prices.first()<2) 5 else 2
                fun format(p: Double) = String.format(Locale.US,"%,."+decimals+"f",p)
                fun date(i: Int, pattern: String) = SimpleDateFormat(pattern,Locale.US).format(Date(points[i].time))
                val hi = prices.max()
                val lo = prices.min()
                Text("$"+format(now.price),fontSize=33.sp,fontWeight=FontWeight.Bold)
                Text((if(delta>=0) "+$" else "−$")+format(abs(delta))+
                    String.format(Locale.US,"    %+.2f%%",delta/prices.first()*100),color=tint,fontSize=18.sp)
                Text(date(index,"dd.MM.yyyy  HH:mm")+"  ·  местное время",color=muted,fontSize=13.sp)
                Spacer(Modifier.height(24.dp))
                Row(Modifier.fillMaxWidth().height(238.dp)) {
                    Box(Modifier.weight(1f).fillMaxHeight().pointerInput(points) {
                        fun pick(x: Float) {
                            selected = (x/size.width * points.lastIndex).roundToInt().coerceIn(0,points.lastIndex)
                        }
                        detectDragGesturesAfterLongPress(onDragStart={pick(it.x)},
                            onDragEnd={selected=null},onDragCancel={selected=null}) { change,_ ->
                            change.consume()
                            pick(change.position.x)
                        }
                    }) {
                        Canvas(Modifier.matchParentSize()) {
                            for(i in 0..4) {
                                val y=size.height*(.06f+.22f*i)
                                drawLine(panel,Offset(0f,y),Offset(size.width,y),1.dp.toPx())
                            }
                        }
                        Chart(prices,if(prices.last()>=prices.first()) green else red,Modifier.matchParentSize())
                        Canvas(Modifier.matchParentSize()) {
                            val x=size.width*index/points.lastIndex
                            val y=size.height*(.94f-.88f*((now.price-lo)/(hi-lo).coerceAtLeast(1e-10)).toFloat())
                            if(selected!=null) drawLine(muted,Offset(x,0f),Offset(x,size.height),1.dp.toPx())
                            drawCircle(gold,4.dp.toPx(),Offset(x,y))
                        }
                    }
                    Column(Modifier.fillMaxHeight().padding(start=10.dp,top=6.dp,bottom=6.dp),
                        verticalArrangement=Arrangement.SpaceBetween,horizontalAlignment=Alignment.End) {
                        for(i in 0..4) Text(format(hi-(hi-lo)*i/4),color=muted,fontSize=11.sp)
                    }
                }
                Row(Modifier.fillMaxWidth().padding(end=46.dp).padding(vertical=8.dp),horizontalArrangement=Arrangement.SpaceBetween) {
                    val pattern=when(period){"1h","4h","1d" -> "HH:mm";"1y" -> "MM.yy";else -> "dd.MM"}
                    for(i in 0..3) Text(date(points.lastIndex*i/3,pattern),color=muted,fontSize=12.sp)
                }
                Text("Удерживай график и веди пальцем, чтобы увидеть цену. Изменение считается от начала периода.",
                    color=muted,fontSize=14.sp,modifier=Modifier.padding(vertical=20.dp))
                HorizontalDivider(color=panel)
                Text("Минимум   $"+format(lo)+"\nМаксимум   $"+format(hi),modifier=Modifier.padding(vertical=14.dp))
            }
        }
    }
}

