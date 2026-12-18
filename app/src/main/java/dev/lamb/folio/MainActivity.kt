package dev.lamb.folio

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.lifecycle.viewmodel.compose.viewModel
import org.json.JSONObject
import java.util.Locale
import java.text.SimpleDateFormat
import java.util.Date

val gold = Color(0xFFFFB62E)
val muted = Color(0xFFA3AAB8)
val bg = Color(0xFF101216)
val panel = Color(0xFF1C1F26)
val green = Color(0xFF35D4A0)
val red = Color(0xFFFF7883)
val coins = linkedMapOf("BTC" to "Bitcoin","ETH" to "Ethereum","SOL" to "Solana",
    "BNB" to "BNB","USDT" to "Tether","USDC" to "USD Coin")
fun money(v: Double?) = if (v == null) "—" else "$" + String.format(Locale.US,"%,.2f",v)
fun short(s: String) = s.take(7) + "…" + s.takeLast(5)
fun Double.units() = toBigDecimal().setScale(if (this < 0.000001) 10 else 6, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()

class MainActivity : ComponentActivity() {
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        enableEdgeToEdge(statusBarStyle = androidx.activity.SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary=gold, onPrimary=bg,
                background=bg, surface=panel, onBackground=Color.White)) { Home() }
        }
    }
}

@Composable fun Chart(points: List<Double>, color: Color, modifier: Modifier) {
    Canvas(modifier) {
        if (points.size < 2) return@Canvas
        val low = points.min()
        val span = (points.max()-low).coerceAtLeast(1e-10)
        val line = Path()
        points.forEachIndexed { i, p ->
            val x = i * size.width / points.lastIndex
            val y = size.height * (0.94f - 0.88f*((p-low)/span).toFloat())
            if(i==0) line.moveTo(x,y) else line.lineTo(x,y)
        }
        drawPath(line,color,style=Stroke(1.6.dp.toPx(),join=StrokeJoin.Round))
        line.lineTo(size.width,size.height)
        line.lineTo(0f,size.height)
        line.close()
        drawPath(line,Brush.verticalGradient(listOf(color.copy(.19f),Color.Transparent)))
    }
}

@Composable fun Heading(label: String) {
    Text(label,fontSize=21.sp,fontWeight=FontWeight.Bold,modifier=Modifier.padding(vertical=14.dp))
}

@Composable fun CoinRow(symbol: String, rate: JSONObject?, subtitle: String, value: Double?, hidden: Boolean = false, onClick: () -> Unit) {
    val h = rate?.optJSONArray("history")
    val prices = List(h?.length() ?: 0) { h!!.getDouble(it) }
    val change = if(prices.size > 24) (prices.last()/prices[prices.size-25]-1)*100 else null
    val tint = if ((change ?: 0.0)>=0) green else red
    Column(Modifier.fillMaxWidth().clickable(onClick=onClick).padding(vertical=14.dp)) {
        Row(verticalAlignment=Alignment.CenterVertically) {
            Logo(symbol)
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f)) {
                Text(symbol,fontWeight=FontWeight.Bold)
                Text(subtitle,color=muted,fontSize=12.sp)
            }
            Chart(prices,tint,Modifier.width(46.dp).height(32.dp))
            Column(Modifier.padding(start=7.dp).widthIn(min=92.dp), horizontalAlignment=Alignment.End) {
                Text(if(hidden) "••••" else money(value),fontWeight=FontWeight.SemiBold)
                Text(if(change==null) "—" else String.format(Locale.US,"%+.2f%%",change),
                    color=if(change==null) muted else tint,fontSize=12.sp)
            }
        }
    }
    HorizontalDivider(color=panel)
}

