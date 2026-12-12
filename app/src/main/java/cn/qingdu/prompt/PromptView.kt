package cn.qingdu.prompt

import android.content.Context
import android.graphics.*
import android.os.SystemClock
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.view.*
import androidx.compose.ui.graphics.toArgb
import kotlin.math.*

class PromptView(context: Context, private val script: Script, start: Float) : View(context) {
    private val dp=resources.displayMetrics.density
    private val text=script.body.trim()
    private val paint=TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG)
    private val linePaint=Paint(Paint.ANTI_ALIAS_FLAG)
    private val slop=ViewConfiguration.get(context).scaledTouchSlop
    private var layout: StaticLayout?=null
    private var area=RectF()
    private var unit=1f
    private var pad=0f
    private var scroll=0f
    private var anchor=0f
    private val triangle=Path()
    private var extent=1f
    private var previous=0L
    private var notifyAt=0L
    private var deadline=0L
    private var moving=false
    private var downX=0f
    private var downY=0f
    private var original=0f
    private var edgeX=0
    private var edgeY=0
    private var originalFrame=Frame()
    private var style=Prefs()
    private var frame=Frame()
    private var editing=false
    private var active=false
    private var creating=false
    private var drawMode=false
    var selectionFinished:()->Unit={}
    var fraction=start
        private set
    var running=false
        private set
    var enabledKeys=true
    var status:(Float,Boolean,Int)->Unit={_,_,_->}
    var resized:(Frame)->Unit={}

    init {
        isClickable=true
        contentDescription=context.getString(R.string.prompt_gesture)
    }
    fun configure(p:Prefs,f:Frame,adjust:Boolean,draw:Boolean=false) {
        if(p==style && f==frame && adjust==editing && drawMode==draw && layout!=null) return
        val reflow=layout==null || style.spacing!=p.spacing || style.bold!=p.bold || style.center!=p.center
        if (editing!=adjust || drawMode!=draw) {
            active=false
            moving=false
            contentDescription=when {
                draw -> context.getString(R.string.draw_gesture)
                adjust -> context.getString(R.string.resize_hint)
                else -> context.getString(R.string.prompt_gesture)
            }
        }
        style=p; frame=f; editing=adjust; drawMode=draw
        position(reflow)
    }
    override fun onSizeChanged(w:Int,h:Int,oldw:Int,oldh:Int) {
        active=false
        position(true)
    }

    // Keep progress in text coordinates across reflow, rotation and window changes.
    private fun toScroll(value: Float): Float {
        val lines=layout ?: return value*extent
        if(value>=1f) return extent
        val offset=value*text.length
        val index=lines.getLineForOffset(offset.toInt())
        val start=lines.getLineStart(index)
        val length=(lines.getLineEnd(index)-start).coerceAtLeast(1)
        return (index+(offset-start)/length)*unit
    }
    private fun toFraction(position:Float):Float {
        val lines=layout ?: return position/extent
        if(position>=extent) return 1f
        val index=(position/unit).toInt().coerceIn(0,lines.lineCount-1)
        val start=lines.getLineStart(index)
        val length=lines.getLineEnd(index)-start
        return ((start+(position/unit-index)*length)/text.length.coerceAtLeast(1)).coerceIn(0f,1f)
    }
    private fun position(reflow:Boolean) {
        if(width<=0 || height<=0) return
        area.set(frame.l*width,frame.t*height,frame.r*width,frame.b*height)
        pad=min(18*dp,area.width()*.095f)
        val available=(area.width()-2*pad).roundToInt().coerceAtLeast(1)
        val font=minOf(style.font*dp,available*.47f,area.height()*.70f).coerceAtLeast(1f)
        // Moving the rectangle should not rebuild the entire document layout.
        if(reflow || layout?.width!=available || paint.textSize!=font) {
            paint.textSize=font
            paint.typeface=if(style.bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            val lines=StaticLayout.Builder.obtain(text,0,text.length,paint,available)
                .setAlignment(if(style.center) Layout.Alignment.ALIGN_CENTER else Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(0f,style.spacing/100f/1.16f)
                .setIncludePad(false)
                .setBreakStrategy(Layout.BREAK_STRATEGY_SIMPLE)
                .build()
            layout=lines
            unit=if(lines.lineCount>1) lines.getLineTop(1).toFloat().coerceAtLeast(1f) else paint.textSize*1.35f
            extent=unit*lines.lineCount
            scroll=toScroll(fraction)
        }
        val safe=min(area.height()*.5f,unit*.62f)
        anchor=area.top+(area.height()*style.focus/100).coerceIn(safe,area.height()-safe)
        if(android.os.Build.VERSION.SDK_INT>=29) {
            // Reserve only handles at the screen edges for horizontal drags.
            systemGestureExclusionRects=if(!editing || drawMode) emptyList() else {
                val radius=(26*dp).roundToInt()
                listOf(area.top,area.centerY(),area.bottom).flatMap { y ->
                    listOf(area.left,area.right).mapNotNull { x ->
                        val rect=Rect(x.roundToInt()-radius,y.roundToInt()-radius,x.roundToInt()+radius,y.roundToInt()+radius)
                        if(rect.intersect(0,0,width,height)) rect else null
                    }
                }
            }
        }
        report()
        invalidate()
    }
    private fun report() {
        notifyAt=SystemClock.uptimeMillis()
        status(fraction,running,ceil((deadline-notifyAt)/1000f).toInt().coerceAtLeast(0))
    }
    fun pause() {
        running=false; deadline=0; report(); invalidate()
    }
    fun toggle() {
        if(editing) return
        if(running) {pause();return}
        if(fraction>=1f) seek(0f)
        previous=SystemClock.uptimeMillis()
        deadline=previous+if(fraction==0f) style.delay*1000L else 0L
        running=true
        report()
        postInvalidateOnAnimation()
    }
    fun seek(value:Float) {
        fraction=value.coerceIn(0f,1f)
        scroll=toScroll(fraction)
        report(); invalidate()
    }
    fun jump(lines:Int) = seek(toFraction(scroll+lines*unit))
    override fun performClick():Boolean { super.performClick(); toggle(); return true }

    private fun draggedFrame(x:Float,y:Float):Frame {
        val o=originalFrame
        val u=(x-downX)/width
        val v=(y-downY)/height
        val minW=min(1f,88*dp/width)
        val minH=min(1f,58*dp/height)
        if(creating) {
            val x0=downX/width
            val y0=downY/height
            val x1=(x/width).coerceIn(0f,1f)
            val y1=(y/height).coerceIn(0f,1f)
            val w=max(minW,abs(x1-x0))
            val h=max(minH,abs(y1-y0))
            val left=(if(x1<x0) x0-w else x0).coerceIn(0f,1f-w)
            val top=(if(y1<y0) y0-h else y0).coerceIn(0f,1f-h)
            return Frame(left,top,min(1f,left+w),min(1f,top+h))
        }
        if(edgeX==0 && edgeY==0) {
            // A full-size frame has no space to translate. Make room on the
            // first drag while keeping the grab point under the finger.
            if(o==Frame()) {
                val w=max(minW,.74f)
                val h=max(minH,.58f)
                val l=(downX/width)*(1f-w)
                val t=(downY/height)*(1f-h)
                return Frame(l,t,l+w,t+h).shift(u,v)
            }
            return o.shift(u,v)
        }
        val w=min(o.width,minW)
        val h=min(o.height,minH)
        return Frame(
            if(edgeX<0) (o.l+u).coerceIn(0f,max(0f,o.r-w)) else o.l,
            if(edgeY<0) (o.t+v).coerceIn(0f,max(0f,o.b-h)) else o.t,
            if(edgeX>0) (o.r+u).coerceIn(min(1f,o.l+w),1f) else o.r,
            if(edgeY>0) (o.b+v).coerceIn(min(1f,o.t+h),1f) else o.b
        )
    }

    override fun onTouchEvent(event:MotionEvent):Boolean {
        val x=event.x
        val y=event.y
        when(event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX=x;downY=y;original=scroll;moving=false
                active=true
                if(editing) parent?.requestDisallowInterceptTouchEvent(true)
                val reach=28*dp
                creating=editing && (drawMode || x !in area.left-reach..area.right+reach || y !in area.top-reach..area.bottom+reach)
                fun edge(a:Float,b:Float,q:Float):Int {
                    val hit=min(reach,(b-a)*.26f)
                    return when {
                        q<=a+hit -> -1
                        q>=b-hit -> 1
                        else -> 0
                    }
                }
                edgeX=edge(area.left,area.right,x)
                edgeY=edge(area.top,area.bottom,y)
                originalFrame=frame
                return true
            }
            MotionEvent.ACTION_MOVE,MotionEvent.ACTION_UP -> if(active) {
                val dx=x-downX
                val dy=y-downY
                if(!moving && hypot(dx,dy)>slop) moving=true
                if(moving) {
                    if(editing) {
                        resized(draggedFrame(x,y))
                    } else {
                        if(running) pause()
                        seek(toFraction(original+if(style.flipY) dy else -dy))
                    }
                }
                if(event.actionMasked==MotionEvent.ACTION_UP) {
                    active=false
                    parent?.requestDisallowInterceptTouchEvent(false)
                    if(editing && creating && moving) selectionFinished()
                    if(!editing && !moving) performClick()
                }
            }
            MotionEvent.ACTION_CANCEL -> {
                active=false
                parent?.requestDisallowInterceptTouchEvent(false)
            }
        }
        return true
    }

    override fun onDraw(canvas:Canvas) {
        val lines=layout ?: return
        if(running) {
            val now=SystemClock.uptimeMillis()
            if(now>=deadline) {
                val ms=(now-max(previous,deadline)).coerceIn(0,80)
                scroll+=extent*ms*style.speed/(60000f*max(1,script.count))
                if(scroll>=extent) {
                    if(style.loop) scroll=0f else { scroll=extent; running=false }
                }
                fraction=toFraction(scroll)
            }
            previous=now
            if(!running || now-notifyAt>=80) report()
            if(running) postInvalidateOnAnimation()
        }
        val accent=style.palette.focus.toArgb()
        val foreground=style.palette.text.toArgb()
        canvas.save()
        canvas.clipRect(area)
        canvas.scale(if(style.flipX) -1f else 1f,if(style.flipY) -1f else 1f,area.centerX(),area.centerY())
        val guide=if(style.flipY) area.top+area.bottom-anchor else anchor
        val visible=min(scroll,extent-unit)
        val line=(visible/unit).roundToInt().coerceIn(0,lines.lineCount-1)
        val middle=guide+line*unit-visible
        val firstCenter=lines.getLineBaseline(0)+(paint.ascent()+paint.descent())*.5f
        val top=guide-visible-firstCenter
        if(style.highlight) {
            linePaint.color=(accent and 0xffffff) or 0x17000000
            canvas.drawRoundRect(area.left,middle-unit*.5f,area.right,middle+unit*.5f,10*dp,10*dp,linePaint)
            linePaint.color=accent
            triangle.apply {
                reset()
                moveTo(area.left+3*dp,middle-5*dp);lineTo(area.left+10*dp,middle);lineTo(area.left+3*dp,middle+5*dp);close()
            }
            canvas.drawPath(triangle,linePaint)
        }
        canvas.translate(area.left+pad,top)
        paint.color=foreground
        if(style.highlight) {
            val boundary=lines.getLineTop(line).toFloat()
            val bottom=lines.getLineBottom(line).toFloat()
            canvas.save()
            canvas.clipRect(0f,0f,area.width(),boundary)
            paint.alpha=102
            lines.draw(canvas)
            canvas.restore()
            canvas.save()
            canvas.clipRect(0f,boundary,area.width(),bottom)
            paint.color=accent
            lines.draw(canvas)
            canvas.restore()
            canvas.save()
            canvas.clipRect(0f,bottom,area.width(),lines.height.toFloat())
            paint.color=foreground
            lines.draw(canvas)
            canvas.restore()
        } else lines.draw(canvas)
        canvas.restore()
        if(editing) {
            canvas.save()
            canvas.clipRect(0,0,width,height)
            canvas.clipOutRect(area)
            canvas.drawColor(0x482F5148)
            canvas.restore()
            drawHandles(canvas,accent)
        }
    }
    private fun drawHandles(c:Canvas,color:Int) {
        val d=2.5f*dp
        val box=RectF(area).apply { inset(d,d) }
        linePaint.color=color; linePaint.style=Paint.Style.STROKE;linePaint.strokeWidth=1.5f*dp
        linePaint.pathEffect=if(drawMode && !moving) DashPathEffect(floatArrayOf(8*dp,5*dp),0f) else null
        c.drawRoundRect(box,10*dp,10*dp,linePaint)
        linePaint.pathEffect=null
        linePaint.style=Paint.Style.FILL
        if(drawMode && !moving) return
        for(x in listOf(box.left+3*dp,box.right-3*dp)) {
            for(y in listOf(box.top+3*dp,box.bottom-3*dp)) c.drawCircle(x,y,7*dp,linePaint)
            c.drawRoundRect(x-d,box.centerY()-15*dp,x+d,box.centerY()+15*dp,d,d,linePaint)
        }
        for(y in listOf(box.top+3*dp,box.bottom-3*dp))
            c.drawRoundRect(box.centerX()-15*dp,y-d,box.centerX()+15*dp,y+d,d,d,linePaint)
    }
}
