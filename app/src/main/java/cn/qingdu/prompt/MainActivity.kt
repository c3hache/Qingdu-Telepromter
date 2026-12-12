package cn.qingdu.prompt

import android.content.*
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.KeyEvent
import android.widget.Toast
import androidx.activity.*
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.*
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.core.view.*
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.*
import androidx.core.content.IntentCompat

private enum class Access(val title:Int,val detail:Int,val action:Int) {
    Document(R.string.read_script,R.string.read_script_info,R.string.choose_file),
    Photo(R.string.read_photo,R.string.read_photo_info,R.string.choose_photo),
    Overlay(R.string.overlay_access,R.string.overlay_info,R.string.open_settings)
}

class MainActivity : ComponentActivity() {
    override fun attachBaseContext(base:Context) = super.attachBaseContext(Languages.wrap(base))
    lateinit var store: Store
    var editing by mutableStateOf<Script?>(null)
    var reading by mutableStateOf<Script?>(null)
    var settings by mutableStateOf(false)
    var player: PromptView? = null
    var flush: (() -> Unit)? = null
    private var waiting: Script? = null
    private var access by mutableStateOf<Access?>(null)
    private var coverTarget:String?=null
    private var savingCover by mutableStateOf(false)
    private val openPhoto=registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val id=coverTarget
        coverTarget=null
        if(uri!=null && id!=null) lifecycleScope.launch {
            savingCover=true
            try {
                val key=withContext(Dispatchers.IO) { store.covers.save(uri) }
                store.changeCover(id,key)
            } catch(e:CancellationException) { throw e }
            catch(_:Exception) { toast(getString(R.string.bad_photo)) }
            finally { savingCover=false }
        }
    }
    fun choosePhoto(id:String) {
        coverTarget=id
        access=Access.Photo
    }
    private var returningFromFloat=false
    private var importing by mutableStateOf(false)
    private var importError by mutableStateOf<String?>(null)
    private val openFile = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) importDocument(uri)
    }
    private fun importDocument(uri: Uri) {
        if (importing) return
        importing=true
        lifecycleScope.launch {
            try {
                editing = withContext(Dispatchers.IO) { DocumentImport.read(this@MainActivity,uri) }
            } catch (e:CancellationException) { throw e }
            catch (e:ImportError) { importError=getString(e.messageId) }
            catch (_:SecurityException) { importError=getString(R.string.no_access) }
            catch (_:Exception) { importError=getString(R.string.unavailable) }
            finally { importing=false }
        }
    }

    fun importFile() { access=Access.Document }
    private fun pickDocument() {
        // Some Android providers mislabel Word files. Validate the selected
        // document by content, without granting access to the rest of storage.
        try { openFile.launch(arrayOf("*/*")) }
        catch (_:ActivityNotFoundException) {
            importError=getString(R.string.no_picker)
        }
    }

    fun toast(msg: String) = Toast.makeText(this,msg,Toast.LENGTH_SHORT).show()
    fun share(s: Script) = startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
        type="text/plain"
        putExtra(Intent.EXTRA_SUBJECT,s.name(this@MainActivity))
        putExtra(Intent.EXTRA_TEXT,s.body)
    },getString(R.string.share_script)))
    fun read(s: Script) {
        if(s.body.isBlank()) { toast(getString(R.string.enter_text)); return }
        stopService(Intent(this,FloatService::class.java))
        store.mark(s.id,store.progress(s.id).let { if(it >= 1f) 0f else it })
        reading=s
    }
    fun startFloat(s: Script) {
        player?.pause()
        if (!Settings.canDrawOverlays(this)) {
            access=Access.Overlay
            return
        }
        store.mark(s.id,player?.fraction ?: store.progress(s.id))
        try {
            startForegroundService(Intent(this,FloatService::class.java).putExtra("id",s.id))
            returningFromFloat=true
            moveTaskToBack(true)
        } catch (_:Exception) { toast(getString(R.string.overlay_denied)) }
    }
    private fun proceed(request:Access) {
        access=null
        when(request) {
            Access.Document -> pickDocument()
            Access.Photo -> try { openPhoto.launch(arrayOf("image/*")) }
                catch(_:ActivityNotFoundException) { coverTarget=null;toast(getString(R.string.no_photos)) }
            Access.Overlay -> {
                waiting=reading
                try {
                    startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:$packageName")))
                } catch(_:Exception) { waiting=null;toast(getString(R.string.enable_overlay)) }
            }
        }
    }
    override fun onResume() {
        super.onResume()
        if (!::store.isInitialized) return
        val s=waiting
        waiting=null
        if(s!=null) {
            if(Settings.canDrawOverlays(this)) startFloat(s)
            else toast(getString(R.string.overlay_off))
        }
        else if(returningFromFloat || FloatService.current!=null) {
            returningFromFloat=false
            FloatService.current?.finishReading()
            store.refreshPrefs()
            reading?.let { player?.seek(store.progress(it.id)) }
        }
    }
    override fun onPause() {
        flush?.invoke()
        player?.let { v -> v.pause(); reading?.let { store.mark(it.id,v.fraction) } }
        super.onPause()
    }
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val v=player
        if (reading!=null && !settings && access==null && v!=null && v.enabledKeys) {
            val action: () -> Unit = when(event.keyCode) {
                KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_DPAD_RIGHT -> { -> adjustSpeed(10) }
                KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent.KEYCODE_DPAD_LEFT -> { -> adjustSpeed(-10) }
                KeyEvent.KEYCODE_SPACE, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_DPAD_CENTER,
                KeyEvent.KEYCODE_ENTER,KeyEvent.KEYCODE_CAMERA -> { -> if(event.repeatCount==0) v.toggle() }
                KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_PAGE_UP -> { -> v.jump(-1) }
                KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_PAGE_DOWN -> { -> v.jump(1) }
                else -> return super.dispatchKeyEvent(event)
            }
            if(event.action==KeyEvent.ACTION_DOWN) action()
            return true
        }
        return super.dispatchKeyEvent(event)
    }
    fun adjustSpeed(change:Int) {
        val p=store.prefs
        store.change(p.copy(speed=(p.speed+change).coerceIn(40,600)))
    }
    override fun onSaveInstanceState(outState:Bundle) {
        flush?.invoke()
        outState.putString("editing",editing?.id)
        outState.putString("reading",reading?.id)
        outState.putBoolean("settings",settings)
        outState.putString("coverTarget",coverTarget)
        super.onSaveInstanceState(outState)
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        store=Store(this)
        savedInstanceState?.let { state ->
            editing=store.scripts.find { it.id==state.getString("editing") }
            reading=store.scripts.find { it.id==state.getString("reading") }
            settings=state.getBoolean("settings")
        }
        coverTarget=savedInstanceState?.getString("coverTarget")
        if (savedInstanceState==null && intent.action==Intent.ACTION_SEND) {
            val uri = IntentCompat.getParcelableExtra(intent,Intent.EXTRA_STREAM,Uri::class.java)
                ?: intent.clipData?.takeIf { it.itemCount>0 }?.getItemAt(0)?.uri
            if(uri!=null) importDocument(uri)
            else intent.getStringExtra(Intent.EXTRA_TEXT)?.let {
                editing=Script(body=it,art=store.scripts.size%4)
            }
        }
        setContent {
            MaterialTheme(colorScheme=Scheme) {
                val read=reading
                val edit=editing
                Surface(Modifier.fillMaxSize(),color=if(read!=null) Night else Paper) {
                    if(read!=null) Reader(this,read)
                    else if(edit!=null) Editor(this,edit)
                    else Library(this)
                }
                if(settings) Options(this)
                access?.let { request ->
                    fun cancel() { access=null;coverTarget=null }
                    AlertDialog(onDismissRequest={cancel()},title={Text(getString(request.title))},text={Text(getString(request.detail))},
                        confirmButton={Button({proceed(request)}){Text(getString(request.action))}},
                        dismissButton={TextButton({cancel()}){Text(getString(R.string.cancel))}})
                }
                if(importing || savingCover) AlertDialog(onDismissRequest={}, confirmButton={},
                    text={ Row(verticalAlignment=Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(24.dp))
                        Text(if(savingCover)getString(R.string.saving_photo) else getString(R.string.importing),Modifier.padding(start=16.dp))
                    } })
                importError?.let { message ->
                    AlertDialog(onDismissRequest={importError=null},title={Text(getString(R.string.import_failed))},
                        text={Text(message)},confirmButton={
                            TextButton({importError=null;pickDocument()}){Text(getString(R.string.retry))}
                        },dismissButton={TextButton({importError=null}){Text(getString(R.string.cancel))}})
                }
            }
        }
    }
}

