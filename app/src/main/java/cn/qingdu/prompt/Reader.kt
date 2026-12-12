package cn.qingdu.prompt

import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.*
import kotlin.math.roundToInt

@Composable
fun Reader(app: MainActivity, script: Script) {
    val store=app.store
    val p=store.prefs
    val wide=androidx.compose.ui.platform.LocalConfiguration.current.orientation==android.content.res.Configuration.ORIENTATION_LANDSCAPE
    val saved=if(wide) p.landscape else p.portrait
    // Both drafts live as long as the reader, including when rotation reuses
    // the same AndroidView. Only commit them together on Done.
    var drafts by remember { mutableStateOf<Map<Boolean,Frame>?>(null) }
    var drawing by remember { mutableStateOf(false) }
    val f=drafts?.get(wide)
    fun updateFrame(value: Frame) {
        drafts=drafts?.plus(wide to value)
    }
    var full by remember { mutableStateOf(false) }
    var running by remember { mutableStateOf(false) }
    var countdown by remember { mutableIntStateOf(0) }
    var progress by remember { mutableFloatStateOf(store.progress(script.id)) }
    var quick by remember { mutableStateOf("") }
    val view=remember { PromptView(app,script,progress).apply {
        status={f,r,c->progress=f;running=r;countdown=c}
    } }
    val controller=remember { WindowCompat.getInsetsController(app.window,app.window.decorView) }
    DisposableEffect(Unit) {
        app.player=view
        app.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        controller.isAppearanceLightStatusBars=false
        controller.isAppearanceLightNavigationBars=false
        onDispose {
            app.player=null
            view.pause()
            store.mark(script.id,view.fraction)
            app.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            controller.show(WindowInsetsCompat.Type.systemBars())
            controller.isAppearanceLightStatusBars=true
            controller.isAppearanceLightNavigationBars=true
        }
    }
    LaunchedEffect(full) {
        controller.systemBarsBehavior=WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if(full) controller.hide(WindowInsetsCompat.Type.systemBars()) else controller.show(WindowInsetsCompat.Type.systemBars())
    }
    fun close() {
        when {
            drafts!=null -> drafts=null
            quick!="" -> quick=""
            full -> full=false
            else -> app.reading=null
        }
    }
    BackHandler { close() }
    SideEffect { view.enabledKeys=f==null }
    Column(Modifier.fillMaxSize().background(if(full) p.palette.background else Night).safeDrawingPadding(),
        horizontalAlignment=Alignment.CenterHorizontally) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val compact=maxHeight<495.dp
            val bar=if(compact) 48.dp else 62.dp
            val controls=if(compact) 100.dp else 192.dp
            Column(Modifier.fillMaxSize()) {
                if(!full) Row(Modifier.fillMaxWidth().height(bar).padding(horizontal=8.dp),verticalAlignment=Alignment.CenterVertically) {
                    IconButton({ close() }) { Icon(if(f==null) Icons.AutoMirrored.Filled.ArrowBack else Icons.Default.Close,app.getString(R.string.back),tint=Light) }
                    OneLine(if(f!=null) app.getString(R.string.frame_title) else script.name(app),Modifier.weight(1f).padding(horizontal=6.dp),17,Light,FontWeight.SemiBold)
                    if(f!=null) {
                        TextButton({ drawing=false;updateFrame(Frame()) }) { Text(app.getString(R.string.reset_frame),color=Muted) }
                        TextButton({
                            drafts?.let { store.change(p.copy(portrait=it.getValue(false),landscape=it.getValue(true))) }
                            drafts=null
                        }) { Text(app.getString(R.string.done),color=Mint,fontSize=16.sp) }
                    } else {
                        IconButton({view.pause();app.settings=true},Modifier.semantics { contentDescription=app.getString(R.string.settings) }) { Symbol(Mark.Tune,Light) }
                        IconButton({quick=""; full=true; if(!running) view.toggle()},Modifier.semantics { contentDescription=app.getString(R.string.fullscreen) }) { Symbol(Mark.Full,Light) }
                    }
                }
                Box(Modifier.weight(1f).fillMaxWidth().background(p.palette.background),contentAlignment=Alignment.Center) {
                    AndroidView(factory={view},modifier=Modifier.fillMaxSize(),update={
                        it.resized={ value -> updateFrame(value) }
                        it.selectionFinished={ drawing=false }
                        it.configure(p,f?:saved,f!=null,f!=null && drawing)
                    })
                    if(countdown>0) Box(Modifier.size(104.dp).background(Color(0xEE203A34),CircleShape),contentAlignment=Alignment.Center) {
                        Text("$countdown",fontSize=54.sp,fontWeight=FontWeight.Bold,color=Mint)
                    }
                    if(full && !running) {
                        Row(Modifier.align(Alignment.BottomCenter).padding(14.dp)
                            .clip(CircleShape).background(Panel).padding(6.dp),
                            verticalAlignment=Alignment.CenterVertically) {
                            Button({view.toggle()},colors=ButtonDefaults.buttonColors(containerColor=Mint,contentColor=Ink),
                                contentPadding=PaddingValues(horizontal=14.dp)) {
                                Icon(Icons.Default.PlayArrow,null)
                                Text(if(progress>=1f)app.getString(R.string.replay) else app.getString(R.string.resume))
                            }
                            TextButton({full=false},contentPadding=PaddingValues(horizontal=12.dp)) {
                                Symbol(Mark.ExitFull,Light,19)
                                Spacer(Modifier.width(6.dp))
                                Text(app.getString(R.string.exit_full),color=Light)
                            }
                        }
                    }
                }
                if(!full) {
                    Column(Modifier.fillMaxWidth().height(controls).clip(RoundedCornerShape(topStart=24.dp,topEnd=24.dp)).background(Panel)
                        .padding(horizontal=16.dp),verticalArrangement=Arrangement.SpaceEvenly,horizontalAlignment=Alignment.CenterHorizontally) {
                        if(f!=null) {
                            val dimensions=app.getString(R.string.dimensions, (f.width*100).roundToInt(),(f.height*100).roundToInt())
                            if(!compact) OneLine(dimensions,size=16,color=Mint)
                            val help=when {
                                drawing -> app.getString(R.string.draw_hint)
                                f==Frame() -> app.getString(R.string.full_drag_hint)
                                else -> app.getString(R.string.resize_hint)
                            }
                            Text(help,color=Light,fontSize=13.sp,lineHeight=17.sp,maxLines=2,
                                textAlign=androidx.compose.ui.text.style.TextAlign.Center)
                            Row(horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                                TextButton({drawing=!drawing},Modifier.weight(1.28f)
                                    .background(if(drawing) Mint else Color.Transparent,CircleShape)
                                    .border(1.dp,Mint,CircleShape),contentPadding=PaddingValues(0.dp)) {
                                    OneLine(if(drawing)app.getString(R.string.cancel_draw) else app.getString(R.string.draw),size=13,color=if(drawing) Ink else Mint)
                                }
                                val presets=listOf(app.getString(R.string.full) to Frame(),app.getString(R.string.top) to Frame(.06f,.01f,.94f,.42f),
                                    app.getString(R.string.center_frame) to Frame(.1f,.26f,.9f,.74f),app.getString(R.string.narrow) to Frame(.2f,.04f,.8f,.96f))
                                presets.forEach { (name,value) ->
                                    val selected=!drawing && f==value
                                    TextButton({drawing=false;updateFrame(value)},Modifier.weight(1f).background(if(selected) Mint else Color(0xff2e3c39),CircleShape),
                                        contentPadding=PaddingValues(0.dp)) {
                                        OneLine(name,size=12,color=if(selected) Ink else Light)
                                    }
                                }
                            }
                        } else {
                            val total=script.count*60f/p.speed
                            if(quick.isNotEmpty()) {
                                val speed=quick=="speed"
                                Row(Modifier.height(44.dp),verticalAlignment=Alignment.CenterVertically) {
                                    OneLine(if(speed)app.getString(R.string.speed_value, p.speed) else app.getString(R.string.size_value, p.font),size=14,color=Mint)
                                    Slider(if(speed)p.speed.toFloat() else p.font.toFloat(),{
                                        store.change(if(speed) p.copy(speed=it.toInt()) else p.copy(font=it.toInt()))
                                    },Modifier.weight(1f).padding(horizontal=10.dp),valueRange=if(speed) 40f..600f else 16f..80f,
                                        colors=SliderDefaults.colors(thumbColor=Mint,activeTrackColor=Mint,inactiveTrackColor=Sub))
                                    IconButton({quick=""}) { Icon(Icons.Default.Check,app.getString(R.string.done),tint=Mint) }
                                }
                            } else Row(Modifier.height(42.dp),verticalAlignment=Alignment.CenterVertically) {
                                OneLine(clock(total*progress),size=13,color=Mint)
                                Slider(progress,{view.seek(it)},Modifier.weight(1f).padding(horizontal=12.dp),
                                    colors=SliderDefaults.colors(thumbColor=Mint,activeTrackColor=Mint,inactiveTrackColor=Color(0xff455551)))
                                OneLine(clock(kotlin.math.ceil(total)),size=13,color=Muted)
                            }
                            @Composable fun playback(m:Modifier) {
                                Row(m,verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceEvenly) {
                                    Quick(app.getString(R.string.speed),app.getString(R.string.speed_value, p.speed),quick=="speed") { quick=if(quick=="speed")"" else "speed" }
                                    FilledIconButton({view.toggle()},Modifier.size(if(compact) 50.dp else 66.dp).semantics {
                                        contentDescription=if(running) app.getString(R.string.pause) else app.getString(R.string.play)
                                    },
                                        colors=IconButtonDefaults.filledIconButtonColors(containerColor=Mint,contentColor=Ink)) {
                                        if(running) Symbol(Mark.Pause,Ink,30) else Icon(Icons.Default.PlayArrow,null,Modifier.size(36.dp))
                                    }
                                    Quick(app.getString(R.string.font_size),app.getString(R.string.size_value, p.font),quick=="size") { quick=if(quick=="size")"" else "size" }
                                }
                            }
                            @Composable fun tools(m:Modifier) {
                                Row(m,horizontalArrangement=Arrangement.SpaceEvenly) {
                                    Tool(app.getString(R.string.rewind),Mark.Restart) { view.pause();view.seek(0f);quick="" }
                                    Tool(app.getString(R.string.frame),Mark.Range,saved!=Frame()) {
                                        view.pause();quick="";drawing=false
                                        drafts=mapOf(false to p.portrait,true to p.landscape)
                                    }
                                    Tool(app.getString(R.string.mirror),Mark.Mirror,p.flipX) { store.change(p.copy(flipX=!p.flipX)) }
                                    Tool(app.getString(R.string.floating),Mark.Float) { app.startFloat(script) }
                                }
                            }
                            if(compact) Row(Modifier.fillMaxWidth()) { playback(Modifier.weight(1f));tools(Modifier.weight(1f)) }
                            else { playback(Modifier.fillMaxWidth());tools(Modifier.fillMaxWidth()) }
                        }
                    }
                }
            }
        }
    }
}
@Composable
private fun Quick(label:String,value:String,active:Boolean,click:()->Unit) {
    Column(Modifier.clip(RoundedCornerShape(15.dp)).clickable(onClick=click).widthIn(min=82.dp).padding(vertical=4.dp),
        horizontalAlignment=Alignment.CenterHorizontally) {
        OneLine(label,size=12,color=if(active) Mint else Muted)
        OneLine(value,size=16,color=if(active) Mint else Light,weight=FontWeight.Bold)
    }
}
@Composable
private fun Tool(label:String,mark:Mark,active:Boolean=false,click:()->Unit) {
    val color=if(active) Mint else Light
    Column(Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick=click).widthIn(min=52.dp).padding(vertical=3.dp),
        horizontalAlignment=Alignment.CenterHorizontally) {
        Symbol(mark,color,22)
        Spacer(Modifier.height(4.dp))
        OneLine(label,size=12,color=color)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Sheet(close:()->Unit,content:@Composable ColumnScope.()->Unit) {
    ModalBottomSheet(onDismissRequest=close,sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true),
        containerColor=Paper,contentColor=Ink) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start=24.dp,end=24.dp,bottom=28.dp),content=content)
    }
}
@Composable
fun Options(app:MainActivity) {
    val store=app.store
    val p=store.prefs
    Sheet({app.settings=false}) {
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            OneLine(app.getString(R.string.settings),Modifier.weight(1f),22,Ink,FontWeight.Bold)
            TextButton({app.settings=false}){Text(app.getString(R.string.done),fontSize=16.sp)}
        }
        LanguageSetting(app)
        Spacer(Modifier.height(12.dp))
        Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
            palettesForReading.indices.chunked(3).forEach { group ->
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    group.forEach { i ->
                        val palette=palettesForReading[i]
                        Box(Modifier.weight(1f).height(50.dp).clip(RoundedCornerShape(15.dp)).background(palette.background)
                            .border(if(p.theme==i) 3.dp else 1.dp,if(p.theme==i) Color(0xff52bb9b) else Color(0x22000000),RoundedCornerShape(15.dp))
                            .semantics { selected=p.theme==i }.clickable {store.change(p.copy(theme=i))},
                            contentAlignment=Alignment.Center) {
                            OneLine(app.getString(palette.name),size=15,color=palette.focus)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(20.dp))
        Row(verticalAlignment=Alignment.CenterVertically) {
            OneLine(app.getString(R.string.countdown),Modifier.weight(1f))
            listOf(0,3,5,10).forEach { n ->
                TextButton({store.change(p.copy(delay=n))},Modifier.width(46.dp).height(40.dp).background(if(n==p.delay) Teal else Color.Transparent,CircleShape),
                    contentPadding=PaddingValues(0.dp)) {OneLine(if(n==0)app.getString(R.string.off) else "${n}s",size=14,color=if(n==p.delay)Color.White else Teal)}
            }
        }
        Spacer(Modifier.height(15.dp))
        Option(app.getString(R.string.scroll_speed),p.speed,40f..600f,app.getString(R.string.speed_value,p.speed)) {store.change(p.copy(speed=it))}
        Option(app.getString(R.string.text_size),p.font,16f..80f,app.getString(R.string.size_value,p.font)) {store.change(p.copy(font=it))}
        Option(app.getString(R.string.spacing),p.spacing,120f..205f) {store.change(p.copy(spacing=it))}
        Option(app.getString(R.string.guide_position),p.focus,12f..85f) {store.change(p.copy(focus=it))}
        Option(app.getString(R.string.opacity),p.opacity,25f..100f) {store.change(p.copy(opacity=it))}
        HorizontalDivider()
        Toggle(app.getString(R.string.highlight),p.highlight){store.change(p.copy(highlight=it))}
        Toggle(app.getString(R.string.bold),p.bold){store.change(p.copy(bold=it))}
        Toggle(app.getString(R.string.centered),p.center){store.change(p.copy(center=it))}
        Toggle(app.getString(R.string.flip_x),p.flipX){store.change(p.copy(flipX=it))}
        Toggle(app.getString(R.string.flip_y),p.flipY){store.change(p.copy(flipY=it))}
        Toggle(app.getString(R.string.loop_playback),p.loop){store.change(p.copy(loop=it))}
        HorizontalDivider(Modifier.padding(vertical=12.dp))
        Text(app.getString(R.string.key_help),color=Sub,fontSize=13.sp,lineHeight=21.sp)
        TextButton({store.change(Prefs());app.toast(app.getString(R.string.defaults_done))}) {Text(app.getString(R.string.restore_defaults))}
    }
}
@Composable
private fun Toggle(name:String,checked:Boolean,change:(Boolean)->Unit) {
    Row(Modifier.fillMaxWidth().height(54.dp),verticalAlignment=Alignment.CenterVertically) {
        OneLine(name,Modifier.weight(1f));Switch(checked,change)
    }
}
@Composable
private fun Option(name:String,value:Int,range:ClosedFloatingPointRange<Float>,label:String="$value%",change:(Int)->Unit) {
    Row(verticalAlignment=Alignment.CenterVertically) {
        OneLine(name,Modifier.weight(1f));OneLine(label,size=14,color=Teal)
    }
    Slider(value.toFloat(),{change(it.toInt())},valueRange=range)
}