@Composable fun Home(vm: Portfolio = viewModel()) {
    var detail by remember { mutableStateOf<String?>(null) }
    val hidden = vm.hidden
    var tab by remember { mutableIntStateOf(0) }
    var edit by remember { mutableStateOf<Wallet?>(null) }
    var server by remember { mutableStateOf(false) }
    val wallets = vm.wallets
    val assets = wallets.flatMap { it.assets() }
    val partial = wallets.any { it.data.isBlank() || JSONObject(it.data).isNull("total") }
    val scroll = rememberScrollState()
    LaunchedEffect(tab) { scroll.scrollTo(0) }
    val names = listOf("Портфель","Кошельки","Рынок")
    detail?.let { Details(vm,it) {detail=null}; return }
    Surface(color=bg) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal=20.dp)) {
            Row(verticalAlignment=Alignment.CenterVertically) {
                Text("Crypto",fontSize=23.sp,fontWeight=FontWeight.Bold)
                Text("Folio",color=gold,fontSize=23.sp,fontWeight=FontWeight.Bold)
                Spacer(Modifier.weight(1f))
                TextButton({vm.refresh()},enabled=!vm.busy){Text("Обновить")}
                TextButton({server=true},enabled=!vm.busy){Text("Сервер")}
            }
            if(vm.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            Column(Modifier.weight(1f).verticalScroll(scroll)) {
                if(vm.message.isNotEmpty()) Text(vm.message,color=gold,fontSize=13.sp,modifier=Modifier.padding(vertical=10.dp))
                if(vm.demo) Row(verticalAlignment=Alignment.CenterVertically) {
                    Text("Демо · публичные адреса",color=gold,modifier=Modifier.weight(1f))
                    TextButton({vm.switchDemo();tab=0},enabled=!vm.busy){Text("Выйти")}
                }
                if(tab==0) {
                    Spacer(Modifier.height(22.dp))
                    Row(verticalAlignment=Alignment.CenterVertically) { Text("Стоимость портфеля  /  USD",color=muted); PrivacyButton(hidden,vm::toggleVisibility) }
                    Text(if(hidden) "••••••" else money(if(partial || wallets.isEmpty()) null else assets.sumOf { it.usd ?: 0.0 }),
                        fontSize=36.sp,fontWeight=FontWeight.Bold,modifier=Modifier.padding(vertical=6.dp))
                    val date = wallets.mapNotNull { if(it.data.isBlank()) null else JSONObject(it.data).getLong("updated") }.minOrNull()
                    if(date!=null) Text("Данные от "+SimpleDateFormat("dd.MM · HH:mm",Locale.US).format(Date(date*1000)),color=muted,fontSize=13.sp)
                    if(partial) Text("Неполные данные. Проверь вкладку «Кошельки».",color=gold,fontSize=13.sp)
                    if(!hidden && assets.isNotEmpty() && !partial) {
                        Row(Modifier.fillMaxWidth().padding(vertical=18.dp).height(6.dp)) {
                            assets.groupBy { it.symbol }.entries.sortedByDescending { it.value.sumOf { a->a.usd!! } }.forEach { (s,rows) ->
                                Box(Modifier.weight(rows.sumOf { it.usd!! }.toFloat().coerceAtLeast(.00001f)).fillMaxHeight()
                                    .background(Color(listOf(0xFFF7931A,0xFF637DEC,0xFF7654CE,0xFFDCAB19,0xFF159D82,0xFF2676CA)[coins.keys.indexOf(s)])))
                            }
                        }
                    }
                }
                if(tab!=2 && !vm.demo) {
                    if(wallets.isEmpty()) {
                        Heading("Добавь первый адрес")
                        Text("Вставь публичный адрес Bitcoin, Solana или 0x. Для 0x проверим Ethereum и BNB Smart Chain.",color=muted)
                    }
                    Button({ edit=Wallet("","") },Modifier.fillMaxWidth().padding(vertical=18.dp).height(50.dp),
                        enabled=!vm.busy,shape=RoundedCornerShape(12.dp)) { Text("＋  Добавить кошелёк",fontWeight=FontWeight.Bold) }
                }
                if(!vm.demo && (wallets.isEmpty() || tab==1) && tab!=2) {
                    TextButton({vm.switchDemo();tab=0},Modifier.fillMaxWidth(),enabled=!vm.busy) {Text("Попробовать деморежим")}
                }
                if(tab==1) {
                    wallets.forEach { w ->
                        val json = JSONObject(w.data.ifBlank { "{}" })
                        Column(Modifier.fillMaxWidth().padding(bottom=12.dp).background(panel,RoundedCornerShape(14.dp))
                            .clickable(enabled=!vm.demo && !vm.busy){edit=w}.padding(16.dp)) {
                            Text(w.label.ifBlank { short(w.address) },fontWeight=FontWeight.Bold)
                            Text(short(w.address)+if(vm.demo) "" else "   ·   Изменить",color=gold,fontSize=13.sp)
                            if(hidden) Text("••••••") else if(w.data.isEmpty()) Text("Нет ответа",color=muted)
                            else if(json.isNull("total")) Text("Нет данных: "+json.getJSONArray("errors").join(", "),color=gold)
                            else Text(money(json.getDouble("total")),fontSize=21.sp)
                            if(!hidden) w.assets().forEach { Text(it.chain+" · "+it.amount.units()+" "+it.symbol,color=muted) }
                        }
                    }
                } else {
                    val market = tab==2 || wallets.isEmpty()
                    Heading(if(market) "Рынок" else "Мои активы")
                    Text("Стоимость в USD  ·  Изменение курса за 24 ч",color=muted,fontSize=12.sp)
                    if(market) coins.forEach { (s,name) ->
                        val rate=vm.rates.optJSONObject(s)
                        CoinRow(s,rate,name,rate?.getDouble("price")) { detail=s }
                    } else {
                        if(assets.isEmpty()) Text("Нет доступных активов",Modifier.padding(vertical=16.dp))
                        assets.groupBy { it.symbol }.forEach { (s,rows) ->
                            CoinRow(s,vm.rates.optJSONObject(s),if(hidden) "••••" else rows.sumOf { it.amount }.units(),
                                if(rows.any { it.usd==null }) null else rows.sumOf { it.usd!! },hidden) { detail=s }
                        }
                    }
                }
                Text("Поддерживаются BTC, ETH, BNB, SOL, USDT и USDC. Другие токены не включены.",color=muted,fontSize=12.sp,modifier=Modifier.padding(vertical=18.dp))
            }
            HorizontalDivider(color=panel)
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
                names.forEachIndexed { i,n -> TextButton({tab=i}) { Text(n,color=if(tab==i) gold else muted) } }
            }
        }
    }
    edit?.let { old ->
        var label by remember { mutableStateOf(old.label) }
        var address by remember { mutableStateOf(old.address) }
        val valid = DirectApi.chains(address).isNotEmpty()
        AlertDialog(onDismissRequest={edit=null},title={Text(if(old.address.isBlank()) "Новый кошелёк" else "Кошелёк")},
            text={Column {
                OutlinedTextField(label,{label=it.take(32)},label={Text("Название")},singleLine=true)
                OutlinedTextField(address,{address=it.trim()},label={Text("Публичный адрес")},readOnly=old.address.isNotBlank())
                Text("Публичный адрес получат узлы сетей или выбранный сервер. Не вводи приватный ключ или seed-фразу.",fontSize=13.sp,color=muted)
                if(old.address.isNotEmpty()) TextButton({vm.refresh(remove=old);edit=null}) {Text("Удалить из списка",color=red)}
            }},confirmButton={TextButton({
                vm.refresh(Wallet(if(address.startsWith("0x")) address.lowercase() else address,label.trim()))
                edit=null;tab=1
            },enabled=valid) {Text("Сохранить")}},dismissButton={TextButton({edit=null}){Text("Отмена")}})
    }
    if(server) {
        var url by remember { mutableStateOf(vm.endpoint) }
        AlertDialog(onDismissRequest={server=false},title={Text("Адрес API")},
            text={Column {
                OutlinedTextField(url,{url=it},singleLine=true,placeholder={Text("Напрямую")})
                if (vm.endpoint.isNotEmpty()) TextButton({vm.configure("");server=false}) { Text("Работать напрямую") }
                Text("По умолчанию запросы идут напрямую. Если сервер недоступен, приложение обратится к поставщикам данных.\nЛокально с adb reverse — http://127.0.0.1:8000",fontSize=13.sp)
            }},confirmButton={TextButton({vm.configure(url);server=false},
                enabled=url.matches(Regex("https://[a-zA-Z0-9.-]+(:[0-9]+)?/?|http://(10[.]0[.]2[.]2|127[.]0[.]0[.]1):[0-9]+/?"))){Text("Подключить")}},
            dismissButton={TextButton({server=false}){Text("Отмена")}})
    }
}