@Composable
fun OneLine(value:String, modifier:Modifier=Modifier, size:Int=16, color:Color=Ink, weight:FontWeight=FontWeight.Medium) {
    Text(value,modifier,color=color,fontSize=size.sp,fontWeight=weight,maxLines=1,overflow=TextOverflow.Ellipsis)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Library(app:MainActivity) {
    val store=app.store
    var search by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var sort by remember { mutableIntStateOf(0) }
    var sorting by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf<Script?>(null) }
    var coverMenu by remember { mutableStateOf<Script?>(null) }
    var deleting by remember { mutableStateOf<List<Script>>(emptyList()) }
    var chosen by remember { mutableStateOf<Set<String>>(emptySet()) }
    val selecting=chosen.isNotEmpty()
    fun toggle(s:Script) { chosen=if(s.id in chosen) chosen-s.id else chosen+s.id }
    val sorts=listOf(app.getString(R.string.recent),app.getString(R.string.by_title),app.getString(R.string.favorites_only))
    val docs=store.scripts.filter { (sort!=2 || it.star) &&
        (!search || it.name(app).contains(query,true) || it.body.contains(query,true)) }.let {
        if(sort==1) it.sortedBy { s->s.name(app) } else it.sortedByDescending { s->s.updated }
    }
    val hero=store.scripts.find { it.id==store.recent } ?: store.scripts.maxByOrNull { it.updated }
    val selection=docs.filter { it.id in chosen }
    BackHandler(search) { search=false; query="" }
    BackHandler(selecting) { chosen=emptySet() }
    Column(Modifier.safeDrawingPadding().fillMaxSize().widthIn(max=680.dp),horizontalAlignment=Alignment.CenterHorizontally) {
        Row(Modifier.widthIn(max=680.dp).fillMaxWidth().padding(start=22.dp,end=12.dp).height(72.dp), verticalAlignment=Alignment.CenterVertically) {
            if(selecting) {
                IconButton({chosen=emptySet()}) {Icon(Icons.Default.Close,app.getString(R.string.exit_selection))}
                OneLine(app.getString(R.string.selected_count, chosen.size),Modifier.weight(1f),19,Ink,FontWeight.Bold)
                val all=chosen.size==docs.size
                TextButton({chosen=if(all) emptySet() else docs.map { it.id }.toSet()}) {
                    Text(if(all)app.getString(R.string.clear_selection) else app.getString(R.string.select_all),fontSize=16.sp)
                }
            } else if(search) {
                val focus=remember { androidx.compose.ui.focus.FocusRequester() }
                BasicTextField(query,{query=it},Modifier.weight(1f).focusRequester(focus),singleLine=true,
                    textStyle=TextStyle(color=Ink,fontSize=18.sp),decorationBox={ inner ->
                        if(query.isEmpty()) Text(app.getString(R.string.search_hint),color=Sub); inner()
                    })
                LaunchedEffect(Unit) { focus.requestFocus() }
                IconButton({search=false;query=""}) { Icon(Icons.Default.Close,app.getString(R.string.close_search)) }
            } else {
                Image(painterResource(R.drawable.ic_launcher),null,Modifier.size(33.dp))
                Spacer(Modifier.width(10.dp))
                OneLine(app.getString(R.string.brand),Modifier.weight(1f),23,Ink,FontWeight.Bold)
                IconButton({search=true}) { Icon(Icons.Default.Search,app.getString(R.string.search),Modifier.size(26.dp)) }
                IconButton({app.settings=true},Modifier.semantics { contentDescription=app.getString(R.string.settings) }) { Symbol(Mark.Tune,Ink,25) }
            }
        }
        LazyColumn(Modifier.weight(1f).widthIn(max=680.dp).fillMaxWidth(),contentPadding=PaddingValues(start=20.dp,end=20.dp,bottom=12.dp)) {
            if(hero!=null && !search && !selecting) item {
                val progress=store.progress(hero.id)
                val resume=progress>0 && progress<1
                val dark=if(hero.art%4==0) Teal else Ink
                Spacer(Modifier.height(8.dp))
                Box(Modifier.fillMaxWidth().height(202.dp).clip(corners).clickable { app.read(hero) }) {
                    ScriptCover(store,hero,Modifier.matchParentSize(),true)
                    Column(Modifier.fillMaxSize().padding(horizontal=21.dp,vertical=20.dp)) {
                        Row(verticalAlignment=Alignment.CenterVertically) {
                            Symbol(Mark.History,dark,17)
                            Spacer(Modifier.width(6.dp))
                            OneLine(if(resume)app.getString(R.string.last_position, (progress*100).toInt()) else if(store.recent==hero.id)app.getString(R.string.recent_prompt) else app.getString(R.string.recent),size=13,color=dark)
                        }
                        Spacer(Modifier.height(11.dp))
                        OneLine(hero.name(app),Modifier.fillMaxWidth(.90f),22,Ink,FontWeight.Bold)
                        Spacer(Modifier.height(5.dp))
                        OneLine(hero.meta(app,store.prefs.speed),size=13,color=Ink.copy(alpha=.73f))
                        Spacer(Modifier.weight(1f))
                        Button({app.read(hero)},Modifier.height(45.dp),colors=ButtonDefaults.buttonColors(containerColor=dark),
                            contentPadding=PaddingValues(start=15.dp,end=21.dp)) {
                            Icon(Icons.Default.PlayArrow,null,Modifier.size(23.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if(resume)app.getString(R.string.resume_prompt) else app.getString(R.string.start_prompt),fontSize=15.sp,fontWeight=FontWeight.Bold)
                        }
                    }
                }
                Spacer(Modifier.height(15.dp))
            }
            item {
                Row(Modifier.fillMaxWidth().height(58.dp).padding(start=3.dp), verticalAlignment=Alignment.CenterVertically) {
                    OneLine(if(search)app.getString(R.string.results) else if(sort==2)app.getString(R.string.favorites) else app.getString(R.string.library),size=19,weight=FontWeight.Bold)
                    OneLine("  ${docs.size}",size=15,color=Sub)
                    Spacer(Modifier.weight(1f))
                    if(!selecting) Box {
                        TextButton({sorting=true},contentPadding=PaddingValues(horizontal=4.dp)) {
                            Symbol(Mark.Sort,Sub,18); Spacer(Modifier.width(5.dp)); Text(sorts[sort],color=Sub,fontSize=13.sp)
                        }
                        DropdownMenu(sorting,{sorting=false}) { sorts.forEachIndexed { i,t ->
                            DropdownMenuItem({Text(t)},onClick={sort=i;sorting=false})
                        } }
                    }
                }
            }
            if(docs.isEmpty()) item {
                Box(Modifier.fillMaxWidth().padding(vertical=65.dp),contentAlignment=Alignment.Center) {
                    Text(if(search)app.getString(R.string.not_found) else if(sort==2)app.getString(R.string.no_favorites) else app.getString(R.string.empty_library),color=Sub)
                }
            }
            items(docs,key={it.id}) { s ->
                val marked=s.id in chosen
                val shape=RoundedCornerShape(20.dp)
                Row(Modifier.padding(bottom=10.dp).fillMaxWidth().clip(shape)
                    .background(if(marked) Color(0xFFDEF4EB) else Color.White)
                    .then(if(marked) Modifier.border(1.5.dp,Teal,shape) else Modifier)
                    .semantics { if(selecting) selected=marked }
                    .combinedClickable(onClick={if(selecting) toggle(s) else app.editing=s},
                        onLongClickLabel=app.getString(R.string.select_scripts),onLongClick={toggle(s)})
                    .padding(start=14.dp,end=3.dp).height(86.dp),verticalAlignment=Alignment.CenterVertically) {
                    val thumb=Modifier.size(52.dp,56.dp).clip(RoundedCornerShape(13.dp))
                    ScriptCover(store,s,if(selecting) thumb else thumb
                        .semantics {contentDescription=app.getString(R.string.cover_change)}
                        .combinedClickable(onClick={coverMenu=s},onLongClick={toggle(s)}))
                    Column(Modifier.padding(start=14.dp).weight(1f)) {
                        Row(verticalAlignment=Alignment.CenterVertically) {
                            if(s.star) Icon(Icons.Default.Star,app.getString(R.string.starred),Modifier.size(19.dp).padding(end=3.dp),Color(0xFFD58C23))
                            OneLine(s.name(app),size=16,weight=FontWeight.SemiBold)
                        }
                        Spacer(Modifier.height(7.dp))
                        OneLine(s.meta(app,store.prefs.speed),size=13,color=Sub,weight=FontWeight.Normal)
                    }
                    if(selecting) Checkbox(marked,{toggle(s)})
                    else IconButton({menu=s}) { Icon(Icons.Default.MoreVert,app.getString(R.string.more),tint=Sub) }
                }
            }
        }
        Row(Modifier.widthIn(max=680.dp).fillMaxWidth().padding(horizontal=20.dp,vertical=14.dp),horizontalArrangement=Arrangement.spacedBy(12.dp)) {
            if(selecting) {
                val starred=selection.all { it.star }
                Button({
                    val n=selection.size
                    store.favorite(chosen,!starred)
                    chosen=emptySet()
                    app.toast(if(starred)app.getString(R.string.removed_favorites, n) else app.getString(R.string.added_favorites, n))
                },Modifier.weight(1f).height(56.dp),contentPadding=PaddingValues(0.dp)) {
                    Icon(Icons.Default.Star,null,Modifier.size(19.dp))
                    Spacer(Modifier.width(4.dp))
                    OneLine(if(starred)app.getString(R.string.unstar) else app.getString(R.string.star),size=14,color=Color.White)
                }
                Button({deleting=selection},Modifier.weight(1f).height(56.dp),contentPadding=PaddingValues(0.dp),
                    colors=ButtonDefaults.buttonColors(containerColor=MaterialTheme.colorScheme.errorContainer,
                        contentColor=MaterialTheme.colorScheme.onErrorContainer)) {
                    Icon(Icons.Default.Delete,null); Spacer(Modifier.width(7.dp)); Text(app.getString(R.string.delete_action),fontSize=16.sp)
                }
            } else {
                FilledTonalButton({app.importFile()},Modifier.weight(1f).height(56.dp),contentPadding=PaddingValues(0.dp)) {
                    Symbol(Mark.Import,Teal,21); Spacer(Modifier.width(7.dp)); OneLine(app.getString(R.string.import_action),size=16,color=Teal)
                }
                Button({app.editing=Script(art=store.scripts.size%4)},Modifier.weight(1.65f).height(56.dp),contentPadding=PaddingValues(0.dp)) {
                    Icon(Icons.Default.Add,null); Spacer(Modifier.width(7.dp)); OneLine(app.getString(R.string.new_script),size=16,color=Color.White,weight=FontWeight.Bold)
                }
            }
        }
    }
    menu?.let { s ->
        Sheet({menu=null}) {
            OneLine(s.name(app),Modifier.padding(bottom=14.dp),20,Ink,FontWeight.Bold)
            fun close(action:()->Unit) { menu=null;action() }
            Action(app.getString(R.string.start_prompt),{Icon(Icons.Default.PlayArrow,null)}) { close {app.read(s)} }
            Action(app.getString(R.string.cover_change),{Symbol(Mark.Picture)}) { close {coverMenu=s} }
            Action(if(s.star)app.getString(R.string.unstar) else app.getString(R.string.favorites),{Symbol(Mark.Star)}) { close { store.put(s.copy(star=!s.star)) } }
            Action(app.getString(R.string.duplicate),{Symbol(Mark.Copy)}) { close {store.put(s.copy(id=java.util.UUID.randomUUID().toString(),title=app.getString(R.string.copy_name, s.name(app)),updated=System.currentTimeMillis()))} }
            Action(app.getString(R.string.share_text),{Icon(Icons.Default.Share,null)}) { close {app.share(s)} }
            Action(app.getString(R.string.delete_script),{Icon(Icons.Default.Delete,null,tint=MaterialTheme.colorScheme.error)}) { close {deleting=listOf(s)} }
        }
    }
    coverMenu?.let { s ->
        Sheet({coverMenu=null}) {
            OneLine(app.getString(R.string.cover_change),size=21,weight=FontWeight.Bold)
            OneLine(s.name(app),Modifier.padding(top=6.dp,bottom=20.dp),14,Sub)
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                repeat(4) { i ->
                    val current=s.cover.isEmpty() && s.art==i
                    val shape=RoundedCornerShape(16.dp)
                    Box(Modifier.weight(1f).aspectRatio(1f).clip(shape)
                        .then(if(current) Modifier.border(3.dp,Teal,shape) else Modifier)
                        .semantics { contentDescription=listOf(app.getString(R.string.green_mountains),app.getString(R.string.violet),app.getString(R.string.apricot),app.getString(R.string.lake))[i];selected=current }
                        .clickable {store.changeCover(s.id,art=i);coverMenu=null}) {
                        Scenery(i,Modifier.matchParentSize())
                        if(current) Icon(Icons.Default.Check,app.getString(R.string.active_cover),Modifier.align(Alignment.BottomEnd)
                            .padding(6.dp).size(22.dp).background(Teal,CircleShape).padding(3.dp),Color.White)
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
            Button({coverMenu=null;app.choosePhoto(s.id)},Modifier.fillMaxWidth().height(52.dp)) {
                Symbol(Mark.Picture);Spacer(Modifier.width(9.dp));Text(app.getString(R.string.pick_photo),fontSize=16.sp)
            }
        }
    }
    if(deleting.isNotEmpty()) {
        val names=deleting.take(3).joinToString(", ") { "“${it.name(app).take(26)}”" }
        val extra=if(deleting.size>3) app.getString(R.string.total_selected, deleting.size) else ""
        AlertDialog(onDismissRequest={deleting=emptyList()},title={Text(app.getString(R.string.delete_title, deleting.size))},
            text={Text(app.getString(R.string.delete_warning, names+extra))},
            confirmButton={TextButton({
                store.remove(deleting.map { it.id }.toSet())
                deleting=emptyList();chosen=emptySet()
            }){Text(app.getString(R.string.delete_action),color=MaterialTheme.colorScheme.error)}},
            dismissButton={TextButton({deleting=emptyList()}){Text(app.getString(R.string.cancel))}})
    }
}
@Composable
private fun Action(text:String,icon:@Composable ()->Unit,onClick:()->Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick=onClick).height(54.dp),verticalAlignment=Alignment.CenterVertically) {
        icon(); Spacer(Modifier.width(18.dp)); Text(text,fontSize=16.sp)
    }
}

@Composable
private fun Editor(app:MainActivity,source:Script) {
    var title by remember { mutableStateOf(source.title) }
    var body by remember { mutableStateOf(source.body) }
    var last by remember { mutableStateOf(app.store.scripts.find { it.id==source.id }) }
    val dirty=last?.title!=title || last?.body!=body
    fun save(): Script? {
        if(!dirty) return last
        if(title.isBlank() && body.isBlank()) return null
        val doc=source.copy(title=title,body=body,updated=System.currentTimeMillis())
        app.store.put(doc)
        if(last?.body!=body) app.store.mark(doc.id,0f)
        last=doc
        return doc
    }
    fun back() { save();app.editing=null }
    BackHandler { back() }
    SideEffect { app.flush={save()} }
    DisposableEffect(Unit) { onDispose { app.flush=null } }
    LaunchedEffect(title,body) { delay(600); save() }
    Column(Modifier.safeDrawingPadding().imePadding().fillMaxSize().padding(horizontal=16.dp)) {
        Row(Modifier.fillMaxWidth().height(60.dp),verticalAlignment=Alignment.CenterVertically) {
            IconButton({back()}){Icon(Icons.AutoMirrored.Filled.ArrowBack,app.getString(R.string.back))}
            OneLine(if(title.isBlank() && body.isBlank())app.getString(R.string.new_script) else if(dirty)app.getString(R.string.saving) else app.getString(R.string.saved),Modifier.weight(1f),14,Sub)
            IconButton({save()?.let {app.share(it)}},enabled=body.isNotBlank()){Icon(Icons.Default.Share,app.getString(R.string.share))}
            TextButton({back()}){Text(app.getString(R.string.done),fontSize=16.sp)}
        }
        Column(Modifier.weight(1f).fillMaxWidth().clip(corners).background(Color.White).padding(20.dp)) {
            BasicTextField(title,{title=it.take(100)},Modifier.fillMaxWidth(),singleLine=true,
                textStyle=TextStyle(fontSize=23.sp,fontWeight=FontWeight.Bold,color=Ink),
                decorationBox={ if(title.isEmpty()) Text(app.getString(R.string.title_hint),fontSize=23.sp,color=Sub);it() })
            HorizontalDivider(Modifier.padding(vertical=16.dp))
            BasicTextField(body,{body=it},Modifier.fillMaxSize(),
                textStyle=TextStyle(fontSize=18.sp,color=Ink,lineHeight=31.sp),
                decorationBox={ if(body.isEmpty()) Text(app.getString(R.string.body_hint),color=Sub,fontSize=17.sp);it() })
        }
        Row(Modifier.fillMaxWidth().padding(vertical=12.dp),verticalAlignment=Alignment.CenterVertically) {
            val count=remember(body){body.count{!it.isWhitespace()}}
            Column(Modifier.weight(1f).padding(start=8.dp)) {
                OneLine(app.getString(R.string.char_count, count),size=15)
                OneLine(app.getString(R.string.duration, clock(kotlin.math.ceil(count*60f/app.store.prefs.speed))),size=13,color=Sub)
            }
            Button({save()?.let { app.editing=it; app.read(it) }},Modifier.height(51.dp),enabled=body.isNotBlank()) {
                Icon(Icons.Default.PlayArrow,null); Text(app.getString(R.string.start_prompt),fontSize=16.sp)
            }
        }
    }
}
