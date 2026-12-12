package cn.qingdu.prompt

import android.app.*
import android.content.*
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.*
import android.view.*
import android.widget.*
import androidx.compose.ui.graphics.toArgb
import kotlin.math.*

class FloatService: Service() {
    override fun attachBaseContext(base:Context) = super.attachBaseContext(Languages.wrap(base))
    companion object { var current:FloatService?=null; private set }
    private lateinit var wm:WindowManager
    private lateinit var params:WindowManager.LayoutParams
    private lateinit var window:LinearLayout
    private lateinit var prompt:PromptView
    private lateinit var store:Store
    private lateinit var doc:Script
    private val d get()=resources.displayMetrics.density
    private fun px(v:Int)=(v*d).roundToInt()
    private val w get()=resources.displayMetrics.widthPixels
    private val h get()=resources.displayMetrics.heightPixels
    override fun onBind(intent:Intent?)=null

    override fun onStartCommand(intent:Intent?,flags:Int,startId:Int):Int {
        if(intent?.action=="close") { finishReading();return START_NOT_STICKY }
        try {
            val channel="floating"
            getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(channel,getString(R.string.overlay_channel),NotificationManager.IMPORTANCE_LOW))
            val close=PendingIntent.getService(this,1,Intent(this,FloatService::class.java).setAction("close"),PendingIntent.FLAG_IMMUTABLE)
            startForeground(23,Notification.Builder(this,channel).setSmallIcon(R.drawable.ic_launcher)
                .setContentTitle(getString(R.string.overlay_title)).setContentText(getString(R.string.overlay_close)).setContentIntent(close).setOngoing(true).build())
            if(!::window.isInitialized) {
                store=Store(this)
                doc=store.scripts.first {it.id==intent?.getStringExtra("id")}
                wm=getSystemService(WindowManager::class.java)
                makeWindow()
                current=this
            }
        } catch(e:Exception) {
            Toast.makeText(this,getString(R.string.overlay_error),Toast.LENGTH_LONG).show()
            stopSelf()
        }
        return START_NOT_STICKY
    }
    private fun makeWindow() {
        val p=store.prefs
        params=WindowManager.LayoutParams(min(w-px(24),px(420)),min(h/2,px(248)),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON,
            PixelFormat.TRANSLUCENT).apply {
            gravity=Gravity.TOP or Gravity.START
            x=(w-width)/2; y=px(24)
        }
        window=LinearLayout(this).apply {
            orientation=LinearLayout.VERTICAL
            background=GradientDrawable().apply {
                cornerRadius=px(18).toFloat()
                setColor(p.palette.background.copy(alpha=p.opacity/100f).toArgb())
            }
        }
        val bar=LinearLayout(this).apply { gravity=Gravity.CENTER_VERTICAL }
        val move=button(getString(R.string.move)){}
        val play=button(getString(R.string.play)){prompt.toggle()}
        val minus=button("−"){change(-10)}
        val plus=button("＋"){change(10)}
        val close=button("×"){ finishReading() }
        val resize=button("◢"){}
        move.setOnTouchListener(drag(false))
        resize.setOnTouchListener(drag(true))
        for(v in listOf(move,minus,play,plus,resize,close)) {
            bar.addView(v,LinearLayout.LayoutParams(0,-1,if(v==move)1.55f else if(v==play)1.22f else 1f))
        }
        prompt=PromptView(this,doc,store.progress(doc.id)).apply {
            status={_,running,sec->
                val label=if(sec>0) sec.toString() else if(running)getString(R.string.pause) else getString(R.string.play)
                if(play.text!=label) play.text=label
            }
        }
        refresh()
        window.addView(bar,-1,px(44))
        window.addView(prompt,LinearLayout.LayoutParams(-1,0,1f).apply {bottomMargin=px(6)})
        wm.addView(window,params)
    }
    private fun change(delta:Int) {
        val p=store.prefs
        store.change(p.copy(speed=(p.speed+delta).coerceIn(40,600)))
        refresh()
        Toast.makeText(this,getString(R.string.speed_value, store.prefs.speed),Toast.LENGTH_SHORT).show()
    }
    private fun refresh() {
        val p=store.prefs
        prompt.configure(p,Frame(),false)
    }
    private fun button(label:String,action:()->Unit) = TextView(this).apply {
        text=label
        textSize=if(label.length>1) 14f else 22f
        if(label.length>1) {
            maxLines=1
            setAutoSizeTextTypeUniformWithConfiguration(9,14,1,android.util.TypedValue.COMPLEX_UNIT_SP)
        }
        setTextColor(store.prefs.palette.focus.toArgb())
        gravity=Gravity.CENTER
        setOnClickListener { action() }
    }
    private fun drag(resize:Boolean):View.OnTouchListener {
        var sx=0f;var sy=0f;var a=0;var b=0
        return View.OnTouchListener { _,e->
            when(e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    sx=e.rawX;sy=e.rawY
                    a=if(resize) params.width else params.x
                    b=if(resize) params.height else params.y
                }
                MotionEvent.ACTION_MOVE -> {
                    val x=a+(e.rawX-sx).toInt()
                    val y=b+(e.rawY-sy).toInt()
                    if(resize) {
                        params.width=x.coerceIn(min(px(255),w-params.x),w-params.x)
                        params.height=y.coerceIn(min(px(115),h-params.y),h-params.y)
                    } else {params.x=x;params.y=y}
                    fit()
                }
            }
            true
        }
    }
    private fun fit() {
        params.width=min(params.width,w)
        params.height=min(params.height,h)
        params.x=params.x.coerceIn(0,w-params.width)
        params.y=params.y.coerceIn(0,h-params.height)
        wm.updateViewLayout(window,params)
    }
    override fun onConfigurationChanged(newConfig:Configuration) {
        super.onConfigurationChanged(newConfig)
        if(::window.isInitialized && window.isAttachedToWindow) fit()
    }
    private fun save() {
        if(::prompt.isInitialized) {
            prompt.pause()
            store.mark(doc.id,prompt.fraction)
        }
    }
    fun finishReading() { save();stopSelf() }
    override fun onDestroy() {
        if(current===this) current=null
        save()
        if(::window.isInitialized && window.isAttachedToWindow) wm.removeView(window)
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }
}
